package com.atomeng.erp.rpt.domain.grade

/** 부재 상태평가 등급 a(양호) … e(불량). 순서 비교는 ordinal(문자 코드 가정 대신 enum — 06-IMPL Step 6 팁). */
enum class Rating {
    A, B, C, D, E;

    fun code(): String = name.lowercase()

    fun shift(delta: Int): Rating {
        val i = Math.max(0, Math.min(entries.size - 1, ordinal + delta))
        return entries[i]
    }

    companion object {
        /** code.trim() 은 Java String.trim() 과 같은 의미(코드 ≤ U+0020 제거) */
        @JvmStatic
        fun of(code: String): Rating = valueOf(code.trim { it <= ' ' }.uppercase())

        @JvmStatic
        fun worse(x: Rating, y: Rating): Rating = if (x.ordinal >= y.ordinal) x else y
    }
}
