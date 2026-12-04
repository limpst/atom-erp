package com.atomeng.erp.fac.adapter.out.external

import com.atomeng.erp.fac.application.port.RegisterPorts.ExternalUnavailable
import com.atomeng.erp.fac.domain.register.RegisterModels.Pnu
import com.fasterxml.jackson.core.JsonParseException
import com.fasterxml.jackson.core.io.JsonEOFException
import com.fasterxml.jackson.databind.JsonNode
import com.github.tomakehurst.wiremock.WireMockServer
import com.github.tomakehurst.wiremock.client.WireMock.aResponse
import com.github.tomakehurst.wiremock.client.WireMock.equalTo
import com.github.tomakehurst.wiremock.client.WireMock.get
import com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor
import com.github.tomakehurst.wiremock.client.WireMock.okJson
import com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo
import com.github.tomakehurst.wiremock.core.WireMockConfiguration
import com.github.tomakehurst.wiremock.http.Fault
import com.github.tomakehurst.wiremock.stubbing.Scenario
import java.io.IOException
import java.math.BigDecimal
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicInteger
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.assertj.core.api.Assertions.catchThrowable
import org.assertj.core.api.ThrowingConsumer
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpInputMessage
import org.springframework.http.HttpStatus
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.web.client.HttpClientErrorException
import org.springframework.web.client.RestClientException

/**
 * 02-IMPL Step 3 ACL — WireMock 대역(합성 응답). ⚠️ 응답 스키마는 공공데이터포털·도로명주소 명세 최신본 확인 필요.
 */
internal class RegisterAclWireMockTest {

    @BeforeEach
    fun reset() {
        wm.resetAll()
    }

    fun stubAll(p: Pnu, titlesItems: String, total: Int) {
        wm.stubFor(get(urlPathEqualTo("/hub/getBrRecapTitleInfo")).withQueryParam("bun", equalTo(p.bun()))
            .willReturn(okJson(hub("{\"item\":{\"bldNm\":\"합성타워 단지\"}}", 1))))
        wm.stubFor(get(urlPathEqualTo("/hub/getBrTitleInfo")).withQueryParam("bun", equalTo(p.bun()))
            .willReturn(okJson(hub(titlesItems, total))))
        wm.stubFor(get(urlPathEqualTo("/hub/getBrFlrOulnInfo")).withQueryParam("bun", equalTo(p.bun()))
            .willReturn(okJson(hub("{\"item\":[{\"flrNo\":\"1\"},{\"flrNo\":\"2\"}]}", 2))))
    }

    @Test
    @DisplayName("Step3: 결과 1건이면 item 이 객체 — 표제부 번역(용도·구조·연면적·층수·사용승인일·스냅샷)")
    fun singleItemObject() {
        val p = pnu()
        stubAll(p, "{\"item\":$TITLE_A}", 1)
        val r = client(3, 1000, "k").lookup(p)
        assertThat(r.available).isTrue()
        assertThat(r.siteName).isEqualTo("합성타워 단지")
        assertThat(r.floorOutlineCount).isEqualTo(2)
        assertThat(r.titles).singleElement().satisfies(ThrowingConsumer { t ->
            assertThat(t.dongName).isEqualTo("A동")
            assertThat(t.structureNm).isEqualTo("철근콘크리트구조")
            assertThat(t.grossFloorArea).isEqualByComparingTo(BigDecimal("31250.55"))
            assertThat(t.floorsAbove).isEqualTo(20.toShort())
            assertThat(t.floorsBelow).isEqualTo(4.toShort())
            assertThat(t.approvalDate).isEqualTo(LocalDate.of(1998, 3, 15))
            assertThat(t.snapshotJson).contains("mgmBldrgstPk")
        })
        // PNU → 쿼리 파라미터 분해 (⚠️ 명세 확인 필요)
        wm.verify(getRequestedFor(urlPathEqualTo("/hub/getBrTitleInfo"))
            .withQueryParam("sigunguCd", equalTo("11560")).withQueryParam("bjdongCd", equalTo("11000"))
            .withQueryParam("platGbCd", equalTo("0")).withQueryParam("ji", equalTo("0000"))
            .withQueryParam("_type", equalTo("json")))
    }

    @Test
    @DisplayName("Step3: 배열 2건(사용승인일 공란 → null), 0건(items 빈 문자열)")
    fun arrayAndEmpty() {
        val p = pnu()
        stubAll(p, "{\"item\":[$TITLE_A,$TITLE_B]}", 2)
        val r = client(3, 1000, "k").lookup(p)
        assertThat(r.titles).hasSize(2)
        assertThat(r.titles[1].approvalDate).isNull()
        assertThat(r.pick(null, "B동")).get().extracting("mgmBldrgstPk").isEqualTo("11560-900002")
        assertThat(r.pick(null, null)).isEmpty() // 다동은 선택 필요

        val empty = pnu()
        stubAll(empty, "\"\"", 0)
        assertThat(client(3, 1000, "k").lookup(empty).titles).isEmpty()
    }

    @Test
    @DisplayName("TC-FAC-002(ACL): 타임아웃 → 재시도 3회 후 unavailable(TIMEOUT) — 예외 없이 수기 모드로")
    fun timeoutRetriesThenUnavailable() {
        val p = pnu()
        wm.stubFor(get(urlPathEqualTo("/hub/getBrRecapTitleInfo"))
            .willReturn(okJson(hub("\"\"", 0)).withFixedDelay(800)))
        val r = client(3, 1000, "k", TIMEOUT_PROBE_READ_TIMEOUT).lookup(p)
        assertThat(r.available).isFalse()
        assertThat(r.failureReason).isEqualTo("TIMEOUT")
        wm.verify(3, getRequestedFor(urlPathEqualTo("/hub/getBrRecapTitleInfo")))
    }

    @Test
    @DisplayName("Step3: 5xx 2회 후 성공 → 재시도로 회복")
    fun serverErrorThenRecover() {
        val p = pnu()
        stubAll(p, "{\"item\":$TITLE_A}", 1)
        wm.stubFor(get(urlPathEqualTo("/hub/getBrRecapTitleInfo")).inScenario("flaky")
            .whenScenarioStateIs(Scenario.STARTED).willReturn(aResponse().withStatus(503))
            .willSetStateTo("second"))
        wm.stubFor(get(urlPathEqualTo("/hub/getBrRecapTitleInfo")).inScenario("flaky")
            .whenScenarioStateIs("second").willReturn(aResponse().withStatus(502)).willSetStateTo("ok"))
        wm.stubFor(get(urlPathEqualTo("/hub/getBrRecapTitleInfo")).inScenario("flaky")
            .whenScenarioStateIs("ok").willReturn(okJson(hub("\"\"", 0))))
        val r = client(3, 1000, "k").lookup(p)
        assertThat(r.available).isTrue()
        wm.verify(3, getRequestedFor(urlPathEqualTo("/hub/getBrRecapTitleInfo")))
    }

    @Test
    @DisplayName("묶음 W: 응답 본문 읽기 중 끊김(MALFORMED_RESPONSE_CHUNK) → 읽기 전용 GET 은 같은 정책으로 재시도해 회복")
    fun bodyInterruptedThenRecover() {
        val p = pnu()
        stubAll(p, "{\"item\":$TITLE_A}", 1)
        wm.stubFor(get(urlPathEqualTo("/hub/getBrTitleInfo")).inScenario("cut")
            .whenScenarioStateIs(Scenario.STARTED).willReturn(aResponse().withFault(Fault.MALFORMED_RESPONSE_CHUNK))
            .willSetStateTo("second"))
        wm.stubFor(get(urlPathEqualTo("/hub/getBrTitleInfo")).inScenario("cut")
            .whenScenarioStateIs("second").willReturn(okJson(hub("{\"item\":$TITLE_A}", 1))))
        val r = client(3, 1000, "k").lookup(p)
        assertThat(r.available).isTrue()
        assertThat(r.titles).singleElement().extracting("dongName").isEqualTo("A동")
        wm.verify(2, getRequestedFor(urlPathEqualTo("/hub/getBrTitleInfo")))
    }

    @Test
    @DisplayName("묶음 W: 본문 끊김이 계속되면 maxAttempts 회 뒤 unavailable(TIMEOUT) — 예외 없이 수기 모드, 도로명주소도 같은 정책")
    fun bodyInterruptedEveryTime() {
        val p = pnu()
        wm.stubFor(get(urlPathEqualTo("/hub/getBrRecapTitleInfo"))
            .willReturn(aResponse().withStatus(200).withFault(Fault.MALFORMED_RESPONSE_CHUNK)))
        val r = client(3, 1000, "k").lookup(p)
        assertThat(r.available).isFalse()
        assertThat(r.failureReason).isEqualTo("TIMEOUT")
        wm.verify(3, getRequestedFor(urlPathEqualTo("/hub/getBrRecapTitleInfo")))

        wm.stubFor(get(urlPathEqualTo("/juso/addrLinkApi.do"))
            .willReturn(aResponse().withStatus(200).withFault(Fault.MALFORMED_RESPONSE_CHUNK)))
        val juso = JusoClient(FacExternalConfig.restClient(wm.baseUrl() + "/juso", Duration.ofSeconds(1),
            STABLE_READ_TIMEOUT), FacExternalProperties.Juso(wm.baseUrl() + "/juso", "k", null, null))
        assertThatThrownBy { juso.normalize("합성로 9") }.isInstanceOfSatisfying(ExternalUnavailable::class.java) { e ->
            assertThat(e.reason()).isEqualTo("TIMEOUT")
        }
        wm.verify(2, getRequestedFor(urlPathEqualTo("/juso/addrLinkApi.do")))
    }

    @Test
    @DisplayName("묶음 W: 쓰기용 Retry.call 은 본문 끊김을 다시 하지 않는다(1회) · 판정 — I/O 끊김 · 본문 끝남만, 문법 오류 · 4xx 는 아님")
    fun writeCallDoesNotRetryBodyInterruption() {
        wm.stubFor(get(urlPathEqualTo("/hub/write-probe"))
            .willReturn(aResponse().withStatus(200).withFault(Fault.MALFORMED_RESPONSE_CHUNK)))
        val http = FacExternalConfig.restClient(wm.baseUrl() + "/hub", Duration.ofSeconds(1), STABLE_READ_TIMEOUT)
        val err = catchThrowable {
            Retry.call("write-probe", 3, Duration.ofMillis(10)) {
                http.get().uri("/write-probe").retrieve().body(JsonNode::class.java)
            }
        }
        assertThat(err).isInstanceOf(RestClientException::class.java).isNotInstanceOf(ExternalUnavailable::class.java)
        assertThat(Retry.bodyReadInterrupted(err as RuntimeException)).`as`(err.toString()).isTrue()
        wm.verify(1, getRequestedFor(urlPathEqualTo("/hub/write-probe")))

        assertThat(Retry.bodyReadInterrupted(RestClientException("x", IOException("closed")))).isTrue()
        assertThat(Retry.bodyReadInterrupted(RestClientException("x",
            HttpMessageNotReadableException("cut", JsonEOFException(null, null, "eof"), EMPTY_INPUT)))).isTrue()
        assertThat(Retry.bodyReadInterrupted(RestClientException("x",
            HttpMessageNotReadableException("bad", JsonParseException(null, "bad json"), EMPTY_INPUT)))).isFalse()
        assertThat(Retry.bodyReadInterrupted(RestClientException("x"))).isFalse()
        assertThat(Retry.bodyReadInterrupted(HttpClientErrorException.create(HttpStatus.BAD_REQUEST, "bad",
            HttpHeaders(), ByteArray(0), null))).isFalse()
        assertThat(Retry.bodyReadInterrupted(IllegalStateException(IOException("closed")))).isFalse()
    }

    @Test
    @DisplayName("Step3: 같은 PNU 2회 조회 → 외부 호출 1회(24h 캐시)")
    fun cacheHit() {
        val p = pnu()
        stubAll(p, "{\"item\":$TITLE_A}", 1)
        val c = client(3, 1000, "k")
        c.lookup(p)
        c.lookup(p)
        wm.verify(1, getRequestedFor(urlPathEqualTo("/hub/getBrTitleInfo")))
    }

    @Test
    @DisplayName("Step3: 일일 쿼터 초과 → QUOTA_EXCEEDED, 결과코드 오류 → API_ERROR_xx, 키 미설정 → NOT_CONFIGURED")
    fun quotaErrorsAndNotConfigured() {
        val c = client(3, 3, "k") // 조회 1회 = 3호출
        val p1 = pnu()
        stubAll(p1, "{\"item\":$TITLE_A}", 1)
        assertThat(c.lookup(p1).available).isTrue()
        assertThat(c.lookup(pnu()).failureReason).isEqualTo("QUOTA_EXCEEDED")

        val p2 = pnu()
        wm.stubFor(get(urlPathEqualTo("/hub/getBrRecapTitleInfo")).withQueryParam("bun", equalTo(p2.bun()))
            .willReturn(okJson("{\"response\":{\"header\":{\"resultCode\":\"30\",\"resultMsg\":\"KEY ERROR\"}}}")))
        assertThat(client(3, 1000, "k").lookup(p2).failureReason).isEqualTo("API_ERROR_30")
        assertThat(client(3, 1000, " ").lookup(pnu()).failureReason).isEqualTo("NOT_CONFIGURED")
    }

    @Test
    @DisplayName("Step3: 도로명주소 → PNU 조립(법정동 10 + 필지구분 1/2(산) + 본번 4 + 부번 4)")
    fun jusoPnu() {
        wm.stubFor(get(urlPathEqualTo("/juso/addrLinkApi.do")).withQueryParam("keyword", equalTo("합성로 7"))
            .willReturn(okJson("""
                {"results":{"common":{"errorCode":"0","totalCount":"1"},"juso":[{"roadAddr":"서울 합성구 합성로 7",
                 "jibunAddr":"서울 합성구 합성동 산 12-3","admCd":"1156011000","mtYn":"1","lnbrMnnm":"12",
                 "lnbrSlno":"3","bdNm":"합성빌딩"}]}}""".trimIndent())))
        wm.stubFor(get(urlPathEqualTo("/juso/addrLinkApi.do")).withQueryParam("keyword", equalTo("없는주소"))
            .willReturn(okJson("{\"results\":{\"common\":{\"errorCode\":\"0\",\"totalCount\":\"0\"},\"juso\":[]}}")))
        val juso = JusoClient(FacExternalConfig.restClient(wm.baseUrl() + "/juso", Duration.ofSeconds(1),
            STABLE_READ_TIMEOUT), FacExternalProperties.Juso(wm.baseUrl() + "/juso", "k", null, null))
        val a = juso.normalize("합성로 7").orElseThrow()
        assertThat(a.pnu!!.value).isEqualTo("1156011000" + "2" + "0012" + "0003")
        assertThat(a.pnu.platGbCd()).isEqualTo("1")
        assertThat(a.roadAddress).isEqualTo("서울 합성구 합성로 7")
        assertThat(juso.normalize("없는주소")).isEmpty()
    }

    companion object {
        lateinit var wm: WireMockServer
        @JvmField
        val BUN = AtomicInteger(1000)

        @JvmStatic
        @BeforeAll
        fun start() {
            wm = WireMockServer(WireMockConfiguration.options().dynamicPort())
            wm.start()
        }

        @JvmStatic
        @AfterAll
        fun stop() {
            wm.stop()
        }

        /**
         * 부하에 흔들리지 않는 읽기 timeout(묶음 U, 2026-12-03). 예전에는 모든 시험이 250ms 였다.
         *
         * 원인: Spring 6.2 JdkClientHttpRequestFactory 의 readTimeout 은 "요청 전송부터 본문을 다 읽을 때까지" 하나의 타이머다
         * (JdkClientHttpRequest.TimeoutHandler). 기계 부하(load 100+)로 응답이 250ms 를 넘기면 ① 헤더 전이면 HttpTimeoutException
         * → ResourceAccessException → 재시도 3회 뒤 TIMEOUT(unavailable), ② 헤더 뒤 본문을 읽는 중이면 타이머가 본문 stream 을
         * 닫아 `IOException: closed` → RestClientException(본문 변환 실패) — Retry 는 ResourceAccessException · 5xx 만 다시 하므로
         * 그대로 시험 밖으로 나왔다. 재현: 32 스레드 × 400회 + CPU 부하에서 250ms = closed 8 · TIMEOUT 32, 10s = 400 모두 성공.
         * 그래서 timeout 을 보는 시험([TIMEOUT_PROBE_READ_TIMEOUT])만 짧게 두고, 나머지는 길게 둔다. 운영 설정 · 클라이언트는 그대로.
         */
        val STABLE_READ_TIMEOUT: Duration = Duration.ofSeconds(10)

        /** 판정 시험용 빈 입력(HttpMessageNotReadableException 생성자 인자) */
        val EMPTY_INPUT: HttpInputMessage = object : HttpInputMessage {
            override fun getBody(): java.io.InputStream = java.io.ByteArrayInputStream(ByteArray(0))
            override fun getHeaders(): HttpHeaders = HttpHeaders()
        }

        /** 타임아웃 시험 전용: WireMock 지연 800ms 보다 확실히 짧다(부하가 높으면 더 일찍 끊길 뿐 결과는 같다) */
        val TIMEOUT_PROBE_READ_TIMEOUT: Duration = Duration.ofMillis(250)

        @JvmStatic
        fun client(maxAttempts: Int, quota: Int, key: String, readTimeout: Duration = STABLE_READ_TIMEOUT): BuildingRegisterClient {
            val props = FacExternalProperties.BuildingRegister(wm.baseUrl() + "/hub", key, Duration.ofSeconds(1),
                readTimeout, maxAttempts, Duration.ofMillis(10), quota, Duration.ofHours(24))
            return BuildingRegisterClient(FacExternalConfig.restClient(props.baseUrl(), props.connectTimeout(),
                props.readTimeout()), props, Clock.systemUTC())
        }

        @JvmStatic
        fun pnu(): Pnu = Pnu("1156011000" + "1" + "%04d".format(BUN.incrementAndGet()) + "0000")

        @JvmStatic
        fun hub(items: String, total: Int): String =
            """
            {"response":{"header":{"resultCode":"00","resultMsg":"NORMAL SERVICE."},
             "body":{"items":%s,"numOfRows":100,"pageNo":1,"totalCount":%d}}}""".trimIndent().format(items, total)

        val TITLE_A: String = """
            {"mgmBldrgstPk":"11560-900001","bldNm":"합성타워","dongNm":"A동","mainPurpsCd":"14000",
             "mainPurpsCdNm":"업무시설","strctCd":"21","strctCdNm":"철근콘크리트구조","totArea":"31250.55",
             "grndFlrCnt":"20","ugrndFlrCnt":"4","useAprDay":"19980315"}""".trimIndent()
        val TITLE_B: String = """
            {"mgmBldrgstPk":"11560-900002","bldNm":"합성타워","dongNm":"B동","mainPurpsCd":"14000",
             "mainPurpsCdNm":"업무시설","strctCd":"22","strctCdNm":"철골철근콘크리트구조","totArea":"8000",
             "grndFlrCnt":"8","ugrndFlrCnt":"2","useAprDay":""}""".trimIndent()
    }
}
