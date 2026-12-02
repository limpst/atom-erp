package com.atomeng.erp.fac.adapter.out.external

import com.atomeng.erp.fac.application.port.RegisterPorts.AddressPort
import com.atomeng.erp.fac.application.port.RegisterPorts.ExternalUnavailable
import com.atomeng.common.core.text.isBlankJava
import com.atomeng.erp.fac.domain.register.RegisterModels.NormalizedAddress
import com.atomeng.erp.fac.domain.register.RegisterModels.Pnu
import com.fasterxml.jackson.databind.JsonNode
import java.time.Duration
import java.util.Optional
import org.springframework.web.client.RestClient

/**
 * 도로명주소 검색 API ACL (FR-FAC-001). ⚠️ 응답 필드(admCd·mtYn·lnbrMnnm·lnbrSlno)는 명세 최신본 확인 필요.
 * 좌표(지오코딩)는 별도 좌표제공 API 라 미구현 — PostGIS 프로필 이후.
 */
class JusoClient(private val http: RestClient, private val props: FacExternalProperties.Juso) : AddressPort {

    override fun normalize(keyword: String?): Optional<NormalizedAddress> {
        val key = props.confmKey()
        if (key == null || key.isBlankJava()) {
            throw ExternalUnavailable("NOT_CONFIGURED", null)
        }
        val body: JsonNode? = Retry.call("juso", 2, Duration.ofMillis(100)) {
            http.get()
                .uri { b ->
                    b.path("/addrLinkApi.do")
                        .queryParam("confmKey", props.confmKey())
                        .queryParam("keyword", keyword)
                        .queryParam("currentPage", 1).queryParam("countPerPage", 5)
                        .queryParam("resultType", "json").build()
                }
                .retrieve().body(JsonNode::class.java)
        }
        val results: JsonNode? = body?.path("results")
        if (results == null || "0" != results.path("common").path("errorCode").asText()) {
            throw ExternalUnavailable("API_ERROR", null)
        }
        val list = results.path("juso")
        if (!list.isArray || list.isEmpty) {
            return Optional.empty()
        }
        val j = list.get(0)
        val pnu = Pnu.of(j.path("admCd").asText(), "1" == j.path("mtYn").asText(),
            j.path("lnbrMnnm").asText(), j.path("lnbrSlno").asText())
        return Optional.of(NormalizedAddress(j.path("roadAddr").asText(null), j.path("jibunAddr").asText(null),
            j.path("admCd").asText(), pnu, j.path("bdNm").asText(null)))
    }
}
