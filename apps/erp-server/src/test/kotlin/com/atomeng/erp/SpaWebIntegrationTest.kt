package com.atomeng.erp

import com.atomeng.erp.support.IntegrationTestBase
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.hamcrest.Matchers.containsString
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.ApplicationContext
import org.springframework.http.MediaType
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.header
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

/**
 * 묶음 D: 서버가 Flutter web 을 같은 origin 으로 서빙 — 운영 모드(OIDC) 보안 체인과 함께.
 * 화면 파일 대역 = src/test/resources/spa-fixture (합성).
 */
@TestPropertySource(
    properties = [
        "atom.security.enabled=true",
        "atom.fcd.token-hmac.v1=test-only-oidc-mode-hmac-key-0123456789abcdef",
        "atom.web.spa.location=classpath:/spa-fixture/",
    ],
)
class SpaWebIntegrationTest : IntegrationTestBase() {

    @Test
    @DisplayName("정적 파일: / · index.html · main.dart.js · assets 는 토큰 없이 200")
    fun staticFilesWithoutToken() {
        // `/` → index.html forward(MockMvc 는 forward 를 실행하지 않고 대상만 기록한다)
        mvc.perform(get("/"))
            .andExpect(status().isOk())
            .andExpect(forwardedUrl("/index.html"))
        mvc.perform(get("/index.html"))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
            .andExpect(content().string(containsString("<title>spa-fixture</title>")))
            .andExpect(header().string("Cache-Control", containsString("no-cache")))
        mvc.perform(get("/main.dart.js")).andExpect(status().isOk())
            .andExpect(content().string(containsString("console.log")))
        mvc.perform(get("/assets/manifest.json")).andExpect(status().isOk())
            .andExpect(content().string(containsString("\"fixture\"")))
        mvc.perform(head("/main.dart.js")).andExpect(status().isOk())
    }

    @Test
    @DisplayName("SPA fallback: 모르는 화면 경로 → index.html(200), 없는 자산 파일 → 404")
    fun spaFallback() {
        for (path in listOf("/projects", "/projects/" + UUID.randomUUID(), "/fld/field", "/auth/callback")) {
            mvc.perform(get(path))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                .andExpect(content().string(containsString("<title>spa-fixture</title>")))
        }
        mvc.perform(get("/no-such-file.js")).andExpect(status().isNotFound())
        mvc.perform(get("/assets/no-such.png")).andExpect(status().isNotFound())
    }

    @Test
    @DisplayName("API 는 그대로: 토큰 없는 /api 요청 → 401 problem+json(정적 fallback 없음)")
    fun apiStillRequiresToken() {
        mvc.perform(get("/api/v1/core/clients/" + UUID.randomUUID()))
            .andExpect(status().isUnauthorized())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.code").value("CORE-401-001"))
        mvc.perform(get("/api/v1/no-such-endpoint"))
            .andExpect(status().isUnauthorized())
        mvc.perform(get("/api"))
            .andExpect(status().isUnauthorized())
        mvc.perform(get("/actuator/prometheus"))
            .andExpect(status().isUnauthorized())
    }

    @Test
    @DisplayName("화면 경로라도 GET · HEAD 밖(POST)은 인증 체인 → 401")
    fun nonGetOnScreenPathNeedsToken() {
        mvc.perform(post("/projects").contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isUnauthorized())
    }

    @Test
    @DisplayName("헬스 체크는 기존처럼 인증 없이")
    fun healthStillOpen() {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk())
    }
}

/** 기본 설정(정적 위치에 index.html 없음)에서는 꺼져 있다 — 기존 동작 그대로(기본 통합 시험 컨텍스트 재사용) */
class SpaWebDefaultOffTest : IntegrationTestBase() {

    @Autowired
    lateinit var ctx: ApplicationContext

    @Test
    @DisplayName("기본 설정: SPA 설정 빈 없음, 화면 경로는 404")
    fun offByDefault() {
        assertThat(ctx.getBeanNamesForType(SpaWebConfig::class.java)).isEmpty()
        mvc.perform(get("/projects/" + UUID.randomUUID())).andExpect(status().isNotFound())
    }
}
