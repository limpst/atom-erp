package com.atomeng.erp.aip.adapter.`in`.web

import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.erp.aip.application.LabelingService
import jakarta.validation.Valid
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import java.util.UUID
import org.springframework.http.CacheControl
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

/**
 * 균열 라벨링 직무 API (/api/v1/aip — 장애인 표준사업장 × AI, 2026-12-03).
 * 라벨러: 8.2 표 aip:label-task:read · update(LABELER, SELF — 내게 할당된 과제만, 서비스가 할당 행으로 확인).
 * 검수자: aip:label-queue:read · assign(QA · SYSADMIN, V0068) · 판정 aip:adjudication:create(V0032).
 */
@RestController
@RequestMapping("/api/v1/aip")
internal class LabelingController(private val svc: LabelingService) {

    @JvmRecord
    data class SubmitRequest(
        @field:NotBlank val crackType: String?,
        @field:NotBlank val confidence: String?,
        @field:Size(max = 50) val boxes: List<List<Double>>?,
        @field:Size(max = 50) val polygons: List<List<List<Double>>>?,
        @field:Min(0) @field:Max(86400) val durationSec: Int?,
    )

    @JvmRecord
    data class AssignRequest(@field:NotNull val labelerId: UUID?, val dual: Boolean?)

    @JvmRecord
    data class ReviewRequest(@field:NotNull val approved: Boolean?, val submissionId: UUID?, @field:Size(max = 2000) val feedbackCard: String?)

    // ---------------------------------------------------------------- 라벨러

    @GetMapping("/label-tasks/mine")
    @RequirePermission(value = "aip:label-task:read", scopeCheckedInService = true)
    fun mine(): Map<String, Any?> = svc.mine()

    /** 다음 과제 받기 — 없으면 204 */
    @PostMapping("/label-tasks:claim-next")
    @RequirePermission(value = "aip:label-task:update", scopeCheckedInService = true)
    fun claimNext(): ResponseEntity<Map<String, Any?>> {
        val t = svc.claimNext() ?: return ResponseEntity.noContent().build()
        return ResponseEntity.ok(t)
    }

    @GetMapping("/label-tasks/{id}")
    @RequirePermission(value = "aip:label-task:read", scopeCheckedInService = true)
    fun task(@PathVariable id: UUID): Map<String, Any?> = svc.task(id)

    /** 과제 사진(블러 완료 원본) — 캐시 금지 · 형식 추측 금지 */
    @GetMapping("/label-tasks/{id}/image")
    @RequirePermission(value = "aip:label-task:read", scopeCheckedInService = true)
    fun image(@PathVariable id: UUID): ResponseEntity<ByteArray> {
        val img = svc.image(id)
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(img.mimeType))
            .cacheControl(CacheControl.noStore().cachePrivate())
            .header("X-Content-Type-Options", "nosniff")
            .header("Content-Disposition", "inline")
            .body(img.bytes)
    }

    @PostMapping("/label-tasks/{id}/submission")
    @RequirePermission(value = "aip:label-task:update", scopeCheckedInService = true)
    fun submit(@PathVariable id: UUID, @Valid @RequestBody req: SubmitRequest): Map<String, Any?> =
        svc.submit(id, LabelingService.Submission(req.crackType, req.confidence, req.boxes, req.polygons, req.durationSec))

    @PostMapping("/label-tasks/{id}/release")
    @RequirePermission(value = "aip:label-task:update", scopeCheckedInService = true)
    fun release(@PathVariable id: UUID): Map<String, Any?> = svc.release(id)

    // ---------------------------------------------------------------- 검수자

    @GetMapping("/label-queue")
    @RequirePermission("aip:label-queue:read")
    fun queue(@RequestParam(required = false) status: String?): List<Map<String, Any?>> = svc.queue(status)

    @GetMapping("/label-queue/{id}")
    @RequirePermission("aip:label-queue:read")
    fun consensus(@PathVariable id: UUID): Map<String, Any?> = svc.consensus(id)

    @PostMapping("/label-queue/{id}/assignments")
    @RequirePermission("aip:label-queue:assign")
    fun assign(@PathVariable id: UUID, @Valid @RequestBody req: AssignRequest): Map<String, Any?> =
        svc.assign(id, req.labelerId, req.dual)

    @PostMapping("/label-queue/{id}/review")
    @RequirePermission("aip:adjudication:create")
    fun review(@PathVariable id: UUID, @Valid @RequestBody req: ReviewRequest): Map<String, Any?> =
        svc.review(id, req.approved!!, req.submissionId, req.feedbackCard)
}
