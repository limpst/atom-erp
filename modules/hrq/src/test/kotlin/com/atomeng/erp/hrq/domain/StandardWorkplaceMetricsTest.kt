package com.atomeng.erp.hrq.domain

import com.atomeng.erp.hrq.domain.workplace.StandardWorkplaceMetrics
import com.atomeng.erp.hrq.domain.workplace.StandardWorkplaceMetrics.RuleValue
import com.atomeng.erp.hrq.domain.workplace.StandardWorkplaceMetrics.Rules
import com.atomeng.erp.hrq.domain.workplace.StandardWorkplaceMetrics.Severity
import com.atomeng.erp.hrq.domain.workplace.StandardWorkplaceMetrics.SevereTier
import com.atomeng.erp.hrq.domain.workplace.StandardWorkplaceMetrics.Staff
import com.atomeng.erp.hrq.domain.workplace.StandardWorkplaceMetrics.Status
import com.atomeng.erp.hrq.domain.workplace.StandardWorkplaceMetrics.Wage
import java.math.BigDecimal
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/** 장애인 표준사업장 지표(합성 값) — 인원 · 비율 · 중증 비율 · 최저임금 판정 */
class StandardWorkplaceMetricsTest {

    /** 별표 2 중증 구간(V0072 와 같은 값, 시험에서는 미확인으로 둔다) */
    private val tiers = listOf(
        SevereTier(0, 100, BigDecimal("0.15"), 0, false),
        SevereTier(100, 300, BigDecimal("0.10"), 5, false),
        SevereTier(300, null, BigDecimal("0.05"), 20, false),
    )

    private val rules = Rules(
        RuleValue(BigDecimal("10"), false), RuleValue(BigDecimal("0.3"), false),
        RuleValue(BigDecimal("0.5"), false), RuleValue(BigDecimal("10320"), false), tiers,
    )

    /** 시간당 10,400원(월 209시간) — 최저임금 10,320원 이상 */
    private val ok = Wage(BigDecimal("2173600"), BigDecimal("209"), false)

    private fun staff(severe: Int, mild: Int, other: Int, wage: Wage? = ok): List<Staff> =
        List(severe) { Staff(Severity.SEVERE, wage) } + List(mild) { Staff(Severity.MILD, wage) } + List(other) { Staff(null, wage) }

    @Test
    @DisplayName("장애인 12명(중증 7) / 재직 30명 → 비율 0.4000 · 중증 0.5833 · 모두 PASS, 규칙 미확인이라 allRulesVerified=false")
    fun passAll() {
        val r = StandardWorkplaceMetrics.compute(staff(7, 5, 18), rules)
        assertThat(r.headcount).isEqualTo(30)
        assertThat(r.disabledRatio).isEqualByComparingTo("0.4000")
        assertThat(r.severeShare).isEqualByComparingTo("0.5833")
        assertThat(r.checks.map { it.status }).containsOnly(Status.PASS)
        assertThat(r.overall).isEqualTo(Status.PASS)
        assertThat(r.allRulesVerified).isFalse()
        assertThat(r.checks.map { it.verified }).containsOnly(false)
    }

    @Test
    @DisplayName("장애인 9명 → 인원 FAIL, 중증 4/9 → 중증 비율 FAIL, 전체 FAIL")
    fun failCountAndShare() {
        val r = StandardWorkplaceMetrics.compute(staff(4, 5, 10), rules)
        val byCode = r.checks.associateBy { it.code }
        assertThat(byCode["MIN_DISABLED_COUNT"]!!.status).isEqualTo(Status.FAIL)
        assertThat(byCode["MIN_DISABLED_RATIO"]!!.status).isEqualTo(Status.PASS)   // 9/19 = 0.4737
        assertThat(byCode["MIN_SEVERE_SHARE"]!!.status).isEqualTo(Status.FAIL)
        assertThat(r.overall).isEqualTo(Status.FAIL)
    }

    @Test
    @DisplayName("최저임금(장애인 근로자만, 시행규칙 제3조제4호): 비장애 10,000원은 판정 밖, 적용 제외 인가 중증 4,784원 → FAIL · 인가 수 1, 장애인 임금 행 없음만 있으면 UNKNOWN")
    fun minimumWage() {
        val low = Staff(null, Wage(BigDecimal("2090000"), BigDecimal("209"), false))
        val exempt = Staff(Severity.SEVERE, Wage(BigDecimal("1000000"), BigDecimal("209"), true))
        val r = StandardWorkplaceMetrics.compute(staff(7, 5, 10) + low + exempt, rules)
        assertThat(r.wageBelowMinimum).isEqualTo(1)
        assertThat(r.wageExempt).isEqualTo(1)
        assertThat(r.checks.first { it.code == "MIN_WAGE_HOURLY" }.status).isEqualTo(Status.FAIL)

        val missing = StandardWorkplaceMetrics.compute(staff(7, 5, 10) + Staff(Severity.MILD, null), rules)
        assertThat(missing.wageMissing).isEqualTo(1)
        assertThat(missing.checks.first { it.code == "MIN_WAGE_HOURLY" }.status).isEqualTo(Status.UNKNOWN)
        assertThat(missing.overall).isEqualTo(Status.UNKNOWN)
    }

    @Test
    @DisplayName("재직 0명 → 비율 null · 규칙 없음 → UNKNOWN, 시간당 임금 소수 2자리")
    fun emptyAndRounding() {
        val r = StandardWorkplaceMetrics.compute(listOf(), Rules(null, null, null, null))
        assertThat(r.disabledRatio).isNull()
        assertThat(r.overall).isEqualTo(Status.UNKNOWN)
        assertThat(StandardWorkplaceMetrics.hourly(Wage(BigDecimal("2156880"), BigDecimal("209"), false)))
            .isEqualByComparingTo("10320.00")
        assertThat(StandardWorkplaceMetrics.hourly(Wage(BigDecimal("1000"), BigDecimal("3"), false))).isEqualByComparingTo("333.33")
    }

    @Test
    @DisplayName("법령 대조(V0072): 장애인 필요 인원 = ⌊상시 × 0.30⌋ — 25명이면 7명(비율 0.28 이어도 PASS), 6명이면 FAIL")
    fun disabledRatioFloor() {
        val pass = StandardWorkplaceMetrics.compute(staff(4, 3, 18), rules)   // 7 / 25
        val byCode = pass.checks.associateBy { it.code }
        assertThat(byCode["MIN_DISABLED_RATIO"]!!.required).isEqualTo(7)
        assertThat(byCode["MIN_DISABLED_RATIO"]!!.status).isEqualTo(Status.PASS)
        val fail = StandardWorkplaceMetrics.compute(staff(4, 2, 19), rules)   // 6 / 25
        assertThat(fail.checks.first { it.code == "MIN_DISABLED_RATIO" }.status).isEqualTo(Status.FAIL)
    }

    @Test
    @DisplayName("법령 대조(V0072): 중증 필요 인원 구간 — 99명 ⌊14.85⌋=14 · 100명 10+5=15 · 299명 29+5=34 · 300명 15+20=35")
    fun severeTiers() {
        assertThat(StandardWorkplaceMetrics.requiredPersons(99, BigDecimal("0.15"), 0)).isEqualTo(14)
        fun need(head: Int, severe: Int): Int? {
            val r = StandardWorkplaceMetrics.compute(staff(severe, 0, head - severe), rules)
            return r.checks.first { it.code == "MIN_SEVERE_COUNT_RATIO" }.required
        }
        assertThat(need(99, 14)).isEqualTo(14)
        assertThat(need(100, 15)).isEqualTo(15)
        assertThat(need(299, 34)).isEqualTo(34)
        assertThat(need(300, 35)).isEqualTo(35)
        val short = StandardWorkplaceMetrics.compute(staff(14, 0, 86), rules)   // 100명, 중증 14 < 15
        assertThat(short.checks.first { it.code == "MIN_SEVERE_COUNT_RATIO" }.status).isEqualTo(Status.FAIL)
        val noTier = StandardWorkplaceMetrics.compute(staff(7, 5, 18), Rules(null, null, null, null))
        assertThat(noTier.checks.first { it.code == "MIN_SEVERE_COUNT_RATIO" }.status).isEqualTo(Status.UNKNOWN)
    }

    @Test
    @DisplayName("상시근로자: 월 60시간 미만은 빼되 중증은 빼지 않는다(법 제2조제5호 · 시행령 제5조)")
    fun shortHoursExcluded() {
        val short = Wage(BigDecimal("500000"), BigDecimal("50"), false)
        val r = StandardWorkplaceMetrics.compute(
            staff(7, 5, 18) + Staff(null, short) + Staff(Severity.MILD, short) + Staff(Severity.SEVERE, short), rules,
        )
        assertThat(r.headcount).isEqualTo(31)
        assertThat(r.excludedShortHours).isEqualTo(2)
        assertThat(r.severeCount).isEqualTo(8)
        assertThat(r.disabledCount).isEqualTo(13)
    }
}
