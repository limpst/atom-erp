package com.atomeng.common.identity.authz

import com.atomeng.common.core.error.CoreErrors
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.identity.AtomAuthentication
import com.atomeng.common.identity.AtomPrincipal
import com.atomeng.common.identity.PermissionScope
import com.atomeng.common.identity.authz.ScopeResolver.ScopeTarget
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import org.aspectj.lang.JoinPoint
import org.aspectj.lang.annotation.Aspect
import org.aspectj.lang.annotation.Before
import org.aspectj.lang.reflect.MethodSignature
import org.springframework.beans.factory.BeanFactory
import org.springframework.beans.factory.ObjectProvider
import org.springframework.core.annotation.Order

/**
 * [RequirePermission] 검사 (00-IMPL Step 4, 보안 검토 CMN-05 로 실패하는 쪽으로 닫음).
 * - 인증 없음 → 401 CORE-401-001
 * - 역할에 권한 없음 → 403 CORE-403-001
 * - scope=ALL → 통과
 * - scope=PROJECT/CLIENT/SELF:
 *   - `projectIdParam` → 투입(PROJECT) · 발주 고객(CLIENT) 확인. SELF 는 프로젝트로 판정할 수 없어 거부
 *   - `scopeResolver` → 자원을 판정 대상으로 해석해 PROJECT = 투입(프로젝트 없으면 소유자 본인),
 *     CLIENT = 소유 고객사, SELF = 소유 직원 본인. 자원이 없으면 404 CORE-404-001
 *   - `scopeCheckedInService=true` → 역할만 보고 통과(서비스가 행을 읽은 뒤 검사)
 *   - **그 밖에는 403 CORE-403-002** — 예전에는 조용히 ALL 로 넓어졌다(CMN-05)
 *
 * 메서드 실행 전에 거부하므로 업무 로직·감사 로그는 실행되지 않는다.
 */
@Aspect
@Order(10)
open class RequirePermissionAspect(
    private val registry: PermissionRegistry,
    private val scopes: ObjectProvider<ProjectScopeResolver>,
    private val beans: BeanFactory,
    private val clock: Clock,
) {

    @Before("@annotation(rp)")
    open fun check(jp: JoinPoint, rp: RequirePermission) {
        val p: AtomPrincipal = AtomAuthentication.currentPrincipal()
            .orElseThrow { DomainException(CoreErrors.UNAUTHENTICATED, "인증이 필요합니다") }
        val scope: PermissionScope = registry.scopeFor(p.roles, rp.value)
            .orElseThrow { DomainException(CoreErrors.PERMISSION_DENIED, "권한 없음: " + rp.value) }
        if (scope == PermissionScope.ALL) {
            return
        }
        val allowed: Boolean
        if (rp.projectIdParam.isNotEmpty()) {
            allowed = scope != PermissionScope.SELF &&
                allowed(p, scope, ScopeTarget.project(extractUuid(jp, rp.projectIdParam)))
        } else if (rp.scopeResolver != ScopeResolver.None::class) {
            val key = extractArg(jp, rp.resourceParam)
            val target: ScopeTarget = beans.getBean(rp.scopeResolver.java).resolve(key)
                .orElseThrow { DomainException(CoreErrors.NOT_FOUND, "대상을 찾을 수 없습니다") }
            allowed = allowed(p, scope, target)
        } else if (rp.scopeCheckedInService) {
            return
        } else {
            throw DomainException(
                CoreErrors.OUT_OF_PROJECT_SCOPE,
                "범위(" + scope + ")를 판정할 수 없는 엔드포인트입니다: " + rp.value,
            )
        }
        if (!allowed) {
            throw DomainException(CoreErrors.OUT_OF_PROJECT_SCOPE, "프로젝트 범위 밖 접근")
        }
    }

    private fun allowed(p: AtomPrincipal, scope: PermissionScope, t: ScopeTarget): Boolean =
        when (scope) {
            PermissionScope.PROJECT -> {
                val employeeId = p.employeeId
                val projectId = t.projectId
                if (employeeId == null) {
                    false
                } else if (projectId == null) {
                    t.ownerEmployeeId != null && t.ownerEmployeeId == employeeId
                } else {
                    val r = resolver()
                    r.isMember(employeeId, projectId, LocalDate.now(clock.withZone(SEOUL)))
                }
            }
            PermissionScope.CLIENT -> {
                val clientOrgId = p.clientOrgId
                if (clientOrgId == null) {
                    false
                } else {
                    val projectId = t.projectId
                    val client: UUID? = t.clientOrgId
                        ?: if (projectId == null) null else resolver().clientOf(projectId).orElse(null)
                    clientOrgId == client
                }
            }
            PermissionScope.SELF -> p.employeeId != null && t.ownerEmployeeId == p.employeeId
            PermissionScope.ALL -> true
        }

    private fun resolver(): ProjectScopeResolver =
        scopes.getIfAvailable()
            ?: throw DomainException(CoreErrors.OUT_OF_PROJECT_SCOPE, "프로젝트 범위 판정기가 없습니다")

    private companion object {
        val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")

        fun extractUuid(jp: JoinPoint, name: String): UUID {
            val v = extractArg(jp, name)
            if (v is UUID) {
                return v
            }
            throw IllegalStateException(
                "@RequirePermission projectIdParam '" + name + "' (UUID) 을 찾을 수 없음: " + jp.signature.toShortString(),
            )
        }

        fun extractArg(jp: JoinPoint, name: String): Any {
            val sig = jp.signature as MethodSignature
            val names = sig.parameterNames
            val args = jp.args
            for (i in names.indices) {
                if (names[i] == name) {
                    return args[i] ?: throw DomainException(CoreErrors.VALIDATION_FAILED, "$name 가 필요합니다")
                }
            }
            throw IllegalStateException("@RequirePermission 파라미터 '" + name + "' 을 찾을 수 없음: " + sig.toShortString())
        }
    }
}
