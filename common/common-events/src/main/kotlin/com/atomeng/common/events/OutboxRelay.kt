package com.atomeng.common.events

import com.fasterxml.jackson.databind.ObjectMapper
import io.micrometer.core.instrument.MeterRegistry
import io.micrometer.core.instrument.Timer
import java.io.IOException
import java.io.UncheckedIOException
import java.sql.ResultSet
import java.sql.Timestamp
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID
import org.slf4j.LoggerFactory
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowCallbackHandler
import org.springframework.jdbc.core.RowMapper
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.TransactionDefinition
import org.springframework.transaction.support.TransactionTemplate

/**
 * Outbox Relay (설계 10.2·10.3, 00-IMPL Step 7).
 *
 * - 미발행 AND next_attempt_at ≤ now 인 행을 `FOR UPDATE SKIP LOCKED` 로 1건씩 점유 → 여러 Relay 동시 실행 안전
 * - 이벤트 1건 = 트랜잭션 1개: send(리스너 처리 포함) + published_at 갱신이 원자적
 * - 실패 n회째(n=1..4): next_attempt_at = now + 5·2^n 초 → 10s, 20s, 40s, 80s
 * - 5회째 실패: core.outbox_dead 로 이동(원본 삭제) + outbox_dead_total 증가
 *
 * **구독자별 전달(보안 검토 CMN-14)** — 전송이 [SubscriberTransport](기본 [SpringEventTransport])이면:
 * - 점유는 그대로(이벤트 행 `FOR UPDATE SKIP LOCKED`), 구독자마다 **별도 트랜잭션**(REQUIRES_NEW)으로 전달하고
 *   같은 트랜잭션에 `core.outbox_delivery` DONE 행을 남긴다 → 한 구독자가 실패해도 다른 구독자의 처리는 커밋되고
 *   다시 전달되지 않는다. 구독자의 processed_event 중복 제거는 그 구독자 트랜잭션 안(MANDATORY) 그대로
 * - 실패한 구독자만 RETRY(시도 n회 → 5·2^n 초: 10 · 20 · 40 · 80s), 5회째 실패면 그 구독자만 DEAD(구독자별 DLQ,
 *   뷰 core.outbox_subscriber_dead) + outbox_subscriber_dead_total
 * - 이벤트 행: attempts = 구독자 최대 시도 수, next_attempt_at = 남은 RETRY 중 가장 이른 시각. 모두 DONE → published_at,
 *   RETRY 없이 DEAD 가 남으면 core.outbox_dead 로 이동([requeueDead] 는 DEAD 구독자만 다시 전달)
 *
 * 그 밖의 [EventTransport](시험용 대역 등)는 예전처럼 이벤트 1건 = 트랜잭션 1개.
 */
open class OutboxRelay(
    private val jdbc: JdbcTemplate,
    txManager: PlatformTransactionManager,
    private val transport: EventTransport,
    private val objectMapper: ObjectMapper,
    private val meters: MeterRegistry,
    private val clock: Clock,
) {
    private val perEventTx = TransactionTemplate(txManager).apply {
        propagationBehavior = TransactionDefinition.PROPAGATION_REQUIRES_NEW
    }
    private val failureTx = TransactionTemplate(txManager).apply {
        propagationBehavior = TransactionDefinition.PROPAGATION_REQUIRES_NEW
    }
    private val subscriberTx = TransactionTemplate(txManager).apply {
        propagationBehavior = TransactionDefinition.PROPAGATION_REQUIRES_NEW
    }

    @JvmRecord
    data class PollResult(val published: Int, val failed: Int, val dead: Int)

    /** 한 번 폴링(최대 batchSize 건). 스케줄러가 500ms 간격으로 호출한다. */
    open fun pollOnce(batchSize: Int): PollResult {
        var published = 0
        var failed = 0
        var dead = 0
        for (i in 0 until batchSize) {
            val o = processNext()
            if (o == Outcome.NONE) {
                break
            }
            when (o) {
                Outcome.PUBLISHED -> published++
                Outcome.RETRY -> failed++
                Outcome.DEAD -> dead++
                Outcome.NONE -> {}
            }
        }
        return PollResult(published, failed, dead)
    }

    open fun pollOnce(): PollResult = pollOnce(DEFAULT_BATCH)

    private enum class Outcome { NONE, PUBLISHED, RETRY, DEAD }

    private data class Claimed(val id: UUID, val eventType: String, val attempts: Int, val envelope: EventEnvelope)

    private fun perSubscriber(): Boolean =
        transport is SubscriberTransport && !(transport is SpringEventTransport && !transport.perSubscriber())

    private fun processNext(): Outcome {
        if (perSubscriber()) {
            return processNextPerSubscriber(transport as SubscriberTransport)
        }
        var claimed: Claimed? = null
        try {
            val found: Boolean? = perEventTx.execute { _ ->
                val now = clock.instant()
                val rows = jdbc.query(CLAIM_SQL, RowMapper { rs, _ -> map(rs) }, Timestamp.from(now))
                if (rows.isEmpty()) {
                    return@execute false
                }
                val c = rows[0]
                claimed = c
                val sample = Timer.start(meters)
                try {
                    transport.send(c.envelope)
                } catch (e: RuntimeException) {
                    throw e
                } catch (e: Exception) {
                    throw TransportException(e)
                } finally {
                    sample.stop(meters.timer("outbox_publish_seconds"))
                }
                jdbc.update(
                    "UPDATE core.outbox_event SET published_at = ? WHERE id = ?",
                    Timestamp.from(clock.instant()), c.id,
                )
                true
            }
            return if (found == true) Outcome.PUBLISHED else Outcome.NONE
        } catch (ex: RuntimeException) {
            val c = claimed ?: throw ex // 점유 전 오류(DB 장애 등)
            val cause: Throwable? = if (ex is TransportException) ex.cause else ex
            return recordFailure(c, cause)
        }
    }

    /** 구독자별 전달 상태(core.outbox_delivery) */
    private data class Delivery(val status: String, val attempts: Int, val nextAttemptAt: Instant?)

    /** CMN-14: 이벤트 1건을 구독자마다 별도 트랜잭션으로 전달하고 구독자별로 재시도 · DLQ */
    private fun processNextPerSubscriber(st: SubscriberTransport): Outcome {
        val o: Outcome? = perEventTx.execute { _ ->
            val now = clock.instant()
            val rows = jdbc.query(CLAIM_SQL, RowMapper { rs, _ -> map(rs) }, Timestamp.from(now))
            if (rows.isEmpty()) {
                return@execute Outcome.NONE
            }
            val c = rows[0]
            val state = HashMap<String, Delivery>()
            jdbc.query(
                "SELECT subscriber, status, attempts, next_attempt_at FROM core.outbox_delivery WHERE event_id = ?",
                RowCallbackHandler { rs ->
                    val next: Timestamp? = rs.getTimestamp("next_attempt_at")
                    state[rs.getString("subscriber")] = Delivery(rs.getString("status"), rs.getInt("attempts"),
                        next?.toInstant())
                },
                c.id,
            )
            val subs = st.subscribersFor(c.envelope)
            var lastError: String? = null
            val sample = Timer.start(meters)
            for (sub in subs) {
                val sid = abbreviate(sub.id(), 200)
                val d = state[sid]
                if (d != null && ("RETRY" != d.status || d.nextAttemptAt!!.isAfter(now))) {
                    continue // 이미 전달(DONE) · 구독자 DLQ(DEAD) · 아직 재시도 시각 전
                }
                val attempts = (d?.attempts ?: 0) + 1
                try {
                    subscriberTx.executeWithoutResult { _ ->
                        try {
                            sub.deliver(c.envelope)
                        } catch (e: RuntimeException) {
                            throw e
                        } catch (e: Exception) {
                            throw TransportException(e)
                        }
                        upsertDelivery(c.id, sid, "DONE", attempts, null, null, clock.instant())
                    }
                    state[sid] = Delivery("DONE", attempts, null)
                } catch (ex: RuntimeException) {
                    val cause: Throwable? = if (ex is TransportException) ex.cause else ex
                    val error = abbreviate("$sid: $cause", 2000)
                    val dead = attempts >= MAX_ATTEMPTS
                    val next = if (dead) null else now.plus(backoff(attempts))
                    log.warn(
                        "outbox delivery failed: id={} type={} subscriber={} attempt={}/{} error={}", c.id,
                        c.eventType, sid, attempts, MAX_ATTEMPTS, error,
                    )
                    upsertDelivery(c.id, sid, if (dead) "DEAD" else "RETRY", attempts, next, error, now)
                    state[sid] = Delivery(if (dead) "DEAD" else "RETRY", attempts, next)
                    lastError = error
                    if (dead) {
                        meters.counter("outbox_subscriber_dead_total", "type", c.eventType, "subscriber", sid).increment()
                    }
                }
            }
            sample.stop(meters.timer("outbox_publish_seconds"))

            var maxAttempts = c.attempts
            var nextDue: Instant? = null
            var anyDead = false
            for (sub in subs) {
                val d = state[abbreviate(sub.id(), 200)] ?: continue
                maxAttempts = maxOf(maxAttempts, d.attempts)
                if ("DEAD" == d.status) {
                    anyDead = true
                } else if ("RETRY" == d.status && (nextDue == null || d.nextAttemptAt!!.isBefore(nextDue))) {
                    nextDue = d.nextAttemptAt
                }
            }
            if (nextDue == null && !anyDead) {
                jdbc.update(
                    "UPDATE core.outbox_event SET published_at = ? WHERE id = ?", Timestamp.from(clock.instant()),
                    c.id,
                )
                jdbc.update("DELETE FROM core.outbox_delivery WHERE event_id = ?", c.id)
                return@execute Outcome.PUBLISHED
            }
            if (nextDue == null) {
                // 남은 재시도 없이 DEAD 구독자만 — 이벤트를 DLQ 로(구독자 상태는 남겨 재투입 시 DEAD 구독자만 재전달)
                jdbc.update(
                    "UPDATE core.outbox_event SET attempts = ?, last_error = coalesce(?, last_error) WHERE id = ?",
                    maxAttempts, lastError, c.id,
                )
                jdbc.update(
                    """
                    INSERT INTO core.outbox_dead
                    SELECT *, ?::timestamptz FROM core.outbox_event WHERE id = ?
                    """.trimIndent(),
                    Timestamp.from(now), c.id,
                )
                jdbc.update("DELETE FROM core.outbox_event WHERE id = ?", c.id)
                meters.counter("outbox_dead_total", "type", c.eventType).increment()
                return@execute Outcome.DEAD
            }
            jdbc.update(
                """
                UPDATE core.outbox_event SET attempts = ?, last_error = coalesce(?, last_error), next_attempt_at = ?
                 WHERE id = ?
                """.trimIndent(),
                maxAttempts, lastError, Timestamp.from(nextDue), c.id,
            )
            Outcome.RETRY
        }
        return o ?: Outcome.NONE
    }

    private fun upsertDelivery(
        eventId: UUID, subscriber: String, status: String, attempts: Int, next: Instant?, error: String?,
        at: Instant,
    ) {
        jdbc.update(
            """
            INSERT INTO core.outbox_delivery(event_id, subscriber, status, attempts, next_attempt_at, last_error, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (event_id, subscriber) DO UPDATE SET status = EXCLUDED.status, attempts = EXCLUDED.attempts,
                   next_attempt_at = EXCLUDED.next_attempt_at, last_error = EXCLUDED.last_error,
                   updated_at = EXCLUDED.updated_at
            """.trimIndent(),
            eventId, subscriber, status, attempts, next?.let { Timestamp.from(it) }, error, Timestamp.from(at),
        )
    }

    private fun recordFailure(c: Claimed, cause: Throwable?): Outcome {
        val attempts = c.attempts + 1
        val error = abbreviate(cause.toString(), 2000)
        log.warn(
            "outbox publish failed: id={} type={} attempt={}/{} error={}", c.id, c.eventType, attempts,
            MAX_ATTEMPTS, error,
        )
        return failureTx.execute { _ ->
            val now = clock.instant()
            if (attempts >= MAX_ATTEMPTS) {
                jdbc.update(
                    "UPDATE core.outbox_event SET attempts = ?, last_error = ? WHERE id = ?",
                    attempts, error, c.id,
                )
                jdbc.update(
                    """
                    INSERT INTO core.outbox_dead
                    SELECT *, ?::timestamptz FROM core.outbox_event WHERE id = ?
                    """.trimIndent(),
                    Timestamp.from(now), c.id,
                )
                jdbc.update("DELETE FROM core.outbox_event WHERE id = ?", c.id)
                meters.counter("outbox_dead_total", "type", c.eventType).increment()
                return@execute Outcome.DEAD
            }
            jdbc.update(
                """
                UPDATE core.outbox_event SET attempts = ?, last_error = ?, next_attempt_at = ?
                 WHERE id = ? AND published_at IS NULL
                """.trimIndent(),
                attempts, error, Timestamp.from(now.plus(backoff(attempts))), c.id,
            )
            Outcome.RETRY
        }!!
    }

    /** DLQ 재투입 (설계 10.3-3: SYSADMIN 이 원인 조치 후 attempts=0 으로 되돌림). */
    open fun requeueDead(eventId: UUID?): Int {
        val n: Int? = failureTx.execute { _ ->
            val moved = jdbc.update(
                """
                INSERT INTO core.outbox_event(id, aggregate_type, aggregate_id, event_type, event_version, payload,
                                              headers, occurred_at, published_at, attempts, last_error,
                                              next_attempt_at)
                SELECT id, aggregate_type, aggregate_id, event_type, event_version, payload, headers, occurred_at,
                       NULL, 0, last_error, ?::timestamptz
                  FROM core.outbox_dead WHERE id = ?
                """.trimIndent(),
                Timestamp.from(clock.instant()), eventId,
            )
            jdbc.update("DELETE FROM core.outbox_dead WHERE id = ?", eventId)
            // CMN-14: 구독자별 DLQ(DEAD) 구독자만 다시 전달(이미 DONE 인 구독자는 다시 받지 않는다)
            jdbc.update(
                """
                UPDATE core.outbox_delivery SET status = 'RETRY', attempts = 0, next_attempt_at = ?, updated_at = ?
                 WHERE event_id = ? AND status = 'DEAD'
                """.trimIndent(),
                Timestamp.from(clock.instant()), Timestamp.from(clock.instant()), eventId,
            )
            moved
        }
        return n ?: 0
    }

    private fun map(rs: ResultSet): Claimed {
        try {
            val headers = objectMapper.readTree(rs.getString("headers"))
            val actorId = if (headers.hasNonNull("actorId")) UUID.fromString(headers.get("actorId").asText()) else null
            val traceId = if (headers.hasNonNull("traceId")) headers.get("traceId").asText() else null
            val id = rs.getObject("id", UUID::class.java)
            val occurredAt = rs.getTimestamp("occurred_at").toInstant().atOffset(ZoneOffset.UTC)
            val env = EventEnvelope(
                id, rs.getString("event_type"), rs.getInt("event_version"), occurredAt,
                rs.getString("aggregate_type"), rs.getObject("aggregate_id", UUID::class.java), actorId, traceId,
                objectMapper.readTree(rs.getString("payload")),
            )
            return Claimed(id, env.eventType, rs.getInt("attempts"), env)
        } catch (e: IOException) {
            throw UncheckedIOException(e)
        }
    }

    /** 체크 예외를 트랜잭션 롤백 대상으로 감싸기 위한 내부 예외 */
    internal class TransportException(cause: Throwable?) : RuntimeException(cause) {
        private companion object {
            private const val serialVersionUID = 1L
        }
    }

    companion object {
        private val log = LoggerFactory.getLogger(OutboxRelay::class.java)

        const val MAX_ATTEMPTS = 5
        const val DEFAULT_BATCH = 100

        private val CLAIM_SQL = """
            SELECT id, aggregate_type, aggregate_id, event_type, event_version, payload::text AS payload,
                   headers::text AS headers, occurred_at, attempts
              FROM core.outbox_event
             WHERE published_at IS NULL AND next_attempt_at <= ?
             ORDER BY occurred_at, id
             LIMIT 1
               FOR UPDATE SKIP LOCKED
        """.trimIndent()

        /** 지수 백오프: n회째 실패 후 대기 = 5·2^n 초 (n=1 → 10s … n=4 → 80s) */
        @JvmStatic
        fun backoff(attempts: Int): Duration {
            if (attempts < 1) {
                throw IllegalArgumentException("attempts >= 1")
            }
            return Duration.ofSeconds(5L shl attempts)
        }

        private fun abbreviate(s: String, max: Int): String = if (s.length <= max) s else s.substring(0, max - 3) + "..."
    }
}
