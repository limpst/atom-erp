package com.atomeng.erp.fac.adapter.out.external

import com.atomeng.erp.fac.application.port.RegisterPorts.ExternalUnavailable
import java.io.IOException
import java.time.Duration
import org.slf4j.LoggerFactory
import org.springframework.web.client.HttpServerErrorException
import org.springframework.web.client.ResourceAccessException
import org.springframework.web.client.RestClientException
import org.springframework.web.client.RestClientResponseException

/**
 * 단순 재시도: 타임아웃·I/O(ResourceAccessException)·5xx 만 재시도, 지수 백오프(×2, 최대 2s).
 * 운영은 Resilience4j retry + circuitBreaker 로 교체 예정(02-IMPL Step 3) — 지금은 의존성 없이 같은 정책.
 *
 * 읽기 전용 GET 조회([read])는 **응답 본문 읽기 중 끊김**도 같은 정책(횟수 · 백오프)으로 다시 한다(2026-12-04 묶음 W).
 * 헤더를 받은 뒤 본문 stream 이 끊기면(연결 닫힘 · 읽기 timeout 타이머가 stream 을 닫음 · 잘린 chunk) Spring 은
 * ResourceAccessException 이 아니라 `RestClientException("Error while extracting response …", IOException)` 을 던진다.
 * 같은 GET 을 다시 보내도 서버 상태가 바뀌지 않으므로 안전하다. 쓰기 호출([call])은 그대로 — 본문을 못 읽었어도 서버는 이미
 * 처리했을 수 있다. 끝내 실패하면 I/O 실패와 같은 사유 `TIMEOUT`(새 사유 코드를 만들지 않는다 — 화면 라벨 그대로).
 */
internal class Retry private constructor() {

    companion object {
        private val log = LoggerFactory.getLogger(Retry::class.java)
        private val MAX_BACKOFF: Duration = Duration.ofSeconds(2)

        /** 쓰기 · 비멱등 호출: 타임아웃 · I/O · 5xx 만 재시도(본문 읽기 끊김은 재시도하지 않는다) */
        @JvmStatic
        fun <T> call(name: String, maxAttempts: Int, initialBackoff: Duration, action: () -> T): T =
            run(name, maxAttempts, initialBackoff, false, action)

        /** 읽기 전용 GET 조회: [call] + 응답 본문 읽기 중 끊김도 재시도 */
        @JvmStatic
        fun <T> read(name: String, maxAttempts: Int, initialBackoff: Duration, action: () -> T): T =
            run(name, maxAttempts, initialBackoff, true, action)

        private fun <T> run(name: String, maxAttempts: Int, initialBackoff: Duration, readOnly: Boolean,
                            action: () -> T): T {
            var backoff = initialBackoff
            var last: RuntimeException? = null
            for (attempt in 1..maxAttempts) {
                try {
                    return action()
                } catch (e: RuntimeException) {
                    if (e !is ResourceAccessException && e !is HttpServerErrorException &&
                        !(readOnly && bodyReadInterrupted(e))) {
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
            throw ExternalUnavailable(if (last is HttpServerErrorException) "HTTP_5XX" else "TIMEOUT", last)
        }

        /**
         * 응답 본문 읽기 중 끊김: 상태 코드 오류(RestClientResponseException — 4xx · 5xx)가 아닌 RestClientException 이고
         * 원인 사슬에 I/O 예외가 있다(stream 닫힘 · 잘린 chunk, 또는 본문이 중간에 끝나 Jackson 이 낸 JsonEOFException).
         * 본문이 다 왔는데 JSON 문법이 틀린 경우(그 밖의 Jackson JsonProcessingException)는 다시 해도 같으므로 넣지 않는다.
         */
        @JvmStatic
        fun bodyReadInterrupted(e: RuntimeException): Boolean {
            if (e !is RestClientException || e is RestClientResponseException) {
                return false
            }
            var c: Throwable? = e.cause
            val seen = HashSet<Throwable>()
            while (c != null && seen.add(c)) {
                if (c is IOException && !isJsonSyntax(c)) {
                    return true
                }
                c = c.cause
            }
            return false
        }

        /**
         * Jackson 문법 오류(JsonProcessingException 계열, 본문 끝남 JsonEOFException 제외) — fac 의 Jackson 의존을 늘리지 않으려고
         * 클래스 이름으로 본다. 원인에 I/O 가 더 있으면 그 I/O 를 사슬에서 다시 본다.
         */
        private fun isJsonSyntax(c: IOException): Boolean {
            var k: Class<*>? = c.javaClass
            while (k != null) {
                when (k.name) {
                    "com.fasterxml.jackson.core.io.JsonEOFException" -> return false
                    "com.fasterxml.jackson.core.JsonProcessingException" -> return true
                }
                k = k.superclass
            }
            return false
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
