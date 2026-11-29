package com.atomeng.erp.core.adapter.`in`.web

import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.common.web.http.IfMatch
import com.atomeng.erp.core.application.ProjectService
import com.atomeng.erp.core.domain.model.Project
import com.atomeng.erp.core.domain.model.ProjectMember
import com.atomeng.erp.core.domain.model.ProjectStatus
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.PositiveOrZero
import jakarta.validation.constraints.Size
import java.math.BigDecimal
import java.net.URI
import java.time.LocalDate
import java.util.UUID
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/v1/core/projects")
internal class ProjectController(private val service: ProjectService) {

    @JvmRecord
    data class CreateProjectRequest(
        @field:NotBlank @field:Size(max = 300) val name: String?,
        @field:NotBlank @field:Size(max = 30) val serviceType: String?,
        @field:NotNull val clientId: UUID?,
        val startDate: LocalDate?,
        val endDate: LocalDate?,
        @field:PositiveOrZero val contractAmount: BigDecimal?,
    )

    @JvmRecord
    data class ProjectResponse(
        val id: UUID,
        val projectNo: String?,
        val name: String?,
        val serviceType: String?,
        val clientId: UUID?,
        val status: ProjectStatus,
        val startDate: LocalDate?,
        val endDate: LocalDate?,
        val contractAmount: BigDecimal?,
        val currency: String,
        val pmId: UUID?,
        val version: Long,
    ) {
        companion object {
            @JvmStatic
            fun of(p: Project): ProjectResponse =
                ProjectResponse(
                    p.id, p.projectNo, p.name, p.serviceType, p.clientId,
                    p.status, p.startDate, p.endDate, p.contractAmount, p.currency,
                    p.pmId, p.version,
                )
        }
    }

    @JvmRecord
    data class AssignMemberRequest(
        @field:NotNull val employeeId: UUID?,
        @field:NotBlank val roleInProject: String?,
        @field:NotNull val fromDate: LocalDate?,
        @field:NotNull val toDate: LocalDate?,
    )

    @PostMapping
    @RequirePermission("core:project:create")
    fun create(@Valid @RequestBody req: CreateProjectRequest): ResponseEntity<ProjectResponse> {
        val p = service.create(
            ProjectService.CreateProject(
                req.name, req.serviceType, req.clientId,
                req.startDate, req.endDate, req.contractAmount,
            ),
        )
        return ResponseEntity.created(URI.create("/api/v1/core/projects/" + p.id))
            .eTag(IfMatch.etagOf(p.version)).body(ProjectResponse.of(p))
    }

    /** 목록 — 범위는 서비스가 거른다(ALL 전체 · PROJECT 투입 중 · CLIENT 자기 고객사). 웹 프로젝트 화면용 */
    @GetMapping
    @RequirePermission(value = "core:project:read", scopeCheckedInService = true)
    fun list(@RequestParam(required = false) status: ProjectStatus?): List<ProjectResponse> =
        service.listVisible(status).map { ProjectResponse.of(it) }

    /** ENG·PM 은 투입된 프로젝트만(◐), QA·EXEC·AUDITOR 등은 전체(●) — TC-CORE-001 */
    @GetMapping("/{id}")
    @RequirePermission(value = "core:project:read", projectIdParam = "id")
    fun get(@PathVariable id: UUID): ResponseEntity<ProjectResponse> {
        val p = service.get(id)
        return ResponseEntity.ok().eTag(IfMatch.etagOf(p.version)).body(ProjectResponse.of(p))
    }

    /** 투입 지정 — 임원 · 경영지원은 전체, PM 은 자기가 투입된 프로젝트만(core:project-member:assign) */
    @PostMapping("/{id}/members")
    @RequirePermission(value = "core:project-member:assign", projectIdParam = "id")
    fun assignMember(@PathVariable id: UUID, @Valid @RequestBody req: AssignMemberRequest): ResponseEntity<Map<String, Any?>> {
        val memberId = service.assignMember(
            ProjectMember(id, req.employeeId, req.roleInProject, req.fromDate, req.toDate),
        )
        return ResponseEntity.created(URI.create("/api/v1/core/projects/$id/members/$memberId"))
            .body(
                java.util.Map.of(
                    "id", memberId, "projectId", id, "employeeId", req.employeeId,
                    "roleInProject", req.roleInProject, "fromDate", req.fromDate, "toDate", req.toDate,
                ),
            )
    }

    @GetMapping("/{id}/members")
    @RequirePermission(value = "core:project:read", projectIdParam = "id")
    fun members(@PathVariable id: UUID): List<Map<String, Any?>> = service.members(id)
}
