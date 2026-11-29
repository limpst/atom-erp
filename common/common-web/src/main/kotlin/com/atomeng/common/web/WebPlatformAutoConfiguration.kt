package com.atomeng.common.web

import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.web.idempotency.IdempotencyFilter
import com.atomeng.common.web.idempotency.IdempotencyProperties
import com.atomeng.common.web.idempotency.IdempotencyPurgeJob
import com.atomeng.common.web.idempotency.IdempotencyStore
import com.atomeng.common.web.json.BoundedBigDecimalModule
import com.atomeng.common.web.problem.GlobalProblemHandler
import com.atomeng.common.web.problem.ProblemFactory
import com.atomeng.common.web.problem.ProblemWriter
import com.fasterxml.jackson.databind.ObjectMapper
import java.time.Clock
import java.util.Optional
import org.springframework.beans.factory.ObjectProvider
import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.web.servlet.FilterRegistrationBean
import org.springframework.context.MessageSource
import org.springframework.context.annotation.Bean
import org.springframework.jdbc.core.JdbcTemplate

/** common-web 자동 구성: problem+json, 멱등 키 필터·저장소·정리 배치. */
@AutoConfiguration
@EnableConfigurationProperties(IdempotencyProperties::class)
class WebPlatformAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    fun atomClock(): Clock = Clock.systemUTC()

    /** 요청 본문 BigDecimal 지수 · 정밀도 상한 (SEC-001, Spring Boot 가 Module 빈을 ObjectMapper 에 등록) */
    @Bean
    fun boundedBigDecimalModule(): BoundedBigDecimalModule = BoundedBigDecimalModule()

    @Bean
    @ConditionalOnMissingBean
    fun problemFactory(messageSource: MessageSource): ProblemFactory = ProblemFactory(messageSource)

    @Bean
    @ConditionalOnMissingBean
    fun problemWriter(factory: ProblemFactory, objectMapper: ObjectMapper): ProblemWriter =
        ProblemWriter(factory, objectMapper)

    @Bean
    @ConditionalOnMissingBean
    fun globalProblemHandler(factory: ProblemFactory): GlobalProblemHandler = GlobalProblemHandler(factory)

    @Bean
    @ConditionalOnMissingBean
    fun idempotencyStore(jdbc: JdbcTemplate, clock: Clock): IdempotencyStore = IdempotencyStore(jdbc, clock)

    @Bean
    fun idempotencyFilter(
        store: IdempotencyStore,
        currentActor: ObjectProvider<CurrentActor>,
        writer: ProblemWriter,
        props: IdempotencyProperties,
        objectMapper: ObjectMapper,
        clock: Clock,
        replayAuth: ObjectProvider<IdempotencyFilter.ReplayAuthorization>,
    ): FilterRegistrationBean<IdempotencyFilter> {
        val actor: CurrentActor = currentActor.getIfAvailable { CurrentActor { Optional.empty() } }
        // CMN-09: 재반환 전 권한 재확인 구현(common-identity)이 있으면 켠다
        val reauthorize = replayAuth.getIfAvailable() != null
        val reg = FilterRegistrationBean(IdempotencyFilter(store, actor, writer, props, objectMapper, clock, reauthorize))
        reg.order = IDEMPOTENCY_FILTER_ORDER
        reg.addUrlPatterns("/api/*")
        return reg
    }

    @Bean
    @ConditionalOnProperty(prefix = "atom.idempotency", name = ["purge-enabled"], havingValue = "true", matchIfMissing = true)
    fun idempotencyPurgeJob(store: IdempotencyStore, props: IdempotencyProperties, clock: Clock): IdempotencyPurgeJob =
        IdempotencyPurgeJob(store, props, clock)

    companion object {
        /** 보안 필터 체인(-100) 뒤에서 실행되어야 actor 를 알 수 있다. */
        const val IDEMPOTENCY_FILTER_ORDER = -50
    }
}
