package com.atomeng.devserver

import com.atomeng.common.identity.DevHeaderAuthenticationFilter
import com.atomeng.common.identity.PortalRealmRestrictionFilter
import com.atomeng.common.web.problem.ProblemWriter
import java.security.MessageDigest
import java.util.UUID
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter
import org.springframework.security.web.util.matcher.RequestMatcher

/**
 * OIDC 모드 dev 서버(ATOM_DEV_AUTH=oidc)에서 합성 시드만 헤더 인증으로 넣는 통로 — **dev 전용, 시험 소스셋에만 있다**.
 *
 * 시드([DevSeed])는 사용자 16명 · 역할 여러 개로 API 를 부른다. Keycloak 사용자를 그만큼 만들지 않으려고,
 * 기동할 때마다 새로 만든 임의 키(X-Dev-Seed-Key)가 맞는 요청만 [DevHeaderAuthenticationFilter] 로 받는다.
 * 키는 이 JVM 의 시스템 속성에만 있고(로그 · 파일에 쓰지 않음) 서버는 127.0.0.1 에만 열린다.
 * 키가 없거나 틀린 요청은 이 체인에 맞지 않아 common-identity 의 OIDC 체인(Keycloak JWT · issuer · audience 검사)으로 간다.
 * 운영 빌드(bootJar)에는 이 클래스가 들어가지 않는다(RenderProdBlueprintTest: 운영 이미지에 DevServer 없음).
 */
object DevSeedAuth {

    const val HEADER = "X-Dev-Seed-Key"
    private const val PROPERTY = "atom.dev.seed-key"

    /** OIDC 모드 기동 때 한 번 부른다 — 새 임의 키를 시스템 속성에 둔다 */
    fun enable(): String {
        val k = UUID.randomUUID().toString() + UUID.randomUUID()
        System.setProperty(PROPERTY, k)
        return k
    }

    /** 시드 키(OIDC 모드가 아니면 null) */
    fun key(): String? = System.getProperty(PROPERTY)

    private fun matches(given: String?): Boolean {
        val k = key() ?: return false
        if (given == null) return false
        return MessageDigest.isEqual(k.toByteArray(), given.toByteArray())
    }

    @Configuration(proxyBeanMethods = false)
    class Config {

        /** 시드 키가 맞는 요청만 — OIDC 체인보다 먼저 본다. 포털(CUSTOMER) 주체 제한은 헤더 모드와 같게 */
        @Bean
        @Order(Ordered.HIGHEST_PRECEDENCE)
        fun devSeedFilterChain(http: HttpSecurity, writer: ProblemWriter): SecurityFilterChain {
            http.securityMatcher(RequestMatcher { req -> matches(req.getHeader(HEADER)) })
                .csrf { it.disable() }
                .sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
                .authorizeHttpRequests { it.anyRequest().permitAll() }
                .addFilterBefore(DevHeaderAuthenticationFilter(), AnonymousAuthenticationFilter::class.java)
                .addFilterAfter(PortalRealmRestrictionFilter(writer), DevHeaderAuthenticationFilter::class.java)
            return http.build()
        }
    }
}
