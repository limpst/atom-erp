package com.atomeng.erp.fac.adapter.`in`.web

import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.common.web.http.IfMatch
import com.atomeng.common.web.http.PageResponse
import com.atomeng.erp.fac.adapter.out.persistence.FacJdbc
import com.atomeng.erp.fac.application.BuildingService
import com.atomeng.erp.fac.application.MergeService
import com.atomeng.erp.fac.domain.model.Building
import com.atomeng.erp.fac.domain.model.FacTypes.BuildingStatus
import com.atomeng.erp.fac.domain.model.FacTypes.DataSource
import com.atomeng.erp.fac.domain.model.FacTypes.SitbeopClass
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import jakarta.validation.Valid
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.PositiveOrZero
import jakarta.validation.constraints.Size
import java.math.BigDecimal
import java.net.URI
import java.time.LocalDate
import java.util.UUID
import org.springframework.data.domain.PageRequest
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

/**
 * /api/v1/fac/buildings (설계 02 B4). POST 는 Idempotency-Key(공통 필터), 단건·수정은 ETag/If-Match.
 */
@RestController
@RequestMapping("/api/v1/fac/buildings")
internal class BuildingController(
    private val service: BuildingService,
    private val merges: MergeService,
    private val jdbc: FacJdbc,
    private val actor: CurrentActor,
    private val om: ObjectMapper,
) {

    @JvmRecord
    data class CreateBuildingRequest(
        val siteId: UUID?,
        @field:Size(max = 200) val siteName: String?,
        val ownerClientId: UUID?,
        @field:Size(max = 200) val name: String?,
        @field:Size(max = 100) val dongName: String?,
        @field:Pattern(regexp = "^\\d{19}$", message = "PNU 는 19자리 숫자") val pnu: String?,
        @field:Size(max = 300) val roadAddress: String?,
        @field:Size(max = 300) val jibunAddress: String?,
        @field:Size(max = 100) val mainPurposeNm: String?,
        @field:Size(max = 100) val structureNm: String?,
        @field:PositiveOrZero val grossFloorArea: BigDecimal?,
        @field:Min(0) @field:Max(200) val floorsAbove: Short?,
        @field:Min(0) @field:Max(30) val floorsBelow: Short?,
        val approvalDate: LocalDate?,
        val dataSource: DataSource?,
        val force: Boolean,
        @field:Size(max = 500) val forceReason: String?,
        @field:Size(max = 300) val lookupAddress: String?,
        @field:Size(max = 40) val mgmBldrgstPk: String?,
    )

    @JvmRecord
    data class MergeRequest(
        @field:NotNull val targetId: UUID?,
        @field:NotBlank @field:Size(max = 500) val reason: String?,
    )

    @JvmRecord
    data class ChangeBuildingRequest(
        @field:Size(min = 1, max = 200) val name: String?,
        @field:Size(max = 300) val roadAddress: String?,
        @field:Size(max = 300) val jibunAddress: String?,
        @field:Size(max = 100) val mainPurposeNm: String?,
        @field:Size(max = 100) val structureNm: String?,
        @field:PositiveOrZero val grossFloorArea: BigDecimal?,
        @field:Min(0) @field:Max(200) val floorsAbove: Short?,
        @field:Min(0) @field:Max(30) val floorsBelow: Short?,
        val approvalDate: LocalDate?,
    )

    @JvmRecord
    data class ClassificationRequest(
        @field:NotNull val sitbeopClass: SitbeopClass?,
        val bmaTarget: Boolean,
        val ruleIds: List<UUID>?,
        @field:NotNull val evidence: Map<String, Any?>?,
    )

    @JvmRecord
    data class BuildingResponse(
        val id: UUID?,
        val siteId: UUID?,
        val name: String?,
        val dongName: String?,
        val pnu: String?,
        val roadAddress: String?,
        val mainPurposeNm: String?,
        val structureNm: String?,
        val grossFloorArea: BigDecimal?,
        val floorsAbove: Short?,
        val floorsBelow: Short?,
        val approvalDate: LocalDate?,
        val status: BuildingStatus?,
        val dataSource: DataSource?,
        val useRestrictionFlag: Boolean,
        val version: Long,
    ) {
        companion object {
            @JvmStatic
            fun of(b: Building): BuildingResponse =
                BuildingResponse(b.getId(), b.siteId, b.name, b.dongName, b.pnu,
                    b.roadAddress, b.mainPurposeNm, b.structureNm, b.grossFloorArea,
                    b.floorsAbove, b.floorsBelow, b.approvalDate, b.status, b.dataSource,
                    b.isUseRestrictionFlag(), b.version)
        }
    }

    @JvmRecord
    data class DueResponse(
        val id: UUID?,
        val inspectionType: String?,
        val baseDate: LocalDate?,
        val dueDate: LocalDate?,
        val status: String?,
        val calcTrace: JsonNode?,
    )

    @PostMapping
    @RequirePermission("fac:building:create")
    fun create(@Valid @RequestBody r: CreateBuildingRequest): ResponseEntity<BuildingResponse> {
        val b = service.register(BuildingService.Register(r.siteId, r.siteName, r.ownerClientId,
            Building.Spec(r.name, r.dongName, r.pnu, r.roadAddress, r.jibunAddress,
                r.mainPurposeNm, r.structureNm, r.grossFloorArea, r.floorsAbove, r.floorsBelow,
                r.approvalDate, r.dataSource), r.force, r.forceReason, r.lookupAddress,
            r.mgmBldrgstPk))
        return ResponseEntity.created(URI.create("/api/v1/fac/buildings/" + b.getId()))
            .eTag(IfMatch.etagOf(b.version)).body(BuildingResponse.of(b))
    }

    @GetMapping
    @RequirePermission("fac:building:read")
    fun list(@RequestParam(required = false) q: String?,
             @RequestParam(defaultValue = "0") page: Int,
             @RequestParam(defaultValue = "50") size: Int): PageResponse<BuildingResponse> {
        val p = service.search(q, PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 500)))
        return PageResponse.of(p.map { BuildingResponse.of(it) })
    }

    @GetMapping("/{id}")
    @RequirePermission("fac:building:read")
    fun get(@PathVariable id: UUID): ResponseEntity<BuildingResponse> {
        val b = service.get(id)
        return ResponseEntity.ok().eTag(IfMatch.etagOf(b.version)).body(BuildingResponse.of(b))
    }

    @PatchMapping("/{id}")
    @RequirePermission("fac:building:update")
    fun change(@PathVariable id: UUID,
               @RequestHeader(value = "If-Match", required = false) ifMatch: String?,
               @Valid @RequestBody r: ChangeBuildingRequest): ResponseEntity<BuildingResponse> {
        val expected = IfMatch.require(ifMatch)
        val b = service.change(id, expected, Building.Spec(r.name, null, null, r.roadAddress,
            r.jibunAddress, r.mainPurposeNm, r.structureNm, r.grossFloorArea, r.floorsAbove,
            r.floorsBelow, r.approvalDate, null))
        return ResponseEntity.ok().eTag(IfMatch.etagOf(b.version)).body(BuildingResponse.of(b))
    }

    @DeleteMapping("/{id}")
    @RequirePermission("fac:building:delete")
    fun delete(@PathVariable id: UUID,
               @RequestHeader(value = "If-Match", required = false) ifMatch: String?): ResponseEntity<Void> {
        service.delete(id, IfMatch.require(ifMatch))
        return ResponseEntity.noContent().build()
    }

    @PutMapping("/{id}/classification")
    @RequirePermission("fac:classification:confirm")
    fun classify(@PathVariable id: UUID,
                 @Valid @RequestBody r: ClassificationRequest): ResponseEntity<BuildingResponse> {
        val b = service.confirmClassification(id, r.sitbeopClass, r.bmaTarget, r.ruleIds, r.evidence,
            actor.actorIdOrSystem())
        return ResponseEntity.ok().eTag(IfMatch.etagOf(b.version)).body(BuildingResponse.of(b))
    }

    /** 중복 병합: 이 시설물(source) → targetId(존속). PM (TC-FAC-011) */
    @PostMapping("/{id}/merge")
    @RequirePermission("fac:building:merge")
    fun merge(@PathVariable id: UUID, @Valid @RequestBody r: MergeRequest): MergeService.MergeReport =
        merges.merge(id, r.targetId!!, r.reason)

    /** 등급 이력 (append-only, 최신순) */
    @GetMapping("/{id}/grades")
    @RequirePermission("fac:grade:read")
    fun grades(@PathVariable id: UUID): List<FacJdbc.GradeRow> {
        service.get(id)
        return jdbc.grades(id)
    }

    /** 활성 점검 도래 + 계산 근거(calcTrace) */
    @GetMapping("/{id}/dues")
    @RequirePermission("fac:due:read")
    fun dues(@PathVariable id: UUID): List<DueResponse> {
        service.get(id)
        return jdbc.activeDues(id).stream().map { d ->
            DueResponse(d.id, d.inspectionType, d.baseDate,
                d.dueDate, d.status, readTree(d.calcTrace))
        }.toList()
    }

    private fun readTree(json: String?): JsonNode? =
        try {
            om.readTree(json)
        } catch (e: Exception) {
            null
        }
}
