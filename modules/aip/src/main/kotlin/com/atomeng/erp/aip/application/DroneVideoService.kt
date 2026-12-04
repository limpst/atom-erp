package com.atomeng.erp.aip.application

import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.evidence.Buckets
import com.atomeng.common.evidence.ObjectStorage
import com.atomeng.erp.aip.adapter.out.persistence.AipJdbc
import com.atomeng.erp.aip.api.AipServiceCode
import com.atomeng.erp.aip.domain.AipCodes
import com.atomeng.erp.aip.domain.DroneFrameRules
import java.io.FilterInputStream
import java.io.InputStream
import java.math.BigDecimal
import java.security.MessageDigest
import java.sql.Timestamp
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.util.HexFormat
import java.util.UUID
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service

/**
 * 드론 영상 업로드 · 프레임 추출 요청 · 프레임 조회 (Notion 설계 아이디어 G 2 · 3단계, V0065).
 * <ol>
 *   <li>등록: 프로젝트 · 비행계획(선택) · 파일 이름 · MIME(mp4 · mov) · 크기 · SHA-256 · 촬영 시각 → UPLOADING</li>
 *   <li>업로드(`PUT …/content`): 서버가 스트리밍으로 temp 에 쓰면서 SHA-256 · 크기를 다시 계산 → 앞 바이트 형식 확인 →
 *       증거 저장소 WORM 버킷(field-original)에 복사 → STORED. 해시 · 형식 · 크기 불일치는 REJECTED(새 영상으로 다시 등록)</li>
 *   <li>프레임 추출: aip Job FRAME_EXTRACT(워커 = ffmpeg, 서버 JVM 은 디코딩하지 않음) — 실행은 [DroneFrameStep]</li>
 *   <li>추출이 끝나면 프레임마다 CRACK_DETECT Job(구독 [com.atomeng.erp.aip.adapter.in.event.DroneEventListener])</li>
 * </ol>
 * 큰 영상은 이어 올리기(tus, [DroneVideoUploadService] · V0074)로 올린다 — 한 번 PUT 은 작은 파일용으로 남긴다.
 * 영상은 core 첨부(이미지 · PDF 만 허용)가 아니라 같은 증거 저장소에 aip 가 직접 보관한다. 프레임은 core 첨부(소유자 AIP · VIDEO_FRAME).
 * 범위: PM · ENG = 투입 프로젝트만([AipAccess]), 업로드는 등록한 사람만.
 */
@Service
class DroneVideoService(
    private val db: AipJdbc,
    private val access: AipAccess,
    private val storage: ObjectStorage,
    private val jobs: JobService,
    private val actor: CurrentActor,
    private val clock: Clock,
    @param:Value("\${atom.aip.drone.video-max-bytes:1073741824}") private val maxBytes: Long,
) {

    @JvmRecord
    data class Register(
        val projectId: UUID?,
        val flightPlanId: UUID?,
        val fileName: String?,
        val mimeType: String?,
        val sizeBytes: Long?,
        val sha256: String?,
        val recordedAt: Instant?,
    )

    // ------------------------------------------------------------------ 등록 · 업로드

    fun register(r: Register): Map<String, Any?> {
        access.requireProject(WRITE, r.projectId)
        val mime = r.mimeType?.trim()?.lowercase()
        if (mime == null || mime !in DroneFrameRules.VIDEO_MIME) {
            throw DomainException(AipCodes.INVALID, "영상 형식은 video/mp4 · video/quicktime 만: ${r.mimeType}")
        }
        val sha = r.sha256?.trim()?.lowercase() ?: ""
        if (!SHA256.matches(sha)) {
            throw DomainException(AipCodes.INVALID, "sha256 은 16진수 64자")
        }
        if (r.sizeBytes == null || r.sizeBytes <= 0 || r.sizeBytes > maxBytes) {
            throw DomainException(AipCodes.INVALID, "영상 크기는 1 ~ $maxBytes 바이트").with("maxBytes", maxBytes)
        }
        if (r.flightPlanId != null) {
            val f = db.jdbc().queryForList("SELECT project_id FROM aip.drone_flight WHERE flight_plan_id = ?", r.flightPlanId)
            if (f.isNotEmpty() && f[0]["project_id"] != r.projectId) {
                throw DomainException(AipCodes.INVALID, "비행계획이 이 프로젝트의 계획이 아닙니다")
            }
        }
        val id = UuidV7.next()
        db.jdbc().update(
            """
            INSERT INTO aip.drone_video(id, project_id, flight_plan_id, file_name, mime_type, declared_size, declared_sha256,
                   recorded_at, uploaded_by)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent(),
            id, r.projectId, r.flightPlanId, safeName(r.fileName), mime, r.sizeBytes, sha,
            r.recordedAt?.let { Timestamp.from(it) }, actor.actorIdOrSystem())
        return get(id)
    }

    /**
     * 영상 본문 업로드(트랜잭션 밖 — 큰 파일 스트리밍). 같은 영상은 한 번만 STORED, 등록한 사람만 올릴 수 있다.
     * 해시 · 형식 · 크기 불일치는 REJECTED + 422(temp 삭제, 보관 안 함).
     */
    fun upload(id: UUID, content: InputStream): Map<String, Any?> = store(id, requireUploadable(id), content)

    /** 올릴 수 있는 영상인지(프로젝트 범위 · 등록한 사람 · UPLOADING) — 이어 올리기([DroneVideoUploadService])도 같은 규칙 */
    fun requireUploadable(id: UUID): Map<String, Any?> {
        val v = video(id)
        access.requireProject(WRITE, AipJdbc.uuid(v, "project_id"))
        if (AipJdbc.uuid(v, "uploaded_by") != actor.actorIdOrSystem()) {
            throw DomainException(AipCodes.INVALID_TRANSITION, "영상을 등록한 사람만 올릴 수 있습니다")
        }
        if ("UPLOADING" != AipJdbc.str(v, "status")) {
            throw DomainException(AipCodes.INVALID_TRANSITION, "이미 처리된 영상입니다(${AipJdbc.str(v, "status")})")
                .with("status", AipJdbc.str(v, "status"))
        }
        return v
    }

    /**
     * 본문(한 번 PUT 또는 이어 올린 청크를 이은 스트림) → temp 에 쓰며 SHA-256 · 크기 재계산 → 앞 바이트 형식 → WORM 복사 → STORED.
     * 불일치는 REJECTED + 422(reason).
     */
    fun store(id: UUID, v: Map<String, Any?>, content: InputStream): Map<String, Any?> {
        val declared = (v["declared_size"] as Number).toLong()
        val tempKey = "aip-video/$id"
        val hashing = HashingInput(content, Math.min(declared, maxBytes))
        try {
            storage.put(Buckets.TEMP_UPLOAD, tempKey, hashing, AipJdbc.str(v, "mime_type"))
        } catch (e: TooLarge) {
            storage.delete(Buckets.TEMP_UPLOAD, tempKey)
            reject(id, "SIZE_EXCEEDED")
            throw DomainException(AipCodes.INVALID, "신고 크기($declared 바이트)보다 큰 본문 — 업로드 거부")
        }
        val sha = hashing.hex()
        val size = hashing.count
        val head = storage.get(Buckets.TEMP_UPLOAD, tempKey).use { it.readNBytes(16) }
        val reason = when {
            size != declared -> "SIZE_MISMATCH"
            sha != AipJdbc.str(v, "declared_sha256") -> "SHA256_MISMATCH"
            DroneFrameRules.videoMime(head) != AipJdbc.str(v, "mime_type") -> "MEDIA_TYPE_MISMATCH"
            else -> null
        }
        if (reason != null) {
            storage.delete(Buckets.TEMP_UPLOAD, tempKey)
            reject(id, reason)
            throw DomainException(AipCodes.INVALID, "영상 검증 실패($reason) — 새 영상으로 다시 등록하세요").with("reason", reason)
        }
        val now = clock.instant().atOffset(ZoneOffset.UTC)
        val ext = if (AipJdbc.str(v, "mime_type") == "video/quicktime") "mov" else "mp4"
        val key = "aip-video/%04d/%02d/%s/%s.%s".format(now.year, now.monthValue, id, sha, ext)
        storage.copy(Buckets.TEMP_UPLOAD, tempKey, Buckets.FIELD_ORIGINAL, key)   // WORM 보관
        val n = db.jdbc().update(
            """
            UPDATE aip.drone_video SET status = 'STORED', size_bytes = ?, sha256 = ?, bucket = ?, object_key = ?, stored_at = now()
             WHERE id = ? AND status = 'UPLOADING'
            """.trimIndent(), size, sha, Buckets.FIELD_ORIGINAL, key, id)
        storage.delete(Buckets.TEMP_UPLOAD, tempKey)
        if (n == 0) {
            throw DomainException(AipCodes.INVALID_TRANSITION, "동시에 다른 업로드가 먼저 끝났습니다")
        }
        return get(id)
    }

    private fun reject(id: UUID, reason: String) {
        db.jdbc().update("UPDATE aip.drone_video SET status = 'REJECTED', reject_reason = ? WHERE id = ? AND status = 'UPLOADING'",
            reason, id)
    }

    // ------------------------------------------------------------------ 프레임 추출 요청

    /**
     * FRAME_EXTRACT Job 생성(우선순위 3 = 드론 대량). 이미 진행 중 · 성공한 추출이 있으면 그 Job 을 그대로 돌려준다(멱등).
     * 프레임 간격 · 최대 장수는 워커에 그대로 넘긴다(기본 2초 · 60장).
     */
    fun extract(id: UUID, everyMs: Int?, maxFrames: Int?): Map<String, Any?> {
        val v = video(id)
        val project = AipJdbc.uuid(v, "project_id")
        access.requireProject(WRITE, project)
        if ("STORED" != AipJdbc.str(v, "status")) {
            throw DomainException(AipCodes.INVALID_TRANSITION, "보관(STORED)된 영상만 프레임을 추출할 수 있습니다")
                .with("status", AipJdbc.str(v, "status"))
        }
        val current = AipJdbc.uuid(v, "extract_job_id")
        if (current != null && AipJdbc.str(db.get("job", current), "status") !in setOf("DEAD", "CANCELLED")) {
            return get(id)
        }
        val every = everyMs ?: DEFAULT_EVERY_MS
        val max = maxFrames ?: DEFAULT_MAX_FRAMES
        if (every !in 200..600_000 || max !in 1..300) {
            throw DomainException(AipCodes.INVALID, "프레임 간격 200 ms ~ 10분, 최대 1 ~ 300장")
        }
        val params = AipJdbc.MAPPER.createObjectNode()
        params.put("videoId", id.toString())
        params.put("everyMs", every)
        params.put("maxFrames", max)
        params.put("maxWidth", 1920)
        val attempt = (db.jdbc().queryForObject("SELECT count(*) FROM aip.job WHERE idempotency_key LIKE ?",
            Long::class.javaObjectType, "drone-video:$id:frames:%") ?: 0L) + 1
        val created = jobs.create(JobService.CreateCommand(AipServiceCode.FRAME_EXTRACT, null, project, listOf(), params,
            "drone-video:$id:frames:$attempt", Duration.ofHours(6), 3, REQUESTER, "ASYNC"), false)
        val jobId = AipJdbc.uuid(created.job, "id")
        db.jdbc().update("UPDATE aip.drone_video SET extract_job_id = ?, frame_every_ms = ?, max_frames = ? WHERE id = ?",
            jobId, every, max, id)
        return get(id)
    }

    // ------------------------------------------------------------------ 조회

    fun list(projectId: UUID?, flightPlanId: UUID?): List<Map<String, Any?>> =
        db.jdbc().queryForList(
            """
            SELECT v.*, j.status AS extract_status, (SELECT count(*) FROM aip.drone_frame f WHERE f.video_id = v.id) AS frame_count
              FROM aip.drone_video v LEFT JOIN aip.job j ON j.id = v.extract_job_id
             WHERE (?::uuid IS NULL OR v.project_id = ?) AND (?::uuid IS NULL OR v.flight_plan_id = ?)
             ORDER BY v.created_at DESC LIMIT 200
            """.trimIndent(), projectId, projectId, flightPlanId, flightPlanId,
        ).filter { access.allows(READ, AipJdbc.uuid(it, "project_id"), null) }.map { view(it) }

    fun get(id: UUID): Map<String, Any?> {
        val rows = db.jdbc().queryForList(
            """
            SELECT v.*, j.status AS extract_status, j.error::text AS extract_error,
                   (SELECT count(*) FROM aip.drone_frame f WHERE f.video_id = v.id) AS frame_count
              FROM aip.drone_video v LEFT JOIN aip.job j ON j.id = v.extract_job_id WHERE v.id = ?
            """.trimIndent(), id)
        if (rows.isEmpty()) {
            throw AipJdbc.notFound("drone_video", id)
        }
        access.requireProject(READ, AipJdbc.uuid(rows[0], "project_id"))
        val out = view(rows[0])
        out["extractError"] = rows[0]["extract_error"]?.let { AipJdbc.tree(it) }
        out["flight"] = flight(AipJdbc.uuid(rows[0], "flight_plan_id"))
        return out
    }

    /** 프레임 갤러리: 위치 · 균열 Job 상태 · 제안 수(결정 대기 · 결함 연결) · 결함 메모 */
    fun frames(videoId: UUID): List<Map<String, Any?>> {
        val v = video(videoId)
        access.requireProject(READ, AipJdbc.uuid(v, "project_id"))
        val flight = flight(AipJdbc.uuid(v, "flight_plan_id"))
        return db.jdbc().queryForList(
            """
            SELECT f.*, j.status AS crack_status,
                   (SELECT count(*) FROM aip.suggestion s WHERE s.photo_attachment_id = f.attachment_id) AS suggestions,
                   (SELECT count(*) FROM aip.suggestion s WHERE s.photo_attachment_id = f.attachment_id
                       AND s.status = 'SUGGESTED') AS pending,
                   (SELECT count(*) FROM aip.suggestion s WHERE s.photo_attachment_id = f.attachment_id
                       AND s.confirmed_defect_id IS NOT NULL) AS linked
              FROM aip.drone_frame f LEFT JOIN aip.job j ON j.id = f.crack_job_id
             WHERE f.video_id = ? ORDER BY f.frame_index
            """.trimIndent(), videoId,
        ).map { frameView(it, flight) }
    }

    /** 프레임 1장(첨부 id 로) — AI 균열 검토 화면이 결함 초안 메모에 넣을 위치 문장 */
    fun frameByAttachment(attachmentId: UUID): Map<String, Any?> {
        val rows = db.jdbc().queryForList(
            """
            SELECT f.*, j.status AS crack_status, 0 AS suggestions, 0 AS pending, 0 AS linked, v.project_id,
                   v.flight_plan_id AS video_flight_plan_id
              FROM aip.drone_frame f JOIN aip.drone_video v ON v.id = f.video_id
              LEFT JOIN aip.job j ON j.id = f.crack_job_id WHERE f.attachment_id = ?
            """.trimIndent(), attachmentId)
        if (rows.isEmpty()) {
            throw AipJdbc.notFound("drone_frame", attachmentId)
        }
        access.requireProject(READ, AipJdbc.uuid(rows[0], "project_id"))
        return frameView(rows[0], flight(AipJdbc.uuid(rows[0], "video_flight_plan_id")))
    }

    private fun frameView(f: Map<String, Any?>, flight: Map<String, Any?>?): MutableMap<String, Any?> {
        val m = LinkedHashMap<String, Any?>()
        m["id"] = f["id"]
        m["videoId"] = f["video_id"]
        m["frameIndex"] = f["frame_index"]
        m["tMs"] = f["t_ms"]
        m["clock"] = DroneFrameRules.clock((f["t_ms"] as Number).toLong())
        m["attachmentId"] = f["attachment_id"]
        m["sha256"] = AipJdbc.str(f, "sha256")?.trim()
        m["width"] = f["width"]
        m["height"] = f["height"]
        m["capturedAt"] = f["captured_at"]
        m["lat"] = f["lat"]
        m["lng"] = f["lng"]
        m["altM"] = f["alt_m"]
        m["geoSource"] = f["geo_source"]
        m["crackJobId"] = f["crack_job_id"]
        m["crackStatus"] = f["crack_status"]
        m["suggestions"] = f["suggestions"]
        m["pendingSuggestions"] = f["pending"]
        m["linkedDefects"] = f["linked"]
        m["memo"] = DroneFrameRules.memo((f["frame_index"] as Number).toInt(), (f["t_ms"] as Number).toLong(),
            AipJdbc.instant(f, "captured_at"), f["lat"] as BigDecimal?, f["lng"] as BigDecimal?, f["alt_m"] as BigDecimal?,
            AipJdbc.str(f, "geo_source") ?: "NONE", flight?.get("siteName") as String?, flight?.get("facilityName") as String?)
        return m
    }

    private fun flight(planId: UUID?): Map<String, Any?>? {
        if (planId == null) {
            return null
        }
        val rows = db.jdbc().queryForList(
            """
            SELECT flight_plan_id, flight_log_id, site_name, facility_name, started_at, ended_at, max_alt_m,
                   jsonb_array_length(track) AS track_points
              FROM aip.drone_flight WHERE flight_plan_id = ?
            """.trimIndent(), planId)
        if (rows.isEmpty()) {
            return null
        }
        val r = rows[0]
        return linkedMapOf("flightPlanId" to r["flight_plan_id"], "flightLogId" to r["flight_log_id"],
            "siteName" to r["site_name"], "facilityName" to r["facility_name"], "startedAt" to r["started_at"],
            "endedAt" to r["ended_at"], "maxAltM" to r["max_alt_m"], "trackPoints" to r["track_points"])
    }

    private fun view(r: Map<String, Any?>): MutableMap<String, Any?> {
        val m = LinkedHashMap<String, Any?>()
        m["id"] = r["id"]
        m["projectId"] = r["project_id"]
        m["flightPlanId"] = r["flight_plan_id"]
        m["fileName"] = r["file_name"]
        m["mimeType"] = r["mime_type"]
        m["declaredSize"] = r["declared_size"]
        m["sizeBytes"] = r["size_bytes"]
        m["sha256"] = (AipJdbc.str(r, "sha256") ?: AipJdbc.str(r, "declared_sha256"))?.trim()
        m["recordedAt"] = r["recorded_at"]
        m["status"] = r["status"]
        m["rejectReason"] = r["reject_reason"]
        m["storedAt"] = r["stored_at"]
        m["extractJobId"] = r["extract_job_id"]
        m["extractStatus"] = r["extract_status"]
        m["frameEveryMs"] = r["frame_every_ms"]
        m["maxFrames"] = r["max_frames"]
        m["frameCount"] = r["frame_count"]
        m["videoMeta"] = r["video_meta"]?.let { AipJdbc.tree(it) }
        m["uploadedBy"] = r["uploaded_by"]
        m["createdAt"] = r["created_at"]
        m["uploadPath"] = "/api/v1/aip/drone-videos/${r["id"]}/content"
        m["resumableUploadPath"] = "/api/v1/aip/drone-videos/${r["id"]}/uploads"   // tus 이어 올리기 세션 생성(2026-12-03)
        return m
    }

    private fun video(id: UUID): Map<String, Any?> {
        val rows = db.jdbc().queryForList("SELECT * FROM aip.drone_video WHERE id = ?", id)
        if (rows.isEmpty()) {
            throw AipJdbc.notFound("drone_video", id)
        }
        return rows[0]
    }

    /** 읽으면서 SHA-256 · 바이트 수를 세고, 한도를 넘으면 [TooLarge] */
    private class HashingInput(input: InputStream, private val limit: Long) : FilterInputStream(input) {
        private val md: MessageDigest = MessageDigest.getInstance("SHA-256")
        var count: Long = 0
            private set

        override fun read(): Int {
            val b = super.read()
            if (b >= 0) {
                md.update(b.toByte())
                add(1)
            }
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val n = super.read(b, off, len)
            if (n > 0) {
                md.update(b, off, n)
                add(n.toLong())
            }
            return n
        }

        private fun add(n: Long) {
            count += n
            if (count > limit) {
                throw TooLarge()
            }
        }

        fun hex(): String = HexFormat.of().formatHex(md.digest())
    }

    private class TooLarge : RuntimeException("영상 본문이 신고 크기를 넘음")

    companion object {
        const val READ = "aip:drone-video:read"
        const val WRITE = "aip:drone-video:write"
        const val REQUESTER = "AIP"   // aip.job.requester_module varchar(4) — 업무 키 재사용(사용자 무관)
        const val DEFAULT_EVERY_MS = 2000
        const val DEFAULT_MAX_FRAMES = 60
        private val SHA256 = Regex("^[0-9a-f]{64}$")

        private fun safeName(name: String?): String {
            val n = (name ?: "video.mp4").replace(Regex("[\\\\/\\r\\n\\t]"), "_").trim()
            return (if (n.isEmpty()) "video.mp4" else n).take(200)
        }
    }
}
