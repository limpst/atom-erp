package com.atomeng.common.identity

import jakarta.servlet.FilterChain
import jakarta.servlet.ServletException
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import java.io.IOException
import java.util.EnumSet
import java.util.UUID
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.filter.OncePerRequestFilter

/**
 * atom.security.enabled=false 일 때만 등록되는 개발/테스트용 인증 스텁.
 * Keycloak 없이도 RBAC·행 수준 권한·멱등 키(actor 네임스페이스)를 검증할 수 있게 한다.
 * 헤더: X-Actor-Id(UUID, 필수) · X-Roles(쉼표) · X-Client-Id · X-Client-Org-Id.
 */
open class DevHeaderAuthenticationFilter : OncePerRequestFilter() {

    @Throws(ServletException::class, IOException::class)
    override fun doFilterInternal(req: HttpServletRequest, res: HttpServletResponse, chain: FilterChain) {
        val actor: String? = req.getHeader("X-Actor-Id")
        if (actor != null && actor.isNotBlank()) {
            val roles: MutableSet<Role> = EnumSet.noneOf(Role::class.java)
            val rolesHeader: String? = req.getHeader("X-Roles")
            if (rolesHeader != null) {
                rolesHeader.split(",").forEach { r -> Role.parse(r).ifPresent { roles.add(it) } }
            }
            val org: String? = req.getHeader("X-Client-Org-Id")
            val portal = roles.contains(Role.CUSTOMER)
            val principal = AtomPrincipal(
                "dev:$actor",
                if (portal) null else UUID.fromString(actor.trim()),
                if (org == null || org.isBlank()) null else UUID.fromString(org.trim()),
                java.util.Set.copyOf(roles), if (portal) Role.Realm.PORTAL else Role.Realm.INTERNAL,
                req.getHeader("X-Client-Id"),
            )
            val auth = AtomAuthentication(principal, null, roles.map { SimpleGrantedAuthority(it.authority()) })
            SecurityContextHolder.getContext().authentication = auth
        }
        chain.doFilter(req, res)
    }
}
