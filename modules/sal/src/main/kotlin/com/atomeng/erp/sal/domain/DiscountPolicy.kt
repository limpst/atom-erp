package com.atomeng.erp.sal.domain

import com.atomeng.common.core.error.DomainException
import java.math.BigDecimal

/**
 * 할인 한도 정책 (BR-SAL-006). 한도는 설정값 `atom.sal.discount-limits`(SALES 0.05 · SALES_LEAD 0.10 · EXEC 0.49).
 * 여러 역할 · 그룹이면 가장 큰 한도. 한도 초과 견적은 :issue 에서 PENDING_APPROVAL, EXEC 승인 후 발행.
 * 최종 상한은 DB CHECK(할인율 50% 미만).
 */
class DiscountPolicy(limits: Map<String, BigDecimal>) {

    private val limits: Map<String, BigDecimal> = java.util.Map.copyOf(limits)

    init {
        limits.forEach { (k, v) ->
            if (v.signum() < 0 || v.compareTo(HARD_CAP) >= 0) {
                throw IllegalArgumentException("할인 한도는 0 이상 0.5 미만: $k=$v")
            }
        }
    }

    /** @param rolesAndGroups 역할(EXEC · SALES …) + 그룹(SALES_LEAD) */
    fun limitFor(rolesAndGroups: Set<String>): BigDecimal =
        rolesAndGroups.mapNotNull { limits[it] }.maxWithOrNull(Comparator.naturalOrder()) ?: BigDecimal.ZERO

    fun needsApproval(rate: BigDecimal, rolesAndGroups: Set<String>): Boolean = rate.compareTo(limitFor(rolesAndGroups)) > 0

    /** EXEC 승인 가능 한도(기본 0.49) */
    fun execLimit(): BigDecimal = limits.getOrDefault(EXEC, BigDecimal("0.49"))

    fun limits(): Map<String, BigDecimal> = limits

    companion object {
        @JvmField
        val HARD_CAP: BigDecimal = BigDecimal("0.5")
        const val EXEC = "EXEC"

        @JvmStatic
        fun requireValidRate(rate: BigDecimal?) {
            if (rate == null || rate.signum() < 0 || rate.compareTo(HARD_CAP) >= 0) {
                throw DomainException(SalCodes.DISCOUNT_RANGE, "할인율은 0 이상 50% 미만이어야 합니다: $rate")
            }
        }
    }
}
