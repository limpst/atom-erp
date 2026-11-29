package com.atomeng.erp.core.adapter.`in`.web

import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.erp.core.application.AttachmentService
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.PositiveOrZero
import jakarta.validation.constraints.Size
import java.time.Instant
import java.util.UUID
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

/** 설계 9.1 파일 규칙: 업로드는 서버 경유 금지 — presign → PUT → :complete */
@RestController
@RequestMapping("/api/v1/core")
internal class AttachmentController(private val service: AttachmentService) {

    /** 요청 본문 — Java record 처럼 빠진 필드는 null(→ Bean Validation 422), 숫자는 0 */
    @JvmRecord
    data class PresignRequest(
        @field:NotBlank @field:Size(max = 255) val fileName: String?,
        @field:NotBlank @field:Size(max = 100) val mimeType: String?,
        @field:PositiveOrZero val sizeBytes: Long = 0,
        @field:NotBlank @field:Pattern(regexp = "^[0-9a-fA-F]{64}$") val sha256: String?,
        val capturedAt: Instant?,
        @field:NotBlank @field:Pattern(regexp = "^[A-Z]{3,4}$") val ownerModule: String?,
        @field:NotBlank @field:Size(max = 40) val ownerType: String?,
        @field:NotNull val ownerId: UUID?,
        @field:NotNull val chainScope: UUID?,
    )

    @PostMapping("/attachments:presign")
    @ResponseStatus(HttpStatus.CREATED)
    @RequirePermission("core:attachment:create")
    fun presign(@Valid @RequestBody r: PresignRequest): AttachmentService.PresignResult =
        service.presign(
            AttachmentService.PresignCommand(
                r.fileName, r.mimeType, r.sizeBytes,
                r.sha256, r.capturedAt, r.ownerModule, r.ownerType, r.ownerId, r.chainScope,
            ),
        )

    @PostMapping("/attachments/uploads/{uploadId}:complete")
    @ResponseStatus(HttpStatus.CREATED)
    @RequirePermission("core:attachment:create")
    fun complete(@PathVariable uploadId: UUID): AttachmentService.Stored = service.complete(uploadId)

    @GetMapping("/attachments/chains/{chainScope}")
    @RequirePermission("core:attachment:read")
    fun verify(@PathVariable chainScope: UUID): AttachmentService.ChainReport = service.verifyChain(chainScope)
}
