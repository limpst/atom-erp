package com.atomeng.common.identity

import java.net.URL
import java.util.EnumSet
import java.util.UUID
import org.springframework.core.convert.converter.Converter
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.oauth2.jwt.Jwt

/**
 * Keycloak JWT → AtomAuthentication (00-IMPL Step 4). 클레임 규약:
 * roles(realm 역할 목록), eid(직원 ID), cid(고객사 ID, 포털), azp(클라이언트), iss(…/atom-portal 이면 PORTAL).
 */
open class JwtAuthConverter : Converter<Jwt, AtomAuthentication> {

    override fun convert(jwt: Jwt): AtomAuthentication {
        val rawRoles: List<String> = jwt.getClaimAsStringList("roles") ?: java.util.List.of()
        val roles: MutableSet<Role> = EnumSet.noneOf(Role::class.java)
        rawRoles.forEach { r -> Role.parse(r).ifPresent { roles.add(it) } }
        val iss: URL? = jwt.issuer
        val issuer = iss?.toString() ?: ""
        val realm = if (issuer.endsWith("/atom-portal")) Role.Realm.PORTAL else Role.Realm.INTERNAL
        // 포털 토큰에 내부 역할이 섞여 와도 무시한다(포털 토큰으로 내부 API 호출 시 403 — 00-IMPL Step 4 DoD)
        roles.removeIf { it.realm() != realm }
        val principal = AtomPrincipal(
            jwt.subject,
            uuidClaim(jwt, "eid"),
            uuidClaim(jwt, "cid"),
            java.util.Set.copyOf(roles),
            realm,
            jwt.getClaimAsString("azp"),
        )
        val authorities = roles.map { SimpleGrantedAuthority(it.authority()) }
        return AtomAuthentication(principal, jwt, authorities)
    }

    private companion object {
        fun uuidClaim(jwt: Jwt, name: String): UUID? {
            val v: String? = jwt.getClaimAsString(name)
            if (v == null || v.isBlank()) {
                return null
            }
            return try {
                UUID.fromString(v)
            } catch (e: IllegalArgumentException) {
                null
            }
        }
    }
}
