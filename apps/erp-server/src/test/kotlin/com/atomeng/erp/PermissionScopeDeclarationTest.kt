package com.atomeng.erp

import com.atomeng.common.identity.PermissionScope
import com.atomeng.common.identity.Role
import com.atomeng.common.identity.authz.PermissionRegistry
import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.common.identity.authz.ScopeResolver
import com.atomeng.erp.support.IntegrationTestBase
import java.lang.reflect.Parameter
import java.util.TreeSet
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.context.ApplicationContext
import org.springframework.core.annotation.AnnotatedElementUtils
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping

/**
 * 보안 검토 CMN-05 — 실패하는 쪽으로 닫힌 권한 선언 전수 검사.
 * 어떤 역할에든 ALL 이 아닌 범위(PROJECT · CLIENT · SELF)로 부여된 권한을 쓰는 컨트롤러 메서드는
 * projectIdParam · scopeResolver · scopeCheckedInService 중 하나를 반드시 선언해야 한다.
 * (권한 범위는 실제 마이그레이션 시드를 읽은 PermissionRegistry 에서 가져온다.)
 */
class PermissionScopeDeclarationTest : IntegrationTestBase() {

    // SAL-05 결정(V0042): PM 의 sal:opportunity:read · eqp:equipment:read 는 ALL, 수정 · 등록 권한은 삭제 →
    // 예전 "판정 수단 없이 실패하는 쪽으로 닫힌" 12개 엔드포인트(FAIL_CLOSED_PENDING_POLICY)는 더 이상 없다. 예외 목록 없음.

    @Autowired
    lateinit var registry: PermissionRegistry

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    lateinit var mapping: RequestMappingHandlerMapping

    @Autowired
    lateinit var ctx: ApplicationContext

    @Test
    @DisplayName("CMN-05: non-ALL 권한을 쓰는 모든 엔드포인트는 범위 판정 수단을 선언한다")
    fun everyNonAllEndpointDeclaresScopeCheck() {
        val violations = ArrayList<String>()
        var checked = 0
        var nonAll = 0
        for (e in mapping.handlerMethods.entries) {
            val m = e.value.method
            val rp = AnnotatedElementUtils.findMergedAnnotation(m, RequirePermission::class.java)
            if (rp == null || m.declaringClass.packageName.startsWith("com.atomeng.erp.support")) {
                continue
            }
            checked++
            val scopes = TreeSet<PermissionScope>()
            for (r in Role.values()) {
                val s: PermissionScope? = registry.permissionsOf(r)[rp.value]
                if (s != null && s != PermissionScope.ALL) {
                    scopes.add(s)
                }
            }
            if (scopes.isEmpty()) {
                continue
            }
            nonAll++
            val where = m.declaringClass.simpleName + "#" + m.name + " " + rp.value + " " + scopes
            val declared = rp.projectIdParam.isNotEmpty() ||
                rp.scopeResolver.java != ScopeResolver.None::class.java ||
                rp.scopeCheckedInService
            if (!declared) {
                violations.add(where)
                continue
            }
            val params = m.parameters.map(Parameter::getName)
            if (rp.projectIdParam.isNotEmpty() && !params.contains(rp.projectIdParam)) {
                violations.add(where + " — projectIdParam 없음: " + rp.projectIdParam)
            }
            if (rp.scopeResolver.java != ScopeResolver.None::class.java) {
                if (!params.contains(rp.resourceParam)) {
                    violations.add(where + " — resourceParam 없음: " + rp.resourceParam)
                }
                if (ctx.getBeanNamesForType(rp.scopeResolver.java).size != 1) {
                    violations.add(where + " — 해석기 bean 없음: " + rp.scopeResolver.java.simpleName)
                }
            }
        }
        violations.sortWith(Comparator.naturalOrder())
        violations.forEach { v -> println("[CMN-05] $v") }
        assertThat(checked).`as`("@RequirePermission 엔드포인트 수").isGreaterThan(200)
        assertThat(nonAll).isGreaterThan(50)
        assertThat(violations).`as`("범위 판정 수단이 없는 non-ALL 엔드포인트").isEmpty()
    }
}
