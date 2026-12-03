package com.atomeng.erp.cst.domain.shared

import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.regex.Pattern

/** 회계 귀속월 YYYYMM (cst.cost_ledger_entry.period_ym char(6), hrq posting_period 와 같은 형식) */
@JvmRecord
data class PeriodYm(val month: YearMonth) : Comparable<PeriodYm> {

    fun next(): PeriodYm = PeriodYm(month.plusMonths(1))

    fun firstDay(): LocalDate = month.atDay(1)

    /** 그 달 말일(월 마감 외화환산 평가일, V0073) */
    fun lastDay(): LocalDate = month.atEndOfMonth()

    fun value(): String = month.format(YM)

    override fun compareTo(other: PeriodYm): Int = month.compareTo(other.month)

    override fun toString(): String = value()

    companion object {
        private val FMT: Pattern = Pattern.compile("^[0-9]{4}(0[1-9]|1[0-2])\$")
        private val YM: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMM")

        @JvmStatic
        fun parse(ym: String?): PeriodYm {
            if (ym == null || !FMT.matcher(ym).matches()) {
                throw IllegalArgumentException("회계월은 YYYYMM 형식: $ym")
            }
            return PeriodYm(YearMonth.parse(ym, YM))
        }

        @JvmStatic
        fun isValid(ym: String?): Boolean = ym != null && FMT.matcher(ym).matches()

        @JvmStatic
        fun of(d: LocalDate): PeriodYm = PeriodYm(YearMonth.from(d))
    }
}
