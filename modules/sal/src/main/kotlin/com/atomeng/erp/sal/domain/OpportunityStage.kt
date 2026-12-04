package com.atomeng.erp.sal.domain

import java.util.EnumMap
import java.util.EnumSet

/** 기회 단계 (설계 A6.1 전이표 — 01-IMPL Step 2 코드 그대로). LEAD → QUALIFYING 은 담당 배정. */
enum class OpportunityStage {
    LEAD, QUALIFYING, PROPOSING, NEGOTIATING, BIDDING, BID_APPROVED, SUBMITTED, WON, LOST, DROPPED, CONTRACTED;

    fun canMoveTo(to: OpportunityStage): Boolean = NEXT.getValue(this).contains(to)

    fun isTerminal(): Boolean = NEXT.getValue(this).isEmpty()

    /** 견적 작성 가능 단계 (01-IMPL Step 6 requireStageIn) */
    fun allowsEstimate(): Boolean = this == QUALIFYING || this == PROPOSING || this == NEGOTIATING

    private companion object {
        val NEXT: Map<OpportunityStage, Set<OpportunityStage>> = EnumMap(mapOf(
            LEAD to EnumSet.of(QUALIFYING, DROPPED),
            QUALIFYING to EnumSet.of(PROPOSING, BIDDING, DROPPED),
            BIDDING to EnumSet.of(BID_APPROVED, DROPPED),
            BID_APPROVED to EnumSet.of(SUBMITTED),
            SUBMITTED to EnumSet.of(WON, LOST),
            PROPOSING to EnumSet.of(NEGOTIATING),
            NEGOTIATING to EnumSet.of(PROPOSING, WON, LOST),
            WON to EnumSet.of(CONTRACTED),
            LOST to EnumSet.noneOf(OpportunityStage::class.java),
            DROPPED to EnumSet.noneOf(OpportunityStage::class.java),
            CONTRACTED to EnumSet.noneOf(OpportunityStage::class.java)))
    }
}
