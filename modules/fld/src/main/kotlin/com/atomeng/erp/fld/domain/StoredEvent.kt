package com.atomeng.erp.fld.domain

import com.fasterxml.jackson.databind.JsonNode
import java.time.Instant
import java.util.UUID

/** fld.defect_event 1행(서버 확정 이벤트) */
@JvmRecord
data class StoredEvent(
    val seq: Long, val opId: UUID?, val defectId: UUID?, val roundId: UUID?, val zoneId: UUID?, val eventType: String?,
    val payload: JsonNode?, val hlc: String?, val deviceId: UUID?, val actorId: UUID?, val afterLock: Boolean,
    val receivedAt: Instant?,
)
