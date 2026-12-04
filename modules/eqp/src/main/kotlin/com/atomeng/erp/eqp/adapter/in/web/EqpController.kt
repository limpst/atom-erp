package com.atomeng.erp.eqp.adapter.`in`.web

import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.common.web.http.IfMatch
import com.atomeng.common.web.http.PageResponse
import com.atomeng.erp.eqp.api.CalibrationValidityPort.ValidityResult
import com.atomeng.erp.eqp.application.CalibrationScanService
import com.atomeng.erp.eqp.application.CalibrationService
import com.atomeng.erp.eqp.application.CalibrationValidityService
import com.atomeng.erp.eqp.application.CheckoutService
import com.atomeng.erp.eqp.application.DroneService
import com.atomeng.erp.eqp.application.EquipmentService
import com.atomeng.erp.eqp.application.ReservationService
import jakarta.validation.Valid
import jakarta.validation.constraints.DecimalMax
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotEmpty
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Positive
import jakarta.validation.constraints.PositiveOrZero
import jakarta.validation.constraints.Size
import java.math.BigDecimal
import java.net.URI
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import org.springframework.format.annotation.DateTimeFormat
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

/**
 * /api/v1/eqp (설계 04 B4). POST 는 Idempotency-Key(공통 필터, 현장 앱 필수), 장비 단건 · 수정 · 폐기는 ETag/If-Match,
 * 감사 로그는 서비스에서 동기 기록(등록 · 수정 · 폐기 · 교정 · Override · 라벨 · 충돌 · 드론).
 *
 * 요청 레코드의 필드는 모두 nullable — 값이 없을 때 Jackson(Kotlin 모듈)이 먼저 실패하지 않고 Bean Validation 이
 * 원래(Java record)와 같은 검증 오류를 내도록 한다. 제약 주석은 `@field:` 로 필드에 둔다(Java record 와 같은 위치).
 */
@RestController
@RequestMapping("/api/v1/eqp")
internal class EqpController(
    private val equipment: EquipmentService,
    private val calibrations: CalibrationService,
    private val validity: CalibrationValidityService,
    private val reservations: ReservationService,
    private val checkouts: CheckoutService,
    private val scans: CalibrationScanService,
    private val drones: DroneService,
) {

    @JvmRecord
    data class RegisterRequest(
        @field:NotBlank @field:Size(max = 20) val typeCode: String?,
        @field:NotBlank @field:Size(max = 100) val serialNo: String?,
        @field:Size(max = 100) val model: String?,
        @field:Size(max = 100) val manufacturer: String?,
        @field:Pattern(regexp = "OWNED|RENTED|LEASED") val ownership: String?,
        val parentId: UUID?,
        val spec: Map<String, Any?>?,
        @field:Size(max = 40) val nfcUid: String?,
        @field:Size(max = 100) val homeLocation: String?,
        val acquiredOn: LocalDate?,
        @field:PositiveOrZero val acquisitionCost: BigDecimal?,
        @field:Positive val usefulLifeMonths: Int?,
        @field:PositiveOrZero val salvageValue: BigDecimal?,
        @field:Pattern(regexp = "SL|DB") val depreciationMethod: String?,
        @field:PositiveOrZero val dailyRate: BigDecimal?,
    )

    @JvmRecord
    data class ChangeRequest(
        @field:Size(max = 100) val model: String?,
        @field:Size(max = 100) val manufacturer: String?,
        @field:Size(max = 100) val homeLocation: String?,
        @field:PositiveOrZero val dailyRate: BigDecimal?,
        @field:Size(max = 40) val nfcUid: String?,
        val spec: Map<String, Any?>?,
    )

    @JvmRecord
    data class DisposeRequest(
        val disposedOn: LocalDate?,
        @field:PositiveOrZero val disposalAmount: BigDecimal?,
        @field:NotBlank @field:Size(max = 500) val reason: String?,
    )

    @JvmRecord
    data class LabelRequest(val rotate: Boolean = false)

    @JvmRecord
    data class CalibrationRequest(
        @field:NotNull val calibratedOn: LocalDate?,
        val nextDueOn: LocalDate?,
        @field:NotNull @field:Pattern(regexp = "PASS|FAIL|LIMITED") val result: String?,
        @field:Size(max = 50) val certNo: String?,
        @field:Size(max = 100) val labName: String?,
        @field:Size(max = 30) val labAccreditationNo: String?,
        val uncertainty: Map<String, Any?>?,
        val certAttachmentId: UUID?,
        @field:Pattern(regexp = "^[0-9a-f]{64}$") val certSha256: String?,
        @field:PositiveOrZero val cost: BigDecimal?,
    )

    /** EQP-04: projectId · requestedBy(예외를 요청한 현장 PM/ENG, 승인 QA 와 다른 사람) 필수 */
    @JvmRecord
    data class OverrideRequest(
        @field:NotNull val projectId: UUID?,
        @field:NotNull val requestedBy: UUID?,
        @field:NotBlank @field:Size(min = 5, max = 1000) val reason: String?,
        @field:NotNull val validFrom: LocalDate?,
        @field:NotNull val validTo: LocalDate?,
    )

    @JvmRecord
    data class ReservationRequest(
        @field:NotNull val equipmentId: UUID?,
        @field:NotNull val projectId: UUID?,
        @field:NotNull val from: LocalDate?,
        @field:NotNull val to: LocalDate?,
        @field:Size(max = 100) val base: String?,
    )

    @JvmRecord
    data class Location(
        @field:DecimalMin("-90") @field:DecimalMax("90") val lat: BigDecimal?,
        @field:DecimalMin("-180") @field:DecimalMax("180") val lng: BigDecimal?,
    )

    @JvmRecord
    data class CheckoutRequest(
        @field:NotNull val clientOpId: UUID?,
        @field:NotBlank @field:Size(max = 200) val qrToken: String?,
        @field:NotNull val projectId: UUID?,
        val reservationId: UUID?,
        val outAt: Instant?,
        @field:Valid val location: Location?,
        @field:NotNull val preCheck: Map<String, Any?>?,
    )

    @JvmRecord
    data class ReturnRequest(
        val inAt: Instant?,
        @field:Valid val location: Location?,
        val postCheck: Map<String, Any?>?,
    )

    @JvmRecord
    data class DroneProfileRequest(
        @field:NotBlank @field:Size(max = 30) val registrationNo: String?,
        @field:NotNull @field:Positive val mtowKg: BigDecimal?,
        @field:Size(max = 50) val insurancePolicyNo: String?,
        val insuranceExpiresOn: LocalDate?,
        val batteryCycles: Map<String, Any?>?,
    )

    @JvmRecord
    data class ApprovalRequest(
        @field:NotNull val projectId: UUID?,
        @field:NotBlank @field:Size(max = 50) val approvalNo: String?,
        @field:NotEmpty val area: List<DoubleArray>?,
        @field:Positive val maxAltM: Int?,
        @field:NotNull val validFrom: Instant?,
        @field:NotNull val validTo: Instant?,
        @field:Size(max = 50) val photoPermitNo: String?,
    )

    /** EQP-03: pilotId 는 요청자 본인(생략하면 본인), 다른 사람 대리 등록은 ADMIN 만 */
    @JvmRecord
    data class FlightLogRequest(
        @field:NotNull val projectId: UUID?,
        val approvalId: UUID?,
        val pilotId: UUID?,
        @field:NotNull val startedAt: Instant?,
        @field:NotNull val endedAt: Instant?,
        @field:NotEmpty val track: List<DoubleArray>?,
        val maxAltM: BigDecimal?,
        val rawLogAttachmentId: UUID?,
    )

    // ------------------------------------------------------------------ 장비 대장 (FR-EQP-001)

    @PostMapping("/equipment")
    @RequirePermission("eqp:equipment:create")
    fun register(@Valid @RequestBody r: RegisterRequest): ResponseEntity<Map<String, Any?>> {
        val e = equipment.register(EquipmentService.Register(r.typeCode, r.serialNo, r.model,
            r.manufacturer, r.ownership, r.parentId, r.spec, r.nfcUid, r.homeLocation, r.acquiredOn,
            r.acquisitionCost, r.usefulLifeMonths, r.salvageValue, r.depreciationMethod, r.dailyRate))
        return ResponseEntity.created(URI.create("/api/v1/eqp/equipment/" + e.id))
            .eTag(IfMatch.etagOf(e.version)).body(equipment.view(e))
    }

    @GetMapping("/equipment")
    @RequirePermission("eqp:equipment:read")
    fun list(@RequestParam(required = false) status: String?,
             @RequestParam(required = false) type: String?,
             @RequestParam(required = false) calDueWithinDays: Int?,
             @RequestParam(defaultValue = "0") page: Int,
             @RequestParam(defaultValue = "50") size: Int): PageResponse<Map<String, Any?>> {
        val p = Math.max(page, 0)
        val s = Math.min(Math.max(size, 1), 500)
        val total = equipment.count(status, type, calDueWithinDays)
        val rows: List<Map<String, Any?>> = equipment.list(status, type, calDueWithinDays, p, s).map { equipment.view(it) }
        return PageResponse(rows, p, s, total, ((total + s - 1) / s).toInt())
    }

    @GetMapping("/equipment/{id}")
    @RequirePermission("eqp:equipment:read")
    fun get(@PathVariable id: UUID): ResponseEntity<Map<String, Any?>> {
        val card = equipment.card(id)
        return ResponseEntity.ok().eTag(IfMatch.etagOf(card["version"] as Long)).body(card)
    }

    @PatchMapping("/equipment/{id}")
    @RequirePermission("eqp:equipment:update")
    fun change(@PathVariable id: UUID,
               @RequestHeader(value = "If-Match", required = false) ifMatch: String?,
               @Valid @RequestBody r: ChangeRequest): ResponseEntity<Map<String, Any?>> {
        val e = equipment.change(id, IfMatch.require(ifMatch), EquipmentService.Change(r.model,
            r.manufacturer, r.homeLocation, r.dailyRate, r.nfcUid, r.spec))
        return ResponseEntity.ok().eTag(IfMatch.etagOf(e.version)).body(equipment.view(e))
    }

    /** BR-EQP-008 폐기(삭제 아님) */
    @PostMapping("/equipment/{id}:dispose")
    @RequirePermission("eqp:equipment:delete")
    fun dispose(@PathVariable id: UUID,
                @RequestHeader(value = "If-Match", required = false) ifMatch: String?,
                @Valid @RequestBody r: DisposeRequest): ResponseEntity<Map<String, Any?>> {
        val e = equipment.dispose(id, IfMatch.require(ifMatch), r.disposedOn, r.disposalAmount, r.reason)
        return ResponseEntity.ok().eTag(IfMatch.etagOf(e.version)).body(equipment.view(e))
    }

    /** 특정일 유효성 판정 (B4 예시) — 기본 오늘(KST) */
    @GetMapping("/equipment/{id}/validity")
    @RequirePermission("eqp:equipment:read")
    fun validity(@PathVariable id: UUID,
                 @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) date: LocalDate?,
                 @RequestParam(required = false) projectId: UUID?): ValidityResult =
        validity.validate(id, date ?: equipment.today(), projectId)

    // ------------------------------------------------------------------ QR (FR-EQP-002)

    @PostMapping("/equipment/{id}/labels")
    @RequirePermission("eqp:label:issue")
    fun label(@PathVariable id: UUID, @RequestBody(required = false) r: LabelRequest?): Map<String, Any?> =
        equipment.issueLabel(id, r != null && r.rotate)

    @GetMapping("/scan/{qrToken:.+}")
    @RequirePermission("eqp:equipment:read")
    fun scan(@PathVariable qrToken: String): Map<String, Any?> = equipment.scan(qrToken)

    // ------------------------------------------------------------------ 검교정 (FR-EQP-003·004·005)

    @PostMapping("/equipment/{id}/calibrations")
    @RequirePermission("eqp:calibration:write")
    @ResponseStatus(HttpStatus.CREATED)
    fun calibrate(@PathVariable id: UUID, @Valid @RequestBody r: CalibrationRequest): Map<String, Any?> =
        calibrations.record(id, CalibrationService.Record(r.calibratedOn, r.nextDueOn, r.result,
            r.certNo, r.labName, r.labAccreditationNo, r.uncertainty, r.certAttachmentId, r.certSha256,
            r.cost))

    @GetMapping("/equipment/{id}/calibrations")
    @RequirePermission("eqp:calibration:read")
    fun calibrations(@PathVariable id: UUID): List<Map<String, Any?>> = calibrations.list(id)

    @PostMapping("/equipment/{id}/calibration-overrides")
    @RequirePermission("eqp:override:approve")
    @ResponseStatus(HttpStatus.CREATED)
    fun override(@PathVariable id: UUID, @Valid @RequestBody r: OverrideRequest): Map<String, Any?> =
        calibrations.override(id, r.projectId, r.requestedBy, r.reason, r.validFrom, r.validTo)

    /** 운영 수동 실행(배치 재실행 — 멱등) */
    @PostMapping("/calibration-scan:run")
    @RequirePermission("eqp:scan:run")
    fun runScan(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) date: LocalDate?):
        CalibrationScanService.ScanResult = scans.scan(date ?: equipment.today())

    // ------------------------------------------------------------------ 예약 (FR-EQP-006)

    @PostMapping("/reservations")
    @RequirePermission(value = "eqp:reservation:create", scopeCheckedInService = true)   // EQP-01 본문 projectId → EqpAccess
    @ResponseStatus(HttpStatus.CREATED)
    fun reserve(@Valid @RequestBody r: ReservationRequest): Map<String, Any?> =
        reservations.request(r.equipmentId, r.projectId, r.from, r.to, r.base)

    @PostMapping("/reservations/{id}:approve")
    @RequirePermission(value = "eqp:reservation:approve", scopeCheckedInService = true)   // EQP-01 예약 프로젝트 PM · 본인 승인 금지
    fun approve(@PathVariable id: UUID): Map<String, Any?> = reservations.approve(id)

    @PostMapping("/reservations/{id}:cancel")
    @RequirePermission(value = "eqp:reservation:create", scopeCheckedInService = true)   // EQP-01 신청자 또는 승인 권한자
    fun cancel(@PathVariable id: UUID): Map<String, Any?> = reservations.cancel(id)

    @GetMapping("/reservations")
    @RequirePermission("eqp:reservation:read")
    fun reservations(@RequestParam(required = false) equipmentId: UUID?,
                     @RequestParam(required = false) projectId: UUID?): List<Map<String, Any?>> =
        reservations.list(equipmentId, projectId)

    @GetMapping("/reservations/availability")
    @RequirePermission("eqp:reservation:read")
    fun availability(@RequestParam type: String,
                     @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) from: LocalDate,
                     @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) to: LocalDate,
                     @RequestParam(required = false) projectId: UUID?,
                     @RequestParam(required = false) base: String?): List<Map<String, Any?>> =
        reservations.availability(type, from, to, projectId, base)

    // ------------------------------------------------------------------ 반출 · 반납 (FR-EQP-007·008)

    /** 200 정상 · 재전송(Idempotent: clientOpId) / 202 오프라인 충돌 기록 */
    @PostMapping("/checkouts")
    @RequirePermission(value = "eqp:checkout:create", scopeCheckedInService = true)   // EQP-01 본문 projectId → EqpAccess
    fun checkout(@Valid @RequestBody r: CheckoutRequest): ResponseEntity<Map<String, Any?>> {
        val res = checkouts.checkout(CheckoutService.Checkout(r.clientOpId, r.qrToken, r.projectId,
            r.reservationId, r.outAt, r.location?.lat, r.location?.lng, r.preCheck))
        val body = LinkedHashMap<String, Any?>(res.body!!)
        body["result"] = res.status
        return ResponseEntity.status(if ("CONFLICT_RECORDED" == res.status) HttpStatus.ACCEPTED else HttpStatus.OK)
            .body(body)
    }

    @PostMapping("/checkouts/{id}/return")
    @RequirePermission(value = "eqp:checkout:create", scopeCheckedInService = true)   // EQP-01 반출 프로젝트 → EqpAccess
    fun returnEquipment(@PathVariable id: UUID, @Valid @RequestBody(required = false) r: ReturnRequest?): Map<String, Any?> {
        val q = r ?: ReturnRequest(null, null, null)
        return checkouts.returnEquipment(id, CheckoutService.Return(q.inAt,
            q.location?.lat, q.location?.lng, q.postCheck))
    }

    // ------------------------------------------------------------------ 드론 (FR-EQP-016·017·018)

    @PutMapping("/drones/{id}/profile")
    @RequirePermission("eqp:drone:write")
    fun droneProfile(@PathVariable id: UUID, @Valid @RequestBody r: DroneProfileRequest): Map<String, Any?> =
        drones.upsertProfile(id, DroneService.Profile(r.registrationNo, r.mtowKg, r.insurancePolicyNo,
            r.insuranceExpiresOn, r.batteryCycles))

    @PostMapping("/drones/{id}/flight-approvals")
    @RequirePermission("eqp:flight-approval:write")
    @ResponseStatus(HttpStatus.CREATED)
    fun flightApproval(@PathVariable id: UUID, @Valid @RequestBody r: ApprovalRequest): Map<String, Any?> =
        drones.addApproval(id, DroneService.Approval(r.projectId, r.approvalNo, r.area, r.maxAltM,
            r.validFrom, r.validTo, r.photoPermitNo))

    @PostMapping("/drones/{id}/flight-logs")
    @RequirePermission("eqp:flight:write")
    @ResponseStatus(HttpStatus.CREATED)
    fun flightLog(@PathVariable id: UUID, @Valid @RequestBody r: FlightLogRequest): Map<String, Any?> =
        drones.logFlight(id, DroneService.Flight(r.projectId, r.approvalId, r.pilotId, r.startedAt,
            r.endedAt, r.track, r.maxAltM, r.rawLogAttachmentId))

    @GetMapping("/drones/{id}/flight-logs")
    @RequirePermission("eqp:flight:read")
    fun flightLogs(@PathVariable id: UUID): List<Map<String, Any?>> = drones.flights(id)
}
