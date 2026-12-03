package com.atomeng.erp.aip.adapter.`in`.web

import com.atomeng.common.core.error.DomainException
import com.atomeng.common.evidence.TusProtocol
import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.erp.aip.application.DroneVideoService
import com.atomeng.erp.aip.application.DroneVideoUploadService
import com.atomeng.erp.aip.domain.AipCodes
import jakarta.servlet.http.HttpServletRequest
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Positive
import jakarta.validation.constraints.Size
import java.net.URI
import java.time.Instant
import java.util.UUID
import org.springframework.http.HttpHeaders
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
import org.springframework.web.bind.annotation.RequestMethod
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

/**
 * 드론 영상 · 프레임 API (/api/v1/aip, Notion 설계 아이디어 G, V0065).
 * `PUT /drone-videos/{id}/content` 는 본문을 그대로 스트리밍한다(서버가 SHA-256 재계산 · 형식 확인 → WORM 보관).
 * 큰 영상은 이어 올리기(tus 1.0 core 의미, V0074): `POST /drone-videos/{id}/uploads` → `HEAD · GET · PATCH /uploads/{uploadId}`
 * (머리 Tus-Resumable · Upload-Offset · Upload-Length · Upload-Checksum — FLD `/fld/uploads` 와 같은 모양).
 * 권한 aip:drone-video:read · write 는 PM · ENG 가 PROJECT 범위라 서비스([com.atomeng.erp.aip.application.AipAccess])가 확인한다.
 */
@RestController
@RequestMapping("/api/v1/aip")
internal class DroneVideoController(private val videos: DroneVideoService, private val uploads: DroneVideoUploadService) {

    @JvmRecord
    data class RegisterRequest(
        @field:NotNull val projectId: UUID?,
        val flightPlanId: UUID?,
        @field:NotBlank @field:Size(max = 200) val fileName: String?,
        @field:NotBlank @field:Size(max = 30) val mimeType: String?,
        @field:NotNull @field:Positive val sizeBytes: Long?,
        @field:NotNull @field:Pattern(regexp = "^[0-9a-fA-F]{64}$") val sha256: String?,
        val recordedAt: Instant?,
    )

    @JvmRecord
    data class ExtractRequest(val everyMs: Int?, val maxFrames: Int?)

    @PostMapping("/drone-videos")
    @RequirePermission(value = DroneVideoService.WRITE, scopeCheckedInService = true)   // 본문 projectId → AipAccess
    fun register(@Valid @RequestBody r: RegisterRequest): ResponseEntity<Map<String, Any?>> {
        val v = videos.register(DroneVideoService.Register(r.projectId, r.flightPlanId, r.fileName, r.mimeType,
            r.sizeBytes, r.sha256, r.recordedAt))
        return ResponseEntity.created(URI.create("/api/v1/aip/drone-videos/" + v["id"])).body(v)
    }

    /** 영상 본문(바이트 그대로). 등록한 사람만 · 1회 */
    @PutMapping("/drone-videos/{id}/content")
    @RequirePermission(value = DroneVideoService.WRITE, scopeCheckedInService = true)
    fun upload(@PathVariable id: UUID, request: HttpServletRequest): Map<String, Any?> =
        request.inputStream.use { videos.upload(id, it) }

    // ------------------------------------------------------------------ 이어 올리기(tus)

    /** 세션 생성 — 열린 세션이 있으면 그것(200), 없으면 새 세션(201). 머리 Upload-Max-Chunk-Bytes = 서버 청크 상한 */
    @PostMapping("/drone-videos/{id}/uploads")
    @RequirePermission(value = DroneVideoService.WRITE, scopeCheckedInService = true)
    fun createUpload(@PathVariable id: UUID): ResponseEntity<Map<String, Any?>> {
        val s = uploads.create(id)
        val h = tus(s)
        h.location = URI.create("/api/v1/aip/uploads/" + s.uploadId)
        h.set(TusProtocol.MAX_CHUNK, uploads.maxChunkBytes().toString())
        return ResponseEntity.status(if (s.created) HttpStatus.CREATED else HttpStatus.OK).headers(h).body(view(s))
    }

    @RequestMapping(value = ["/uploads/{uploadId}"], method = [RequestMethod.HEAD])
    @RequirePermission(value = DroneVideoService.WRITE, scopeCheckedInService = true)
    fun headUpload(@PathVariable uploadId: UUID): ResponseEntity<Void> =
        ResponseEntity.ok().headers(tus(uploads.head(uploadId))).build()

    @GetMapping("/uploads/{uploadId}")
    @RequirePermission(value = DroneVideoService.WRITE, scopeCheckedInService = true)
    fun getUpload(@PathVariable uploadId: UUID): ResponseEntity<Map<String, Any?>> {
        val s = uploads.head(uploadId)
        return ResponseEntity.ok().headers(tus(s)).body(view(s))
    }

    /** 청크 — 본문을 통째로 읽기 전에 상한을 건다(Content-Length · 실제 읽은 양 모두) */
    @PatchMapping(value = ["/uploads/{uploadId}"], consumes = [TusProtocol.CONTENT_TYPE])
    @RequirePermission(value = DroneVideoService.WRITE, scopeCheckedInService = true)
    fun patchUpload(@PathVariable uploadId: UUID,
                    @RequestHeader(TusProtocol.OFFSET) offset: Long,
                    @RequestHeader(value = TusProtocol.CHECKSUM, required = false) checksum: String?,
                    request: HttpServletRequest): ResponseEntity<Map<String, Any?>> {
        val max = uploads.maxChunkBytes()
        if (request.contentLengthLong > max) {
            throw DomainException(AipCodes.CHUNK_TOO_LARGE, "청크 상한 $max 바이트 초과").with("maxChunkBytes", max)
        }
        val chunk = request.inputStream.readNBytes(max + 1)
        val s = uploads.append(uploadId, offset, chunk, checksum)
        return ResponseEntity.ok().headers(tus(s)).body(view(s))
    }

    @PostMapping("/drone-videos/{id}:extract")
    @RequirePermission(value = DroneVideoService.WRITE, scopeCheckedInService = true)
    fun extract(@PathVariable id: UUID, @RequestBody(required = false) r: ExtractRequest?): Map<String, Any?> =
        videos.extract(id, r?.everyMs, r?.maxFrames)

    @GetMapping("/drone-videos")
    @RequirePermission(value = DroneVideoService.READ, scopeCheckedInService = true)   // 행마다 AipAccess 로 거름
    fun list(@RequestParam(required = false) projectId: UUID?,
             @RequestParam(required = false) flightPlanId: UUID?): List<Map<String, Any?>> =
        videos.list(projectId, flightPlanId)

    @GetMapping("/drone-videos/{id}")
    @RequirePermission(value = DroneVideoService.READ, scopeCheckedInService = true)
    fun get(@PathVariable id: UUID): Map<String, Any?> = videos.get(id)

    @GetMapping("/drone-videos/{id}/frames")
    @RequirePermission(value = DroneVideoService.READ, scopeCheckedInService = true)
    fun frames(@PathVariable id: UUID): List<Map<String, Any?>> = videos.frames(id)

    /** 프레임 1장(첨부 id) — 위치 메타 · 결함 초안 메모 */
    @GetMapping("/drone-frames/{attachmentId}")
    @RequirePermission(value = DroneVideoService.READ, scopeCheckedInService = true)
    fun frame(@PathVariable attachmentId: UUID): Map<String, Any?> = videos.frameByAttachment(attachmentId)

    private companion object {
        fun tus(s: DroneVideoUploadService.UploadState): HttpHeaders {
            val h = HttpHeaders()
            TusProtocol.headers(s.offset, s.length).forEach { (k, v) -> h.set(k, v) }
            h.setCacheControl("no-store")
            return h
        }

        fun view(s: DroneVideoUploadService.UploadState): Map<String, Any?> = linkedMapOf("uploadId" to s.uploadId,
            "videoId" to s.videoId, "offset" to s.offset, "length" to s.length, "status" to s.status,
            "videoStatus" to s.videoStatus)
    }
}
