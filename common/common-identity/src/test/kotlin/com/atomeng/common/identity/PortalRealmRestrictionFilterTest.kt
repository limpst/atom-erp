package com.atomeng.common.identity

import com.atomeng.common.web.problem.ProblemFactory
import com.atomeng.common.web.problem.ProblemWriter
import com.fasterxml.jackson.databind.ObjectMapper
import jakarta.servlet.FilterChain
import java.time.Instant
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.context.support.StaticMessageSource
import org.springframework.http.ProblemDetail
import org.springframework.http.converter.json.ProblemDetailJacksonMixin
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.jwt.Jwt

// PTL-01 — 포털 realm(OIDC atom-portal 토큰 · 헤더 모드 CUSTOMER) 주체는 /api/v1/ptl/** 만
class PortalRealmRestrictionFilterTest {

    private val om = ObjectMapper().addMixIn(ProblemDetail::class.java, ProblemDetailJacksonMixin::class.java)
    private val filter = PortalRealmRestrictionFilter(ProblemWriter(ProblemFactory(StaticMessageSource()), om))

    @AfterEach
    fun clear() {
        SecurityContextHolder.clearContext()
    }

    private fun run(uri: String, passed: AtomicBoolean): MockHttpServletResponse {
        val req = MockHttpServletRequest("GET", uri)
        val res = MockHttpServletResponse()
        filter.doFilter(req, res, FilterChain { _, _ -> passed.set(true) })
        return res
    }

    @Test
    @DisplayName("PTL-01: 포털(atom-portal) JWT 주체 — /api/v1/rpt · core · actuator 는 403 CORE-403-010, /api/v1/ptl/** 는 통과")
    fun portalJwtLimitedToPtl() {
        val token = jwt("http://localhost:8180/realms/atom-portal").claim("roles", listOf("CUSTOMER"))
            .claim("cid", UUID.randomUUID().toString()).build()
        SecurityContextHolder.getContext().authentication = JwtAuthConverter().convert(token)
        for (uri in listOf(
            "/api/v1/rpt/revisions/" + UUID.randomUUID() + "/files/report.pdf",
            "/api/v1/core/projects", "/api/v1/ptlx/anything", "/actuator/metrics",
        )) {
            val passed = AtomicBoolean()
            val res = run(uri, passed)
            assertThat(passed).`as`(uri).isFalse()
            assertThat(res.status).`as`(uri).isEqualTo(403)
            assertThat(res.contentType).startsWith("application/problem+json")
            assertThat(om.readTree(res.contentAsByteArray).get("code").asText()).isEqualTo("CORE-403-010")
        }
        for (uri in listOf("/api/v1/ptl/me", "/api/v1/ptl/reports/x:download", "/actuator/health")) {
            val passed = AtomicBoolean()
            run(uri, passed)
            assertThat(passed).`as`(uri).isTrue()
        }
    }

    @Test
    @DisplayName("PTL-01: 내부 realm JWT · 인증 없음은 필터가 건드리지 않는다")
    fun internalAndAnonymousUntouched() {
        val anon = AtomicBoolean()
        run("/api/v1/rpt/reports", anon)
        assertThat(anon).isTrue()
        val token = jwt("http://localhost:8180/realms/atom-internal").claim("roles", listOf("PM"))
            .claim("eid", UUID.randomUUID().toString()).build()
        SecurityContextHolder.getContext().authentication = JwtAuthConverter().convert(token)
        val internal = AtomicBoolean()
        run("/api/v1/rpt/reports", internal)
        assertThat(internal).isTrue()
    }

    private companion object {
        fun jwt(issuer: String): Jwt.Builder =
            Jwt.withTokenValue("synthetic").header("alg", "none").subject("user-synthetic-ptl")
                .issuer(issuer).issuedAt(Instant.parse("2026-10-26T00:00:00Z"))
                .expiresAt(Instant.parse("2026-10-26T00:10:00Z"))
    }
}
