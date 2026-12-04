package com.atomeng.erp.cst.domain.evm

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** PV 시간 분포 누적함수 (설계 B7.1, 08-IMPL Step 11): LINEAR, FRONT_LOADED(현장조사형, F(t) = 1 - (1 - t)^2) */
enum class Distribution {
    LINEAR {
        override fun f(t: BigDecimal): BigDecimal = t
    },
    FRONT_LOADED {
        override fun f(t: BigDecimal): BigDecimal {
            val r = BigDecimal.ONE.subtract(t)
            return BigDecimal.ONE.subtract(r.multiply(r))
        }
    };

    internal abstract fun f(t: BigDecimal): BigDecimal

    /** 기간 [start, end] 에서 asOf 까지의 누적 비율(0~1). end 당일 이후는 1 */
    fun cdf(start: LocalDate, end: LocalDate, asOf: LocalDate): BigDecimal {
        if (asOf.isBefore(start)) {
            return BigDecimal.ZERO
        }
        if (!asOf.isBefore(end)) {
            return BigDecimal.ONE
        }
        val t = BigDecimal.valueOf(ChronoUnit.DAYS.between(start, asOf))
            .divide(BigDecimal.valueOf(ChronoUnit.DAYS.between(start, end)), 10, RoundingMode.HALF_UP)
        return f(t)
    }
}
