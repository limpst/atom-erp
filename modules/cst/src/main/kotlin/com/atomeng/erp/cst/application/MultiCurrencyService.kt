package com.atomeng.erp.cst.application

import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.cst.adapter.out.persistence.CstJdbc
import com.atomeng.erp.cst.adapter.out.persistence.FxJdbc
import com.atomeng.erp.cst.domain.fx.CurrencyRules
import java.math.BigDecimal
import java.math.RoundingMode
import java.sql.Date
import java.time.LocalDate
import java.util.UUID
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 다통화 원가 (Notion 설계 아이디어 H "해외 · 다국어 지원", 2026-12-03).
 * - 외화 원가 수동 전기: 기준일(fxDate, 없으면 전기일) 적용 환율 → CostLedgerService.postForeignCost(원장 쓰기 진입점 하나 유지)
 * - 프로젝트 통화 보기: 수익성 · EVM 을 KRW(기존 계산 그대로)와 계약 원통화 두 벌로.
 *   원통화 값 = KRW 값 ÷ 평가 환율(asOf 이전 마지막 환율, 그 통화 자릿수 HALF_UP). 계약 금액은 계약 때 고정한 원통화 금액을 그대로 쓰고,
 *   계약 환율과 평가 환율 차이로 생기는 KRW 차이(환산 차이)를 따로 보여 준다. CPI · SPI 같은 지수는 통화와 무관해 KRW 값과 같다.
 * 기존 /profitability · /evm 응답 · 계산은 바꾸지 않는다(BillingMatchGoldenTest · EvmCalculatorTest 그대로).
 */
@Service
class MultiCurrencyService(
    private val jdbc: JdbcTemplate,
    private val fx: FxService,
    private val fxJdbc: FxJdbc,
    private val ledger: CostLedgerService,
    private val budgets: BudgetService,
    private val evm: EvmService,
    private val cst: CstJdbc,
) {

    @Transactional
    fun postForeignCost(projectId: UUID, sourceId: UUID?, wbsCode: String?, costElement: String?, postingDate: LocalDate,
                        currency: String?, origAmount: BigDecimal?, fxDate: LocalDate?, memo: String?): Map<String, Any?> {
        val exists = jdbc.queryForList("SELECT 1 FROM core.project WHERE id = ? AND deleted_at IS NULL", projectId)
        if (exists.isEmpty()) {
            throw DomainException(CstErrors.NOT_FOUND, "프로젝트 없음: $projectId")
        }
        val cur = FxService.currency(currency)
        val rate = fx.effective(cur, fxDate ?: postingDate)
        val ref = "FX " + (memo ?: "").let { if (it.length > 100) it.substring(0, 100) else it }
        val row = ledger.postForeignCost(CostLedgerService.ForeignCostPosting(sourceId, projectId, wbsCode, costElement,
            postingDate, cur, origAmount, rate, ref))
        val v = LinkedHashMap<String, Any?>()
        v["posted"] = row.isPresent
        v["sourceId"] = sourceId
        row.ifPresent { r ->
            v["entryId"] = r.id
            v["periodYm"] = r.periodYm
            v["origCurrency"] = r.origCurrency
            v["origAmount"] = r.origAmount
            v["amountKrw"] = r.amountKrw
            v["flags"] = r.flags
        }
        v["fx"] = FxService.rateView(rate)
        return v
    }

    /** 수익성 · EVM 의 KRW 값과 계약 원통화 값 */
    @Transactional(readOnly = true)
    fun currencyView(projectId: UUID, asOf: LocalDate, realCost: Boolean): Map<String, Any?> {
        val prof = budgets.profitability(projectId, realCost)
        val contract = fxJdbc.contractOf(projectId).orElse(null)
        val cur = (contract?.get("contract_currency") as String?) ?: CurrencyRules.KRW
        val warnings = ArrayList<String>()
        val v = LinkedHashMap<String, Any?>()
        v["projectId"] = projectId
        v["asOf"] = asOf
        v["basis"] = prof["basis"]
        v["reportingCurrency"] = CurrencyRules.KRW
        v["contractCurrency"] = cur
        v["contractMinorDigits"] = CurrencyRules.minorDigits(cur)
        v["contract"] = contract?.let {
            linkedMapOf("budgetRevNo" to it["rev_no"], "amountKrw" to it["contract_amount_krw"],
                "amountOrig" to it["contract_amount_orig"], "fxRateId" to it["contract_fx_rate_id"],
                "fxRate" to it["contract_fx_rate"], "fxDate" to (it["contract_fx_date"] as Date?)?.toLocalDate())
        }
        v["actualByCurrency"] = fxJdbc.actualByCurrency(projectId, realCost, null).map { r ->
            linkedMapOf("currency" to r["currency"], "origAmount" to r["orig_amount"], "amountKrw" to r["amount_krw"],
                "rows" to r["row_count"])
        }
        val krw = LinkedHashMap<String, Any?>()
        krw["contract"] = prof["contractAmountKrw"]
        krw["bac"] = prof["bacKrw"]
        krw["ac"] = prof["acKrw"]
        krw["margin"] = prof["marginKrw"]
        krw["marginPct"] = prof["marginPct"]
        krw["fxRevaluation"] = prof["fxRevaluationKrw"]
        krw["marginAfterFx"] = prof["marginAfterFxKrw"]
        v["profitabilityKrw"] = krw
        // V0073 원장에 기록한 외화환산손익(asOf 까지, 이익 + · 손실 −)과 마지막 평가 기록
        v["fxRevaluationKrw"] = cst.fxRevaluationTotal(projectId, asOf)
        v["latestRevaluation"] = jdbc.queryForList("""
                SELECT id, valuation_date, trigger_type, valuation_fx_rate, difference_krw, delta_krw, entry_id
                  FROM cst.fx_revaluation WHERE project_id = ? AND valuation_date <= ?
                 ORDER BY valuation_date DESC, created_at DESC LIMIT 1""".trimIndent(), projectId, Date.valueOf(asOf))
            .firstOrNull()?.let { r ->
                linkedMapOf("id" to r["id"], "valuationDate" to (r["valuation_date"] as Date?)?.toLocalDate(),
                    "trigger" to r["trigger_type"], "valuationFxRate" to r["valuation_fx_rate"],
                    "differenceKrw" to r["difference_krw"], "deltaKrw" to r["delta_krw"], "entryId" to r["entry_id"])
            }

        var valuation: FxService.Rate? = null
        if (cur != CurrencyRules.KRW) {
            valuation = fx.find(cur, asOf)
            if (valuation == null) {
                warnings.add("$asOf 이전 $cur 환율이 없어 원통화 값을 계산하지 못했다 — 환율을 넣으세요")
            }
        }
        v["valuationRate"] = valuation?.let { FxService.rateView(it) }
        if (valuation != null && valuation.staleDays > STALE_DAYS) {
            warnings.add("평가 환율이 ${valuation.staleDays}일 전 값(${valuation.rateDate}) — 최신 환율을 넣으세요")
        }
        if (cur == CurrencyRules.KRW) {
            v["profitabilityOrig"] = krw
        } else if (valuation != null) {
            val rate = valuation.krwPerUnit
            val o = LinkedHashMap<String, Any?>()
            val contractOrig = contract?.get("contract_amount_orig") as BigDecimal?
            val ac = prof["acKrw"] as BigDecimal?
            val acOrig = ac?.let { CurrencyRules.fromKrw(it, rate, cur) }
            o["contract"] = contractOrig
            o["bac"] = (prof["bacKrw"] as BigDecimal?)?.let { CurrencyRules.fromKrw(it, rate, cur) }
            o["ac"] = acOrig
            o["margin"] = if (contractOrig == null || acOrig == null) null else contractOrig.subtract(acOrig)
            o["marginPct"] = if (contractOrig == null || acOrig == null || contractOrig.signum() == 0) null
            else contractOrig.subtract(acOrig).multiply(BigDecimal.valueOf(100)).divide(contractOrig, 2, RoundingMode.HALF_UP)
            v["profitabilityOrig"] = o
            // 환산 차이: 계약 원통화 금액을 평가 환율로 다시 바꾼 KRW − 계약 때 고정한 KRW
            if (contract != null && contractOrig != null) {
                val reval = CurrencyRules.toKrw(contractOrig, rate)
                val fixed = contract["contract_amount_krw"] as BigDecimal
                v["contractRevaluation"] = linkedMapOf("contractKrwAtValuation" to reval,
                    "contractKrwAtContract" to fixed, "differenceKrw" to reval.subtract(fixed),
                    "recordedKrw" to cst.fxRevaluationTotal(projectId, asOf))
            }
        }

        try {
            val e = evm.calculate(projectId, asOf, realCost)
            val r = e.result
            val money = linkedMapOf("bac" to r.bac, "pv" to r.pv, "ev" to r.ev, "ac" to r.ac, "cv" to r.cv, "sv" to r.sv,
                "eac" to r.eac, "etc" to r.etc, "vac" to r.vac)
            val idx = linkedMapOf<String, Any?>("cpi" to r.cpi, "spi" to r.spi, "tcpi" to r.tcpi)
            v["evm"] = linkedMapOf("acBasis" to e.acBasis, "budgetRevNo" to e.budgetRevNo, "level" to e.assessment.level,
                "krw" to money, "indices" to idx, "fxRevaluationKrw" to e.fxRevaluationKrw,
                "orig" to when {
                    cur == CurrencyRules.KRW -> money
                    valuation != null -> money.mapValues { CurrencyRules.fromKrw(it.value, valuation.krwPerUnit, cur) }
                    else -> null
                })
        } catch (ex: DomainException) {
            v["evm"] = null
            warnings.add("EVM 없음: " + ex.message)
        }
        v["warnings"] = warnings
        return v
    }

    companion object {
        /** 평가 환율이 이만큼(일) 넘게 묵으면 경고 */
        const val STALE_DAYS: Long = 7
    }
}
