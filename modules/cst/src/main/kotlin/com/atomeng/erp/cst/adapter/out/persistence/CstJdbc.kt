package com.atomeng.erp.cst.adapter.out.persistence

import java.math.BigDecimal
import java.sql.Date
import java.sql.ResultSet
import java.sql.Timestamp
import java.time.Instant
import java.time.LocalDate
import java.util.Arrays
import java.util.Objects
import java.util.Optional
import java.util.UUID
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.PreparedStatementCreator
import org.springframework.jdbc.core.RowCallbackHandler
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Repository

/**
 * cst 스키마 JDBC 접근. 원장(cost_ledger_entry)은 INSERT 만 한다(UPDATE·DELETE 는 DB 트리거가 거부).
 * 원장 쓰기 진입점은 application.CostLedgerService 하나(08-IMPL Step 6 DoD).
 */
@Repository
class CstJdbc(private val jdbc: JdbcTemplate) {

    // ================================================================ 회계기간

    fun ensurePartition(ym: String?) {
        jdbc.queryForObject("SELECT cst.ensure_ledger_partition(?::char(6))::text", String::class.java, ym)
    }

    fun periodStatus(ym: String?): Optional<String> =
        jdbc.queryForList("SELECT status FROM cst.accounting_period WHERE period_ym = ?", String::class.java, ym)
            .stream().findFirst()

    /** 마감(CLOSED) 회계기간 중 [fromYm, toYm] 에 드는 월(toYm null = 끝 없음) — CST-02 요율 소급 검사 */
    fun closedPeriods(fromYm: String?, toYm: String?): List<String> =
        jdbc.queryForList("""
                SELECT period_ym FROM cst.accounting_period
                 WHERE status = 'CLOSED' AND period_ym >= ? AND (?::text IS NULL OR period_ym <= ?)
                 ORDER BY period_ym""".trimIndent(), String::class.java, fromYm, toYm, toYm)

    fun lockPeriod(ym: String?): Optional<String> =
        jdbc.queryForList("SELECT status FROM cst.accounting_period WHERE period_ym = ? FOR UPDATE",
            String::class.java, ym).stream().findFirst()

    @JvmRecord
    data class PeriodRow(val periodYm: String?, val status: String?, val closedAt: Timestamp?, val hrqClosedAt: Timestamp?,
                         val reopenReason: String?)

    fun period(ym: String?): Optional<PeriodRow> =
        jdbc.query("SELECT * FROM cst.accounting_period WHERE period_ym = ?", RowMapper { rs, _ ->
            PeriodRow(rs.getString("period_ym"), rs.getString("status"), rs.getTimestamp("closed_at"),
                rs.getTimestamp("hrq_closed_at"), rs.getString("reopen_reason"))
        }, ym).stream().findFirst()

    fun closePeriod(ym: String?, by: UUID?) {
        jdbc.update("UPDATE cst.accounting_period SET status = 'CLOSED', closed_by = ?, closed_at = now() " +
            "WHERE period_ym = ?", by, ym)
    }

    fun reopenPeriod(ym: String?, reason: String?, by: UUID?) {
        jdbc.update("UPDATE cst.accounting_period SET status = 'REOPENED', reopened_by = ?, reopened_at = now(), " +
            "reopen_reason = ? WHERE period_ym = ?", by, reason, ym)
    }

    fun markHrqClosed(ym: String?, eventId: UUID?) {
        jdbc.update("UPDATE cst.accounting_period SET hrq_closed_at = now(), hrq_close_event_id = ? WHERE period_ym = ?",
            eventId, ym)
    }

    // ================================================================ 원장

    /**
     * 원장 행. Kotlin 전환: Java record 의 compact constructor(flags null → 빈 목록, 불변 복사)는 @JvmRecord 로 옮길 수 없어,
     * 같은 접근자 · equals · hashCode · toString 을 가진 final class 로 둔다.
     */
    class LedgerRow(id: UUID?, projectId: UUID?, wbsId: UUID?, postingDate: LocalDate?, periodYm: String?,
                    sourceType: String?, sourceId: UUID?, costElement: String?, employeeId: UUID?, gradeCode: String?,
                    workType: String?, hours: BigDecimal?, qty: BigDecimal?, amountKrw: BigDecimal?,
                    amountStdKrw: BigDecimal?, origCurrency: String?, origAmount: BigDecimal?, fxRate: BigDecimal?,
                    reversalOf: UUID?, sourceRef: String?, flags: List<String>?, createdBy: UUID?) {
        @get:JvmName("id") val id: UUID? = id
        @get:JvmName("projectId") val projectId: UUID? = projectId
        @get:JvmName("wbsId") val wbsId: UUID? = wbsId
        @get:JvmName("postingDate") val postingDate: LocalDate? = postingDate
        @get:JvmName("periodYm") val periodYm: String? = periodYm
        @get:JvmName("sourceType") val sourceType: String? = sourceType
        @get:JvmName("sourceId") val sourceId: UUID? = sourceId
        @get:JvmName("costElement") val costElement: String? = costElement
        @get:JvmName("employeeId") val employeeId: UUID? = employeeId
        @get:JvmName("gradeCode") val gradeCode: String? = gradeCode
        @get:JvmName("workType") val workType: String? = workType
        @get:JvmName("hours") val hours: BigDecimal? = hours
        @get:JvmName("qty") val qty: BigDecimal? = qty
        @get:JvmName("amountKrw") val amountKrw: BigDecimal? = amountKrw
        @get:JvmName("amountStdKrw") val amountStdKrw: BigDecimal? = amountStdKrw
        @get:JvmName("origCurrency") val origCurrency: String? = origCurrency
        @get:JvmName("origAmount") val origAmount: BigDecimal? = origAmount
        @get:JvmName("fxRate") val fxRate: BigDecimal? = fxRate
        @get:JvmName("reversalOf") val reversalOf: UUID? = reversalOf
        @get:JvmName("sourceRef") val sourceRef: String? = sourceRef
        @get:JvmName("flags") val flags: List<String> = if (flags == null) java.util.List.of() else java.util.List.copyOf(flags)
        @get:JvmName("createdBy") val createdBy: UUID? = createdBy

        private fun parts(): Array<Any?> = arrayOf(id, projectId, wbsId, postingDate, periodYm, sourceType, sourceId,
            costElement, employeeId, gradeCode, workType, hours, qty, amountKrw, amountStdKrw, origCurrency, origAmount,
            fxRate, reversalOf, sourceRef, flags, createdBy)

        override fun equals(other: Any?): Boolean =
            this === other || (other is LedgerRow && parts().contentEquals(other.parts()))

        override fun hashCode(): Int = Objects.hash(*parts())

        override fun toString(): String =
            "LedgerRow[id=$id, projectId=$projectId, wbsId=$wbsId, postingDate=$postingDate, periodYm=$periodYm, " +
                "sourceType=$sourceType, sourceId=$sourceId, costElement=$costElement, employeeId=$employeeId, " +
                "gradeCode=$gradeCode, workType=$workType, hours=$hours, qty=$qty, amountKrw=$amountKrw, " +
                "amountStdKrw=$amountStdKrw, origCurrency=$origCurrency, origAmount=$origAmount, fxRate=$fxRate, " +
                "reversalOf=$reversalOf, sourceRef=$sourceRef, flags=$flags, createdBy=$createdBy]"
    }

    /** 멱등 INSERT (ux_ledger_idem 충돌 시 0행) → 기록된 id */
    fun insertLedger(r: LedgerRow): Optional<UUID> =
        jdbc.queryForList("""
                INSERT INTO cst.cost_ledger_entry(id, project_id, wbs_id, posting_date, period_ym, source_type, source_id,
                       cost_element, employee_id, grade_code, work_type, hours, qty, amount_krw, amount_std_krw,
                       orig_currency, orig_amount, fx_rate, reversal_of, source_ref, flags, created_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, CAST(? AS cst.cost_element), ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?,
                        coalesce(string_to_array(?, ','), '{}'::text[]), ?)
                ON CONFLICT DO NOTHING
                RETURNING id""".trimIndent(), UUID::class.java,
            r.id, r.projectId, r.wbsId, d(r.postingDate), r.periodYm, r.sourceType, r.sourceId,
            r.costElement, r.employeeId, r.gradeCode, r.workType, r.hours, r.qty, r.amountKrw,
            r.amountStdKrw, r.origCurrency, r.origAmount, r.fxRate, r.reversalOf, r.sourceRef,
            if (r.flags.isEmpty()) null else r.flags.joinToString(","), r.createdBy).stream().findFirst()

    private fun ledger(rs: ResultSet): LedgerRow {
        val flags = rs.getArray("flags")
        @Suppress("UNCHECKED_CAST") // text[] → String[] (원본 Java 의 (String[]) 캐스트와 같다)
        val fl: List<String> = if (flags == null) java.util.List.of() else Arrays.asList(*(flags.array as Array<String>))
        return LedgerRow(rs.getObject("id", UUID::class.java), rs.getObject("project_id", UUID::class.java),
            rs.getObject("wbs_id", UUID::class.java), ld(rs, "posting_date"), rs.getString("period_ym"),
            rs.getString("source_type"), rs.getObject("source_id", UUID::class.java), rs.getString("cost_element"),
            rs.getObject("employee_id", UUID::class.java), rs.getString("grade_code"), rs.getString("work_type"),
            rs.getBigDecimal("hours"), rs.getBigDecimal("qty"), rs.getBigDecimal("amount_krw"),
            rs.getBigDecimal("amount_std_krw"), rs.getString("orig_currency"), rs.getBigDecimal("orig_amount"),
            rs.getBigDecimal("fx_rate"), rs.getObject("reversal_of", UUID::class.java), rs.getString("source_ref"),
            fl, rs.getObject("created_by", UUID::class.java))
    }

    private val ledgerMapper = RowMapper { rs, _ -> ledger(rs) }

    /** 원천(source_type ≠ REVERSAL)으로 전기된 행 — 월과 무관하게 최초 1건 */
    fun findPosted(sourceType: String?, sourceId: UUID?): Optional<LedgerRow> =
        jdbc.query("SELECT * FROM cst.cost_ledger_entry WHERE source_type = ? AND source_id = ? " +
            "ORDER BY created_at, id LIMIT 1", ledgerMapper, sourceType, sourceId).stream().findFirst()

    fun isReversed(entryId: UUID?): Boolean =
        true == jdbc.queryForObject(
            "SELECT EXISTS (SELECT 1 FROM cst.cost_ledger_entry WHERE reversal_of = ?)",
            Boolean::class.javaObjectType, entryId)

    fun projectLedger(projectId: UUID?, from: LocalDate?, to: LocalDate?): List<LedgerRow> =
        jdbc.query("""
                SELECT * FROM cst.cost_ledger_entry WHERE project_id = ?
                   AND (?::date IS NULL OR posting_date >= ?) AND (?::date IS NULL OR posting_date <= ?)
                 ORDER BY posting_date, created_at, id""".trimIndent(), ledgerMapper, projectId, d(from), d(from), d(to),
            d(to))

    fun periodTotals(projectId: UUID?): List<Map<String, Any?>> =
        jdbc.queryForList("""
                SELECT period_ym, sum(amount_krw) AS amount_krw, sum(amount_std_krw) AS amount_std_krw,
                       coalesce(sum(hours), 0) AS hours, count(*) AS row_count
                  FROM cst.cost_ledger_entry WHERE project_id = ? GROUP BY period_ym ORDER BY period_ym""".trimIndent(),
            projectId)

    /**
     * 대사용 인건비 그룹(BR-HRQ-013): 해당 월 TIMESHEET 행 + 같은 월에 원본이 있는 REVERSAL 행.
     * 다른 월 원본의 조정 역분개(마감 후 adjustment)는 원 월 대사에 이미 반영된 리비전이므로 제외한다 —
     * HRQ 집계가 posting_period 의 현재 리비전 기준이기 때문.
     */
    fun laborGroupsForReconciliation(ym: String?): List<Map<String, Any?>> =
        jdbc.queryForList("""
                SELECT l.project_id, l.employee_id, coalesce(l.grade_code, 'UNGRADED') AS grade, l.work_type,
                       sum(l.hours) AS hours
                  FROM cst.cost_ledger_entry l
                 WHERE l.period_ym = ? AND l.cost_element = 'LABOR'
                   AND (l.source_type = 'TIMESHEET'
                        OR (l.source_type = 'REVERSAL' AND EXISTS (
                              SELECT 1 FROM cst.cost_ledger_entry o WHERE o.id = l.reversal_of AND o.period_ym = l.period_ym)))
                 GROUP BY l.project_id, l.employee_id, coalesce(l.grade_code, 'UNGRADED'), l.work_type""".trimIndent(), ym)

    fun wbsIdOf(projectId: UUID?, code: String?): Optional<UUID> {
        if (code == null || code.all { Character.isWhitespace(it) }) {
            return Optional.empty()
        }
        return jdbc.queryForList("SELECT id FROM cst.wbs_node WHERE project_id = ? AND code = ?", UUID::class.java,
            projectId, code).stream().findFirst()
    }

    // ================================================================ 요율

    /** 원장 · 예산이 쓰는 유효 요율 — 승인(APPROVED)된 행만 */
    fun effectiveRate(kind: String?, key: String?, asOf: LocalDate?): Optional<BigDecimal> =
        jdbc.queryForList("""
                SELECT value FROM cst.rate_table WHERE rate_kind = ? AND key_code = ? AND status = 'APPROVED'
                   AND valid_from <= ? AND (valid_to IS NULL OR valid_to > ?)""".trimIndent(), BigDecimal::class.java,
            kind, key, d(asOf), d(asOf)).stream().findFirst()

    /** 기준 요율 행. status = DRAFT(ADMIN 등록 · 수정) → APPROVED(EXEC 승인, 등록자 ≠ 승인자) | REJECTED */
    @JvmRecord
    data class RateRow(val id: UUID?, val rateKind: String?, val keyCode: String?, val value: BigDecimal?,
                       val validFrom: LocalDate?, val validTo: LocalDate?, val sourceRef: String?, val version: Long,
                       val status: String?, val createdBy: UUID?, val createdAt: Instant?, val approvedBy: UUID?,
                       val approvedAt: Instant?, val rejectReason: String?, val retiredAt: Instant?)

    private val rateMapper = RowMapper { rs, _ ->
        RateRow(rs.getObject("id", UUID::class.java), rs.getString("rate_kind"), rs.getString("key_code"),
            rs.getBigDecimal("value"), ld(rs, "valid_from"), ld(rs, "valid_to"), rs.getString("source_ref"),
            rs.getLong("version"), rs.getString("status"), rs.getObject("created_by", UUID::class.java),
            instant(rs, "created_at"), rs.getObject("approved_by", UUID::class.java), instant(rs, "approved_at"),
            rs.getString("reject_reason"), instant(rs, "retired_at"))
    }

    fun rates(kind: String?): List<RateRow> =
        jdbc.query("SELECT * FROM cst.rate_table WHERE (?::text IS NULL OR rate_kind = ?) " +
            "ORDER BY rate_kind, key_code, valid_from, created_at", rateMapper, kind, kind)

    fun findRate(id: UUID?): Optional<RateRow> =
        jdbc.query("SELECT * FROM cst.rate_table WHERE id = ?", rateMapper, id).stream().findFirst()

    fun rateUpdatedBy(id: UUID?): UUID? =
        jdbc.queryForList("SELECT updated_by FROM cst.rate_table WHERE id = ?", UUID::class.java, id).stream()
            .filter(Objects::nonNull).findFirst().orElse(null)

    fun lockRate(id: UUID?): Optional<RateRow> =
        jdbc.query("SELECT * FROM cst.rate_table WHERE id = ? FOR UPDATE", rateMapper, id).stream().findFirst()

    fun lockOpenEndedRate(kind: String?, key: String?): Optional<RateRow> =
        jdbc.query("SELECT * FROM cst.rate_table WHERE rate_kind = ? AND key_code = ? AND valid_to IS NULL " +
            "AND status = 'APPROVED' FOR UPDATE", rateMapper, kind, key).stream().findFirst()

    /** [from, to) 와 겹치는 APPROVED 행(자기 자신 · except 제외) */
    fun overlappingApproved(kind: String?, key: String?, from: LocalDate?, to: LocalDate?, except: UUID?): List<RateRow> =
        jdbc.query("""
                SELECT * FROM cst.rate_table WHERE rate_kind = ? AND key_code = ? AND status = 'APPROVED'
                   AND (?::uuid IS NULL OR id <> ?::uuid)
                   AND daterange(valid_from, coalesce(valid_to, 'infinity'::date), '[)')
                       && daterange(?::date, coalesce(?::date, 'infinity'::date), '[)')
                 ORDER BY valid_from""".trimIndent(), rateMapper, kind, key, except, except, d(from), d(to))

    fun draftExists(kind: String?, key: String?, except: UUID?): Boolean =
        true == jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM cst.rate_table WHERE rate_kind = ? AND key_code = ? AND status = 'DRAFT'
                                 AND (?::uuid IS NULL OR id <> ?::uuid))""".trimIndent(), Boolean::class.javaObjectType,
            kind, key, except, except)

    fun closeRate(id: UUID?, validTo: LocalDate?, by: UUID?) {
        jdbc.update("UPDATE cst.rate_table SET valid_to = ?, updated_at = now(), updated_by = ?, version = version + 1 " +
            "WHERE id = ?", d(validTo), by, id)
    }

    fun retireRate(id: UUID?, validTo: LocalDate?, by: UUID?) {
        jdbc.update("UPDATE cst.rate_table SET valid_to = ?, retired_at = now(), retired_by = ?, updated_at = now(), " +
            "updated_by = ?, version = version + 1 WHERE id = ?", d(validTo), by, by, id)
    }

    fun updateDraft(id: UUID?, value: BigDecimal?, validFrom: LocalDate?, validTo: LocalDate?, sourceRef: String?, by: UUID?) {
        jdbc.update("""
                UPDATE cst.rate_table SET value = ?, valid_from = ?, valid_to = ?, source_ref = ?, updated_at = now(),
                       updated_by = ?, version = version + 1 WHERE id = ? AND status = 'DRAFT'""".trimIndent(),
            value, d(validFrom), d(validTo), sourceRef, by, id)
    }

    fun approveRate(id: UUID?, by: UUID?) {
        jdbc.update("UPDATE cst.rate_table SET status = 'APPROVED', approved_by = ?, approved_at = now(), " +
            "updated_at = now(), updated_by = ?, version = version + 1 WHERE id = ? AND status = 'DRAFT'", by, by, id)
    }

    fun rejectRate(id: UUID?, reason: String?, by: UUID?) {
        jdbc.update("UPDATE cst.rate_table SET status = 'REJECTED', reject_reason = ?, updated_at = now(), " +
            "updated_by = ?, version = version + 1 WHERE id = ? AND status = 'DRAFT'", reason, by, id)
    }

    fun insertRate(r: RateRow, by: UUID?) {
        jdbc.update("""
                INSERT INTO cst.rate_table(id, rate_kind, key_code, value, valid_from, valid_to, source_ref, created_by,
                                           status)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)""".trimIndent(), r.id, r.rateKind, r.keyCode, r.value, d(r.validFrom),
            d(r.validTo), r.sourceRef, by, r.status)
    }

    fun realDailyCost(employeeId: UUID?, ym: String?): Optional<BigDecimal> =
        jdbc.queryForList("SELECT daily_cost_krw FROM cst.employee_cost_rate WHERE employee_id = ? AND period_ym = ?",
            BigDecimal::class.java, employeeId, ym).stream().findFirst()

    // ================================================================ 대사·전표

    /** @return false = 같은 eventId 또는 같은 마감 내용(payload 해시)이 이미 대사됨 */
    fun insertReconciliation(id: UUID?, ym: String?, eventId: UUID?, sourceHash: String?, hrq: BigDecimal?,
                             cst: BigDecimal?, diff: BigDecimal?, status: String?, detailJson: String?): Boolean =
        jdbc.update("""
                INSERT INTO cst.manday_reconciliation(id, period_ym, source_event_id, source_hash, hrq_total_mandays,
                       cst_total_mandays, diff_mandays, status, detail) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb)
                ON CONFLICT DO NOTHING""".trimIndent(), id, ym, eventId, sourceHash, hrq, cst, diff, status, detailJson) == 1

    /** 웹 목록: 회계기간 + 마지막 인·일 대사 결과(읽기 전용) */
    fun periods(toYm: String?, limit: Int): List<Map<String, Any?>> =
        jdbc.queryForList("""
                SELECT p.period_ym, p.status, p.closed_at, p.closed_by, p.reopened_at, p.reopened_by, p.reopen_reason,
                       p.hrq_closed_at, r.status AS recon_status, r.diff_mandays, r.hrq_total_mandays, r.cst_total_mandays,
                       r.created_at AS reconciled_at
                  FROM cst.accounting_period p
                  LEFT JOIN LATERAL (SELECT status, diff_mandays, hrq_total_mandays, cst_total_mandays, created_at
                                       FROM cst.manday_reconciliation m WHERE m.period_ym = p.period_ym
                                      ORDER BY created_at DESC LIMIT 1) r ON true
                 WHERE p.period_ym <= ? ORDER BY p.period_ym DESC LIMIT ?""".trimIndent(), toYm, limit)

    /** 웹 목록: 한 회계월의 인·일 대사 실행 이력(최근부터) */
    fun reconciliations(ym: String?): List<Map<String, Any?>> =
        jdbc.queryForList("""
                SELECT id, period_ym, source_event_id, hrq_total_mandays, cst_total_mandays, diff_mandays, status,
                       detail::text AS detail, created_at
                  FROM cst.manday_reconciliation WHERE period_ym = ? ORDER BY created_at DESC""".trimIndent(), ym)

    /** 웹 목록: EVM 스냅샷 추이(as_of 오름차순) */
    fun evmSnapshots(projectId: UUID?, from: LocalDate?, to: LocalDate?): List<Map<String, Any?>> =
        jdbc.queryForList("""
                SELECT as_of, bac, pv, ev, ac, ac_std, cv, sv, cpi, spi, eac, etc, vac, tcpi, alert_level, computed_at
                  FROM cst.evm_snapshot WHERE project_id = ? AND (?::date IS NULL OR as_of >= ?::date)
                   AND (?::date IS NULL OR as_of <= ?::date) ORDER BY as_of LIMIT 400""".trimIndent(),
            projectId, d(from), d(from), d(to), d(to))

    fun latestReconciliation(ym: String?): Optional<Map<String, Any?>> =
        jdbc.queryForList("""
                SELECT id, period_ym, source_event_id, hrq_total_mandays, cst_total_mandays, diff_mandays, status,
                       detail::text AS detail, created_at
                  FROM cst.manday_reconciliation WHERE period_ym = ? ORDER BY created_at DESC LIMIT 1""".trimIndent(), ym)
            .stream().findFirst()

    fun insertVoucherSync(id: UUID?, reportId: UUID?, lineIds: List<UUID>, kind: String?, ym: String?, docNo: String?,
                          status: String?, error: String?) {
        jdbc.update(PreparedStatementCreator { con ->
            val ps = con.prepareStatement("""
                    INSERT INTO cst.voucher_sync(id, expense_report_id, line_ids, kind, period_ym, douzone_doc_no, status, error)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)""".trimIndent())
            ps.setObject(1, id)
            ps.setObject(2, reportId)
            ps.setArray(3, con.createArrayOf("uuid", lineIds.toTypedArray<Any>()))
            ps.setString(4, kind)
            ps.setString(5, ym)
            ps.setString(6, docNo)
            ps.setString(7, status)
            ps.setString(8, error)
            ps
        })
    }

    // ================================================================ EVM

    @JvmRecord
    data class BudgetHead(val revisionId: UUID?, val revNo: Int, val bacKrw: BigDecimal?, val contractAmountKrw: BigDecimal?)

    fun approvedBudget(projectId: UUID?): Optional<BudgetHead> =
        jdbc.query("""
                SELECT id, rev_no, bac_krw, contract_amount_krw FROM cst.budget_revision
                 WHERE project_id = ? AND status = 'APPROVED' AND deleted_at IS NULL""".trimIndent(),
            RowMapper { rs, _ ->
                BudgetHead(rs.getObject("id", UUID::class.java), rs.getInt("rev_no"),
                    rs.getBigDecimal("bac_krw"), rs.getBigDecimal("contract_amount_krw"))
            }, projectId)
            .stream().findFirst()

    @JvmRecord
    data class LineRow(val wbsId: UUID?, val amount: BigDecimal?, val plannedStart: LocalDate?, val plannedEnd: LocalDate?,
                       val curve: String?)

    fun budgetLines(revisionId: UUID?): List<LineRow> =
        jdbc.query("SELECT wbs_id, amount_krw, planned_start, planned_end, pv_curve FROM cst.budget_line " +
            "WHERE revision_id = ? ORDER BY id",
            RowMapper { rs, _ ->
                LineRow(rs.getObject("wbs_id", UUID::class.java), rs.getBigDecimal("amount_krw"),
                    ld(rs, "planned_start"), ld(rs, "planned_end"), rs.getString("pv_curve"))
            }, revisionId)

    @JvmRecord
    data class WbsRow(val id: UUID?, val code: String?, val projectId: UUID?)

    private val wbsMapper = RowMapper { rs, _ ->
        WbsRow(rs.getObject("id", UUID::class.java), rs.getString("code"), rs.getObject("project_id", UUID::class.java))
    }

    fun wbsNodes(projectId: UUID?): List<WbsRow> =
        jdbc.query("SELECT id, code, project_id FROM cst.wbs_node WHERE project_id = ? ORDER BY sort_order, code",
            wbsMapper, projectId)

    fun wbs(wbsId: UUID?): Optional<WbsRow> =
        jdbc.query("SELECT id, code, project_id FROM cst.wbs_node WHERE id = ?", wbsMapper, wbsId).stream().findFirst()

    /** asOf 시점 WBS 최신 진척률 (같은 일자 다건이면 마지막 입력) */
    fun latestProgress(wbsId: UUID?, asOf: LocalDate?): Optional<BigDecimal> =
        jdbc.queryForList("""
                SELECT pct_complete FROM cst.progress_record WHERE wbs_id = ? AND as_of <= ?
                 ORDER BY as_of DESC, created_at DESC, id DESC LIMIT 1""".trimIndent(), BigDecimal::class.java, wbsId,
            d(asOf))
            .stream().findFirst()

    fun insertProgress(id: UUID?, projectId: UUID?, wbsId: UUID?, asOf: LocalDate?, pct: BigDecimal?, source: String?,
                       sourceEvent: String?, reason: String?, by: UUID?) {
        jdbc.update("""
                INSERT INTO cst.progress_record(id, project_id, wbs_id, as_of, pct_complete, source, source_event, reason,
                       created_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)""".trimIndent(),
            id, projectId, wbsId, d(asOf), pct, source, sourceEvent, reason, by)
    }

    /** posting_date ≤ asOf 원장 합: [실단가 합, 표준단가 합] (전체) */
    fun actualCost(projectId: UUID?, asOf: LocalDate?): Array<BigDecimal> =
        jdbc.queryForObject("""
                SELECT coalesce(sum(amount_krw), 0) AS a, coalesce(sum(amount_std_krw), 0) AS s
                  FROM cst.cost_ledger_entry WHERE project_id = ? AND posting_date <= ?
                   AND cost_element::text <> 'FX_REVAL'""".trimIndent(),
            RowMapper { rs, _ -> arrayOf(rs.getBigDecimal("a"), rs.getBigDecimal("s")) }, projectId, d(asOf))!!

    /**
     * 외화환산손익 누계(V0073) — posting_date ≤ asOf(null = 전체) FX_REVAL 행 합의 부호를 뒤집은 값: 이익(+) · 손실(−).
     * AC · EVM 에는 넣지 않는 별도 칸.
     */
    fun fxRevaluationTotal(projectId: UUID?, asOf: LocalDate?): BigDecimal =
        jdbc.queryForObject("""
                SELECT coalesce(-sum(amount_krw), 0) FROM cst.cost_ledger_entry
                 WHERE project_id = ? AND cost_element::text = 'FX_REVAL' AND (?::date IS NULL OR posting_date <= ?)""".trimIndent(),
            BigDecimal::class.java, projectId, d(asOf), d(asOf))!!

    /** 원장 행 1건(id · 귀속월) */
    fun ledgerRow(id: UUID?, periodYm: String?): Optional<LedgerRow> =
        jdbc.query("SELECT * FROM cst.cost_ledger_entry WHERE id = ? AND period_ym = ?", ledgerMapper, id, periodYm)
            .stream().findFirst()

    /** WBS 별 원장 합 (wbs_id NULL 제외): wbsId → [실, 표준] */
    fun actualCostByWbs(projectId: UUID?, asOf: LocalDate?): Map<UUID?, Array<BigDecimal>> {
        val out = HashMap<UUID?, Array<BigDecimal>>()
        jdbc.query("""
                SELECT wbs_id, coalesce(sum(amount_krw), 0) AS a, coalesce(sum(amount_std_krw), 0) AS s
                  FROM cst.cost_ledger_entry WHERE project_id = ? AND posting_date <= ? AND wbs_id IS NOT NULL
                   AND cost_element::text <> 'FX_REVAL'
                 GROUP BY wbs_id""".trimIndent(), RowCallbackHandler { rs ->
            out[rs.getObject("wbs_id", UUID::class.java)] = arrayOf(rs.getBigDecimal("a"), rs.getBigDecimal("s"))
        }, projectId, d(asOf))
        return out
    }

    @JvmRecord
    data class SnapshotPoint(val asOf: LocalDate?, val cpi: BigDecimal?)

    fun snapshotsBetween(projectId: UUID?, from: LocalDate?, toExclusive: LocalDate?): List<SnapshotPoint> {
        val out = ArrayList<SnapshotPoint>()
        jdbc.query("SELECT as_of, cpi FROM cst.evm_snapshot WHERE project_id = ? AND as_of >= ? AND as_of < ? " +
            "AND cpi IS NOT NULL ORDER BY as_of",
            RowCallbackHandler { rs -> out.add(SnapshotPoint(ld(rs, "as_of"), rs.getBigDecimal("cpi"))) },
            projectId, d(from), d(toExclusive))
        return out
    }

    fun upsertSnapshot(projectId: UUID?, asOf: LocalDate?, v: Map<String, BigDecimal?>, acStd: BigDecimal?,
                       level: String?, alertsJson: String?) {
        jdbc.update("""
                INSERT INTO cst.evm_snapshot(project_id, as_of, bac, pv, ev, ac, ac_std, cv, sv, cpi, spi, eac, etc, vac,
                       tcpi, alert_level, alerts, computed_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, now())
                ON CONFLICT (project_id, as_of) DO UPDATE SET bac = EXCLUDED.bac, pv = EXCLUDED.pv, ev = EXCLUDED.ev,
                       ac = EXCLUDED.ac, ac_std = EXCLUDED.ac_std, cv = EXCLUDED.cv, sv = EXCLUDED.sv, cpi = EXCLUDED.cpi,
                       spi = EXCLUDED.spi, eac = EXCLUDED.eac, etc = EXCLUDED.etc, vac = EXCLUDED.vac,
                       tcpi = EXCLUDED.tcpi, alert_level = EXCLUDED.alert_level, alerts = EXCLUDED.alerts,
                       computed_at = now()""".trimIndent(),
            projectId, d(asOf), v["bac"], v["pv"], v["ev"], v["ac"], acStd, v["cv"], v["sv"],
            v["cpi"], v["spi"], v["eac"], v["etc"], v["vac"], v["tcpi"], level, alertsJson)
    }

    private companion object {
        fun d(v: LocalDate?): Date? = if (v == null) null else Date.valueOf(v)

        fun ld(rs: ResultSet, col: String): LocalDate? = rs.getDate(col)?.toLocalDate()

        fun instant(rs: ResultSet, col: String): Instant? = rs.getTimestamp(col)?.toInstant()
    }
}
