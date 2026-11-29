package com.atomeng.erp.aip.application

import com.atomeng.erp.aip.adapter.out.persistence.AipJdbc
import com.atomeng.erp.aip.adapter.out.worker.DisabledAipWorker
import com.atomeng.erp.aip.adapter.out.worker.HttpAipWorkerClient
import com.atomeng.erp.aip.application.port.AipWorkerPort
import java.nio.charset.StandardCharsets
import java.time.Clock
import org.slf4j.LoggerFactory
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AipProperties::class)
internal class AipConfig {

    /** atom.aip.worker.base-url 이 있으면 Python 워커 HTTP, 없으면 비활성(기본 — vLLM 도 호출하지 않음) */
    @Bean
    fun aipWorkerPort(p: AipProperties, clock: Clock): AipWorkerPort {
        if (p.worker().enabled()) {
            log.info("AIP 워커 연결: {} (HMAC 서명)", p.worker().baseUrl())
            val secret = p.worker().sharedSecret()
            return HttpAipWorkerClient(p.worker().baseUrl()!!, p.worker().connectTimeout(), AipJdbc.MAPPER,
                secret?.toByteArray(StandardCharsets.UTF_8), p.worker().allowedHosts(), clock)
        }
        log.info("atom.aip.worker.base-url 미설정 — AIP 워커 비활성(동기 호출 DISABLED, 비동기 Job 대기)")
        return DisabledAipWorker()
    }

    private companion object {
        val log = LoggerFactory.getLogger(AipConfig::class.java)
    }
}
