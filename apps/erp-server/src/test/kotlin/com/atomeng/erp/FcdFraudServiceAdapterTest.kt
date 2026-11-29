package com.atomeng.erp

import com.atomeng.erp.fcd.adapter.out.aip.HttpFraudServiceAdapter
import com.atomeng.erp.fcd.application.port.FraudServicePort.TxnRef
import com.github.tomakehurst.wiremock.WireMockServer
import com.github.tomakehurst.wiremock.client.WireMock.aResponse
import com.github.tomakehurst.wiremock.client.WireMock.post
import com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo
import com.github.tomakehurst.wiremock.core.WireMockConfiguration
import java.time.Duration
import java.time.LocalDateTime
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/**
 * L2/L3 Python 서비스 포트 HTTP 어댑터 — WireMock 대역(합성 응답). TC-FCD-023: L3 서버 지연 → 타임아웃 → l3_status=TIMEOUT
 * (L1+L2 잠정 점수로 진행), 맥락 응답은 ctx 네임스페이스로 전달.
 */
class FcdFraudServiceAdapterTest {

    lateinit var server: WireMockServer

    @BeforeEach
    fun start() {
        server = WireMockServer(WireMockConfiguration.options().dynamicPort())
        server.start()
    }

    @AfterEach
    fun stop() {
        server.stop()
    }

    @Test
    @DisplayName("TC-FCD-023: /v1/fraud/score 2초 지연 · 타임아웃 300ms → TIMEOUT(예외 없이), /v1/fraud/context → ctx 맵 · L3 정상 응답 → OK")
    fun timeoutAndContext() {
        val t = UUID.randomUUID()
        server.stubFor(
            post(urlEqualTo("/v1/fraud/context")).willReturn(
                aResponse().withHeader(
                    "Content-Type",
                    "application/json",
                ).withBody("{\"context\":{\"" + t + "\":{\"on_leave\":true,\"leave_kind\":\"FULL\"}}}"),
            ),
        )
        server.stubFor(
            post(urlEqualTo("/v1/fraud/score")).willReturn(
                aResponse().withFixedDelay(2000)
                    .withHeader("Content-Type", "application/json").withBody("{\"results\":{}}"),
            ),
        )
        val adapter = HttpFraudServiceAdapter(server.baseUrl(), Duration.ofMillis(300))
        val ref = TxnRef(t, UUID.randomUUID(), UUID.randomUUID(), LocalDateTime.of(2026, 5, 5, 12, 0), "(예시)A", null, 9000.0)
        assertThat(adapter.context(java.util.List.of(ref))[t]).containsEntry("on_leave", true)
        val t0 = System.nanoTime()
        val l3 = adapter.anomaly(java.util.List.of(ref), java.util.Map.of(t, java.util.Map.of<String, Any>("amount", 9000.0)))
        assertThat(Duration.ofNanos(System.nanoTime() - t0)).isLessThan(Duration.ofMillis(1500))
        // Java `map.get(t).x()` — getValue 는 Java Map(지금) · Kotlin Map(전환 뒤) 모두에서 non-null 값을 준다
        assertThat(l3.getValue(t).status).isEqualTo("TIMEOUT")
        assertThat(l3.getValue(t).l3).isEmpty()

        server.stubFor(
            post(urlEqualTo("/v1/fraud/score")).willReturn(
                aResponse().withHeader(
                    "Content-Type",
                    "application/json",
                ).withBody(
                    "{\"model_version\":\"fcd-l3-2026.10\",\"results\":{\"" + t +
                        "\":{\"s3\":0.97,\"top_text\":\"합성\"}}}",
                ),
            ),
        )
        val ok = HttpFraudServiceAdapter(server.baseUrl(), Duration.ofMillis(800)).anomaly(java.util.List.of(ref), java.util.Map.of())
        assertThat(ok.getValue(t).status).isEqualTo("OK")
        assertThat(ok.getValue(t).modelVersion).isEqualTo("fcd-l3-2026.10")
        assertThat(ok.getValue(t).l3).containsEntry("s3", 0.97)
    }
}
