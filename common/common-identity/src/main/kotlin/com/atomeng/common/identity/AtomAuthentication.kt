package com.atomeng.common.identity

import java.util.Optional
import org.springframework.security.authentication.AbstractAuthenticationToken
import org.springframework.security.core.GrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder

/** AtomPrincipal 을 담는 인증 토큰. credentials 는 JWT(운영) 또는 null(개발용 헤더 인증). */
open class AtomAuthentication(
    principal: AtomPrincipal,
    credentials: Any?,
    authorities: Collection<GrantedAuthority>?,
) : AbstractAuthenticationToken(authorities) {

    @Transient
    private val principal: AtomPrincipal = principal

    @Transient
    private val credentials: Any? = credentials

    init {
        isAuthenticated = true
    }

    override fun getPrincipal(): AtomPrincipal = principal

    override fun getCredentials(): Any? = credentials

    override fun getName(): String? = principal.subject

    companion object {
        private const val serialVersionUID = 1L

        @JvmStatic
        fun currentPrincipal(): Optional<AtomPrincipal> {
            val a = SecurityContextHolder.getContext().authentication
            val p = a?.principal
            if (p is AtomPrincipal) {
                return Optional.of(p)
            }
            return Optional.empty()
        }
    }
}
