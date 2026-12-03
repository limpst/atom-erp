package com.atomeng.erp.fld.adapter.`in`.web

import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.erp.fld.application.lineage.DefectLineageService
import jakarta.validation.Valid
import jakarta.validation.constraints.DecimalMax
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import java.math.BigDecimal
import java.util.UUID
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

/**
 * 결함 계보(회차별 같은 균열 연결 · 진행 속도) API — /api/v1/fld. 조회 fld:defect:read · 연결 fld:lineage:link(V0061, PM · ENG
 * 프로젝트 범위) · 재구축 fld:projection:rebuild. 회차 매칭 제안(GET /rounds/{roundId}/lineage/matches)도 조회 권한이다.
 * 프로젝트 범위는 서비스가 결함 → 회차 → 프로젝트로 확인한다.
 */
@RestController
@RequestMapping("/api/v1/fld")
internal class DefectLineageController(private val lineage: DefectLineageService) {

    @JvmRecord
    data class LinkIn(
        @field:NotNull val prevDefectId: UUID?,
        @field:NotBlank val succession: String?,
        @field:DecimalMin("0") @field:DecimalMax("1") val matchScore: BigDecimal?,
    )

    @JvmRecord
    data class UnlinkIn(@field:NotBlank @field:Size(min = 5, max = 2000) val reason: String?)

    @GetMapping("/defects/{id}/lineage")
    @RequirePermission(value = "fld:defect:read", scopeCheckedInService = true)
    fun timeline(@PathVariable id: UUID): Map<String, Any?> = lineage.timeline(id)

    @GetMapping("/defects/{id}/lineage/candidates")
    @RequirePermission(value = "fld:defect:read", scopeCheckedInService = true)
    fun candidates(@PathVariable id: UUID, @RequestParam(defaultValue = "10") limit: Int): Map<String, Any?> =
        lineage.candidates(id, limit)

    @PostMapping("/defects/{id}/lineage")
    @RequirePermission(value = "fld:lineage:link", scopeCheckedInService = true)
    fun link(@PathVariable id: UUID, @Valid @RequestBody r: LinkIn): Map<String, Any?> =
        lineage.link(id, r.prevDefectId, r.succession, r.matchScore)

    @PostMapping("/defects/{id}/lineage:unlink")
    @RequirePermission(value = "fld:lineage:link", scopeCheckedInService = true)
    fun unlink(@PathVariable id: UUID, @Valid @RequestBody r: UnlinkIn): Map<String, Any?> = lineage.unlink(id, r.reason)

    /** 회차 사이 1:1 최적 매칭 제안(Hungarian, TC-FLD-010). prevRoundId 를 주면 그 회차 결함만 이전 결함으로 쓴다 */
    @GetMapping("/rounds/{roundId}/lineage/matches")
    @RequirePermission(value = "fld:defect:read", scopeCheckedInService = true)
    fun roundMatches(@PathVariable roundId: UUID, @RequestParam(required = false) prevRoundId: UUID?): Map<String, Any?> =
        lineage.roundMatches(roundId, prevRoundId)

    @GetMapping("/buildings/{buildingId}/lineages")
    @RequirePermission(value = "fld:defect:read", scopeCheckedInService = true)
    fun building(@PathVariable buildingId: UUID): List<Map<String, Any?>> = lineage.buildingLineages(buildingId)

    @PostMapping("/buildings/{buildingId}/lineages:rebuild")
    @RequirePermission("fld:projection:rebuild")
    fun rebuild(@PathVariable buildingId: UUID): Map<String, Any?> = lineage.rebuild(buildingId)
}
