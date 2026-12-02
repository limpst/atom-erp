package com.atomeng.erp.fcd.application

import com.atomeng.common.core.text.isBlankJava
import com.atomeng.erp.fcd.adapter.out.aip.HttpFraudServiceAdapter
import com.atomeng.erp.fcd.adapter.out.aip.StubFraudServiceAdapter
import com.atomeng.erp.fcd.application.port.FraudServicePort
import com.atomeng.erp.fcd.domain.features.CategoryCatalog
import com.atomeng.erp.fcd.domain.features.HolidayCalendar
import java.time.Duration
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/** FCD 빈 구성 — Python 서비스 주소가 있으면 HTTP 어댑터, 없으면 스텁 */
@Configuration
class FcdConfig {

    @Bean
    @ConditionalOnMissingBean(FraudServicePort::class)
    fun fraudServicePort(
        @Value("\${atom.fcd.aip.base-url:}") baseUrl: String?,
        @Value("\${atom.fcd.aip.timeout:800ms}") timeout: Duration,
    ): FraudServicePort =
        if (baseUrl == null || baseUrl.isBlankJava()) StubFraudServiceAdapter()
        else HttpFraudServiceAdapter(baseUrl, timeout)

    @Bean
    fun fcdHolidayCalendar(): HolidayCalendar = HolidayCalendar.fromClasspath()

    @Bean
    fun fcdCategoryCatalog(): CategoryCatalog = CategoryCatalog.fromClasspath()
}
