package com.atomeng.erp.fac.adapter.out.external

import com.atomeng.erp.fac.application.port.RegisterPorts.BuildingRegisterPort
import com.atomeng.erp.fac.application.port.RegisterPorts.ExternalUnavailable
import com.atomeng.common.core.text.isBlankJava
import com.atomeng.erp.fac.domain.register.RegisterModels.Pnu
import com.atomeng.erp.fac.domain.register.RegisterModels.RegisterLookupResult
import com.fasterxml.jackson.databind.JsonNode
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import org.slf4j.LoggerFactory
import org.springframework.web.client.RestClient

/**
 * 건축HUB 건축물대장 ACL (FR-FAC-002, 02-IMPL Step 3). 총괄표제부·표제부·층별개요 3개 오퍼레이션.
 *  - 재시도: 타임아웃·5xx·본문 읽기 끊김(GET) 최대 maxAttempts 회(지수 백오프) → 실패 시 예외 대신 unavailable → 수기 모드(TC-FAC-002)
 *  - 캐시: PNU 별 성공 결과 24h (운영은 Redis `fac:reg:{pnu}` — 지금은 프로세스 메모리)
 *  - 일일 쿼터: 조회 1회 = 호출 3건, 한도 초과 시 QUOTA_EXCEEDED (운영은 Redis 카운터)
 *
 * ⚠️ 오퍼레이션명·파라미터(sigunguCd·bjdongCd·platGbCd·bun·ji)는 공공데이터포털 명세 최신본 확인 필요.
 */
class BuildingRegisterClient(
    private val http: RestClient,
    private val props: FacExternalProperties.BuildingRegister,
    private val clock: Clock,
) : BuildingRegisterPort {

    private data class Cached(val result: RegisterLookupResult, val expiresAt: Instant)

    private val cache: MutableMap<String?, Cached> = ConcurrentHashMap()
    private val quotaDay = AtomicReference<LocalDate>()
    private val quotaUsed = AtomicInteger()

    override fun lookup(pnu: Pnu): RegisterLookupResult {
        val key = props.serviceKey()
        if (key == null || key.isBlankJava()) {
            return RegisterLookupResult.unavailable(pnu, "NOT_CONFIGURED")
        }
        val c = cache[pnu.value]
        if (c != null && c.expiresAt.isAfter(clock.instant())) {
            return c.result
        }
        try {
            guardQuota(3)
            val recap = call("getBrRecapTitleInfo", pnu)   // 총괄표제부
            val titles = call("getBrTitleInfo", pnu)       // 표제부
            val floors = call("getBrFlrOulnInfo", pnu)     // 층별개요
            val recapItems = RegisterTranslator.items(recap)
            val siteName: String? = if (recapItems.isEmpty()) null else recapItems[0].path("bldNm").asText(null)
            val result = RegisterLookupResult(true, pnu, siteName,
                RegisterTranslator.items(titles).map { RegisterTranslator.toCandidate(it) },
                RegisterTranslator.items(floors).size, null)
            cache[pnu.value] = Cached(result, clock.instant().plus(props.cacheTtl()))
            return result
        } catch (e: ExternalUnavailable) {
            log.warn("건축물대장 조회 불가 pnu={} reason={} → 수기 모드", pnu.value, e.reason())
            return RegisterLookupResult.unavailable(pnu, e.reason())
        }
    }

    private fun call(operation: String, pnu: Pnu): JsonNode {
        val root: JsonNode? = Retry.read("building-register/$operation", props.maxAttempts()!!, props.initialBackoff()) {
            http.get().uri { b ->
                b.path("/$operation")
                    .queryParam("serviceKey", props.serviceKey())
                    .queryParam("sigunguCd", pnu.sigunguCd())
                    .queryParam("bjdongCd", pnu.bjdongCd())
                    .queryParam("platGbCd", pnu.platGbCd())
                    .queryParam("bun", pnu.bun())
                    .queryParam("ji", pnu.ji())
                    .queryParam("numOfRows", 100)
                    .queryParam("pageNo", 1)
                    .queryParam("_type", "json").build()
            }
                .retrieve().body(JsonNode::class.java)
        }
        val code = RegisterTranslator.resultCode(root)
        if ("00" != code) {
            throw ExternalUnavailable(if ("22" == code) "QUOTA_EXCEEDED" else "API_ERROR_$code", null)
        }
        return root!!
    }

    private fun guardQuota(calls: Int) {
        val today = LocalDate.now(clock.withZone(SEOUL))
        if (today != quotaDay.get()) {
            quotaDay.set(today)
            quotaUsed.set(0)
        }
        if (quotaUsed.addAndGet(calls) > props.dailyQuota()!!) {
            throw ExternalUnavailable("QUOTA_EXCEEDED", null)
        }
    }

    private companion object {
        val log = LoggerFactory.getLogger(BuildingRegisterClient::class.java)
        val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")
    }
}
