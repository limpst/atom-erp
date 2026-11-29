package com.atomeng.common.identity

import com.atomeng.common.core.error.CoreErrors
import com.atomeng.common.web.problem.ProblemWriter
import jakarta.servlet.FilterChain
import jakarta.servlet.ServletException
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import java.io.IOException
import org.springframework.web.filter.OncePerRequestFilter

/**
 * 보안 검토 PTL-01 — 포털 realm(atom-portal issuer · CUSTOMER 주체)은 고객 포털 API `/api/v1/ptl/` 아래 경로만 쓸 수 있다.
 * 내부 API(/api/v1/rpt · core · dem · fac · sal …)는 권한 매트릭스와 무관하게 403 `CORE-403-010`(problem+json).
 * OIDC 체인(JWT 인증 뒤)과 개발용 헤더 체인(DevHeaderAuthenticationFilter 뒤) 모두에 같은 필터를 건다.
 * 인증 없는 요청 · 내부 realm 주체는 건드리지 않는다(각 체인 규칙 · @RequirePermission 이 판정).
 */
open class PortalRealmRestrictionFilter(private val writer: ProblemWriter) : OncePerRequestFilter() {

    @Throws(ServletException::class, IOException::class)
    override fun doFilterInternal(req: HttpServletRequest, res: HttpServletResponse, chain: FilterChain) {
        val p: AtomPrincipal? = AtomAuthentication.currentPrincipal().orElse(null)
        if (p != null && isPortal(p) && !allowed(pathOf(req))) {
            writer.write(req, res, CoreErrors.PORTAL_REALM_DENIED, "고객 포털 계정은 고객 포털 API(/api/v1/ptl)만 사용할 수 있습니다")
            return
        }
        chain.doFilter(req, res)
    }

    companion object {
        /** 포털 주체에게 열린 경로 접두(끝 슬래시 포함) */
        const val PORTAL_PREFIX = "/api/v1/ptl/"

        @JvmStatic
        fun isPortal(p: AtomPrincipal): Boolean = p.realm == Role.Realm.PORTAL || p.has(Role.CUSTOMER)

        @JvmStatic
        fun allowed(path: String): Boolean =
            path.startsWith(PORTAL_PREFIX) || "/api/v1/ptl" == path || path.startsWith("/actuator/health")

        private fun pathOf(req: HttpServletRequest): String {
            val uri = req.requestURI
            val ctx: String? = req.contextPath
            return if (ctx != null && ctx.isNotEmpty() && uri.startsWith(ctx)) uri.substring(ctx.length) else uri
        }
    }
}
