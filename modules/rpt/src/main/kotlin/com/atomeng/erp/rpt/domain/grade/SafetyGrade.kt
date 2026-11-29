package com.atomeng.erp.rpt.domain.grade

/** 시설물 안전등급 A(우수) … E(불량) — FAC 등급 이력과 같은 값 */
enum class SafetyGrade {
    A, B, C, D, E;

    companion object {
        @JvmStatic
        fun worse(x: SafetyGrade, y: SafetyGrade): SafetyGrade = if (x.ordinal >= y.ordinal) x else y
    }
}
