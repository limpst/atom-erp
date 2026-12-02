package com.atomeng.erp.fcd.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.core.text.isBlankJava
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.erp.fcd.api.FcdEvents
import com.atomeng.erp.fcd.domain.casework.CaseMachine
import com.atomeng.erp.fcd.domain.features.HolidayCalendar
import com.atomeng.erp.fcd.domain.scoring.RiskCombiner
import java.math.BigDecimal
import java.sql.Date
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.util.Objects
import java.util.UUID
import java.util.regex.Pattern
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.ResultSetExtractor
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 케이스(소명) 워크플로 (설계 A6.2 · BR-FCD-010/011/014/016/018, Python `casework.py` 이식).
 * - 케이스는 판정 전 "확인이 필요한 사용"으로만 표현(F12) — 시스템은 판정하지 않는다
 * - 쪼개기(R-SPLIT · R-SPLIT-MULTI) 적중 거래는 같은 묶음(split_group) · 사용자 단위 1케이스
 * - 소명 기한 = 생성일 + 영업일 5일, 기한 초과 → OVERDUE (부서장 알림 대상)
 * - 이해충돌: 판정자는 거래 사용자 본인 · 그 정산 결재자가 아니어야 하고 AUDITOR · EXEC 여야 한다
 * - 부당(MISUSE · MINOR_VIOLATION) 판정 + 이미 전기된 정산 라인 → `fcd.expense.reversed`(환수, BR-FCD-016)
 */
@Service
class CaseService(
    private val jdbc: JdbcTemplate,
    private val outbox: OutboxPublisher,
    private val audit: AuditLog,
    private val holidays: HolidayCalendar,
    private val expenses: ExpenseService,
    private val clock: Clock,
) {

    private fun today(): LocalDate = LocalDate.now(clock.withZone(SEOUL))

    /** 검토 대상 거래(점수 내림차순)로 케이스 생성 — 이미 케이스가 있는 거래는 제외 */
    @Transactional
    fun openFor(txnIds: List<UUID>, reasonPrefix: String?, auditSample: Boolean): List<UUID> {
        val grouped = mutableMapOf<String, MutableList<Map<String, Any?>>>()
        val opened = mutableListOf<UUID>()
        for (tid in txnIds) {
            val exists: Int? = jdbc.queryForObject(
                "SELECT count(*) FROM fcd.case_txn WHERE txn_id = ?", Int::class.javaObjectType, tid,
            )
            if (exists != null && exists > 0) {
                continue
            }
            val l: List<Map<String, Any?>> = jdbc.queryForList(
                """
                SELECT t.id, t.employee_id, t.risk_score, r.features->'tx'->>'split_group' AS split_group,
                       r.hits::text AS hits, r.reasons::text AS reasons
                  FROM fcd.txn t
                  JOIN LATERAL (SELECT * FROM fcd.risk_score rs WHERE rs.txn_id = t.id ORDER BY rs.scored_at DESC, rs.id DESC
                                 LIMIT 1) r ON true
                 WHERE t.id = ?
                """.trimIndent(),
                tid,
            )
            if (l.isEmpty()) {
                continue
            }
            val r = l[0]
            val split = SPLIT_RULES.stream().anyMatch { code -> Objects.toString(r["hits"]).contains("\"" + code + "\"") }
            val grp = if (split) r["split_group"] as String? else null
            if (grp != null) {
                grouped.computeIfAbsent(grp + "|" + r["employee_id"]) { mutableListOf() }.add(r)
                continue
            }
            opened.add(
                newCase(
                    java.util.List.of(tid), r["employee_id"] as UUID?, (r["risk_score"] as Number).toInt(),
                    reason(reasonPrefix, r["reasons"] as String?), auditSample,
                ),
            )
        }
        for (items in grouped.values) {
            items.sortWith { a, b -> Integer.compare((b["risk_score"] as Number).toInt(), (a["risk_score"] as Number).toInt()) }
            val top = items[0]
            opened.add(
                newCase(
                    items.map { x -> x["id"] as UUID }, top["employee_id"] as UUID?,
                    (top["risk_score"] as Number).toInt(), reason(reasonPrefix, top["reasons"] as String?),
                    auditSample,
                ),
            )
        }
        return opened
    }

    private fun newCase(txnIds: List<UUID>, subject: UUID?, score: Int, reason: String, auditSample: Boolean): UUID {
        val id = UuidV7.next()
        val today = today()
        val n: Long = jdbc.queryForObject("SELECT nextval('fcd.case_no_seq')", Long::class.javaObjectType)!!
        val caseNo = String.format("FCD-%d-%06d", today.year, n)
        val grade = RiskCombiner.gradeCode(score)
        jdbc.update(
            """
            INSERT INTO fcd.fcd_case(id, case_no, status, grade, score, subject_employee_id, opened_reason, due_on,
                                     audit_sample, suspension_candidate)
            VALUES (?, ?, 'OPEN', ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent(),
            id, caseNo, grade, score, subject, reason,
            Date.valueOf(holidays.addBusinessDays(today, 5)), auditSample, score >= 80,
        )
        for (t in txnIds) {
            jdbc.update("INSERT INTO fcd.case_txn(case_id, txn_id) VALUES (?, ?)", id, t)
        }
        event(
            id, null, "open", "OPEN", UUID.nameUUIDFromBytes("SYSTEM".toByteArray(java.nio.charset.StandardCharsets.UTF_8)),
            reason,
        )
        outbox.publish(FcdEvents.CaseOpened(id, caseNo, txnIds, grade, score, subject, auditSample))
        return id
    }

    private fun event(caseId: UUID, from: String?, ev: String, to: String, actor: UUID?, note: String?) {
        jdbc.update(
            "INSERT INTO fcd.case_event(id, case_id, from_status, event, to_status, actor_id, note) VALUES (?, ?, ?, ?, ?, ?, ?)",
            UuidV7.next(), caseId, from, ev, to, actor, note,
        )
    }

    @JvmRecord
    internal data class CaseRow(val id: UUID, val caseNo: String?, val status: String?, val subject: UUID?, val auditSample: Boolean)

    private fun lock(id: UUID): CaseRow {
        val c: CaseRow? = jdbc.query(
            "SELECT id, case_no, status, subject_employee_id, audit_sample FROM fcd.fcd_case WHERE id = ? " +
                "FOR UPDATE",
            ResultSetExtractor { rs ->
                if (rs.next()) {
                    CaseRow(
                        rs.getObject(1, UUID::class.java), rs.getString(2),
                        rs.getString(3), rs.getObject(4, UUID::class.java), rs.getBoolean(5),
                    )
                } else {
                    null
                }
            },
            id,
        )
        if (c == null) {
            throw DomainException(FcdErrors.NOT_FOUND, "케이스 없음: $id")
        }
        return c
    }

    private fun fire(c: CaseRow, ev: String, actor: UUID?, note: String?): String {
        val next: String = CaseMachine.next(c.status!!, ev).orElseThrow {
            DomainException(FcdErrors.STATE, "케이스 상태 " + c.status + " 에서 '" + ev + "' 불가")
        }
        jdbc.update("UPDATE fcd.fcd_case SET status = ?, version = version + 1 WHERE id = ?", next, c.id)
        event(c.id, c.status, ev, next, actor, note)
        return next
    }

    /** 소명 요청 — 푸시 본문 최소화(B8.3): 금액 · 가맹점 · "확인 필요" 만 */
    @Transactional
    fun requestExplanation(id: UUID, actor: UUID?): Map<String, Any?> {
        val c = lock(id)
        fire(c, "request", actor, null)
        val push = mutableMapOf<String, Any?>()
        push["to"] = c.subject
        push["title"] = "법인카드 사용 확인 요청"
        push["body"] = "확인이 필요한 사용이 있습니다. 앱에서 소명해 주세요."
        push["caseNo"] = c.caseNo
        push["due"] = jdbc.queryForObject("SELECT due_on FROM fcd.fcd_case WHERE id = ?", Date::class.java, id)!!.toString()
        return push
    }

    @Transactional
    fun submitExplanation(id: UUID, author: UUID, purpose: String?, text: String?, attendeesJson: String?): Map<String, Any?> {
        val c = lock(id)
        if (author != c.subject) {
            throw DomainException(FcdErrors.NOT_OWNER, "소명은 본인만 제출할 수 있습니다")
        }
        jdbc.update(
            """
            INSERT INTO fcd.explanation(id, case_id, author_id, purpose_code, text, attendees)
            VALUES (?, ?, ?, ?, ?, ?::jsonb)
            """.trimIndent(),
            UuidV7.next(), id, author, purpose, text, attendeesJson,
        )
        val next = fire(c, "submit", author, null)
        return java.util.Map.of("caseNo", c.caseNo, "status", next)
    }

    @Transactional
    fun requestSupplement(id: UUID, actor: UUID?, note: String?): Map<String, Any?> {
        val c = lock(id)
        return java.util.Map.of("status", fire(c, "request_supplement", actor, note))
    }

    @Transactional
    fun escalate(id: UUID, actor: UUID?): Map<String, Any?> {
        val c = lock(id)
        return java.util.Map.of("status", fire(c, "escalate", actor, null))
    }

    /** 이해충돌 검사 (BR-FCD-018, TC-FCD-025) */
    internal fun checkConflict(c: CaseRow, reviewer: UUID, roles: Set<String>) {
        if (reviewer == c.subject) {
            throw DomainException(FcdErrors.CONFLICT_OF_INTEREST, "BR-FCD-018: 본인 거래 케이스는 판정할 수 없습니다")
        }
        if (c.subject != null) {
            val approver: Int? = jdbc.queryForObject(
                "SELECT count(*) FROM fcd.expense_report WHERE employee_id = ? AND approved_by = ?",
                Int::class.javaObjectType, c.subject, reviewer,
            )
            if (approver != null && approver > 0) {
                throw DomainException(FcdErrors.CONFLICT_OF_INTEREST, "BR-FCD-018: 결재선 상위자는 판정할 수 없습니다")
            }
        }
        if (roles.stream().noneMatch { r -> r == "AUDITOR" || r == "EXEC" }) {
            throw DomainException(FcdErrors.CONFLICT_OF_INTEREST, "판정은 AUDITOR · EXEC 권한 필요")
        }
    }

    @Transactional
    fun resolve(
        id: UUID, reviewer: UUID, roles: Set<String>, label: String?, reason: String?, recoveryAmount: BigDecimal?,
    ): Map<String, Any?> {
        if (!CaseMachine.LABELS.contains(label!!)) {
            throw DomainException(FcdErrors.INVALID, "label: " + CaseMachine.LABELS)
        }
        val c = lock(id)
        checkConflict(c, reviewer, roles)
        val next = fire(c, CaseMachine.resolveEvent(label), reviewer, reason)
        jdbc.update(
            """
            UPDATE fcd.fcd_case SET label = ?, resolution = ?, resolved_by = ?, resolved_at = now(), recovery_amount = ?
             WHERE id = ?
            """.trimIndent(),
            label, reason, reviewer, if ("MISUSE" == label) recoveryAmount else null, id,
        )
        val txns: List<UUID> = jdbc.query("SELECT txn_id FROM fcd.case_txn WHERE case_id = ?", UUID_ROW, id)
        for (t in txns) {
            jdbc.update(
                """
                INSERT INTO fcd.feedback(id, txn_id, case_id, label, reviewer_id, reason, audit_sample)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(),
                UuidV7.next(), t, id, label, reviewer, reason, c.auditSample,
            )
        }
        outbox.publish(FcdEvents.CaseResolved(id, c.caseNo, label, txns))
        audit.append(
            "FCD", AuditLog.Action.UPDATE, "fcd_case", id, java.util.Map.of("status", c.status),
            java.util.Map.of("status", next, "label", label),
        )
        if (label == "MISUSE" || label == "MINOR_VIOLATION") {
            for (t in txns) {
                expenses.reverseForTxn(t, "부당 사용 판정(" + c.caseNo + ") — 환수 처리")
            }
        }
        return java.util.Map.of("caseNo", c.caseNo, "status", next, "label", label)
    }

    @Transactional
    fun startRecovery(id: UUID, actor: UUID?): Map<String, Any?> =
        java.util.Map.of("status", fire(lock(id), "start_recovery", actor, null))

    @Transactional
    fun close(id: UUID, actor: UUID?): Map<String, Any?> = java.util.Map.of("status", fire(lock(id), "close", actor, null))

    /** 기한 점검: 소명 요청 후 기한 지난 케이스 → OVERDUE(부서장 알림 대상) */
    @Transactional
    fun sweep(actor: UUID?): Map<String, Any?> {
        val today = today()
        val ids: List<UUID> = jdbc.query(
            "SELECT id FROM fcd.fcd_case WHERE status = 'EXPLANATION_REQUESTED' AND due_on < ?",
            UUID_ROW, Date.valueOf(today),
        )
        val overdue = mutableListOf<String?>()
        for (id in ids) {
            val c = lock(id)
            fire(c, "overdue", actor, "기한 초과")
            overdue.add(c.caseNo)
        }
        return java.util.Map.of("overdue", overdue)
    }

    /** BR-FCD-011: 미소명 · 기한초과 케이스(무작위 감사 표본 제외) → 정산 상신 불가 */
    fun blockingCases(employeeId: UUID?): List<String> =
        jdbc.queryForList(
            """
            SELECT case_no FROM fcd.fcd_case WHERE subject_employee_id = ? AND NOT audit_sample
               AND status IN ('EXPLANATION_REQUESTED','OVERDUE','SUPPLEMENT_REQUESTED') ORDER BY case_no
            """.trimIndent(),
            String::class.java, employeeId,
        )

    fun view(id: UUID): Map<String, Any?> {
        val l: List<Map<String, Any?>> = jdbc.queryForList(
            """
            SELECT id, case_no, status, grade, score, subject_employee_id, opened_reason, opened_at, due_on, audit_sample,
                   score_dropped, suspension_candidate, label, resolution, resolved_by, resolved_at
              FROM fcd.fcd_case WHERE id = ?
            """.trimIndent(),
            id,
        )
        if (l.isEmpty()) {
            throw DomainException(FcdErrors.NOT_FOUND, "케이스 없음: $id")
        }
        val m: MutableMap<String, Any?> = LinkedHashMap(l[0])
        m["txnIds"] = jdbc.query("SELECT txn_id FROM fcd.case_txn WHERE case_id = ?", UUID_ROW, id)
        m["history"] = jdbc.queryForList(
            "SELECT from_status, event, to_status, actor_id, note, at FROM fcd.case_event " +
                "WHERE case_id = ? ORDER BY at, id",
            id,
        )
        return m
    }

    fun list(subjectOrNull: UUID?): List<Map<String, Any?>> =
        jdbc.queryForList(
            """
            SELECT id, case_no, status, grade, score, subject_employee_id, due_on, audit_sample, score_dropped
              FROM fcd.fcd_case WHERE (?::uuid IS NULL OR subject_employee_id = ?) ORDER BY opened_at DESC
            """.trimIndent(),
            subjectOrNull, subjectOrNull,
        )

    companion object {
        private val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")
        private val SPLIT_RULES: Set<String> = java.util.Set.of("R-SPLIT", "R-SPLIT-MULTI")
        private val BRACKETS: Pattern = Pattern.compile("^\\[|\\]$")
        private val UUID_ROW: RowMapper<UUID> = RowMapper { rs, _ -> rs.getObject(1, UUID::class.java) }

        /** FCD-18: 대상 직원(SELF) 화면용 — 탐지 사유(임계값 · 기준선이 든 규칙 메시지)를 요약 문구로 바꾸고 생성 이벤트 메모를 지운다 */
        const val SUBJECT_REASON: String = "확인이 필요한 사용이 있습니다(세부 탐지 기준은 공개하지 않습니다)"

        private fun reason(prefix: String?, reasonsJson: String?): String {
            val r = if (reasonsJson == null) {
                ""
            } else {
                BRACKETS.matcher(reasonsJson).replaceAll("").replace("\",\"", " / ").replace("\"", "")
            }
            val body = if (r.isBlankJava()) "확인이 필요한 사용" else r
            return if (prefix == null) body else "$prefix — $body"
        }

        @JvmStatic
        fun subjectSummary(view: Map<String, Any?>): Map<String, Any?> {
            val m: MutableMap<String, Any?> = LinkedHashMap(view)
            m["opened_reason"] = SUBJECT_REASON
            m["detail"] = false
            val h = view["history"]
            if (h is List<*>) {
                m["history"] = h.stream().map { e ->
                    @Suppress("UNCHECKED_CAST") // history 원소는 queryForList 의 Map<String, Object>
                    val ev: MutableMap<String, Any?> = LinkedHashMap(e as Map<String, Any?>)
                    if ("open" == ev["event"]) {
                        ev["note"] = null
                    }
                    ev
                }.toList()
            }
            return m
        }
    }
}
