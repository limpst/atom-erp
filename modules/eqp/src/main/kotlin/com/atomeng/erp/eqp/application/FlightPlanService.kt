package com.atomeng.erp.eqp.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.CoreErrors
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.core.util.Hashing
import com.atomeng.common.evidence.CsvSafety
import com.atomeng.common.evidence.MediaSniffer
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.erp.core.api.AttachmentIngestApi
import com.atomeng.erp.core.api.AttachmentReadApi
import com.atomeng.erp.eqp.adapter.out.persistence.EqpJdbc
import com.atomeng.erp.eqp.api.FlightPlanEvents
import com.atomeng.erp.eqp.application.port.PilotQualificationPort
import com.atomeng.erp.eqp.domain.FlightPlanRules
import com.atomeng.erp.eqp.domain.FlightPlanRules.Action
import com.atomeng.erp.eqp.domain.FlightPlanRules.Status
import com.fasterxml.jackson.core.type.TypeReference
import com.fasterxml.jackson.databind.ObjectMapper
import java.math.BigDecimal
import java.math.RoundingMode
import java.sql.Date
import java.sql.Timestamp
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 드론 비행계획 · 승인 (Notion 설계 아이디어 G "드론 점검 파이프라인" 1단계, V0064).
 * 등록(DRAFT) → 관할 기관 비행승인 입력(기존 eqp.flight_approval 행 생성 — 외부 API 호출 없음) → 사전 검사
 * ([FlightPlanRules.evaluate]: 조종자 자격 · 보험 · 기체 검교정 · 관할 승인 · 고도 · 예약 · 반출) → 제출(SUBMITTED) →
 * 내부 승인(APPROVED, 승인자 ≠ 작성자 · 조종자) / 반려 → 비행 기록(기존 [DroneService.logFlight] — 실제 비행 시간 · 경로 ·
 * 로그 파일 첨부) → COMPLETED + `eqp.flight-plan.completed`(AIP 영상 프레임 위치 계산용 경로).
 * 범위: 쓰기 · 승인은 PROJECT(투입 인원) — [EqpAccess]. 모든 전이는 flight_plan_event(append-only) + 감사 로그.
 */
@Service
class FlightPlanService(
    private val eqp: EqpJdbc,
    private val drones: DroneService,
    private val pilots: PilotQualificationPort,
    private val validity: CalibrationValidityService,
    private val attachments: AttachmentReadApi,
    private val ingest: AttachmentIngestApi,
    private val outbox: OutboxPublisher,
    private val audit: AuditLog,
    private val actor: CurrentActor,
    private val om: ObjectMapper,
    private val access: EqpAccess,
    private val flightRules: FlightRuleService,
) {

    @JvmRecord
    data class Create(
        val equipmentId: UUID?,
        val projectId: UUID?,
        val siteName: String?,
        val facilityId: UUID?,
        val facilityName: String?,
        val purpose: String?,
        val plannedFrom: Instant?,
        val plannedTo: Instant?,
        val maxAltM: BigDecimal?,
        val area: List<DoubleArray>?,
        val pilotId: UUID?,
        val reservationId: UUID?,
    )

    @JvmRecord
    data class Authority(
        val authorityName: String?,
        val approvalNo: String?,
        val validFrom: Instant?,
        val validTo: Instant?,
        val photoPermitNo: String?,
    )

    @JvmRecord
    data class Record(
        val startedAt: Instant?,
        val endedAt: Instant?,
        val track: List<DoubleArray>?,
        val maxAltM: BigDecimal?,
        val rawLogAttachmentId: UUID?,
    )

    // ------------------------------------------------------------------ 등록 · 조회

    @Transactional
    fun create(c: Create): Map<String, Any?> {
        access.requireProject(WRITE, c.projectId)
        val by = actor.actorIdOrSystem()
        drones.profile(c.equipmentId)   // 드론 프로필(보험 · MTOW)이 있는 UAV 만 — 없으면 404
        if (c.plannedFrom == null || c.plannedTo == null || !c.plannedTo.isAfter(c.plannedFrom)) {
            throw DomainException(EqpErrors.INVALID, "계획 일시 오류(종료 > 시작)")
        }
        if (c.area == null || c.area.size < 3 || c.area.any { it.size < 2 }) {
            throw DomainException(EqpErrors.INVALID, "비행 구역은 [lng, lat] 꼭짓점 3개 이상")
        }
        if (c.maxAltM == null || c.maxAltM.signum() <= 0) {
            throw DomainException(EqpErrors.INVALID, "계획 최대 고도(m)는 0보다 커야 합니다")
        }
        if (c.reservationId != null) {
            val r = eqp.jdbc().queryForList("SELECT equipment_id, project_id FROM eqp.reservation WHERE id = ?",
                c.reservationId)
            if (r.isEmpty() || r[0]["equipment_id"] != c.equipmentId || r[0]["project_id"] != c.projectId) {
                throw DomainException(EqpErrors.INVALID, "연결할 예약은 같은 기체 · 같은 프로젝트의 예약이어야 합니다")
            }
        }
        val id = UuidV7.next()
        eqp.jdbc().update(
            """
            INSERT INTO eqp.flight_plan(id, equipment_id, project_id, site_name, facility_id, facility_name, purpose,
                   planned_from, planned_to, max_alt_m, area, pilot_id, reservation_id, created_by)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?)
            """.trimIndent(),
            id, c.equipmentId, c.projectId, c.siteName?.trim(), c.facilityId, c.facilityName?.trim(), c.purpose,
            Timestamp.from(c.plannedFrom), Timestamp.from(c.plannedTo), c.maxAltM, json(c.area), c.pilotId ?: by,
            c.reservationId, by)
        event(id, "CREATE", null, Status.DRAFT, by, null)
        val view = get(id)
        audit.append("EQP", AuditLog.Action.CREATE, "flight-plan", id, null, summary(view))
        return view
    }

    fun list(projectId: UUID?, status: String?, equipmentId: UUID?): List<Map<String, Any?>> =
        eqp.jdbc().queryForList(
            """
            SELECT p.id, p.equipment_id, e.code AS equipment_code, d.registration_no, p.project_id, p.site_name,
                   p.facility_name, p.planned_from, p.planned_to, p.max_alt_m, p.pilot_id, p.status,
                   p.authority_approval_no, p.flight_log_id, p.version, p.created_at
              FROM eqp.flight_plan p
              JOIN eqp.equipment e ON e.id = p.equipment_id
              JOIN eqp.drone_profile d ON d.equipment_id = p.equipment_id
             WHERE (?::uuid IS NULL OR p.project_id = ?) AND (?::text IS NULL OR p.status = ?)
               AND (?::uuid IS NULL OR p.equipment_id = ?)
             ORDER BY p.planned_from DESC, p.id DESC LIMIT 500
            """.trimIndent(),
            projectId, projectId, status, status, equipmentId, equipmentId,
        ).map { camel(it) }

    /** 단건 뷰: 계획 + 사전 검사(지금 값으로 다시 계산) + 이력 + 비행 기록 요약 */
    fun get(id: UUID?): Map<String, Any?> {
        val p = row(id, false)
        val v = camel(p)
        v.remove("area")
        v["area"] = points(p["area"]?.toString())
        v["lastCheck"] = p["last_check"]?.let { om.readTree(it.toString()) }
        val checks = checks(p)
        v["checks"] = checks.map { checkView(it) }
        v["checksPass"] = FlightPlanRules.passes(checks)
        v["allowedActions"] = Action.entries.filter { FlightPlanRules.next(status(p), it) != null }.map { it.name }
        v["events"] = eqp.jdbc().queryForList(
            "SELECT action, from_status, to_status, actor_id, detail::text AS detail, at FROM eqp.flight_plan_event " +
                "WHERE plan_id = ? ORDER BY id", id,
        ).map { e ->
            val m = camel(e)
            m["detail"] = e["detail"]?.let { om.readTree(it.toString()) }
            m
        }
        v["flightLog"] = (p["flight_log_id"] as UUID?)?.let { flightLog(it) }
        return v
    }

    fun checksOf(id: UUID?): List<Map<String, Any?>> = checks(row(id, false)).map { checkView(it) }

    // ------------------------------------------------------------------ 관할 기관 승인 · 상태 전이

    /** 관할 기관 비행승인 입력(외부 API 호출 없음) → eqp.flight_approval 1행(계획의 구역 · 고도) + 계획에 연결 */
    @Transactional
    fun enterAuthority(id: UUID?, a: Authority): Map<String, Any?> {
        val p = row(id, true)
        access.requireProject(WRITE, p["project_id"] as UUID?)
        val to = transition(p, Action.ENTER_AUTHORITY)
        if (a.approvalNo.isNullOrBlank() || a.validFrom == null || a.validTo == null || !a.validTo.isAfter(a.validFrom)) {
            throw DomainException(EqpErrors.INVALID, "관할 기관 승인번호 · 기간(종료 > 시작)이 필요합니다")
        }
        val alt = (p["max_alt_m"] as BigDecimal).setScale(0, RoundingMode.CEILING).toInt()
        val approval = drones.addApproval(p["equipment_id"] as UUID?, DroneService.Approval(p["project_id"] as UUID?,
            a.approvalNo.trim(), points(p["area"]?.toString()), alt, a.validFrom, a.validTo, a.photoPermitNo))
        val by = actor.actorIdOrSystem()
        eqp.jdbc().update(
            """
            UPDATE eqp.flight_plan SET authority_name = ?, authority_approval_no = ?, authority_valid_from = ?,
                   authority_valid_to = ?, photo_permit_no = ?, flight_approval_id = ?, version = version + 1,
                   updated_at = now() WHERE id = ?
            """.trimIndent(),
            a.authorityName, a.approvalNo.trim(), Timestamp.from(a.validFrom), Timestamp.from(a.validTo), a.photoPermitNo,
            approval["id"], id)
        event(id, "AUTHORITY", status(p), to, by, mapOf("approvalNo" to a.approvalNo.trim(),
            "authorityName" to a.authorityName, "flightApprovalId" to approval["id"]))
        audit.append("EQP", AuditLog.Action.UPDATE, "flight-plan", id, summary(camel(p)), summary(get(id)))
        return get(id)
    }

    /** 제출 — 사전 검사 BLOCK 실패가 있으면 409 EQP-409-013(+ checks) */
    @Transactional
    fun submit(id: UUID?): Map<String, Any?> {
        val p = row(id, true)
        access.requireProject(WRITE, p["project_id"] as UUID?)
        val to = transition(p, Action.SUBMIT)
        val checks = requirePass(p)
        val by = actor.actorIdOrSystem()
        eqp.jdbc().update(
            """
            UPDATE eqp.flight_plan SET status = ?, submitted_by = ?, submitted_at = now(), last_check = ?::jsonb,
                   decided_by = NULL, decided_at = NULL, decision_reason = NULL, version = version + 1, updated_at = now()
             WHERE id = ?
            """.trimIndent(), to.name, by, json(checks.map { checkView(it) }), id)
        event(id, "SUBMIT", status(p), to, by, null)
        return get(id)
    }

    /** 내부 승인 — 승인자 ≠ 작성자 · 조종자(403 EQP-403-006), 승인 시점에 검사 다시(409 EQP-409-013) */
    @Transactional
    fun approve(id: UUID?): Map<String, Any?> {
        val p = row(id, true)
        access.requireProject(APPROVE, p["project_id"] as UUID?)
        val to = transition(p, Action.APPROVE)
        val by = actor.actorIdOrSystem()
        if (by == p["created_by"] || by == p["pilot_id"]) {
            throw DomainException(EqpErrors.FLIGHT_PLAN_SELF_APPROVAL, "비행계획 작성자 · 조종자는 승인할 수 없습니다(4-eyes)")
        }
        val checks = requirePass(p)
        eqp.jdbc().update(
            """
            UPDATE eqp.flight_plan SET status = ?, decided_by = ?, decided_at = now(), last_check = ?::jsonb,
                   version = version + 1, updated_at = now() WHERE id = ?
            """.trimIndent(), to.name, by, json(checks.map { checkView(it) }), id)
        event(id, "APPROVE", status(p), to, by, null)
        audit.append("EQP", AuditLog.Action.APPROVE, "flight-plan", id, mapOf("status" to status(p).name),
            mapOf("status" to to.name))
        return get(id)
    }

    @Transactional
    fun reject(id: UUID?, reason: String?): Map<String, Any?> {
        val p = row(id, true)
        access.requireProject(APPROVE, p["project_id"] as UUID?)
        val to = transition(p, Action.REJECT)
        if (reason == null || reason.trim().length < 2) {
            throw DomainException(EqpErrors.INVALID, "반려 사유(2자 이상)가 필요합니다")
        }
        val by = actor.actorIdOrSystem()
        eqp.jdbc().update(
            """
            UPDATE eqp.flight_plan SET status = ?, decided_by = ?, decided_at = now(), decision_reason = ?,
                   version = version + 1, updated_at = now() WHERE id = ?
            """.trimIndent(), to.name, by, reason.trim(), id)
        event(id, "REJECT", status(p), to, by, mapOf("reason" to reason.trim()))
        return get(id)
    }

    @Transactional
    fun cancel(id: UUID?, reason: String?): Map<String, Any?> {
        val p = row(id, true)
        access.requireProject(WRITE, p["project_id"] as UUID?)
        val to = transition(p, Action.CANCEL)
        val by = actor.actorIdOrSystem()
        eqp.jdbc().update("UPDATE eqp.flight_plan SET status = ?, version = version + 1, updated_at = now() WHERE id = ?",
            to.name, id)
        event(id, "CANCEL", status(p), to, by, mapOf("reason" to reason))
        return get(id)
    }

    // ------------------------------------------------------------------ 비행 기록

    /**
     * 승인된 계획의 실제 비행 기록 — 기존 [DroneService.logFlight](보험 · 조종자 자격 · 구역 이탈 · 승인 기간, 조종자 = 요청자)
     * 를 그대로 쓰고, 계획을 COMPLETED 로 바꾼 뒤 `eqp.flight-plan.completed`(경로 포함)를 같은 트랜잭션에 발행한다.
     * 로그 파일은 core 첨부(소유자 EQP · FLIGHT_PLAN · 이 계획)만 연결할 수 있다.
     */
    @Transactional
    fun recordFlight(id: UUID?, r: Record): Map<String, Any?> {
        val p = row(id, true)
        access.requireProject(WRITE, p["project_id"] as UUID?)
        val to = transition(p, Action.RECORD_FLIGHT)
        if (r.rawLogAttachmentId != null) {
            val a = attachments.find(r.rawLogAttachmentId).orElse(null)
            if (a == null || a.ownerModule != EqpAttachmentOwnerResolver.MODULE ||
                a.ownerType != EqpAttachmentOwnerResolver.OWNER_TYPE || a.ownerId != id
            ) {
                throw DomainException(EqpErrors.INVALID, "비행 로그 파일은 이 비행계획에 올린 첨부여야 합니다")
            }
        }
        val equipmentId = p["equipment_id"] as UUID?
        val logged = drones.logFlight(equipmentId, DroneService.Flight(p["project_id"] as UUID?,
            p["flight_approval_id"] as UUID?, p["pilot_id"] as UUID?, r.startedAt, r.endedAt, r.track, r.maxAltM,
            r.rawLogAttachmentId))
        val logId = logged["flightLogId"] as UUID?
        val by = actor.actorIdOrSystem()
        eqp.jdbc().update(
            "UPDATE eqp.flight_plan SET status = ?, flight_log_id = ?, version = version + 1, updated_at = now() WHERE id = ?",
            to.name, logId, id)
        event(id, "RECORD_FLIGHT", status(p), to, by, mapOf("flightLogId" to logId, "warnings" to logged["warnings"]))
        outbox.publish(FlightPlanEvents.FlightPlanCompleted(id, logId, p["project_id"] as UUID?, equipmentId,
            p["pilot_id"] as UUID?, p["site_name"] as String?, p["facility_name"] as String?, r.startedAt, r.endedAt,
            logged["maxAltM"] as BigDecimal?, r.track))
        val view = LinkedHashMap(get(id))
        view["warnings"] = logged["warnings"]
        return view
    }

    /**
     * 비행 로그 파일(PDF · 이미지 · CSV · DAT) 서버 경유 적재 — core 첨부 파이프라인(해시 재계산 · 형식 확인 · WORM · 체인 = 계획).
     * dev 저장소의 presign URL 은 local:// 라 화면이 직접 PUT 할 수 없어서 둔 경로. 트랜잭션 밖에서 부른다(core 규칙).
     *
     * CSV(2026-12-03 묶음 L): 화면이 보낸 원본 해시를 먼저 확인한 뒤 UTF-8 · CP949 를 판별해 UTF-8 로 바꾸고, 수식으로 읽힐 칸
     * (= + - @ 로 시작, 숫자 제외)에 작은따옴표를 붙여 저장한다([CsvSafety]). 저장본 해시는 서버가 다시 계산하고, 원본 해시 · 문자셋 ·
     * 바꾼 칸 수를 응답에 남긴다. DAT 는 확장자 .dat · 20 MiB 상한 · 실행 파일 · 압축 · 숨은 HTML 거부(core 가 검사)로 그대로 저장한다.
     */
    fun attachLog(id: UUID?, fileName: String?, mimeType: String?, sha256: String?, bytes: ByteArray): Map<String, Any?> {
        val p = row(id, false)
        access.requireProject(WRITE, p["project_id"] as UUID?)
        val st = status(p)
        if (st != Status.APPROVED && st != Status.COMPLETED) {
            throw DomainException(EqpErrors.STATE, "비행 로그는 승인된 계획에만 올릴 수 있습니다: $st").with("status", st.name)
        }
        if (bytes.isEmpty() || bytes.size > LOG_MAX_BYTES) {
            throw DomainException(EqpErrors.INVALID, "비행 로그 파일은 1 ~ $LOG_MAX_BYTES 바이트")
        }
        var body = bytes
        var claimed = sha256?.lowercase()
        val csv = linkedMapOf<String, Any?>()
        if (MediaSniffer.normalize(mimeType) == MediaSniffer.CSV) {
            if (!MediaSniffer.allowedFor(MediaSniffer.PURPOSE_EQP_FLIGHT_LOG, mimeType, fileName)) {
                throw DomainException(CoreErrors.ATTACHMENT_MEDIA_TYPE, "CSV 비행 로그는 확장자가 .csv 여야 합니다")
                    .with("reason", "NOT_ALLOWED")
            }
            val original = Hashing.sha256Hex(bytes)
            if (original != claimed) {
                throw DomainException(CoreErrors.ATTACHMENT_HASH_MISMATCH, "서버 재계산 SHA-256 이 화면 해시와 다릅니다(전송 손상 의심)")
            }
            val text = MediaSniffer.decodeText(bytes)
                ?: throw DomainException(CoreErrors.ATTACHMENT_MEDIA_TYPE, "CSV 가 텍스트(UTF-8 · CP949)가 아닙니다")
                    .with("reason", "NOT_TEXT")
            val safe = CsvSafety.neutralize(text.second)
            body = safe.text.toByteArray(Charsets.UTF_8)
            claimed = Hashing.sha256Hex(body)
            csv["originalSha256"] = original
            csv["charset"] = text.first
            csv["neutralizedCells"] = safe.cells
        }
        val stored = body
        val r = ingest.ingest(AttachmentIngestApi.IngestCommand(fileName ?: "flight-log", mimeType, stored.size.toLong(),
            claimed, null, EqpAttachmentOwnerResolver.MODULE, EqpAttachmentOwnerResolver.OWNER_TYPE, id, id)) {
            java.io.ByteArrayInputStream(stored)
        }
        val out = linkedMapOf<String, Any?>("attachmentId" to r.attachmentId, "sha256" to r.sha256, "sizeBytes" to stored.size)
        out.putAll(csv)
        return out
    }

    // ------------------------------------------------------------------ 내부

    private fun checks(p: Map<String, Any?>): List<FlightPlanRules.Check> {
        val equipmentId = p["equipment_id"] as UUID
        val projectId = p["project_id"] as UUID
        val from = (p["planned_from"] as Timestamp).toInstant()
        val to = (p["planned_to"] as Timestamp).toInstant()
        val fromDay = LocalDate.ofInstant(from, EquipmentService.SEOUL)
        val toDay = LocalDate.ofInstant(to, EquipmentService.SEOUL)
        val profile = drones.profile(equipmentId)
        val pilot: Pair<String, String?> = try {
            val q = pilots.check(p["pilot_id"] as UUID?, profile["mtow_kg"] as BigDecimal?, fromDay)
            Pair(if (q?.status == PilotQualificationPort.Status.VALID) "VALID" else "INVALID", q?.detail)
        } catch (ex: RuntimeException) {
            Pair("UNAVAILABLE", null)   // 조회 장애 = Fail-closed(BR-EQP-007)
        }
        val pilotStatus = pilot.first
        val pilotDetail = pilot.second
        val ins = (profile["insurance_expires_on"] as Date?)?.toLocalDate()
        val insCovers: Boolean? = ins?.let { !it.isBefore(toDay) }
        val insDetail = if (ins == null) "기체 보험 미등록" else "보험 만료일 $ins / 비행 마지막 날 $toDay"
        val v1 = validity.validate(equipmentId, fromDay, projectId)
        val v2 = if (toDay == fromDay) v1 else validity.validate(equipmentId, toDay, projectId)
        val calOk = v1.valid && v2.valid
        val calDetail = if (calOk) "기체 사용 가능(${v1.basis}${v1.validUntil?.let { " · 유효 $it 까지" } ?: ""})"
        else "기체 사용 불가: ${(if (!v1.valid) v1.reason else v2.reason) ?: "무효"}"
        val reservationId = p["reservation_id"] as UUID?
        var resOk = false
        var resDetail: String? = null
        if (reservationId != null) {
            val rows = eqp.jdbc().queryForList(
                """
                SELECT status, lower(period) AS from_day, upper(period) - 1 AS to_day,
                       (equipment_id = ? AND project_id = ? AND status IN ('CONFIRMED','IN_USE')
                        AND period @> daterange(?::date, ?::date, '[]')) AS ok
                  FROM eqp.reservation WHERE id = ?
                """.trimIndent(), equipmentId, projectId, Date.valueOf(fromDay), Date.valueOf(toDay), reservationId)
            if (rows.isNotEmpty()) {
                resOk = true == rows[0]["ok"]
                resDetail = "예약 ${rows[0]["from_day"]} ~ ${rows[0]["to_day"]} · ${rows[0]["status"]}" +
                    if (resOk) "" else " — 확정(CONFIRMED · IN_USE) 상태로 계획 기간을 포함해야 함"
            }
        }
        val out: Int = eqp.jdbc().queryForObject(
            "SELECT count(*) FROM eqp.checkout WHERE equipment_id = ? AND project_id = ? AND in_at IS NULL",
            Int::class.java, equipmentId, projectId) ?: 0
        val alt = flightRules.find(FlightRuleService.ALTITUDE_APPROVAL_M, fromDay)   // 계획 시작일(KST)에 유효한 행
        return FlightPlanRules.evaluate(FlightPlanRules.Inputs(from, to, p["max_alt_m"] as BigDecimal, alt?.valueNum,
            pilotStatus, pilotDetail, insCovers, insDetail, calOk, calDetail, p["authority_approval_no"] as String?,
            (p["authority_valid_from"] as Timestamp?)?.toInstant(), (p["authority_valid_to"] as Timestamp?)?.toInstant(),
            reservationId != null, resOk, resDetail, out > 0, alt?.sourceArticle, alt?.verified == true))
    }

    private fun requirePass(p: Map<String, Any?>): List<FlightPlanRules.Check> {
        val checks = checks(p)
        if (!FlightPlanRules.passes(checks)) {
            throw DomainException(EqpErrors.FLIGHT_PLAN_CHECK_FAILED, "사전 검사 실패: " +
                checks.filter { it.level == FlightPlanRules.Level.BLOCK && !it.ok }.joinToString(", ") { it.code })
                .with("checks", checks.map { checkView(it) })
        }
        return checks
    }

    private fun transition(p: Map<String, Any?>, action: Action): Status {
        val from = status(p)
        return FlightPlanRules.next(from, action)
            ?: throw DomainException(EqpErrors.STATE, "비행계획 상태 전이 불가: $from → $action")
                .with("status", from.name).with("action", action.name)
    }

    private fun status(p: Map<String, Any?>): Status = Status.valueOf(p["status"] as String)

    private fun row(id: UUID?, forUpdate: Boolean): Map<String, Any?> {
        val rows = eqp.jdbc().queryForList(
            "SELECT * FROM eqp.flight_plan WHERE id = ?" + if (forUpdate) " FOR UPDATE" else "", id)
        if (rows.isEmpty()) {
            throw DomainException(EqpErrors.NOT_FOUND, "비행계획 없음: $id")
        }
        return rows[0]
    }

    private fun flightLog(logId: UUID): Map<String, Any?>? {
        val rows = eqp.jdbc().queryForList(
            """
            SELECT id, started_at, ended_at, max_alt_m, out_of_area, outside_approval_period, raw_log_attachment_id,
                   pilot_id, round(extract(epoch FROM (ended_at - started_at)) / 60.0, 1) AS actual_minutes
              FROM eqp.flight_log WHERE id = ?
            """.trimIndent(), logId)
        return if (rows.isEmpty()) null else camel(rows[0])
    }

    private fun event(planId: UUID?, action: String, from: Status?, to: Status, by: UUID, detail: Map<String, Any?>?) {
        eqp.jdbc().update(
            "INSERT INTO eqp.flight_plan_event(plan_id, action, from_status, to_status, actor_id, detail) " +
                "VALUES (?, ?, ?, ?, ?, ?::jsonb)",
            planId, action, from?.name, to.name, by, if (detail == null) null else json(detail))
    }

    private fun points(text: String?): List<DoubleArray> =
        if (text == null) listOf() else om.readValue(text, POINTS)

    private fun json(o: Any?): String = om.writeValueAsString(o)

    companion object {
        const val READ = "eqp:flight-plan:read"
        const val WRITE = "eqp:flight-plan:write"
        const val APPROVE = "eqp:flight-plan:approve"
        const val LOG_MAX_BYTES = 20 * 1024 * 1024

        private val POINTS: TypeReference<List<DoubleArray>> = object : TypeReference<List<DoubleArray>>() {}

        private fun checkView(c: FlightPlanRules.Check): Map<String, Any?> =
            linkedMapOf("code" to c.code, "level" to c.level.name, "ok" to c.ok, "detail" to c.detail)

        private fun summary(v: Map<String, Any?>): Map<String, Any?> =
            v.filterKeys { it in setOf("id", "status", "equipmentId", "projectId", "siteName", "plannedFrom",
                "plannedTo", "maxAltM", "pilotId", "authorityApprovalNo") }

        /** snake_case 행 → camelCase 뷰(jsonb 는 문자열 그대로 — 필요한 곳은 호출자가 파싱) */
        private fun camel(row: Map<String, Any?>): MutableMap<String, Any?> {
            val out = LinkedHashMap<String, Any?>()
            for ((k, v) in row) {
                val sb = StringBuilder()
                var up = false
                for (ch in k) {
                    if (ch == '_') {
                        up = true
                    } else {
                        sb.append(if (up) ch.uppercaseChar() else ch)
                        up = false
                    }
                }
                out[sb.toString()] = if (v != null && v.javaClass.name == "org.postgresql.util.PGobject") v.toString() else v
            }
            return out
        }
    }
}
