package com.atomeng.erp.cst.adapter.`in`.event

import com.atomeng.common.events.EventEnvelope
import com.atomeng.common.events.IdempotentListener
import com.atomeng.erp.cst.api.CstSubscriptionContracts.SalContractSigned
import com.atomeng.erp.cst.application.BudgetDraftService
import com.fasterxml.jackson.databind.ObjectMapper
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

/**
 * SAL(01) 계약 체결 구독 — `sal.contract.signed` → 실행예산 Rev.0 초안(FR-CST-001, TC-CST-01).
 * 계약은 cst::api CstSubscriptionContracts.SalContractSigned (SAL 발행 레코드와 JSON 계약 테스트). CST 는 sal 모듈에 의존하지 않는다.
 */
@Component
class SalContractListener(private val budgets: BudgetDraftService, private val om: ObjectMapper) {

    @EventListener(condition = "#env.eventType == 'sal.contract.signed'")
    @IdempotentListener(consumer = CONSUMER)
    fun onContractSigned(env: EventEnvelope) {
        budgets.draftFromContract(om.convertValue(env.payload, SalContractSigned::class.java))
    }

    companion object {
        const val CONSUMER: String = "cst.budget-drafter"
    }
}
