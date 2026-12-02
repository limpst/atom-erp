package com.atomeng.erp.fcd.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.core.text.isBlankJava
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.common.identity.authz.ProjectScopeResolver
import com.atomeng.erp.fcd.api.FcdEvents
import com.atomeng.erp.fcd.api.FcdSubscriptionContracts.CstVoucherSynced
import java.math.BigDecimal
import java.sql.Timestamp
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Objects
import java.util.UUID
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.ObjectProvider
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.ResultSetExtractor
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

/**
 * 경비 정산 · 결재 · 전표 연동 (설계 B5.3 · B8.4 · BR-FCD-011/015/016, 12-IMPL Step 8 일부).
 * 정산 라인 → (결재) → `fcd.expense.posted`(라인별, CST 멱등키 lineId) → CST 원가 · 더존(스텁) →
 * `cst.voucher.synced` 수신 → 라인 SYNCED · 정산서 POSTED. 역분개는 `fcd.expense.reversed`.
 *
 * ⚠️ 계정 · 부가세 공제 판단은 예시값(세무 확인 필요). 결재선은 core 결재 엔진 대신 FIN · EXEC 단일 승인(후속).
 */
@Service
class ExpenseService(
    private val jdbc: JdbcTemplate,
    private val outbox: OutboxPublisher,
    private val audit: AuditLog,
    private val clock: Clock,
    /** core.project_member 투입 판정(common-identity 포트, core 가 구현) — 없으면 프로젝트 귀속 거부(fail-closed) */
    private val members: ObjectProvider<ProjectScopeResolver>,
) {

    @JvmRecord
    data class LineInput(
        val accountCode: String?, val purpose: String?, val projectId: UUID?, val wbsCode: String?,
        val supplyAmount: BigDecimal?, val vatAmount: BigDecimal?, val vatDeductible: Boolean, val attendees: Int?,
    )

    /**
     * FCD-10: 정산 라인의 프로젝트 · WBS 는 경비 주인(거래 사용자 = 카드 소지자 · 대여자)이 **거래일 기준** 투입된
     * 프로젝트만. 설계에 PM 승인 경로가 없어 투입 확인만 둔다. WBS 는 프로젝트와 함께만(WBS 원장은 CST 소유라 코드만 저장).
     */
    internal fun checkProjectAssignment(owner: UUID?, projectId: UUID?, wbsCode: String?, txnDate: LocalDate) {
        if (projectId == null) {
            if (wbsCode != null && !wbsCode.isBlankJava()) {
                throw DomainException(FcdErrors.WBS_WITHOUT_PROJECT, "WBS 는 프로젝트와 함께 지정해야 합니다")
            }
            return
        }
        val r: ProjectScopeResolver? = members.getIfAvailable()
        // owner 가 null 이면 Java 판은 SQL `employee_id = NULL` 로 행이 없어 '투입 아님' 이었다 — 같은 결과
        if (r == null || owner == null || !r.isMember(owner, projectId, txnDate)) {
            throw DomainException(
                FcdErrors.PROJECT_NOT_ASSIGNED,
                "FCD-10: 사용일(" + txnDate + ")에 투입되지 않은 프로젝트에는 경비를 귀속할 수 없습니다",
            )
        }
    }

    /** 거래별 정산 입력 — 본인 거래만, 정산서는 (사용자, 거래월) 1개 */
    @Transactional
    fun upsertLine(txnId: UUID, actor: UUID, input: LineInput): Map<String, Any?> {
        if (!COST_ELEMENT.containsKey(input.accountCode!!)) {
            throw DomainException(FcdErrors.INVALID, "accountCode: " + COST_ELEMENT.keys)
        }
        val t: Map<String, Any>? = jdbc.query(
            "SELECT employee_id, approved_at, amount_krw, cancelled_amount_krw FROM fcd.txn " +
                "WHERE id = ? AND removed_at IS NULL",
            ResultSetExtractor { rs ->
                if (rs.next()) {
                    java.util.Map.of<String, Any>(
                        "emp", Objects.toString(rs.getObject(1)), "at",
                        rs.getTimestamp(2).toLocalDateTime(), "net",
                        rs.getBigDecimal(3).subtract(rs.getBigDecimal(4)),
                    )
                } else {
                    null
                }
            },
            txnId,
        )
        if (t == null) {
            throw DomainException(FcdErrors.NOT_FOUND, "거래 없음: $txnId")
        }
        if (t["emp"] != actor.toString()) {
            throw DomainException(FcdErrors.NOT_OWNER, "본인 거래만 정산할 수 있습니다")
        }
        checkProjectAssignment(actor, input.projectId, input.wbsCode, (t["at"] as LocalDateTime).toLocalDate())
        val total = input.supplyAmount!!.add(input.vatAmount)
        if (total.compareTo(t["net"] as BigDecimal) != 0) {
            throw DomainException(FcdErrors.INVALID, "공급가 + 부가세 = 카드 순액(" + t["net"] + ")이어야 합니다")
        }
        val period = (t["at"] as LocalDateTime).toLocalDate().toString().substring(0, 7)
        var report: UUID? = jdbc.query(
            "SELECT id FROM fcd.expense_report WHERE employee_id = ? AND period = ?",
            ResultSetExtractor { rs -> if (rs.next()) rs.getObject(1, UUID::class.java) else null }, actor, period,
        )
        if (report == null) {
            report = UuidV7.next()
            jdbc.update(
                "INSERT INTO fcd.expense_report(id, employee_id, period, status) VALUES (?, ?, ?, 'DRAFT')",
                report, actor, period,
            )
        }
        val st: String? = jdbc.queryForObject("SELECT status FROM fcd.expense_report WHERE id = ?", String::class.java, report)
        if (!java.util.List.of("DRAFT", "RETURNED").contains(st)) {
            throw DomainException(FcdErrors.STATE, "상신 후에는 수정할 수 없습니다(조정 라인으로 처리)")
        }
        jdbc.update(
            """
            INSERT INTO fcd.expense_line(id, report_id, txn_id, account_code, cost_element, purpose, project_id, wbs_code,
                                         supply_amount, vat_amount, vat_deductible, attendees)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (txn_id) DO UPDATE SET account_code = EXCLUDED.account_code, cost_element = EXCLUDED.cost_element,
                 purpose = EXCLUDED.purpose, project_id = EXCLUDED.project_id, wbs_code = EXCLUDED.wbs_code,
                 supply_amount = EXCLUDED.supply_amount, vat_amount = EXCLUDED.vat_amount,
                 vat_deductible = EXCLUDED.vat_deductible, attendees = EXCLUDED.attendees
            """.trimIndent(),
            UuidV7.next(), report, txnId, input.accountCode, COST_ELEMENT[input.accountCode], input.purpose,
            input.projectId, input.wbsCode, input.supplyAmount, input.vatAmount, input.vatDeductible, input.attendees,
        )
        if (input.projectId != null) {
            jdbc.update("UPDATE fcd.txn SET project_id = ? WHERE id = ?", input.projectId, txnId)
        }
        return java.util.Map.of("reportId", report, "period", period, "txnId", txnId)
    }

    /** 상신 — BR-FCD-011 미소명 · 기한초과 케이스가 있으면 거절(TC-FCD-026) */
    @Transactional
    fun submit(employee: UUID?, period: String?, blockingCases: List<String>): Map<String, Any?> {
        val report: UUID = jdbc.query(
            "SELECT id FROM fcd.expense_report WHERE employee_id = ? AND period = ? FOR UPDATE",
            ResultSetExtractor { rs -> if (rs.next()) rs.getObject(1, UUID::class.java) else null }, employee, period,
        ) ?: throw DomainException(FcdErrors.NOT_FOUND, "정산서 없음: $period")
        if (blockingCases.isNotEmpty()) {
            throw DomainException(FcdErrors.EXPLANATION_PENDING, "BR-FCD-011: 소명이 끝나지 않은 사용 $blockingCases")
        }
        val n = jdbc.update(
            """
            UPDATE fcd.expense_report SET status = 'SUBMITTED', submitted_at = now(), version = version + 1
             WHERE id = ? AND status IN ('DRAFT','RETURNED')
               AND EXISTS (SELECT 1 FROM fcd.expense_line l WHERE l.report_id = expense_report.id)
            """.trimIndent(),
            report,
        )
        if (n == 0) {
            throw DomainException(FcdErrors.STATE, "상신할 수 없는 정산서(상태 또는 라인 없음)")
        }
        return java.util.Map.of("reportId", report, "status", "SUBMITTED")
    }

    /** 결재(FIN · EXEC) — 본인 정산서 결재 금지, FCD-17 그 정산서 거래의 케이스 판정자 결재 금지 */
    @Transactional
    fun approve(report: UUID, approver: UUID): Map<String, Any?> {
        val r: Map<String, Any?> = jdbc.queryForMap(
            "SELECT employee_id, status FROM fcd.expense_report WHERE id = ? FOR UPDATE",
            report,
        )
        if (approver == r["employee_id"]) {
            throw DomainException(FcdErrors.CONFLICT_OF_INTEREST, "본인 정산서는 결재할 수 없습니다")
        }
        if ("SUBMITTED" != r["status"]) {
            throw DomainException(FcdErrors.STATE, "상신된 정산서만 결재할 수 있습니다")
        }
        val adjudicated: List<String> = jdbc.queryForList(
            """
            SELECT DISTINCT c.case_no FROM fcd.expense_line l JOIN fcd.case_txn ct ON ct.txn_id = l.txn_id
              JOIN fcd.fcd_case c ON c.id = ct.case_id
             WHERE l.report_id = ? AND c.resolved_by = ? ORDER BY c.case_no
            """.trimIndent(),
            String::class.java, report, approver,
        )
        if (adjudicated.isNotEmpty()) {
            throw DomainException(
                FcdErrors.ADJUDICATOR_APPROVAL,
                "FCD-17: 이 정산서 거래의 케이스를 판정한 사람은 결재할 수 없습니다 $adjudicated",
            )
        }
        jdbc.update(
            "UPDATE fcd.expense_report SET status = 'APPROVED', approved_by = ?, approved_at = now(), " +
                "version = version + 1 WHERE id = ?",
            approver, report,
        )
        audit.append("FCD", AuditLog.Action.APPROVE, "expense_report", report, r, java.util.Map.of("status", "APPROVED"))
        return java.util.Map.of("reportId", report, "status", "APPROVED")
    }

    /**
     * 전표 생성 요청 — 라인별 `fcd.expense.posted`. BR-FCD-016: 미판정 케이스 거래가 있으면 거절,
     * 부당 판정 거래는 비용 전표에서 제외(환수 대상). 원가 = 공제 시 공급가 · 불공제 시 합계.
     */
    @Suppress("UNUSED_PARAMETER") // actor: 원래 Java 시그니처 유지(감사 주체는 CurrentActor)
    @Transactional
    fun post(report: UUID, actor: UUID?): Map<String, Any?> {
        val r: Map<String, Any?> = jdbc.queryForMap(
            "SELECT employee_id, status FROM fcd.expense_report WHERE id = ? FOR UPDATE",
            report,
        )
        if ("APPROVED" != r["status"]) {
            throw DomainException(FcdErrors.STATE, "결재 완료 정산서만 전표 생성할 수 있습니다")
        }
        val unresolved: List<String> = jdbc.queryForList(
            """
            SELECT c.case_no FROM fcd.expense_line l JOIN fcd.case_txn ct ON ct.txn_id = l.txn_id
              JOIN fcd.fcd_case c ON c.id = ct.case_id
             WHERE l.report_id = ? AND c.status IN ('OPEN','EXPLANATION_REQUESTED','OVERDUE','SUBMITTED',
                                                     'SUPPLEMENT_REQUESTED','ESCALATED')
            """.trimIndent(),
            String::class.java, report,
        )
        if (unresolved.isNotEmpty()) {
            throw DomainException(FcdErrors.CASE_UNRESOLVED, "BR-FCD-016: 판정 전 케이스 $unresolved")
        }
        val lines: List<Map<String, Any?>> = jdbc.queryForList(
            """
            SELECT l.id, l.txn_id, l.project_id, l.wbs_code, l.cost_element, l.supply_amount, l.vat_amount,
                   l.vat_deductible, t.approved_at,
                   EXISTS (SELECT 1 FROM fcd.case_txn ct JOIN fcd.fcd_case c ON c.id = ct.case_id
                            WHERE ct.txn_id = l.txn_id AND c.label IN ('MISUSE','MINOR_VIOLATION')) AS misuse
              FROM fcd.expense_line l JOIN fcd.txn t ON t.id = l.txn_id
             WHERE l.report_id = ? AND l.sync_status = 'PENDING' ORDER BY t.approved_at
            """.trimIndent(),
            report,
        )
        val posted = mutableListOf<UUID>()
        val skipped = mutableListOf<UUID>()
        for (l in lines) {
            val lineId = l["id"] as UUID
            if (l["misuse"] as Boolean) {
                skipped.add(lineId)
                continue
            }
            if (l["project_id"] == null) {
                throw DomainException(FcdErrors.INVALID, "프로젝트 귀속 없는 경비 라인은 이번 단계에서 전기 미지원: $lineId")
            }
            val supply = l["supply_amount"] as BigDecimal
            val vat = l["vat_amount"] as BigDecimal?
            val deductible = l["vat_deductible"] as Boolean
            outbox.publish(
                FcdEvents.ExpensePosted(
                    report, lineId, l["project_id"] as UUID?, l["wbs_code"] as String?,
                    l["cost_element"] as String?, if (deductible) supply else supply.add(vat),
                    if (deductible) vat else BigDecimal.ZERO,
                    (l["approved_at"] as Timestamp).toLocalDateTime().toLocalDate(), "fcd:" + l["txn_id"],
                    r["employee_id"] as UUID?,
                ),
            )
            jdbc.update("UPDATE fcd.expense_line SET sync_status = 'POSTED' WHERE id = ?", lineId)
            posted.add(lineId)
        }
        audit.append(
            "FCD", AuditLog.Action.UPDATE, "expense_report", report, null,
            java.util.Map.of("posted", posted.size, "skippedMisuse", skipped.size),
        )
        return java.util.Map.of("reportId", report, "postedLines", posted, "skippedMisuseLines", skipped)
    }

    /** 부당 판정 등으로 이미 전기된 라인 역분개 요청 */
    @Transactional(propagation = Propagation.MANDATORY)
    fun reverseForTxn(txnId: UUID, reason: String?) {
        val l: List<Map<String, Any?>> = jdbc.queryForList(
            "SELECT id, report_id FROM fcd.expense_line WHERE txn_id = ? AND sync_status IN ('POSTED','SYNCED')",
            txnId,
        )
        for (x in l) {
            outbox.publish(
                FcdEvents.ExpenseReversed(
                    x["report_id"] as UUID?, x["id"] as UUID?, reason,
                    LocalDate.now(clock.withZone(SEOUL)),
                ),
            )
            jdbc.update("UPDATE fcd.expense_line SET sync_status = 'REVERSE_PENDING' WHERE id = ?", x["id"])
        }
    }

    /** cst.voucher.synced 수신 — 라인 동기화 상태 · 전표번호, 모두 SYNCED 면 정산서 POSTED */
    @Transactional(propagation = Propagation.MANDATORY)
    fun onVoucherSynced(e: CstVoucherSynced) {
        val ok = "SYNCED" == e.status
        for (line in e.lineIds!!) {
            val next = if ("REVERSED" == e.kind) (if (ok) "REVERSED" else "FAILED") else (if (ok) "SYNCED" else "FAILED")
            val n = jdbc.update(
                "UPDATE fcd.expense_line SET sync_status = ?, voucher_no = coalesce(?, voucher_no), " +
                    "synced_at = now() WHERE id = ? AND report_id = ?",
                next, e.douzoneDocNo, line, e.expenseReportId,
            )
            if (n == 0) {
                log.warn("cst.voucher.synced: 알 수 없는 라인 {} (report {}) — 무시", line, e.expenseReportId)
            }
        }
        jdbc.update(
            """
            UPDATE fcd.expense_report r SET status = 'POSTED', posted_at = now(), version = version + 1
             WHERE r.id = ? AND r.status = 'APPROVED'
               AND NOT EXISTS (SELECT 1 FROM fcd.expense_line l WHERE l.report_id = r.id
                                AND l.sync_status NOT IN ('SYNCED'))
            """.trimIndent(),
            e.expenseReportId,
        )
        jdbc.update(
            """
            UPDATE fcd.expense_report r SET status = 'REVERSED', version = version + 1
             WHERE r.id = ? AND r.status = 'POSTED'
               AND NOT EXISTS (SELECT 1 FROM fcd.expense_line l WHERE l.report_id = r.id
                                AND l.sync_status NOT IN ('REVERSED'))
            """.trimIndent(),
            e.expenseReportId,
        )
    }

    fun report(id: UUID): Map<String, Any?> {
        val found: List<Map<String, Any?>> = jdbc.queryForList(
            "SELECT id, employee_id, period, status, approved_by, posted_at FROM fcd.expense_report WHERE id = ?", id,
        )
        if (found.isEmpty()) {
            throw DomainException(FcdErrors.NOT_FOUND, "정산서 없음: $id")
        }
        val r: MutableMap<String, Any?> = LinkedHashMap(found[0])
        r["lines"] = jdbc.queryForList(
            """
            SELECT id, txn_id, account_code, cost_element, project_id, supply_amount, vat_amount, vat_deductible,
                   sync_status, voucher_no FROM fcd.expense_line WHERE report_id = ? ORDER BY id
            """.trimIndent(),
            id,
        )
        return r
    }

    companion object {
        private val log: Logger = LoggerFactory.getLogger(ExpenseService::class.java)
        private val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")

        /** 경비 계정(예시) → CST 원가요소 */
        @JvmField
        val COST_ELEMENT: Map<String, String> = java.util.Map.of(
            "TRAVEL", "TRAVEL", "LODGING", "LODGING", "VEHICLE", "VEHICLE", "MEAL", "OTHER", "ENTERTAINMENT", "OTHER",
            "SUPPLIES", "OTHER", "OTHER", "OTHER",
        )
    }
}
