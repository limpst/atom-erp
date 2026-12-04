package com.atomeng.erp

import com.atomeng.common.core.error.CoreErrors
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.identity.AtomAuthentication
import com.atomeng.common.identity.AtomPrincipal
import com.atomeng.common.identity.PermissionScope
import com.atomeng.common.identity.Role
import com.atomeng.common.identity.authz.PermissionRegistry
import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.erp.support.IntegrationTestBase
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.lang.reflect.Parameter
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.util.TreeMap
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.core.annotation.AnnotatedElementUtils
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.MvcResult
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMethod
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.method.HandlerMethod
import org.springframework.web.servlet.mvc.method.RequestMappingInfo
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping

/**
 * 보안 점검 2026-12-04(묶음 AD) — 모든 컨트롤러 엔드포인트 권한 우회 전수 시험(운영 보안 체인 atom.security.enabled=true).
 * 엔드포인트는 Spring [RequestMappingHandlerMapping] 에서 자동으로 모은다(새 엔드포인트도 자동 포함).
 *
 * 1. 토큰 없음 → 401 (모든 /api 엔드포인트)
 * 2. 그 권한이 없는 역할(표본: 권한이 없는 첫 역할) → 403. 요청 바인딩(본문 검증 · 필수 파라미터)이 aspect 보다 먼저 400 을 내는
 *    엔드포인트는 같은 주체로 컨트롤러 proxy 메서드를 직접 불러 aspect 가 403(CORE-403-001)으로 막는지 확인한다.
 * 3. 범위 밖(투입 안 된 직원 · 다른 고객사) — 그 권한을 PROJECT · CLIENT · SELF 범위로 가진 역할 → 403/404.
 *    프로젝트 id 자리는 실제로 있는 남의 프로젝트, 그 밖의 자원 id 는 없는 id. 2xx 가 나오면 위반(목록 · 수신함처럼 호출자 범위로
 *    거르는 엔드포인트는 [OUTSIDER_2XX_REVIEWED] 에 이유와 함께 적는다).
 * 4. @RequirePermission 이 없는 /api 엔드포인트 → 위반.
 *
 * 기존 [PermissionScopeDeclarationTest](선언 검사) · [PermissionFailClosedTest](aspect 동작 · 프로브)의 빈 곳 — 실제 엔드포인트를
 * HTTP 로 부르는 부분 — 을 채운다. 합성 데이터만 쓴다.
 */
@TestPropertySource(
    properties = [
        "atom.security.enabled=true",
        "atom.fcd.token-hmac.v1=test-only-oidc-mode-hmac-key-0123456789abcdef",
    ],
)
class EndpointAuthorizationSweepTest : IntegrationTestBase() {

    @Autowired
    lateinit var registry: PermissionRegistry

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    lateinit var mapping: RequestMappingHandlerMapping

    /** 엔드포인트 1개(메서드 · 경로 패턴 · 처리 메서드) */
    data class Endpoint(val method: HttpMethod, val pattern: String, val handler: HandlerMethod) {
        val rp: RequirePermission? = AnnotatedElementUtils.findMergedAnnotation(handler.method, RequirePermission::class.java)
        val where: String get() = "$method $pattern (${handler.beanType.simpleName}#${handler.method.name})"
        val portal: Boolean get() = pattern.startsWith("/api/v1/ptl/")
    }

    @Test
    @DisplayName("SEC-AD-01: 모든 /api 엔드포인트 — 토큰 없음 401 · 권한 없는 역할 403 · 범위 밖 403/404 · @RequirePermission 누락 0")
    fun sweep() {
        val endpoints = endpoints()
        assertThat(endpoints.size).`as`("엔드포인트 수").isGreaterThan(300)
        val violations = ArrayList<String>()
        val stats = TreeMap<String, Int>()
        fun count(k: String) {
            stats.merge(k, 1) { a, b -> a + b }
        }

        // 남의 프로젝트(범위 밖 시험의 프로젝트 id) — 합성 고객 · 프로젝트, 아무도 투입하지 않는다
        val client = createClientAs(actor(), "합성발주처-sweep-" + UUID.randomUUID())
        val otherProject = createProject(client)
        // 범위 밖 고객(CUSTOMER)의 소속 고객사 — 실제로 있는 다른 고객사(없는 고객사면 포털 접근 기록 FK 로 409 가 난다)
        val outsiderOrg = createClientAs(actor(), "합성발주처-sweep-외부-" + UUID.randomUUID())

        for (e in endpoints) {
            // 1) 토큰 없음 → 401
            val anon = perform(e, null) { UUID.randomUUID() }
            if (anon.response.status == 401) count("A 401") else violations.add("[토큰 없음 ${anon.response.status}] ${e.where}")

            val rp = e.rp
            if (rp == null) {
                violations.add("[@RequirePermission 없음] ${e.where}")
                continue
            }
            // 2) 권한 없는 역할 → 403
            val denied = roleWithout(rp.value, e.portal)
            if (denied == null) {
                count("B 표본 역할 없음(모든 역할이 이 권한을 가짐)")
            } else {
                val r = perform(e, principal(denied, UUID.randomUUID(), UUID.randomUUID())) { UUID.randomUUID() }
                when (val s = r.response.status) {
                    403 -> count("B 403 HTTP")
                    400, 415, 422 -> {
                        // 바인딩이 aspect 보다 먼저 거절 — proxy 를 직접 불러 aspect 판정 확인
                        val code = invokeDirect(e, principal(denied, UUID.randomUUID(), UUID.randomUUID()), mapOf())
                        if (code == CoreErrors.PERMISSION_DENIED) {
                            count("B 403 직접 호출(HTTP $s 바인딩 먼저)")
                        } else {
                            violations.add("[권한 없는 역할 $denied → HTTP $s · 직접 호출 $code] ${e.where} ${rp.value}")
                        }
                    }
                    else -> violations.add("[권한 없는 역할 $denied → $s] ${e.where} ${rp.value} ${body(r)}")
                }
            }

            // 3) 범위 밖 → 403/404
            val scoped = roleWithNarrowScope(rp.value, e.portal) ?: continue
            val (role, scope) = scoped
            val outsider = principal(role, UUID.randomUUID(), outsiderOrg)
            val projectParams = projectParamNames(e, rp)
            val r = perform(e, outsider) { name -> if (name in projectParams) otherProject else UUID.randomUUID() }
            val s = r.response.status
            when {
                s == 403 || s == 404 -> count("C $scope $s")
                s == 400 || s == 415 || s == 422 -> {
                    if (rp.scopeCheckedInService) {
                        count("C $scope 입력 거절 $s(서비스 검사 — 합성 입력으로는 확인 불가)")
                    } else {
                        val args = HashMap<String, Any?>()
                        projectParams.forEach { args[it] = otherProject }
                        if (rp.resourceParam.isNotEmpty()) {
                            args[rp.resourceParam] = UUID.randomUUID()
                        }
                        val code = invokeDirect(e, outsider, args)
                        if (code == CoreErrors.OUT_OF_PROJECT_SCOPE || code == CoreErrors.NOT_FOUND) {
                            count("C $scope 직접 호출 $code")
                        } else {
                            violations.add("[범위 밖 $role($scope) → HTTP $s · 직접 호출 $code] ${e.where} ${rp.value}")
                        }
                    }
                }
                s in 200..299 && OUTSIDER_2XX_REVIEWED.containsKey("${e.method} ${e.pattern}") ->
                    count("C $scope 2xx(검토됨 — 호출자 범위로 거름)")
                else -> violations.add("[범위 밖 $role($scope) → $s] ${e.where} ${rp.value} ${body(r)}")
            }
        }
        println("[SEC-AD-01] 엔드포인트 ${endpoints.size}개")
        stats.forEach { (k, v) -> println("[SEC-AD-01] $k: $v") }
        violations.sort()
        violations.forEach { println("[SEC-AD-01] 위반 $it") }
        assertThat(violations).`as`("권한 우회 의심 엔드포인트").isEmpty()
        assertThat(stats.getOrDefault("A 401", 0)).isEqualTo(endpoints.size)
    }

    // ------------------------------------------------------------------ 엔드포인트 · 요청 만들기

    private fun endpoints(): List<Endpoint> {
        val out = ArrayList<Endpoint>()
        for ((info, hm) in mapping.handlerMethods) {
            val pkg = hm.beanType.packageName
            if (pkg.startsWith("com.atomeng.erp.support") || pkg.startsWith("org.springframework")) {
                continue   // 시험 프로브 · Spring 기본(BasicErrorController)
            }
            for (p in patterns(info)) {
                if (!p.startsWith("/api/")) {
                    continue
                }
                val methods = info.methodsCondition.methods.ifEmpty { setOf(RequestMethod.GET) }
                methods.forEach { m -> out.add(Endpoint(HttpMethod.valueOf(m.name), p, hm)) }
            }
        }
        out.sortWith(compareBy({ it.pattern }, { it.method.name() }))
        return out
    }

    private fun patterns(info: RequestMappingInfo): Set<String> = info.patternValues

    /** 경로 변수 · 요청 파라미터를 형에 맞는 합성 값으로 채운 요청. UUID 자리는 [uuidFor](이름) 로 정한다 */
    private fun perform(e: Endpoint, p: AtomPrincipal?, uuidFor: (String) -> UUID): MvcResult {
        val params = e.handler.method.parameters
        val pathTypes = HashMap<String, Parameter>()
        for (x in params) {
            val pv = x.getAnnotation(PathVariable::class.java) ?: continue
            pathTypes[pv.name.ifEmpty { pv.value }.ifEmpty { x.name }] = x
        }
        val url = VAR.replace(e.pattern) { m ->
            val name = m.groupValues[1]
            when {
                name.startsWith("*") -> "x"
                else -> {
                    val x = pathTypes[name]
                    if (x == null) "x" else sample(x.type, name, uuidFor) ?: "x"
                }
            }
        }.replace("/**", "/x")
        var b: MockHttpServletRequestBuilder = request(e.method, url)
            .header("If-Match", "\"0\"")
        var hasBody = false
        for (x in params) {
            val rq = x.getAnnotation(RequestParam::class.java)
            if (rq != null) {
                val name = rq.name.ifEmpty { rq.value }.ifEmpty { x.name }
                sample(x.type, name, uuidFor)?.let { b = b.param(name, it) }
            }
            if (x.isAnnotationPresent(RequestBody::class.java)) {
                hasBody = true
            }
        }
        if (hasBody) {
            b = b.contentType(MediaType.APPLICATION_JSON).content("{}")
        }
        if (p != null) {
            b = b.with(authentication(AtomAuthentication(p, null, p.roles.map { SimpleGrantedAuthority(it.authority()) })))
        }
        return mvc.perform(b).andReturn()
    }

    /**
     * 컨트롤러 proxy 메서드를 [p] 로 직접 부른다(HTTP 바인딩 없이 aspect 만). 인자는 [named] 에 있으면 그 값, 아니면 null · 0.
     * 반환 = DomainException 코드(aspect 가 막음) 또는 "통과:<예외 · 결과>"(막지 않음 — 위반 판정용).
     */
    private fun invokeDirect(e: Endpoint, p: AtomPrincipal, named: Map<String, Any?>): String {
        val hm = e.handler.createWithResolvedBean()
        val m: Method = hm.method
        val args = m.parameters.map { x ->
            if (named.containsKey(x.name)) {
                val v = named[x.name]
                if (v is UUID && x.type == String::class.java) v.toString() else v
            } else {
                defaultOf(x.type)
            }
        }.toTypedArray()
        val ctx = SecurityContextHolder.createEmptyContext()
        ctx.authentication = AtomAuthentication(p, null, p.roles.map { SimpleGrantedAuthority(it.authority()) })
        SecurityContextHolder.setContext(ctx)
        try {
            m.invoke(hm.bean, *args)
            return "통과:결과"
        } catch (ex: InvocationTargetException) {
            val c = ex.targetException
            return if (c is DomainException) c.code() else "통과:" + c.javaClass.simpleName
        } finally {
            SecurityContextHolder.clearContext()
        }
    }

    /** 이 권한이 아예 없는 표본 역할(포털 경로는 CUSTOMER 만 — 내부 역할은 체인이 먼저 403) */
    private fun roleWithout(permission: String, portal: Boolean): Role? =
        (if (portal) listOf(Role.CUSTOMER) else INTERNAL_ORDER).firstOrNull { registry.permissionsOf(it)[permission] == null }

    /** 이 권한을 ALL 이 아닌 범위로 가진 역할(포털 경로는 CUSTOMER 만) */
    private fun roleWithNarrowScope(permission: String, portal: Boolean): Pair<Role, PermissionScope>? {
        for (r in if (portal) listOf(Role.CUSTOMER) else INTERNAL_ORDER) {
            val s = registry.permissionsOf(r)[permission] ?: continue
            if (s != PermissionScope.ALL) {
                return r to s
            }
        }
        return null
    }

    /** 범위 밖 시험에서 "남의 프로젝트" id 를 넣을 자리: projectIdParam + 이름에 project 가 든 UUID 경로 변수 · 파라미터 */
    private fun projectParamNames(e: Endpoint, rp: RequirePermission): Set<String> {
        val out = HashSet<String>()
        if (rp.projectIdParam.isNotEmpty()) {
            out.add(rp.projectIdParam)
        }
        for (x in e.handler.method.parameters) {
            if (x.type == UUID::class.java && x.name.contains("project", ignoreCase = true)) {
                out.add(x.name)
                x.getAnnotation(PathVariable::class.java)?.let { a -> out.add(a.name.ifEmpty { a.value }) }
                x.getAnnotation(RequestParam::class.java)?.let { a -> out.add(a.name.ifEmpty { a.value }) }
            }
        }
        // 경로 변수 이름이 projectIdParam 과 다를 때(@PathVariable("id") projectId) 도 잡는다
        val byParam = e.handler.method.parameters.firstOrNull { it.name == rp.projectIdParam }
        byParam?.getAnnotation(PathVariable::class.java)?.let { a -> out.add(a.name.ifEmpty { a.value }) }
        out.remove("")
        return out
    }

    private fun principal(role: Role, employee: UUID, clientOrg: UUID): AtomPrincipal =
        if (role == Role.CUSTOMER) {
            AtomPrincipal("synthetic-sweep", null, clientOrg, setOf(role), Role.Realm.PORTAL, "erp-portal")
        } else {
            AtomPrincipal("synthetic-sweep", employee, null, setOf(role), Role.Realm.INTERNAL, "erp-web")
        }

    private fun createProject(clientId: UUID): UUID {
        val auth = AtomAuthentication(principal(Role.SALES, actor(), UUID.randomUUID()), null,
            listOf(SimpleGrantedAuthority(Role.SALES.authority())))
        val r = mvc.perform(postJson("/api/v1/core/projects",
            "{\"name\":\"합성 sweep 프로젝트\",\"serviceType\":\"PRECISE_INSP\",\"clientId\":\"$clientId\"}")
            .with(authentication(auth))).andReturn()
        check(r.response.status == 201) { r.response.contentAsString }
        return UUID.fromString(json(r).get("id").asText())
    }

    /** OIDC 모드에서는 헤더 인증이 꺼져 있어 IntegrationTestBase.createClient(헤더)를 쓸 수 없다 — 같은 요청을 인증 주체로 */
    private fun createClientAs(actor: UUID, name: String): UUID {
        val auth = AtomAuthentication(principal(Role.SALES, actor, UUID.randomUUID()), null,
            listOf(SimpleGrantedAuthority(Role.SALES.authority())))
        val r = mvc.perform(postJson("/api/v1/core/clients", "{\"name\":\"$name\",\"clientType\":\"PRIVATE\"}")
            .with(authentication(auth))).andReturn()
        check(r.response.status == 201) { r.response.contentAsString }
        return UUID.fromString(json(r).get("id").asText())
    }

    private fun body(r: MvcResult): String = r.response.contentAsString.take(200)

    companion object {
        /** 표본 역할 순서(권한이 적은 역할부터) — CUSTOMER 는 포털 경로에서만 */
        private val INTERNAL_ORDER: List<Role> = listOf(Role.LABELER, Role.EMPLOYEE, Role.SALES, Role.ENG, Role.AUDITOR,
            Role.FIN, Role.QA, Role.ADMIN, Role.PM, Role.EXEC, Role.SYSADMIN)

        private val VAR = Regex("\\{([^}:]+)(?::[^}]*)?}")

        /**
         * 범위 밖 주체에게 2xx 를 돌려도 되는 엔드포인트(사람이 검토함) — 응답이 호출자 범위 안의 행만 담는 목록 · 수신함.
         * 키 = "메서드 경로 패턴", 값 = 이유. 새로 2xx 가 나오는 엔드포인트는 검토 뒤 여기에 적는다.
         */
        @JvmField
        val OUTSIDER_2XX_REVIEWED: Map<String, String> = mapOf(
            "GET /api/v1/ptl/me" to "호출자 자신의 고객사 id · 주체 id 만 돌려준다",
            "GET /api/v1/ptl/buildings" to "포털 목록 — RLS(customer_id = 호출자 고객사)로 자기 고객사 행만",
            "GET /api/v1/ptl/downloads" to "포털 목록 — RLS 로 자기 고객사 행만",
            "GET /api/v1/ptl/inspection-schedule" to "포털 목록 — RLS 로 자기 고객사 행만",
            "GET /api/v1/ptl/notifications" to "포털 목록 — RLS 로 자기 고객사 행만",
            "GET /api/v1/ptl/reports" to "포털 목록 — RLS 로 자기 고객사 발행본만",
            "GET /api/v1/ptl/sales-documents" to "포털 목록 — RLS 로 자기 고객사 행만",
            "GET /api/v1/ptl/service-requests" to "포털 목록 — RLS 로 자기 고객사 행만",
            "GET /api/v1/fcd/cases" to "SELF 범위는 본인 카드 거래의 케이스만(selfOnly → actorId 로 거름)",
            "GET /api/v1/fcd/transactions" to "SELF 범위는 본인 카드 거래만(selfOnly → actorId 로 거름)",
            "GET /api/v1/aip/drone-videos" to "행마다 AipAccess 로 거른다 — 남의 projectId 를 줘도 빈 목록",
            "GET /api/v1/aip/photos/{attachmentId}/suggestions" to "행마다 AipAccess.requireProject — 범위 밖 행이 있으면 403, 없는 사진은 빈 목록",
            "GET /api/v1/dem/projects" to "감리 · 투입 프로젝트만 거른다(PROJECT 범위 목록)",
            "GET /api/v1/qar/inbox/assignments" to "호출자에게 배정된 검토만(수신함)",
            "GET /api/v1/qar/reviews" to "보고서 id 로 찾은 검토마다 get() 범위 검사 — 없는 보고서는 빈 목록",
            "GET /api/v1/aip/label-tasks/mine" to "호출자 본인 라벨 작업만",
            "POST /api/v1/aip/label-tasks:claim-next" to "호출자 본인에게 다음 작업 배정 — 대기 작업이 없으면 204",
            "GET /api/v1/hrq/employees" to "SELF 범위(ENG · LABELER)는 본인 행만(SEC-HRQ-002)",
            "GET /api/v1/hrq/timesheets/keys/{timesheetKey}/revisions" to "첫 행 소유자로 SELF 검사(SEC-HRQ-001) — 없는 키는 빈 목록",
            "GET /api/v1/core/projects" to "투입 프로젝트만 거른다(PROJECT 범위 목록)",
        )

        private fun sample(type: Class<*>, name: String, uuidFor: (String) -> UUID): String? = when {
            type == UUID::class.java -> uuidFor(name).toString()
            type == LocalDate::class.java -> "2026-12-04"
            type == YearMonth::class.java -> "2026-12"
            type == Instant::class.java -> "2026-12-04T00:00:00Z"
            type == Int::class.javaObjectType || type == Int::class.javaPrimitiveType ||
                type == Long::class.javaObjectType || type == Long::class.javaPrimitiveType -> "1"
            type == Boolean::class.javaObjectType || type == Boolean::class.javaPrimitiveType -> "false"
            type == BigDecimal::class.java -> "1"
            type.isEnum -> (type.enumConstants.first() as Enum<*>).name
            type == String::class.java -> "x"
            else -> null
        }

        private fun defaultOf(type: Class<*>): Any? = when (type) {
            Int::class.javaPrimitiveType -> 0
            Long::class.javaPrimitiveType -> 0L
            Boolean::class.javaPrimitiveType -> false
            Double::class.javaPrimitiveType -> 0.0
            Short::class.javaPrimitiveType -> 0.toShort()
            Byte::class.javaPrimitiveType -> 0.toByte()
            Float::class.javaPrimitiveType -> 0f
            Char::class.javaPrimitiveType -> ' '
            else -> null
        }
    }
}
