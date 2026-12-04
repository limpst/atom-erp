package com.atomeng.erp.sal.application

import com.atomeng.erp.sal.domain.DiscountPolicy
import com.atomeng.erp.sal.domain.fee.FeeEngine
import com.atomeng.erp.sal.domain.qual.QualificationScorer
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(SalProperties::class)
internal class SalConfig {

    @Bean
    fun salDiscountPolicy(p: SalProperties): DiscountPolicy = DiscountPolicy(p.discountLimits)

    @Bean
    fun salFeeEngine(): FeeEngine = FeeEngine()

    @Bean
    fun salQualificationScorer(): QualificationScorer = QualificationScorer()
}
