package com.atomeng.erp.hrq.domain.workplace

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * 장애인 표준사업장 인증 유지 지표(월 1회 계산, 순수). 입력은 그 달 말일 기준 재직자 목록과 그 달에 유효한 규칙 값.
 * <ul>
 *   <li>장애인 근로자 수 ≥ MIN_DISABLED_COUNT</li>
 *   <li>장애인 비율 = 장애인 ÷ 재직자 ≥ MIN_DISABLED_RATIO</li>
 *   <li>중증 비율 = 중증 ÷ 장애인 ≥ MIN_SEVERE_SHARE</li>
 *   <li>최저임금: 지급액 ÷ 지급 시간 ≥ MIN_WAGE_HOURLY(적용 제외 인가자 제외). 임금 행이 없는 사람이 있으면 UNKNOWN</li>
 * </ul>
 * 규칙 값은 법령 원문 확인 전이면 verified=false 이고, 결과에도 그대로 실어 화면이 "⚠️ 확인 필요" 를 보이게 한다.
 */
object StandardWorkplaceMetrics {

    enum class Severity { SEVERE, MILD }

    enum class Status { PASS, FAIL, UNKNOWN }

    /** 한 사람(그 달 말일 재직). disability null = 장애인 아님 · wage null = 임금 행 없음 */
    data class Staff(val disability: Severity?, val wage: Wage?)

    data class Wage(val paidAmount: BigDecimal, val paidHours: BigDecimal, val exempt: Boolean)

    data class RuleValue(val value: BigDecimal, val verified: Boolean)

    data class Rules(
        val minDisabledCount: RuleValue?,
        val minDisabledRatio: RuleValue?,
        val minSevereShare: RuleValue?,
        val minWageHourly: RuleValue?,
    )

    data class Check(val code: String, val actual: BigDecimal?, val threshold: BigDecimal?, val status: Status, val verified: Boolean)

    data class Result(
        val headcount: Int,
        val disabledCount: Int,
        val severeCount: Int,
        val disabledRatio: BigDecimal?,
        val severeShare: BigDecimal?,
        val wageChecked: Int,
        val wageMissing: Int,
        val wageBelowMinimum: Int,
        val wageExempt: Int,
        val checks: List<Check>,
        val overall: Status,
        val allRulesVerified: Boolean,
    )

    fun compute(staff: List<Staff>, rules: Rules): Result {
        val head = staff.size
        val disabled = staff.count { it.disability != null }
        val severe = staff.count { it.disability == Severity.SEVERE }
        val ratio = ratio(disabled, head)
        val share = ratio(severe, disabled)
        var checked = 0
        var missing = 0
        var below = 0
        var exempt = 0
        val minWage = rules.minWageHourly?.value
        for (s in staff) {
            val w = s.wage
            when {
                w == null -> missing++
                w.exempt -> exempt++
                else -> {
                    checked++
                    if (minWage != null && hourly(w) < minWage) below++
                }
            }
        }
        val checks = listOf(
            atLeast("MIN_DISABLED_COUNT", BigDecimal(disabled), rules.minDisabledCount),
            atLeast("MIN_DISABLED_RATIO", ratio, rules.minDisabledRatio),
            atLeast("MIN_SEVERE_SHARE", share, rules.minSevereShare),
            Check(
                "MIN_WAGE_HOURLY", BigDecimal(below), minWage,
                when {
                    minWage == null -> Status.UNKNOWN
                    below > 0 -> Status.FAIL
                    missing > 0 -> Status.UNKNOWN
                    else -> Status.PASS
                },
                rules.minWageHourly?.verified ?: false,
            ),
        )
        val overall = when {
            checks.any { it.status == Status.FAIL } -> Status.FAIL
            checks.all { it.status == Status.PASS } -> Status.PASS
            else -> Status.UNKNOWN
        }
        val verified = listOf(rules.minDisabledCount, rules.minDisabledRatio, rules.minSevereShare, rules.minWageHourly)
            .all { it != null && it.verified }
        return Result(head, disabled, severe, ratio, share, checked, missing, below, exempt, checks, overall, verified)
    }

    /** 시간당 임금(원, 소수 2자리 HALF_EVEN) */
    fun hourly(w: Wage): BigDecimal = w.paidAmount.divide(w.paidHours, 2, RoundingMode.HALF_EVEN)

    /** 비율(소수 4자리 HALF_EVEN). 분모 0 이면 null */
    fun ratio(num: Int, den: Int): BigDecimal? =
        if (den == 0) null else BigDecimal(num).divide(BigDecimal(den), 4, RoundingMode.HALF_EVEN)

    private fun atLeast(code: String, actual: BigDecimal?, rule: RuleValue?): Check {
        val status = when {
            rule == null || actual == null -> Status.UNKNOWN
            actual >= rule.value -> Status.PASS
            else -> Status.FAIL
        }
        return Check(code, actual, rule?.value, status, rule?.verified ?: false)
    }
}
