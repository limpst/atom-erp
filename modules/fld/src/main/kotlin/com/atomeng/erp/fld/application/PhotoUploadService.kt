package com.atomeng.erp.fld.application

import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.core.util.Hashing
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.common.evidence.Buckets
import com.atomeng.common.evidence.HashChain
import com.atomeng.common.evidence.MediaSniffer
import com.atomeng.common.evidence.ObjectStorage
import com.atomeng.erp.core.api.AttachmentIngestApi
import com.atomeng.erp.fld.adapter.out.persistence.FldJdbc
import com.atomeng.erp.fld.api.FldEvents
import com.atomeng.common.core.text.isBlankJava
import com.atomeng.common.core.text.splitJava
import com.atomeng.common.core.text.trimJava
import com.fasterxml.jackson.databind.JsonNode
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.io.SequenceInputStream
import java.io.UncheckedIOException
import java.sql.Timestamp
import java.time.Clock
import java.time.Instant
import java.util.Base64
import java.util.Collections
import java.util.HexFormat
import java.util.Locale
import java.util.UUID
import java.util.function.Supplier
import java.util.regex.Pattern
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate

/**
 * 사진 이어 올리기 (FR-FLD-017, BR-FLD-002, 05-IMPL Step 9) — tus 1.0 core 의미를 ERP 엔드포인트로 구현(tusd 미도입).
 * <ol>
 *   <li>생성: photoId · 기기 SHA-256 · 크기 → 세션(같은 사진의 열린 세션이 있으면 그것을 돌려줌 = 앱 재시작 후 재개)</li>
 *   <li>HEAD: 서버가 받은 바이트(Upload-Offset) — 끊긴 뒤 여기서부터 이어서 보낸다(이미 보낸 청크 재전송 없음, TC-FLD-005)</li>
 *   <li>PATCH: Upload-Offset 이 서버 값과 같을 때만 청크 저장(아니면 409 + 현재 offset), 선택 Upload-Checksum(sha256 base64)</li>
 *   <li>마지막 청크: 청크를 이어 스트리밍 SHA-256 → 기기 해시와 다르면 사진 REJECTED · 청크 삭제 · 409(TC-FLD-006, 재업로드 지시는
 *       pull 의 reuploadRequests) / 같으면 core::api [AttachmentIngestApi] 로 WORM 원본 · 회차 해시 체인 확정 →
 *       VERIFIED + `fld.photo.verified`</li>
 * </ol>
 * 청크는 temp-upload 버킷 `fld/{uploadId}/{offset}` 객체로 둔다(완료 · 거부 시 삭제).
 */
@Service
class PhotoUploadService(
    private val fld: FldJdbc,
    private val access: FldAccess,
    private val props: FldProperties,
    private val storage: ObjectStorage,
    private val attachments: AttachmentIngestApi,
    private val outbox: OutboxPublisher,
    private val actor: CurrentActor,
    private val clock: Clock,
    txManager: PlatformTransactionManager,
) {

    @JvmRecord
    data class CreateUpload(
        val photoId: UUID?, val roundId: UUID?, val defectId: UUID?, val deviceId: UUID?, val sha256: String?, val sizeBytes: Long?,
        val mimeType: String?, val kind: String?, val takenAt: Instant?, val exif: JsonNode?,
    )

    /** status = OPEN · COMPLETED · REJECTED, photoState = PENDING · UPLOADING · VERIFIED · REJECTED */
    @JvmRecord
    data class UploadState(
        val uploadId: UUID?, val photoId: UUID?, val offset: Long, val length: Long, val status: String?, val photoState: String?,
        val created: Boolean,
    )

    private val tx: TransactionTemplate = TransactionTemplate(txManager)

    fun maxChunkBytes(): Int = props.upload().maxChunkBytes()!!

    // ------------------------------------------------------------------ 생성 (tus POST /files · pre-create 훅)

    fun create(c: CreateUpload): UploadState {
        val sha = c.sha256?.lowercase(Locale.ROOT) ?: ""
        if (c.photoId == null || c.roundId == null || !SHA256.matcher(sha).matches() || c.sizeBytes == null ||
            c.sizeBytes <= 0
        ) {
            throw DomainException(FldErrors.INVALID, "photoId · roundId · sha256(64 hex) · sizeBytes(>0) 필수")
        }
        // 보안 검토 FLD-02: 신고 크기 상한 · 사진 MIME 허용 목록(실제 형식은 완료 때 매직 바이트로 확인)
        if (c.sizeBytes > props.upload().maxFileBytes()!!) {
            throw DomainException(FldErrors.FILE_TOO_LARGE, "사진 상한 " + props.upload().maxFileBytes() +
                " 바이트 초과").with("maxFileBytes", props.upload().maxFileBytes())
        }
        val mime = if (c.mimeType == null || c.mimeType.isBlankJava()) "image/jpeg" else MediaSniffer.normalize(c.mimeType)
        if (!mime.startsWith("image/") || !MediaSniffer.allowed(mime)) {
            throw DomainException(FldErrors.MEDIA_TYPE, "허용되지 않는 사진 형식: " + c.mimeType)
        }
        val round = fld.round(c.roundId)
        access.requireProject("fld:photo:upload", round.projectId)
        // 보안 검토 FLD-05: 결함은 같은 회차의 결함이어야 한다(다른 프로젝트 결함에 사진을 붙이지 못하게)
        if (c.defectId != null && fld.jdbc().queryForObject(
                "SELECT count(*) FROM fld.defect_current WHERE id = ? AND round_id = ?", Int::class.javaObjectType,
                c.defectId, c.roundId)!! == 0
        ) {
            throw DomainException(FldErrors.INVALID, "defectId 가 이 회차의 결함이 아닙니다")
        }
        val me: UUID = actor.actorIdOrSystem()
        return tx.execute {
            val rows: List<Map<String, Any?>> = fld.jdbc().queryForList(
                "SELECT id, round_id, device_sha256, upload_state FROM fld.photo WHERE id = ? OR device_sha256 = ? " +
                    "FOR UPDATE", c.photoId, sha)
            var photo: Map<String, Any?>? = null
            for (r in rows) {
                if (r["id"] != c.photoId) {
                    val dup = DomainException(FldErrors.PHOTO_EXISTS, "같은 원본(해시)이 다른 사진으로 이미 등록됨")
                    // 보안 검토 FLD-05: 다른 회차(다른 프로젝트일 수 있음) 사진 id 는 알려 주지 않는다
                    throw if (c.roundId == r["round_id"]) dup.with("existingPhotoId", r["id"]) else dup
                }
                photo = r
            }
            val now = clock.instant()
            if (photo == null) {
                fld.jdbc().update(
                    """
                    INSERT INTO fld.photo(id, round_id, defect_id, owner_type, kind, device_sha256, size_bytes,
                                          mime_type, exif, taken_at, device_id, upload_state, created_at, created_by)
                    VALUES (?, ?, ?, 'DEFECT', ?, ?, ?, ?, ?::jsonb, ?, ?, 'PENDING', ?, ?)
                    """.trimIndent(), c.photoId,
                    c.roundId, c.defectId, kind(c.kind), sha, c.sizeBytes, mime,
                    if (c.exif == null) "{}" else fld.json(c.exif), FldJdbc.ts(c.takenAt),
                    c.deviceId ?: actor.actorIdOrSystem(), Timestamp.from(now),
                    actor.actorIdOrSystem(),
                )
            } else {
                if (sha != (photo["device_sha256"] as String).trimJava() || c.roundId != photo["round_id"]) {
                    throw DomainException(FldErrors.PHOTO_EXISTS, "photoId 의 해시 · 회차가 기존 등록과 다릅니다")
                }
                if ("VERIFIED" == photo["upload_state"]) {
                    throw DomainException(FldErrors.PHOTO_EXISTS, "이미 검증된 사진입니다(중복 업로드 불필요)")
                        .with("photoState", "VERIFIED")
                }
            }
            val open: List<UUID> = fld.jdbc().queryForList(
                "SELECT id FROM fld.upload_session WHERE photo_id = ? AND status = 'OPEN'", UUID::class.java, c.photoId)
            if (!open.isEmpty()) {
                return@execute state(open[0], false)
            }
            // 보안 검토 FLD-02: 사용자당 열린(만료 전) 세션 수 상한 — 같은 사용자 생성은 advisory lock 으로 직렬화
            fld.jdbc().queryForList("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "fld-upload:$me")
            val openByMe: Int? = fld.jdbc().queryForObject(
                """
                SELECT count(*) FROM fld.upload_session WHERE created_by = ? AND status = 'OPEN' AND expires_at > ?
                """.trimIndent(),
                Int::class.javaObjectType, me, Timestamp.from(clock.instant()),
            )
            if (openByMe != null && openByMe >= props.upload().maxOpenSessionsPerUser()!!) {
                throw DomainException(FldErrors.TOO_MANY_SESSIONS, "열린 업로드 세션이 " +
                    props.upload().maxOpenSessionsPerUser() + "개를 넘습니다 — 진행 중인 업로드를 끝내거나 만료를 기다리세요")
                    .with("maxOpenSessions", props.upload().maxOpenSessionsPerUser())
            }
            val id = UuidV7.next()
            fld.jdbc().update(
                """
                INSERT INTO fld.upload_session(id, photo_id, total_bytes, device_id, created_at, updated_at, expires_at,
                                               created_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(), id, c.photoId, c.sizeBytes, c.deviceId, Timestamp.from(now),
                Timestamp.from(now), Timestamp.from(now.plus(props.upload().sessionTtl())), actor.actorIdOrSystem(),
            )
            // PhotoAttached op 로 먼저 생긴 사진 행은 mime 이 기본값(image/jpeg)이다 — 업로드 생성 때 신고 형식으로 맞춘다
            // (실제 형식은 완료 때 매직 바이트로 다시 확인, 2026-12-03 앱 사진 업로드)
            fld.jdbc().update("UPDATE fld.photo SET upload_state = 'UPLOADING', size_bytes = ?, mime_type = ? WHERE id = ? " +
                "AND upload_state IN ('PENDING','REJECTED')", c.sizeBytes, mime, c.photoId)
            state(id, true)
        }!!
    }

    // ------------------------------------------------------------------ HEAD offset

    fun head(uploadId: UUID): UploadState {
        val s = state(uploadId, false)
        access.requireProject("fld:photo:upload", projectOfPhoto(s.photoId))
        return s
    }

    private fun projectOfPhoto(photoId: UUID?): UUID? = fld.one("사진",
        """
        SELECT r.project_id FROM fld.photo p JOIN fld.survey_round r ON r.id = p.round_id WHERE p.id = ?
        """.trimIndent(), photoId)["project_id"] as UUID?

    private fun state(uploadId: UUID, created: Boolean): UploadState {
        val u = fld.one("업로드 세션",
            """
            SELECT s.id, s.photo_id, s.received_bytes, s.total_bytes, s.status, p.upload_state
              FROM fld.upload_session s JOIN fld.photo p ON p.id = s.photo_id WHERE s.id = ?
            """.trimIndent(), uploadId)
        return UploadState(uploadId, u["photo_id"] as UUID?, (u["received_bytes"] as Number).toLong(),
            (u["total_bytes"] as Number).toLong(), u["status"] as String?, u["upload_state"] as String?,
            created)
    }

    // ------------------------------------------------------------------ PATCH 청크

    /**
     * @param checksum tus checksum 확장 형식 "sha256 {base64}" (선택)
     */
    fun append(uploadId: UUID, offset: Long, chunk: ByteArray?, checksum: String?): UploadState {
        val before = state(uploadId, false)
        access.requireProject("fld:photo:upload", projectOfPhoto(before.photoId))
        if (chunk == null || chunk.isEmpty()) {
            throw DomainException(FldErrors.INVALID, "빈 청크")
        }
        if (chunk.size > props.upload().maxChunkBytes()!!) {
            throw DomainException(FldErrors.CHUNK_TOO_LARGE, "청크 상한 " + props.upload().maxChunkBytes() + " 바이트 초과")
        }
        val chunkSha = Hashing.sha256Hex(chunk)
        if (checksum != null && !checksum.isBlankJava()) {
            val parts = checksum.trimJava().splitJava("\\s+")
            if (parts.size != 2 || !"sha256".equals(parts[0], ignoreCase = true) ||
                HexFormat.of().formatHex(Base64.getDecoder().decode(parts[1])) != chunkSha
            ) {
                throw DomainException(FldErrors.CHUNK_CHECKSUM, "청크 체크섬 불일치 — 이 청크를 다시 보내세요")
                    .with("offset", before.offset)
            }
        }
        val after: UploadState = tx.execute {
            val u = fld.one("업로드 세션", "SELECT received_bytes, total_bytes, status, expires_at " +
                "FROM fld.upload_session WHERE id = ? FOR UPDATE", uploadId)
            val received = (u["received_bytes"] as Number).toLong()
            val total = (u["total_bytes"] as Number).toLong()
            if ("OPEN" != u["status"]) {
                throw DomainException(FldErrors.UPLOAD_NOT_OPEN, "열린 업로드 세션이 아닙니다(" + u["status"] + ")")
                    .with("status", u["status"])
            }
            if (!FldJdbc.inst(u["expires_at"])!!.isAfter(clock.instant())) {
                // 보안 검토 FLD-02: 만료 세션에는 청크를 더 받지 않는다(정리는 expireSessions)
                throw DomainException(FldErrors.UPLOAD_EXPIRED, "업로드 세션이 만료되었습니다 — 새 세션으로 다시 올리세요")
                    .with("reupload", true)
            }
            if (offset != received) {
                throw DomainException(FldErrors.OFFSET_MISMATCH, "Upload-Offset " + offset + " ≠ 서버 수신 " + received +
                    " — HEAD 로 확인 후 이어서 보내세요").with("currentOffset", received)
            }
            if (received + chunk.size > total) {
                throw DomainException(FldErrors.INVALID, "선언 크기($total)를 넘는 청크")
            }
            val key = "fld/%s/%015d".format(uploadId, offset)
            storage.put(Buckets.TEMP_UPLOAD, key, ByteArrayInputStream(chunk), "application/octet-stream")
            val now = clock.instant()
            fld.jdbc().update(
                """
                INSERT INTO fld.upload_chunk(session_id, offset_bytes, length, object_key, sha256, received_at)
                VALUES (?, ?, ?, ?, ?, ?)
                """.trimIndent(), uploadId, offset, chunk.size, key, chunkSha, Timestamp.from(now),
            )
            fld.jdbc().update("UPDATE fld.upload_session SET received_bytes = ?, updated_at = ? WHERE id = ?",
                received + chunk.size, Timestamp.from(now), uploadId)
            state(uploadId, false)
        }!!
        if (after.offset == after.length) {
            return finish(uploadId)
        }
        return after
    }

    // ------------------------------------------------------------------ 완료: SHA-256 검증 → core 첨부

    private fun finish(uploadId: UUID): UploadState {
        val u = fld.one("업로드 세션",
            """
            SELECT s.photo_id, s.total_bytes, p.device_sha256, p.round_id, p.defect_id, p.mime_type, p.taken_at,
                   r.project_id, r.evidence_mode
              FROM fld.upload_session s JOIN fld.photo p ON p.id = s.photo_id
              JOIN fld.survey_round r ON r.id = p.round_id WHERE s.id = ?
            """.trimIndent(), uploadId)
        val photoId = u["photo_id"] as UUID?
        val expected = (u["device_sha256"] as String).trimJava()
        val keys: List<String> = fld.jdbc().queryForList(
            "SELECT object_key FROM fld.upload_chunk WHERE session_id = ? ORDER BY offset_bytes", String::class.java, uploadId)
        // 보안 검토 FLD-02/05: 신고 MIME 을 믿지 않는다 — 조립한 원본의 매직 바이트가 신고 형식과 같아야 한다
        if (!MediaSniffer.matches(u["mime_type"] as String?, MediaSniffer.head(concat(keys)))) {
            reject(uploadId, photoId, "MIME_MISMATCH", keys)
            throw DomainException(FldErrors.MEDIA_TYPE, "사진 내용이 신고한 형식(" + u["mime_type"] + ")이 아닙니다")
                .with("reason", "MIME_MISMATCH").with("photoId", photoId).with("reupload", true)
        }
        val actual: String = try {
            concat(keys).use { input -> HashChain.sha256(input) }
        } catch (e: IOException) {
            throw UncheckedIOException(e)
        }
        if (actual != expected) {
            reject(uploadId, photoId, "HASH_MISMATCH", keys)
            log.warn("fld photo hash mismatch photo={} upload={} (device≠server) — REJECTED, 재업로드 지시", photoId, uploadId)
            throw DomainException(FldErrors.PHOTO_HASH_MISMATCH,
                "서버 재계산 SHA-256 이 기기 해시와 다릅니다 — 사진을 다시 올리세요(BR-FLD-002)")
                .with("reason", "HASH_MISMATCH").with("photoId", photoId).with("expectedSha256", expected)
                .with("serverSha256", actual).with("reupload", true)
        }
        val roundId = u["round_id"] as UUID?
        val evidence = true == u["evidence_mode"]
        // 증거 모드: 체인 시각은 기기 시각이 아니라 서버 수신 시각(A8-5 · TC-FLD-015)
        val captured: Instant? = if (evidence) clock.instant() else FldJdbc.inst(u["taken_at"])
        val stored: AttachmentIngestApi.Ingested = try {
            attachments.ingest(AttachmentIngestApi.IngestCommand(actual + ".jpg",
                u["mime_type"] as String?, (u["total_bytes"] as Number).toLong(), actual, captured, "FLD",
                "PHOTO", photoId, roundId), Supplier { concat(keys) })
        } catch (e: DomainException) {
            reject(uploadId, photoId, "CORE_REJECTED", keys)
            throw DomainException(FldErrors.PHOTO_HASH_MISMATCH, "core 첨부 검증 실패: " + e.message)
                .with("reason", "CORE_REJECTED").with("photoId", photoId).with("reupload", true)
        }
        val projectId = u["project_id"] as UUID?
        val defectId = u["defect_id"] as UUID?
        tx.executeWithoutResult {
            val now = clock.instant()
            fld.jdbc().update(
                """
                UPDATE fld.photo SET upload_state = 'VERIFIED', attachment_id = ?, server_sha256 = ?, chain_hash = ?,
                       verified_at = ?, reject_reason = NULL WHERE id = ?
                """.trimIndent(), stored.attachmentId, stored.sha256,
                stored.chainHash, Timestamp.from(now), photoId,
            )
            fld.jdbc().update("UPDATE fld.upload_session SET status = 'COMPLETED', updated_at = ? WHERE id = ?",
                Timestamp.from(now), uploadId)
            outbox.publish(FldEvents.PhotoVerified(photoId, roundId, projectId, defectId, stored.attachmentId,
                stored.sha256, stored.chainHash))
        }
        keys.forEach { k -> storage.delete(Buckets.TEMP_UPLOAD, k) }
        return state(uploadId, false)
    }

    /**
     * 보안 검토 FLD-02: 만료된 OPEN 세션 정리 — EXPIRED 로 바꾸고 임시 청크 객체 · 행을 지운다(사진은 재업로드 대기 REJECTED).
     *
     * @return 정리한 세션 수
     */
    fun expireSessions(): Int {
        val now = Timestamp.from(clock.instant())
        val expired: List<UUID> = fld.jdbc().queryForList(
            """
            SELECT id FROM fld.upload_session WHERE status = 'OPEN' AND expires_at <= ? ORDER BY expires_at LIMIT 500
            """.trimIndent(),
            UUID::class.java, now,
        )
        var n = 0
        for (id in expired) {
            val keys: List<String>? = tx.execute {
                val u: Map<String, Any?> = fld.jdbc().queryForList(
                    "SELECT photo_id, status FROM fld.upload_session WHERE id = ? FOR UPDATE", id)[0]
                if ("OPEN" != u["status"]) {
                    return@execute null
                }
                val k: List<String> = fld.jdbc().queryForList(
                    "SELECT object_key FROM fld.upload_chunk WHERE session_id = ?", String::class.java, id)
                fld.jdbc().update("DELETE FROM fld.upload_chunk WHERE session_id = ?", id)
                fld.jdbc().update("UPDATE fld.upload_session SET status = 'EXPIRED', reject_reason = 'EXPIRED', " +
                    "updated_at = ? WHERE id = ?", now, id)
                fld.jdbc().update("UPDATE fld.photo SET upload_state = 'REJECTED', reject_reason = 'UPLOAD_EXPIRED' " +
                    "WHERE id = ? AND upload_state = 'UPLOADING'", u["photo_id"])
                k
            }
            if (keys != null) {
                keys.forEach { k -> storage.delete(Buckets.TEMP_UPLOAD, k) }
                n++
            }
        }
        if (n > 0) {
            log.info("fld 업로드 세션 만료 정리 {}건", n)
        }
        return n
    }

    private fun concat(keys: List<String>): InputStream {
        val parts: List<InputStream> = keys.map { k -> storage.get(Buckets.TEMP_UPLOAD, k) }
        return SequenceInputStream(Collections.enumeration(parts))
    }

    private fun reject(uploadId: UUID, photoId: UUID?, reason: String, keys: List<String>) {
        tx.executeWithoutResult {
            val now = clock.instant()
            fld.jdbc().update("UPDATE fld.upload_session SET status = 'REJECTED', reject_reason = ?, updated_at = ? " +
                "WHERE id = ?", reason, Timestamp.from(now), uploadId)
            fld.jdbc().update("UPDATE fld.photo SET upload_state = 'REJECTED', reject_reason = ?, " +
                "reject_count = reject_count + 1 WHERE id = ?", reason, photoId)
        }
        keys.forEach { k -> storage.delete(Buckets.TEMP_UPLOAD, k) }
    }

    // ------------------------------------------------------------------ 사진 원본 재검증

    fun verify(photoId: UUID): Map<String, Any?> {
        val p = fld.one("사진",
            """
            SELECT p.id, p.device_sha256, p.attachment_id, p.upload_state, r.project_id
              FROM fld.photo p JOIN fld.survey_round r ON r.id = p.round_id WHERE p.id = ?
            """.trimIndent(), photoId)
        access.requireProject("fld:photo:verify", p["project_id"] as UUID?)
        val m = mutableMapOf<String, Any?>()
        m["photoId"] = photoId
        m["uploadState"] = p["upload_state"]
        m["deviceSha256"] = (p["device_sha256"] as String).trimJava()
        val att = p["attachment_id"] as UUID?
        if (att == null) {
            m["result"] = "NOT_UPLOADED"
            return m
        }
        val check = attachments.verifyObject(att).orElse(null)
        val match = check != null && check.match && check.recordedSha256 == m["deviceSha256"]
        m["attachmentId"] = att
        m["serverSha256"] = check?.actualSha256
        m["result"] = if (match) "MATCH" else "MISMATCH"
        return m
    }

    /** 회차 증거 체인(core 첨부 chain_scope = roundId) 전체 검증 — 끊김 · 분기 · 변조 위치 */
    fun verifyChain(roundId: UUID): Map<String, Any?> {
        val r = fld.round(roundId)
        access.requireProject("fld:photo:verify", r.projectId)
        val c = attachments.checkChain(roundId)
        val m = mutableMapOf<String, Any?>()
        m["roundId"] = roundId
        m["evidenceMode"] = r.evidenceMode
        m["valid"] = c.valid
        m["length"] = c.length
        m["brokenAt"] = c.brokenAt
        m["reason"] = c.reason
        return m
    }

    companion object {
        private val log = LoggerFactory.getLogger(PhotoUploadService::class.java)
        private val SHA256: Pattern = Pattern.compile("^[0-9a-f]{64}$")

        private fun kind(k: String?): String = if (k != null && listOf("FAR", "NEAR", "SCALE", "OVERVIEW").contains(k)) k else "NEAR"
    }
}
