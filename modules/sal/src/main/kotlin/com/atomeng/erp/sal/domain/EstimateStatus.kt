package com.atomeng.erp.sal.domain

import java.util.EnumMap
import java.util.EnumSet

/** 견적 상태 (설계 A6.2). ISSUED 이후는 금액 · 스냅샷 불변(NFR-SAL-05, DB 트리거). */
enum class EstimateStatus {
    DRAFT, PENDING_APPROVAL, ISSUED, SENT, ACCEPTED, REJECTED, SUPERSEDED, EXPIRED;

    fun canMoveTo(to: EstimateStatus): Boolean = NEXT.getValue(this).contains(to)

    fun isFrozen(): Boolean = this != DRAFT && this != PENDING_APPROVAL

    private companion object {
        val NEXT: Map<EstimateStatus, Set<EstimateStatus>> = EnumMap(mapOf(
            DRAFT to EnumSet.of(PENDING_APPROVAL, ISSUED, SUPERSEDED),
            PENDING_APPROVAL to EnumSet.of(ISSUED, DRAFT, SUPERSEDED),
            ISSUED to EnumSet.of(SENT, SUPERSEDED),
            SENT to EnumSet.of(ACCEPTED, SUPERSEDED, REJECTED, EXPIRED),
            ACCEPTED to EnumSet.noneOf(EstimateStatus::class.java),
            REJECTED to EnumSet.noneOf(EstimateStatus::class.java),
            SUPERSEDED to EnumSet.noneOf(EstimateStatus::class.java),
            EXPIRED to EnumSet.noneOf(EstimateStatus::class.java)))
    }
}
