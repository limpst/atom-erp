package com.atomeng.common.events

import com.fasterxml.jackson.databind.JsonNode
import java.time.OffsetDateTime
import java.util.UUID

/** 전송 봉투 (설계 10.1 Envelope). eventId = outbox_event.id (UUID v7) — 컨슈머 멱등 키. */
@JvmRecord
data class EventEnvelope(
    val eventId: UUID,
    val eventType: String,
    val eventVersion: Int,
    val occurredAt: OffsetDateTime,
    val aggregateType: String,
    val aggregateId: UUID,
    val actorId: UUID?,
    val traceId: String?,
    val payload: JsonNode,
)
