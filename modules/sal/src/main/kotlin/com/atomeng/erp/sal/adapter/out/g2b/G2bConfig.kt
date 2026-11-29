package com.atomeng.erp.sal.adapter.out.g2b

import com.fasterxml.jackson.databind.ObjectMapper
import java.net.http.HttpClient
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.client.JdkClientHttpRequestFactory
import org.springframework.web.client.RestClient

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(G2bProperties::class)
internal class G2bConfig {

    @Bean
    fun g2bApiClient(p: G2bProperties, om: ObjectMapper): G2bApiClient = G2bApiClient(restClient(p), p, om)

    companion object {
        @JvmStatic
        fun restClient(p: G2bProperties): RestClient {
            val jdk = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(p.connectTimeout).build()
            val factory = JdkClientHttpRequestFactory(jdk)
            factory.setReadTimeout(p.readTimeout)
            return RestClient.builder().baseUrl(p.baseUrl).requestFactory(factory).build()
        }
    }
}
