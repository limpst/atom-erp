package com.atomeng.erp.support

import com.atomeng.common.identity.authz.RequirePermission
import java.util.UUID
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RestController

/** 권한 매트릭스 HTTP 프로브 — 아직 구현되지 않은 모듈(fld·qar·cst·hrq·aip)의 권한 문자열을 대표 엔드포인트로 검증 */
@RestController
class AuthzProbeController {

    @PostMapping("/api/v1/test/fld/projects/{projectId}/defects")
    @RequirePermission(value = "fld:defect:create", projectIdParam = "projectId")
    fun createDefect(@PathVariable projectId: UUID): Map<String, Any> {
        return OK
    }

    @PostMapping("/api/v1/test/qar/reviews/{id}:approve")
    @RequirePermission("qar:review:approve")
    fun approveReview(@PathVariable id: String): Map<String, Any> {
        return OK
    }

    @GetMapping("/api/v1/test/cst/projects/{projectId}/budget")
    @RequirePermission(value = "cst:budget:read", projectIdParam = "projectId")
    fun budget(@PathVariable projectId: UUID): Map<String, Any> {
        return OK
    }

    @GetMapping("/api/v1/test/hrq/engineers")
    @RequirePermission("hrq:engineer:read")
    fun engineers(): Map<String, Any> {
        return OK
    }

    @GetMapping("/api/v1/test/hrq/availability")
    @RequirePermission("hrq:availability:read")
    fun availability(): Map<String, Any> {
        return OK
    }

    @PostMapping("/api/v1/test/cst/expenses")
    @RequirePermission(value = "cst:expense:create", scopeCheckedInService = true) // 역할 프로브(EMPLOYEE=SELF)
    fun expense(): Map<String, Any> {
        return OK
    }

    @GetMapping("/api/v1/test/aip/audit-logs")
    @RequirePermission("aip:audit-log:read")
    fun aipAuditLogs(): Map<String, Any> {
        return OK
    }

    @PostMapping("/api/v1/test/aip/models/{id}:deploy")
    @RequirePermission("aip:model:deploy")
    fun deployModel(@PathVariable id: String): Map<String, Any> {
        return OK
    }

    @PostMapping("/api/v1/test/aip/label-tasks")
    @RequirePermission(value = "aip:label-task:create", scopeCheckedInService = true) // 역할 프로브(LABELER=SELF)
    fun labelTask(): Map<String, Any> {
        return OK
    }

    // ---------------------------------------------------------------- CMN-05 실패하는 쪽으로 닫힘

    /** 범위 판정 수단 없음 — PROJECT/CLIENT 범위 호출자는 403, ALL 만 통과 */
    @GetMapping("/api/v1/test/cmn05/undeclared/{id}")
    @RequirePermission("rpt:report:read")
    fun undeclared(@PathVariable id: UUID): Map<String, Any> {
        return OK
    }

    @GetMapping("/api/v1/test/cmn05/reports/{id}")
    @RequirePermission(value = "rpt:report:read", scopeResolver = ProbeScopeResolver::class, resourceParam = "id")
    fun resolvedReport(@PathVariable id: UUID): Map<String, Any> {
        return OK
    }

    @GetMapping("/api/v1/test/cmn05/timesheets/{id}")
    @RequirePermission(value = "hrq:timesheet:read", scopeResolver = ProbeScopeResolver::class, resourceParam = "id")
    fun resolvedTimesheet(@PathVariable id: UUID): Map<String, Any> {
        return OK
    }

    /** SELF 범위는 프로젝트로 판정할 수 없다 → projectIdParam 만 있으면 거부 */
    @GetMapping("/api/v1/test/cmn05/projects/{projectId}/timesheets")
    @RequirePermission(value = "hrq:timesheet:read", projectIdParam = "projectId")
    fun selfByProject(@PathVariable projectId: UUID): Map<String, Any> {
        return OK
    }

    /**
     * PTL-01 이후 CLIENT 범위는 포털 권한(ptl:*)에만 남고, 포털 주체는 /api/v1/ptl/\*\* 만 쓸 수 있다 →
     * CLIENT 범위 aspect 판정 프로브는 포털 경로 아래에 둔다.
     */
    @GetMapping("/api/v1/ptl/test/cmn05/undeclared/{id}")
    @RequirePermission("ptl:share:read")
    fun portalUndeclared(@PathVariable id: UUID): Map<String, Any> {
        return OK
    }

    @GetMapping("/api/v1/ptl/test/cmn05/reports/{id}")
    @RequirePermission(value = "ptl:share:read", scopeResolver = ProbeScopeResolver::class, resourceParam = "id")
    fun portalResolvedReport(@PathVariable id: UUID): Map<String, Any> {
        return OK
    }

    @GetMapping("/api/v1/test/cmn05/service-checked/{id}")
    @RequirePermission(value = "rpt:report:read", scopeCheckedInService = true)
    fun serviceChecked(@PathVariable id: UUID): Map<String, Any> {
        return OK
    }

    companion object {
        private val OK: Map<String, Any> = java.util.Map.of("ok", true)
    }
}
