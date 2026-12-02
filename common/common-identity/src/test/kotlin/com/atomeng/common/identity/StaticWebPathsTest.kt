package com.atomeng.common.identity

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.context.annotation.Conditional
import org.springframework.context.annotation.Configuration
import org.springframework.mock.web.MockHttpServletRequest

/** 묶음 D: 화면 정적 파일 경로 규칙 — 서버 경로는 기존 보안 체인, 화면 경로만 인증 면제 */
class StaticWebPathsTest {

    @Configuration(proxyBeanMethods = false)
    @Conditional(StaticWebEnabledCondition::class)
    class Probe

    private val runner = ApplicationContextRunner().withUserConfiguration(Probe::class.java)

    private fun req(method: String, uri: String, ctx: String = ""): MockHttpServletRequest =
        MockHttpServletRequest(method, uri).apply { contextPath = ctx }

    @Test
    @DisplayName("서버 경로(/api · /actuator · /v3/api-docs · /error)는 조각 단위로 판정한다")
    fun serverPaths() {
        assertThat(StaticWebPaths.isServerPath("/api")).isTrue()
        assertThat(StaticWebPaths.isServerPath("/api/v1/core/projects")).isTrue()
        assertThat(StaticWebPaths.isServerPath("/actuator/health")).isTrue()
        assertThat(StaticWebPaths.isServerPath("/v3/api-docs/x")).isTrue()
        assertThat(StaticWebPaths.isServerPath("/error")).isTrue()
        assertThat(StaticWebPaths.isServerPath("/apiary")).isFalse()
        assertThat(StaticWebPaths.isServerPath("/")).isFalse()
        assertThat(StaticWebPaths.isServerPath("/projects/1")).isFalse()
    }

    @Test
    @DisplayName("matcher: GET · HEAD 화면 경로만 맞고, POST · 서버 경로는 기존 체인으로 간다")
    fun matcher() {
        val m = StaticWebPaths.staticRequestMatcher()
        assertThat(m.matches(req("GET", "/"))).isTrue()
        assertThat(m.matches(req("HEAD", "/main.dart.js"))).isTrue()
        assertThat(m.matches(req("GET", "/projects/abc"))).isTrue()
        assertThat(m.matches(req("POST", "/projects/abc"))).isFalse()
        assertThat(m.matches(req("GET", "/api/v1/core/clients"))).isFalse()
        assertThat(m.matches(req("GET", "/actuator/prometheus"))).isFalse()
        // context path 가 있어도 앱 안 경로로 판정
        assertThat(m.matches(req("GET", "/erp/api/v1/x", "/erp"))).isFalse()
        assertThat(m.matches(req("GET", "/erp/inbox", "/erp"))).isTrue()
    }

    @Test
    @DisplayName("위치 값은 끝 / 를 붙이고, 비면 classpath:/static/")
    fun location() {
        assertThat(StaticWebPaths.location(null)).isEqualTo("classpath:/static/")
        assertThat(StaticWebPaths.location(" ")).isEqualTo("classpath:/static/")
        assertThat(StaticWebPaths.location("file:/srv/web")).isEqualTo("file:/srv/web/")
    }

    @Test
    @DisplayName("조건: index.html 이 없으면 꺼짐(기본 · 일반 빌드), 있으면 켜짐, enabled 값은 강제")
    fun condition() {
        runner.run { ctx -> assertThat(ctx).doesNotHaveBean(Probe::class.java) }
        runner.withPropertyValues("atom.web.spa.location=classpath:/spa-probe")
            .run { ctx -> assertThat(ctx).hasSingleBean(Probe::class.java) }
        runner.withPropertyValues("atom.web.spa.location=classpath:/spa-probe/", "atom.web.spa.enabled=false")
            .run { ctx -> assertThat(ctx).doesNotHaveBean(Probe::class.java) }
        runner.withPropertyValues("atom.web.spa.enabled=true")
            .run { ctx -> assertThat(ctx).hasSingleBean(Probe::class.java) }
    }
}
