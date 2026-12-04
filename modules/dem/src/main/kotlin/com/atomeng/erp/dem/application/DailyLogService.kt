@file:Suppress("PLATFORM_CLASS_MAPPED_TO_KOTLIN") // java.util.Map.of/List.of/Set.of — Java 와 같은 불변 · null 거부 의미 유지

package com.atomeng.erp.dem.application

import com.atomeng.common.core.text.isBlankJava
import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.common.evidence.HashChain
import com.atomeng.common.web.http.IfMatch
import com.atomeng.erp.dem.adapter.out.persistence.DemJdbc
import com.atomeng.erp.dem.api.DemEvents
import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.SerializationFeature
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
import java.sql.Timestamp
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.util.TreeMap
import java.util.UUID
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 감리일지 (FR-DEM-007, BR-DEM-005·006, A8 오프라인, 10-IMPL Step 4·5·7, TC-DEM-004·005).
 * - 업서트 키 (work_package, log_date, author) — 지정 감리자(ACTIVE)만, 감리자 공백이면 409
 * - 오프라인 동기화: `clientOpId` 필수. 같은 clientOpId 재전송 = 저장된 같은 응답(replayed=true), 재처리 0
 * - If-Match(선택) 불일치 412, 사진 필수 항목 PASS 에 사진 없음 422(BR-DEM-005), FAIL → 시정지시 자동 발행
 * - 서버 수신이 log_date 다음 날 00:00(KST) 이후면 late_sync. 이미 LOCKED 면 원문은 그대로 두고 Amendment 초안(PENDING) — 202
 * - 자동 잠금: 전일 이전 미잠금 일지 → 정규화 JSON(키 정렬 · 항목 seq 정렬 · 사진은 sha256 정렬 목록) SHA-256 + LOCKED
 */
@Service
class DailyLogService(
    private val dem: DemJdbc,
    private val supervisors: SupervisorService,
    private val rules: RuleParams,
    private val outbox: OutboxPublisher,
    private val audit: AuditLog,
    private val actor: CurrentActor,
    private val om: ObjectMapper,
    private val clock: Clock,
    private val access: DemAccess,
) {

    @JvmRecord
    data class ChecklistInput(val templateItemId: UUID?, val result: String?, val severity: String?, val note: String?,
                              val photoIds: List<UUID>?)

    @JvmRecord
    data class Upsert(val clientOpId: UUID?, val phaseCode: String?, val progressPct: Int?, val workersCount: Int?,
                      val weather: Map<String, Any?>?, val equipment: List<Map<String, Any?>>?,
                      val checklist: List<ChecklistInput>?, val remarks: String?, val deviceSignedAt: Instant?,
                      val submit: Boolean)

    /** httpStatus 200 · 202(잠금 후 도착 → Amendment 초안) */
    @JvmRecord
    data class Result(val httpStatus: Int, val version: Long, val body: MutableMap<String, Any?>?)

    private fun today(): LocalDate = LocalDate.now(clock.withZone(DemProjectService.SEOUL))

    // ------------------------------------------------------------------ 점검표 템플릿 (Step 4)

    /** 일지 작성일 기준 유효 템플릿(effective_from ≤ 날짜 중 최신 버전) */
    fun resolveTemplate(phaseCode: String?, on: LocalDate): MutableMap<String, Any?> {
        val t = dem.jdbc().queryForList("""
                SELECT id, phase_code, version_no, effective_from, legal_basis, approved_by FROM dem.checklist_template
                 WHERE phase_code = ? AND effective_from <= ? ORDER BY version_no DESC LIMIT 1""".trimIndent(), phaseCode,
            DemJdbc.d(on))
        if (t.isEmpty()) {
            throw DomainException(DemErrors.RULE_MISSING, "점검표 템플릿 없음: $phaseCode @$on")
                .with("reason", "DEM_TEMPLATE_MISSING")
        }
        val m = mutableMapOf<String, Any?>()
        m["id"] = t[0]["id"]
        m["phaseCode"] = t[0]["phase_code"]
        m["versionNo"] = t[0]["version_no"]
        m["effectiveFrom"] = DemJdbc.ld(t[0]["effective_from"])
        m["legalBasis"] = t[0]["legal_basis"]
        m["example"] = t[0]["approved_by"] == null
        val items = mutableListOf<Map<String, Any?>>()
        for (i in dem.jdbc().queryForList("""
                SELECT id, seq, title, photo_required, default_severity FROM dem.checklist_template_item
                 WHERE template_id = ? ORDER BY seq""".trimIndent(), t[0]["id"])) {
            val x = mutableMapOf<String, Any?>()
            x["id"] = i["id"]
            x["seq"] = i["seq"]
            x["title"] = i["title"]
            x["photoRequired"] = i["photo_required"]
            x["defaultSeverity"] = i["default_severity"]
            items.add(x)
        }
        m["items"] = items
        return m
    }

    // ------------------------------------------------------------------ 업서트 (Step 5 + A8 오프라인)

    @Transactional
    fun upsert(wpId: UUID, date: LocalDate, u: Upsert, expectedVersion: Long?): Result {
        val author = actor.actorIdOrSystem()
        if (u.clientOpId == null) {
            throw DomainException(DemErrors.INVALID, "clientOpId 필수(오프라인 동기화 멱등 키)")
        }
        // 같은 clientOpId 동시 재전송 직렬화 → 먼저 커밋된 결과를 그대로 재생
        dem.jdbc().queryForObject("SELECT 1 FROM (SELECT pg_advisory_xact_lock(hashtext(?))) l",
            Int::class.javaObjectType, "dem-op:" + u.clientOpId)
        val prior = dem.jdbc().queryForList("SELECT daily_log_id, http_status, response::text AS body, actor_id " +
            "FROM dem.sync_op WHERE client_op_id = ?", u.clientOpId)
        if (!prior.isEmpty()) {
            return replay(prior[0], author, wpId)
        }
        if (date.isAfter(today())) {
            throw DomainException(DemErrors.INVALID, "미래 날짜 일지는 작성할 수 없습니다: $date")
        }
        val wp = dem.one("업무 패키지", "SELECT supervisor_gap FROM dem.work_package WHERE id = ? AND deleted_at IS NULL",
            wpId)
        if (!supervisors.isActiveSupervisor(wpId, author, date)) {
            throw DomainException(DemErrors.NOT_ASSIGNED_SUPERVISOR, "이 업무 패키지 · 날짜의 지정 감리자가 아닙니다")
                .with("reason", "DEM_NOT_ASSIGNED_SUPERVISOR")
        }
        if (true == wp["supervisor_gap"]) {
            throw DomainException(DemErrors.SUPERVISOR_GAP,
                "감리자 공백(퇴사 · 자격 만료) — 대체 책임감리자 지정 전에는 일지를 작성할 수 없습니다")
                .with("reason", "DEM_SUPERVISOR_GAP")
        }
        val template = resolveTemplate(u.phaseCode, date)
        val templateId = template["id"] as UUID?
        val now = clock.instant()
        val created = dem.jdbc().update("""
                INSERT INTO dem.daily_log(id, work_package_id, log_date, author_id, template_id, phase_code,
                                          server_received_at, created_by, updated_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (work_package_id, log_date, author_id) DO NOTHING""".trimIndent(),
            UuidV7.next(), wpId, DemJdbc.d(date), author, templateId, u.phaseCode, Timestamp.from(now), author,
            author)
        val log = dem.one("감리일지", """
                SELECT id, status, version, content_sha256 FROM dem.daily_log
                 WHERE work_package_id = ? AND log_date = ? AND author_id = ? FOR UPDATE""".trimIndent(), wpId,
            DemJdbc.d(date), author)
        val logId = log["id"] as UUID?
        val version = (log["version"] as Number).toLong()
        if ("LOCKED" == log["status"]) {
            return lockedArrival(logId, version, log["content_sha256"] as String?, u, author, now)
        }
        if (expectedVersion != null && created == 0) {
            IfMatch.check(expectedVersion, version)
        }
        validateChecklist(templateId, wpId, u.checklist)

        val lateSync = !now.isBefore(date.plusDays(1).atStartOfDay(DemProjectService.SEOUL).toInstant())
        val wasSubmitted = "SUBMITTED" == log["status"]
        val status = if (u.submit || wasSubmitted) "SUBMITTED" else "DRAFT"
        val newVersion = if (created == 1) version else version + 1
        dem.jdbc().update("""
                UPDATE dem.daily_log SET template_id = ?, phase_code = ?, progress_pct = ?, workers_count = ?,
                       weather_json = ?::jsonb, equipment_json = ?::jsonb, remarks = ?, status = ?,
                       device_signed_at = coalesce(?, device_signed_at), server_received_at = ?, late_sync = ?,
                       updated_at = ?, updated_by = ?, version = ?
                 WHERE id = ?""".trimIndent(), templateId, u.phaseCode, u.progressPct, u.workersCount,
            dem.json(u.weather), dem.json(u.equipment), u.remarks, status, DemJdbc.ts(u.deviceSignedAt),
            Timestamp.from(now), lateSync, Timestamp.from(now), author, newVersion, logId)

        val orders = mutableListOf<Map<String, Any?>>()
        var failCount = 0
        for (c in u.checklist ?: listOf()) {
            val resultId = upsertResult(logId, c)
            if ("FAIL" == c.result) {
                failCount++
                val o = issueOrderIfAbsent(resultId, wpId, c, date)
                if (o != null) {
                    orders.add(o)
                }
            }
        }
        if (u.submit && !wasSubmitted) {
            outbox.publish(DemEvents.DailyLogSubmitted(logId, wpId, date, failCount, lateSync))
        }
        val body = view(logId)
        body["correctiveOrders"] = orders
        body["amendmentPending"] = false
        body["replayed"] = false
        body["warnings"] = if (lateSync) java.util.List.of("LATE_SYNC") else java.util.List.of<String>()
        record(u.clientOpId, logId, 200, body, author)
        return Result(200, newVersion, body)
    }

    private fun replay(prior: Map<String, Any?>, author: UUID, wpId: UUID): Result {
        if (author != prior["actor_id"]) {
            throw DomainException(DemErrors.INVALID, "clientOpId 가 다른 사용자의 작업에 이미 쓰였습니다")
        }
        val logId = prior["daily_log_id"] as UUID?
        if (logId != null) {
            val priorWp = dem.jdbc().queryForObject("SELECT work_package_id FROM dem.daily_log WHERE id = ?",
                UUID::class.java, logId)
            if (wpId != priorWp) {
                throw DomainException(DemErrors.INVALID, "clientOpId 가 다른 업무 패키지 일지에 이미 쓰였습니다")
            }
        }
        val stored = dem.tree(prior["body"] as String?)
        @Suppress("UNCHECKED_CAST") // Java 와 같은 raw LinkedHashMap 변환(저장된 응답 본문은 JSON 객체)
        val body = om.convertValue(stored, LinkedHashMap::class.java) as MutableMap<String, Any?>
        body["replayed"] = true
        val version = stored!!.path("version").asLong()
        return Result((prior["http_status"] as Number).toInt(), version, body)
    }

    /** 잠금 이후 도착한 동기화(B7.1 · TC-DEM-005): 원문 · 잠금 해시는 그대로, 자동 Amendment 초안(PENDING) → PM 확인 대기 */
    private fun lockedArrival(logId: UUID?, version: Long, sha: String?, u: Upsert, author: UUID, now: Instant): Result {
        val amendmentId = UuidV7.next()
        val proposed = mutableMapOf<String, Any?>()
        proposed["phaseCode"] = u.phaseCode
        proposed["progressPct"] = u.progressPct
        proposed["workersCount"] = u.workersCount
        proposed["weather"] = u.weather
        proposed["equipment"] = u.equipment
        proposed["checklist"] = u.checklist
        proposed["remarks"] = u.remarks
        proposed["deviceSignedAt"] = u.deviceSignedAt?.toString()
        proposed["serverReceivedAt"] = now.toString()
        dem.jdbc().update("""
                INSERT INTO dem.log_amendment(id, daily_log_id, field_path, old_value, new_value, reason, status,
                                              client_op_id, amended_by)
                VALUES (?, ?, '${'$'}', NULL, ?::jsonb, ?, 'PENDING', ?, ?)""".trimIndent(), amendmentId, logId,
            dem.json(proposed), "LATE_SYNC_AFTER_LOCK — 잠금 이후 도착한 오프라인 동기화(PM 확인 대기)", u.clientOpId, author)
        val body = view(logId)
        body["amendmentPending"] = true
        body["amendmentId"] = amendmentId
        body["contentSha256"] = sha
        body["correctiveOrders"] = java.util.List.of<Any>()
        body["replayed"] = false
        body["warnings"] = java.util.List.of("LOCKED_LOG_AMENDMENT_PENDING")
        record(u.clientOpId, logId, 202, body, author)
        return Result(202, version, body)
    }

    private fun record(clientOpId: UUID?, logId: UUID?, status: Int, body: Map<String, Any?>, actorId: UUID) {
        dem.jdbc().update("""
                INSERT INTO dem.sync_op(client_op_id, daily_log_id, op_kind, http_status, response, actor_id)
                VALUES (?, ?, 'DAILY_LOG_UPSERT', ?, ?::jsonb, ?)""".trimIndent(), clientOpId, logId, status,
            dem.json(body), actorId)
    }

    /** 항목 소속 · 사진 존재(같은 업무 패키지) · BR-DEM-005 사진 필수 */
    private fun validateChecklist(templateId: UUID?, wpId: UUID, inputs: List<ChecklistInput>?) {
        if (inputs == null || inputs.isEmpty()) {
            return
        }
        val photoRequired = hashMapOf<UUID?, Boolean?>()
        for (r in dem.jdbc().queryForList("SELECT id, photo_required FROM dem.checklist_template_item " +
            "WHERE template_id = ?", templateId)) {
            photoRequired[r["id"] as UUID?] = r["photo_required"] as Boolean?
        }
        val unknownItems = mutableListOf<UUID?>()
        val missingPhotos = mutableListOf<UUID?>()
        val photoIds = hashSetOf<UUID>()
        val seen = hashSetOf<UUID?>()
        for (c in inputs) {
            if (c.templateItemId == null || !photoRequired.containsKey(c.templateItemId)) {
                unknownItems.add(c.templateItemId)
                continue
            }
            if (!seen.add(c.templateItemId)) {
                throw DomainException(DemErrors.INVALID, "같은 점검 항목이 두 번 있습니다: ${c.templateItemId}")
            }
            val noPhoto = c.photoIds == null || c.photoIds.isEmpty()
            if ("PASS" == c.result && photoRequired[c.templateItemId]!! && noPhoto) {
                missingPhotos.add(c.templateItemId)
            }
            if (c.photoIds != null) {
                photoIds.addAll(c.photoIds)
            }
        }
        if (!unknownItems.isEmpty()) {
            throw DomainException(DemErrors.INVALID, "템플릿에 없는 점검 항목 %d건".format(unknownItems.size))
                .with("invalidItems", unknownItems)
        }
        if (!missingPhotos.isEmpty()) {
            throw DomainException(DemErrors.PHOTO_REQUIRED,
                "사진 필수 항목 %d건에 사진이 없습니다(BR-DEM-005)".format(missingPhotos.size))
                .with("reason", "DEM_PHOTO_REQUIRED").with("invalidItems", missingPhotos)
        }
        if (!photoIds.isEmpty()) {
            val known = dem.jdbc().queryForList("SELECT id FROM dem.evidence_photo WHERE work_package_id = ? " +
                "AND id = ANY(?::uuid[])", UUID::class.java, wpId, DemJdbc.uuidArray(photoIds))
            if (known.size != photoIds.size) {
                val unknown = HashSet(photoIds)
                known.forEach { unknown.remove(it) }
                throw DomainException(DemErrors.INVALID, "이 업무 패키지에 등록되지 않은 증거 사진 %d건(사진 먼저 동기화)"
                    .format(unknown.size)).with("unknownPhotoIds", unknown.stream().sorted().toList())
            }
        }
    }

    private fun upsertResult(logId: UUID?, c: ChecklistInput): UUID? {
        val id = dem.jdbc().queryForObject("""
                INSERT INTO dem.checklist_result(id, daily_log_id, template_item_id, result, severity, note)
                VALUES (?, ?, ?, ?, ?, ?)
                ON CONFLICT (daily_log_id, template_item_id) DO UPDATE
                   SET result = EXCLUDED.result, severity = EXCLUDED.severity, note = EXCLUDED.note
                RETURNING id""".trimIndent(), UUID::class.java, UuidV7.next(), logId, c.templateItemId, c.result,
            c.severity, c.note)
        dem.jdbc().update("DELETE FROM dem.checklist_photo WHERE checklist_result_id = ?", id)
        if (c.photoIds != null) {
            for (p in LinkedHashSet(c.photoIds)) {
                dem.jdbc().update("INSERT INTO dem.checklist_photo(checklist_result_id, evidence_photo_id) VALUES (?, ?)",
                    id, p)
            }
        }
        return id
    }

    /** FAIL → 시정지시 CO-YYYY-NNNN, 기한 = 심각도별 rule CO_DUE_HOURS, CRITICAL → 작업중지 요청 표시 */
    private fun issueOrderIfAbsent(resultId: UUID?, wpId: UUID, c: ChecklistInput, date: LocalDate): Map<String, Any?>? {
        val existing = dem.jdbc().queryForObject(
            "SELECT count(*) FROM dem.corrective_order WHERE checklist_result_id = ?", Int::class.javaObjectType,
            resultId)
        if (existing != null && existing > 0) {
            return null
        }
        val severity = c.severity ?: dem.jdbc().queryForObject(
            "SELECT default_severity FROM dem.checklist_template_item WHERE id = ?", String::class.java, c.templateItemId)
        if (c.severity == null) {
            dem.jdbc().update("UPDATE dem.checklist_result SET severity = ? WHERE id = ?", severity, resultId)
        }
        val hours = rules.get("CO_DUE_HOURS", date).path(severity).asInt(48)
        val now = clock.instant()
        val due = now.plus(Duration.ofHours(hours.toLong()))
        val stop = "CRITICAL" == severity
        val id = UuidV7.next()
        val no = dem.nextCode("CO", LocalDate.ofInstant(now, DemProjectService.SEOUL).year)
        val by = actor.actorIdOrSystem()
        dem.jdbc().update("""
                INSERT INTO dem.corrective_order(id, checklist_result_id, order_no, severity, due_at, stop_work_requested,
                                                 created_by, updated_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)""".trimIndent(), id, resultId, no, severity, Timestamp.from(due), stop,
            by, by)
        outbox.publish(DemEvents.CorrectiveOrderIssued(id, no, wpId, severity, due, stop))
        val m = mutableMapOf<String, Any?>()
        m["orderNo"] = no
        m["severity"] = severity
        m["dueAt"] = due
        m["stopWorkRequested"] = stop
        return m
    }

    fun view(logId: UUID?): MutableMap<String, Any?> {
        val r = dem.one("감리일지", """
                SELECT id, work_package_id, log_date, author_id, template_id, phase_code, progress_pct, workers_count,
                       weather_json::text AS weather, equipment_json::text AS equipment, remarks, status, device_signed_at,
                       server_received_at, late_sync, locked_at, content_sha256, version
                  FROM dem.daily_log WHERE id = ?""".trimIndent(), logId)
        val m = mutableMapOf<String, Any?>()
        m["id"] = r["id"]
        m["workPackageId"] = r["work_package_id"]
        m["logDate"] = DemJdbc.ld(r["log_date"])!!.toString()
        m["authorId"] = r["author_id"]
        m["templateId"] = r["template_id"]
        m["phaseCode"] = r["phase_code"]
        m["progressPct"] = r["progress_pct"]
        m["workersCount"] = r["workers_count"]
        m["weather"] = dem.tree(r["weather"] as String?)
        m["equipment"] = dem.tree(r["equipment"] as String?)
        m["remarks"] = r["remarks"]
        m["status"] = r["status"]
        m["deviceSignedAt"] = str(DemJdbc.inst(r["device_signed_at"]))
        m["serverReceivedAt"] = str(DemJdbc.inst(r["server_received_at"]))
        m["lateSync"] = r["late_sync"]
        m["lockedAt"] = str(DemJdbc.inst(r["locked_at"]))
        m["contentSha256"] = r["content_sha256"]
        m["version"] = (r["version"] as Number).toLong()
        val results = mutableListOf<Map<String, Any?>>()
        for (c in dem.jdbc().queryForList("""
                SELECT cr.id, cr.template_item_id, i.seq, i.title, cr.result, cr.severity, cr.note,
                       (SELECT array_agg(cp.evidence_photo_id::text ORDER BY cp.evidence_photo_id)
                          FROM dem.checklist_photo cp WHERE cp.checklist_result_id = cr.id)::text AS photos,
                       co.order_no
                  FROM dem.checklist_result cr JOIN dem.checklist_template_item i ON i.id = cr.template_item_id
                  LEFT JOIN dem.corrective_order co ON co.checklist_result_id = cr.id
                 WHERE cr.daily_log_id = ? ORDER BY i.seq""".trimIndent(), logId)) {
            val x = mutableMapOf<String, Any?>()
            x["id"] = c["id"]
            x["templateItemId"] = c["template_item_id"]
            x["seq"] = c["seq"]
            x["title"] = c["title"]
            x["result"] = c["result"]
            x["severity"] = c["severity"]
            x["note"] = c["note"]
            val photos = c["photos"] as String?
            x["photoIds"] = if (photos == null) java.util.List.of<String>()
            else java.util.List.of(*javaSplit(photos.substring(1, photos.length - 1)))
            x["correctiveOrderNo"] = c["order_no"]
            results.add(x)
        }
        m["checklist"] = results
        return m
    }

    /**
     * GET /daily-logs/{id}([read]) 범위 검사(보안 검토 2026-10-19: 경로 id 로 다른 프로젝트 · 다른 고객사 일지 열람 차단).
     * PROJECT 범위는 투입 인원 외에 일지 작성자 · 해당 패키지 지정 감리자도 허용(직접 작성 · 담당하는 일지).
     */
    private fun requireReadScope(logId: UUID) {
        val r = dem.one("감리일지", """
                SELECT l.author_id, l.work_package_id, w.project_id
                  FROM dem.daily_log l JOIN dem.work_package w ON w.id = l.work_package_id WHERE l.id = ?""".trimIndent(),
            logId)
        val wp = r["work_package_id"] as UUID?
        val author = r["author_id"] as UUID?
        access.requireProject("dem:supervision-log:read", r["project_id"] as UUID?) { emp ->
            emp == author || true == dem.jdbc().queryForObject("""
                        SELECT EXISTS (SELECT 1 FROM dem.supervisor_assignment
                                        WHERE work_package_id = ? AND employee_id = ? AND status = 'ACTIVE')""".trimIndent(),
                Boolean::class.javaObjectType, wp, emp)
        }
    }

    /** 원문 + 정정 이력 + 유효 뷰(APPLIED 정정을 순서대로 최상위 필드에 적용) */
    fun read(logId: UUID): MutableMap<String, Any?> {
        requireReadScope(logId)
        return detail(logId)
    }

    fun detail(logId: UUID?): MutableMap<String, Any?> {
        val m = view(logId)
        val amendments = mutableListOf<Map<String, Any?>>()
        val effective = LinkedHashMap<String, Any?>(canonicalView(logId))
        for (a in dem.jdbc().queryForList("""
                SELECT a.id, a.field_path, a.old_value::text AS old_value, a.new_value::text AS new_value, a.reason,
                       CASE WHEN a.status = 'APPLIED' THEN 'APPLIED'
                            WHEN d.decision = 'APPROVED' THEN 'APPLIED'
                            WHEN d.decision = 'REJECTED' THEN 'REJECTED'
                            ELSE 'PENDING' END AS status,
                       a.status AS requested_status, a.amended_by, a.amended_at,
                       d.decided_by, d.decided_at, d.note AS decision_note
                  FROM dem.log_amendment a LEFT JOIN dem.log_amendment_decision d ON d.amendment_id = a.id
                 WHERE a.daily_log_id = ? ORDER BY a.amended_at, a.id""".trimIndent(),
            logId)) {
            val x = mutableMapOf<String, Any?>()
            x["id"] = a["id"]
            x["fieldPath"] = a["field_path"]
            x["oldValue"] = dem.tree(a["old_value"] as String?)
            x["newValue"] = dem.tree(a["new_value"] as String?)
            x["reason"] = a["reason"]
            x["status"] = a["status"]
            x["amendedBy"] = a["amended_by"]
            x["amendedAt"] = str(DemJdbc.inst(a["amended_at"]))
            // DEM-03(b): 본인 일지 정정 · 잠금 후 동기화는 요청(PENDING) → 다른 사람의 승인(APPROVED → 유효 뷰 반영)
            x["request"] = "PENDING" == a["requested_status"]
            x["decidedBy"] = a["decided_by"]
            x["decidedAt"] = str(DemJdbc.inst(a["decided_at"]))
            x["decisionNote"] = a["decision_note"]
            amendments.add(x)
            if ("APPLIED" == a["status"]) {
                effective[a["field_path"] as String] = dem.tree(a["new_value"] as String?)
            }
        }
        m["amendments"] = amendments
        m["effective"] = effective
        return m
    }

    // ------------------------------------------------------------------ 자동 잠금 · Amendment (Step 7)

    /** 정규화 뷰 — 키 정렬 · 점검 항목 seq 정렬 · 사진은 sha256 정렬 목록(사진 교체 위변조 방지) */
    internal fun canonicalView(logId: UUID?): MutableMap<String, Any?> {
        val r = dem.one("감리일지", """
                SELECT id, work_package_id, log_date, author_id, template_id, phase_code, progress_pct, workers_count,
                       weather_json::text AS weather, equipment_json::text AS equipment, remarks, device_signed_at
                  FROM dem.daily_log WHERE id = ?""".trimIndent(), logId)
        val m: MutableMap<String, Any?> = TreeMap()
        m["id"] = r["id"]!!.toString()
        m["workPackageId"] = r["work_package_id"]!!.toString()
        m["logDate"] = DemJdbc.ld(r["log_date"])!!.toString()
        m["authorId"] = r["author_id"]!!.toString()
        m["templateId"] = r["template_id"]!!.toString()
        m["phaseCode"] = r["phase_code"]
        m["progressPct"] = if (r["progress_pct"] == null) null else (r["progress_pct"] as Number).toInt()
        m["workersCount"] = if (r["workers_count"] == null) null else (r["workers_count"] as Number).toInt()
        m["weather"] = plain(r["weather"] as String?)
        m["equipment"] = plain(r["equipment"] as String?)
        m["remarks"] = r["remarks"]
        m["deviceSignedAt"] = str(DemJdbc.inst(r["device_signed_at"]))
        val items = mutableListOf<Map<String, Any?>>()
        for (c in dem.jdbc().queryForList("""
                SELECT cr.id, i.seq, cr.template_item_id, cr.result, cr.severity, cr.note,
                       (SELECT array_agg(p.sha256 ORDER BY p.sha256) FROM dem.checklist_photo cp
                          JOIN dem.evidence_photo p ON p.id = cp.evidence_photo_id
                         WHERE cp.checklist_result_id = cr.id)::text AS shas
                  FROM dem.checklist_result cr JOIN dem.checklist_template_item i ON i.id = cr.template_item_id
                 WHERE cr.daily_log_id = ? ORDER BY i.seq""".trimIndent(), logId)) {
            val x: MutableMap<String, Any?> = TreeMap()
            x["seq"] = (c["seq"] as Number).toInt()
            x["templateItemId"] = c["template_item_id"]!!.toString()
            x["result"] = c["result"]
            x["severity"] = c["severity"]
            x["note"] = c["note"]
            val shas = c["shas"] as String?
            x["photoSha256"] = if (shas == null) java.util.List.of<String>()
            else java.util.List.of(*javaSplit(shas.substring(1, shas.length - 1)))
            items.add(x)
        }
        m["checklist"] = items
        return m
    }

    private fun plain(json: String?): Any? = if (json == null) null else om.convertValue(dem.tree(json), Any::class.java)

    /** 정규화 JSON 문자열(키 정렬 — 중첩 Map 포함) */
    fun canonicalJson(logId: UUID?): String {
        try {
            return CANONICAL.writeValueAsString(canonicalView(logId))
        } catch (e: JsonProcessingException) {
            throw IllegalStateException(e)
        }
    }

    /** BR-DEM-006: today(KST) 이전 날짜의 미잠금 일지 전부 잠금(미제출 DRAFT 도 잠금 — PM 알림 대상 표시) */
    @Transactional
    fun lockDue(): Int {
        val today = today()
        var n = 0
        for (r in dem.jdbc().queryForList("""
                SELECT id, work_package_id, log_date, status FROM dem.daily_log
                 WHERE log_date < ? AND status <> 'LOCKED' AND deleted_at IS NULL
                 ORDER BY log_date, id FOR UPDATE SKIP LOCKED""".trimIndent(), DemJdbc.d(today))) {
            val id = r["id"] as UUID?
            val sha = HashChain.sha256(ByteArrayInputStream(canonicalJson(id).toByteArray(StandardCharsets.UTF_8)))
            dem.jdbc().update("""
                    UPDATE dem.daily_log SET status = 'LOCKED', locked_at = ?, content_sha256 = ?, updated_at = now(),
                           version = version + 1 WHERE id = ?""".trimIndent(), Timestamp.from(clock.instant()), sha, id)
            val submitted = "SUBMITTED" == r["status"]
            outbox.publish(DemEvents.DailyLogLocked(id, r["work_package_id"] as UUID?, DemJdbc.ld(r["log_date"]),
                sha, submitted))
            n++
        }
        return n
    }

    /**
     * 잠금 일지 정정 — 원문(daily_log)은 그대로, 정정 행(append-only)만 추가.
     * 보안 검토 2026-10-19 DEM-03(b): 본인(일지 작성자) 정정은 즉시 적용하지 않고 정정 요청(PENDING)으로 남긴다 →
     * 다른 사람이 [decideAmendment] 로 승인해야 유효 뷰에 반영. 남의 일지 정정은 승인 권한자
     * (dem:supervision-log:approve — PM · EXEC)만 즉시 적용, 그 외(감리자 ENG)는 403.
     * DEM-02: 범위 = 투입 인원 또는 일지 작성자 본인.
     */
    @Transactional
    fun amend(logId: UUID, fieldPath: String?, newValue: Any?, reason: String?): MutableMap<String, Any?> {
        val log = dem.one("감리일지", """
                SELECT l.status, l.author_id, w.project_id FROM dem.daily_log l
                  JOIN dem.work_package w ON w.id = l.work_package_id WHERE l.id = ? FOR UPDATE OF l""".trimIndent(), logId)
        val author = log["author_id"] as UUID?
        access.requireProject("dem:log-amendment:create", log["project_id"] as UUID?) { emp -> emp == author }
        if ("LOCKED" != log["status"]) {
            throw DomainException(DemErrors.INVALID, "잠금 전 일지는 Amendment 대신 일지 업서트로 고칩니다")
                .with("reason", "DEM_LOG_NOT_LOCKED")
        }
        if (!amendable(fieldPath)) {
            throw DomainException(DemErrors.INVALID, "정정할 수 없는 필드: $fieldPath").with("allowed",
                AMENDABLE.stream().sorted().toList())
        }
        if (reason == null || reason.isBlankJava()) {
            throw DomainException(DemErrors.INVALID, "정정 사유 필수")
        }
        val oldValue = canonicalView(logId)[fieldPath]
        val by = actor.actorIdOrSystem()
        val own = by == author
        if (!own && !access.hasPermission("dem:supervision-log:approve")) {
            throw DomainException(DemErrors.AMENDMENT_NOT_ALLOWED,
                "남의 감리일지는 승인 권한자만 정정합니다 — 감리자는 자기 일지 정정 요청만 올릴 수 있습니다")
                .with("reason", "DEM_AMENDMENT_NOT_ALLOWED")
        }
        val status = if (own) "PENDING" else "APPLIED"
        val id = UuidV7.next()
        dem.jdbc().update("""
                INSERT INTO dem.log_amendment(id, daily_log_id, field_path, old_value, new_value, reason, status, amended_by)
                VALUES (?, ?, ?, ?::jsonb, ?::jsonb, ?, ?, ?)""".trimIndent(), id, logId, fieldPath, dem.json(oldValue),
            dem.json(newValue), reason, status, by)
        audit.append("DEM", AuditLog.Action.UPDATE, "daily-log-amendment", logId, java.util.Map.of("field", fieldPath),
            java.util.Map.of("amendmentId", id, "reason", reason, "status", status))
        val body = detail(logId)
        body["amendmentId"] = id
        body["amendmentStatus"] = status
        return body
    }

    /**
     * DEM-03(b) 정정 요청 승인 · 반려: POST /daily-logs/{logId}/amendments/{amendmentId}:approve | :reject.
     * 권한 dem:supervision-log:approve(PM 투입 프로젝트 · EXEC 전체). 결정자 ≠ 요청자 · ≠ 일지 작성자(403 DEM-403-003),
     * 대기(PENDING · 결정 없음) 요청만(409 DEM-409-009). 잠금 후 동기화 초안(fieldPath '$')은 전체 덮어쓰기라 승인하지 않고
     * 반려만 한다(필드별 정정으로 다시 올림 — 422).
     */
    @Transactional
    fun decideAmendment(logId: UUID, amendmentId: UUID, approve: Boolean, note: String?): MutableMap<String, Any?> {
        val log = dem.one("감리일지", """
                SELECT l.author_id, w.project_id FROM dem.daily_log l
                  JOIN dem.work_package w ON w.id = l.work_package_id WHERE l.id = ?""".trimIndent(), logId)
        access.requireProject("dem:supervision-log:approve", log["project_id"] as UUID?, null)
        val a = dem.one("정정 요청", """
                SELECT id, field_path, status, amended_by FROM dem.log_amendment
                 WHERE id = ? AND daily_log_id = ? FOR UPDATE""".trimIndent(), amendmentId, logId)
        val decided = dem.jdbc().queryForObject(
            "SELECT count(*) FROM dem.log_amendment_decision WHERE amendment_id = ?", Int::class.javaObjectType,
            amendmentId)
        if ("PENDING" != a["status"] || (decided != null && decided > 0)) {
            throw DomainException(DemErrors.AMENDMENT_NOT_PENDING, "대기 중인 정정 요청이 아닙니다")
                .with("reason", "DEM_AMENDMENT_NOT_PENDING")
        }
        val by = actor.actorIdOrSystem()
        if (by == a["amended_by"] || by == log["author_id"]) {
            throw DomainException(DemErrors.SOD_VIOLATION, "정정 요청자 · 일지 작성자는 그 정정을 승인 · 반려할 수 없습니다")
                .with("reason", "DEM_SOD_VIOLATION")
        }
        if (approve && !amendable(a["field_path"] as String?)) {
            throw DomainException(DemErrors.INVALID, "잠금 후 동기화 초안은 승인할 수 없습니다 — 필드별 정정으로 다시 올리세요")
                .with("reason", "DEM_AMENDMENT_NOT_FIELD")
        }
        if (!approve && (note == null || note.isBlankJava())) {
            throw DomainException(DemErrors.INVALID, "반려 사유 필수")
        }
        val decision = if (approve) "APPROVED" else "REJECTED"
        dem.jdbc().update("""
                INSERT INTO dem.log_amendment_decision(amendment_id, decision, note, decided_by) VALUES (?, ?, ?, ?)""".trimIndent(),
            amendmentId, decision, note, by)
        audit.append("DEM", if (approve) AuditLog.Action.APPROVE else AuditLog.Action.UPDATE, "daily-log-amendment",
            logId, java.util.Map.of("amendmentId", amendmentId, "status", "PENDING"),
            java.util.Map.of("decision", decision))
        return detail(logId)
    }

    companion object {
        private val CANONICAL: ObjectMapper = ObjectMapper()
            .configure(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS, true)

        @JvmField
        val AMENDABLE: Set<String> = java.util.Set.of("phaseCode", "progressPct", "workersCount", "weather",
            "equipment", "remarks", "checklist")

        private fun str(i: Instant?): String? = i?.toString()

        private val COMMA: java.util.regex.Pattern = java.util.regex.Pattern.compile(",")

        /** Java `String.split(",")` 와 같은 결과(끝 빈 문자열 제거, 일치 없으면 원문 1개) */
        private fun javaSplit(s: String): Array<String> = COMMA.split(s)

        /** Java `Set.of(..).contains(null)` 처럼 null 이면 NPE — 원래 의미 그대로 */
        private fun amendable(f: String?): Boolean {
            val s: Set<String?> = AMENDABLE
            return s.contains(f)
        }
    }
}
