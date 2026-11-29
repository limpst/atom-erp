package com.atomeng.erp.fac.adapter.out.external

import com.atomeng.erp.fac.application.port.RegisterPorts.ExternalUnavailable
import java.time.Duration
import org.slf4j.LoggerFactory
import org.springframework.web.client.HttpServerErrorException
import org.springframework.web.client.ResourceAccessException

/**
 * 단순 재시도: 타임아웃·I/O(ResourceAccessException)·5xx 만 재시도, 지수 백오프(×2, 최대 2s).
 * 운영은 Resilience4j retry + circuitBreaker 로 교체 예정(02-IMPL Step 3) — 지금은 의존성 없이 같은 정책.
 */
internal class Retry private constructor() {

    companion object {
        private val log = LoggerFactory.getLogger(Retry::class.java)
        private val MAX_BACKOFF: Duration = Duration.ofSeconds(2)

        @JvmStatic
        fun <T> call(name: String, maxAttempts: Int, initialBackoff: Duration, action: () -> T): T {
            var backoff = initialBackoff
            var last: RuntimeException? = null
            for (attempt in 1..maxAttempts) {
                try {
                    return action()
                } catch (e: RuntimeException) {
                    if (e !is ResourceAccessException && e !is HttpServerErrorException) {
                        throw e
                    }
                    last = e
                    log.warn("{} 호출 실패 {}/{}: {}", name, attempt, maxAttempts, e.javaClass.simpleName)
                    if (attempt < maxAttempts) {
                        sleep(backoff)
                        backoff = if (backoff.multipliedBy(2) > MAX_BACKOFF) MAX_BACKOFF else backoff.multipliedBy(2)
                    }
                }
            }
            throw ExternalUnavailable(if (last is ResourceAccessException) "TIMEOUT" else "HTTP_5XX", last)
        }

        private fun sleep(d: Duration) {
            try {
                Thread.sleep(d.toMillis())
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                throw ExternalUnavailable("INTERRUPTED", e)
            }
        }
    }
}
