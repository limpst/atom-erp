package com.atomeng.erp.fac.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.core.util.Hashing
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.common.evidence.Buckets
import com.atomeng.common.evidence.ObjectStorage
import com.atomeng.erp.fac.adapter.out.persistence.BuildingRepository
import com.atomeng.erp.fac.adapter.out.persistence.DrawingJdbc
import com.atomeng.erp.fac.adapter.out.persistence.NodeJdbc
import com.atomeng.erp.fac.api.DrawingVersionPublished
import com.atomeng.erp.fac.api.FacDrawingQuery
import com.atomeng.erp.fac.api.FacDrawingQuery.DrawingSheet
import com.atomeng.erp.fac.domain.drawing.SheetImage
import com.atomeng.common.core.text.isBlankJava
import com.atomeng.common.core.text.trimJava
import java.io.ByteArrayInputStream
import java.time.Clock
import java.util.Optional
import java.util.UUID
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 도면 시트 그림 (2026-12-03, 02_FAC P4-8 첫 단계 · 05_FLD "타일은 FAC 가 만든다"). 이번 단계는 타일러 없이 단일 이미지 모드:
 * PNG · JPEG 원본을 drawings(WORM) 버킷에 내용 주소(`fac/{drawingId}/{sha256}.{ext}`)로 두고 크기(px)를 기록한다.
 * <ul>
 *   <li>판은 지우지 않는다(BR-FAC-009). 새 판 = 현재 판, 이전 판은 is_current 만 내린다.</li>
 *   <li>같은 도면에 같은 원본(SHA-256)을 다시 올리면 새 판을 만들지 않고 그 판을 돌려준다(replayed = true, 이벤트 없음).</li>
 *   <li>새 판마다 `fac.drawing.version-published` 1회(FLD 회차 패키지 소비).</li>
 * </ul>
 */
@Service
class DrawingService(
    private val drawings: DrawingJdbc,
    private val buildings: BuildingRepository,
    private val nodes: NodeJdbc,
    private val storage: ObjectStorage,
    private val outbox: OutboxPublisher,
    private val audit: AuditLog,
    private val actor: CurrentActor,
    private val clock: Clock,
) : FacDrawingQuery {

    /** 새 도면 시트 등록 요청 */
    @JvmRecord
    data class NewSheet(val buildingId: UUID, val title: String?, val kind: String?, val floorNodeId: UUID?)

    /** 판 올리기 결과 — replayed = 같은 원본이 이미 있어 새 판을 만들지 않음 */
    @JvmRecord
    data class Upload(val sheet: DrawingSheet, val versionNo: Int, val replayed: Boolean)

    /** 그림 바이트(현재 판 또는 지정 판) — 바이트 배열이라 data class 로 두지 않는다(equals 가 참조 비교가 됨) */
    class Image(
        val bytes: ByteArray, val mimeType: String, val sha256: String, val versionNo: Int, val current: Boolean,
        val widthPx: Int?, val heightPx: Int?,
    )

    @Transactional(readOnly = true)
    override fun sheet(sheetId: UUID?): Optional<DrawingSheet> = drawings.sheet(sheetId)

    @Transactional(readOnly = true)
    fun get(sheetId: UUID): DrawingSheet = drawings.sheet(sheetId)
        .orElseThrow { DomainException(NOT_FOUND, "도면 시트 없음: $sheetId") }

    @Transactional(readOnly = true)
    fun listOfBuilding(buildingId: UUID): List<DrawingSheet> {
        ensureBuilding(buildingId)
        return drawings.sheetsOfBuilding(buildingId)
    }

    @Transactional(readOnly = true)
    fun versions(sheetId: UUID): List<DrawingJdbc.VersionRow> {
        get(sheetId)
        return drawings.versions(sheetId)
    }

    /** 도면 시트 1장 + 첫 판 */
    @Transactional
    fun create(s: NewSheet, bytes: ByteArray): Upload {
        ensureBuilding(s.buildingId)
        val title = s.title?.trimJava()
        if (title == null || title.isBlankJava() || title.length > 200) {
            throw DomainException(INVALID, "title(1~200자) 필수")
        }
        val kind = s.kind ?: "PLAN"
        if (!KINDS.contains(kind)) {
            throw DomainException(INVALID, "drawingKind 는 $KINDS 중 하나")
        }
        if (s.floorNodeId != null) {
            val n = nodes.find(s.floorNodeId)
            if (n.isEmpty || n.get().buildingId != s.buildingId || n.get().deleted) {
                throw DomainException(INVALID, "이 시설물의 위치 노드가 아닙니다: " + s.floorNodeId)
            }
        }
        val info = inspect(bytes)
        val id = UuidV7.next()
        val by = actor.actorIdOrSystem()
        drawings.insertDrawing(id, s.buildingId, s.floorNodeId, kind, title, by)
        val up = publishVersion(id, s.buildingId, bytes, info)
        audit.append("FAC", AuditLog.Action.CREATE, "Drawing", id, null,
            mapOf("buildingId" to s.buildingId, "title" to title, "kind" to kind, "versionNo" to up.versionNo))
        return up
    }

    /** 도면 시트에 새 판(같은 원본이면 멱등) */
    @Transactional
    fun addVersion(sheetId: UUID, bytes: ByteArray): Upload {
        val sheet = get(sheetId)
        drawings.lockDrawing(sheetId)
        val info = inspect(bytes)
        val sha = Hashing.sha256Hex(bytes)
        val same = drawings.versionBySha(sheetId, sha)
        if (same.isPresent) {
            return Upload(drawings.sheet(sheetId).get(), same.get().versionNo, true)
        }
        val up = publishVersion(sheetId, sheet.buildingId, bytes, info)
        audit.append("FAC", AuditLog.Action.UPDATE, "Drawing", sheetId, mapOf("versionNo" to sheet.versionNo),
            mapOf("versionNo" to up.versionNo, "sha256" to sha))
        return up
    }

    /** 그림 바이트(versionNo = null 이면 현재 판) */
    @Transactional(readOnly = true)
    fun image(sheetId: UUID, versionNo: Int?): Image {
        get(sheetId)
        val v = drawings.version(sheetId, versionNo)
            .orElseThrow { DomainException(NOT_FOUND, "도면 판 없음: $sheetId v" + (versionNo ?: "current")) }
        val bytes = storage.get(Buckets.DRAWINGS, v.objectKey).use { it.readAllBytes() }
        if (Hashing.sha256Hex(bytes) != v.sha256) {
            // 원본 변조 · 유실 — 그리지 않는다(WORM 이라 정상이면 일어나지 않음)
            throw DomainException(INTEGRITY, "도면 원본 해시가 기록과 다릅니다(v" + v.versionNo + ")")
        }
        return Image(bytes, v.mimeType ?: SheetImage.sniff(bytes.copyOf(minOf(bytes.size, 16))) ?: "application/octet-stream",
            v.sha256, v.versionNo, v.current, v.widthPx, v.heightPx)
    }

    private fun publishVersion(sheetId: UUID, buildingId: UUID, bytes: ByteArray, info: SheetImage.Info): Upload {
        val sha = Hashing.sha256Hex(bytes)
        val key = "fac/%s/%s.%s".format(sheetId, sha, if (info.mimeType == "image/png") "png" else "jpg")
        // 내용 주소 키 — 앞선 시도가 저장만 하고 DB 에서 되돌려졌어도 같은 객체를 그대로 쓴다(WORM 덮어쓰기 없음)
        if (!storage.exists(Buckets.DRAWINGS, key)) {
            storage.put(Buckets.DRAWINGS, key, ByteArrayInputStream(bytes), info.mimeType)
        }
        val versionNo = drawings.nextVersionNo(sheetId)
        val versionId = UuidV7.next()
        drawings.insertCurrentVersion(versionId, sheetId, versionNo, key, sha, info.mimeType, bytes.size.toLong(),
            info.widthPx, info.heightPx, actor.actorIdOrSystem(), clock.instant())
        outbox.publish(DrawingVersionPublished(sheetId, buildingId, versionId, versionNo, sha, info.widthPx, info.heightPx,
            info.mimeType))
        return Upload(drawings.sheet(sheetId).get(), versionNo, false)
    }

    private fun inspect(bytes: ByteArray): SheetImage.Info =
        try {
            SheetImage.inspect(bytes)
        } catch (e: SheetImage.Rejected) {
            val ex = DomainException(if (e.reason == "TOO_LARGE") TOO_LARGE else INVALID, e.message)
                .with("reason", e.reason)
            throw if (e.reason == "TOO_LARGE") ex.with("maxBytes", SheetImage.MAX_BYTES) else ex
        }

    private fun ensureBuilding(buildingId: UUID) {
        if (!buildings.existsById(buildingId)) {
            throw DomainException(BuildingService.NOT_FOUND, "시설물 없음: $buildingId")
        }
    }

    companion object {
        const val NOT_FOUND: String = "FAC-404-003"
        const val INVALID: String = "FAC-422-004"
        const val TOO_LARGE: String = "FAC-413-001"
        const val INTEGRITY: String = "FAC-500-001"

        @JvmField
        val KINDS: Set<String> = setOf("PLAN", "ELEVATION", "SECTION", "STRUCT", "ETC")
    }
}
