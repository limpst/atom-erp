package com.atomeng.erp.hrq.adapter.`in`.web

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.audit.Audited
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.CoreErrors
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.erp.hrq.application.DisabilityEvidenceService
import com.atomeng.erp.hrq.application.DisabilityProfileService
import com.atomeng.erp.hrq.application.HrqErrors
import com.atomeng.erp.hrq.application.HrqImportService
import com.atomeng.erp.hrq.application.WageMonthService
import com.atomeng.erp.hrq.domain.workplace.StandardWorkplaceMetrics.Severity
import jakarta.validation.Valid
import jakarta.validation.constraints.DecimalMax
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import java.io.IOException
import java.io.UncheckedIOException
import java.math.BigDecimal
import java.nio.charset.StandardCharsets
import java.time.Clock
import java.time.LocalDate
import java.util.UUID
import org.springframework.http.ContentDisposition
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RequestPart
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.multipart.MultipartFile

/**
 * 장애 정보 · 월 임금 입력 + CSV 일괄 업로드 (/api/v1/hrq, 2026-12-03 묶음 Q — BR-HRQ-010, V0079).
 *
 * 권한: 입력은 ADMIN(인사)만 — hrq:disability:write · hrq:wage:write. 조회는 기존 그대로 — 장애 정보 hrq:disability:read(ADMIN · AUDITOR),
 * 월 임금 hrq:wage:read(같은 두 역할, V0079). 모두 ALL 범위.
 * 감사: 장애 정보에 닿는 모든 호출에 @Audited — 조회 VIEW_PII(응답 본문은 감사에 넣지 않음), 등록 CREATE · 수정 · 종료 · CSV 확정 UPDATE.
 * 응답 · 로그 노출 최소화: 쓰기 응답 · 목록 · CSV 미리보기에는 장애 정도가 없다. 장애 정도는 한 사람 상세(VIEW_PII)에서만.
 * 요청 DTO 는 Bean Validation 이 422 를 내도록 nullable + `@field:` 제약.
 */
@RestController
@RequestMapping("/api/v1/hrq")
internal class HrqInputController(
    private val disability: DisabilityProfileService,
    private val evidence: DisabilityEvidenceService,
    private val wages: WageMonthService,
    private val imports: HrqImportService,
    private val actor: CurrentActor,
    private val clock: Clock,
) {

    @JvmRecord
    data class DisabilityRequest(
        @field:NotNull @field:Pattern(regexp = "SEVERE|MILD") val severity: String?,
        @field:NotNull val recognizedOn: LocalDate?,
        val validTo: LocalDate?,
        val evidenceId: UUID?,
        /** 수정 때 필수(2~500자). 등록 때는 무시 */
        @field:Size(max = 500) val reason: String?,
        /** 수정 때 읽은 revision(낙관적 잠금). 비우면 검사 안 함 */
        @field:Min(1) val revision: Int?,
    )

    @JvmRecord
    data class EndRequest(
        @field:NotNull val endOn: LocalDate?,
        @field:NotBlank @field:Size(min = 2, max = 500) val reason: String?,
        @field:Min(1) val revision: Int?,
    )

    @JvmRecord
    data class WageRequest(
        @field:NotNull @field:Pattern(regexp = "^\\d{4}(0[1-9]|1[0-2])$") val yearMonth: String?,
        @field:NotNull @field:DecimalMin("0") @field:DecimalMax("9999999999999") val paidAmount: BigDecimal?,
        @field:NotNull @field:DecimalMin(value = "0", inclusive = false) @field:DecimalMax("744") val paidHours: BigDecimal?,
        val minWageExempt: Boolean = false,
        @field:Size(max = 200) val exemptBasis: String?,
        @field:Size(max = 500) val basisNote: String?,
    )

    @JvmRecord
    data class WageCorrection(
        @field:NotNull @field:DecimalMin("0") @field:DecimalMax("9999999999999") val paidAmount: BigDecimal?,
        @field:NotNull @field:DecimalMin(value = "0", inclusive = false) @field:DecimalMax("744") val paidHours: BigDecimal?,
        val minWageExempt: Boolean = false,
        @field:Size(max = 200) val exemptBasis: String?,
        @field:Size(max = 500) val basisNote: String?,
        @field:NotBlank @field:Size(min = 2, max = 500) val reason: String?,
        @field:Min(1) val revision: Int?,
    )

    /** CSV 본문(UTF-8 글자). Android 는 파일 선택 대신 붙여 넣기도 쓴다 */
    @JvmRecord
    data class CsvRequest(@field:NotNull @field:Size(max = 1_000_000) val csv: String?)

    // ------------------------------------------------------------------ 장애 정보

    @GetMapping("/disability-profiles")
    @RequirePermission("hrq:disability:read")
    @Audited(module = "HRQ", action = AuditLog.Action.VIEW_PII, targetType = "DisabilityProfileList", targetIdExpr = "", recordResult = false)
    fun disabilityList(): List<DisabilityProfileService.Summary> = disability.summaries(HrqErrors.today(clock))

    @GetMapping("/employees/{id}/disability")
    @RequirePermission("hrq:disability:read")
    @Audited(module = "HRQ", action = AuditLog.Action.VIEW_PII, targetType = "DisabilityProfile", targetIdExpr = "#id", recordResult = false)
    fun disabilityDetail(@PathVariable id: UUID): Map<String, Any?> =
        linkedMapOf("profile" to disability.detail(id), "evidence" to evidence.list(id))

    @PostMapping("/employees/{id}/disability")
    @ResponseStatus(HttpStatus.CREATED)
    @RequirePermission("hrq:disability:write")
    @Audited(module = "HRQ", action = AuditLog.Action.CREATE, targetType = "DisabilityProfile", targetIdExpr = "#id")
    fun registerDisability(@PathVariable id: UUID, @Valid @RequestBody r: DisabilityRequest): DisabilityProfileService.Saved =
        disability.register(id, Severity.valueOf(r.severity!!), r.recognizedOn!!, r.validTo, r.evidenceId, actor.actorIdOrSystem())

    @PutMapping("/employees/{id}/disability")
    @RequirePermission("hrq:disability:write")
    @Audited(module = "HRQ", action = AuditLog.Action.UPDATE, targetType = "DisabilityProfile", targetIdExpr = "#id")
    fun updateDisability(@PathVariable id: UUID, @Valid @RequestBody r: DisabilityRequest): DisabilityProfileService.Saved =
        disability.update(id, r.revision, Severity.valueOf(r.severity!!), r.recognizedOn!!, r.validTo, r.evidenceId, r.reason,
            actor.actorIdOrSystem())

    @PostMapping("/employees/{id}/disability:end")
    @RequirePermission("hrq:disability:write")
    @Audited(module = "HRQ", action = AuditLog.Action.UPDATE, targetType = "DisabilityProfile", targetIdExpr = "#id")
    fun endDisability(@PathVariable id: UUID, @Valid @RequestBody r: EndRequest): DisabilityProfileService.Saved =
        disability.end(id, r.revision, r.endOn!!, r.reason, actor.actorIdOrSystem())

    /** 근거 문서(PDF · PNG · JPEG, 5 MB 이하) — 암호문으로 저장, 응답에 파일 이름 없음 */
    @PostMapping(value = ["/employees/{id}/disability/evidence"], consumes = ["multipart/form-data"])
    @ResponseStatus(HttpStatus.CREATED)
    @RequirePermission("hrq:disability:write")
    @Audited(module = "HRQ", action = AuditLog.Action.CREATE, targetType = "DisabilityEvidence", targetIdExpr = "#result.id")
    fun uploadEvidence(@PathVariable id: UUID, @RequestPart("file") file: MultipartFile): DisabilityEvidenceService.Stored {
        if (file.size > DisabilityEvidenceService.MAX_BYTES) {
            throw DomainException(CoreErrors.PAYLOAD_TOO_LARGE, "근거 문서는 5 MB 이하")
        }
        val bytes = try {
            file.bytes
        } catch (e: IOException) {
            throw UncheckedIOException(e)
        }
        return evidence.store(id, file.originalFilename, bytes, actor.actorIdOrSystem())
    }

    @GetMapping("/employees/{id}/disability/evidence/{evidenceId}")
    @RequirePermission("hrq:disability:read")
    @Audited(module = "HRQ", action = AuditLog.Action.VIEW_PII, targetType = "DisabilityEvidence", targetIdExpr = "#evidenceId",
        recordResult = false)
    fun downloadEvidence(@PathVariable id: UUID, @PathVariable evidenceId: UUID): ResponseEntity<ByteArray> {
        val c = evidence.read(id, evidenceId)
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(c.mimeType))
            .header(HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename(c.fileName, StandardCharsets.UTF_8).build().toString())
            .header(HttpHeaders.CACHE_CONTROL, "no-store")
            .body(c.bytes)
    }

    // ------------------------------------------------------------------ 월 임금

    @GetMapping("/wages")
    @RequirePermission("hrq:wage:read")
    fun wageMonth(@RequestParam(required = false) ym: String?): List<WageMonthService.WageRow> = wages.month(ym)

    @GetMapping("/employees/{id}/wages/{ym}/revisions")
    @RequirePermission("hrq:wage:read")
    fun wageRevisions(@PathVariable id: UUID, @PathVariable ym: String): List<WageMonthService.Revision> = wages.revisions(id, ym)

    @PostMapping("/employees/{id}/wages")
    @ResponseStatus(HttpStatus.CREATED)
    @RequirePermission("hrq:wage:write")
    fun registerWage(@PathVariable id: UUID, @Valid @RequestBody r: WageRequest): WageMonthService.Revision =
        wages.register(id, r.yearMonth!!, WageMonthService.Input(r.paidAmount!!, r.paidHours!!, r.minWageExempt,
            r.exemptBasis?.trim()?.ifEmpty { null }, r.basisNote?.trim()?.ifEmpty { null }), actor.actorIdOrSystem())

    @PostMapping("/employees/{id}/wages/{ym}:correct")
    @RequirePermission("hrq:wage:write")
    fun correctWage(@PathVariable id: UUID, @PathVariable ym: String, @Valid @RequestBody r: WageCorrection): WageMonthService.Revision =
        wages.correct(id, ym, r.revision, WageMonthService.Input(r.paidAmount!!, r.paidHours!!, r.minWageExempt,
            r.exemptBasis?.trim()?.ifEmpty { null }, r.basisNote?.trim()?.ifEmpty { null }), r.reason, actor.actorIdOrSystem())

    // ------------------------------------------------------------------ CSV 일괄 업로드

    @PostMapping("/wages/imports:preview")
    @RequirePermission("hrq:wage:write")
    fun previewWages(@Valid @RequestBody r: CsvRequest): HrqImportService.Preview =
        imports.preview(HrqImportService.Kind.WAGE, r.csv, actor.actorIdOrSystem())

    @PostMapping("/wages/imports/{batchId}:confirm")
    @RequirePermission("hrq:wage:write")
    fun confirmWages(@PathVariable batchId: UUID): HrqImportService.Confirmed =
        imports.confirm(HrqImportService.Kind.WAGE, batchId, actor.actorIdOrSystem())

    @PostMapping("/wages/imports/{batchId}:discard")
    @RequirePermission("hrq:wage:write")
    fun discardWages(@PathVariable batchId: UUID): Map<String, Any> =
        imports.discard(HrqImportService.Kind.WAGE, batchId, actor.actorIdOrSystem())

    /** 장애 정보 CSV 미리보기 — 응답에 장애 정도 없음. 원본은 암호문으로 24시간만 */
    @PostMapping("/disability/imports:preview")
    @RequirePermission("hrq:disability:write")
    @Audited(module = "HRQ", action = AuditLog.Action.CREATE, targetType = "DisabilityImportBatch", targetIdExpr = "#result.batchId",
        recordResult = false)
    fun previewDisability(@Valid @RequestBody r: CsvRequest): HrqImportService.Preview =
        imports.preview(HrqImportService.Kind.DISABILITY, r.csv, actor.actorIdOrSystem())

    @PostMapping("/disability/imports/{batchId}:confirm")
    @RequirePermission("hrq:disability:write")
    @Audited(module = "HRQ", action = AuditLog.Action.UPDATE, targetType = "DisabilityImportBatch", targetIdExpr = "#batchId")
    fun confirmDisability(@PathVariable batchId: UUID): HrqImportService.Confirmed =
        imports.confirm(HrqImportService.Kind.DISABILITY, batchId, actor.actorIdOrSystem())

    @PostMapping("/disability/imports/{batchId}:discard")
    @RequirePermission("hrq:disability:write")
    @Audited(module = "HRQ", action = AuditLog.Action.UPDATE, targetType = "DisabilityImportBatch", targetIdExpr = "#batchId",
        recordResult = false)
    fun discardDisability(@PathVariable batchId: UUID): Map<String, Any> =
        imports.discard(HrqImportService.Kind.DISABILITY, batchId, actor.actorIdOrSystem())
}
