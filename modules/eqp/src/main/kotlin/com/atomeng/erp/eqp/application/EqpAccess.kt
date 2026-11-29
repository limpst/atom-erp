package com.atomeng.erp.eqp.application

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
import java.util.Optional
import java.util.UUID
import org.springframework.beans.factory.ObjectProvider
import org.springframework.stereotype.Component

/**
 * EQP 행 수준 범위 검사 (보안 검토 EQP-01 · EQP-03 · EQP-04). 예약 · 반출 요청 본문의 projectId 는
 * `@RequirePermission(projectIdParam)` 로 읽을 수 없어 컨트롤러는 `scopeCheckedInService = true` 이고, 서비스가 여기서
 * RequirePermissionAspect 와 같은 규칙(ALL 통과 · PROJECT = 기준일 투입 인원 · 그 밖 거부)으로 확인한다.
 * 인증 주체가 없으면(스케줄러 · 이벤트 · 서비스 직접 호출) 검사하지 않는다 — 권한 검사는 웹 경계에서.
 */
@Component
class EqpAccess(
    private val registry: PermissionRegistry,
    private val scopes: ObjectProvider<ProjectScopeResolver>,
    private val clock: Clock,
) {

    /** 현재 웹 요청 주체(없으면 시스템 실행) */
    fun principal(): Optional<AtomPrincipal> = AtomAuthentication.currentPrincipal()

    /** permission 의 범위가 ALL 이거나, PROJECT 이면 호출자가 기준일에 projectId 에 투입되어 있어야 한다 */
    fun requireProject(permission: String?, projectId: UUID?) {
        val p = principal().orElse(null) ?: return
        if (!allowed(p, permission, projectId)) {
            throw DomainException(CoreErrors.OUT_OF_PROJECT_SCOPE,
                "프로젝트 범위 밖 접근($permission) — 해당 프로젝트에 투입된 인원만 가능합니다")
        }
    }

    /** [requireProject] 와 같은 판정을 예외 없이 */
    fun allowed(p: AtomPrincipal, permission: String?, projectId: UUID?): Boolean {
        // permission 이 null 이면 Java 판도 등록표에 없어 empty 였다 — 같은 결과
        val scope = permission?.let { registry.scopeFor(p.roles, it).orElse(null) } ?: return false
        return when (scope) {
            PermissionScope.ALL -> true
            PermissionScope.PROJECT -> projectId != null && p.employeeId != null && member(p.employeeId, projectId)
            else -> false
        }
    }

    fun member(employeeId: UUID?, projectId: UUID?): Boolean {
        val r = scopes.getIfAvailable()
        // null id 는 Java 판에서 SQL 행 없음 → false 였다 — 같은 결과
        return r != null && employeeId != null && projectId != null && r.isMember(employeeId, projectId, LocalDate.now(clock.withZone(EquipmentService.SEOUL)))
    }

    fun hasRole(role: Role?): Boolean = role != null && principal().map { p -> p.has(role) }.orElse(false)
}
