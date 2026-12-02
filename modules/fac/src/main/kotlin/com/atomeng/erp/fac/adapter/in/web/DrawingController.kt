package com.atomeng.erp.fac.adapter.`in`.web

import com.atomeng.common.core.error.DomainException
import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.erp.fac.adapter.out.persistence.DrawingJdbc
import com.atomeng.erp.fac.api.FacDrawingQuery.DrawingSheet
import com.atomeng.erp.fac.application.DrawingService
import com.atomeng.erp.fac.domain.drawing.SheetImage
import java.io.IOException
import java.io.UncheckedIOException
import java.net.URI
import java.util.UUID
import java.util.concurrent.TimeUnit
import org.springframework.http.CacheControl
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RequestPart
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.multipart.MultipartFile

/**
 * 도면 시트 그림 (2026-12-03, FAC 담당 — 05 FLD 구역 sheetId 가 가리키는 그림). 단일 이미지 모드(PNG · JPEG + 크기 px).
 * 권한: 읽기 fac:drawing:read · 쓰기 fac:drawing:write (V0058, 모두 ALL 범위).
 *
 * - `POST /buildings/{buildingId}/drawings` (multipart: file · title · drawingKind · floorNodeId) — 새 시트 + 1판
 * - `POST /drawings/{id}/versions` (multipart: file) — 새 판, 같은 원본이면 200 + replayed
 * - `GET /drawings/{id}/image[?version=n]` — 그림 바이트. ETag = "sha256", If-None-Match 같으면 304.
 *   응답 머리 `X-Image-Width` · `X-Image-Height`(px) · `X-Drawing-Version`.
 */
@RestController
@RequestMapping("/api/v1/fac")
internal class DrawingController(private val service: DrawingService) {

    @PostMapping(value = ["/buildings/{buildingId}/drawings"], consumes = [MediaType.MULTIPART_FORM_DATA_VALUE])
    @RequirePermission("fac:drawing:write")
    fun create(
        @PathVariable buildingId: UUID,
        @RequestPart("file") file: MultipartFile,
        @RequestParam(required = false) title: String?,
        @RequestParam(required = false) drawingKind: String?,
        @RequestParam(required = false) floorNodeId: UUID?,
    ): ResponseEntity<Map<String, Any?>> {
        val up = service.create(DrawingService.NewSheet(buildingId, title ?: file.originalFilename, drawingKind, floorNodeId),
            bytesOf(file))
        return ResponseEntity.created(URI.create("/api/v1/fac/drawings/" + up.sheet.sheetId))
            .body(view(up.sheet) + mapOf("replayed" to false))
    }

    @GetMapping("/buildings/{buildingId}/drawings")
    @RequirePermission("fac:drawing:read")
    fun list(@PathVariable buildingId: UUID): List<Map<String, Any?>> = service.listOfBuilding(buildingId).map { view(it) }

    @GetMapping("/drawings/{id}")
    @RequirePermission("fac:drawing:read")
    fun get(@PathVariable id: UUID): Map<String, Any?> =
        view(service.get(id)) + mapOf("versions" to service.versions(id).map { versionView(it) })

    @PostMapping(value = ["/drawings/{id}/versions"], consumes = [MediaType.MULTIPART_FORM_DATA_VALUE])
    @RequirePermission("fac:drawing:write")
    fun addVersion(@PathVariable id: UUID, @RequestPart("file") file: MultipartFile): ResponseEntity<Map<String, Any?>> {
        val up = service.addVersion(id, bytesOf(file))
        return ResponseEntity.status(if (up.replayed) HttpStatus.OK else HttpStatus.CREATED)
            .body(view(up.sheet) + mapOf("uploadedVersionNo" to up.versionNo, "replayed" to up.replayed))
    }

    @GetMapping("/drawings/{id}/image")
    @RequirePermission("fac:drawing:read")
    fun image(
        @PathVariable id: UUID,
        @RequestParam(required = false) version: Int?,
        @RequestHeader(value = "If-None-Match", required = false) ifNoneMatch: String?,
    ): ResponseEntity<ByteArray> {
        val img = service.image(id, version)
        val etag = "\"" + img.sha256 + "\""
        // 판 지정 = 내용 불변(오래 캐시), 현재 판 = 판이 바뀔 수 있어 매번 ETag 로 재확인
        val cache = if (version != null) CacheControl.maxAge(365, TimeUnit.DAYS).cachePrivate().immutable()
        else CacheControl.noCache().cachePrivate()
        val notModified = ifNoneMatch != null && ifNoneMatch.split(",").any { it.trim() == etag || it.trim() == "W/$etag" }
        val head = ResponseEntity.status(if (notModified) HttpStatus.NOT_MODIFIED else HttpStatus.OK).eTag(etag)
            .cacheControl(cache).header("X-Drawing-Version", img.versionNo.toString())
            .header("X-Image-Width", img.widthPx.toString()).header("X-Image-Height", img.heightPx.toString())
        if (notModified) {
            return head.build()
        }
        return head.contentType(MediaType.parseMediaType(img.mimeType)).contentLength(img.bytes.size.toLong()).body(img.bytes)
    }

    companion object {
        private fun bytesOf(file: MultipartFile): ByteArray {
            if (file.size > SheetImage.MAX_BYTES) {
                throw DomainException(DrawingService.TOO_LARGE, "도면 그림 상한 " + SheetImage.MAX_BYTES + " 바이트 초과")
                    .with("reason", "TOO_LARGE").with("maxBytes", SheetImage.MAX_BYTES)
            }
            return try {
                file.bytes
            } catch (e: IOException) {
                throw UncheckedIOException(e)
            }
        }

        private fun view(s: DrawingSheet): Map<String, Any?> {
            val m = LinkedHashMap<String, Any?>()
            m["id"] = s.sheetId
            m["sheetId"] = s.sheetId
            m["buildingId"] = s.buildingId
            m["floorNodeId"] = s.floorNodeId
            m["drawingKind"] = s.drawingKind
            m["title"] = s.title
            m["versionNo"] = s.versionNo
            m["widthPx"] = s.widthPx
            m["heightPx"] = s.heightPx
            m["mimeType"] = s.mimeType
            m["sha256"] = s.sha256
            m["sizeBytes"] = s.sizeBytes
            m["mode"] = if (s.tiled) "TILES" else "SINGLE_IMAGE"
            m["imagePath"] = if (s.versionId == null) null else "/api/v1/fac/drawings/" + s.sheetId + "/image"
            return m
        }

        private fun versionView(v: DrawingJdbc.VersionRow): Map<String, Any?> = linkedMapOf(
            "versionNo" to v.versionNo, "current" to v.current, "widthPx" to v.widthPx, "heightPx" to v.heightPx,
            "mimeType" to v.mimeType, "sha256" to v.sha256, "sizeBytes" to v.sizeBytes, "createdAt" to v.createdAt,
        )
    }
}
