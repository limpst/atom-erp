package com.atomeng.erp

import com.atomeng.common.identity.StaticWebEnabledCondition
import com.atomeng.common.identity.StaticWebPaths
import org.springframework.context.annotation.Conditional
import org.springframework.context.annotation.Configuration
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.core.env.Environment
import org.springframework.core.io.Resource
import org.springframework.http.CacheControl
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer
import org.springframework.web.servlet.resource.PathResourceResolver

/**
 * Flutter web 같은-origin 서빙 (묶음 D, 2026-12-03).
 *
 * - 켜지는 조건: [StaticWebEnabledCondition] — jar 안 `static/index.html`(Gradle `-PflutterWeb=<경로>`) 또는
 *   `atom.web.spa.enabled=true` + `atom.web.spa.location`.
 * - 있는 파일은 그대로, 없는 화면 경로(`/projects/…`)는 `index.html`(SPA fallback). `/` 는 index.html 로 forward.
 * - 서버 경로(`/api` · `/actuator` …)와 확장자가 있는 없는 파일(`/x.js`)은 fallback 하지 않는다 → 404.
 * - 캐시: no-cache(재검증). Flutter web 파일 이름에 해시가 없어 새 배포가 바로 보이게 한다.
 * - 모든 경로 패턴을 Spring Boot 기본 정적 매핑보다 먼저 등록한다(@Order — Boot 는 이미 있는 패턴을 건너뛴다).
 */
@Configuration(proxyBeanMethods = false)
@Conditional(StaticWebEnabledCondition::class)
@Order(Ordered.HIGHEST_PRECEDENCE)
internal class SpaWebConfig(private val env: Environment) : WebMvcConfigurer {

    /** `/` 는 정적 자원 경로가 비어 자원 처리기가 받지 않는다 → index.html 로 forward(보안 체인은 forward 도 정적 규칙으로 통과) */
    override fun addViewControllers(registry: ViewControllerRegistry) {
        registry.addViewController("/").setViewName("forward:/index.html")
    }

    override fun addResourceHandlers(registry: ResourceHandlerRegistry) {
        registry.addResourceHandler("/**")
            .addResourceLocations(StaticWebPaths.location(env.getProperty(StaticWebPaths.LOCATION_PROPERTY)))
            .setCacheControl(CacheControl.noCache())
            .resourceChain(false)
            .addResolver(SpaFallbackResolver())
    }

    /** 있는 파일 → 그 파일, 없는 화면 경로 → index.html, 서버 경로 · 없는 자산 파일 → null(404) */
    internal class SpaFallbackResolver : PathResourceResolver() {

        override fun getResource(resourcePath: String, location: Resource): Resource? {
            if (resourcePath.isEmpty() || resourcePath == "index.html") {
                return index(location)
            }
            val found = super.getResource(resourcePath, location)
            if (found != null) {
                return found
            }
            if (StaticWebPaths.isServerPath("/$resourcePath")) {
                return null
            }
            val last = resourcePath.substringAfterLast('/')
            return if (last.contains('.')) null else index(location)
        }

        private fun index(location: Resource): Resource? {
            val r = location.createRelative("index.html")
            return if (r.exists() && r.isReadable) r else null
        }
    }
}
