package com.atomeng.erp.qar

import com.atomeng.erp.qar.adapter.out.ai.VllmAtomAiCoreClient
import com.atomeng.erp.qar.application.port.AtomAiCorePort
import com.fasterxml.jackson.databind.ObjectMapper
import com.github.tomakehurst.wiremock.WireMockServer
import com.github.tomakehurst.wiremock.client.WireMock
import com.github.tomakehurst.wiremock.client.WireMock.aResponse
import com.github.tomakehurst.wiremock.client.WireMock.equalTo
import com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath
import com.github.tomakehurst.wiremock.client.WireMock.post
import com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor
import com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo
import com.github.tomakehurst.wiremock.core.WireMockConfiguration
import java.time.Duration
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/**
 * Atom AI Core(vLLM, OpenAI 호환) 어댑터 매핑 — 실제 vLLM 은 호출하지 않고 WireMock 대역만 쓴다(합성 응답).
 */
internal class VllmAtomAiCoreClientTest {

    @Test
    @DisplayName("요청: /v1/chat/completions · temperature 0.1 · response_format json_schema(guided JSON) / 응답 content JSON → 지적 · 인용")
    fun mapsRequestAndResponse() {
        val block = UUID.randomUUID()
        val content = ObjectMapper().writeValueAsString(mapOf("findings" to listOf(mapOf(
            "category" to "NUM_MISMATCH", "severity" to "MAJOR", "statement" to "본문 3개소 vs 물량표 2개소",
            "citations" to listOf(mapOf("kind" to "report", "blockId" to block.toString(), "quote" to "3개소"),
                mapOf("kind" to "data", "ref" to "quantityTable[0].count", "value" to 2))))))
        VLLM.stubFor(post(urlEqualTo("/v1/chat/completions")).willReturn(aResponse().withHeader("Content-Type",
            "application/json").withBody(ObjectMapper().writeValueAsString(mapOf("model" to
            "gemma-synthetic", "choices" to listOf(mapOf("message" to mapOf("role" to "assistant",
            "content" to content))))))))
        val client = VllmAtomAiCoreClient(VLLM.baseUrl(), "atom-qar-review", Duration.ofSeconds(5))
        val r = client.review(request(block))
        assertThat(r.model).isEqualTo("gemma-synthetic")
        assertThat(r.findings).hasSize(1)
        assertThat(r.findings!![0].citations).hasSize(2)
        assertThat(r.findings[0].citations!![0].blockId).isEqualTo(block)
        assertThat(r.findings[0].citations!![1].value.toString()).isEqualTo("2")
        VLLM.verify(postRequestedFor(urlEqualTo("/v1/chat/completions"))
            .withRequestBody(matchingJsonPath("$.model", equalTo("atom-qar-review")))
            .withRequestBody(matchingJsonPath("$.temperature", equalTo("0.1")))
            .withRequestBody(matchingJsonPath("$.response_format.type", equalTo("json_schema")))
            .withRequestBody(matchingJsonPath("$.messages[1].content", WireMock.containing(block.toString()))))
    }

    @Test
    @DisplayName("장애: 5xx → AiUnavailableException, 응답 지연 → AiTimeoutException(AI 단계 스킵 경로)")
    fun failures() {
        val block = UUID.randomUUID()
        val down = WireMockServer(WireMockConfiguration.options().dynamicPort())
        down.start()
        try {
            down.stubFor(post(urlEqualTo("/v1/chat/completions")).willReturn(aResponse().withStatus(503)))
            assertThatThrownBy {
                VllmAtomAiCoreClient(down.baseUrl(), "m", Duration.ofSeconds(5)).review(request(block))
            }.isInstanceOf(AtomAiCorePort.AiUnavailableException::class.java)
            down.resetAll()
            down.stubFor(post(urlEqualTo("/v1/chat/completions")).willReturn(aResponse()
                .withHeader("Content-Type", "application/json").withFixedDelay(1500).withBody("{}")))
            assertThatThrownBy {
                VllmAtomAiCoreClient(down.baseUrl(), "m", Duration.ofMillis(300)).review(request(block))
            }.isInstanceOf(AtomAiCorePort.AiTimeoutException::class.java)
        } finally {
            down.stop()
        }
    }

    companion object {
        @JvmField
        val VLLM: WireMockServer = WireMockServer(WireMockConfiguration.options().dynamicPort())

        @JvmStatic
        @BeforeAll
        fun start() {
            VLLM.start()
        }

        @JvmStatic
        @AfterAll
        fun stop() {
            VLLM.stop()
        }

        @JvmStatic
        fun request(block: UUID): AtomAiCorePort.Request =
            AtomAiCorePort.Request(UUID.randomUUID(), "RT_PRC", "ko", listOf(AtomAiCorePort.SectionIn(
                "ch7.opinion", listOf(AtomAiCorePort.BlockIn(block, "1F 기둥 균열이 3개소 확인되었다.")))),
                ObjectMapper().readTree("{\"quantityTable\":[{\"count\":2}]}"), listOf("NUM_MISMATCH"))
    }
}
