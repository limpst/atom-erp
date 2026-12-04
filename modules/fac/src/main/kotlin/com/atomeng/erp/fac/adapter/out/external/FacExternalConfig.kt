package com.atomeng.erp.fac.adapter.out.external

import java.net.http.HttpClient
import java.time.Clock
import java.time.Duration
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.client.JdkClientHttpRequestFactory
import org.springframework.web.client.RestClient

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(FacExternalProperties::class)
internal class FacExternalConfig {

    @Bean
    fun jusoClient(p: FacExternalProperties): JusoClient {
        val j = p.juso()
        return JusoClient(restClient(j.baseUrl(), j.connectTimeout(), j.readTimeout()), j)
    }

    @Bean
    fun buildingRegisterClient(p: FacExternalProperties, clock: Clock): BuildingRegisterClient {
        val r = p.buildingRegister()
        return BuildingRegisterClient(restClient(r.baseUrl(), r.connectTimeout(), r.readTimeout()), r, clock)
    }

    companion object {
        @JvmStatic
        fun restClient(baseUrl: String, connect: Duration, read: Duration): RestClient {
            val jdk = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(connect).build()
            val factory = JdkClientHttpRequestFactory(jdk)
            factory.setReadTimeout(read)
            return RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build()
        }
    }
}
