package com.atomeng.erp.aip.adapter.`in`.web

import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.erp.aip.application.CrackReviewService
import jakarta.validation.Valid
import jakarta.validation.constraints.NotNull
import java.util.UUID
import org.springframework.http.CacheControl
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/**
 * AI 균열 검토 화면 API (/api/v1/aip, 설계 11 SCR-AIP-01). 기존 Job 생성(POST /jobs) · 사진별 제안(GET /photos/{id}/suggestions) ·
 * 결정(POST /suggestions/{id}/decision) 위에 화면이 더 필요로 하는 조회 3개와 결함 초안 연결 1개를 더한다.
 * 권한은 기존 세부 권한(aip:inference-job:read · aip:suggestion:read · update, PROJECT 범위)을 쓰고 범위는 서비스가 확인한다.
 */
@RestController
@RequestMapping("/api/v1/aip")
internal class CrackReviewController(private val svc: CrackReviewService) {

    @JvmRecord
    data class DefectLinkRequest(@field:NotNull val defectId: UUID?)

    /** 사진 원본(오버레이 배경). 브라우저 캐시 금지 · 형식 추측 금지 */
    @GetMapping("/photos/{attachmentId}/image")
    @RequirePermission(value = "aip:suggestion:read", scopeCheckedInService = true)
    fun image(@PathVariable attachmentId: UUID): ResponseEntity<ByteArray> {
        val p = svc.photo(attachmentId)
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(p.mimeType))
            .cacheControl(CacheControl.noStore().cachePrivate())
            .header("X-Content-Type-Options", "nosniff")
            .header("Content-Disposition", "inline")
            .header("X-Content-Sha256", p.sha256)
            .body(p.bytes)
    }

    @GetMapping("/photos/{attachmentId}/jobs")
    @RequirePermission(value = "aip:inference-job:read", scopeCheckedInService = true)
    fun photoJobs(@PathVariable attachmentId: UUID): List<Map<String, Any?>> = svc.photoJobs(attachmentId)

    @GetMapping("/suggestions/{id}/review")
    @RequirePermission(value = "aip:suggestion:read", scopeCheckedInService = true)
    fun review(@PathVariable id: UUID): Map<String, Any?> = svc.review(id)

    @PostMapping("/suggestions/{id}/defect-link")
    @RequirePermission(value = "aip:suggestion:update", scopeCheckedInService = true)
    fun linkDefect(@PathVariable id: UUID, @Valid @RequestBody req: DefectLinkRequest): Map<String, Any?> =
        svc.linkDefect(id, req.defectId)
}
