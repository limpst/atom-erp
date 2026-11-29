package com.atomeng.erp.rpt.adapter.`in`.event

import com.atomeng.common.events.EventEnvelope
import com.atomeng.common.events.IdempotentListener
import com.atomeng.erp.rpt.api.RptSubscriptionContracts.QarReviewDecided
import com.atomeng.erp.rpt.application.PublishService
import com.fasterxml.jackson.databind.ObjectMapper
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

/**
 * RPT 구독 (설계 06 B6): `qar.review.approved` / `qar.review.rejected`(생산자 QAR WorkflowEngine — outbox → Relay).
 * core.processed_event 로 이벤트 단위 멱등.
 */
@Component
class QarReviewListener(private val publish: PublishService, private val om: ObjectMapper) {

    @EventListener(condition = "#env.eventType == 'qar.review.approved'")
    @IdempotentListener(consumer = CONSUMER)
    fun onApproved(env: EventEnvelope) {
        publish.onReviewDecided(om.convertValue(env.payload, QarReviewDecided::class.java), true)
    }

    @EventListener(condition = "#env.eventType == 'qar.review.rejected'")
    @IdempotentListener(consumer = CONSUMER)
    fun onRejected(env: EventEnvelope) {
        publish.onReviewDecided(om.convertValue(env.payload, QarReviewDecided::class.java), false)
    }

    companion object {
        const val CONSUMER = "rpt.review-decision"
    }
}
