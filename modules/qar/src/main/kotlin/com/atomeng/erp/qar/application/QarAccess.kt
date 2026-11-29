package com.atomeng.erp.qar.application

import com.atomeng.common.core.error.CoreErrors
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.identity.AtomAuthentication
import com.atomeng.common.identity.AtomPrincipal
import com.atomeng.common.identity.PermissionScope
import com.atomeng.common.identity.Role
import com.atomeng.common.identity.authz.PermissionRegistry
import com.atomeng.common.identity.authz.ProjectScopeResolver
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import org.springframework.beans.factory.ObjectProvider
import org.springframework.stereotype.Component

/**
 * 프로젝트 범위 권한 (NFR-QAR-05 ABAC). QAR API 경로에는 projectId 가 없어 `@RequirePermission` 으로 역할을 본 뒤
 * 서비스가 검토 → 프로젝트를 찾아 범위를 확인한다(RptAccess 와 같은 규칙: PROJECT = 투입 인원, ALL = 통과).
 */
@Component
class QarAccess(
    private val registry: PermissionRegistry,
    private val scopes: ObjectProvider<ProjectScopeResolver>,
    private val clock: Clock,
) {

    fun requireProject(permission: String, projectId: UUID?) {
        val p: AtomPrincipal = AtomAuthentication.currentPrincipal().orElse(null)
            ?: return   // 이벤트 · 스케줄러(시스템 실행)
        val scope: PermissionScope = registry.scopeFor(p.roles, permission)
            .orElseThrow { DomainException(CoreErrors.PERMISSION_DENIED, "권한 없음: $permission") }
        val allowed = when (scope) {
            PermissionScope.PROJECT -> {
                val r: ProjectScopeResolver? = scopes.getIfAvailable()
                val eid = p.employeeId
                r != null && eid != null && projectId != null && r.isMember(eid, projectId, LocalDate.now(clock.withZone(SEOUL)))
            }
            PermissionScope.CLIENT -> false
            else -> true
        }
        if (!allowed) {
            throw DomainException(CoreErrors.OUT_OF_PROJECT_SCOPE, "프로젝트 범위 밖 접근")
        }
    }

    fun roles(): Set<Role> = AtomAuthentication.currentPrincipal().map { it.roles }.orElse(setOf())

    fun has(r: Role): Boolean = roles().contains(r)

    private companion object {
        val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")
    }
}
