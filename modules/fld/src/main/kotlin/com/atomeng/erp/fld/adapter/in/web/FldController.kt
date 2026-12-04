package com.atomeng.erp.fld.adapter.`in`.web

import com.atomeng.common.core.error.DomainException
import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.erp.fld.application.AiSuggestionService
import com.atomeng.erp.fld.application.FldErrors
import com.atomeng.common.evidence.TusProtocol
import com.atomeng.erp.fld.application.PhotoUploadService
import com.atomeng.erp.fld.application.SurveyService
import com.atomeng.erp.fld.application.SyncService
import com.fasterxml.jackson.databind.JsonNode
import jakarta.servlet.http.HttpServletRequest
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import java.math.BigDecimal
import java.net.URI
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestMethod
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

/**
 * /api/v1/fld (설계 05 B4). 권한: 8.2 표 fld:defect 셀(push = update, pull · 조회 = read) + 세부 권한(V0018).
 * 프로젝트 범위(◐)는 서비스가 회차 → 프로젝트로 확인한다(FldAccess). 이어 올리기는 tus 1.0 core 헤더
 * (Upload-Offset · Upload-Length · Tus-Resumable)를 쓴다.
 */
@RestController
@RequestMapping("/api/v1/fld")
internal class FldController(
    private val survey: SurveyService,
    private val sync: SyncService,
    private val uploads: PhotoUploadService,
    private val ai: AiSuggestionService,
) {

    @JvmRecord
    data class RoundRequest(
        @field:NotNull val projectId: UUID?, @field:NotNull val buildingId: UUID?, val roundNo: Int?,
        @field:NotBlank val surveyType: String?, val evidenceMode: Boolean?, val startedOn: LocalDate?,
    )

    @JvmRecord
    data class ZoneRequest(
        @field:NotBlank @field:Size(max = 50) val zoneName: String?, val floorNodeId: UUID?, val sheetId: UUID?,
        val zoneGeomNorm: JsonNode?, @field:NotNull val assigneeId: UUID?,
    )

    @JvmRecord
    data class OpIn(
        @field:NotNull val opId: UUID?, @field:NotNull val defectId: UUID?, @field:NotBlank val eventType: String?,
        @field:NotBlank val hlc: String?, val baseSeq: Long?, @field:Size(max = 500) val lockOverrideReason: String?,
        @field:NotNull val payload: JsonNode?,
    )

    @JvmRecord
    data class PushIn(
        @field:NotNull val deviceId: UUID?, @field:NotNull val roundId: UUID?, val clientLastPulledSeq: Long?,
        @field:NotNull @field:Size(min = 1) @field:Valid val ops: List<OpIn>?,
    )

    @JvmRecord
    data class ResolveIn(val opId: UUID?, val deviceId: UUID?, val hlc: String?, @field:NotBlank val resolution: String?, val merged: JsonNode?)

    @JvmRecord
    data class UnlockIn(@field:NotBlank @field:Size(min = 5, max = 2000) val reason: String?)

    @JvmRecord
    data class UploadIn(
        @field:NotNull val photoId: UUID?, @field:NotNull val roundId: UUID?, val defectId: UUID?, val deviceId: UUID?,
        @field:NotBlank val sha256: String?, @field:NotNull val sizeBytes: Long?, val mimeType: String?, val kind: String?,
        val takenAt: Instant?, val exif: JsonNode?,
    )

    @JvmRecord
    data class AiAttachIn(
        @field:NotNull val defectId: UUID?, val photoId: UUID?, @field:NotBlank val modelVersion: String?, val jobId: UUID?,
        val widthMm: BigDecimal?, val confidence: BigDecimal?, val result: JsonNode?,
    )

    // ------------------------------------------------------------------ 회차 · 구역 · 결함

    @PostMapping("/rounds")
    @RequirePermission(value = "fld:round:create", scopeCheckedInService = true)
    fun createRound(@Valid @RequestBody r: RoundRequest): ResponseEntity<Map<String, Any?>> {
        val v = survey.createRound(SurveyService.CreateRound(r.projectId, r.buildingId,
            r.roundNo, r.surveyType, r.evidenceMode, r.startedOn))
        return ResponseEntity.created(URI.create("/api/v1/fld/rounds/" + v["id"])).body(v)
    }

    /** 웹 관리 화면: 프로젝트의 회차 목록 */
    @GetMapping("/rounds")
    @RequirePermission(value = "fld:round:read", scopeCheckedInService = true)
    fun rounds(@RequestParam projectId: UUID): List<Map<String, Any?>> = survey.rounds(projectId)

    /** 웹 관리 화면: 회차 사진 검증 상태 목록 */
    @GetMapping("/rounds/{id}/photos")
    @RequirePermission(value = "fld:round:read", scopeCheckedInService = true)
    fun photos(@PathVariable id: UUID): List<Map<String, Any?>> = survey.photos(id)

    @GetMapping("/rounds/{id}")
    @RequirePermission(value = "fld:round:read", scopeCheckedInService = true)
    fun round(@PathVariable id: UUID): Map<String, Any?> = survey.round(id)

    @PostMapping("/rounds/{id}/zones")
    @ResponseStatus(HttpStatus.CREATED)
    @RequirePermission(value = "fld:zone:assign", scopeCheckedInService = true)
    fun addZone(@PathVariable id: UUID, @Valid @RequestBody z: ZoneRequest): Map<String, Any?> =
        survey.addZone(id, SurveyService.CreateZone(z.zoneName, z.floorNodeId, z.sheetId, z.zoneGeomNorm, z.assigneeId))

    @GetMapping("/rounds/{id}/defects")
    @RequirePermission(value = "fld:defect:read", scopeCheckedInService = true)
    fun defects(@PathVariable id: UUID, @RequestParam(required = false) zoneId: UUID?): List<Map<String, Any?>> =
        survey.defects(id, zoneId)

    @GetMapping("/defects/{id}")
    @RequirePermission(value = "fld:defect:read", scopeCheckedInService = true)
    fun defect(@PathVariable id: UUID): Map<String, Any?> = survey.defect(id)

    @GetMapping("/defects/{id}/history")
    @RequirePermission(value = "fld:defect:read", scopeCheckedInService = true)
    fun history(@PathVariable id: UUID, @RequestParam(required = false) asOf: Instant?): Map<String, Any?> =
        survey.history(id, asOf)

    @PostMapping("/rounds/{id}/projection:rebuild")
    @RequirePermission("fld:projection:rebuild")
    fun rebuild(@PathVariable id: UUID): Map<String, Any?> = survey.rebuild(id)

    // ------------------------------------------------------------------ 구역 잠금

    @GetMapping("/zones/{id}/lock-check")
    @RequirePermission(value = "fld:zone:lock", scopeCheckedInService = true)
    fun lockCheck(@PathVariable id: UUID): Map<String, Any?> {
        val issues = survey.lockCheck(id)
        // warnings: atom.fld.lineage.lock-requires-carry=false 일 때 잠금을 막지 않는 승계 미지정 목록(켜져 있으면 빈 목록)
        return mapOf("zoneId" to id, "ready" to issues.isEmpty(), "issues" to issues, "warnings" to survey.lockWarnings(id))
    }

    @PostMapping("/zones/{id}/lock")
    @RequirePermission(value = "fld:zone:lock", scopeCheckedInService = true)
    fun lock(@PathVariable id: UUID): Map<String, Any?> = survey.lock(id)

    @PostMapping("/zones/{id}/unlock")
    @RequirePermission(value = "fld:zone:lock", scopeCheckedInService = true)
    fun unlock(@PathVariable id: UUID, @Valid @RequestBody r: UnlockIn): Map<String, Any?> = survey.unlock(id, r.reason)

    // ------------------------------------------------------------------ 동기화

    @PostMapping("/sync/push")
    @RequirePermission(value = "fld:defect:update", scopeCheckedInService = true)
    fun push(@Valid @RequestBody r: PushIn): Map<String, Any?> =
        sync.push(SyncService.PushRequest(r.deviceId, r.roundId,
            r.clientLastPulledSeq ?: 0,
            r.ops!!.map { o ->
                SyncService.PushOp(o.opId, o.defectId, o.eventType, o.hlc, o.baseSeq, o.lockOverrideReason, o.payload)
            }))

    @GetMapping("/sync/pull")
    @RequirePermission(value = "fld:defect:read", scopeCheckedInService = true)
    fun pull(@RequestParam roundId: UUID, @RequestParam(required = false) deviceId: UUID?,
             @RequestParam(required = false) sinceSeq: Long?,
             @RequestParam(required = false) changeToken: String?,
             @RequestParam(required = false) limit: Int?): Map<String, Any?> =
        sync.pull(roundId, deviceId, sinceSeq, changeToken, limit)

    @GetMapping("/sync/conflicts")
    @RequirePermission(value = "fld:defect:read", scopeCheckedInService = true)
    fun conflicts(@RequestParam roundId: UUID, @RequestParam(required = false) zoneId: UUID?): List<Map<String, Any?>> {
        survey.round(roundId)   // 범위 확인
        return sync.openConflicts(roundId, zoneId)
    }

    @GetMapping("/sync/conflicts/{id}")
    @RequirePermission(value = "fld:defect:read", scopeCheckedInService = true)
    fun conflict(@PathVariable id: UUID): Map<String, Any?> {
        val c = sync.conflictView(id)
        survey.round(c["roundId"] as UUID)
        return c
    }

    @PostMapping("/sync/conflicts/{id}/resolve")
    @RequirePermission(value = "fld:conflict:resolve", scopeCheckedInService = true)
    fun resolve(@PathVariable id: UUID, @Valid @RequestBody r: ResolveIn): Map<String, Any?> =
        sync.resolve(id, SyncService.Resolve(r.opId, r.deviceId, r.hlc, r.resolution, r.merged))

    // ------------------------------------------------------------------ 사진 이어 올리기 (tus 1.0 core 의미)

    @PostMapping("/uploads")
    @RequirePermission(value = "fld:photo:upload", scopeCheckedInService = true)
    fun createUpload(@Valid @RequestBody r: UploadIn): ResponseEntity<Map<String, Any?>> {
        val s = uploads.create(PhotoUploadService.CreateUpload(r.photoId, r.roundId, r.defectId, r.deviceId,
            r.sha256, r.sizeBytes, r.mimeType, r.kind, r.takenAt, r.exif))
        val h = tus(s)
        h.location = URI.create("/api/v1/fld/uploads/" + s.uploadId)
        h.set("Fld-Max-Chunk-Bytes", uploads.maxChunkBytes().toString())
        h.set(TusProtocol.MAX_CHUNK, uploads.maxChunkBytes().toString())   // 공용 머리(2026-12-03 tus 일반화) — 예전 머리도 유지
        return ResponseEntity.status(if (s.created) HttpStatus.CREATED else HttpStatus.OK).headers(h).body(view(s))
    }

    @RequestMapping(value = ["/uploads/{id}"], method = [RequestMethod.HEAD])
    @RequirePermission(value = "fld:photo:upload", scopeCheckedInService = true)
    fun head(@PathVariable id: UUID): ResponseEntity<Void> = ResponseEntity.ok().headers(tus(uploads.head(id))).build()

    @GetMapping("/uploads/{id}")
    @RequirePermission(value = "fld:photo:upload", scopeCheckedInService = true)
    fun upload(@PathVariable id: UUID): ResponseEntity<Map<String, Any?>> {
        val s = uploads.head(id)
        return ResponseEntity.ok().headers(tus(s)).body(view(s))
    }

    @PatchMapping(value = ["/uploads/{id}"], consumes = [OFFSET_OCTET_STREAM])
    @RequirePermission(value = "fld:photo:upload", scopeCheckedInService = true)
    fun patch(@PathVariable id: UUID,
              @RequestHeader("Upload-Offset") offset: Long,
              @RequestHeader(value = "Upload-Checksum", required = false) checksum: String?,
              request: HttpServletRequest): ResponseEntity<Map<String, Any?>> {
        // 보안 검토 FLD-02: 본문을 통째로 메모리에 읽기 전에 청크 상한을 건다(Content-Length · 실제 읽은 양 모두)
        val max = uploads.maxChunkBytes()
        if (request.contentLengthLong > max) {
            throw DomainException(FldErrors.CHUNK_TOO_LARGE, "청크 상한 $max 바이트 초과")
        }
        val chunk = request.inputStream.readNBytes(max + 1)
        val s = uploads.append(id, offset, chunk, checksum)
        return ResponseEntity.ok().headers(tus(s)).body(view(s))
    }

    @GetMapping("/photos/{id}/verify")
    @RequirePermission(value = "fld:photo:verify", scopeCheckedInService = true)
    fun verifyPhoto(@PathVariable id: UUID): Map<String, Any?> = uploads.verify(id)

    @GetMapping("/rounds/{id}/evidence/verify")
    @RequirePermission(value = "fld:photo:verify", scopeCheckedInService = true)
    fun verifyChain(@PathVariable id: UUID): Map<String, Any?> = uploads.verifyChain(id)

    // ------------------------------------------------------------------ AI 제안

    @PostMapping("/photos/{id}/ai:analyze")
    @RequirePermission(value = "fld:ai-suggestion:request", scopeCheckedInService = true)
    fun analyze(@PathVariable id: UUID): Map<String, Any?> = ai.analyze(id)

    /** AIP 워커 · 내부 콜백(B5.3 /internal/fld/ai-suggestions) — 운영은 서비스 계정(mTLS) 권한 */
    @PostMapping("/internal/ai-suggestions")
    @ResponseStatus(HttpStatus.CREATED)
    @RequirePermission("fld:ai-suggestion:attach")
    fun attachSuggestion(@Valid @RequestBody r: AiAttachIn): Map<String, Any?> =
        ai.attach(AiSuggestionService.Attach(r.defectId, r.photoId, r.modelVersion, r.jobId,
            r.widthMm, r.confidence, r.result))

    companion object {
        internal const val TUS_VERSION = TusProtocol.VERSION
        internal const val OFFSET_OCTET_STREAM = TusProtocol.CONTENT_TYPE

        private fun tus(s: PhotoUploadService.UploadState): HttpHeaders {
            val h = HttpHeaders()
            TusProtocol.headers(s.offset, s.length).forEach { (k, v) -> h.set(k, v) }
            h.setCacheControl("no-store")
            return h
        }

        private fun view(s: PhotoUploadService.UploadState): Map<String, Any?> = mapOf("uploadId" to s.uploadId,
            "photoId" to s.photoId, "offset" to s.offset, "length" to s.length,
            "status" to s.status, "photoState" to s.photoState)
    }
}
