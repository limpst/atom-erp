package com.atomeng.erp.sal.adapter.`in`.web

import com.atomeng.common.core.error.DomainException
import com.atomeng.common.identity.AtomAuthentication
import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.common.web.http.IfMatch
import com.atomeng.common.web.http.PageResponse
import com.atomeng.erp.sal.application.BidCollectService
import com.atomeng.erp.sal.application.ContractService
import com.atomeng.erp.sal.application.EstimateService
import com.atomeng.erp.sal.application.FeeService
import com.atomeng.erp.sal.application.OpportunityService
import com.atomeng.erp.sal.application.QualificationService
import com.atomeng.erp.sal.domain.SalCodes
import com.atomeng.erp.sal.domain.fee.FeeModels.Expense
import com.atomeng.erp.sal.domain.fee.FeeModels.FacilityProfile
import com.atomeng.erp.sal.domain.fee.FeeModels.FeeCalcCommand
import com.atomeng.erp.sal.domain.fee.FeeModels.ManDayOverride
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
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID
import java.util.stream.Collectors
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

/**
 * /api/v1/sal (설계 01 B4). 상태를 바꾸는 단건 액션(:move · :approve-discount · 계약 :approve · :sign)은 ETag/If-Match(412).
 * 권한: 8.2 표의 sal:opportunity 셀 + 모듈 세부 권한(V0016) — 견적은 sal:quote:*, 할인 승인은 sal:discount:approve(EXEC 전용),
 * 계약 등록 · 결재 · 서명 기록은 sal:agreement:* (8.2 표의 estimate · contract 리소스와 겹치지 않게 분리, README 편차 참조).
 *
 * 요청 record 의 Bean Validation 제약은 Java record 와 같이 필드에 둔다(`@field:`). 원소 제약(`List<@Valid X>` ·
 * `List<@NotNull X>`)은 Kotlin 타입 인자 annotation 으로 그대로 옮긴다.
 */
@RestController
@RequestMapping("/api/v1/sal")
internal class SalController(
    private val opportunities: OpportunityService,
    private val fees: FeeService,
    private val estimates: EstimateService,
    private val contracts: ContractService,
    private val qualification: QualificationService,
    private val collector: BidCollectService,
) {

    @JvmRecord
    data class OpportunityRequest(
        @field:NotBlank @field:Pattern(regexp = "G2B|DUE_SOON|INQUIRY|REFERRAL|RENEWAL|PORTAL") val source: String?,
        val clientId: UUID?, val facilityId: UUID?, val bidNoticeId: UUID?,
        @field:NotBlank @field:Size(max = 30) val serviceType: String?,
        @field:NotBlank @field:Size(max = 300) val title: String?,
        @field:PositiveOrZero val expectedAmount: BigDecimal?, val probability: Int?, val expectedClose: LocalDate?,
        val ownerId: UUID?)

    @JvmRecord
    data class MoveRequest(@field:NotBlank val toStage: String?, @field:Size(max = 1000) val note: String?,
                           val lostReason: String?, val ownerId: UUID?)

    @JvmRecord
    data class ActivityRequest(@field:NotBlank @field:Pattern(regexp = "CALL|VISIT|EMAIL|MEETING|NOTE") val type: String?,
                               @field:NotBlank @field:Size(max = 4000) val summary: String?,
                               @field:Size(max = 300) val nextAction: String?, val nextActionAt: LocalDate?)

    @JvmRecord
    data class FacilityRequest(@field:NotBlank val facilityClass: String?,
                               @field:NotNull @field:PositiveOrZero val grossAreaM2: BigDecimal?,
                               val structure: String?, val basementFloors: Int?, val floors: Int?,
                               val completionYear: Int?, val inUse: Boolean?)

    @JvmRecord
    data class ExpenseRequest(@field:NotBlank @field:Size(max = 50) val item: String?,
                              @field:NotNull @field:PositiveOrZero val quantity: BigDecimal?,
                              @field:NotNull @field:PositiveOrZero val unitPrice: BigDecimal?)

    @JvmRecord
    data class OverrideRequest(@field:NotBlank val workItem: String?, @field:NotNull @field:Positive val adjFactor: BigDecimal?,
                               @field:NotBlank @field:Size(max = 300) val reason: String?)

    /** 설계 B4.1 FeeCalcRequest (facility = 시설물 규모 — fac::api 조회 포트 공개 전까지 요청에 포함) */
    @JvmRecord
    data class FeeCalcRequest(@field:NotNull val asOfDate: LocalDate?, val serviceType: String?,
                              @field:NotNull @field:Valid val facility: FacilityRequest?,
                              val overheadRate: BigDecimal?, val techFeeRate: BigDecimal?,
                              val expenses: List<@Valid ExpenseRequest>?,
                              val manDayOverrides: List<@Valid OverrideRequest>?,
                              @field:DecimalMin("0") @field:DecimalMax(value = "0.5", inclusive = false)
                              val discountRate: BigDecimal?,
                              @field:Positive val validDays: Int?) {

        fun command(): FeeCalcCommand = FeeCalcCommand(asOfDate, serviceType, overheadRate, techFeeRate,
            if (expenses == null) java.util.List.of() else expenses.stream()
                .map { e -> Expense(e.item, e.quantity, e.unitPrice) }.toList(),
            if (manDayOverrides == null) java.util.List.of() else manDayOverrides.stream()
                .map { o -> ManDayOverride(o.workItem, o.adjFactor, o.reason) }.toList())

        fun profile(): FacilityProfile = FacilityProfile(facility!!.facilityClass, facility.grossAreaM2, facility.structure,
            facility.basementFloors, facility.floors, facility.completionYear, facility.inUse)
    }

    @JvmRecord
    data class DiscountDecision(@field:NotBlank @field:Pattern(regexp = "APPROVE|REJECT") val decision: String?,
                                @field:Size(max = 1000) val comment: String?)

    @JvmRecord
    data class SendRequest(val contacts: List<String>?, @field:Size(max = 2000) val message: String?)

    @JvmRecord
    data class RespondRequest(@field:Size(max = 1000) val note: String?)

    @JvmRecord
    data class SimulationRequest(val criteriaCode: String?, val noticeDate: LocalDate?,
                                 @field:Positive val estPrice: BigDecimal?, val serviceType: String?,
                                 @field:NotEmpty val bidRates: List<@NotNull BigDecimal>?, val engineersQualified: Int?,
                                 val engineersRequired: Int?, val creditGrade: String?,
                                 val disabledStandardWorkplace: Boolean = false)

    @JvmRecord
    data class PerformanceRow(@field:Size(max = 40) val certNo: String?, val projectId: UUID?, val facilityId: UUID?,
                              val serviceType: String?, val clientName: String?, val amountKrw: BigDecimal?,
                              val jointShare: BigDecimal?, val startDate: LocalDate?, val endDate: LocalDate?)

    @JvmRecord
    data class PerformanceImport(@field:NotEmpty val rows: List<PerformanceRow>?,
                                 @field:Pattern(regexp = "MIGRATED|SYSTEM") val source: String?)

    @JvmRecord
    data class CollectRequest(@field:NotNull val from: OffsetDateTime?, @field:NotNull val to: OffsetDateTime?)

    @JvmRecord
    data class ContractRequest(val opportunityId: UUID?, val estimateId: UUID?, val clientId: UUID?,
                               @field:NotBlank @field:Size(max = 300) val title: String?,
                               @field:Size(max = 30) val serviceType: String?,
                               @field:NotBlank @field:Pattern(regexp = "COMPETITIVE|PRIVATE_NEGOTIATED|PRIVATE_SECTOR|OVERSEAS")
                               val contractMethod: String?,
                               @field:Size(max = 30) val negotiatedReason: String?,
                               @field:DecimalMin(value = "0", inclusive = false) @field:DecimalMax("100")
                               val jointShare: BigDecimal?,
                               @field:NotNull @field:PositiveOrZero val amount: BigDecimal?,
                               @field:Pattern(regexp = "[A-Z]{3}") val currency: String?,
                               @field:Positive val fxRate: BigDecimal?, val vatIncluded: Boolean = false,
                               @field:NotNull val signDate: LocalDate?,
                               @field:NotNull val startDate: LocalDate?, @field:NotNull val endDate: LocalDate?,
                               val warrantyMonths: Int?,
                               @field:Size(max = 1000) val amountDiffReason: String?, val scanAttachmentId: UUID?)

    @JvmRecord
    data class ContractApproveRequest(val signDeadline: LocalDate?, val signers: List<String>?)

    @JvmRecord
    data class ContractSignRequest(val signedOn: LocalDate?)

    // ------------------------------------------------------------------ 기회 (FR-SAL-014–016)

    @PostMapping("/opportunities")
    @RequirePermission("sal:opportunity:create")
    fun createOpportunity(@Valid @RequestBody r: OpportunityRequest): ResponseEntity<Map<String, Any?>> {
        if (r.probability != null && (r.probability < 0 || r.probability > 100)) {
            throw DomainException(SalCodes.INVALID, "probability 는 0–100")
        }
        val v = opportunities.create(OpportunityService.Create(r.source, r.clientId,
            r.facilityId, r.bidNoticeId, r.serviceType, r.title, r.expectedAmount, r.probability,
            r.expectedClose, r.ownerId))
        return ResponseEntity.created(URI.create("/api/v1/sal/opportunities/" + v["id"]))
            .eTag(IfMatch.etagOf(version(v))).body(v)
    }

    @GetMapping("/opportunities")
    @RequirePermission("sal:opportunity:read")
    fun opportunities(@RequestParam(required = false) stage: String?,
                      @RequestParam(required = false) ownerId: UUID?,
                      @RequestParam(required = false) source: String?,
                      @RequestParam(required = false) autoLead: Boolean?,
                      @RequestParam(defaultValue = "0") page: Int,
                      @RequestParam(defaultValue = "50") size: Int): PageResponse<Map<String, Any?>> {
        val p = Math.max(page, 0)
        val s = Math.min(Math.max(size, 1), 500)
        val total = opportunities.count(stage, ownerId, source, autoLead)
        return PageResponse(opportunities.list(stage, ownerId, source, p, s, autoLead), p, s, total,
            ((total + s - 1) / s).toInt())
    }

    @GetMapping("/opportunities/{id}")
    @RequirePermission("sal:opportunity:read")
    fun opportunity(@PathVariable id: UUID): ResponseEntity<Map<String, Any?>> = withEtag(opportunities.get(id))

    @PostMapping("/opportunities/{id}:move")
    @RequirePermission("sal:opportunity:update")
    fun move(@PathVariable id: UUID,
             @RequestHeader(value = "If-Match", required = false) ifMatch: String?,
             @Valid @RequestBody r: MoveRequest): ResponseEntity<Map<String, Any?>> =
        withEtag(opportunities.move(id, IfMatch.require(ifMatch), r.toStage, r.note, r.lostReason, r.ownerId))

    /** SAL-03 입찰 품의 승인(BIDDING → BID_APPROVED) — EXEC(sal:opportunity:approve), If-Match */
    @PostMapping("/opportunities/{id}:approve-bid")
    @RequirePermission("sal:opportunity:approve")
    fun approveBid(@PathVariable id: UUID,
                   @RequestHeader(value = "If-Match", required = false) ifMatch: String?,
                   @RequestBody(required = false) r: RespondRequest?): ResponseEntity<Map<String, Any?>> =
        withEtag(opportunities.approveBid(id, IfMatch.require(ifMatch), r?.note))

    @GetMapping("/opportunities/{id}/history")
    @RequirePermission("sal:opportunity:read")
    fun history(@PathVariable id: UUID): List<Map<String, Any?>> = opportunities.stageHistory(id)

    @PostMapping("/opportunities/{id}/activities")
    @RequirePermission("sal:opportunity:update")
    fun addActivity(@PathVariable id: UUID, @Valid @RequestBody r: ActivityRequest): Map<String, Any?> =
        opportunities.addActivity(id, r.type, r.summary, r.nextAction, r.nextActionAt)

    @GetMapping("/opportunities/{id}/activities")
    @RequirePermission("sal:opportunity:read")
    fun activities(@PathVariable id: UUID): List<Map<String, Any?>> = opportunities.activities(id)

    // ------------------------------------------------------------------ 대가 산정 · 견적 (FR-SAL-009–012)

    @PostMapping("/fee-calculations")
    @RequirePermission("sal:fee:calculate")
    fun calculate(@Valid @RequestBody r: FeeCalcRequest): Map<String, Any?> {
        if (r.serviceType == null) {
            throw DomainException(SalCodes.INVALID, "serviceType 이 필요합니다")
        }
        return fees.calculateView(r.command(), r.profile())
    }

    @GetMapping("/fee-rules")
    @RequirePermission("sal:fee-rule:read")
    fun feeRules(): List<Map<String, Any?>> = fees.rules()

    @PostMapping("/opportunities/{id}/estimates")
    @RequirePermission("sal:quote:create")
    fun createEstimate(@PathVariable id: UUID, @Valid @RequestBody r: FeeCalcRequest): ResponseEntity<Map<String, Any?>> {
        val v = estimates.createVersion(id, EstimateService.CreateVersion(r.command(), r.profile(),
            r.discountRate, r.validDays), roles())
        return ResponseEntity.created(URI.create("/api/v1/sal/estimates/" + v["id"]))
            .eTag(IfMatch.etagOf(version(v))).body(v)
    }

    @GetMapping("/opportunities/{id}/estimates")
    @RequirePermission("sal:quote:read")
    fun estimateVersions(@PathVariable id: UUID): List<Map<String, Any?>> = estimates.versionsOf(id)

    @GetMapping("/estimates/{id}")
    @RequirePermission("sal:quote:read")
    fun estimate(@PathVariable id: UUID): ResponseEntity<Map<String, Any?>> = withEtag(estimates.get(id))

    @PostMapping("/estimates/{id}:issue")
    @RequirePermission("sal:quote:issue")
    fun issue(@PathVariable id: UUID): ResponseEntity<Map<String, Any?>> = withEtag(estimates.issue(id))

    /** v0.2 BR-SAL-006 — EXEC 전용(sal:discount:approve), If-Match 필수 */
    @PostMapping("/estimates/{id}:approve-discount")
    @RequirePermission("sal:discount:approve")
    fun approveDiscount(@PathVariable id: UUID,
                        @RequestHeader(value = "If-Match", required = false) ifMatch: String?,
                        @Valid @RequestBody r: DiscountDecision): ResponseEntity<Map<String, Any?>> =
        withEtag(estimates.approveDiscount(id, IfMatch.require(ifMatch), r.decision, r.comment))

    @PostMapping("/estimates/{id}:send")
    @RequirePermission("sal:quote:send")
    fun send(@PathVariable id: UUID, @RequestBody(required = false) r: SendRequest?): ResponseEntity<Map<String, Any?>> =
        withEtag(estimates.send(id, if (r == null) java.util.List.of() else r.contacts))

    @PostMapping("/estimates/{id}:accept")
    @RequirePermission("sal:quote:send")
    fun accept(@PathVariable id: UUID,
               @RequestBody(required = false) r: RespondRequest?): ResponseEntity<Map<String, Any?>> =
        withEtag(estimates.respond(id, true, r?.note))

    @PostMapping("/estimates/{id}:reject")
    @RequirePermission("sal:quote:send")
    fun reject(@PathVariable id: UUID,
               @RequestBody(required = false) r: RespondRequest?): ResponseEntity<Map<String, Any?>> =
        withEtag(estimates.respond(id, false, r?.note))

    // ------------------------------------------------------------------ 적격심사 · 실적 (FR-SAL-006, BR-SAL-014)

    @PostMapping("/opportunities/{id}/simulations")
    @RequirePermission("sal:simulation:create")
    fun simulate(@PathVariable id: UUID, @Valid @RequestBody r: SimulationRequest): Map<String, Any?> =
        qualification.simulate(id, QualificationService.Simulate(r.criteriaCode, r.noticeDate,
            r.estPrice, r.serviceType, r.bidRates, r.engineersQualified, r.engineersRequired,
            r.creditGrade, r.disabledStandardWorkplace))

    @PostMapping("/performance-records:import")
    @RequirePermission("sal:performance:write")
    fun importPerformance(@Valid @RequestBody r: PerformanceImport): Map<String, Any?> =
        qualification.importRecords(r.rows!!.stream().map { x ->
            QualificationService.PerformanceInput(
                x.certNo, x.projectId, x.facilityId, x.serviceType, x.clientName, x.amountKrw,
                x.jointShare, x.startDate, x.endDate)
        }.toList(), r.source)

    @GetMapping("/performance-records")
    @RequirePermission("sal:performance:read")
    fun performanceRecords(@RequestParam(required = false) serviceType: String?): List<Map<String, Any?>> =
        qualification.performanceRecords(serviceType)

    // ------------------------------------------------------------------ 공고 수집 (FR-SAL-001·002, BR-SAL-013)

    @GetMapping("/bid-notices")
    @RequirePermission("sal:bid:read")
    fun notices(@RequestParam(required = false) status: String?,
                @RequestParam(required = false) q: String?,
                @RequestParam(defaultValue = "0") page: Int,
                @RequestParam(defaultValue = "50") size: Int): List<Map<String, Any?>> =
        collector.notices(status, q, Math.max(page, 0), Math.min(Math.max(size, 1), 500))

    /** 수동 수집(백필) — 설계는 202 Job, 지금은 동기 실행 후 결과(collect_log 1행) */
    @PostMapping("/bid-notices:collect")
    @RequirePermission("sal:bid:collect")
    fun collect(@Valid @RequestBody r: CollectRequest): Map<String, Any?> =
        BidCollectService.view(collector.backfill(r.from, r.to))

    @PostMapping("/bid-notices:collect-now")
    @RequirePermission("sal:bid:collect")
    fun collectNow(): Map<String, Any?> = BidCollectService.view(collector.runScheduled())

    @GetMapping("/collect-logs")
    @RequirePermission("sal:bid:read")
    fun collectLogs(@RequestParam(defaultValue = "20") limit: Int): List<Map<String, Any?>> =
        collector.collectLogs(Math.min(Math.max(limit, 1), 200))

    // ------------------------------------------------------------------ 계약 (FR-SAL-018–020, B5.2, v0.3)

    @PostMapping("/contracts")
    @RequirePermission("sal:agreement:create")
    fun createContract(@Valid @RequestBody r: ContractRequest): ResponseEntity<Map<String, Any?>> {
        val v = contracts.create(ContractService.Create(r.opportunityId, r.estimateId,
            r.clientId, r.title, r.serviceType, r.contractMethod, r.negotiatedReason, r.jointShare,
            r.amount, r.currency, r.fxRate, r.vatIncluded, r.signDate, r.startDate, r.endDate,
            r.warrantyMonths, r.amountDiffReason, r.scanAttachmentId))
        return ResponseEntity.created(URI.create("/api/v1/sal/contracts/" + v["id"]))
            .eTag(IfMatch.etagOf(version(v))).body(v)
    }

    @GetMapping("/contracts/{id}")
    @RequirePermission("sal:agreement:read")
    fun contract(@PathVariable id: UUID): ResponseEntity<Map<String, Any?>> = withEtag(contracts.get(id))

    /** 사내 결재(EXEC) → 고객 서명 대기 + sal.contract.ready-to-sign */
    @PostMapping("/contracts/{id}:approve")
    @RequirePermission("sal:agreement:approve")
    fun approveContract(@PathVariable id: UUID,
                        @RequestHeader(value = "If-Match", required = false) ifMatch: String?,
                        @RequestBody(required = false) r: ContractApproveRequest?): ResponseEntity<Map<String, Any?>> =
        withEtag(contracts.approve(id, IfMatch.require(ifMatch), r?.signDeadline, r?.signers))

    /** 고객 서명 기록 → 프로젝트 생성 + sal.contract.signed → {contractId, projectId, projectNo} */
    @PostMapping("/contracts/{id}:sign")
    @RequirePermission("sal:agreement:sign")
    fun signContract(@PathVariable id: UUID,
                     @RequestHeader(value = "If-Match", required = false) ifMatch: String?,
                     @RequestBody(required = false) r: ContractSignRequest?): ResponseEntity<Map<String, Any?>> =
        withEtag(contracts.sign(id, IfMatch.require(ifMatch), r?.signedOn))

    private companion object {
        fun version(v: Map<String, Any?>): Long = (v["version"] as Number).toLong()

        fun withEtag(v: Map<String, Any?>): ResponseEntity<Map<String, Any?>> =
            ResponseEntity.ok().eTag(IfMatch.etagOf(version(v))).body(v)

        fun roles(): Set<String> =
            AtomAuthentication.currentPrincipal()
                .map { p -> p.roles.stream().map { it.name }.collect(Collectors.toSet()) }
                .orElse(java.util.Set.of())
    }
}
