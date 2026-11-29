@file:Suppress("PLATFORM_CLASS_MAPPED_TO_KOTLIN") // java.util.Map.of — Java 와 같은 불변 응답 의미 유지

package com.atomeng.erp.dem.adapter.`in`.web

import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.common.web.http.IfMatch
import com.atomeng.erp.dem.application.AdjacentSurveyService
import com.atomeng.erp.dem.application.DailyLogService
import com.atomeng.erp.dem.application.DemProjectService
import com.atomeng.erp.dem.application.EvidenceService
import com.atomeng.erp.dem.application.StructuralService
import com.atomeng.erp.dem.application.SupervisorService
import jakarta.validation.Valid
import jakarta.validation.constraints.DecimalMax
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotEmpty
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Pattern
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
 * /api/v1/dem (설계 10 B4). POST 는 공통 Idempotency-Key 필터(현장 앱 X-Client-Id=field-app 이면 필수), 감리일지는
 * 오프라인 동기화 멱등 키 clientOpId(본문) + 선택 If-Match. 감리일지 작성은 8.2 표 셀 권한 dem:supervision-log:*,
 * 그 외는 DEM 세부 권한(V0029).
 *
 * 요청 레코드의 Bean Validation 은 `@field:` 로 필드에 붙인다(Java record 컴포넌트 제약이 필드로 가던 것과 같게).
 * Java 의 `List<@Valid X>`(원소 cascade)는 `@field:Valid` 를 리스트 필드에 붙여 같은 원소 cascade 로 옮겼다.
 */
@RestController
@RequestMapping("/api/v1/dem")
internal class DemController(
    private val projects: DemProjectService,
    private val supervisors: SupervisorService,
    private val logs: DailyLogService,
    private val evidence: EvidenceService,
    private val structural: StructuralService,
    private val surveys: AdjacentSurveyService,
) {

    @JvmRecord
    data class PackageRequest(
        @field:NotNull @field:Pattern(regexp = PACKAGE_TYPES) val packageType: String?,
        val facilityId: UUID?,
        @field:Pattern(regexp = "ko|en|vi|ru") val locale: String?,
        @field:Size(max = 40) val designCode: String?,
        @field:Pattern(regexp = "[A-Z]{3}") val currency: String?,
        val fxRateSnapshot: BigDecimal?,
        val plannedStart: LocalDate?,
        val plannedEnd: LocalDate?,
    )

    @JvmRecord
    data class ProjectRequest(@field:NotNull val projectId: UUID?, val buildingId: UUID?,
                              @field:NotEmpty @field:Valid val packages: List<PackageRequest>?)

    @JvmRecord
    data class TransitionRequest(@field:NotBlank val to: String?)

    @JvmRecord
    data class CompleteRequest(val completedOn: LocalDate?, val submissionId: UUID?)

    @JvmRecord
    data class SubmissionRequest(
        @field:NotBlank @field:Size(max = 100) val authorityName: String?,
        @field:NotNull @field:Pattern(regexp = "PLAN_PERMIT|START_NOTICE|SUPERVISION_REPORT|COMPLETION")
        val submissionType: String?,
        val submittedAt: Instant?,
        @field:Size(max = 60) val receiptNo: String?,
        @field:Pattern(regexp = "SUBMITTED|SUPPLEMENT_REQUESTED|ACCEPTED") val status: String?,
        val bundleAttachmentIds: List<UUID>?,
    )

    @JvmRecord
    data class AssignRequest(
        @field:NotNull val employeeId: UUID?,
        @field:NotNull @field:Pattern(regexp = "CHIEF|ASSISTANT") val role: String?,
        @field:NotNull val validFrom: LocalDate?,
        val validTo: LocalDate?,
        @field:Size(max = 1000) val reason: String?,
        val basisAttachmentId: UUID?,
    )

    @JvmRecord
    data class ReleaseRequest(@field:NotNull val releasedOn: LocalDate?, @field:Size(max = 60) val reason: String?)

    @JvmRecord
    data class ChecklistItemRequest(
        @field:NotNull val templateItemId: UUID?,
        @field:NotNull @field:Pattern(regexp = "PASS|FAIL|NA") val result: String?,
        @field:Pattern(regexp = "LOW|MEDIUM|HIGH|CRITICAL") val severity: String?,
        @field:Size(max = 2000) val note: String?,
        val photoIds: List<UUID>?,
    )

    @JvmRecord
    data class DailyLogRequest(
        @field:NotNull val clientOpId: UUID?,
        @field:NotNull
        @field:Pattern(regexp = "TEMPORARY|ASBESTOS_CHECK|UPPER_DEMOLITION|LOWER_DEMOLITION|DEBRIS_OUT")
        val phaseCode: String?,
        @field:Min(0) @field:Max(100) val progressPct: Int?,
        @field:Min(0) val workersCount: Int?,
        val weather: Map<String, Any?>?,
        val equipment: List<Map<String, Any?>>?,
        @field:Valid val checklist: List<ChecklistItemRequest>?,
        @field:Size(max = 4000) val remarks: String?,
        val deviceSignedAt: Instant?,
        val submit: Boolean = false,
    )

    @JvmRecord
    data class AmendRequest(@field:NotBlank val fieldPath: String?, val newValue: Any?,
                            @field:NotBlank @field:Size(max = 2000) val reason: String?)

    @JvmRecord
    data class AmendmentDecisionRequest(@field:Size(max = 2000) val note: String?)

    @JvmRecord
    data class PhotoRequest(
        @field:NotNull val attachmentId: UUID?,
        @field:NotNull @field:Pattern(regexp = "^[0-9a-fA-F]{64}$") val sha256: String?,
        @field:NotNull val workPackageId: UUID?,
        val capturedAt: Instant?,
        @field:DecimalMin("-90") @field:DecimalMax("90") val lat: BigDecimal?,
        @field:DecimalMin("-180") @field:DecimalMax("180") val lng: BigDecimal?,
        @field:Size(max = 80) val deviceId: String?,
    )

    @JvmRecord
    data class DocumentRequest(
        @field:NotBlank @field:Size(max = 40) val docNo: String?,
        @field:NotBlank @field:Size(max = 200) val title: String?,
        @field:Size(max = 20) val discipline: String?,
        val isInput: Boolean = false,
    )

    @JvmRecord
    data class RevisionRequest(@field:NotNull val fileAttachmentId: UUID?,
                               @field:Size(max = 2000) val changeSummary: String?, val modelVersionId: UUID?,
                               val dependsOn: List<UUID>?)

    @JvmRecord
    data class ReplaceFileRequest(@field:NotNull val fileAttachmentId: UUID?,
                                  @field:Size(max = 2000) val changeSummary: String?)

    @JvmRecord
    data class ModelVersionRequest(
        @field:NotBlank @field:Size(max = 40) val software: String?,
        @field:NotNull val fileAttachmentId: UUID?,
        val loadCombinations: Map<String, Any?>?,
        @field:Size(max = 40) val designCode: String?,
        @field:NotBlank val changeSummary: String?,
    )

    @JvmRecord
    data class TransmittalRequest(
        @field:NotNull val workPackageId: UUID?,
        @field:NotNull @field:Pattern(regexp = "FOR_REVIEW|FOR_APPROVAL|FOR_CONSTRUCTION") val purpose: String?,
        @field:NotEmpty val revisionIds: List<UUID>?,
        val recipientClientId: UUID?,
        @field:Size(max = 200) val recipientName: String?,
    )

    @JvmRecord
    data class CommentRequest(
        @field:Size(max = 20) val commentNo: String?,
        @field:Pattern(regexp = "INTERNAL|CLIENT|AUTHORITY|EXTERNAL_DESIGNER") val source: String?,
        @field:Pattern(regexp = "MINOR|MAJOR|CRITICAL") val severity: String?,
        @field:NotBlank val body: String?,
        val markup: Map<String, Any?>?,
    )

    @JvmRecord
    data class ReplyRequest(
        @field:NotBlank val body: String?,
        @field:NotNull @field:Pattern(regexp = "RESPONDED|ACCEPTED|REJECTED|CLOSED") val resultingStatus: String?,
    )

    @JvmRecord
    data class DefectRequest(
        @field:NotBlank @field:Size(max = 30) val defectNo: String?,
        @field:NotBlank @field:Size(max = 10) val floor: String?,
        @field:NotBlank @field:Size(max = 60) val memberRef: String?,
        @field:NotBlank @field:Size(max = 30) val defectType: String?,
        @field:NotNull val x: BigDecimal?,
        @field:NotNull val y: BigDecimal?,
        val crackWidthMm: BigDecimal?,
        val lengthMm: BigDecimal?,
        val photoId: UUID?,
    )

    @JvmRecord
    data class SurveyRequest(
        val adjacentBuildingId: UUID?,
        @field:NotBlank @field:Size(max = 200) val adjacentName: String?,
        @field:NotNull @field:Pattern(regexp = "PRE|POST") val phase: String?,
        @field:NotNull val surveyedOn: LocalDate?,
        @field:Size(max = 40) val drawingVersion: String?,
        @field:Valid val defects: List<DefectRequest>?,
    )

    @JvmRecord
    data class ComparisonRequest(@field:NotNull val preSurveyId: UUID?, @field:NotNull val postSurveyId: UUID?)

    // ------------------------------------------------------------------ 프로젝트 · 업무 패키지 (FR-DEM-001, A6.1)

    @PostMapping("/projects")
    @RequirePermission(value = "dem:project:create", scopeCheckedInService = true)
    fun createProject(@Valid @RequestBody r: ProjectRequest): ResponseEntity<Map<String, Any?>> {
        val body = projects.create(DemProjectService.Create(r.projectId, r.buildingId, r.packages!!.stream()
            .map { p ->
                DemProjectService.PackageSpec(p.packageType, p.facilityId, p.locale, p.designCode, p.currency,
                    p.fxRateSnapshot, p.plannedStart, p.plannedEnd)
            }.toList()))
        return ResponseEntity.created(URI.create("/api/v1/dem/projects/" + r.projectId))
            .eTag(IfMatch.etagOf((body["version"] as Number).toLong())).body(body)
    }

    @GetMapping("/projects/{projectId}")
    @RequirePermission(value = "dem:project:read", projectIdParam = "projectId")
    fun project(@PathVariable projectId: UUID): ResponseEntity<Map<String, Any?>> {
        val body = projects.view(projectId)
        return ResponseEntity.ok().eTag(IfMatch.etagOf((body["version"] as Number).toLong())).body(body)
    }

    @PostMapping("/projects/{projectId}:transition")
    @RequirePermission(value = "dem:project:transition", projectIdParam = "projectId")
    fun transition(@PathVariable projectId: UUID,
                   @RequestHeader(value = "If-Match", required = false) ifMatch: String?,
                   @Valid @RequestBody r: TransitionRequest): ResponseEntity<Map<String, Any?>> {
        val body = projects.transition(projectId, r.to, if (ifMatch == null) null else IfMatch.require(ifMatch))
        return ResponseEntity.ok().eTag(IfMatch.etagOf((body["version"] as Number).toLong())).body(body)
    }

    /** 해체 완료 신고 → COMPLETING + dem.demolition.completed (FAC 멸실 처리) */
    @PostMapping("/projects/{projectId}:complete-demolition")
    @RequirePermission(value = "dem:project:transition", projectIdParam = "projectId")
    fun completeDemolition(@PathVariable projectId: UUID,
                           @RequestBody(required = false) r: CompleteRequest?): Map<String, Any?> =
        projects.completeDemolition(projectId, r?.completedOn, r?.submissionId)

    @PostMapping("/projects/{projectId}:close")
    @RequirePermission(value = "dem:project:transition", projectIdParam = "projectId")
    fun close(@PathVariable projectId: UUID): Map<String, Any?> = projects.close(projectId)

    @PostMapping("/projects/{projectId}/submissions")
    @RequirePermission(value = "dem:submission:write", projectIdParam = "projectId")
    @ResponseStatus(HttpStatus.CREATED)
    fun submission(@PathVariable projectId: UUID, @Valid @RequestBody r: SubmissionRequest): Map<String, Any?> =
        projects.submit(projectId, DemProjectService.Submission(r.authorityName, r.submissionType, r.submittedAt,
            r.receiptNo, r.status, r.bundleAttachmentIds))

    // ------------------------------------------------------------------ 감리자 (FR-DEM-002)

    @PostMapping("/work-packages/{workPackageId}/supervisors")
    @RequirePermission(value = "dem:supervisor:assign", scopeCheckedInService = true)
    @ResponseStatus(HttpStatus.CREATED)
    fun assign(@PathVariable workPackageId: UUID, @Valid @RequestBody r: AssignRequest): Map<String, Any?> =
        supervisors.assign(workPackageId, SupervisorService.Assign(r.employeeId, r.role, r.validFrom, r.validTo,
            r.reason, r.basisAttachmentId))

    @GetMapping("/work-packages/{workPackageId}/supervisors")
    @RequirePermission(value = "dem:supervisor:read", scopeCheckedInService = true)
    fun supervisors(@PathVariable workPackageId: UUID): Map<String, Any?> = supervisors.listWithAlerts(workPackageId)

    @PostMapping("/supervisors/{assignmentId}:release")
    @RequirePermission(value = "dem:supervisor:assign", scopeCheckedInService = true)
    fun release(@PathVariable assignmentId: UUID, @Valid @RequestBody r: ReleaseRequest): Map<String, Any?> =
        supervisors.release(assignmentId, r.releasedOn!!, r.reason)

    // ------------------------------------------------------------------ 점검표 · 감리일지 (FR-DEM-006·007)

    @GetMapping("/checklist-templates/{phaseCode}")
    @RequirePermission("dem:checklist:read")
    fun template(@PathVariable phaseCode: String,
                 @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) date: LocalDate): Map<String, Any?> =
        logs.resolveTemplate(phaseCode, date)

    /** 감리일지 업서트(오프라인 동기화 멱등: clientOpId) — 200, 잠금 이후 도착이면 202 + amendmentPending */
    @PutMapping("/daily-logs/{workPackageId}/{date}")
    @RequirePermission(value = "dem:supervision-log:create", scopeCheckedInService = true)
    fun upsertLog(@PathVariable workPackageId: UUID,
                  @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) date: LocalDate,
                  @RequestHeader(value = "If-Match", required = false) ifMatch: String?,
                  @Valid @RequestBody r: DailyLogRequest): ResponseEntity<Map<String, Any?>> {
        val result = logs.upsert(workPackageId, date, DailyLogService.Upsert(r.clientOpId, r.phaseCode,
            r.progressPct, r.workersCount, r.weather, r.equipment, r.checklist?.stream()?.map { c ->
                DailyLogService.ChecklistInput(c.templateItemId, c.result, c.severity, c.note, c.photoIds)
            }?.toList(), r.remarks, r.deviceSignedAt, r.submit),
            if (ifMatch == null) null else IfMatch.require(ifMatch))
        val b = ResponseEntity.status(result.httpStatus).eTag(IfMatch.etagOf(result.version))
        if (true == result.body!!["replayed"]) {
            b.header("Idempotent-Replayed", "true")
        }
        return b.body(result.body)
    }

    @GetMapping("/daily-logs/{logId}")
    @RequirePermission(value = "dem:supervision-log:read", scopeCheckedInService = true)
    fun log(@PathVariable logId: UUID): ResponseEntity<Map<String, Any?>> {
        val body = logs.read(logId)
        return ResponseEntity.ok().eTag(IfMatch.etagOf(body["version"] as Long)).body(body)
    }

    @PostMapping("/daily-logs/{logId}/amendments")
    @RequirePermission(value = "dem:log-amendment:create", scopeCheckedInService = true)
    @ResponseStatus(HttpStatus.CREATED)
    fun amend(@PathVariable logId: UUID, @Valid @RequestBody r: AmendRequest): Map<String, Any?> =
        logs.amend(logId, r.fieldPath, r.newValue, r.reason)

    /** DEM-03(b) 정정 요청(PENDING) 승인 — 요청자 · 일지 작성자 아닌 승인 권한자(PM 투입 · EXEC) */
    @PostMapping("/daily-logs/{logId}/amendments/{amendmentId}:approve")
    @RequirePermission(value = "dem:supervision-log:approve", scopeCheckedInService = true)
    fun approveAmendment(@PathVariable logId: UUID, @PathVariable amendmentId: UUID,
                         @Valid @RequestBody(required = false) r: AmendmentDecisionRequest?): Map<String, Any?> =
        logs.decideAmendment(logId, amendmentId, true, r?.note)

    /** DEM-03(b) 정정 요청 반려(사유 note 필수) */
    @PostMapping("/daily-logs/{logId}/amendments/{amendmentId}:reject")
    @RequirePermission(value = "dem:supervision-log:approve", scopeCheckedInService = true)
    fun rejectAmendment(@PathVariable logId: UUID, @PathVariable amendmentId: UUID,
                        @Valid @RequestBody(required = false) r: AmendmentDecisionRequest?): Map<String, Any?> =
        logs.decideAmendment(logId, amendmentId, false, r?.note)

    /** 운영 · 시험용 즉시 잠금(스케줄러와 같은 로직) */
    @PostMapping("/daily-logs:lock-due")
    @RequirePermission("dem:log-lock:run")
    fun lockDue(): Map<String, Any?> = java.util.Map.of("locked", logs.lockDue())

    // ------------------------------------------------------------------ 증거 사진 (FR-DEM-008)

    @PostMapping("/evidence/photos")
    @RequirePermission(value = "dem:evidence:register", scopeCheckedInService = true)
    fun registerPhoto(@Valid @RequestBody r: PhotoRequest): ResponseEntity<Map<String, Any?>> {
        val res = evidence.register(EvidenceService.Register(r.attachmentId, r.sha256, r.workPackageId,
            r.capturedAt, r.lat, r.lng, r.deviceId))
        return ResponseEntity.status(if (res.created) HttpStatus.CREATED else HttpStatus.OK).body(res.body)
    }

    @GetMapping("/evidence/photos/{photoId}/verify")
    @RequirePermission(value = "dem:evidence:verify", scopeCheckedInService = true)
    fun verifyPhoto(@PathVariable photoId: UUID): Map<String, Any?> = evidence.verify(photoId)

    @GetMapping("/work-packages/{workPackageId}/evidence")
    @RequirePermission(value = "dem:evidence:verify", scopeCheckedInService = true)
    fun evidenceManifest(@PathVariable workPackageId: UUID): List<Map<String, Any?>> =
        evidence.manifest(workPackageId)

    // ------------------------------------------------------------------ 도서 · 리비전 · Transmittal · 의견 (FR-DEM-012~014)

    @PostMapping("/work-packages/{workPackageId}/documents")
    @RequirePermission(value = "dem:revision:write", scopeCheckedInService = true)
    @ResponseStatus(HttpStatus.CREATED)
    fun document(@PathVariable workPackageId: UUID, @Valid @RequestBody r: DocumentRequest): Map<String, Any?> =
        structural.createDocument(workPackageId, r.docNo, r.title, r.discipline, r.isInput)

    @GetMapping("/documents/{documentId}")
    @RequirePermission(value = "dem:revision:read", scopeCheckedInService = true)
    fun getDocument(@PathVariable documentId: UUID): Map<String, Any?> = structural.readDocument(documentId)

    @PostMapping("/documents/{documentId}/revisions")
    @RequirePermission(value = "dem:revision:write", scopeCheckedInService = true)
    @ResponseStatus(HttpStatus.CREATED)
    fun revision(@PathVariable documentId: UUID, @Valid @RequestBody r: RevisionRequest): Map<String, Any?> =
        structural.createRevision(documentId, StructuralService.NewRevision(r.fileAttachmentId, r.changeSummary,
            r.modelVersionId, r.dependsOn))

    @PostMapping("/revisions/{revisionId}:replace-file")
    @RequirePermission(value = "dem:revision:write", scopeCheckedInService = true)
    fun replaceFile(@PathVariable revisionId: UUID, @Valid @RequestBody r: ReplaceFileRequest): Map<String, Any?> =
        structural.replaceFile(revisionId, r.fileAttachmentId, r.changeSummary)

    @PostMapping("/revisions/{revisionId}:request-review")
    @RequirePermission(value = "dem:revision:write", scopeCheckedInService = true)
    fun requestReview(@PathVariable revisionId: UUID): Map<String, Any?> =
        structural.move(revisionId, "request-review")

    @PostMapping("/revisions/{revisionId}:approve")
    @RequirePermission(value = "dem:revision:approve", scopeCheckedInService = true)
    fun approve(@PathVariable revisionId: UUID): Map<String, Any?> = structural.move(revisionId, "approve")

    @PostMapping("/revisions/{revisionId}:reject")
    @RequirePermission(value = "dem:revision:approve", scopeCheckedInService = true)
    fun reject(@PathVariable revisionId: UUID): Map<String, Any?> = structural.move(revisionId, "reject")

    @PostMapping("/work-packages/{workPackageId}/model-versions")
    @RequirePermission(value = "dem:revision:write", scopeCheckedInService = true)
    @ResponseStatus(HttpStatus.CREATED)
    fun modelVersion(@PathVariable workPackageId: UUID, @Valid @RequestBody r: ModelVersionRequest): Map<String, Any?> =
        structural.createModelVersion(workPackageId, StructuralService.ModelVersion(r.software, r.fileAttachmentId,
            r.loadCombinations, r.designCode, r.changeSummary))

    @PostMapping("/transmittals")
    @RequirePermission(value = "dem:transmittal:issue", scopeCheckedInService = true)
    @ResponseStatus(HttpStatus.CREATED)
    fun transmittal(@Valid @RequestBody r: TransmittalRequest): Map<String, Any?> =
        structural.issue(StructuralService.Issue(r.workPackageId, r.purpose, r.revisionIds, r.recipientClientId,
            r.recipientName))

    @PostMapping("/revisions/{revisionId}/comments")
    @RequirePermission(value = "dem:comment:write", scopeCheckedInService = true)
    @ResponseStatus(HttpStatus.CREATED)
    fun comment(@PathVariable revisionId: UUID, @Valid @RequestBody r: CommentRequest): Map<String, Any?> =
        structural.addComment(revisionId, StructuralService.NewComment(r.commentNo, r.source, r.severity, r.body,
            r.markup))

    @GetMapping("/revisions/{revisionId}/comments")
    @RequirePermission(value = "dem:revision:read", scopeCheckedInService = true)
    fun comments(@PathVariable revisionId: UUID): List<Map<String, Any?>> = structural.comments(revisionId)

    @PostMapping("/comments/{commentId}/replies")
    @RequirePermission(value = "dem:comment:write", scopeCheckedInService = true)
    @ResponseStatus(HttpStatus.CREATED)
    fun reply(@PathVariable commentId: UUID, @Valid @RequestBody r: ReplyRequest): Map<String, Any?> =
        structural.reply(commentId, r.body, r.resultingStatus)

    // ------------------------------------------------------------------ 인접건축물 사전 · 사후 (FR-DEM-018)

    @PostMapping("/projects/{projectId}/adjacent-surveys")
    @RequirePermission(value = "dem:survey:write", projectIdParam = "projectId")
    @ResponseStatus(HttpStatus.CREATED)
    fun survey(@PathVariable projectId: UUID, @Valid @RequestBody r: SurveyRequest): Map<String, Any?> =
        surveys.createSurvey(projectId, AdjacentSurveyService.Survey(r.adjacentBuildingId, r.adjacentName, r.phase,
            r.surveyedOn, r.drawingVersion, r.defects?.stream()?.map { d ->
                AdjacentSurveyService.DefectInput(d.defectNo, d.floor, d.memberRef, d.defectType, d.x, d.y,
                    d.crackWidthMm, d.lengthMm, d.photoId)
            }?.toList()))

    @PostMapping("/projects/{projectId}/adjacent-comparisons")
    @RequirePermission(value = "dem:survey:write", projectIdParam = "projectId")
    @ResponseStatus(HttpStatus.CREATED)
    fun compare(@PathVariable projectId: UUID, @Valid @RequestBody r: ComparisonRequest): Map<String, Any?> =
        surveys.compare(projectId, r.preSurveyId, r.postSurveyId)

    companion object {
        const val PACKAGE_TYPES = "DEM_PLAN|DEM_SAFETY|DEM_TEMP|DEM_SUPERVISION|STR_DESIGN|STR_REVIEW|STR_SUPERVISION|VE"
    }
}
