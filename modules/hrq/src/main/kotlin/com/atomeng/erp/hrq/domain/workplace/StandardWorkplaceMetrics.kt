package com.atomeng.erp.hrq.domain.workplace

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * 장애인 표준사업장 인증 유지 지표(월 1회 계산, 순수). 입력은 그 달 말일 기준 재직자 목록과 그 달에 유효한 규칙 값.
 * 법령 대조(2026-12-03, V0072 · docs/STANDARD_WORKPLACE_RULES.md): 장애인고용촉진 및 직업재활법 시행규칙 제3조 · [별표 2].
 * <ul>
 *   <li>상시근로자(headcount) = 재직자 중 법 제2조제5호 · 시행령 제5조의 "근로자"만 — 그 달 지급 시간 60시간 미만은 빼되 중증은 빼지 않는다
 *       (⚠️ 지급 시간을 소정근로시간 대신 씀, 표준사업장 전용 산정식은 원문에서 못 찾음 — 사람 확인)</li>
 *   <li>장애인 근로자 수 ≥ MIN_DISABLED_COUNT(10명)</li>
 *   <li>장애인 ≥ ⌊상시근로자 × MIN_DISABLED_RATIO(0.30)⌋ (별표 2: 소수점 이하 버림). actual 은 비율, required 는 필요 인원</li>
 *   <li>중증 ≥ ⌊상시근로자 × 구간 비율⌋ + 구간 가산 인원(MIN_SEVERE_COUNT_RATIO, 상시근로자 수 구간별)</li>
 *   <li>(옛 규칙) MIN_SEVERE_SHARE = 중증 ÷ 장애인 — 그 규칙 행이 있을 때만(V0072 에서 시드 삭제, 법령 구조와 다름)</li>
 *   <li>최저임금: 장애인 근로자의 지급액 ÷ 지급 시간 ≥ MIN_WAGE_HOURLY(시행규칙 제3조제4호 "장애인 근로자에게"). 제3조제4호는
 *       최저임금법 제7조 적용 제외 인가를 말하지 않으므로 인가자도 판정에 넣고 수만 따로 센다(⚠️ 사람 확인). 임금 행이 없는 장애인이 있으면 UNKNOWN</li>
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

    /** 중증 요건 구간: 상시근로자 [headcountMin, headcountMax) 이면 ⌊상시 × ratio⌋ + plusPersons */
    data class SevereTier(val headcountMin: Int, val headcountMax: Int?, val ratio: BigDecimal, val plusPersons: Int, val verified: Boolean)

    data class Rules(
        val minDisabledCount: RuleValue?,
        val minDisabledRatio: RuleValue?,
        val minSevereShare: RuleValue?,
        val minWageHourly: RuleValue?,
        val severeTiers: List<SevereTier> = listOf(),
    )

    /** required = 필요 인원(비율 규칙을 인원으로 바꾼 값), 인원 규칙이 아니면 null */
    data class Check(
        val code: String,
        val actual: BigDecimal?,
        val threshold: BigDecimal?,
        val status: Status,
        val verified: Boolean,
        val required: Int? = null,
    )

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
        val excludedShortHours: Int = 0,
    )

    /** 법 제2조제5호 · 시행령 제5조: 1개월 소정근로 60시간 미만은 근로자에서 빼되 중증장애인은 빼지 않는다 */
    @JvmField
    val SHORT_HOURS: BigDecimal = BigDecimal("60")

    fun compute(all: List<Staff>, rules: Rules): Result {
        val staff = all.filter { s -> !(s.wage != null && s.wage.paidHours < SHORT_HOURS && s.disability != Severity.SEVERE) }
        val head = staff.size
        val disabledStaff = staff.filter { it.disability != null }
        val disabled = disabledStaff.size
        val severe = staff.count { it.disability == Severity.SEVERE }
        val ratio = ratio(disabled, head)
        val share = ratio(severe, disabled)
        var checked = 0
        var missing = 0
        var below = 0
        var exempt = 0
        val minWage = rules.minWageHourly?.value
        for (s in disabledStaff) {
            val w = s.wage
            if (w == null) {
                missing++
                continue
            }
            if (w.exempt) exempt++
            checked++
            if (minWage != null && hourly(w) < minWage) below++
        }
        val checks = ArrayList<Check>()
        checks.add(atLeast("MIN_DISABLED_COUNT", BigDecimal(disabled), rules.minDisabledCount))
        checks.add(ratioCount("MIN_DISABLED_RATIO", head, disabled, ratio, rules.minDisabledRatio))
        checks.add(severeCount(head, severe, rules.severeTiers))
        if (rules.minSevereShare != null) {
            checks.add(atLeast("MIN_SEVERE_SHARE", share, rules.minSevereShare))
        }
        checks.add(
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
        val verified = checks.all { it.verified }
        return Result(head, disabled, severe, ratio, share, checked, missing, below, exempt, checks, overall, verified,
            all.size - head)
    }

    /** 시간당 임금(원, 소수 2자리 HALF_EVEN) */
    fun hourly(w: Wage): BigDecimal = w.paidAmount.divide(w.paidHours, 2, RoundingMode.HALF_EVEN)

    /** 비율(소수 4자리 HALF_EVEN). 분모 0 이면 null */
    fun ratio(num: Int, den: Int): BigDecimal? =
        if (den == 0) null else BigDecimal(num).divide(BigDecimal(den), 4, RoundingMode.HALF_EVEN)

    /** ⌊상시근로자 × 비율⌋ + 가산 인원 (별표 2 비고: 소수점 이하 버림) */
    fun requiredPersons(head: Int, ratio: BigDecimal, plus: Int): Int =
        BigDecimal(head).multiply(ratio).setScale(0, RoundingMode.FLOOR).toInt() + plus

    private fun ratioCount(code: String, head: Int, disabled: Int, actual: BigDecimal?, rule: RuleValue?): Check {
        if (rule == null || head == 0) {
            return Check(code, actual, rule?.value, Status.UNKNOWN, rule?.verified ?: false)
        }
        val need = requiredPersons(head, rule.value, 0)
        return Check(code, actual, rule.value, if (disabled >= need) Status.PASS else Status.FAIL, rule.verified, need)
    }

    private fun severeCount(head: Int, severe: Int, tiers: List<SevereTier>): Check {
        val tier = tiers.firstOrNull { head >= it.headcountMin && (it.headcountMax == null || head < it.headcountMax) }
        if (tier == null || head == 0) {
            return Check("MIN_SEVERE_COUNT_RATIO", BigDecimal(severe), tier?.ratio, Status.UNKNOWN, tier?.verified ?: false)
        }
        val need = requiredPersons(head, tier.ratio, tier.plusPersons)
        return Check("MIN_SEVERE_COUNT_RATIO", BigDecimal(severe), tier.ratio, if (severe >= need) Status.PASS else Status.FAIL,
            tier.verified, need)
    }

    private fun atLeast(code: String, actual: BigDecimal?, rule: RuleValue?): Check {
        val status = when {
            rule == null || actual == null -> Status.UNKNOWN
            actual >= rule.value -> Status.PASS
            else -> Status.FAIL
        }
        return Check(code, actual, rule?.value, status, rule?.verified ?: false)
    }
}
