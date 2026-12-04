package com.atomeng.erp.aip

import com.atomeng.erp.aip.adapter.out.persistence.AipJdbc
import com.atomeng.erp.aip.adapter.out.worker.HttpAipWorkerClient
import com.atomeng.erp.aip.adapter.out.worker.WorkerRequestSigner
import com.atomeng.erp.aip.api.AipJobApi
import com.atomeng.erp.aip.api.AipServiceCode
import com.atomeng.erp.aip.application.AipProperties
import com.atomeng.erp.aip.application.JobExecutor
import com.atomeng.erp.aip.application.ModelRegistryService
import com.atomeng.erp.aip.application.port.AipWorkerPort
import com.atomeng.erp.aip.application.port.JobImageLoader
import com.fasterxml.jackson.databind.JsonNode
import com.github.tomakehurst.wiremock.WireMockServer
import com.github.tomakehurst.wiremock.client.WireMock.aResponse
import com.github.tomakehurst.wiremock.client.WireMock.post
import com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo
import com.github.tomakehurst.wiremock.core.WireMockConfiguration
import java.nio.charset.StandardCharsets
import java.time.Clock
import java.time.Duration
import java.util.Base64
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/**
 * Java 클라이언트 ↔ Python 워커 계약 시험(WireMock) — 기록된 OpenAPI(contract/openapi.json)로
 * ① JobExecutor + HttpAipWorkerClient 가 보내는 요청 본문 전부 ② 대역이 돌려주는 응답 예시를 JSON Schema 로 검증한다.
 * 워커 요청 모델은 extra="forbid"(additionalProperties false) — 계약에 없는 필드를 보내면 여기서 실패한다.
 * 실제 워커를 띄우는 같은 검사는 [AipWorkerLiveContractTest](가능할 때만).
 */
class AipWorkerContractTest {

    @BeforeEach
    fun stubs() {
        WM.resetAll()
        SAMPLES.forEach { (path, body) ->
            WM.stubFor(post(urlEqualTo(path)).willReturn(aResponse().withStatus(200)
                .withHeader("Content-Type", "application/json").withBody(body)))
        }
    }

    @Test
    @DisplayName("계약: 응답 예시 6종이 기록된 OpenAPI 응답 스키마를 만족(대역이 실제 계약과 어긋나면 실패)")
    fun samplesMatchResponseSchemas() {
        for ((key, value) in SAMPLES) {
            val errs = contract.validateResponse(key, "post", "200", json(value))
            assertThat(errs).`as`(key).isEmpty()
        }
        assertThat(contract.validateResponse(AipWorkerPort.HEALTH, "get", "200",
            json("{\"status\":\"UP\",\"version\":\"0.1.0\",\"vllmReachable\":false,\"models\":[]}"))).isEmpty()
        // 음성: 필수 필드 누락 응답은 스키마 위반
        assertThat(contract.validateResponse(AipWorkerPort.CRACK_SCORE, "post", "200", json("{\"jobId\":\"j\"}"))).isNotEmpty()
    }

    @Test
    @DisplayName("계약: Java 가 보내는 요청(CRACK_DETECT 체인 · 측정 · 초안 · 검토 · 검색)이 전부 OpenAPI 요청 스키마를 만족")
    fun javaRequestsMatchRequestSchemas() {
        val ex = executor(WM.baseUrl())
        val job = UUID.randomUUID()
        val det = ex.execute(AipServiceCode.CRACK_DETECT, job, json(
            """
            {"chain":["CRACK_MEASURE"],"minConfidence":0.35,"context":{"member":"기둥 C3"},
             "scale":{"source":"ARUCO","markerSizeMm":50,"dictionary":"DICT_4X4_50"},"boundariesMm":[0.1,0.2,0.3]}
            """.trimIndent()),
            route("crack"), Duration.ofSeconds(5), UUID.randomUUID())
        val detOut: JsonNode = det.output!!
        assertThat(detOut.path("detected").asBoolean()).isTrue()
        assertThat(detOut.path("measure").path("components").get(0).path("widthMaxMm").asDouble()).isEqualTo(0.3)
        assertThat(det.adapter).isEqualTo("crack")
        // 보안 검토 AIP-03: 클라이언트 imageB64 · 계약 밖 필드(attachmentId 등)는 워커로 가지 않고, 이미지는 서버 원본
        ex.execute(AipServiceCode.CRACK_MEASURE, job, json("{\"imageB64\":\"Zm9yZ2Vk\",\"attachmentId\":\"x\"," +
            "\"scale\":{\"source\":\"MANUAL\",\"mmPerPx\":0.05,\"mmPerPxUncert\":0.0005}}"), null,
            Duration.ofSeconds(5), UUID.randomUUID())
        val draft = ex.execute(AipServiceCode.REPORT_DRAFT, job,
            json("{\"facts\":{\"crack.count\":4,\"crack.max_width_mm\":0.3},\"query\":\"슬래브 균열 소견\"}"),
            route("gemma-4-12b-it"), Duration.ofSeconds(5), null)
        assertThat(draft.retrievedChunkIds).containsExactly("c1")
        ex.execute(AipServiceCode.REPORT_REVIEW, job, json(
            """
            {"roundId":"r1","reportType":"RT_PRC","locale":"ko","sections":[{"key":"ch7.opinion","blocks":[
             {"id":"b1","text":"상태평가 결과는 C"}]}],"facts":{"grade":"C"},"checks":[]}
            """.trimIndent()), route("gemma-4-12b-it"),
            Duration.ofSeconds(5), null)
        ex.execute(AipServiceCode.KB_SEARCH, job, json("{\"query\":\"백태 균열\",\"scopes\":[\"INTERNAL\"],\"k\":8}"), null,
            Duration.ofSeconds(5), null)
        var checked = 0
        for (ev in WM.allServeEvents) {
            val path = ev.request.url
            val errs = contract.validateRequest(path, json(ev.request.bodyAsString))
            assertThat(errs).`as`("요청 계약 위반 " + path + " " + ev.request.bodyAsString).isEmpty()
            // AIP-06: 모든 요청에 서명 헤더 3종, 서명 = HMAC(공유 비밀, ts · nonce · POST · path · sha256(body))
            val ts = ev.request.getHeader(WorkerRequestSigner.TIMESTAMP)
            val nonce = ev.request.getHeader(WorkerRequestSigner.NONCE)
            assertThat(ev.request.getHeader(WorkerRequestSigner.SIGNATURE)).isEqualTo("v1=" +
                WorkerRequestSigner.signature(SECRET, ts, nonce, "POST", path, ev.request.body))
            // AIP-03: 이미지 본문은 언제나 서버 원본(클라이언트가 보낸 값이 아님)
            val sent = json(ev.request.bodyAsString)
            if (sent.has("imageB64")) {
                assertThat(sent.get("imageB64").asText()).isEqualTo(Base64.getEncoder().encodeToString(PNG))
            }
            checked++
        }
        assertThat(checked).isEqualTo(7)   // score · findings · measure(체인) + measure · draft · review · search
    }

    @Test
    @DisplayName("오류 매핑: 503 problem → UNAVAILABLE(코드 포함), 지연 > 마감 → TIMEOUT, 연결 거부 → UNAVAILABLE, 사외 주소 거부(BR-AIP-011)")
    fun errorMapping() {
        WM.stubFor(post(urlEqualTo(AipWorkerPort.CRACK_SCORE)).willReturn(aResponse().withStatus(503)
            .withHeader("Content-Type", "application/json")
            .withBody("{\"code\":\"AIP-503-001\",\"title\":\"vLLM 응답 없음\",\"detail\":\"connection refused\"}")))
        assertThat(contract.validateResponse(AipWorkerPort.CRACK_SCORE, "post", "503",
            json("{\"code\":\"AIP-503-001\",\"title\":\"vLLM 응답 없음\",\"detail\":\"x\"}"))).isEmpty()
        val ex = executor(WM.baseUrl())
        assertThatThrownBy {
            ex.execute(AipServiceCode.CRACK_DETECT, UUID.randomUUID(), json("{}"),
                route("crack"), Duration.ofSeconds(5), UUID.randomUUID())
        }.isInstanceOf(AipJobApi.AipUnavailableException::class.java)
            .hasMessageContaining("AIP-503-001")
        WM.stubFor(post(urlEqualTo(AipWorkerPort.KB_SEARCH)).willReturn(aResponse().withStatus(200).withFixedDelay(1500)
            .withHeader("Content-Type", "application/json").withBody(SAMPLES[AipWorkerPort.KB_SEARCH])))
        assertThatThrownBy {
            ex.execute(AipServiceCode.KB_SEARCH, UUID.randomUUID(), json("{\"query\":\"q\"}"), null,
                Duration.ofMillis(300), null)
        }.isInstanceOf(AipJobApi.AipTimeoutException::class.java)
        val dead = executor("http://127.0.0.1:1")
        assertThatThrownBy {
            dead.execute(AipServiceCode.KB_SEARCH, UUID.randomUUID(), json("{\"query\":\"q\"}"), null,
                Duration.ofSeconds(2), null)
        }.isInstanceOf(AipJobApi.AipUnavailableException::class.java)
        assertThatThrownBy { client("https://api.example.com") }.isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("BR-AIP-011")
    }

    @Test
    @DisplayName("보안 검토 AIP-06: 워커 주소는 루프백 또는 allowed-hosts 에 적은 호스트만(사설망 대역 전체 허용 안 함), 공유 비밀 32바이트 미만 거부")
    fun workerAddressAndSecret() {
        for (bad in listOf("http://10.0.0.5:8090", "http://192.168.1.20:8090", "http://172.16.0.3:8090",
            "http://127.0.0.1.evil.example:8090", "http://user@127.0.0.1:8090", "ftp://127.0.0.1:8090")) {
            assertThatThrownBy { client(bad) }.`as`(bad).isInstanceOf(IllegalArgumentException::class.java)
        }
        assertThat(client("http://127.0.0.1:8090")).isNotNull()
        assertThat(client("http://localhost:8090")).isNotNull()
        assertThat(HttpAipWorkerClient("http://10.0.0.5:8090", Duration.ofSeconds(1), AipJdbc.MAPPER, SECRET,
            listOf("10.0.0.5"), Clock.systemUTC())).isNotNull()
        assertThatThrownBy {
            HttpAipWorkerClient("http://127.0.0.1:8090", Duration.ofSeconds(1), AipJdbc.MAPPER,
                "short".toByteArray(StandardCharsets.UTF_8), listOf(), Clock.systemUTC())
        }.isInstanceOf(IllegalArgumentException::class.java).hasMessageContaining("32")
        assertThatThrownBy {
            HttpAipWorkerClient("http://127.0.0.1:8090", Duration.ofSeconds(1), AipJdbc.MAPPER,
                null, listOf(), Clock.systemUTC())
        }.isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    @DisplayName("미지원 서비스(STT · 드론 · 위험요소)는 워커를 부르지 않고 422 AIP-422-002")
    fun unsupportedService() {
        val ex = executor(WM.baseUrl())
        assertThatThrownBy {
            ex.execute(AipServiceCode.STT, UUID.randomUUID(), json("{}"), null, Duration.ofSeconds(1), null)
        }
            .hasMessageContaining("미지원")
        assertThat(WM.allServeEvents).isEmpty()
    }

    companion object {
        @JvmField
        val WM = WireMockServer(WireMockConfiguration.options().dynamicPort())
        internal lateinit var contract: OpenApiContract

        @JvmField
        val PROV: String =
            """
            {"task":"p_word","model":"crack","served_model":"crack","base_model":"gemma-4-12b-it","lora":"crack",
             "base_artifact":"gemma-4-12B-it-AWQ-INT4","lora_artifact":"adapter","prompt_hash":"%s","input_hash":"%s",
             "schema_name":null,"schema_hash":null,"labels":["crack","normal"],"client":"atomeng_common.vlm/0.1.1"}
            """.trimIndent().format("a".repeat(64), "b".repeat(64))

        @JvmField
        val SAMPLES: Map<String, String> = mapOf(
            AipWorkerPort.CRACK_SCORE to
                """
                {"jobId":"j","pCrack":0.97,"logprobPos":-0.03,"logprobNeg":-3.5,"labels":["crack","normal"],
                 "provenance":%s,"latencyMs":120}
                """.trimIndent().format(PROV),
            AipWorkerPort.FINDINGS to
                """
                {"jobId":"j","finding":{"defectType":"CRACK","crackPattern":"HORIZONTAL","confidence":0.8,
                 "description":"벽체 중앙 수평 균열"},"valid":true,"rawText":"{}","provenance":null,"latencyMs":300}
                """.trimIndent(),
            AipWorkerPort.CRACK_MEASURE to
                """
                {"jobId":"j","image":{"width":2500,"height":1500,"mmPerPx":0.04284914,"mmPerPxUncert":0.0000259657,
                 "scaleSource":"ARUCO","scaleReprojErrPx":0.0,"markers":[{"id":0,"cornersPx":[[120,150],[1286,150],
                 [1286,1316],[120,1316]]}]},"components":[{"bbox":[747,1547,754,2447],"areaPx":6300,
                 "skeletonLengthPx":895.414214,"widthMaxPx":7.0,"widthMaxMm":0.3,"widthMeanMm":0.3,"widthP95Mm":0.3,
                 "widthUncertMm":0.043,"lengthM":0.038,"flags":["NEAR_GRADE_BOUNDARY_0_3MM"]}],
                 "timings":{"scaleMs":10,"measureMs":20}}
                """.trimIndent(),
            AipWorkerPort.KB_SEARCH to
                """
                {"query":"백태 균열","keywords":["백태","균열"],"mode":"KEYWORD_ONLY","hits":[{"chunkId":"c1",
                 "documentId":"d1","kind":"GUIDELINE","headingPath":"합성지침","score":0.5,"matchedKeywords":["백태"],
                 "content":"백태가 함께 나타난 균열"}]}
                """.trimIndent(),
            AipWorkerPort.REPORT_DRAFT to
                """
                {"jobId":"j","status":"OK","draft":{"findings":[]},"errors":[],"retrievedChunkIds":["c1"],
                 "keywords":["균열"],"attempts":1}
                """.trimIndent(),
            AipWorkerPort.REPORT_REVIEW to
                """
                {"jobId":"j","model":"gemma-4-12b-it","findings":[{"category":"NUM_MISMATCH","severity":"MAJOR",
                 "statement":"s","citations":[{"kind":"report","blockId":"b","quote":"q"}]}],"latencyMs":5}
                """.trimIndent(),
        )

        /** 합성 공유 비밀(시험 전용, 32바이트 이상) */
        @JvmField
        val SECRET: ByteArray = "synthetic-test-secret-0123456789abcdef".toByteArray(StandardCharsets.UTF_8)

        /** 서버가 첨부에서 읽은 원본이라고 가정하는 합성 1×1 PNG */
        @JvmField
        val PNG: ByteArray = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==")

        @BeforeAll
        @JvmStatic
        fun start() {
            WM.start()
            contract = OpenApiContract.load()
        }

        @AfterAll
        @JvmStatic
        fun stop() {
            WM.stop()
        }

        @JvmStatic
        fun client(base: String): HttpAipWorkerClient =
            HttpAipWorkerClient(base, Duration.ofSeconds(2), AipJdbc.MAPPER, SECRET, listOf(), Clock.systemUTC())

        @JvmStatic
        fun executor(base: String): JobExecutor =
            JobExecutor(client(base), AipProperties(null, null, null, null), JobImageLoader { PNG })

        @JvmStatic
        fun json(s: String): JsonNode = AipJdbc.MAPPER.readTree(s)

        @JvmStatic
        fun route(model: String): ModelRegistryService.Route =
            ModelRegistryService.Route("X", "production", UUID.randomUUID(), model, "1.0.0", null, null, null, null)
    }
}
