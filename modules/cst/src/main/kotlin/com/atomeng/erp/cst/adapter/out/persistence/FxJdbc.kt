package com.atomeng.erp.cst.adapter.out.persistence

import java.math.BigDecimal
import java.sql.Date
import java.time.LocalDate
import java.util.Optional
import java.util.UUID
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowCallbackHandler
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Repository

/**
 * 다통화(V0067) 영속 — 외화 원장 행의 환율 근거 cst.ledger_fx(append-only) · 원통화 합계 · 계약 통화 읽기.
 * 원장 행 자체 쓰기는 CostLedgerService → CstJdbc.insertLedger 하나(ArchitectureRulesTest)이고, 이 표는 그 직후 같은 트랜잭션에서 쓴다.
 */
@Repository
class FxJdbc(private val jdbc: JdbcTemplate) {

    @JvmRecord
    data class LedgerFx(val entryId: UUID?, val periodYm: String?, val currency: String?, val fxRateId: UUID?,
                        val rateDate: LocalDate?, val krwPerUnit: BigDecimal?, val source: String?)

    fun insertLedgerFx(x: LedgerFx) {
        jdbc.update("""
                INSERT INTO cst.ledger_fx(entry_id, period_ym, currency, fx_rate_id, rate_date, krw_per_unit, source)
                VALUES (?, ?, ?, ?, ?, ?, ?)""".trimIndent(), x.entryId, x.periodYm, x.currency, x.fxRateId,
            x.rateDate?.let { Date.valueOf(it) }, x.krwPerUnit, x.source)
    }

    fun ledgerFx(entryId: UUID?): Optional<LedgerFx> =
        jdbc.query("SELECT * FROM cst.ledger_fx WHERE entry_id = ?", RowMapper { rs, _ ->
            LedgerFx(rs.getObject("entry_id", UUID::class.java), rs.getString("period_ym"), rs.getString("currency"),
                rs.getObject("fx_rate_id", UUID::class.java), rs.getDate("rate_date")?.toLocalDate(),
                rs.getBigDecimal("krw_per_unit"), rs.getString("source"))
        }, entryId).stream().findFirst()

    /** 프로젝트 외화 원장 행의 환율 근거(entry_id → 근거) */
    fun ledgerFxOfProject(projectId: UUID?): Map<UUID, LedgerFx> {
        val out = HashMap<UUID, LedgerFx>()
        jdbc.query("""
                SELECT x.* FROM cst.ledger_fx x JOIN cst.cost_ledger_entry e ON e.id = x.entry_id AND e.period_ym = x.period_ym
                 WHERE e.project_id = ?""".trimIndent(), RowCallbackHandler { rs ->
            val id = rs.getObject("entry_id", UUID::class.java)
            out[id] = LedgerFx(id, rs.getString("period_ym"), rs.getString("currency"),
                rs.getObject("fx_rate_id", UUID::class.java), rs.getDate("rate_date")?.toLocalDate(),
                rs.getBigDecimal("krw_per_unit"), rs.getString("source"))
        }, projectId)
        return out
    }

    /**
     * 원통화별 실적원가 — (통화, 원통화 합계, KRW 합계). KRW 행은 원통화 = KRW 기준 열(실단가 · 표준단가)이고,
     * 외화 행은 orig_amount(외화 행은 인건비가 아니라 급여 역산 위험 없음). 외화환산손익 행(FX_REVAL, V0073)은 원가가 아니라 뺀다.
     */
    fun actualByCurrency(projectId: UUID?, realCost: Boolean, asOf: LocalDate?): List<Map<String, Any?>> {
        val col = if (realCost) "amount_krw" else "amount_std_krw"
        return jdbc.queryForList("""
                SELECT orig_currency AS currency,
                       sum(CASE WHEN orig_currency = 'KRW' THEN $col ELSE orig_amount END) AS orig_amount,
                       sum($col) AS amount_krw, count(*) AS row_count
                  FROM cst.cost_ledger_entry
                 WHERE project_id = ? AND (?::date IS NULL OR posting_date <= ?) AND cost_element::text <> 'FX_REVAL'
                 GROUP BY orig_currency ORDER BY (orig_currency <> 'KRW'), orig_currency""".trimIndent(),
            projectId, asOf?.let { Date.valueOf(it) }, asOf?.let { Date.valueOf(it) })
    }

    /** 최신 Baseline(APPROVED · CLOSED) 의 계약 통화 정보 — 없으면 empty */
    fun contractOf(projectId: UUID?): Optional<Map<String, Any?>> =
        jdbc.queryForList("""
                SELECT id, rev_no, status, contract_amount_krw, bac_krw, contract_currency, contract_amount_orig,
                       contract_fx_rate_id, contract_fx_rate, contract_fx_date
                  FROM cst.budget_revision
                 WHERE project_id = ? AND status IN ('APPROVED','CLOSED') AND deleted_at IS NULL
                 ORDER BY rev_no DESC LIMIT 1""".trimIndent(), projectId).stream().findFirst()
}
