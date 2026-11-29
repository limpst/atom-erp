package com.atomeng.erp.aip.domain

import java.util.EnumSet

/**
 * 모델 버전 단계 (설계 A6.3). 배포 별칭(shadow · canary · production)과 연결된다.
 * <pre>
 * TRAINED → EVALUATED(골든셋 평가) → REJECTED(게이트 실패) | SHADOW(게이트 통과 · QA 승인)
 * SHADOW → CANARY(3일 비교 OK) → PRODUCTION(7일 OK · EXEC 승인) | ROLLED_BACK(자동/수동 중단)
 * PRODUCTION → ARCHIVED(후속 버전 승격)
 * </pre>
 */
enum class ModelStage {
    TRAINED, EVALUATED, REJECTED, SHADOW, CANARY, PRODUCTION, ROLLED_BACK, ARCHIVED;

    fun canMove(to: ModelStage): Boolean = NEXT.getValue(this).contains(to)

    /** 단계 → 배포 별칭(SHADOW · CANARY · PRODUCTION 만), 그 밖은 null */
    fun alias(): String? = when (this) {
        SHADOW -> "shadow"
        CANARY -> "canary"
        PRODUCTION -> "production"
        else -> null
    }

    /** 승격 승인 요건: SHADOW 진입 = QA 품질 승인, PRODUCTION 진입 = EXEC 최종 승인(설계 A2) */
    fun requiredApprover(): String? = when (this) {
        SHADOW -> "QA"
        PRODUCTION -> "EXEC"
        else -> null
    }

    companion object {
        private val NEXT: Map<ModelStage, Set<ModelStage>> = mapOf(
            TRAINED to EnumSet.of(EVALUATED),
            EVALUATED to EnumSet.of(REJECTED, SHADOW),
            SHADOW to EnumSet.of(CANARY, ROLLED_BACK),
            CANARY to EnumSet.of(PRODUCTION, ROLLED_BACK),
            PRODUCTION to EnumSet.of(ARCHIVED),
            REJECTED to EnumSet.noneOf(ModelStage::class.java),
            ROLLED_BACK to EnumSet.noneOf(ModelStage::class.java),
            ARCHIVED to EnumSet.noneOf(ModelStage::class.java),
        )
    }
}
