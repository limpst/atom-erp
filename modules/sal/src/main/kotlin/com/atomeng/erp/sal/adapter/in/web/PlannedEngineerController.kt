package com.atomeng.erp.sal.adapter.`in`.web

import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.common.web.http.IfMatch
import com.atomeng.erp.sal.application.ContractService
import com.atomeng.erp.sal.application.PlannedEngineerService
import jakarta.validation.Valid
import jakarta.validation.constraints.DecimalMax
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID
import org.springframework.format.annotation.DateTimeFormat
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

/**
 * 제안 기술자(plannedEngineers, 설계 01 B5.2 · BR-SAL-011, V0078 — 묶음 O 2026-12-03) — /api/v1/sal.
 * 권한(V0078, 모두 ALL): sal:planned-engineer:read(SALES · PM · EXEC · ADMIN · AUDITOR) · write(SALES · PM).
 * 영업기회의 계약 목록은 sal:agreement:read.
 */
@RestController
@RequestMapping("/api/v1/sal")
internal class PlannedEngineerController(
    private val service: PlannedEngineerService,
    private val contracts: ContractService,
) {

    @JvmRecord
    data class EngineerRequest(
        @field:NotNull val employeeId: UUID?,
        @field:NotBlank @field:Pattern(regexp = "RESPONSIBLE|PARTICIPANT") val role: String?,
        @field:NotBlank @field:Pattern(regexp = "SPECIAL|ADVANCED|INTERMEDIATE|BEGINNER") val grade: String?,
        @field:DecimalMin(value = "0", inclusive = false) @field:DecimalMax("1.50") val ratio: BigDecimal?,
        val fromDate: LocalDate?,
        val toDate: LocalDate?,
        @field:Size(max = 300) val note: String?,
    )

    @JvmRecord
    data class PlanRequest(@field:NotNull @field:Size(max = PlannedEngineerService.MAX_ENGINEERS) val engineers: List<@Valid EngineerRequest>?)

    @GetMapping("/opportunities/{id}/planned-engineers")
    @RequirePermission("sal:planned-engineer:read")
    fun plan(@PathVariable id: UUID): ResponseEntity<Map<String, Any?>> = withEtag(service.view(id))

    /** 명단 통째로 바꾸기(If-Match, 명단이 없으면 "v0") */
    @PutMapping("/opportunities/{id}/planned-engineers")
    @RequirePermission("sal:planned-engineer:write")
    fun replace(@PathVariable id: UUID,
                @RequestHeader(value = "If-Match", required = false) ifMatch: String?,
                @Valid @RequestBody r: PlanRequest): ResponseEntity<Map<String, Any?>> =
        withEtag(service.replace(id, IfMatch.require(ifMatch), r.engineers!!.map { e ->
            PlannedEngineerService.Item(e.employeeId, e.role, e.grade, e.ratio, e.fromDate, e.toDate, e.note)
        }))

    /** 충돌 미리보기(HARD/SOFT · 서명하면 막히는지) — 저장 없음 */
    @GetMapping("/opportunities/{id}/planned-engineers/feasibility")
    @RequirePermission("sal:planned-engineer:read")
    fun feasibility(@PathVariable id: UUID,
                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) from: LocalDate?,
                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) to: LocalDate?,
                    @RequestParam(required = false) estimateId: UUID?): Map<String, Any?> =
        service.preview(id, from, to, estimateId)

    /** 지명 후보(HRQ 기준일 재직 · 등급 있음) */
    @GetMapping("/planned-engineers/candidates")
    @RequirePermission("sal:planned-engineer:read")
    fun candidates(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) on: LocalDate?): List<Map<String, Any?>> =
        service.candidates(on)

    @GetMapping("/opportunities/{id}/contracts")
    @RequirePermission("sal:agreement:read")
    fun contracts(@PathVariable id: UUID): List<Map<String, Any?>> = contracts.byOpportunity(id)

    private companion object {
        fun withEtag(v: Map<String, Any?>): ResponseEntity<Map<String, Any?>> =
            ResponseEntity.ok().eTag(IfMatch.etagOf((v["version"] as Number).toLong())).body(v)
    }
}
