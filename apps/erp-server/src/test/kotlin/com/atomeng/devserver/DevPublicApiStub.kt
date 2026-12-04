package com.atomeng.devserver

import com.github.tomakehurst.wiremock.WireMockServer
import com.github.tomakehurst.wiremock.client.WireMock.get
import com.github.tomakehurst.wiremock.client.WireMock.matching
import com.github.tomakehurst.wiremock.client.WireMock.okJson
import com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo
import com.github.tomakehurst.wiremock.core.WireMockConfiguration
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * dev 서버용 공공 API(도로명주소 · 건축HUB) 대역 — 127.0.0.1 임의 포트, 합성 응답만(실존 주소 아님).
 *
 * <ul>
 *   <li>"합성로 1000"~"합성로 1999": 표제부 1건(지상 5 · 지하 1, 사용승인일 = [approvalDateFor]) → 자동 입력 · VERIFIED</li>
 *   <li>"합성로 2000"~"합성로 2999": 표제부 2건(101동 · 102동) → 동 선택 필요(FAC-422-001 registerCandidates)</li>
 *   <li>그 밖의 주소: 도로명주소 0건 → ADDRESS_NOT_FOUND → 수기 입력</li>
 * </ul>
 *
 * 사용승인일은 기동한 날 기준 상대 날짜다(2026-12-04 Android 점검 결함 H). 예전 고정값 2001-05-20 은 최초 정밀안전점검
 * 도래일(사용승인일 + 4년, 시설물안전법 시행령 별표 3 비고 5)이 2005-05-20 이 되어 고객 포털 점검 일정이 "D+7868" 처럼 보였다.
 */
class DevPublicApiStub private constructor() {

    companion object {

        /** 최초 정밀안전점검(건축물) 도래 = 사용승인일 + 48개월 — V0075 규칙 `SITBEOP-CLASS2-DET-NG-*` 의 first_due_months */
        private const val FIRST_DETAILED_MONTHS = 48L

        /** 합성 시드의 정밀안전점검 도래일이 오늘부터 이만큼 뒤(고객 포털 "D-45") */
        const val FIRST_DUE_IN_DAYS = 45L

        /** [today] 기준 합성 사용승인일: 최초 정밀안전점검 도래일이 today + [FIRST_DUE_IN_DAYS] 가 되게 */
        @JvmStatic
        fun approvalDateFor(today: LocalDate): LocalDate =
            today.plusDays(FIRST_DUE_IN_DAYS).minusMonths(FIRST_DETAILED_MONTHS)

        @JvmStatic
        fun start(): String = start(LocalDate.now(ZoneId.of("Asia/Seoul")))

        @JvmStatic
        fun start(today: LocalDate): String {
            val useAprDay = approvalDateFor(today).format(DateTimeFormatter.BASIC_ISO_DATE)
            val s = WireMockServer(WireMockConfiguration.options().bindAddress("127.0.0.1").dynamicPort()
                .globalTemplating(true))
            s.start()
            Runtime.getRuntime().addShutdownHook(Thread { s.stop() })
            val bun = "{{regexExtract request.query.keyword '[0-9]{4}$'}}"
            s.stubFor(get(urlPathEqualTo("/juso/addrLinkApi.do")).atPriority(10)
                .willReturn(okJson("{\"results\":{\"common\":{\"errorCode\":\"0\",\"totalCount\":\"0\"},\"juso\":[]}}")))
            s.stubFor(get(urlPathEqualTo("/juso/addrLinkApi.do")).atPriority(1)
                .withQueryParam("keyword", matching("^합성로 [12][0-9]{3}$"))
                .willReturn(okJson("""
                        {"results":{"common":{"errorCode":"0","totalCount":"1"},"juso":[{"roadAddr":"서울 합성구 합성로 %s",
                         "jibunAddr":"서울 합성구 예시동 %s-7","admCd":"1156011000","mtYn":"0","lnbrMnnm":"%s",
                         "lnbrSlno":"7","bdNm":"(합성) 합성로 %s 빌딩"}]}}""".trimIndent().format(bun, bun, bun, bun))))
            val hub = "{\"response\":{\"header\":{\"resultCode\":\"00\"},\"body\":{\"items\":%s}}}"
            val empty = hub.format("\"\"")
            s.stubFor(get(urlPathEqualTo("/hub/getBrRecapTitleInfo")).willReturn(okJson(empty)))
            s.stubFor(get(urlPathEqualTo("/hub/getBrFlrOulnInfo")).willReturn(okJson(empty)))
            val one = """
                {"mgmBldrgstPk":"11560-D{{request.query.bun}}-%s","bldNm":"(합성) 합성로 {{request.query.bun}} 빌딩",
                 "dongNm":"%s","mainPurpsCdNm":"업무시설","strctCdNm":"철근콘크리트구조","totArea":"%s",
                 "grndFlrCnt":"%d","ugrndFlrCnt":"1","useAprDay":"$useAprDay"}""".trimIndent()
            s.stubFor(get(urlPathEqualTo("/hub/getBrTitleInfo")).withQueryParam("bun", matching("1[0-9]{3}"))
                .willReturn(okJson(hub.format("{\"item\":" + one.format("1", "", "12000.5", 5) + "}"))))
            s.stubFor(get(urlPathEqualTo("/hub/getBrTitleInfo")).withQueryParam("bun", matching("2[0-9]{3}"))
                .willReturn(okJson(hub.format("{\"item\":[" + one.format("1", "101동", "8200.0", 15) + "," +
                    one.format("2", "102동", "8100.0", 15) + "]}"))))
            println("[dev-server] 공공 API 대역(WireMock) " + s.baseUrl())
            return s.baseUrl()
        }
    }
}
