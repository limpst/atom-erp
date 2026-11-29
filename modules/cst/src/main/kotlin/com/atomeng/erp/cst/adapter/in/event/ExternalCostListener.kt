package com.atomeng.erp.cst.adapter.`in`.event

import com.atomeng.common.events.EventEnvelope
import com.atomeng.common.events.IdempotentListener
import com.atomeng.erp.cst.api.CstSubscriptionContracts.EqpEquipmentReturned
import com.atomeng.erp.cst.api.CstSubscriptionContracts.FcdExpensePosted
import com.atomeng.erp.cst.api.CstSubscriptionContracts.FcdExpenseReversed
import com.atomeng.erp.cst.application.ExternalCostService
import com.fasterxml.jackson.databind.ObjectMapper
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

/** FCD(12)·EQP(04) 구독 스텁 — 상대 모듈 미구현, 계약은 cst::api CstSubscriptionContracts */
@Component
class ExternalCostListener(private val service: ExternalCostService, private val om: ObjectMapper) {

    @EventListener(condition = "#env.eventType == 'fcd.expense.posted'")
    @IdempotentListener(consumer = "cst.fcd-expense-poster")
    fun onExpensePosted(env: EventEnvelope) {
        service.onExpensePosted(om.convertValue(env.payload, FcdExpensePosted::class.java))
    }

    @EventListener(condition = "#env.eventType == 'fcd.expense.reversed'")
    @IdempotentListener(consumer = "cst.fcd-expense-reverser")
    fun onExpenseReversed(env: EventEnvelope) {
        service.onExpenseReversed(om.convertValue(env.payload, FcdExpenseReversed::class.java))
    }

    @EventListener(condition = "#env.eventType == 'eqp.equipment.returned'")
    @IdempotentListener(consumer = "cst.eqp-usage")
    fun onEquipmentReturned(env: EventEnvelope) {
        service.onEquipmentReturned(om.convertValue(env.payload, EqpEquipmentReturned::class.java))
    }
}
