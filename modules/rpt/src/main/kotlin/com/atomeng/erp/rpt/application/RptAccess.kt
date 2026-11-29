package com.atomeng.erp.rpt.application

import com.atomeng.common.core.error.CoreErrors
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.identity.AtomAuthentication
import com.atomeng.common.identity.PermissionScope
import com.atomeng.common.identity.authz.PermissionRegistry
import com.atomeng.common.identity.authz.ProjectScopeResolver
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import org.springframework.beans.factory.ObjectProvider
import org.springframework.stereotype.Component

/**
 * 프로젝트 범위 권한 (설계 06 NFR-RPT-06 ABAC, 8.2 ◐). 리비전 API 는 경로에 projectId 가 없어
 * `@RequirePermission` 으로 역할을 본 뒤, 서비스가 리비전 → 보고서 → 프로젝트를 찾아 여기서 범위를 확인한다
 * (RequirePermissionAspect 와 같은 규칙: PROJECT = 투입 인원, CLIENT = 발주처 소속, ALL/SELF = 통과).
 */
@Component
class RptAccess(
    private val registry: PermissionRegistry,
    private val scopes: ObjectProvider<ProjectScopeResolver>,
    private val clock: Clock,
) {

    /**
     * 호출자의 이 권한 범위가 CLIENT(포털 고객) 인가. SEC-RPT-02: 고객에게는 발행(PUBLISHED · DELIVERED · SUPERSEDED)
     * 리비전만 보여야 한다 — 초안 · 검토 중 렌더 · 등급 결정 근거 · 편집자 정보는 내부 자료.
     */
    fun isClientScope(permission: String): Boolean {
        val p = AtomAuthentication.currentPrincipal().orElse(null) ?: return false
        return registry.scopeFor(p.roles, permission).map { s -> s == PermissionScope.CLIENT }.orElse(false)
    }

    fun requireProject(permission: String, projectId: UUID?) {
        val p = AtomAuthentication.currentPrincipal().orElse(null)
            ?: return   // 이벤트 리스너 · 배치(시스템 실행) — 권한 검사는 웹 경계에서
        val scope = registry.scopeFor(p.roles, permission)
            .orElseThrow { DomainException(CoreErrors.PERMISSION_DENIED, "권한 없음: $permission") }
        val allowed = when (scope) {
            PermissionScope.PROJECT -> {
                val r = scopes.getIfAvailable()
                r != null && p.employeeId != null
                    && r.isMember(p.employeeId, projectId, LocalDate.now(clock.withZone(SEOUL)))
            }
            PermissionScope.CLIENT -> {
                val r = scopes.getIfAvailable()
                r != null && p.clientOrgId != null
                    && r.clientOf(projectId).map { c -> p.clientOrgId == c }.orElse(false)
            }
            else -> true
        }
        if (!allowed) {
            throw DomainException(CoreErrors.OUT_OF_PROJECT_SCOPE, "프로젝트 범위 밖 접근")
        }
    }

    private companion object {
        val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")
    }
}
