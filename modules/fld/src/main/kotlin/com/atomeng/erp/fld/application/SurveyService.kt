package com.atomeng.erp.fld.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.core.util.Hashing
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.erp.fac.api.FacDrawingQuery
import com.atomeng.erp.fac.api.FacQueryApi
import com.atomeng.erp.fld.adapter.out.persistence.FldJdbc
import com.atomeng.erp.fld.adapter.out.persistence.FldJdbc.Round
import com.atomeng.erp.fld.adapter.out.persistence.FldJdbc.Zone
import com.atomeng.erp.fld.api.FldEvents
import com.atomeng.erp.fld.application.lineage.DefectLineageService
import com.atomeng.erp.fld.domain.DefectState
import com.atomeng.erp.fld.domain.Hlc
import com.atomeng.erp.fld.domain.StoredEvent
import com.atomeng.common.core.text.isBlankJava
import com.atomeng.common.core.text.trimJava
import com.fasterxml.jackson.databind.JsonNode
import java.nio.charset.StandardCharsets
import java.sql.Date
import java.sql.Timestamp
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import org.springframework.dao.DuplicateKeyException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 조사 회차 · 구역 배정 · 구역 잠금/해제(FR-FLD-019, BR-FLD-009) · 결함 조회 · 이력/시점 재현(FR-FLD-020) · 프로젝션 재구축
 * (NFR-FLD-07, TC-FLD-013) · `fld.survey.completed`(모든 구역 잠금 시 1회).
 */
@Service
class SurveyService(
    private val fld: FldJdbc,
    private val access: FldAccess,
    private val fac: FacQueryApi,
    private val drawings: FacDrawingQuery,
    private val outbox: OutboxPublisher,
    private val actor: CurrentActor,
    private val clock: Clock,
    private val lineage: DefectLineageService,
    private val lineagePolicy: FldLineageLockPolicy,
    private val audit: AuditLog,
) {

    @JvmRecord
    data class CreateRound(
        val projectId: UUID?, val buildingId: UUID?, val roundNo: Int?, val surveyType: String?, val evidenceMode: Boolean?,
        val startedOn: LocalDate?,
    )

    @JvmRecord
    data class CreateZone(val zoneName: String?, val floorNodeId: UUID?, val sheetId: UUID?, val zoneGeomNorm: JsonNode?, val assigneeId: UUID?)

    // ------------------------------------------------------------------ 회차 · 구역

    @Transactional
    fun createRound(c: CreateRound): Map<String, Any?> {
        access.requireProject("fld:round:create", c.projectId)
        if (c.surveyType == null || !SURVEY_TYPES.contains(c.surveyType)) {
            throw DomainException(FldErrors.INVALID, "surveyType 은 $SURVEY_TYPES 중 하나")
        }
        val building = fac.building(c.buildingId)
            .orElseThrow { DomainException(FldErrors.INVALID, "알 수 없는 시설물(fac.building): " + c.buildingId) }
        if ("MERGED" == building.status) {
            throw DomainException(FldErrors.INVALID, "병합된 시설물입니다 — 정본 " + building.mergedIntoId)
        }
        val roundNo: Int = c.roundNo ?: fld.jdbc().queryForObject(
            "SELECT coalesce(max(round_no), 0) + 1 FROM fld.survey_round WHERE project_id = ?", Int::class.javaObjectType,
            c.projectId)!!
        val id = UuidV7.next()
        try {
            fld.jdbc().update(
                """
                INSERT INTO fld.survey_round(id, project_id, building_id, round_no, survey_type, evidence_mode,
                                             started_on, created_at, created_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(), id, c.projectId, c.buildingId, roundNo, c.surveyType,
                true == c.evidenceMode, if (c.startedOn == null) null else Date.valueOf(c.startedOn),
                Timestamp.from(clock.instant()), actor.actorIdOrSystem(),
            )
        } catch (e: DuplicateKeyException) {
            throw DomainException(FldErrors.ROUND_EXISTS, "같은 프로젝트에 회차 번호 $roundNo 가 이미 있습니다")
        }
        return roundView(id)
    }

    @Transactional
    fun addZone(roundId: UUID, z: CreateZone): Map<String, Any?> {
        val r = fld.round(roundId)
        access.requireProject("fld:zone:assign", r.projectId)
        if (z.zoneName == null || z.zoneName.isBlankJava() || z.assigneeId == null) {
            throw DomainException(FldErrors.INVALID, "zoneName · assigneeId 필수")
        }
        if (z.floorNodeId != null) {
            val node = fac.locationNode(z.floorNodeId)
            if (node.isEmpty || node.get().buildingId != r.buildingId || node.get().deleted) {
                throw DomainException(FldErrors.INVALID, "회차 건물의 위치 노드가 아닙니다: " + z.floorNodeId)
            }
        }
        if (z.sheetId != null) {
            // 도면 시트는 FAC 가 만든다(2026-11-29 결정) — 회차 건물의 시트여야 한다(2026-12-03)
            val sheet = drawings.sheet(z.sheetId)
            if (sheet.isEmpty || sheet.get().buildingId != r.buildingId) {
                throw DomainException(FldErrors.INVALID, "회차 건물의 도면 시트가 아닙니다: " + z.sheetId)
            }
        }
        if ("COMPLETED" == r.status) {
            throw DomainException(FldErrors.IMMUTABLE, "완료된 회차에는 구역을 추가할 수 없습니다")
        }
        val id = UuidV7.next()
        try {
            fld.jdbc().update(
                """
                INSERT INTO fld.zone_assignment(id, round_id, zone_name, floor_node_id, sheet_id, zone_geom_norm,
                                                assignee_id)
                VALUES (?, ?, ?, ?, ?, ?::jsonb, ?)
                """.trimIndent(), id, roundId, z.zoneName.trimJava(), z.floorNodeId, z.sheetId,
                if (z.zoneGeomNorm == null) null else fld.json(z.zoneGeomNorm), z.assigneeId,
            )
        } catch (e: DuplicateKeyException) {
            throw DomainException(FldErrors.INVALID, "같은 회차에 같은 구역 이름이 있습니다: " + z.zoneName)
        }
        return zoneView(fld.zone(id))
    }

    fun round(roundId: UUID): Map<String, Any?> {
        val r = fld.round(roundId)
        access.requireProject("fld:round:read", r.projectId)
        return roundView(roundId)
    }

    /** 웹 관리 화면: 프로젝트의 회차 목록(최신 회차 먼저) — 단건과 같은 범위 검사 */
    @Transactional(readOnly = true)
    fun rounds(projectId: UUID): List<Map<String, Any?>> {
        access.requireProject("fld:round:read", projectId)
        return fld.jdbc().queryForList("SELECT id FROM fld.survey_round WHERE project_id = ? ORDER BY round_no DESC",
            UUID::class.java, projectId).map { roundView(it) }
    }

    /** 웹 관리 화면: 회차 사진의 검증 상태(기기 해시 · 서버 해시 · 거부 사유) */
    @Transactional(readOnly = true)
    fun photos(roundId: UUID): List<Map<String, Any?>> {
        val r = fld.round(roundId)
        access.requireProject("fld:round:read", r.projectId)
        return fld.jdbc().queryForList(
            """
            SELECT p.id, p.defect_id, d.code AS defect_code, p.kind, p.upload_state, p.device_sha256,
                   p.server_sha256, p.attachment_id, p.reject_reason, p.reject_count, p.size_bytes, p.taken_at,
                   p.verified_at, p.invalidated, p.created_at
              FROM fld.photo p LEFT JOIN fld.defect_current d ON d.id = p.defect_id
             WHERE p.round_id = ? ORDER BY p.created_at, p.id
            """.trimIndent(), roundId,
        ).map { row ->
            val m = mutableMapOf<String, Any?>()
            m["photoId"] = row["id"]
            m["defectId"] = row["defect_id"]
            m["defectCode"] = row["defect_code"]
            m["kind"] = row["kind"]
            m["uploadState"] = row["upload_state"]
            m["deviceSha256"] = row["device_sha256"]
            m["serverSha256"] = row["server_sha256"]
            m["attachmentId"] = row["attachment_id"]
            m["rejectReason"] = row["reject_reason"]
            m["rejectCount"] = row["reject_count"]
            m["sizeBytes"] = row["size_bytes"]
            m["takenAt"] = str(row["taken_at"])
            m["verifiedAt"] = str(row["verified_at"])
            m["invalidated"] = row["invalidated"]
            m
        }
    }

    private fun roundView(id: UUID?): Map<String, Any?> {
        val r = fld.round(id)
        val m = mutableMapOf<String, Any?>()
        m["id"] = r.id
        m["projectId"] = r.projectId
        m["buildingId"] = r.buildingId
        m["roundNo"] = r.roundNo
        m["surveyType"] = r.surveyType
        m["evidenceMode"] = r.evidenceMode
        m["status"] = r.status
        m["completedAt"] = r.completedAt
        m["lastSeq"] = fld.maxSeq(id)
        m["zones"] = fld.zones(id).map { zoneView(it) }
        return m
    }

    /** 구역 도면 시트 요약(현장 앱이 그림 · 크기를 기기에 저장, 2026-12-03). 시트가 없거나 지워졌으면 null */
    private fun sheetView(sheetId: UUID?): Map<String, Any?>? {
        if (sheetId == null) {
            return null
        }
        val s = drawings.sheet(sheetId).orElse(null) ?: return null
        val m = mutableMapOf<String, Any?>()
        m["sheetId"] = s.sheetId
        m["title"] = s.title
        m["drawingKind"] = s.drawingKind
        m["versionNo"] = s.versionNo
        m["widthPx"] = s.widthPx
        m["heightPx"] = s.heightPx
        m["mimeType"] = s.mimeType
        m["sha256"] = s.sha256
        m["imagePath"] = if (s.versionId == null) null else "/api/v1/fac/drawings/" + s.sheetId + "/image"
        return m
    }

    private fun zoneView(z: Zone): MutableMap<String, Any?> {
        val m = mutableMapOf<String, Any?>()
        m["id"] = z.id
        m["roundId"] = z.roundId
        m["zoneName"] = z.name
        m["assigneeId"] = z.assigneeId
        m["floorNodeId"] = z.floorNodeId
        m["sheetId"] = z.sheetId
        m["sheet"] = sheetView(z.sheetId)
        m["status"] = z.status
        m["defectCount"] = fld.jdbc().queryForObject(
            "SELECT count(*) FROM fld.defect_current WHERE zone_id = ? AND status <> 'REMOVED'", Int::class.javaObjectType, z.id)
        return m
    }

    // ------------------------------------------------------------------ 구역 잠금 (FR-FLD-019, TC-FLD-011)

    /** GET /zones/{id}/lock-check — 회차 프로젝트 범위 확인 후 잠금 검증 사유(SEC-2026-10-19: 범위 검사 누락 수정) */
    @Transactional(readOnly = true)
    fun lockCheck(zoneId: UUID): List<Map<String, Any?>> {
        val z = fld.zone(zoneId)
        access.requireProject("fld:zone:lock", fld.round(z.roundId).projectId)
        return lockIssues(zoneId)
    }

    /**
     * 잠금 검증 사유(모두 모아 한 번에): 필수값 누락(DRAFT) · 미해결 충돌 · 미결 AI 제안 · 사진 미검증(REJECTED) ·
     * 승계 미지정 이전 결함(LINEAGE_CARRY_PENDING, 회차 마지막 구역일 때만 — [carryIssues]).
     * 승계 미지정은 `atom.fld.lineage.lock-requires-carry=false` 면 사유가 아니라 경고([lockWarnings])로 옮긴다.
     */
    fun lockIssues(zoneId: UUID?): List<Map<String, Any?>> {
        val issues = mutableListOf<Map<String, Any?>>()
        fld.jdbc().queryForList(
            """
            SELECT id, code, type_code FROM fld.defect_current WHERE zone_id = ? AND status = 'DRAFT' ORDER BY code
            """.trimIndent(),
            zoneId,
        ).forEach { d ->
            issues.add(issue("REQUIRED_MISSING", d["id"], d["code"] as String?,
                "필수 측정값 누락(FR-FLD-005) — 유형 " + d["type_code"]))
        }
        fld.jdbc().queryForList(
            """
            SELECT c.id, c.defect_id, c.field, d.code FROM fld.sync_conflict c
              LEFT JOIN fld.defect_current d ON d.id = c.defect_id
             WHERE c.zone_id = ? AND c.status = 'OPEN' ORDER BY c.created_at
            """.trimIndent(), zoneId,
        ).forEach { c ->
            val i = issue("OPEN_CONFLICT", c["defect_id"], c["code"] as String?,
                "미해결 동기화 충돌(FR-FLD-016): " + c["field"])
            i["conflictId"] = c["id"]
            issues.add(i)
        }
        fld.jdbc().queryForList(
            """
            SELECT id, code FROM fld.defect_current WHERE zone_id = ? AND status = 'AI_SUGGESTED' ORDER BY code
            """.trimIndent(),
            zoneId,
        ).forEach { d ->
            issues.add(issue("AI_SUGGESTION_PENDING", d["id"], d["code"] as String?, "AI 제안 미결정(BR-FLD-004)"))
        }
        fld.jdbc().queryForList(
            """
            SELECT p.id, d.id AS defect_id, d.code FROM fld.photo p JOIN fld.defect_current d ON d.id = p.defect_id
             WHERE d.zone_id = ? AND d.status <> 'REMOVED' AND p.upload_state = 'REJECTED' ORDER BY d.code
            """.trimIndent(), zoneId,
        ).forEach { p ->
            val i = issue("PHOTO_REJECTED", p["defect_id"], p["code"] as String?,
                "해시 불일치로 거부된 사진 재업로드 필요(BR-FLD-002)")
            i["photoId"] = p["id"]
            issues.add(i)
        }
        if (zoneId != null && lineagePolicy.lockRequiresCarry()) {
            issues.addAll(carryIssues(fld.zone(zoneId)))
        }
        return issues
    }

    /**
     * 잠금을 막지 않는 경고 — `atom.fld.lineage.lock-requires-carry=false` 일 때의 승계 미지정 항목(아니면 빈 목록).
     * lock-check 응답 `warnings` 에 쓴다(회차 프로젝트 범위 확인 후).
     */
    @Transactional(readOnly = true)
    fun lockWarnings(zoneId: UUID): List<Map<String, Any?>> {
        val z = fld.zone(zoneId)
        access.requireProject("fld:zone:lock", fld.round(z.roundId).projectId)
        return if (lineagePolicy.lockRequiresCarry()) listOf() else carryIssues(z)
    }

    /**
     * TC-FLD-011 "미지정 승계 0"(05 FSD B7.4 5) · BR-FLD-005): 직전 회차 결함마다 이번 회차에서 승계 상태(연결 또는 carry)가 있어야
     * 회차를 닫는다. carry 는 회차 단위이고 이전 결함은 이번 회차 구역에 속하지 않으므로(지난 회차 구역에 있다) 구역마다 막지 않고
     * **회차를 완료시키는 잠금(이 구역 말고 잠기지 않은 구역이 없을 때)** 에서만 본다 — 앞 구역들은 조사가 끝나는 대로 잠글 수 있고,
     * "미발견(DISAPPEARED)" 판단은 회차 전체 결함이 다 기록된 뒤에야 할 수 있기 때문이다. 동시 잠금은 lock() 의 회차 advisory
     * lock 으로 직렬화되어 마지막 잠금이 반드시 이 검사를 거친다.
     * 오래된 미해결(사용자 결정 2026-12-04): 직전보다 오래된 회차에서 접근 불가(INACCESSIBLE)로 남은 결함도 이번 회차에서 다시
     * 지정해야 한다 — 같은 kind 에 `stale = true` 로 싣는다. 끄는 설정 `atom.fld.lineage.lock-requires-carry`([FldLineageLockPolicy]).
     */
    private fun carryIssues(z: Zone): List<Map<String, Any?>> {
        val roundId = z.roundId ?: return listOf()
        val others: Int = fld.jdbc().queryForObject(
            "SELECT count(*) FROM fld.zone_assignment WHERE round_id = ? AND id <> ? AND status <> 'LOCKED'",
            Int::class.javaObjectType, roundId, z.id)!!
        if (others > 0) {
            return listOf()
        }
        val p = lineage.pendingCarry(roundId)
        val out = p.defects.map { d -> carryIssue(roundId, p.previousRoundId, d,
            "직전 회차 결함의 승계 상태 미지정(BR-FLD-005) — 회차 매칭에서 연결하거나 보수 · 미발견 · 접근 불가를 지정") }
        val stale = p.stalePending.map { d ->
            val i = carryIssue(roundId, p.previousRoundId, d,
                "오래된 미해결 결함(" + d["lastCarryRoundNo"] + "회차 접근 불가)의 승계 상태 재지정 필요(BR-FLD-005) — " +
                    "회차 매칭 '오래된 미해결' 에서 연결하거나 보수 · 미발견 · 접근 불가를 다시 지정")
            i["stale"] = true
            i["lastCarryRoundId"] = d["lastCarryRoundId"]
            i["lastCarryStatus"] = d["lastCarryStatus"]
            i
        }
        return out + stale
    }

    private fun carryIssue(roundId: UUID, previousRoundId: UUID?, d: Map<String, Any?>, message: String): MutableMap<String, Any?> {
        val i = issue("LINEAGE_CARRY_PENDING", d["defectId"], d["code"] as String?, message)
        i["roundId"] = roundId
        i["previousRoundId"] = previousRoundId
        i["typeCode"] = d["typeCode"]
        i["observedOn"] = d["observedOn"]
        i["memberCode"] = d["memberCode"]
        i["widthMm"] = d["widthMm"]
        i["stale"] = false
        return i
    }

    @Transactional
    fun lock(zoneId: UUID): Map<String, Any?> {
        val z = lockedRow(zoneId)
        val r = fld.round(z.roundId)
        access.requireProject("fld:zone:lock", r.projectId)
        if (z.locked()) {
            return withWarnings(zoneView(z), listOf())   // 멱등
        }
        fld.jdbc().queryForObject("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", Any::class.java,
            "fld.round:" + r.id)
        val issues = lockIssues(zoneId)
        if (!issues.isEmpty()) {
            val pending = issues.filter { it["kind"] == "LINEAGE_CARRY_PENDING" }
            // 승계 미지정만 남았으면 전용 코드(화면이 회차 매칭으로 보낸다), 다른 사유와 섞이면 기존 코드로 한 번에
            val e = if (pending.size == issues.size) {
                DomainException(FldErrors.LINEAGE_CARRY_PENDING,
                    "직전 회차 결함 " + pending.size + "건의 승계 상태가 정해지지 않아 회차를 닫을 수 없습니다(BR-FLD-005)")
                    .with("reason", "FLD_LINEAGE_CARRY_PENDING")
            } else {
                DomainException(FldErrors.ZONE_NOT_READY, "구역 잠금 조건 미충족 " + issues.size + "건")
                    .with("reason", "FLD_ZONE_NOT_READY")
            }
            e.with("issues", issues)
            if (pending.isNotEmpty()) {
                e.with("roundId", r.id).with("previousRoundId", pending.first()["previousRoundId"])
                    .with("carryPending", pending.size).with("staleOpen", pending.count { it["stale"] == true })
            }
            throw e
        }
        // 설정으로 승계 검사를 끈 경우: 미지정 목록은 경고로 돌려주고 감사 로그에 남긴다(BR-FLD-005 예외 기록)
        val warnings = if (lineagePolicy.lockRequiresCarry()) listOf() else carryIssues(z)
        val now = clock.instant()
        val me: UUID = actor.actorIdOrSystem()
        fld.jdbc().update("UPDATE fld.zone_assignment SET status = 'LOCKED', locked_at = ?, locked_by = ?, " +
            "version = version + 1 WHERE id = ?", Timestamp.from(now), me, zoneId)
        fld.jdbc().update("INSERT INTO fld.zone_lock_audit(id, zone_id, action, actor_id, at) VALUES (?, ?, 'LOCK', ?, ?)",
            UuidV7.next(), zoneId, me, Timestamp.from(now))
        val verified = systemEvents(r, z, "DefectVerified", null, me, now)
        outbox.publish(FldEvents.ZoneLocked(zoneId, r.id, r.projectId, z.name, verified))
        completeIfAllLocked(r, now)
        if (warnings.isNotEmpty()) {
            audit.append("FLD", AuditLog.Action.UPDATE, "ZoneLockLineageCarryBypass", zoneId, null,
                mapOf("roundId" to r.id, "previousRoundId" to warnings.first()["previousRoundId"],
                    "setting" to FldLineageLockPolicy.PROPERTY + "=false", "carryPending" to warnings.size,
                    "staleOpen" to warnings.count { it["stale"] == true }, "defectIds" to warnings.map { it["defectId"] }))
        }
        return withWarnings(zoneView(fld.zone(zoneId)), warnings)
    }

    private fun withWarnings(view: MutableMap<String, Any?>, warnings: List<Map<String, Any?>>): Map<String, Any?> {
        view["warnings"] = warnings
        return view
    }

    @Transactional
    fun unlock(zoneId: UUID, reason: String?): Map<String, Any?> {
        val z = lockedRow(zoneId)
        val r = fld.round(z.roundId)
        access.requireProject("fld:zone:lock", r.projectId)
        if (reason == null || reason.trimJava().length < 5) {
            throw DomainException(FldErrors.INVALID, "잠금 해제 사유(5자 이상) 필수(BR-FLD-009)")
        }
        if (!z.locked()) {
            throw DomainException(FldErrors.INVALID, "잠긴 구역이 아닙니다")
        }
        val now = clock.instant()
        val me: UUID = actor.actorIdOrSystem()
        fld.jdbc().update("UPDATE fld.zone_assignment SET status = 'IN_PROGRESS', locked_at = NULL, locked_by = NULL, " +
            "version = version + 1 WHERE id = ?", zoneId)
        fld.jdbc().update("INSERT INTO fld.zone_lock_audit(id, zone_id, action, reason, actor_id, at) " +
            "VALUES (?, ?, 'UNLOCK', ?, ?, ?)", UuidV7.next(), zoneId, reason.trimJava(), me, Timestamp.from(now))
        systemEvents(r, z, "DefectUnverified", reason.trimJava(), me, now)
        return zoneView(fld.zone(zoneId))
    }

    private fun lockedRow(zoneId: UUID): Zone {
        fld.one("구역", "SELECT id FROM fld.zone_assignment WHERE id = ? FOR UPDATE", zoneId)
        return fld.zone(zoneId)
    }

    /** 구역 결함(삭제 제외) 전체에 서버 이벤트(검수 · 검수 해제) — 결정적 opId(구역 · 결함 · 잠금 시각) */
    private fun systemEvents(r: Round, z: Zone, type: String, reason: String?, me: UUID, now: Instant): Int {
        val defects: List<UUID> = fld.jdbc().queryForList(
            "SELECT id FROM fld.defect_current WHERE zone_id = ? AND status <> 'REMOVED' ORDER BY code", UUID::class.java,
            z.id)
        for (d in defects) {
            val s = DefectState.replay(d, fld.events(d))
            val floor = s.fieldHlc("verified")
            val hlc: Hlc = if (floor == null || Hlc.compare(floor, Hlc(now.toEpochMilli(), 0, SyncService.SERVER_NODE).pack()) < 0)
                Hlc(now.toEpochMilli(), 0, SyncService.SERVER_NODE)
            else Hlc.parse(floor).successor(now.toEpochMilli(), SyncService.SERVER_NODE)
            val payload = fld.om().createObjectNode().put("zoneId", z.id.toString())
            if (reason != null) {
                payload.put("reason", reason)
            }
            val opId = UUID.nameUUIDFromBytes((type + ":" + d + ":" + now.toEpochMilli() + ":" + s.version())
                .toByteArray(StandardCharsets.UTF_8))
            val seq = fld.appendEvent(opId, d, r.id, z.id, type, payload, hlc.pack(), SyncService.SERVER_DEVICE, me,
                false, now)
            s.apply(StoredEvent(seq, opId, d, r.id, z.id, type, payload, hlc.pack(), SyncService.SERVER_DEVICE,
                me, false, now))
            fld.upsertProjection(s)
        }
        if (!defects.isEmpty()) {
            outbox.publish(FldEvents.DefectChanged(r.id, r.projectId, defects, -1, fld.maxSeq(r.id),
                defects.size))
        }
        return defects.size
    }

    /** 모든 구역이 잠기면 회차 완료 + fld.survey.completed 1회(completed_at 이 NULL 일 때만 — 해제 · 재잠금에도 다시 안 냄) */
    private fun completeIfAllLocked(r: Round, now: Instant) {
        val open: Int? = fld.jdbc().queryForObject(
            "SELECT count(*) FROM fld.zone_assignment WHERE round_id = ? AND status <> 'LOCKED'", Int::class.javaObjectType, r.id)
        if (open == null || open > 0) {
            return
        }
        val updated = fld.jdbc().update(
            """
            UPDATE fld.survey_round SET status = 'COMPLETED', completed_at = ?, ended_on = ?, version = version + 1
             WHERE id = ? AND completed_at IS NULL
            """.trimIndent(), Timestamp.from(now),
            Date.valueOf(LocalDate.ofInstant(now, SEOUL)), r.id,
        )
        if (updated == 1) {
            val zones = fld.zones(r.id).size
            val defects: Int? = fld.jdbc().queryForObject(
                "SELECT count(*) FROM fld.defect_current WHERE round_id = ? AND status <> 'REMOVED'", Int::class.javaObjectType,
                r.id)
            outbox.publish(FldEvents.SurveyCompleted(r.id, r.projectId, r.buildingId, r.roundNo,
                r.surveyType, zones, defects ?: 0, fld.maxSeq(r.id),
                LocalDate.ofInstant(now, SEOUL)))
        }
    }

    // ------------------------------------------------------------------ 결함 조회 · 이력

    fun defects(roundId: UUID, zoneId: UUID?): List<Map<String, Any?>> {
        val r = fld.round(roundId)
        access.requireProject("fld:defect:read", r.projectId)
        return fld.jdbc().queryForList(
            """
            SELECT id FROM fld.defect_current WHERE round_id = ? AND (?::uuid IS NULL OR zone_id = ?) ORDER BY code
            """.trimIndent(),
            UUID::class.java, roundId, zoneId, zoneId,
        ).map { defectView(it) }
    }

    fun defect(defectId: UUID): Map<String, Any?> {
        val row = fld.defectRow(defectId)
            .orElseThrow { DomainException(FldErrors.NOT_FOUND, "결함 없음: $defectId") }
        access.requireProject("fld:defect:read", fld.round(row["round_id"] as UUID?).projectId)
        return defectView(defectId)
    }

    internal fun defectView(id: UUID?): Map<String, Any?> {
        val d = fld.defectRow(id).orElseThrow()
        val m = mutableMapOf<String, Any?>()
        m["id"] = d["id"]
        m["roundId"] = d["round_id"]
        m["zoneId"] = d["zone_id"]
        m["code"] = d["code"]
        m["typeCode"] = d["type_code"]
        m["subtypeCode"] = d["subtype_code"]
        m["locationNodeId"] = d["location_node_id"]
        m["geomNorm"] = fld.tree(d["geom_norm"].toString())
        m["attrs"] = fld.tree(d["attrs"].toString())
        m["measureMeta"] = fld.tree(d["measure_meta"].toString())
        m["fieldHlc"] = fld.tree(d["field_hlc"].toString())
        m["versionVector"] = fld.tree(d["version_vector"].toString())
        m["photos"] = fld.tree(d["photos"].toString())
        m["voiceMemos"] = fld.tree(d["voice_memos"].toString())
        m["aiPending"] = d["ai_pending"]
        m["status"] = d["status"]
        m["removedReason"] = d["removed_reason"]
        m["version"] = d["version"]
        m["lastSeq"] = d["last_seq"]
        m["updatedAt"] = FldJdbc.inst(d["updated_at"])
        m["provisionalMeasurements"] = fld.jdbc().queryForList(
            """
            SELECT id, item, value, unit, method, equipment_id AS "equipmentId", calibration_reason AS "reason"
              FROM fld.measurement WHERE defect_id = ? AND provisional ORDER BY seq
            """.trimIndent(), id,
        )
        return m
    }

    /** FR-FLD-020: 이벤트 이력 + asOf(서버 수신 시각) 기준 상태 재현 */
    fun history(defectId: UUID, asOf: Instant?): Map<String, Any?> {
        val all = fld.events(defectId)
        if (all.isEmpty()) {
            throw DomainException(FldErrors.NOT_FOUND, "결함 없음: $defectId")
        }
        access.requireProject("fld:defect:read", fld.round(all[0].roundId).projectId)
        val events = if (asOf == null) all else fld.eventsAsOf(defectId, asOf)
        val s = DefectState.replay(defectId, events)
        val m = mutableMapOf<String, Any?>()
        m["defectId"] = defectId
        m["asOf"] = asOf
        m["events"] = events.map { SyncService.eventView(it) }
        val state = mutableMapOf<String, Any?>()
        state["exists"] = s.created()
        if (s.created()) {
            state["code"] = s.code()
            state["typeCode"] = s.typeCode()
            state["attrs"] = s.attrs()
            state["geomNorm"] = s.geomNorm()
            state["locationNodeId"] = s.locationNodeId()
            state["photos"] = s.attachedPhotos()
            state["status"] = s.status()
            state["version"] = s.version()
        }
        m["state"] = state
        return m
    }

    // ------------------------------------------------------------------ 재구축 (NFR-FLD-07, TC-FLD-013)

    /** 회차 프로젝션 덤프 해시(정렬 · 내용 열만) — 재구축 전후 비교 */
    fun projectionHash(roundId: UUID): String {
        val rows: List<String> = fld.jdbc().queryForList(
            """
            SELECT concat_ws('|', id, zone_id, code, location_node_id, sheet_id, sheet_version, type_code, subtype_code,
                             geom_norm::text, attrs::text, measure_meta::text, field_hlc::text, version_vector::text,
                             photos::text, voice_memos::text, ai_pending, status, removed_reason, version, last_seq,
                             created_by, created_device, updated_at)
              FROM fld.defect_current WHERE round_id = ? ORDER BY id
            """.trimIndent(), String::class.java, roundId,
        )
        return Hashing.sha256Hex(rows.joinToString("\n"))
    }

    @Transactional
    fun rebuild(roundId: UUID): Map<String, Any?> {
        val r = fld.round(roundId)
        fld.jdbc().queryForObject("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", Any::class.java,
            "fld.round:" + r.id)
        val before = projectionHash(roundId)
        val deleted = fld.jdbc().update("DELETE FROM fld.defect_current WHERE round_id = ?", roundId)
        val byDefect = mutableMapOf<UUID?, MutableList<StoredEvent>>()
        for (e in fld.roundEvents(roundId)) {
            byDefect.computeIfAbsent(e.defectId) { mutableListOf() }.add(e)
        }
        byDefect.forEach { (id, ev) -> fld.upsertProjection(DefectState.replay(id, ev)) }
        val m = mutableMapOf<String, Any?>()
        m["roundId"] = roundId
        m["deleted"] = deleted
        m["rebuilt"] = byDefect.size
        m["events"] = byDefect.values.sumOf { it.size }
        m["hashBefore"] = before
        m["hashAfter"] = projectionHash(roundId)
        return m
    }

    companion object {
        private val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")

        @JvmField
        internal val SURVEY_TYPES: Set<String> = setOf("REGULAR", "PRECISE_INSPECTION", "PRECISE_DIAGNOSIS", "ADJACENT_PRE",
            "ADJACENT_POST", "DEMOLITION")

        private fun str(ts: Any?): String? =
            if (ts is Timestamp) ts.toInstant().toString() else ts?.toString()

        private fun issue(kind: String, defectId: Any?, code: String?, message: String): MutableMap<String, Any?> {
            val m = mutableMapOf<String, Any?>()
            m["kind"] = kind
            m["defectId"] = defectId
            m["defectCode"] = code
            m["message"] = message
            return m
        }
    }
}
