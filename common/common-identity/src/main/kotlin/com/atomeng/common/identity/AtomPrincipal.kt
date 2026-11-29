package com.atomeng.common.identity

import java.nio.charset.StandardCharsets
import java.util.UUID

/**
 * 인증 주체.
 *
 * @param subject     OIDC sub
 * @param employeeId  eid 클레임 (core.employee.id) — 직원 Realm
 * @param clientOrgId cid 클레임 (고객사 core.client.id) — 포털 Realm
 * @param roles       역할 (알 수 없는 역할은 제외)
 * @param realm       INTERNAL / PORTAL
 * @param clientId    azp (erp-web, field-app, portal-web …)
 *
 * Kotlin 전환: Java record compact 생성자의 `roles = Set.copyOf(roles)` 는 Kotlin `@JvmRecord` 로 표현할 수 없어
 * 이 모듈의 생성 지점(JwtAuthConverter · DevHeaderAuthenticationFilter)이 `Set.copyOf` 로 넘긴다.
 */
@JvmRecord
data class AtomPrincipal(
    val subject: String?,
    val employeeId: UUID?,
    val clientOrgId: UUID?,
    val roles: Set<Role>,
    val realm: Role.Realm,
    val clientId: String?,
) {

    /** 멱등 키·감사 로그의 actor_id: 직원 ID, 없으면 sub 로부터 결정적 UUID(v3). */
    fun actorId(): UUID {
        if (employeeId != null) {
            return employeeId
        }
        return UUID.nameUUIDFromBytes(("sub:$subject").toByteArray(StandardCharsets.UTF_8))
    }

    fun has(role: Role): Boolean = roles.contains(role)
}
