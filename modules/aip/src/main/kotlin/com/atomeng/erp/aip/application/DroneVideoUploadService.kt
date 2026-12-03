package com.atomeng.erp.aip.application

import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.evidence.ObjectStorage
import com.atomeng.common.evidence.ResumableChunks
import com.atomeng.erp.aip.adapter.out.persistence.AipJdbc
import com.atomeng.erp.aip.domain.AipCodes
import java.sql.Timestamp
import java.time.Clock
import java.time.Duration
import java.util.UUID
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate

/**
 * 드론 영상 이어 올리기 (tus 1.0 core 의미, 묶음 L 2026-12-03, V0074) — FLD 사진 tus 와 같은 공용 규칙([ResumableChunks]).
 * <ol>
 *   <li>생성 `POST /drone-videos/{id}/uploads`: 등록한 사람 · UPLOADING 영상만. 열린 세션이 있으면 그것(200 = 재시작 뒤 재개), 없으면 새 세션(201)</li>
 *   <li>`HEAD /uploads/{uploadId}`: 서버가 받은 바이트(Upload-Offset) — 끊긴 뒤 여기서부터</li>
 *   <li>`PATCH /uploads/{uploadId}`: Upload-Offset 이 서버 값과 같을 때만 청크 저장(아니면 409 + currentOffset), 선택 Upload-Checksum</li>
 *   <li>마지막 청크: 청크를 이은 스트림을 한 번 PUT 과 같은 검증([DroneVideoService.store] — SHA-256 · 크기 · 형식 → WORM)에 넘긴다.
 *       불일치면 영상 REJECTED · 세션 REJECTED · 청크 삭제</li>
 * </ol>
 * 만료 세션은 [expireSessions](정리 작업)이 EXPIRED 로 바꾸고 청크를 지운다. 영상은 UPLOADING 으로 남아 새 세션으로 다시 올릴 수 있다.
 */
@Service
class DroneVideoUploadService(
    private val db: AipJdbc,
    private val videos: DroneVideoService,
    private val access: AipAccess,
    storage: ObjectStorage,
    private val actor: CurrentActor,
    private val clock: Clock,
    txManager: PlatformTransactionManager,
    @param:Value("\${atom.aip.drone.upload.max-chunk-bytes:8388608}") private val maxChunkBytes: Int,
    @param:Value("\${atom.aip.drone.upload.session-ttl:24h}") private val sessionTtl: Duration,
    @param:Value("\${atom.aip.drone.upload.max-open-sessions-per-user:5}") private val maxOpenPerUser: Int,
) {

    /** status = OPEN · COMPLETED · REJECTED · EXPIRED, videoStatus = UPLOADING · STORED · REJECTED */
    @JvmRecord
    data class UploadState(val uploadId: UUID, val videoId: UUID, val offset: Long, val length: Long, val status: String,
                           val videoStatus: String, val created: Boolean)

    private val tx = TransactionTemplate(txManager)
    private val chunks = ResumableChunks(storage, "aip-video-upload")

    fun maxChunkBytes(): Int = maxChunkBytes

    // ------------------------------------------------------------------ 생성

    fun create(videoId: UUID): UploadState {
        val v = videos.requireUploadable(videoId)
        val me = actor.actorIdOrSystem()
        val total = (v["declared_size"] as Number).toLong()
        return tx.execute {
            db.jdbc().queryForList("SELECT id FROM aip.drone_video WHERE id = ? FOR UPDATE", videoId)
            val open = db.jdbc().queryForList(
                "SELECT id, expires_at FROM aip.drone_video_upload WHERE video_id = ? AND status = 'OPEN'", videoId)
            if (open.isNotEmpty()) {
                val id = open[0]["id"] as UUID
                if ((open[0]["expires_at"] as Timestamp).toInstant().isAfter(clock.instant())) {
                    return@execute state(id, false)
                }
                expire(id)   // 만료된 열린 세션은 닫고 새로
            }
            // 사용자당 열린(만료 전) 세션 상한 — 같은 사용자 생성은 advisory lock 으로 직렬화
            db.jdbc().queryForList("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "aip-video-upload:$me")
            val mine = db.jdbc().queryForObject(
                "SELECT count(*) FROM aip.drone_video_upload WHERE created_by = ? AND status = 'OPEN' AND expires_at > ?",
                Int::class.javaObjectType, me, Timestamp.from(clock.instant())) ?: 0
            if (mine >= maxOpenPerUser) {
                throw DomainException(AipCodes.TOO_MANY_UPLOADS, "열린 영상 업로드 세션이 $maxOpenPerUser 개를 넘습니다 — " +
                    "진행 중인 업로드를 끝내거나 만료를 기다리세요").with("maxOpenSessions", maxOpenPerUser)
            }
            val id = UuidV7.next()
            val now = clock.instant()
            db.jdbc().update("""
                INSERT INTO aip.drone_video_upload(id, video_id, total_bytes, expires_at, created_by, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)""".trimIndent(), id, videoId, total, Timestamp.from(now.plus(sessionTtl)), me,
                Timestamp.from(now), Timestamp.from(now))
            state(id, true)
        }!!
    }

    // ------------------------------------------------------------------ HEAD

    fun head(uploadId: UUID): UploadState {
        val s = state(uploadId, false)
        access.requireProject(DroneVideoService.WRITE, projectOf(s.videoId))
        return s
    }

    // ------------------------------------------------------------------ PATCH

    fun append(uploadId: UUID, offset: Long, chunk: ByteArray?, checksum: String?): UploadState {
        val before = head(uploadId)
        val owner = db.jdbc().queryForObject("SELECT created_by FROM aip.drone_video_upload WHERE id = ?", UUID::class.java,
            uploadId)
        if (owner != actor.actorIdOrSystem()) {
            throw DomainException(AipCodes.INVALID_TRANSITION, "업로드 세션을 만든 사람만 이어 올릴 수 있습니다")
        }
        val sha = try {
            chunks.precheck(chunk, maxChunkBytes, checksum, before.offset)
        } catch (r: ResumableChunks.Rejected) {
            throw error(r, offset, before.status)
        }
        val body = chunk!!
        val after = tx.execute {
            val u = db.jdbc().queryForMap("SELECT received_bytes, total_bytes, status, expires_at FROM aip.drone_video_upload " +
                "WHERE id = ? FOR UPDATE", uploadId)
            val received = (u["received_bytes"] as Number).toLong()
            try {
                chunks.accept(ResumableChunks.Session(u["status"] as String?, received, (u["total_bytes"] as Number).toLong(),
                    (u["expires_at"] as Timestamp?)?.toInstant()), offset, body.size, clock.instant())
            } catch (r: ResumableChunks.Rejected) {
                throw error(r, offset, u["status"] as String?)
            }
            val key = chunks.store(uploadId, offset, body)
            val now = Timestamp.from(clock.instant())
            db.jdbc().update("""
                INSERT INTO aip.drone_video_upload_chunk(upload_id, offset_bytes, length, object_key, sha256, received_at)
                VALUES (?, ?, ?, ?, ?, ?)""".trimIndent(), uploadId, offset, body.size, key, sha, now)
            db.jdbc().update("UPDATE aip.drone_video_upload SET received_bytes = ?, updated_at = ? WHERE id = ?",
                received + body.size, now, uploadId)
            state(uploadId, false)
        }!!
        return if (after.offset == after.length) finish(after) else after
    }

    /** 마지막 청크 — 이은 스트림을 한 번 PUT 과 같은 검증 · WORM 보관에 넘긴다 */
    private fun finish(s: UploadState): UploadState {
        val keys = keys(s.uploadId)
        try {
            val v = videos.requireUploadable(s.videoId)   // 그새 한 번 PUT 으로 끝났으면 여기서 거부 → 세션을 닫는다
            chunks.open(keys).use { videos.store(s.videoId, v, it) }
        } catch (e: DomainException) {
            close(s.uploadId, "REJECTED", e.problemReason())
            chunks.discard(keys)
            throw e
        }
        close(s.uploadId, "COMPLETED", null)
        chunks.discard(keys)
        return state(s.uploadId, false)
    }

    /** 만료된 OPEN 세션 정리 → 정리한 세션 수(영상은 UPLOADING 으로 남아 새 세션으로 다시 올린다) */
    fun expireSessions(): Int {
        val ids = db.jdbc().queryForList("SELECT id FROM aip.drone_video_upload WHERE status = 'OPEN' AND expires_at <= ? " +
            "ORDER BY expires_at LIMIT 500", UUID::class.java, Timestamp.from(clock.instant()))
        var n = 0
        for (id in ids) {
            val keys = tx.execute {
                val st = db.jdbc().queryForObject("SELECT status FROM aip.drone_video_upload WHERE id = ? FOR UPDATE",
                    String::class.java, id)
                if (st == "OPEN") expire(id) else null
            }
            if (keys != null) {
                chunks.discard(keys)
                n++
            }
        }
        if (n > 0) {
            log.info("aip 드론 영상 업로드 세션 만료 정리 {}건", n)
        }
        return n
    }

    // ------------------------------------------------------------------ 내부

    /** 세션을 EXPIRED 로 닫고 청크 행을 지운다(호출자 트랜잭션) → 지울 임시 객체 키 */
    private fun expire(id: UUID): List<String> {
        val k = keys(id)
        db.jdbc().update("DELETE FROM aip.drone_video_upload_chunk WHERE upload_id = ?", id)
        db.jdbc().update("UPDATE aip.drone_video_upload SET status = 'EXPIRED', reject_reason = 'EXPIRED', updated_at = ? " +
            "WHERE id = ?", Timestamp.from(clock.instant()), id)
        return k
    }

    private fun close(id: UUID, status: String, reason: String?) {
        tx.executeWithoutResult {
            db.jdbc().update("DELETE FROM aip.drone_video_upload_chunk WHERE upload_id = ?", id)
            db.jdbc().update("UPDATE aip.drone_video_upload SET status = ?, reject_reason = ?, updated_at = ? WHERE id = ?",
                status, reason?.take(200), Timestamp.from(clock.instant()), id)
        }
    }

    private fun keys(id: UUID): List<String> = db.jdbc().queryForList(
        "SELECT object_key FROM aip.drone_video_upload_chunk WHERE upload_id = ? ORDER BY offset_bytes", String::class.java, id)

    private fun projectOf(videoId: UUID): UUID? =
        db.jdbc().queryForList("SELECT project_id FROM aip.drone_video WHERE id = ?", UUID::class.java, videoId).firstOrNull()

    private fun state(id: UUID, created: Boolean): UploadState {
        val rows = db.jdbc().queryForList("""
            SELECT u.id, u.video_id, u.received_bytes, u.total_bytes, u.status, v.status AS video_status
              FROM aip.drone_video_upload u JOIN aip.drone_video v ON v.id = u.video_id WHERE u.id = ?""".trimIndent(), id)
        if (rows.isEmpty()) {
            throw AipJdbc.notFound("drone_video_upload", id)
        }
        val r = rows[0]
        return UploadState(id, r["video_id"] as UUID, (r["received_bytes"] as Number).toLong(),
            (r["total_bytes"] as Number).toLong(), r["status"] as String, r["video_status"] as String, created)
    }

    private fun error(r: ResumableChunks.Rejected, offset: Long, status: String?): DomainException =
        when (r.violation) {
            ResumableChunks.Violation.EMPTY_CHUNK -> DomainException(AipCodes.INVALID, "빈 청크")
            ResumableChunks.Violation.CHUNK_TOO_LARGE ->
                DomainException(AipCodes.CHUNK_TOO_LARGE, "청크 상한 $maxChunkBytes 바이트 초과").with("maxChunkBytes", maxChunkBytes)
            ResumableChunks.Violation.CHECKSUM_MISMATCH ->
                DomainException(AipCodes.CHUNK_CHECKSUM, "청크 체크섬 불일치 — 이 청크를 다시 보내세요").with("offset", r.currentOffset)
            ResumableChunks.Violation.NOT_OPEN ->
                DomainException(AipCodes.UPLOAD_NOT_OPEN, "열린 업로드 세션이 아닙니다($status)").with("status", status)
            ResumableChunks.Violation.EXPIRED ->
                DomainException(AipCodes.UPLOAD_EXPIRED, "업로드 세션이 만료되었습니다 — 새 세션으로 다시 올리세요").with("reupload", true)
            ResumableChunks.Violation.OFFSET_MISMATCH ->
                DomainException(AipCodes.UPLOAD_OFFSET_MISMATCH, "Upload-Offset $offset ≠ 서버 수신 ${r.currentOffset} — " +
                    "HEAD 로 확인 후 이어서 보내세요").with("currentOffset", r.currentOffset)
            ResumableChunks.Violation.EXCEEDS_LENGTH -> DomainException(AipCodes.INVALID, "신고 크기를 넘는 청크")
        }

    private fun DomainException.problemReason(): String = (properties()["reason"] as String?) ?: (message ?: "REJECTED")

    private companion object {
        val log = LoggerFactory.getLogger(DroneVideoUploadService::class.java)
    }
}
