package com.atomeng.common.identity

import com.atomeng.common.core.error.CoreErrors
import com.atomeng.common.identity.authz.IdempotentReplayAuthorization
import com.atomeng.common.identity.authz.PermissionRegistry
import com.atomeng.common.identity.authz.ProjectScopeResolver
import com.atomeng.common.identity.authz.RequirePermissionAspect
import com.atomeng.common.web.problem.ProblemWriter
import java.time.Clock
import java.util.concurrent.ConcurrentHashMap
import org.springframework.beans.factory.BeanFactory
import org.springframework.beans.factory.ObjectProvider
import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.boot.autoconfigure.security.oauth2.resource.servlet.OAuth2ResourceServerAutoConfiguration
import org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.env.Environment
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.authentication.AuthenticationManager
import org.springframework.security.authentication.AuthenticationManagerResolver
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.jwt.JwtDecoders
import org.springframework.security.oauth2.jwt.JwtValidators
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationProvider
import org.springframework.security.oauth2.server.resource.authentication.JwtIssuerAuthenticationManagerResolver
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter
import org.springframework.security.web.AuthenticationEntryPoint
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.access.AccessDeniedHandler
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter

/**
 * common-identity 자동 구성 (설계 8장, 00-IMPL Step 4).
 * - atom.security.enabled=true(기본): Keycloak OIDC 리소스 서버 — 다중 issuer(atom-internal, atom-portal),
 *   issuer 메타데이터는 첫 요청 시 지연 조회(기동 시 Keycloak 불필요)
 * - atom.security.enabled=false: 헤더 기반 개발/테스트 인증 스텁 (테스트 기본값)
 */
@AutoConfiguration(before = [SecurityAutoConfiguration::class, OAuth2ResourceServerAutoConfiguration::class])
@EnableConfigurationProperties(AtomSecurityProperties::class)
class IdentityAutoConfiguration {

    @Bean(name = ["atomAuditorAware"])
    @ConditionalOnMissingBean
    fun securityCurrentActor(): SecurityCurrentActor = SecurityCurrentActor()

    @Bean
    @ConditionalOnMissingBean
    fun permissionRegistry(jdbc: JdbcTemplate, clock: Clock): PermissionRegistry = PermissionRegistry(jdbc, clock)

    @Bean
    fun requirePermissionAspect(
        registry: PermissionRegistry,
        scopes: ObjectProvider<ProjectScopeResolver>,
        beans: BeanFactory,
        clock: Clock,
    ): RequirePermissionAspect = RequirePermissionAspect(registry, scopes, beans, clock)

    /** CMN-09: 멱등 재반환 전 권한 재확인(IdempotencyFilter 가 이 빈이 있으면 켠다) */
    @Bean
    fun idempotentReplayAuthorization(): IdempotentReplayAuthorization = IdempotentReplayAuthorization()

    /**
     * CMN-04 · CMN-06 · CMN-13: 운영 프로필에서 헤더 인증 금지, OIDC 모드는 audience 필수, 운영 배포 표식이면 prod 프로필 필수,
     * 운영 DB 비밀번호 기본값 금지 — 어기면 기동 실패
     */
    @Bean
    fun atomProductionSecurityGuard(env: Environment, props: AtomSecurityProperties): Any {
        ProductionGuards.checkDeployment(env)
        ProductionGuards.check(env, props)
        ProductionGuards.checkDatasource(env)
        return Any()
    }

    @Bean
    fun jwtAuthConverter(): JwtAuthConverter = JwtAuthConverter()

    @Configuration(proxyBeanMethods = false)
    @EnableWebSecurity
    @ConditionalOnProperty(prefix = "atom.security", name = ["enabled"], havingValue = "true", matchIfMissing = true)
    class OidcResourceServer {

        @Bean
        @Throws(Exception::class)
        fun atomOidcFilterChain(
            http: HttpSecurity,
            props: AtomSecurityProperties,
            converter: JwtAuthConverter,
            writer: ProblemWriter,
        ): SecurityFilterChain {
            val managers: MutableMap<String, AuthenticationManager> = ConcurrentHashMap()
            val byIssuer = AuthenticationManagerResolver<String> { issuer ->
                if (!props.issuers.contains(issuer)) {
                    null // 신뢰하지 않는 issuer → 401
                } else {
                    managers.computeIfAbsent(issuer) { i ->
                        // CMN-06: issuer 기본 검증(서명 · 만료 · iss) + audience
                        val decoder = JwtDecoders.fromIssuerLocation<NimbusJwtDecoder>(i)
                        decoder.setJwtValidator(
                            DelegatingOAuth2TokenValidator<Jwt>(
                                JwtValidators.createDefaultWithIssuer(i),
                                AudienceValidator(props.audiences),
                            ),
                        )
                        val provider = JwtAuthenticationProvider(decoder)
                        provider.setJwtAuthenticationConverter(converter)
                        AuthenticationManager { a -> provider.authenticate(a) }
                    }
                }
            }
            http.csrf { it.disable() }
                .sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
                .authorizeHttpRequests { a ->
                    a.requestMatchers("/actuator/health/**", "/v3/api-docs/**").permitAll()
                        .requestMatchers("/api/v1/ptl/**").hasRole(Role.CUSTOMER.name)
                        .anyRequest().authenticated()
                }
                .oauth2ResourceServer { o ->
                    o.authenticationManagerResolver(JwtIssuerAuthenticationManagerResolver(byIssuer))
                        .authenticationEntryPoint(entryPoint(writer))
                        .accessDeniedHandler(deniedHandler(writer))
                }
                .exceptionHandling { e ->
                    e.authenticationEntryPoint(entryPoint(writer))
                        .accessDeniedHandler(deniedHandler(writer))
                }
                // PTL-01: 포털 realm 토큰은 /api/v1/ptl/** 만(그 밖은 403 CORE-403-010)
                .addFilterAfter(PortalRealmRestrictionFilter(writer), BearerTokenAuthenticationFilter::class.java)
            return http.build()
        }
    }

    @Configuration(proxyBeanMethods = false)
    @EnableWebSecurity
    @ConditionalOnProperty(prefix = "atom.security", name = ["enabled"], havingValue = "false")
    class DevHeaderSecurity {

        @Bean
        @Throws(Exception::class)
        fun atomDevFilterChain(http: HttpSecurity, writer: ProblemWriter): SecurityFilterChain {
            http.csrf { it.disable() }
                .sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
                .authorizeHttpRequests { it.anyRequest().permitAll() }
                .addFilterBefore(DevHeaderAuthenticationFilter(), AnonymousAuthenticationFilter::class.java)
                // PTL-01: 헤더 모드에서도 CUSTOMER(포털) 주체는 /api/v1/ptl/** 만
                .addFilterAfter(PortalRealmRestrictionFilter(writer), DevHeaderAuthenticationFilter::class.java)
            return http.build()
        }
    }

    companion object {
        @JvmStatic
        fun entryPoint(writer: ProblemWriter): AuthenticationEntryPoint =
            AuthenticationEntryPoint { req, res, _ ->
                writer.write(req, res, CoreErrors.UNAUTHENTICATED, "유효한 액세스 토큰이 필요합니다")
            }

        @JvmStatic
        fun deniedHandler(writer: ProblemWriter): AccessDeniedHandler =
            AccessDeniedHandler { req, res, _ ->
                writer.write(req, res, CoreErrors.PERMISSION_DENIED, "접근이 거부되었습니다")
            }
    }
}
