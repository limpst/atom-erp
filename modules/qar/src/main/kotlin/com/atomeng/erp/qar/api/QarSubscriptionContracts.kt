package com.atomeng.erp.qar.api

import java.math.BigDecimal
import java.util.UUID

/**
 * QAR 구독 계약 — QAR 이 읽는 필드를 QAR 쪽에 고정한다. 생산자 fld::api FldEvents.AiSuggestionDiscrepancy 와 필드가 같아야 한다
 * (FldContractTest JSON 왕복).
 */
class QarSubscriptionContracts private constructor() {

    /** fld.ai-suggestion.discrepancy (설계 05 v0.2 B6.2 · A8-8) — AI 균열폭 ↔ 사람 측정 2배 이상 → 검토 시 강조(샘플링) */
    @JvmRecord
    data class FldAiDiscrepancy(
        val suggestionId: UUID?,
        val defectId: UUID?,
        val roundId: UUID?,
        val projectId: UUID?,
        val defectCode: String?,
        val humanWidthMm: BigDecimal?,
        val aiWidthMm: BigDecimal?,
        val ratio: BigDecimal?,
    ) {
        companion object {
            const val TYPE = "fld.ai-suggestion.discrepancy"
        }
    }
}
