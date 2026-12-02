package com.atomeng.common.identity

import jakarta.servlet.http.HttpServletRequest
import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.boot.autoconfigure.condition.ConditionOutcome
import org.springframework.boot.autoconfigure.condition.SpringBootCondition
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.ConditionContext
import org.springframework.context.annotation.Conditional
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.core.type.AnnotatedTypeMetadata
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.util.matcher.RequestMatcher

/**
 * 화면(Flutter web) 정적 파일 경로 규칙 (묶음 D, 2026-12-03).
 *
 * 서버가 `build/web` 결과물을 같이 서빙할 때, 화면 파일(index.html · main.dart.js · assets)은 로그인 전에 받아야 한다.
 * 그래서 **GET · HEAD 이면서 서버 경로가 아닌 요청**만 인증 없이 통과시킨다. 서버 경로(`/api` · `/actuator` ·
 * `/v3/api-docs` · `/error`)는 기존 보안 체인([IdentityAutoConfiguration])이 그대로 검사한다.
 */
object StaticWebPaths {

    /** true/false 로 강제. 없으면 [LOCATION_PROPERTY] 아래 index.html 이 있을 때만 켠다 */
    const val ENABLED_PROPERTY = "atom.web.spa.enabled"

    /** 정적 파일 위치(Spring resource 위치, `/` 로 끝남). 기본 = jar 안 `static/` */
    const val LOCATION_PROPERTY = "atom.web.spa.location"

    const val DEFAULT_LOCATION = "classpath:/static/"

    /** 정적 파일이 아닌 서버 경로 접두 — 이 경로는 SPA fallback · 인증 면제 대상이 아니다 */
    @JvmField
    val SERVER_PREFIXES: List<String> = java.util.List.of("/api", "/actuator", "/v3/api-docs", "/error")

    /** `/api` · `/api/…` 처럼 접두가 경로 조각 단위로 맞으면 서버 경로 */
    @JvmStatic
    fun isServerPath(path: String): Boolean =
        SERVER_PREFIXES.any { p -> path == p || path.startsWith("$p/") }

    /** 요청의 앱 안 경로(context path 제외) */
    @JvmStatic
    fun pathOf(req: HttpServletRequest): String {
        val uri = req.requestURI ?: "/"
        val ctx = req.contextPath ?: ""
        return if (ctx.isNotEmpty() && uri.startsWith(ctx)) uri.substring(ctx.length) else uri
    }

    /** GET · HEAD 이고 서버 경로가 아닌 요청 */
    @JvmStatic
    fun staticRequestMatcher(): RequestMatcher = RequestMatcher { req ->
        val m = req.method
        ("GET" == m || "HEAD" == m) && !isServerPath(pathOf(req))
    }

    @JvmStatic
    fun location(raw: String?): String {
        val v = raw?.trim().orEmpty()
        if (v.isEmpty()) {
            return DEFAULT_LOCATION
        }
        return if (v.endsWith("/")) v else "$v/"
    }
}

/**
 * 화면 서빙을 켤지 정한다: `atom.web.spa.enabled` 가 있으면 그 값, 없으면 위치에 index.html 이 있을 때만.
 * (Gradle `-PflutterWeb=<경로>` 로 만든 jar 에만 `static/index.html` 이 들어간다 — 시험 · 일반 빌드는 꺼짐)
 */
class StaticWebEnabledCondition : SpringBootCondition() {

    override fun getMatchOutcome(context: ConditionContext, metadata: AnnotatedTypeMetadata): ConditionOutcome {
        val env = context.environment
        val forced: String? = env.getProperty(StaticWebPaths.ENABLED_PROPERTY)
        if (forced != null && forced.isNotBlank()) {
            val on = forced.trim().toBoolean()
            return if (on) {
                ConditionOutcome.match("${StaticWebPaths.ENABLED_PROPERTY}=true")
            } else {
                ConditionOutcome.noMatch("${StaticWebPaths.ENABLED_PROPERTY}=false")
            }
        }
        val index = StaticWebPaths.location(env.getProperty(StaticWebPaths.LOCATION_PROPERTY)) + "index.html"
        val exists = try {
            context.resourceLoader.getResource(index).exists()
        } catch (e: RuntimeException) {
            false
        }
        return if (exists) ConditionOutcome.match("$index 있음") else ConditionOutcome.noMatch("$index 없음")
    }
}

/**
 * 화면 정적 파일 보안 체인 — [StaticWebPaths.staticRequestMatcher] 요청만 맡고 모두 허용한다.
 * 기존 체인(OIDC · 헤더)보다 먼저 검사하되 matcher 밖 요청(서버 경로 · POST 등)은 기존 체인으로 간다.
 * 운영 가드(CMN-04 · CMN-06 · CMN-13)는 [IdentityAutoConfiguration] 에 그대로 있다.
 */
@AutoConfiguration(after = [IdentityAutoConfiguration::class])
@Conditional(StaticWebEnabledCondition::class)
@EnableWebSecurity
class StaticWebSecurityAutoConfiguration {

    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE + 100)
    @Throws(Exception::class)
    fun atomStaticWebFilterChain(http: HttpSecurity): SecurityFilterChain {
        http.securityMatcher(StaticWebPaths.staticRequestMatcher())
            .csrf { it.disable() }
            .sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
            .authorizeHttpRequests { it.anyRequest().permitAll() }
        return http.build()
    }
}
