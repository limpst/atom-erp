package com.atomeng.erp.sal.adapter.out.g2b

import com.atomeng.common.core.text.stripLeadingJava
import com.atomeng.common.core.text.trimJava
import com.atomeng.common.core.text.isBlankJava
import com.atomeng.erp.sal.application.port.BidNoticeSourcePort
import com.atomeng.erp.sal.application.port.BidNoticeSourcePort.NoticeItem
import com.atomeng.erp.sal.application.port.BidNoticeSourcePort.Page
import com.atomeng.erp.sal.application.port.BidNoticeSourcePort.SourceUnavailable
import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import java.math.BigDecimal
import java.time.Duration
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import org.slf4j.LoggerFactory
import org.springframework.web.client.HttpClientErrorException
import org.springframework.web.client.HttpServerErrorException
import org.springframework.web.client.ResourceAccessException
import org.springframework.web.client.RestClient

/**
 * 나라장터 용역 공고 목록 ACL (01-IMPL Step 10 G2bApiClient). ⚠️ 명세 확인 필요 — 필드명은 공개 명세 관례(bidNtceNo · bidNtceOrd ·
 * bidNtceNm · ntceInsttNm · dminsttNm · cntrctCnclsMthdNm · sucsfbidMthdNm · ntceKindNm · presmptPrce · asignBdgtAmt ·
 * prtcptLmtRgnNm · bidNtceDt · bidClseDt · opengDt · bidNtceDtlUrl) 기준 가정이며, 원문은 raw 로 보존한다.
 * - 시간 파라미터는 KST yyyyMMddHHmm (01-IMPL 팁: UTC 를 넣으면 9시간 누락)
 * - type=json 이어도 오류 시 XML 이 올 수 있어 Content-Type 이 아니라 본문 첫 글자로 판별
 * - 타임아웃 · I/O · 5xx 만 재시도(기본 3회, 지수 백오프 최대 8초) — Resilience4j CircuitBreaker 는 후속(의존성 없이 같은 정책)
 */
open class G2bApiClient(private val http: RestClient, private val props: G2bProperties, private val om: ObjectMapper) :
    BidNoticeSourcePort {

    override fun fetchNotices(from: OffsetDateTime?, to: OffsetDateTime?, pageNo: Int): Page {
        val key = props.serviceKey
        if (key == null || key.isBlankJava()) {
            throw SourceUnavailable("NOT_CONFIGURED", null)
        }
        val body = call {
            http.get()
                .uri { b ->
                    b.path("/" + props.noticeOperation)
                        .queryParam("serviceKey", props.serviceKey)
                        .queryParam("pageNo", pageNo)
                        .queryParam("numOfRows", props.pageSize)
                        .queryParam("type", "json")
                        .queryParam("inqryDiv", 1)
                        .queryParam("inqryBgnDt", kst(from!!))
                        .queryParam("inqryEndDt", kst(to!!)).build()
                }
                .retrieve().body(String::class.java)
        }
        return parse(body, om)
    }

    private fun <T> call(action: () -> T): T {
        var backoff = props.initialBackoff
        var last: RuntimeException? = null
        val maxAttempts = props.maxAttempts!!
        for (attempt in 1..maxAttempts) {
            try {
                return action()
            } catch (e: HttpClientErrorException) {
                throw SourceUnavailable("HTTP_" + e.statusCode.value(), e)
            } catch (e: RuntimeException) {
                if (e !is ResourceAccessException && e !is HttpServerErrorException) {
                    throw e
                }
                last = e
                log.warn("g2b 호출 실패 {}/{}: {}", attempt, props.maxAttempts, e.javaClass.simpleName)
                if (attempt < maxAttempts) {
                    sleep(backoff)
                    backoff = if (backoff.multipliedBy(2).compareTo(MAX_BACKOFF) > 0) MAX_BACKOFF else backoff.multipliedBy(2)
                }
            }
        }
        throw SourceUnavailable(if (last is ResourceAccessException) "TIMEOUT" else "HTTP_5XX", last)
    }

    companion object {
        private val log = LoggerFactory.getLogger(G2bApiClient::class.java)

        @JvmField
        internal val KST: ZoneId = ZoneId.of("Asia/Seoul")

        @JvmField
        internal val PARAM: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMddHHmm")

        private val READ: List<DateTimeFormatter> = java.util.List.of(
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"), DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"),
            DateTimeFormatter.ofPattern("yyyyMMddHHmmss"), DateTimeFormatter.ofPattern("yyyyMMddHHmm"))

        private val MAX_BACKOFF: Duration = Duration.ofSeconds(8)

        @JvmStatic
        fun of(p: G2bProperties, om: ObjectMapper): G2bApiClient = G2bApiClient(G2bConfig.restClient(p), p, om)

        /** 조회 시각 파라미터(KST yyyyMMddHHmm) */
        @JvmStatic
        fun kst(t: OffsetDateTime): String = t.atZoneSameInstant(KST).format(PARAM)

        /** 응답 파싱(정적 — WireMock 없이도 단위 시험 가능) */
        @JvmStatic
        fun parse(body: String?, om: ObjectMapper): Page {
            if (body == null || body.isBlankJava()) {
                throw SourceUnavailable("EMPTY_BODY", null)
            }
            val trimmed = body.stripLeadingJava()   // = Java String.stripLeading()
            if (trimmed.startsWith("<")) {   // 오류 XML (SERVICE_KEY_IS_NOT_REGISTERED_ERROR 등)
                throw SourceUnavailable("XML_ERROR:" + abbreviate(trimmed, 200), null)
            }
            val root: JsonNode = try {
                om.readTree(trimmed)
            } catch (e: JsonProcessingException) {
                throw SourceUnavailable("INVALID_JSON", e)
            }
            val resp = if (root.has("response")) root.path("response") else root
            val code = resp.path("header").path("resultCode").asText("")
            if ("00" != code) {
                throw SourceUnavailable("RESULT_CODE:" + code + ":" + resp.path("header").path("resultMsg").asText(""),
                    null)
            }
            val bodyNode = resp.path("body")
            var items = bodyNode.path("items")
            if (items.has("item")) {
                items = items.path("item")
            }
            val list = mutableListOf<NoticeItem>()
            if (items.isArray) {
                items.forEach { list.add(item(it)) }
            } else if (items.isObject && !items.isEmpty) {
                list.add(item(items))
            }
            return Page(java.util.List.copyOf(list), bodyNode.path("pageNo").asInt(1),
                bodyNode.path("numOfRows").asInt(Math.max(1, list.size)), bodyNode.path("totalCount").asInt(list.size))
        }

        @JvmStatic
        internal fun item(i: JsonNode): NoticeItem {
            val seq = text(i, "bidNtceOrd")
            return NoticeItem(text(i, "bidNtceNo"), seq ?: "000", text(i, "bidNtceNm"),
                text(i, "ntceInsttNm"), text(i, "dminsttNm"), text(i, "cntrctCnclsMthdNm"), text(i, "sucsfbidMthdNm"),
                text(i, "ntceKindNm"), money(i, "presmptPrce"), money(i, "asignBdgtAmt"), text(i, "prtcptLmtRgnNm"),
                time(i, "bidNtceDt"), time(i, "opengDt"), time(i, "bidClseDt"), text(i, "bidNtceDtlUrl"), i)
        }

        private fun text(i: JsonNode, f: String): String? {
            val n: JsonNode? = i.get(f)
            return if (n == null || n.isNull || n.asText().isBlankJava()) null else n.asText().trimJava()
        }

        private fun money(i: JsonNode, f: String): BigDecimal? {
            val s = text(i, f) ?: return null
            return try {
                BigDecimal(s.replace(",", ""))
            } catch (e: NumberFormatException) {
                null
            }
        }

        @JvmStatic
        internal fun time(i: JsonNode, f: String): OffsetDateTime? {
            val s = text(i, f) ?: return null
            for (fmt in READ) {
                try {
                    return LocalDateTime.parse(s, fmt).atZone(KST).toOffsetDateTime()
                } catch (ignored: DateTimeParseException) {
                    // 다음 형식 시도
                }
            }
            return null
        }

        private fun sleep(d: Duration) {
            try {
                Thread.sleep(d.toMillis())
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                throw SourceUnavailable("INTERRUPTED", e)
            }
        }

        private fun abbreviate(s: String, max: Int): String = if (s.length <= max) s else s.substring(0, max)
    }
}
