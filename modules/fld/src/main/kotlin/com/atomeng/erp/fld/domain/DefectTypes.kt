package com.atomeng.erp.fld.domain

import java.util.function.Predicate

/**
 * 결함 유형 코드(설계 A1.3 초기안) · 유형별 필수 측정값(FR-FLD-005 "필수값 누락 시 저장은 되나 미완성") · 측정 항목 ·
 * 측정 방법(BR-FLD-003). ⚠️ 현업 확정 서명 전 초기안 — 05-IMPL Step 0 shared/codes/defect_types.json 으로 대체 예정.
 */
class DefectTypes private constructor() {

    companion object {
        /** 유형 → 필수 측정 항목(하나라도 없으면 DRAFT). DMG 는 면적 또는 개수 중 하나 */
        @JvmField
        val REQUIRED: Map<String, List<Set<String>>> = mapOf(
            "CRK" to listOf(setOf("width_mm"), setOf("length_m")),
            "SPL" to listOf(setOf("area_m2")),
            "SPA" to listOf(setOf("area_m2")),
            "RBX" to listOf(setOf("length_m")),
            "COR" to listOf(setOf("area_m2")),
            "EFF" to listOf(setOf("area_m2")),
            "LEK" to listOf(setOf("area_m2")),
            "HCB" to listOf(setOf("area_m2")),
            "DEF" to listOf(setOf("deflection_mm")),
            "TLT" to listOf(setOf("tilt_permil")),
            "DMG" to listOf(setOf("area_m2", "count")),
            "FIN" to listOf(setOf("area_m2")),
        )

        /** 측정 항목(B7.2 "측정값" — 자동 병합 금지 · 수동 충돌) */
        @JvmField
        val MEASURE_ITEMS: Set<String> = setOf("width_mm", "length_m", "area_m2", "depth_mm",
            "deflection_mm", "span_m", "tilt_permil", "count", "exposed_length_m")

        @JvmField
        val METHODS: Set<String> = setOf("INSTRUMENT", "GAUGE", "VISUAL", "AI", "DRAWING_CALC")

        /** 장비 연결 필수 방법(FR-FLD-010 · BR-FLD-008) */
        @JvmField
        val EQUIPMENT_METHODS: Set<String> = setOf("INSTRUMENT", "GAUGE")

        /** 일반 속성(LWW-Register) */
        @JvmField
        val ATTRIBUTES: Set<String> = setOf("direction", "through", "active", "memo", "corrosion",
            "severity", "orientation_deg", "indoor")

        /** Java 판(Map.ofEntries)은 null 조회에 NullPointerException 을 냈다 — 같은 동작을 지킨다 */
        @JvmStatic
        fun known(type: String?): Boolean = REQUIRED.containsKey(type!!)

        @JvmStatic
        fun complete(type: String?, has: Predicate<String>): Boolean {
            val req = REQUIRED[type!!] ?: return false
            return req.all { anyOf -> anyOf.any { has.test(it) } }
        }
    }
}
