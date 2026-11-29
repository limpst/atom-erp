package com.atomeng.common.events

import com.atomeng.common.core.actor.CurrentActor
import com.fasterxml.jackson.databind.ObjectMapper
import io.micrometer.core.instrument.MeterRegistry
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import java.time.Clock
import java.util.Optional
import org.springframework.beans.factory.ObjectProvider
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory
import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.annotation.Bean
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.transaction.PlatformTransactionManager

/** common-events 자동 구성. Relay 스케줄은 atom.outbox.relay.enabled=true(기본)일 때만. */
@AutoConfiguration
class EventsAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    fun outboxPublisher(
        jdbc: JdbcTemplate, om: ObjectMapper, actor: ObjectProvider<CurrentActor>,
        clock: ObjectProvider<Clock>,
    ): OutboxPublisher =
        OutboxPublisher(
            jdbc, om, actor.getIfAvailable { CurrentActor { Optional.empty() } },
            clock.getIfAvailable { Clock.systemUTC() },
        )

    @Bean
    @ConditionalOnMissingBean
    fun eventTransport(publisher: ApplicationEventPublisher, beans: ConfigurableListableBeanFactory): EventTransport =
        // CMN-14: 빈 팩토리를 넘겨 구독자 단위 전달 · 재시도 · DLQ 를 켠다
        SpringEventTransport(publisher, beans)

    @Bean
    @ConditionalOnMissingBean
    fun outboxRelay(
        jdbc: JdbcTemplate, tx: PlatformTransactionManager, transport: EventTransport,
        om: ObjectMapper, meters: ObjectProvider<MeterRegistry>, clock: ObjectProvider<Clock>,
    ): OutboxRelay =
        OutboxRelay(
            jdbc, tx, transport, om, meters.getIfAvailable { SimpleMeterRegistry() },
            clock.getIfAvailable { Clock.systemUTC() },
        )

    @Bean
    @ConditionalOnMissingBean
    fun processedEvents(jdbc: JdbcTemplate): ProcessedEvents = ProcessedEvents(jdbc)

    @Bean
    fun idempotentListenerAspect(processed: ProcessedEvents): IdempotentListenerAspect =
        IdempotentListenerAspect(processed)

    @Bean
    @ConditionalOnProperty(prefix = "atom.outbox.relay", name = ["enabled"], havingValue = "true", matchIfMissing = true)
    fun outboxRelayScheduler(relay: OutboxRelay): OutboxRelayScheduler = OutboxRelayScheduler(relay)

    /** 500ms 폴링. 다중 인스턴스는 SKIP LOCKED 로 안전(리더 선출 ShedLock/K8s Lease 는 Step 15). */
    open class OutboxRelayScheduler(private val relay: OutboxRelay) {

        @Scheduled(fixedDelayString = "\${atom.outbox.relay.poll-interval:500ms}")
        open fun poll() {
            relay.pollOnce()
        }
    }
}
