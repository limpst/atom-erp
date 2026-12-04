package com.atomeng.erp.rpt.adapter.`in`.web

import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.common.web.http.IfMatch
import com.atomeng.erp.rpt.application.AiDraftService
import com.atomeng.erp.rpt.application.ComposeService
import com.atomeng.erp.rpt.application.I18nService
import com.atomeng.erp.rpt.application.PublishService
import com.atomeng.erp.rpt.application.RenderService
import com.atomeng.erp.rpt.application.ReportService
import com.atomeng.erp.rpt.application.RptRevisionQueryService
import com.atomeng.erp.rpt.application.RuleTableService
import com.atomeng.erp.rpt.application.SectionService
import com.atomeng.erp.rpt.application.SnapshotService
import com.atomeng.erp.rpt.domain.snapshot.SnapshotDocument
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Positive
import jakarta.validation.constraints.Size
import java.math.BigDecimal
import java.net.URI
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID
import org.springframework.http.ContentDisposition
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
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
 * /api/v1/rpt (설계 06 B4). 권한: 8.2 표의 rpt:report 셀(create · read · update · approve) + 세부 권한(V0020)
 * rpt:grade:decide(책임기술자) · rpt:delivery:confirm(PM · ADMIN) · rpt:rule:read. 프로젝트 범위(◐)는 서비스가 확인.
 * 섹션 저장 · 등급 확정은 ETag/If-Match(412). 발행본 삭제 API 는 두지 않는다(TC-RPT-007: DELETE → 405).
 *
 * Kotlin 전환: 요청 레코드의 검증 annotation 은 Java record 와 같이 필드에 붙인다(`@field:`), 요소 제약은 type-use.
 */
@RestController
@RequestMapping("/api/v1/rpt")
internal class RptController(
    private val reports: ReportService,
    private val snapshots: SnapshotService,
    private val compose: ComposeService,
    private val sections: SectionService,
    private val render: RenderService,
    private val publish: PublishService,
    private val rules: RuleTableService,
    private val query: RptRevisionQueryService,
    private val aiDraft: AiDraftService,
    private val i18n: I18nService,
) {

    @JvmRecord
    data class CreateReportRequest(
        @field:NotNull val projectId: UUID?,
        @field:NotNull val facilityId: UUID?,
        @field:NotBlank val reportType: String?,
        @field:NotBlank @field:Size(max = 300) val title: String?,
        @field:NotNull val inspectionDate: LocalDate?,
        @field:Pattern(regexp = "ko|en|vi|ru") val locale: String?,
        @field:Size(max = 30) val facilityClass: String?,
        val dueDate: LocalDate?,
        val templateVersionId: UUID?,
    )

    @JvmRecord
    data class BuildingIn(
        @field:NotBlank @field:Size(max = 20) val code: String?,
        @field:Size(max = 200) val name: String?,
        val buildingId: UUID?,
        @field:NotNull @field:Positive val grossAreaM2: BigDecimal?,
    )

    @JvmRecord
    data class GroupIn(
        @field:NotBlank @field:Size(max = 20) val buildingCode: String?,
        @field:NotBlank @field:Size(max = 10) val floorCode: String?,
        @field:NotBlank @field:Size(max = 20) val memberType: String?,
        @field:Positive val memberCount: Int,
    )

    @JvmRecord
    data class DefectIn(
        @field:NotBlank @field:Size(max = 30) val id: String?,
        @field:NotBlank val buildingCode: String?,
        @field:NotBlank val floorCode: String?,
        val memberType: String?,
        val memberId: String?,
        @field:NotBlank val defectType: String?,
        val widthMm: BigDecimal?,
        val lengthM: BigDecimal?,
        val areaM2: BigDecimal?,
        val equipmentId: UUID?,
        val measuredOn: LocalDate?,
        val polyline: List<List<BigDecimal?>?>?,
        @field:Size(max = 2000) val note: String?,
    )

    /** 결함 = fldRoundId(fld::api 조사 결과) 또는 요청 본문(합성 FLD export) 중 하나. 동 · 부재 그룹은 요청 본문 */
    @JvmRecord
    data class FreezeRequest(
        @field:Size(max = 300) val facilityName: String?,
        @field:NotNull val buildings: List<@Valid BuildingIn>?,
        @field:NotNull val memberGroups: List<@Valid GroupIn>?,
        val defects: List<@Valid DefectIn>?,
        val fldRoundId: UUID?,
    ) {

        fun document(): SnapshotDocument = SnapshotDocument.of("1", null,
            buildings!!.stream().map { b -> SnapshotDocument.Building(b.code, b.name, b.buildingId,
                b.grossAreaM2) }.toList(),
            memberGroups!!.stream().map { g -> SnapshotDocument.MemberGroup(g.buildingCode, g.floorCode,
                g.memberType, g.memberCount) }.toList(),
            if (defects == null) java.util.List.of() else defects.stream().map { d -> SnapshotDocument.Defect(d.id,
                d.buildingCode, d.floorCode, d.memberType, d.memberId, d.defectType, d.widthMm,
                d.lengthM, d.areaM2, d.equipmentId, d.measuredOn, d.polyline, d.note) }.toList())
    }

    @JvmRecord
    data class GradeDecisionRequest(
        @field:NotBlank @field:Pattern(regexp = "[A-E]") val finalGrade: String?,
        @field:Size(max = 4000) val reason: String?,
        val evidenceDefectIds: List<@NotBlank String>?,
    )

    @JvmRecord
    data class BlockIn(
        val blockId: UUID?,
        @field:Pattern(regexp = "HEADING|PARAGRAPH|TABLE|IMAGE") val kind: String?,
        @field:Size(max = 20000) val text: String?,
    )

    @JvmRecord
    data class SectionRequest(@field:NotNull val blocks: List<@Valid BlockIn>?)

    @JvmRecord
    data class CorrectionRequest(
        @field:NotBlank @field:Size(min = 5, max = 2000) val changeNote: String?,
        val reuseSnapshot: Boolean?,
        /** 다국어(2026-12-03): 정정본 언어. 없으면 이전 판 언어 */
        @field:Pattern(regexp = "ko|en|vi|ru") val language: String? = null,
    )

    /** 다국어(2026-12-03): 리비전 언어 지정 */
    @JvmRecord
    data class LanguageRequest(@field:NotBlank @field:Pattern(regexp = "ko|en|vi|ru") val language: String?)

    @JvmRecord
    data class DeliveryRequest(
        val deliveredAt: OffsetDateTime?,
        @field:NotBlank @field:Size(max = 100) val recipientName: String?,
        @field:Size(max = 200) val recipientOrg: String?,
        val receiptAttachmentId: UUID?,
        @field:Size(max = 2000) val note: String?,
    )

    // ------------------------------------------------------------------------------------- 보고서
    @PostMapping("/reports")
    @RequirePermission(value = "rpt:report:create", scopeCheckedInService = true)
    fun create(@Valid @RequestBody r: CreateReportRequest): ResponseEntity<Map<String, Any?>> {
        val v = reports.create(ReportService.CreateReport(r.projectId, r.facilityId,
            r.reportType, r.title, r.inspectionDate, r.locale, r.facilityClass, r.dueDate,
            r.templateVersionId))
        return ResponseEntity.created(URI.create("/api/v1/rpt/reports/" + v["id"]))
            .eTag(IfMatch.etagOf((v["version"] as Number).toLong())).body(v)
    }

    @GetMapping("/reports")
    @RequirePermission(value = "rpt:report:read", scopeCheckedInService = true)
    fun list(@RequestParam projectId: UUID): List<Map<String, Any?>> = reports.list(projectId)

    @GetMapping("/reports/{id}")
    @RequirePermission(value = "rpt:report:read", scopeCheckedInService = true)
    fun report(@PathVariable id: UUID): ResponseEntity<Map<String, Any?>> = withEtag(reports.get(id))

    @PostMapping("/reports/{id}/snapshots")
    @RequirePermission(value = "rpt:report:create", scopeCheckedInService = true)
    fun freeze(@PathVariable id: UUID, @Valid @RequestBody r: FreezeRequest): ResponseEntity<Map<String, Any?>> =
        ResponseEntity.status(201).body(snapshots.freeze(id, r.document(), r.facilityName, r.fldRoundId))

    @PostMapping("/reports/{id}/revisions")
    @RequirePermission(value = "rpt:report:create", scopeCheckedInService = true)
    fun correction(@PathVariable id: UUID, @Valid @RequestBody r: CorrectionRequest): ResponseEntity<Map<String, Any?>> {
        val v = reports.createCorrection(id, r.changeNote, r.reuseSnapshot == null || r.reuseSnapshot, r.language)
        return ResponseEntity.created(URI.create("/api/v1/rpt/revisions/" + v["id"])).body(v)
    }

    // ------------------------------------------------------------------------------------- 리비전
    @GetMapping("/revisions/{revId}")
    @RequirePermission(value = "rpt:report:read", scopeCheckedInService = true)
    fun revision(@PathVariable revId: UUID): ResponseEntity<Map<String, Any?>> = withEtag(reports.revision(revId))

    @GetMapping("/revisions/{revId}/validation-issues")
    @RequirePermission(value = "rpt:report:read", scopeCheckedInService = true)
    fun issues(@PathVariable revId: UUID): List<Map<String, Any?>> = snapshots.issues(revId)

    @PostMapping("/revisions/{revId}/compose")
    @RequirePermission(value = "rpt:report:update", scopeCheckedInService = true)
    fun compose(@PathVariable revId: UUID): Map<String, Any?> = compose.compose(revId)

    /** AI 소견 초안(aip::api REPORT_DRAFT 동기 Job) — 제안만 돌려주고 본문에는 반영하지 않는다 */
    @PostMapping("/revisions/{revId}/ai-draft")
    @RequirePermission(value = "rpt:report:update", scopeCheckedInService = true)
    fun aiDraft(@PathVariable revId: UUID): Map<String, Any?> = aiDraft.draft(revId)

    @GetMapping("/revisions/{revId}/grade")
    @RequirePermission(value = "rpt:report:read", scopeCheckedInService = true)
    fun grade(@PathVariable revId: UUID): Map<String, Any?> = compose.grade(revId)

    @PutMapping("/revisions/{revId}/grade/decision")
    @RequirePermission(value = "rpt:grade:decide", scopeCheckedInService = true)
    fun decide(@PathVariable revId: UUID,
               @RequestHeader(value = "If-Match", required = false) ifMatch: String?,
               @Valid @RequestBody r: GradeDecisionRequest): ResponseEntity<Map<String, Any?>> {
        val v = compose.decide(revId, IfMatch.require(ifMatch), r.finalGrade!!, r.reason, r.evidenceDefectIds)
        return ResponseEntity.ok().eTag(IfMatch.etagOf((v["revisionVersion"] as Number).toLong())).body(v)
    }

    @GetMapping("/revisions/{revId}/sections")
    @RequirePermission(value = "rpt:report:read", scopeCheckedInService = true)
    fun sections(@PathVariable revId: UUID): List<Map<String, Any?>> = sections.list(revId)

    @PutMapping("/revisions/{revId}/sections/{key}")
    @RequirePermission(value = "rpt:report:update", scopeCheckedInService = true)
    fun saveSection(@PathVariable revId: UUID, @PathVariable key: String,
                    @RequestHeader(value = "If-Match", required = false) ifMatch: String?,
                    @Valid @RequestBody r: SectionRequest): ResponseEntity<Map<String, Any?>> =
        withEtag(sections.update(revId, key, IfMatch.require(ifMatch), r.blocks!!.stream()
            .map { b -> SectionService.EditBlock(b.blockId, b.kind ?: "PARAGRAPH", b.text) }
            .toList()))

    @GetMapping(value = ["/revisions/{revId}/drawings/{building}/{floor}.dxf"])
    @RequirePermission(value = "rpt:report:read", scopeCheckedInService = true)
    fun dxf(@PathVariable revId: UUID, @PathVariable building: String, @PathVariable floor: String): ResponseEntity<ByteArray> =
        ResponseEntity.ok().contentType(MediaType.parseMediaType("application/dxf"))
            .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()   // SEC-RPT-03: RFC 6266 인코딩
                .filename("$building-$floor.dxf", StandardCharsets.UTF_8).build().toString())
            .body(compose.drawingDxf(revId, building, floor))

    @PostMapping("/revisions/{revId}/render")
    @RequirePermission(value = "rpt:report:update", scopeCheckedInService = true)
    fun render(@PathVariable revId: UUID): Map<String, Any?> = render.render(revId)

    @GetMapping("/revisions/{revId}/files/report.{ext}")
    @RequirePermission(value = "rpt:report:read", scopeCheckedInService = true)
    fun file(@PathVariable revId: UUID, @PathVariable ext: String): ResponseEntity<ByteArray> {
        val kind = if ("pdf" == ext) "pdf" else "hwpx"
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(if ("pdf" == kind) "application/pdf" else "application/hwp+zip"))
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"report.$kind\"")
            .body(render.file(revId, kind))
    }

    @GetMapping("/revisions/{revId}/anchors")
    @RequirePermission(value = "rpt:report:read", scopeCheckedInService = true)
    fun anchors(@PathVariable revId: UUID): ResponseEntity<Any> {
        reports.revision(revId)   // 존재 · 범위 확인
        val v: Any? = query.anchorsJson(revId)
        return if (v == null) ResponseEntity.notFound().build() else ResponseEntity.ok(v)
    }

    @GetMapping("/revisions/{revId}/section-editors")
    @RequirePermission(value = "rpt:report:read", scopeCheckedInService = true)
    fun sectionEditors(@PathVariable revId: UUID): Any {
        reports.revision(revId)
        return query.sectionEditors(revId)
    }

    @PostMapping("/revisions/{revId}/review-request")
    @RequirePermission(value = "rpt:report:update", scopeCheckedInService = true)
    fun reviewRequest(@PathVariable revId: UUID): Map<String, Any?> = publish.requestReview(revId)

    @PostMapping("/revisions/{revId}/publish")
    @RequirePermission(value = "rpt:report:approve", scopeCheckedInService = true)
    fun publish(@PathVariable revId: UUID): Map<String, Any?> = publish.publish(revId)

    /** v0.2: 발주처 납품 확인(수령증 첨부) → DELIVERED + rpt.report.delivered */
    @PostMapping("/revisions/{revId}/delivery-confirmation")
    @RequirePermission(value = "rpt:delivery:confirm", scopeCheckedInService = true)
    fun deliveryConfirmation(@PathVariable revId: UUID,
                             @Valid @RequestBody r: DeliveryRequest): ResponseEntity<Map<String, Any?>> =
        ResponseEntity.status(201).body(publish.confirmDelivery(revId, PublishService.DeliveryConfirmation(
            r.deliveredAt?.toInstant(), r.recipientName, r.recipientOrg,
            r.receiptAttachmentId, r.note)))

    // ------------------------------------------------------------------------------------- 다국어 (2026-12-03)
    /** 언어별 용어집 요약(검수 상태 · 빈 키 수) */
    @GetMapping("/glossaries")
    @RequirePermission("rpt:glossary:read")
    fun glossaries(): List<Map<String, Any?>> = i18n.glossaries()

    /** 용어집 전체(빈 키는 fallback 언어로 채운 값 + missingKeys) */
    @GetMapping("/glossaries/{language}")
    @RequirePermission("rpt:glossary:read")
    fun glossary(@PathVariable language: String): Map<String, Any?> = i18n.glossary(language)

    /** 리비전 언어 지정(If-Match) — DRAFT · SNAPSHOT_FROZEN · COMPOSING, COMPOSING 이면 그 언어로 다시 compose */
    @PutMapping("/revisions/{revId}/language")
    @RequirePermission(value = "rpt:report:update", scopeCheckedInService = true)
    fun setLanguage(@PathVariable revId: UUID,
                    @RequestHeader(value = "If-Match", required = false) ifMatch: String?,
                    @Valid @RequestBody r: LanguageRequest): ResponseEntity<Map<String, Any?>> =
        withEtag(i18n.setLanguage(revId, IfMatch.require(ifMatch), r.language!!))

    /** 그 언어 템플릿으로 바인딩한 HWPX 글자 미리보기(저장 안 함) */
    @GetMapping("/revisions/{revId}/preview")
    @RequirePermission(value = "rpt:report:read", scopeCheckedInService = true)
    fun preview(@PathVariable revId: UUID, @RequestParam(required = false) language: String?): Map<String, Any?> =
        i18n.preview(revId, language)

    // ------------------------------------------------------------------------------------- rule table
    @GetMapping("/rule-sets")
    @RequirePermission("rpt:rule:read")
    fun ruleSets(@RequestParam(defaultValue = "BLD_RC") facilityClass: String,
                 @RequestParam asOf: LocalDate): Map<String, Any?> {
        val r = rules.resolve(facilityClass, asOf)
        val v = LinkedHashMap<String, Any?>()
        v["facilityClass"] = facilityClass
        v["asOf"] = asOf.toString()
        v["pinned"] = r.tables.pinned()
        v["sets"] = r.sets
        v["rules"] = r.json
        return v
    }

    private companion object {
        fun withEtag(v: Map<String, Any?>): ResponseEntity<Map<String, Any?>> {
            val ver = v["version"]
            return ResponseEntity.ok().eTag(IfMatch.etagOf(if (ver == null) 0L else (ver as Number).toLong())).body(v)
        }
    }
}
