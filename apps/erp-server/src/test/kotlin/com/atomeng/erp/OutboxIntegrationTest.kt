package com.atomeng.erp

import com.atomeng.common.events.EventEnvelope
import com.atomeng.common.events.EventTransport
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.common.events.OutboxRelay
import com.atomeng.erp.core.api.ProjectCreatedEvent
import com.atomeng.erp.support.IntegrationTestBase
import com.atomeng.erp.support.TestBeans.TestEventConsumer
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import java.time.Duration
import java.time.Instant
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.ApplicationEventPublisher
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.transaction.IllegalTransactionStateException
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate

/** 설계 10장 Transactional Outbox — TC-CORE-004, TC-CORE-005, 백오프·DLQ, 컨슈머 멱등 */
class OutboxIntegrationTest : IntegrationTestBase() {

    @Autowired
    lateinit var relay: OutboxRelay

    @Autowired
    lateinit var publisher: OutboxPublisher

    @Autowired
    lateinit var consumer: TestEventConsumer

    @Autowired
    lateinit var txManager: PlatformTransactionManager

    @Autowired
    lateinit var events: ApplicationEventPublisher

    @Autowired
    lateinit var projectService: com.atomeng.erp.core.application.ProjectService

    @Autowired
    lateinit var fanout: com.atomeng.erp.support.TestBeans.FanoutSubscribers

    @BeforeEach
    fun clean() {
        jdbc.execute("TRUNCATE core.outbox_event, core.outbox_dead, core.processed_event, core.outbox_delivery")
        consumer.reset()
        clock.reset()
    }

    @AfterEach
    fun resetClock() {
        clock.reset()
    }

    private fun createProjectViaApi(actor: UUID, clientId: UUID, name: String): UUID {
        val r = mvc.perform(`as`(postJson("/api/v1/core/projects",
                        "{\"name\":\"" + name + "\",\"serviceType\":\"PRECISE_DIAG\",\"clientId\":\"" + clientId
                                + "\",\"contractAmount\":12000000}"), actor, "PM"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.projectNo").value(org.hamcrest.Matchers.startsWith("PRJ-")))
                .andReturn()
        return UUID.fromString(json(r).get("id").asText())
    }

    private fun pending(): Int {
        return jdbc.queryForObject("SELECT count(*) FROM core.outbox_event WHERE published_at IS NULL", Int::class.java)!!
    }

    @Test
    @DisplayName("설계 10.2: 프로젝트 생성 = 업무 행 + outbox(core.project.created) 같은 트랜잭션, envelope 필드 채움")
    fun projectCreationWritesOutboxEvent() {
        val actor = actor()
        val clientId = createClient(actor, "합성발주처-" + UUID.randomUUID())
        val projectId = createProjectViaApi(actor, clientId, "합성 정밀안전진단")

        val row = jdbc.queryForMap("""
                SELECT event_type, aggregate_type, aggregate_id, payload->>'projectNo' AS no,
                       headers->>'actorId' AS actor, attempts, published_at FROM core.outbox_event""".trimIndent())
        assertThat(row["event_type"]).isEqualTo("core.project.created")
        assertThat(row["aggregate_type"]).isEqualTo("Project")
        assertThat(row["aggregate_id"]).isEqualTo(projectId)
        assertThat(row["no"] as String?).matches("PRJ-\\d{4}-\\d{4}")
        assertThat(row["actor"]).isEqualTo(actor.toString())
        assertThat(row["published_at"]).isNull()

        val eventId = jdbc.queryForObject("SELECT id FROM core.outbox_event", UUID::class.java)!!
        val result = relay.pollOnce()
        assertThat(result.published).isEqualTo(1)
        assertThat(pending()).isZero()
        assertThat(consumer.sideEffects(eventId)).isEqualTo(1)
    }

    @Test
    @DisplayName("TC-CORE-004: 프로젝트 생성 트랜잭션 중 예외 → 프로젝트·outbox 모두 롤백, 이벤트 미발행")
    fun tcCore004_rollbackLeavesNoEvent() {
        val clientId = createClient(actor(), "합성발주처-rb-" + UUID.randomUUID())
        val name = "합성 롤백 프로젝트 " + UUID.randomUUID()
        val tx = TransactionTemplate(txManager)
        assertThatThrownBy { tx.executeWithoutResult { _ ->
            projectService.create(com.atomeng.erp.core.application.ProjectService.CreateProject(
                    name, "PRECISE_INSP", clientId, null, null, null))
            assertThat(jdbc.queryForObject("SELECT count(*) FROM core.outbox_event", Int::class.java)).isEqualTo(1)
            throw IllegalStateException("후속 단계 실패(주입)")
        } }.hasMessageContaining("주입")

        assertThat(jdbc.queryForObject("SELECT count(*) FROM core.project WHERE name = ?", Int::class.java, name))
                .isZero()
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core.outbox_event", Int::class.java)).isZero()
        assertThat(relay.pollOnce().published).isZero()
        assertThat(consumer.deliveries()).isZero()

        // API 경로: 존재하지 않는 고객 → 422, outbox 0
        mvc.perform(`as`(postJson("/api/v1/core/projects", "{\"name\":\"합성\",\"serviceType\":\"PRECISE_DIAG\","
                        + "\"clientId\":\"" + UUID.randomUUID() + "\"}"), actor(), "PM"))
                .andExpect(status().`is`(422)).andExpect(jsonPath("$.code").value("CORE-422-001"))
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core.outbox_event", Int::class.java)).isZero()
    }

    @Test
    @DisplayName("설계 10.2: OutboxPublisher 는 업무 트랜잭션 밖에서 호출 불가 (MANDATORY)")
    fun publisherRequiresTransaction() {
        assertThatThrownBy { publisher.publish(ProjectCreatedEvent(UUID.randomUUID(), "PRJ-2026-9999",
                "PRECISE_DIAG", UUID.randomUUID())) }.isInstanceOf(IllegalTransactionStateException::class.java)
    }

    @Test
    @DisplayName("TC-CORE-005: Relay 강제 종료(처리 도중 중단) 후 재기동 → 미발행 이벤트 전량 발행, 중복 소비 0")
    fun tcCore005_relayCrashAndRestart() {
        val actor = actor()
        val clientId = createClient(actor, "합성발주처-crash-" + UUID.randomUUID())
        for (i in 0 until 5) {
            createProjectViaApi(actor, clientId, "합성 프로젝트 " + i)
        }
        assertThat(pending()).isEqualTo(5)
        val eventIds: List<UUID> = jdbc.queryForList("SELECT id FROM core.outbox_event", UUID::class.java)

        // Relay #1: 2건 발행 후 3번째 이벤트를 컨슈머에 전달하는 도중 프로세스가 죽은 상황
        //  → 전송과 published_at 갱신·컨슈머 처리가 한 트랜잭션이라 3번째는 통째로 롤백
        val sent = AtomicInteger()
        val crashing = EventTransport { env ->
            if (sent.incrementAndGet() == 3) {
                events.publishEvent(env)                       // 컨슈머까지 전달된 뒤
                throw IllegalStateException("relay killed") // 커밋 전에 중단
            }
            events.publishEvent(env)
        }
        val relay1 = OutboxRelay(jdbc, txManager, crashing, objectMapper, SimpleMeterRegistry(), clock)
        val r1 = relay1.pollOnce(3)
        assertThat(r1.published).isEqualTo(2)
        assertThat(pending()).isEqualTo(3)
        assertThat(consumer.exactlyOnceCount(eventIds)).isEqualTo(2)
        assertThat(consumer.deliveries()).isEqualTo(3) // 3번째는 전달됐지만 롤백

        // Relay #2 재기동 (백오프 10초 경과 후)
        clock.advance(Duration.ofSeconds(11))
        val r2 = relay.pollOnce()
        assertThat(r2.published).isEqualTo(3)
        assertThat(pending()).isZero()

        // 전량 1회씩만 소비(커밋된 부수효과 기준)
        assertThat(consumer.exactlyOnceCount(eventIds)).isEqualTo(5)
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core.processed_event WHERE consumer = ?",
                Int::class.java, TestEventConsumer.CONSUMER)).isEqualTo(5)

        // at-least-once 재전달(같은 envelope 다시 도착) → processed_event 로 스킵, 부수효과 그대로
        val anyEvent = eventIds[0]
        val dup = EventEnvelope(anyEvent, "core.project.created", 1, Instant.now().atOffset(java.time.ZoneOffset.UTC),
                "Project", UUID.randomUUID(), actor, null, objectMapper.createObjectNode())
        TransactionTemplate(txManager).executeWithoutResult { _ -> events.publishEvent(dup) }
        assertThat(consumer.sideEffects(anyEvent)).isEqualTo(1)
        assertThat(consumer.exactlyOnceCount(eventIds)).isEqualTo(5)
    }

    @Test
    @DisplayName("설계 10.3: 실패 시 지수 백오프 10s→20s→40s→80s, 5회째 실패 → outbox_dead 이동, 재투입 후 발행")
    fun backoffThenDeadLetterThenRequeue() {
        val clientId = createClient(actor(), "합성발주처-dlq-" + UUID.randomUUID())
        createProjectViaApi(actor(), clientId, "합성 DLQ 프로젝트")
        val eventId = jdbc.queryForObject("SELECT id FROM core.outbox_event", UUID::class.java)!!
        consumer.setAlwaysFail(true)

        val expectedDelays = longArrayOf(10, 20, 40, 80)
        for (attempt in 1..4) {
            val r = relay.pollOnce()
            assertThat(r.failed).`as`("attempt %d", attempt).isEqualTo(1)
            val row = jdbc.queryForMap("SELECT attempts, last_error, next_attempt_at FROM core.outbox_event")
            assertThat(row["attempts"]).isEqualTo(attempt)
            assertThat(row["last_error"] as String?).contains("injected")
            val next = (row["next_attempt_at"] as java.sql.Timestamp).toInstant()
            val delay = Duration.between(clock.instant(), next).toSeconds()
            assertThat(delay).`as`("backoff after attempt %d", attempt)
                    .isBetween(expectedDelays[attempt - 1] - 1, expectedDelays[attempt - 1])
            // 아직 때가 안 됐으면 재시도하지 않는다
            assertThat(relay.pollOnce()).isEqualTo(OutboxRelay.PollResult(0, 0, 0))
            clock.advance(Duration.ofSeconds(expectedDelays[attempt - 1]))
        }
        val last = relay.pollOnce()
        assertThat(last.dead).isEqualTo(1)
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core.outbox_event", Int::class.java)).isZero()
        val dead = jdbc.queryForMap("SELECT id, attempts, dead_at FROM core.outbox_dead")
        assertThat(dead["id"]).isEqualTo(eventId)
        assertThat(dead["attempts"]).isEqualTo(5)
        assertThat(dead["dead_at"]).isNotNull()
        assertThat(consumer.deliveries()).isEqualTo(5)
        assertThat(consumer.sideEffects(eventId)).isZero()
        // 실패한 시도의 processed_event 는 업무와 함께 롤백되어 남지 않는다
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core.processed_event", Int::class.java)).isZero()

        // 운영자 원인 조치 후 재투입(attempts=0)
        consumer.setAlwaysFail(false)
        assertThat(relay.requeueDead(eventId)).isEqualTo(1)
        assertThat(relay.pollOnce().published).isEqualTo(1)
        assertThat(consumer.sideEffects(eventId)).isEqualTo(1)
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core.outbox_dead", Int::class.java)).isZero()
    }

    private fun processed(consumer: String, eventId: UUID): Int {
        return jdbc.queryForObject("SELECT count(*) FROM core.processed_event WHERE consumer = ? AND event_id = ?",
                Int::class.java, consumer, eventId)!!
    }

    private fun delivery(eventId: UUID, subscriber: String): String? {
        val rows = jdbc.queryForList("SELECT status || ':' || attempts FROM core.outbox_delivery WHERE event_id = ? "
                + "AND subscriber = ?", String::class.java, eventId, subscriber)
        return if (rows.isEmpty()) null else rows[0]
    }

    @Test
    @DisplayName("CMN-14: 같은 이벤트의 한 구독자가 실패해도 다른 구독자 처리는 커밋 · 재전달 없음, 실패 구독자만 10→20→40→80s 재시도 후 "
            + "구독자별 DLQ, 재투입은 DEAD 구독자만")
    fun cmn14PerSubscriberDeliveryAndDeadLetter() {
        val good = com.atomeng.erp.support.TestBeans.FanoutSubscribers.GOOD
        val bad = com.atomeng.erp.support.TestBeans.FanoutSubscribers.BAD
        fanout.reset(true)
        val eventId = UUID.randomUUID()
        jdbc.update("""
                INSERT INTO core.outbox_event(id, aggregate_type, aggregate_id, event_type, payload, next_attempt_at)
                VALUES (?, 'Fanout', ?, 'tst.fanout.raised', '{}'::jsonb, ?)""".trimIndent(), eventId, UUID.randomUUID(),
                java.sql.Timestamp.from(clock.instant()))

        assertThat(relay.pollOnce()).isEqualTo(OutboxRelay.PollResult(0, 1, 0))
        assertThat(processed(good, eventId)).isEqualTo(1)   // 커밋됨
        assertThat(processed(bad, eventId)).isZero()        // 롤백됨
        assertThat(consumer.sideEffects(eventId)).isEqualTo(1)   // 모든 이벤트를 받는 시험 컨슈머도 커밋
        assertThat(delivery(eventId, good)).isEqualTo("DONE:1")
        assertThat(delivery(eventId, bad)).isEqualTo("RETRY:1")

        val delays = longArrayOf(10, 20, 40, 80)
        for (attempt in 1..4) {
            val row = jdbc.queryForMap("SELECT attempts, last_error, next_attempt_at FROM core.outbox_event WHERE id = ?", eventId)
            assertThat(row["attempts"]).isEqualTo(attempt)
            assertThat(row["last_error"] as String?).contains(bad).contains("injected")
            val delay = Duration.between(clock.instant(), (row["next_attempt_at"] as java.sql.Timestamp).toInstant()).toSeconds()
            assertThat(delay).`as`("attempt %d", attempt).isBetween(delays[attempt - 1] - 1, delays[attempt - 1])
            assertThat(relay.pollOnce()).isEqualTo(OutboxRelay.PollResult(0, 0, 0))   // 재시도 시각 전
            clock.advance(Duration.ofSeconds(delays[attempt - 1]))
            val r = relay.pollOnce()
            assertThat(if (attempt < 4) r.failed else r.dead).`as`("attempt %d", attempt + 1).isEqualTo(1)
        }
        // 5회째 실패: bad 구독자만 DEAD(구독자별 DLQ), 이벤트는 outbox_dead 로. good · 시험 컨슈머는 다시 받지 않았다
        assertThat(fanout.badDeliveries()).isEqualTo(5)
        assertThat(fanout.goodDeliveries()).isEqualTo(1)
        assertThat(consumer.deliveries()).isEqualTo(1)
        assertThat(delivery(eventId, bad)).isEqualTo("DEAD:5")
        assertThat(delivery(eventId, good)).isEqualTo("DONE:1")
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core.outbox_event WHERE id = ?", Int::class.java, eventId)).isZero()
        assertThat(jdbc.queryForObject("SELECT attempts FROM core.outbox_dead WHERE id = ?", Int::class.java, eventId)).isEqualTo(5)
        assertThat(jdbc.queryForList("SELECT subscriber FROM core.outbox_subscriber_dead WHERE event_id = ?", String::class.java, eventId))
                .containsExactly(bad)

        // 원인 조치 후 재투입 → DEAD 구독자만 다시 전달, 이미 처리한 구독자는 그대로 1회
        fanout.reset(false)
        assertThat(relay.requeueDead(eventId)).isEqualTo(1)
        assertThat(relay.pollOnce().published).isEqualTo(1)
        assertThat(fanout.badDeliveries()).isEqualTo(1)
        assertThat(fanout.goodDeliveries()).isZero()
        assertThat(processed(bad, eventId)).isEqualTo(1)
        assertThat(processed(good, eventId)).isEqualTo(1)
        assertThat(consumer.sideEffects(eventId)).isEqualTo(1)
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core.outbox_delivery WHERE event_id = ?", Int::class.java, eventId))
                .isZero()
    }
}
