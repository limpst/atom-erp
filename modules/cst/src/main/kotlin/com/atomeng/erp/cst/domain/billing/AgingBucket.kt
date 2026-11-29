package com.atomeng.erp.cst.domain.billing

/**
 * 미수 aging 구간 (BR-CST-BIL-006). DB 함수 `cst.invoice_open_items(as_of)` 의 bucket 값과 같은 코드를 쓴다.
 * 경과일 = 기준일 − 발행일. D · E(90일 초과)는 독촉 대상.
 */
enum class AgingBucket(private val fromDays: Long, private val toDays: Long) {
    A_0_30(0, 30), B_31_60(31, 60), C_61_90(61, 90), D_91_180(91, 180), E_181_PLUS(181, Long.MAX_VALUE);

    /** 90일 초과(D · E) — 독촉 1단계 대상 */
    fun overdue(): Boolean = this == D_91_180 || this == E_181_PLUS

    companion object {
        @JvmStatic
        fun of(ageDays: Long): AgingBucket {
            if (ageDays < 0) {
                throw IllegalArgumentException("ageDays must be >= 0: $ageDays")
            }
            for (b in entries) {
                if (ageDays >= b.fromDays && ageDays <= b.toDays) {
                    return b
                }
            }
            throw IllegalStateException("unreachable: $ageDays")
        }
    }
}
