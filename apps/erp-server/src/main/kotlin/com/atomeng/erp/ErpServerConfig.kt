package com.atomeng.erp

import java.time.Clock
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAccessor
import java.util.Optional
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.data.auditing.DateTimeProvider

@Configuration(proxyBeanMethods = false)
internal class ErpServerConfig {

    /** JPA 감사 시각도 주입된 Clock 을 따른다(테스트 시계 제어). µs 절삭 = timestamptz 정밀도. */
    @Bean
    fun atomDateTimeProvider(clock: Clock): DateTimeProvider =
        DateTimeProvider { Optional.of<TemporalAccessor>(clock.instant().truncatedTo(ChronoUnit.MICROS)) }
}
