package com.atomeng.erp.cst.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.cst.adapter.out.persistence.CstJdbc
import com.atomeng.erp.cst.domain.fx.CurrencyRules
import com.atomeng.erp.cst.domain.shared.PeriodYm
import java.math.BigDecimal
import java.sql.Date
import java.time.LocalDate
import java.util.UUID
import org.springframework.beans.factory.annotation.Value
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

/**
 * 외화환산손익(FX revaluation gain/loss, 미실현) 평가 · 원장 기록 (V0073, 묶음 L 2026-12-03).
 *
 * 평가 대상: 최신 Baseline(APPROVED · CLOSED) 의 계약 통화가 KRW 가 아닌 프로젝트. 계약 원통화 전액을 평가일 이전 마지막 환율로
 * 다시 환산한 KRW 와 계약 때 고정한 KRW 의 차이(누계, 이익 + · 손실 −)를 원장에 남긴다.
 * - 원장 쓰기는 [CostLedgerService] 만(원장 불변 트리거 유지): 직전 평가 행을 역분개(REVERSAL)하고 새 누계로 다시 기록한다.
 *   차이가 직전과 같으면 원장은 건드리지 않고 평가 기록만 남긴다(직전 원장 행이 그대로 유효).
 * - 멱등 키 = (프로젝트 · 통화 · 평가일): 같은 날 다시 실행하면 기존 기록을 돌려준다(UNCHANGED). 평가일은 앞으로만 간다 —
 *   마지막 평가일보다 이른 날은 건너뛴다(SKIPPED_EARLIER). 환율을 정정했으면 다음 평가일에 다시 실행한다.
 * - 실행: 수동(FIN · ADMIN, cst:fx-reval:run) · 월 마감([PeriodService.close] 가 그 달 말일로 부름).
 * - 월 마감 환율 관문(묶음 V 2026-12-04, 사용자 결정): 평가 대상 프로젝트의 통화에 평가일(그 달 말일) 유효 환율이 없으면
 *   [PeriodService.close] 가 409 CST-409-041 로 막는다([missingRatesForPeriodClose]). "유효" = 평가일 이전(같은 날 포함) 마지막 환율이
 *   평가일에서 `atom.cst.fx.close-rate-max-age-days`(기본 7일 = 화면의 "오래된 환율" 경고 기준) 안.
 *   7일은 사용자 결정 2026-12-04(말일 전 7일 안에 확정한 환율만 유효, application.yml 에 같은 값과 주석). 월 마감 평가 대상은
 *   계약 환율 일자 ≤ 평가일인 계약만(그 달 말일 뒤에 고정한 계약은 그 달 평가 대상이 아니다).
 * - 더존 전표(V0082): 원장이 움직인 평가는 같은 트랜잭션에서 [FxRevaluationVoucherService] 로 전표를 만든다(매핑 없으면 FAILED 기록만).
 * 실현 손익 · 미수 잔액 기준 평가는 설계에 없어 두지 않는다(⚠️ 확인 필요).
 */
@Service
class FxRevaluationService(
    private val jdbc: JdbcTemplate,
    private val cst: CstJdbc,
    private val fx: FxService,
    private val ledger: CostLedgerService,
    private val audit: AuditLog,
    private val actor: CurrentActor,
    private val vouchers: FxRevaluationVoucherService,
    @Value("\${atom.cst.fx.close-rate-max-age-days:7}") private val closeRateMaxAgeDays: Long,
) {

    /** 수동 실행 — projectId · currency 가 없으면 외화 계약 프로젝트 전부 */
    @Transactional
    fun run(valuationDate: LocalDate?, projectId: UUID?, currency: String?, note: String?): Map<String, Any?> {
        if (valuationDate == null) {
            throw DomainException(CstErrors.INVALID, "평가일이 없습니다")
        }
        val cur = if (currency == null || currency.isEmpty()) null else FxService.currency(currency)
        if (projectId != null && jdbc.queryForList("SELECT 1 FROM core.project WHERE id = ? AND deleted_at IS NULL",
                projectId).isEmpty()) {
            throw DomainException(CstErrors.NOT_FOUND, "프로젝트 없음: $projectId")
        }
        val results = revalue(valuationDate, projectId, cur, TRIGGER_MANUAL, note)
        val v = LinkedHashMap<String, Any?>()
        v["valuationDate"] = valuationDate
        v["trigger"] = TRIGGER_MANUAL
        v["results"] = results
        v["posted"] = results.count { it["status"] == STATUS_POSTED }
        return v
    }

    /** 월 마감 평가 — 그 달 말일 기준, 마감 트랜잭션 안에서(PeriodService.close) */
    @Transactional(propagation = Propagation.MANDATORY)
    fun revalueForPeriodClose(period: PeriodYm): List<Map<String, Any?>> =
        revalue(period.lastDay(), null, null, TRIGGER_PERIOD_CLOSE, "월 마감 " + period.value(), contractFixedBy = period.lastDay())

    /**
     * 월 마감 환율 관문(묶음 V) — 평가일(그 달 말일) 유효 환율이 없는 통화와 그 통화의 평가 대상 프로젝트. 빈 목록이면 통과.
     * 대상 = 월 마감 평가가 실제로 환율을 쓸 프로젝트: 외화 계약(최신 Baseline) · 계약 환율 일자 ≤ 평가일 ·
     * 그 평가일보다 늦은 평가 기록이 없음(있으면 SKIPPED_EARLIER 로 환율을 쓰지 않는다). 외화 계약이 없는 통화는 보지 않는다.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    fun missingRatesForPeriodClose(period: PeriodYm): List<Map<String, Any?>> {
        val date = period.lastDay()
        val byCurrency = LinkedHashMap<String, MutableList<Map<String, Any?>>>()
        for (c in contracts(null, null, contractFixedBy = date)) {
            val projectId = c["project_id"] as UUID
            val cur = (c["contract_currency"] as String).trim()
            val latest = latest(projectId, cur)
            if (latest != null && (latest["valuation_date"] as Date).toLocalDate().isAfter(date)) {
                continue
            }
            byCurrency.getOrPut(cur) { ArrayList() }.add(linkedMapOf("projectId" to projectId, "projectNo" to c["project_no"]))
        }
        val out = ArrayList<Map<String, Any?>>()
        for ((cur, projects) in byCurrency) {
            val rate = fx.find(cur, date)
            if (rate?.id != null && rate.staleDays <= closeRateMaxAgeDays) {
                continue
            }
            val v = LinkedHashMap<String, Any?>()
            v["currency"] = cur
            v["valuationDate"] = date
            v["latestRateDate"] = rate?.rateDate
            v["staleDays"] = rate?.staleDays
            v["maxAgeDays"] = closeRateMaxAgeDays
            v["reason"] = if (rate?.id == null) "NO_RATE" else "STALE_RATE"
            v["projects"] = java.util.List.copyOf(projects)
            out.add(v)
        }
        return out
    }

    fun closeRateMaxAgeDays(): Long = closeRateMaxAgeDays

    private fun contracts(projectId: UUID?, currency: String?, contractFixedBy: LocalDate?):
        List<Map<String, Any?>> {
        val fixedBy = if (contractFixedBy == null) null else Date.valueOf(contractFixedBy)
        return jdbc.queryForList("""
                SELECT p.id AS project_id, p.project_no, br.id AS revision_id, br.contract_currency, br.contract_amount_orig,
                       br.contract_amount_krw, br.contract_fx_rate
                  FROM core.project p
                  JOIN LATERAL (SELECT r.* FROM cst.budget_revision r
                                 WHERE r.project_id = p.id AND r.status IN ('APPROVED','CLOSED') AND r.deleted_at IS NULL
                                 ORDER BY r.rev_no DESC LIMIT 1) br ON true
                 WHERE p.deleted_at IS NULL AND br.contract_currency <> 'KRW'
                   AND (?::uuid IS NULL OR p.id = ?) AND (?::text IS NULL OR br.contract_currency = ?)
                   AND (?::date IS NULL OR br.contract_fx_date <= ?)
                 ORDER BY p.project_no, p.id""".trimIndent(), projectId, projectId, currency, currency, fixedBy, fixedBy)
    }

    private fun revalue(date: LocalDate, projectId: UUID?, currency: String?, trigger: String,
                        note: String?, contractFixedBy: LocalDate? = null): List<Map<String, Any?>> {
        val contracts = contracts(projectId, currency, contractFixedBy)
        if (projectId != null && contracts.isEmpty()) {
            return listOf(linkedMapOf("projectId" to projectId, "status" to STATUS_NOT_FOREIGN,
                "message" to "승인된 실행예산의 계약 통화가 외화가 아닙니다 — 평가할 것이 없습니다"))
        }
        return contracts.map { revalueOne(it, date, trigger, note) }
    }

    private fun revalueOne(c: Map<String, Any?>, date: LocalDate, trigger: String, note: String?): Map<String, Any?> {
        val projectId = c["project_id"] as UUID
        val cur = (c["contract_currency"] as String).trim()
        val out = LinkedHashMap<String, Any?>()
        out["projectId"] = projectId
        out["projectNo"] = c["project_no"]
        out["currency"] = cur
        // 같은 프로젝트 · 통화 평가는 하나씩(동시 실행 · 월 마감 경합)
        jdbc.queryForList("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "cst-fx-reval:$projectId:$cur")
        val same = find(projectId, cur, date)
        if (same != null) {
            out["status"] = STATUS_UNCHANGED
            out["revaluation"] = view(same)
            fx.find(cur, date)?.let { r ->
                if (r.id != same["valuation_fx_rate_id"]) {
                    out["message"] = "같은 평가일 기록이 이미 있습니다 — 그 뒤 환율이 바뀌었으면 다음 평가일로 다시 실행하세요"
                }
            }
            return out
        }
        val latest = latest(projectId, cur)
        if (latest != null && (latest["valuation_date"] as Date).toLocalDate().isAfter(date)) {
            out["status"] = STATUS_SKIPPED_EARLIER
            out["message"] = "마지막 평가일(" + latest["valuation_date"] + ")보다 이른 날은 평가하지 않습니다"
            out["revaluation"] = view(latest)
            return out
        }
        val rate = fx.find(cur, date)
        if (rate?.id == null) {
            out["status"] = STATUS_SKIPPED_NO_RATE
            out["message"] = "$date 이전 $cur 환율이 없어 평가하지 못했습니다 — 환율을 먼저 넣으세요"
            return out
        }
        val orig = c["contract_amount_orig"] as BigDecimal
        val fixed = c["contract_amount_krw"] as BigDecimal
        val revalued = CurrencyRules.toKrw(orig, rate.krwPerUnit)
        val diff = revalued.subtract(fixed)
        val prevDiff = (latest?.get("difference_krw") as BigDecimal?) ?: BigDecimal.ZERO
        val delta = diff.subtract(prevDiff)
        val id = UuidV7.next()
        val ym = PeriodYm.of(date)
        val ref = "FX REVAL $cur $date"
        var entryId: UUID? = latest?.get("entry_id") as UUID?
        var entryYm: String? = latest?.get("entry_period_ym") as String?
        var reversed: UUID? = null
        if (delta.signum() != 0) {
            if (entryId != null) {
                val prevRow = cst.ledgerRow(entryId, entryYm).orElseThrow {
                    IllegalStateException("직전 환산손익 원장 행이 없습니다: $entryId")
                }
                ledger.reverse(prevRow, ym, "$ref 직전 평가 역분개")
                reversed = entryId
            }
            entryId = null
            entryYm = null
            if (diff.signum() != 0) {
                val row = ledger.postFxRevaluation(CostLedgerService.FxRevaluationPosting(id, projectId, date, cur, diff,
                    rate, ref)).orElseThrow { IllegalStateException("환산손익 원장 행이 이미 있습니다: $id") }
                entryId = row.id
                entryYm = row.periodYm
            }
        }
        val by = actor.actorIdOrSystem()
        jdbc.update("""
                INSERT INTO cst.fx_revaluation(id, project_id, currency, valuation_date, trigger_type, budget_revision_id,
                       contract_amount_orig, contract_amount_krw, contract_fx_rate, valuation_fx_rate_id, valuation_fx_rate,
                       valuation_rate_date, revalued_krw, difference_krw, previous_id, delta_krw, entry_id, entry_period_ym,
                       reversed_entry_id, note, created_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""".trimIndent(),
            id, projectId, cur, Date.valueOf(date), trigger, c["revision_id"], orig, fixed, c["contract_fx_rate"], rate.id,
            rate.krwPerUnit, Date.valueOf(rate.rateDate!!), revalued, diff, latest?.get("id"), delta, entryId, entryYm,
            reversed, note, by)
        audit.append("CST", AuditLog.Action.CREATE, "fx_revaluation", id, null,
            java.util.Map.of("projectId", projectId.toString(), "currency", cur, "valuationDate", date.toString(),
                "differenceKrw", diff.toPlainString(), "deltaKrw", delta.toPlainString(), "trigger", trigger))
        out["status"] = STATUS_POSTED
        out["revaluation"] = view(find(projectId, cur, date)!!)
        if (delta.signum() != 0) {
            // 원장이 움직였으면 더존 전표(V0082). 매핑이 없으면 FAILED 기록만 — 평가 · 마감은 막지 않는다
            out["voucher"] = vouchers.generateAfterRevaluation(id)
        }
        if (rate.staleDays > MultiCurrencyService.STALE_DAYS) {
            out["message"] = "평가 환율이 ${rate.staleDays}일 전 값(${rate.rateDate})입니다"
        }
        return out
    }

    /** 평가 기록(최근 순) — 프로젝트 · 통화 · 기간 필터 */
    @Transactional(readOnly = true)
    fun list(projectId: UUID?, currency: String?, from: LocalDate?, to: LocalDate?): List<Map<String, Any?>> {
        val cur = if (currency == null || currency.isEmpty()) null else FxService.currency(currency)
        return jdbc.queryForList("""
                SELECT f.*, p.project_no FROM cst.fx_revaluation f JOIN core.project p ON p.id = f.project_id
                 WHERE (?::uuid IS NULL OR f.project_id = ?) AND (?::text IS NULL OR f.currency = ?)
                   AND (?::date IS NULL OR f.valuation_date >= ?) AND (?::date IS NULL OR f.valuation_date <= ?)
                 ORDER BY f.valuation_date DESC, f.created_at DESC LIMIT 500""".trimIndent(),
            projectId, projectId, cur, cur, d(from), d(from), d(to), d(to)).map { view(it) }
    }

    private fun find(projectId: UUID, cur: String, date: LocalDate): Map<String, Any?>? =
        jdbc.queryForList("""
                SELECT f.*, p.project_no FROM cst.fx_revaluation f JOIN core.project p ON p.id = f.project_id
                 WHERE f.project_id = ? AND f.currency = ? AND f.valuation_date = ?""".trimIndent(),
            projectId, cur, Date.valueOf(date)).firstOrNull()

    private fun latest(projectId: UUID, cur: String): Map<String, Any?>? =
        jdbc.queryForList("""
                SELECT * FROM cst.fx_revaluation WHERE project_id = ? AND currency = ?
                 ORDER BY valuation_date DESC, created_at DESC LIMIT 1""".trimIndent(), projectId, cur).firstOrNull()

    companion object {
        const val TRIGGER_MANUAL = "MANUAL"
        const val TRIGGER_PERIOD_CLOSE = "PERIOD_CLOSE"
        const val STATUS_POSTED = "POSTED"
        const val STATUS_UNCHANGED = "UNCHANGED"
        const val STATUS_SKIPPED_EARLIER = "SKIPPED_EARLIER"
        const val STATUS_SKIPPED_NO_RATE = "SKIPPED_NO_RATE"
        const val STATUS_NOT_FOREIGN = "NOT_FOREIGN"

        private fun d(x: LocalDate?): Date? = if (x == null) null else Date.valueOf(x)

        private fun view(r: Map<String, Any?>): Map<String, Any?> {
            val v = LinkedHashMap<String, Any?>()
            v["id"] = r["id"]
            v["projectId"] = r["project_id"]
            v["projectNo"] = r["project_no"]
            v["currency"] = (r["currency"] as String?)?.trim()
            v["valuationDate"] = (r["valuation_date"] as Date?)?.toLocalDate()
            v["kind"] = r["kind"]
            v["trigger"] = r["trigger_type"]
            v["budgetRevisionId"] = r["budget_revision_id"]
            v["contractAmountOrig"] = r["contract_amount_orig"]
            v["contractAmountKrw"] = r["contract_amount_krw"]
            v["contractFxRate"] = r["contract_fx_rate"]
            v["valuationFxRateId"] = r["valuation_fx_rate_id"]
            v["valuationFxRate"] = r["valuation_fx_rate"]
            v["valuationRateDate"] = (r["valuation_rate_date"] as Date?)?.toLocalDate()
            v["revaluedKrw"] = r["revalued_krw"]
            v["differenceKrw"] = r["difference_krw"]
            v["deltaKrw"] = r["delta_krw"]
            v["previousId"] = r["previous_id"]
            v["entryId"] = r["entry_id"]
            v["entryPeriodYm"] = r["entry_period_ym"]
            v["reversedEntryId"] = r["reversed_entry_id"]
            v["note"] = r["note"]
            v["createdBy"] = r["created_by"]
            v["createdAt"] = r["created_at"]
            return v
        }
    }
}
