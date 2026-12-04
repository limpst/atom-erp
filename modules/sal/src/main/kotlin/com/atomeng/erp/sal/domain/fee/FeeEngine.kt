package com.atomeng.erp.sal.domain.fee

import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.sal.domain.SalCodes
import com.atomeng.erp.sal.domain.fee.FeeModels.FacilityProfile
import com.atomeng.erp.sal.domain.fee.FeeModels.FeeCalcCommand
import com.atomeng.erp.sal.domain.fee.FeeModels.FeeCalcResult
import com.atomeng.erp.sal.domain.fee.FeeModels.FeeLine
import com.atomeng.erp.sal.domain.fee.FeeRuleSet.AdjustmentFactor
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * 대가 산정 엔진 — 실비정액가산식 (설계 B7.1, 01-IMPL Step 5). 순수 도메인(프레임워크 의존 0), 금액은 BigDecimal 만.
 * 1. 기준 인·일 구간: [fromM2, toM2) — 구간 밖은 보간 · 외삽 금지 → SAL-422-005 수동 산정 필요
 * 2. 보정계수: 조건이 맞는 계수의 곱. 공종 override 가 있으면 그 공종은 override 값만
 * 3. 등급 인·일 = (기준 인·일 × 보정계수 × 등급 배분) 소수 2자리 HALF_UP, 라인 금액 = 노임단가 × 인·일 → 라인 절사
 * 4. 제경비 = 직접인건비 × 제경비율, 기술료 = (직접인건비 + 제경비) × 기술료율 (요율은 규칙 min–max 이내, BR-SAL-004)
 * 5. 합계 = 합계 절사(기본 천 원 미만, BR-SAL-005), VAT = 합계 × 10% 원 미만 절사
 *
 * 할인은 엔진 밖(견적)에서 적용한다 — 엔진은 "법정 기준가"만 낸다(01-IMPL Step 5 팁).
 */
class FeeEngine {

    fun calculate(cmd: FeeCalcCommand, rule: FeeRuleSet, fac: FacilityProfile?): FeeCalcResult {
        if (fac?.grossAreaM2 == null || fac.facilityClass == null) {
            throw DomainException(SalCodes.FACILITY_PROFILE, "시설물 프로필(시설 분류 · 연면적)이 필요합니다")
        }
        val grossArea: BigDecimal = fac.grossAreaM2
        val asOfYear = cmd.asOfDate!!.year
        val svc = rule.service(cmd.serviceType, fac.facilityClass)
            .orElseThrow {
                DomainException(SalCodes.MANUAL_ESTIMATION_REQUIRED,
                    "규칙에 없는 용역 · 시설 분류: %s / %s — 수동 산정 필요".format(cmd.serviceType, fac.facilityClass))
            }
        val band = svc.findBand(grossArea)
            .orElseThrow {
                DomainException(SalCodes.MANUAL_ESTIMATION_REQUIRED,
                    "연면적 %s㎡ 는 규칙 구간 밖입니다 — 수동 산정 필요(보간 · 외삽 금지)".format(grossArea.toPlainString()))
                    .with("grossAreaM2", grossArea)
            }

        // 요율 범위 검증을 금액 계산보다 먼저(BR-SAL-004)
        val overheadRate = rule.overheadRate.requireWithin(cmd.overheadRate, "제경비율")
        val techFeeRate = rule.techFeeRate.requireWithin(cmd.techFeeRate, "기술료율")

        val explanations = mutableListOf<String>()
        var adj = BigDecimal.ONE
        for (f in rule.adjustmentFactors) {
            val on = f.matches(fac, asOfYear)
            if (on) {
                adj = adj.multiply(f.factor)
            }
            explanations.add("%s 보정 %s %s (%s)".format(f.key, f.factor.toPlainString(), if (on) "적용" else "미적용",
                describe(f, fac, asOfYear)))
        }
        val warnings = mutableListOf<String>()
        warnings.add("연면적 %s㎡ → 규칙 구간 %s–%s㎡ 적용".format(grossArea.toPlainString(),
            band.fromM2.toPlainString(), band.toM2.toPlainString()))

        val lineR = rule.lineRounding
        val lines = mutableListOf<FeeLine>()
        var directLabor = BigDecimal.ZERO
        for (wi in band.workItems.entries) {
            var itemAdj: BigDecimal = adj
            for (o in cmd.manDayOverrides) {
                if (o.workItem!! == wi.key) {
                    itemAdj = o.adjFactor!!
                    explanations.add("%s 공종 보정계수 %s 수동 적용 (%s)".format(wi.key,
                        o.adjFactor.toPlainString(), o.reason ?: "사유 없음"))
                }
            }
            val md = wi.value.multiply(itemAdj)
            for (g in svc.gradeMix.entries) {
                val gradeMd = md.multiply(g.value).setScale(2, RoundingMode.HALF_UP)
                val unit = rule.laborUnitPrice(g.key)
                val amount = lineR.apply(unit.multiply(gradeMd))
                directLabor = directLabor.add(amount)
                lines.add(FeeLine("LABOR", wi.key, g.key, wi.value, itemAdj, gradeMd, unit, null, amount))
            }
        }
        var directExpense = BigDecimal.ZERO
        for (e in cmd.expenses) {
            if (e.quantity == null || e.unitPrice == null || e.quantity.signum() < 0 || e.unitPrice.signum() < 0) {
                throw DomainException(SalCodes.INVALID, "경비 수량 · 단가는 0 이상이어야 합니다: " + e.item)
            }
            val amount = lineR.apply(e.unitPrice.multiply(e.quantity))
            directExpense = directExpense.add(amount)
            lines.add(FeeLine("EXPENSE", e.item, null, null, null, null, e.unitPrice, e.quantity, amount))
        }
        val overhead = lineR.apply(directLabor.multiply(overheadRate))
        val techFee = lineR.apply(directLabor.add(overhead).multiply(techFeeRate))
        val subtotal = rule.totalRounding.apply(directLabor.add(directExpense).add(overhead).add(techFee))
        val vat = vatOf(subtotal)
        return FeeCalcResult(rule.id, rule.ruleVersion, rule.legalBasis, java.util.List.copyOf(lines), directLabor,
            directExpense, overheadRate, overhead, techFeeRate, techFee, subtotal, vat,
            java.util.List.copyOf(explanations), java.util.List.copyOf(warnings), rule.overheadRate, rule.techFeeRate)
    }

    companion object {
        private val VAT_RATE = BigDecimal("0.1")

        /** VAT 10%, 원 미만 절사 */
        @JvmStatic
        fun vatOf(amount: BigDecimal): BigDecimal = amount.multiply(VAT_RATE).setScale(0, RoundingMode.FLOOR)

        private fun describe(f: AdjustmentFactor, fac: FacilityProfile, asOfYear: Int): String {
            val name = f.`when`!!.split(" ")[0]
            val v = fac.variable(name, asOfYear)
            return "%s=%s, 조건 %s".format(name, v ?: "미입력", f.`when`)
        }
    }
}
