package com.atomeng.erp.qar.domain.autocheck

import com.atomeng.erp.qar.domain.Severity

/**
 * 규칙 결과 1건. severity 가 null 이면 규칙 정의(default_severity)를 쓴다 — 문맥을 확정하지 못한 수치 · 원천 미연동은
 * INFO 로 명시(오탐 피로 방지, 07-IMPL Step 4 팁). reportAnchor = 보고서 위치, sourceRef = 원천 데이터 위치(딥링크).
 */
@JvmRecord
data class Finding(
    val severity: Severity?,
    val reportAnchor: Map<String, Any?>?,
    val sourceRef: Map<String, Any?>?,
    val expected: String?,
    val actual: String?,
    val message: String,
) {

    fun effective(ruleDefault: Severity): Severity = severity ?: ruleDefault

    companion object {
        @JvmStatic
        fun of(anchor: Map<String, Any?>?, source: Map<String, Any?>?, expected: String?, actual: String?,
               message: String): Finding = Finding(null, anchor, source, expected, actual, message)

        @JvmStatic
        fun info(anchor: Map<String, Any?>?, message: String): Finding =
            Finding(Severity.INFO, anchor, null, null, null, message)

        /** 원천 데이터 모듈 미연동(HRQ · FLD 사진 · FAC 이력) — 수동 확인 안내 */
        @JvmStatic
        fun unconnected(source: String): Finding = Finding(Severity.INFO, null, mapOf("module" to source), null, null,
            "원천 데이터($source) 미연동 — 수동 확인 필요")
    }
}
