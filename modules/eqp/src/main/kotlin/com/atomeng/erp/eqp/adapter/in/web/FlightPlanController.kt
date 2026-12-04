package com.atomeng.erp.eqp.adapter.`in`.web

import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.common.web.http.IfMatch
import com.atomeng.erp.eqp.application.FlightPlanService
import jakarta.servlet.http.HttpServletRequest
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotEmpty
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Positive
import jakarta.validation.constraints.Size
import java.math.BigDecimal
import java.net.URI
import java.time.Instant
import java.util.UUID
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

/**
 * /api/v1/eqp/flight-plans — 드론 비행계획 · 승인 · 비행 기록 (Notion 설계 아이디어 G, V0064).
 * 쓰기 · 승인 권한은 PM · ENG 가 PROJECT 범위라 `scopeCheckedInService = true`(서비스 [com.atomeng.erp.eqp.application.EqpAccess]).
 * 요청 레코드 필드는 모두 nullable + `@field:` 제약(EqpController 와 같은 규칙).
 */
@RestController
@RequestMapping("/api/v1/eqp/flight-plans")
internal class FlightPlanController(private val plans: FlightPlanService) {

    @JvmRecord
    data class CreateRequest(
        @field:NotNull val equipmentId: UUID?,
        @field:NotNull val projectId: UUID?,
        @field:NotBlank @field:Size(max = 200) val siteName: String?,
        val facilityId: UUID?,
        @field:Size(max = 200) val facilityName: String?,
        @field:Size(max = 500) val purpose: String?,
        @field:NotNull val plannedFrom: Instant?,
        @field:NotNull val plannedTo: Instant?,
        @field:NotNull @field:Positive val maxAltM: BigDecimal?,
        @field:NotEmpty @field:Size(min = 3, max = 500) val area: List<DoubleArray>?,
        val pilotId: UUID?,
        val reservationId: UUID?,
    )

    @JvmRecord
    data class AuthorityRequest(
        @field:Size(max = 100) val authorityName: String?,
        @field:NotBlank @field:Size(max = 50) val approvalNo: String?,
        @field:NotNull val validFrom: Instant?,
        @field:NotNull val validTo: Instant?,
        @field:Size(max = 50) val photoPermitNo: String?,
    )

    @JvmRecord
    data class ReasonRequest(@field:Size(max = 1000) val reason: String?)

    @JvmRecord
    data class FlightRecordRequest(
        @field:NotNull val startedAt: Instant?,
        @field:NotNull val endedAt: Instant?,
        @field:NotEmpty @field:Size(max = 20000) val track: List<DoubleArray>?,
        @field:Positive val maxAltM: BigDecimal?,
        val rawLogAttachmentId: UUID?,
    )

    @PostMapping
    @RequirePermission(value = FlightPlanService.WRITE, scopeCheckedInService = true)   // 본문 projectId → EqpAccess
    fun create(@Valid @RequestBody r: CreateRequest): ResponseEntity<Map<String, Any?>> {
        val v = plans.create(FlightPlanService.Create(r.equipmentId, r.projectId, r.siteName, r.facilityId,
            r.facilityName, r.purpose, r.plannedFrom, r.plannedTo, r.maxAltM, r.area, r.pilotId, r.reservationId))
        return ResponseEntity.created(URI.create("/api/v1/eqp/flight-plans/" + v["id"]))
            .eTag(IfMatch.etagOf(v["version"] as Long)).body(v)
    }

    @GetMapping
    @RequirePermission(FlightPlanService.READ)
    fun list(@RequestParam(required = false) projectId: UUID?,
             @RequestParam(required = false) status: String?,
             @RequestParam(required = false) equipmentId: UUID?): List<Map<String, Any?>> =
        plans.list(projectId, status, equipmentId)

    @GetMapping("/{id}")
    @RequirePermission(FlightPlanService.READ)
    fun get(@PathVariable id: UUID): ResponseEntity<Map<String, Any?>> {
        val v = plans.get(id)
        return ResponseEntity.ok().eTag(IfMatch.etagOf(v["version"] as Long)).body(v)
    }

    @GetMapping("/{id}/checks")
    @RequirePermission(FlightPlanService.READ)
    fun checks(@PathVariable id: UUID): List<Map<String, Any?>> = plans.checksOf(id)

    /** 관할 기관 비행승인 입력(승인번호 · 기간, 외부 API 호출 없음) */
    @PostMapping("/{id}/authority-approval")
    @RequirePermission(value = FlightPlanService.WRITE, scopeCheckedInService = true)
    fun authority(@PathVariable id: UUID, @Valid @RequestBody r: AuthorityRequest): Map<String, Any?> =
        plans.enterAuthority(id, FlightPlanService.Authority(r.authorityName, r.approvalNo, r.validFrom, r.validTo,
            r.photoPermitNo))

    @PostMapping("/{id}:submit")
    @RequirePermission(value = FlightPlanService.WRITE, scopeCheckedInService = true)
    fun submit(@PathVariable id: UUID): Map<String, Any?> = plans.submit(id)

    @PostMapping("/{id}:approve")
    @RequirePermission(value = FlightPlanService.APPROVE, scopeCheckedInService = true)   // 승인자 ≠ 작성자 · 조종자
    fun approve(@PathVariable id: UUID): Map<String, Any?> = plans.approve(id)

    @PostMapping("/{id}:reject")
    @RequirePermission(value = FlightPlanService.APPROVE, scopeCheckedInService = true)
    fun reject(@PathVariable id: UUID, @Valid @RequestBody r: ReasonRequest): Map<String, Any?> = plans.reject(id, r.reason)

    @PostMapping("/{id}:cancel")
    @RequirePermission(value = FlightPlanService.WRITE, scopeCheckedInService = true)
    fun cancel(@PathVariable id: UUID, @Valid @RequestBody(required = false) r: ReasonRequest?): Map<String, Any?> =
        plans.cancel(id, r?.reason)

    /**
     * 비행 로그 파일 본문(PDF · JPEG · PNG · CSV · DAT, 최대 20MB) → core 첨부. 헤더 X-Content-Sha256 = 화면이 계산한 SHA-256.
     * CSV 는 서버가 UTF-8 · 수식 무력화본으로 저장한다(응답 originalSha256 · charset · neutralizedCells, 2026-12-03)
     */
    @PutMapping("/{id}/log-file")
    @RequirePermission(value = FlightPlanService.WRITE, scopeCheckedInService = true)
    fun logFile(@PathVariable id: UUID, @RequestParam fileName: String,
                @RequestHeader("X-Content-Sha256") sha256: String,
                @RequestHeader(value = "Content-Type", required = false) contentType: String?,
                request: HttpServletRequest): Map<String, Any?> {
        val bytes = request.inputStream.use { it.readNBytes(FlightPlanService.LOG_MAX_BYTES + 1) }
        return plans.attachLog(id, fileName, contentType, sha256, bytes)
    }

    /** 실제 비행 기록(시간 · 경로 · 로그 파일) — 승인된 계획만, 조종자 본인(ADMIN 대리) */
    @PostMapping("/{id}/flight-record")
    @RequirePermission(value = FlightPlanService.WRITE, scopeCheckedInService = true)
    fun record(@PathVariable id: UUID, @Valid @RequestBody r: FlightRecordRequest): Map<String, Any?> =
        plans.recordFlight(id, FlightPlanService.Record(r.startedAt, r.endedAt, r.track, r.maxAltM, r.rawLogAttachmentId))
}
