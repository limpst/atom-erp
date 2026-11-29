package com.atomeng.common.identity.authz

import com.atomeng.common.identity.PermissionScope
import com.atomeng.common.identity.Role
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.EnumMap
import java.util.Optional
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowCallbackHandler

/**
 * 역할 → 권한 매핑 캐시 (core.role_permission, 설계 8.3-1). 10분 TTL, refresh() 로 즉시 무효화.
 */
open class PermissionRegistry(private val jdbc: JdbcTemplate, private val clock: Clock) {

    @Volatile
    private var cache: Map<Role, Map<String, PermissionScope>> = java.util.Map.of()

    @Volatile
    private var loadedAt: Instant = Instant.EPOCH

    /** 주어진 역할들이 permission 을 가지면 가장 넓은 범위를 반환. */
    open fun scopeFor(roles: Collection<Role>, permission: String): Optional<PermissionScope> {
        val snapshot = snapshot()
        var best: PermissionScope? = null
        for (r in roles) {
            val s = snapshot.getOrDefault(r, java.util.Map.of())[permission]
            if (s != null) {
                best = s.widest(best)
            }
        }
        return Optional.ofNullable(best)
    }

    open fun permissionsOf(role: Role): Map<String, PermissionScope> = snapshot().getOrDefault(role, java.util.Map.of())

    @Synchronized
    open fun refresh() {
        val m: MutableMap<Role, MutableMap<String, PermissionScope>> = EnumMap(Role::class.java)
        jdbc.query(
            "SELECT role, permission, scope FROM core.role_permission",
            RowCallbackHandler { rs ->
                val permission = rs.getString("permission")
                val scope = PermissionScope.valueOf(rs.getString("scope"))
                Role.parse(rs.getString("role")).ifPresent { role ->
                    m.computeIfAbsent(role) { HashMap() }[permission] = scope
                }
            },
        )
        cache = m
        loadedAt = clock.instant()
    }

    private fun snapshot(): Map<Role, Map<String, PermissionScope>> {
        if (loadedAt.plus(TTL).isBefore(clock.instant()) || cache.isEmpty()) {
            refresh()
        }
        return cache
    }

    private companion object {
        val TTL: Duration = Duration.ofMinutes(10)
    }
}
