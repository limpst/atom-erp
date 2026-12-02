package com.atomeng.erp.aip.application

import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.aip.adapter.out.persistence.AipJdbc
import com.atomeng.erp.aip.application.port.AipWorkerPort
import com.atomeng.erp.aip.domain.AipCodes
import com.atomeng.erp.aip.domain.AipRules
import com.atomeng.erp.aip.domain.DroneFrameRules
import com.atomeng.erp.core.api.AttachmentIngestApi
import com.fasterxml.jackson.core.type.TypeReference
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.node.ObjectNode
import java.io.ByteArrayInputStream
import java.math.BigDecimal
import java.math.RoundingMode
import java.sql.Timestamp
import java.time.Duration
import java.time.Instant
import java.util.Base64
import java.util.UUID
import org.springframework.stereotype.Component

/**
 * FRAME_EXTRACT Job 실행 단계 (V0065) — [JobExecutor] 가 트랜잭션 밖에서 부른다.
 * <ol>
 *   <li>Job 의 videoId 를 DB 에서 다시 찾는다(보관 STORED · Job 과 같은 프로젝트만 — params 의 저장 위치는 믿지 않는다)</li>
 *   <li>워커 `POST /internal/v1/video/frames` — 영상은 저장소 위치(bucket · objectKey · sha256)로 넘기고 워커(ffmpeg)가 읽는다</li>
 *   <li>응답 프레임(JPEG base64)을 검증(번호 · 시각 · 해시 · 형식 · 크기 · 장수) → core 첨부(소유자 AIP · VIDEO_FRAME, 체인 = 영상)</li>
 *   <li>프레임 위치: 워커 텔레메트리(gps) → 없으면 EQP 비행 경로 읽기 모델 보간 → 없으면 NONE</li>
 *   <li>Job 결과(result_ref)에는 이미지 본문 없이 프레임 id · 첨부 id 만 남긴다</li>
 * </ol>
 * 재시도 안전: (영상, 프레임 번호) 가 이미 있으면 같은 첨부를 다시 쓰고 새로 올리지 않는다.
 */
@Component
class DroneFrameStep(
    private val worker: AipWorkerPort,
    private val db: AipJdbc,
    private val ingest: AttachmentIngestApi,
) {

    fun extract(jobId: UUID, payload: JsonNode?, timeout: Duration): JobExecutor.Execution {
        val job = db.get("job", jobId)
        val params: JsonNode = payload ?: AipJdbc.MAPPER.createObjectNode()
        val videoId = params.path("videoId").asText(null)?.let { runCatching { UUID.fromString(it) }.getOrNull() }
            ?: throw DomainException(AipCodes.INVALID, "FRAME_EXTRACT 는 params.videoId 가 필요합니다")
        val rows = db.jdbc().queryForList("SELECT * FROM aip.drone_video WHERE id = ?", videoId)
        if (rows.isEmpty() || "STORED" != AipJdbc.str(rows[0], "status") ||
            AipJdbc.uuid(rows[0], "project_id") != AipJdbc.uuid(job, "project_id")
        ) {
            throw DomainException(AipCodes.INVALID, "추출할 수 있는 영상이 아닙니다(보관 · 같은 프로젝트만): $videoId")
        }
        val v = rows[0]
        val maxFrames = params.path("maxFrames").asInt(DroneVideoService.DEFAULT_MAX_FRAMES)
        val body = AipJdbc.MAPPER.createObjectNode()
        body.put("jobId", jobId.toString())
        val src = body.putObject("video")
        src.put("bucket", AipJdbc.str(v, "bucket"))
        src.put("objectKey", AipJdbc.str(v, "object_key"))
        src.put("sha256", AipJdbc.str(v, "sha256"))
        src.put("sizeBytes", (v["size_bytes"] as Number).toLong())
        src.put("mimeType", AipJdbc.str(v, "mime_type"))
        body.put("everyMs", params.path("everyMs").asInt(DroneVideoService.DEFAULT_EVERY_MS))
        body.put("maxFrames", maxFrames)
        body.put("maxWidth", params.path("maxWidth").asInt(1920))
        body.put("format", "jpeg")
        val t0 = System.nanoTime()
        val r = worker.post(AipWorkerPort.FRAME_EXTRACT, body, timeout)
        val rb: JsonNode = r.body ?: throw DomainException(AipCodes.INVALID, "워커 응답 본문 없음")
        val frames = rb.path("frames")
        if (!frames.isArray || frames.size() > maxFrames) {
            throw DomainException(AipCodes.INVALID, "워커 응답 frames 형식 오류(배열, 최대 $maxFrames 장)")
        }
        val flight = flight(AipJdbc.uuid(v, "flight_plan_id"))
        val base: Instant? = AipJdbc.instant(v, "recorded_at") ?: flight?.startedAt
        val out = AipJdbc.MAPPER.createObjectNode()
        out.put("jobId", jobId.toString())
        out.put("videoId", videoId.toString())
        out.set<JsonNode>("video", rb.path("video").deepCopy<JsonNode>())
        val list = out.putArray("frames")
        val seen = HashSet<Int>()
        for (f in frames) {
            val index = f.path("index").asInt(-1)
            val tMs = f.path("tMs").asLong(-1)
            if (index < 0 || tMs < 0 || !seen.add(index)) {
                throw DomainException(AipCodes.INVALID, "프레임 번호 · 시각 오류(index ≥ 0 중복 없음, tMs ≥ 0)")
            }
            val stored = existing(videoId, index) ?: store(jobId, videoId, f, index, tMs, base, flight)
            val o = list.addObject()
            o.put("index", index)
            o.put("tMs", tMs)
            o.put("frameId", stored.first.toString())
            o.put("attachmentId", stored.second.toString())
        }
        out.put("frameCount", list.size())
        db.jdbc().update("UPDATE aip.drone_video SET video_meta = ?::jsonb WHERE id = ?", rb.path("video").toString(), videoId)
        val prov = rb.path("provenance")
        return JobExecutor.Execution(out, if (prov.isMissingNode) null else prov, null, null,
            Math.max(r.latencyMs, (System.nanoTime() - t0) / 1_000_000))
    }

    private fun existing(videoId: UUID, index: Int): Pair<UUID, UUID>? {
        val rows = db.jdbc().queryForList("SELECT id, attachment_id FROM aip.drone_frame WHERE video_id = ? AND frame_index = ?",
            videoId, index)
        return if (rows.isEmpty()) null else Pair(AipJdbc.uuid(rows[0], "id")!!, AipJdbc.uuid(rows[0], "attachment_id")!!)
    }

    /** 프레임 1장 검증 → core 첨부 → drone_frame 1행. @return (frameId, attachmentId) */
    private fun store(jobId: UUID, videoId: UUID, f: JsonNode, index: Int, tMs: Long, base: Instant?, flight: Flight?):
        Pair<UUID, UUID> {
        val bytes = try {
            Base64.getDecoder().decode(f.path("imageB64").asText(""))
        } catch (e: IllegalArgumentException) {
            throw DomainException(AipCodes.INVALID, "프레임 $index imageB64 가 base64 가 아닙니다")
        }
        if (bytes.size < 4 || bytes.size > MAX_FRAME_BYTES ||
            (bytes[0].toInt() and 0xFF) != 0xFF || (bytes[1].toInt() and 0xFF) != 0xD8 || (bytes[2].toInt() and 0xFF) != 0xFF
        ) {
            throw DomainException(AipCodes.INVALID, "프레임 $index 는 JPEG(최대 ${MAX_FRAME_BYTES / 1024 / 1024}MB)이어야 합니다")
        }
        val sha = AipRules.sha256Hex(bytes)
        val claimed = f.path("sha256").asText("")
        if (claimed.isNotEmpty() && !claimed.equals(sha, ignoreCase = true)) {
            throw DomainException(AipCodes.INVALID, "프레임 $index sha256 이 본문과 다릅니다")
        }
        val captured = base?.plusMillis(tMs)
        val ing = ingest.ingest(AttachmentIngestApi.IngestCommand("frame-%05d.jpg".format(index), "image/jpeg",
            bytes.size.toLong(), sha, captured, OWNER_MODULE, OWNER_TYPE, videoId, videoId)) { ByteArrayInputStream(bytes) }
        val gps = f.path("gps")
        var lat: BigDecimal? = null
        var lng: BigDecimal? = null
        var alt: BigDecimal? = null
        var source = "NONE"
        if (gps.path("lat").isNumber && gps.path("lng").isNumber) {
            lat = gps.path("lat").decimalValue().setScale(6, RoundingMode.HALF_UP)
            lng = gps.path("lng").decimalValue().setScale(6, RoundingMode.HALF_UP)
            alt = if (gps.path("altM").isNumber) gps.path("altM").decimalValue().setScale(1, RoundingMode.HALF_UP) else null
            source = "TELEMETRY"
        } else if (flight != null) {
            DroneFrameRules.locate(flight.track, flight.startedAt, flight.endedAt, captured)?.let { p ->
                lat = p.lat
                lng = p.lng
                alt = p.altM
                source = "TRACK_INTERPOLATED"
            }
        }
        val id = UuidV7.next()
        db.jdbc().update(
            """
            INSERT INTO aip.drone_frame(id, video_id, frame_index, t_ms, attachment_id, sha256, width, height, captured_at,
                   lat, lng, alt_m, geo_source, extract_job_id)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (video_id, frame_index) DO NOTHING
            """.trimIndent(), id, videoId, index, tMs, ing.attachmentId, sha,
            if (f.path("width").isInt) f.path("width").asInt() else null,
            if (f.path("height").isInt) f.path("height").asInt() else null,
            captured?.let { Timestamp.from(it) }, lat, lng, alt, source, jobId)
        return existing(videoId, index) ?: Pair(id, ing.attachmentId)
    }

    /** EQP 비행 경로 읽기 모델(없으면 null) */
    @JvmRecord
    data class Flight(val track: List<DoubleArray>, val startedAt: Instant?, val endedAt: Instant?,
                      val siteName: String?, val facilityName: String?)

    fun flight(planId: UUID?): Flight? {
        if (planId == null) {
            return null
        }
        val rows = db.jdbc().queryForList(
            "SELECT track::text AS track, started_at, ended_at, site_name, facility_name FROM aip.drone_flight " +
                "WHERE flight_plan_id = ?", planId)
        if (rows.isEmpty()) {
            return null
        }
        val r = rows[0]
        return Flight(AipJdbc.MAPPER.readValue(r["track"] as String, POINTS), AipJdbc.instant(r, "started_at"),
            AipJdbc.instant(r, "ended_at"), r["site_name"] as String?, r["facility_name"] as String?)
    }

    companion object {
        const val OWNER_MODULE = "AIP"
        const val OWNER_TYPE = "VIDEO_FRAME"
        private const val MAX_FRAME_BYTES = 15 * 1024 * 1024
        private val POINTS: TypeReference<List<DoubleArray>> = object : TypeReference<List<DoubleArray>>() {}

        /** 시험 · dev 대역용: 워커 응답 프레임 1장(합성 JPEG 바이트) */
        @JvmStatic
        fun frameNode(index: Int, tMs: Long, jpeg: ByteArray, width: Int, height: Int): ObjectNode {
            val o = AipJdbc.MAPPER.createObjectNode()
            o.put("index", index)
            o.put("tMs", tMs)
            o.put("width", width)
            o.put("height", height)
            o.put("sha256", AipRules.sha256Hex(jpeg))
            o.put("imageB64", Base64.getEncoder().encodeToString(jpeg))
            return o
        }
    }
}
