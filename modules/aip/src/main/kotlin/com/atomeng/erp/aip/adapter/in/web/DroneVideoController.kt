package com.atomeng.erp.aip.adapter.`in`.web

import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.erp.aip.application.DroneVideoService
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
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

/**
 * 드론 영상 · 프레임 API (/api/v1/aip, Notion 설계 아이디어 G, V0065).
 * `PUT /drone-videos/{id}/content` 는 본문을 그대로 스트리밍한다(서버가 SHA-256 재계산 · 형식 확인 → WORM 보관).
 * 권한 aip:drone-video:read · write 는 PM · ENG 가 PROJECT 범위라 서비스([com.atomeng.erp.aip.application.AipAccess])가 확인한다.
 */
@RestController
@RequestMapping("/api/v1/aip")
internal class DroneVideoController(private val videos: DroneVideoService) {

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
}
