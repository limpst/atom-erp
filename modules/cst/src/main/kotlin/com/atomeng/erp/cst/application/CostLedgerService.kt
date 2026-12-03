package com.atomeng.erp.cst.application

import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.cst.adapter.out.persistence.CstJdbc
import com.atomeng.erp.cst.adapter.out.persistence.CstJdbc.LedgerRow
import com.atomeng.erp.cst.adapter.out.persistence.FxJdbc
import com.atomeng.erp.cst.domain.fx.CurrencyRules
import com.atomeng.erp.cst.domain.ledger.LaborCost
import com.atomeng.erp.cst.domain.shared.Money
import com.atomeng.erp.cst.domain.shared.PeriodYm
import com.atomeng.erp.hrq.api.HrqQueryApi
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Optional
import java.util.UUID
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

/**
 * 원가 원장 쓰기의 **유일한** 진입점 (08-IMPL Step 6 DoD). append-only: 정정은 음수 REVERSAL 행(reversal_of) + 재기록.
 * - 멱등 1차: 원천(source_type, source_id) 이 이미 전기됐으면 건너뜀(월이 달라도) — 2차: DB UNIQUE NULLS NOT DISTINCT
 * - 귀속월: 요청 월이 CLOSED 면 다음 OPEN 월 (BR-CST-012·015 ④)
 * - 인건비: 근무일 기준 등급(hrq::api HrqQueryApi) × 근무일 기준 표준단가 + 근무월 실단가(없으면 표준단가, 플래그)
 *
 * 실단가 금액은 급여 역산이 가능하므로 로그에 남기지 않는다.
 */
@Service
class CostLedgerService(
    private val jdbc: CstJdbc,
    private val periods: PeriodService,
    private val rates: RateService,
    private val hrq: HrqQueryApi,
    private val actor: CurrentActor,
    private val fxJdbc: FxJdbc,
) {

    /** 타임시트 1행 전기 요청 (confirmed 의 line, corrected 의 새 리비전) */
    @JvmRecord
    data class LaborPosting(val entryId: UUID?, val projectId: UUID?, val wbsCode: String?, val employeeId: UUID?,
                            val workDate: LocalDate?, val workType: String?, val hours: BigDecimal?,
                            val requestedPeriod: PeriodYm?, val sourceRef: String?)

    /** 일반 원가(경비·장비 등) 전기 요청 — KRW 금액 */
    @JvmRecord
    data class CostPosting(val sourceType: String?, val sourceId: UUID?, val projectId: UUID?, val wbsCode: String?,
                           val costElement: String?, val postingDate: LocalDate?, val requestedPeriod: PeriodYm?,
                           val amountKrw: BigDecimal?, val qty: BigDecimal?, val employeeId: UUID?,
                           val sourceRef: String?, val flags: List<String>?)

    /**
     * 외화 원가 수동 전기(다통화 V0067, 2026-12-03) — 해외 현장 경비 · 현지 외주 등 원통화 금액 + 적용 환율.
     * 원장 행: source_type ADJUST · flags FX_MANUAL · orig_currency/orig_amount(ISO 4217 자릿수) · fx_rate · amount_krw =
     * amount_std_krw = 원통화 × 환율(원 단위 HALF_UP 1회). 인건비(LABOR)는 타임시트가 유일한 원천이라 받지 않는다.
     * 멱등: (ADJUST, sourceId) 가 이미 있으면 건너뜀.
     */
    @JvmRecord
    data class ForeignCostPosting(val sourceId: UUID?, val projectId: UUID?, val wbsCode: String?, val costElement: String?,
                                  val postingDate: LocalDate?, val currency: String?, val origAmount: BigDecimal?,
                                  val rate: FxService.Rate, val sourceRef: String?)

    @Transactional(propagation = Propagation.MANDATORY)
    fun postForeignCost(p: ForeignCostPosting): Optional<LedgerRow> {
        if (p.costElement == null || !ELEMENTS.contains(p.costElement) || p.costElement == "LABOR") {
            throw DomainException(CstErrors.INVALID, "외화 원가요소(인건비 제외): " + p.costElement)
        }
        val cur = FxService.currency(p.currency)
        if (cur == CurrencyRules.KRW || cur != p.rate.currency) {
            throw DomainException(FxService.FX_INVALID, "외화 원가는 KRW 가 아닌 통화와 그 통화 환율로만: $cur")
        }
        if (jdbc.findPosted("ADJUST", p.sourceId).isPresent) {
            return Optional.empty()
        }
        val orig = FxService.guard { CurrencyRules.normalizeAmount(cur, p.origAmount) }
        if (orig.signum() <= 0) {
            throw DomainException(FxService.FX_INVALID, "외화 원가 금액은 0 보다 커야 합니다(정정은 역분개)")
        }
        val krw = CurrencyRules.toKrw(orig, p.rate.krwPerUnit)
        val requested = PeriodYm.of(p.postingDate!!)
        val period = periods.attribution(requested)
        val flags = ArrayList<String>(java.util.List.of(FLAG_FX_MANUAL))
        if (period != requested) {
            flags.add("PERIOD_SHIFTED")
        }
        val row = LedgerRow(UuidV7.next(), p.projectId, jdbc.wbsIdOf(p.projectId, p.wbsCode).orElse(null),
            p.postingDate, period.value(), "ADJUST", p.sourceId, p.costElement, null, null, null, null, null,
            krw, krw, cur, orig, p.rate.krwPerUnit, null, p.sourceRef, flags, actor.actorIdOrSystem())
        val inserted = jdbc.insertLedger(row)
        inserted.ifPresent {
            fxJdbc.insertLedgerFx(FxJdbc.LedgerFx(row.id, row.periodYm, cur, p.rate.id, p.rate.rateDate,
                p.rate.krwPerUnit, p.rate.source))
        }
        return inserted.map { row }
    }

    /**
     * 외화환산손익(미실현) 1행 요청(V0073, 2026-12-03). differenceKrw = 누계 환산 차이(이익 +, 손실 −).
     * sourceId = cst.fx_revaluation.id(평가 1회), rate = 평가 환율(근거를 ledger_fx 에 남김).
     */
    @JvmRecord
    data class FxRevaluationPosting(val sourceId: UUID?, val projectId: UUID?, val postingDate: LocalDate?,
                                    val currency: String?, val differenceKrw: BigDecimal?, val rate: FxService.Rate,
                                    val sourceRef: String?)

    /**
     * 외화환산손익 원장 행(V0073) — source_type ADJUST · cost_element FX_REVAL · flags FX_REVAL, UNREALIZED.
     * 원장 부호는 원가 기준: amount_krw = amount_std_krw = −differenceKrw(손실이면 양수). 원통화 칸은 KRW(환산 차이는 KRW 금액)이고,
     * 평가 환율 근거(통화 · 환율 행 · 일자)는 cst.ledger_fx 에 남긴다. 차이 0 은 기록하지 않는다(호출자가 거름).
     * 멱등: (ADJUST, sourceId) 가 이미 있으면 건너뜀. 정정은 [reverse] + 새 평가.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    fun postFxRevaluation(p: FxRevaluationPosting): Optional<LedgerRow> {
        val cur = FxService.currency(p.currency)
        if (cur == CurrencyRules.KRW || cur != p.rate.currency || p.rate.id == null) {
            throw DomainException(FxService.FX_INVALID, "환산손익은 외화 통화와 그 통화 환율 행으로만: $cur")
        }
        val diff = p.differenceKrw
        if (diff == null || diff.signum() == 0 || diff.stripTrailingZeros().scale() > 0) {
            throw DomainException(CstErrors.INVALID, "환산 차이는 0 이 아닌 원 단위 금액이어야 합니다: $diff")
        }
        if (jdbc.findPosted("ADJUST", p.sourceId).isPresent) {
            return Optional.empty()
        }
        val amount = diff.negate().setScale(0)
        val requested = PeriodYm.of(p.postingDate!!)
        val period = periods.attribution(requested)
        val flags = ArrayList<String>(java.util.List.of(FLAG_FX_REVAL, FLAG_UNREALIZED))
        if (period != requested) {
            flags.add("PERIOD_SHIFTED")
        }
        val row = LedgerRow(UuidV7.next(), p.projectId, null, p.postingDate, period.value(), "ADJUST", p.sourceId,
            FX_REVAL_ELEMENT, null, null, null, null, null, amount, amount, CurrencyRules.KRW, amount.setScale(2),
            BigDecimal.ONE, null, p.sourceRef, flags, actor.actorIdOrSystem())
        val inserted = jdbc.insertLedger(row)
        inserted.ifPresent {
            fxJdbc.insertLedgerFx(FxJdbc.LedgerFx(row.id, row.periodYm, cur, p.rate.id, p.rate.rateDate,
                p.rate.krwPerUnit, p.rate.source))
        }
        return inserted.map { row }
    }

    /** @return 새로 기록한 원장 행(이미 전기된 원천이면 empty) */
    @Transactional(propagation = Propagation.MANDATORY)
    fun postLabor(p: LaborPosting): Optional<LedgerRow> {
        if (jdbc.findPosted("TIMESHEET", p.entryId).isPresent) {
            log.debug("TIMESHEET {} 이미 전기됨 — 건너뜀", p.entryId)
            return Optional.empty()
        }
        val period = periods.attribution(p.requestedPeriod!!)
        val grade: String = hrq.gradeOf(p.employeeId, p.workDate).orElse("UNGRADED")
        val std = rates.resolve("STD_LABOR", grade, p.workDate)          // 발생일 기준(08-IMPL Step 3 팁)
        val real: BigDecimal? = jdbc.realDailyCost(p.employeeId, PeriodYm.of(p.workDate!!).value()).orElse(null)
        val c = LaborCost.compute(p.hours, std, real)
        val flags = ArrayList<String>()
        if (c.realRateFallback) {
            flags.add(LaborCost.FLAG_REAL_RATE_FALLBACK)
        }
        if (period != p.requestedPeriod) {
            flags.add("PERIOD_SHIFTED")
        }
        val row = LedgerRow(UuidV7.next(), p.projectId, jdbc.wbsIdOf(p.projectId, p.wbsCode).orElse(null),
            p.workDate, period.value(), "TIMESHEET", p.entryId, "LABOR", p.employeeId, grade, p.workType,
            c.hours, c.mandays, c.amountReal.amount, c.amountStd.amount, "KRW", c.origAmount,
            BigDecimal.ONE, null, p.sourceRef, flags, actor.actorIdOrSystem())
        return jdbc.insertLedger(row).map { row }
    }

    /**
     * 역분개: 원 행과 같은 금액·수량의 음수 REVERSAL 행(reversal_of = 원 행). 귀속월은 requested(정정·취소 월) 기준.
     * @return 새 역분개 행(이미 역분개된 원 행이면 empty)
     */
    @Transactional(propagation = Propagation.MANDATORY)
    fun reverse(original: LedgerRow, requested: PeriodYm, sourceRef: String?): Optional<LedgerRow> {
        if ("REVERSAL" == original.sourceType) {
            throw DomainException(CstErrors.INVALID, "역분개 행은 다시 역분개할 수 없습니다")
        }
        if (jdbc.isReversed(original.id)) {
            log.debug("원장 {} 이미 역분개됨 — 건너뜀", original.id)
            return Optional.empty()
        }
        val period = periods.attribution(requested)
        val rev = LedgerRow(UuidV7.next(), original.projectId, original.wbsId, original.postingDate,
            period.value(), "REVERSAL", original.sourceId, original.costElement, original.employeeId,
            original.gradeCode, original.workType, neg(original.hours), neg(original.qty),
            original.amountKrw!!.negate(), original.amountStdKrw!!.negate(), original.origCurrency,
            original.origAmount!!.negate(), original.fxRate, original.id, sourceRef, java.util.List.of(),
            actor.actorIdOrSystem())
        val inserted = jdbc.insertLedger(rev)
        // 다통화(V0067): 외화 원 행이면 같은 환율 근거를 역분개 행에도 남긴다
        inserted.ifPresent {
            fxJdbc.ledgerFx(original.id).ifPresent { x ->
                fxJdbc.insertLedgerFx(FxJdbc.LedgerFx(rev.id, rev.periodYm, x.currency, x.fxRateId, x.rateDate,
                    x.krwPerUnit, x.source))
            }
        }
        return inserted.map { rev }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    fun postCost(p: CostPosting): Optional<LedgerRow> {
        if (!ELEMENTS.contains(p.costElement!!)) {   // Set.of(..).contains(null) 은 Java 에서도 NPE
            throw DomainException(CstErrors.INVALID, "원가요소: " + p.costElement)
        }
        if (jdbc.findPosted(p.sourceType, p.sourceId).isPresent) {
            return Optional.empty()
        }
        val period = periods.attribution(p.requestedPeriod!!)
        val krw = Money.krw(p.amountKrw).amount
        val flags = ArrayList<String>(p.flags ?: java.util.List.of())
        if (period != p.requestedPeriod) {
            flags.add("PERIOD_SHIFTED")
        }
        val row = LedgerRow(UuidV7.next(), p.projectId, jdbc.wbsIdOf(p.projectId, p.wbsCode).orElse(null),
            p.postingDate, period.value(), p.sourceType, p.sourceId, p.costElement, p.employeeId, null,
            null, null, p.qty, krw, krw, "KRW", p.amountKrw!!.setScale(2, Money.RM), BigDecimal.ONE, null,
            p.sourceRef, flags, actor.actorIdOrSystem())
        return jdbc.insertLedger(row).map { row }
    }

    companion object {
        private val log = LoggerFactory.getLogger(CostLedgerService::class.java)

        /** 외화 수동 전기 표시(V0067) */
        const val FLAG_FX_MANUAL: String = "FX_MANUAL"

        /** 외화환산손익 표시 · 원가요소 코드(V0073, ⚠️ 확인 필요: 더존 계정 매핑) — AC · EVM · 마진 합계에서 뺀다 */
        const val FLAG_FX_REVAL: String = "FX_REVAL"
        const val FX_REVAL_ELEMENT: String = "FX_REVAL"

        /** 미실현 환산손익(설계에 실현 구분이 없어 미실현만) */
        const val FLAG_UNREALIZED: String = "UNREALIZED"

        @JvmField
        val ELEMENTS: Set<String> = java.util.Set.of("LABOR", "TRAVEL", "LODGING", "VEHICLE", "EQUIP_USE",
            "MATERIAL_TEST", "DRONE", "SUBCONTRACT", "PRINTING", "OVERHEAD", "TECH_FEE", "OTHER")

        private fun neg(v: BigDecimal?): BigDecimal? = v?.negate()
    }
}
