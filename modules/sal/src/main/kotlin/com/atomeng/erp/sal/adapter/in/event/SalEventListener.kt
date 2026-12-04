package com.atomeng.erp.sal.adapter.`in`.event

import com.atomeng.common.events.EventEnvelope
import com.atomeng.common.events.IdempotentListener
import com.atomeng.erp.fac.api.FacEvents
import com.atomeng.erp.sal.api.SalSubscriptionContracts.PtlServiceRequestSubmitted
import com.atomeng.erp.sal.application.OpportunityService
import com.fasterxml.jackson.databind.ObjectMapper
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

/**
 * SAL 구독 (설계 01 B6): `fac.inspection.due-approaching`(fac::api) → 점검 도래 리드(BR-SAL-007, TC-SAL-020),
 * `ptl.service-request.submitted`(PTL 발행, 계약 sal::api SalSubscriptionContracts) → 포털 리드. core.processed_event 로 이벤트 단위 멱등,
 * 업무 키 단위 중복은 부분 유니크 인덱스(ON CONFLICT DO NOTHING)로 한 번 더 막는다.
 */
@Component
class SalEventListener(private val opportunities: OpportunityService, private val om: ObjectMapper) {

    @EventListener(condition = "#env.eventType == 'fac.inspection.due-approaching'")
    @IdempotentListener(consumer = DUE_CONSUMER)
    fun onDueApproaching(env: EventEnvelope) {
        opportunities.onDueApproaching(om.convertValue(env.payload, FacEvents.InspectionDueApproaching::class.java))
    }

    @EventListener(condition = "#env.eventType == 'ptl.service-request.submitted'")
    @IdempotentListener(consumer = PTL_CONSUMER)
    fun onServiceRequest(env: EventEnvelope) {
        opportunities.onServiceRequest(om.convertValue(env.payload, PtlServiceRequestSubmitted::class.java))
    }

    companion object {
        const val DUE_CONSUMER = "sal.due-soon-lead"
        const val PTL_CONSUMER = "sal.portal-lead"
    }
}
