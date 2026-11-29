package com.atomeng.common.events

import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.actor.CurrentActor
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import java.sql.Timestamp
import java.time.Clock
import java.util.UUID
import org.slf4j.MDC
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

/**
 * Transactional Outbox 발행 (설계 10.2, 00-IMPL Step 7).
 * 업무 트랜잭션 안에서만 호출할 수 있다(MANDATORY) → 업무 데이터와 이벤트가 같이 커밋/롤백(TC-CORE-004).
 *
 * Kotlin: @Bean 으로 등록되고 method 수준 @Transactional 이라 all-open 이 붙지 않는다 → open 을 직접 쓴다(CGLIB proxy).
 */
open class OutboxPublisher(
    private val jdbc: JdbcTemplate,
    private val objectMapper: ObjectMapper,
    private val currentActor: CurrentActor,
    private val clock: Clock,
) {

    /** @return eventId (UUID v7) */
    @Transactional(propagation = Propagation.MANDATORY)
    open fun publish(event: DomainEvent): UUID {
        EventNames.requireValid(event.eventType())
        val eventId = UuidV7.next()
        val headers = objectMapper.createObjectNode()
        headers.put("actorId", currentActor.actorIdOrSystem().toString())
        val traceId: String? = MDC.get("traceId")
        if (traceId != null) {
            headers.put("traceId", traceId)
        }
        val now = Timestamp.from(clock.instant())
        jdbc.update(
            """
            INSERT INTO core.outbox_event(id, aggregate_type, aggregate_id, event_type, event_version,
                                          payload, headers, occurred_at, next_attempt_at)
            VALUES (?, ?, ?, ?, ?, ?::jsonb, ?::jsonb, ?, ?)
            """.trimIndent(),
            eventId, event.aggregateType(), event.aggregateId(), event.eventType(), event.eventVersion(),
            objectMapper.valueToTree<JsonNode>(event).toString(), headers.toString(), now, now,
        )
        return eventId
    }
}
