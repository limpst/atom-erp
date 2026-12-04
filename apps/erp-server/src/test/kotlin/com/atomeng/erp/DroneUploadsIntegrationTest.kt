package com.atomeng.erp

import com.atomeng.common.events.OutboxRelay
import com.atomeng.common.evidence.Buckets
import com.atomeng.common.evidence.ObjectStorage
import com.atomeng.erp.aip.application.DroneVideoUploadService
import com.atomeng.erp.support.DroneFrameSamples
import com.atomeng.erp.support.IntegrationTestBase
import com.atomeng.erp.support.RptFlow
import com.fasterxml.jackson.databind.JsonNode
import java.io.ByteArrayInputStream
import java.nio.charset.Charset
import java.security.MessageDigest
import java.time.LocalDate
import java.time.ZoneId
import java.util.Base64
import java.util.HexFormat
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MvcResult
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

/**
 * 묶음 L(2026-12-03) 드론 후속:
 * - 비행 로그 CSV · DAT 허용(용도 EQP 비행 로그만) — CSV 는 UTF-8 · CP949 판별 후 수식 무력화본 저장, 실행 파일 · 압축 · 숨은 HTML 거부
 * - 드론 영상 이어 올리기(tus 1.0 core 의미, V0074) — FLD 사진 tus 와 같은 공용 규칙
 * 데이터는 모두 합성(가짜 로그 · 합성 MP4).
 */
class DroneUploadsIntegrationTest : IntegrationTestBase() {

    @Autowired
    lateinit var relay: OutboxRelay

    @Autowired
    lateinit var storage: ObjectStorage

    @Autowired
    lateinit var videoUploads: DroneVideoUploadService

    lateinit var flow: RptFlow

    private val seoul: ZoneId = ZoneId.of("Asia/Seoul")

    @BeforeEach
    fun setUp() {
        flow = RptFlow(mvc, jdbc, objectMapper, relay)
    }

    private fun call(b: MockHttpServletRequestBuilder, actor: UUID, role: String, expect: Int): JsonNode =
        flow.call(b, actor, role, expect)

    private fun raw(b: MockHttpServletRequestBuilder, actor: UUID, role: String, expect: Int): MvcResult =
        mvc.perform(`as`(b, actor, role)).andExpect(status().`is`(expect)).andReturn()

    private fun json(b: MockHttpServletRequestBuilder, body: String): MockHttpServletRequestBuilder =
        b.contentType(MediaType.APPLICATION_JSON).content(body)

    private fun today(): LocalDate = LocalDate.now(clock.withZone(seoul))

    private fun sha(b: ByteArray): String = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b))

    private fun checksum(b: ByteArray): String = "sha256 " + Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(b))

    /** 승인된 비행계획(로그 파일을 올릴 수 있는 상태) → (계획 id, 조종자) */
    private fun approvedPlan(): Pair<String, UUID> {
        val admin = UUID.randomUUID()
        val pm = flow.employee("DUL-PM")
        val approver = flow.employee("DUL-PM2")
        val eng = flow.employee("DUL-ENG")
        val project = flow.project(pm)
        flow.member(project, eng, "PART")
        flow.member(project, approver, "PART")
        val drone = call(json(post("/api/v1/eqp/equipment"),
            """{"typeCode":"UAV","serialNo":"SYN-DUL-${UUID.randomUUID()}","model":"합성 드론","homeLocation":"합성 장비실"}"""),
            admin, "ADMIN", 201).get("id").asText()
        call(json(put("/api/v1/eqp/drones/$drone/profile"),
            """{"registrationNo":"SYN-UAV-${UUID.randomUUID().toString().take(8)}","mtowKg":6.5,
               "insurancePolicyNo":"SYN-INS","insuranceExpiresOn":"${today().plusDays(100)}"}"""), admin, "ADMIN", 200)
        val res = call(json(post("/api/v1/eqp/reservations"),
            """{"equipmentId":"$drone","projectId":"$project","from":"${today().plusDays(1)}","to":"${today().plusDays(2)}"}"""),
            eng, "ENG", 201).get("id").asText()
        call(json(post("/api/v1/eqp/reservations/$res:approve"), "{}"), pm, "PM", 200)
        val area = "[[127.000,37.500],[127.010,37.500],[127.010,37.510],[127.000,37.510]]"
        val plan = call(json(post("/api/v1/eqp/flight-plans"), """
            {"equipmentId":"$drone","projectId":"$project","siteName":"합성 현장","facilityName":"합성 교량",
             "plannedFrom":"${today().plusDays(1).atTime(10, 0).atZone(seoul).toInstant()}",
             "plannedTo":"${today().plusDays(1).atTime(10, 40).atZone(seoul).toInstant()}",
             "maxAltM":60,"area":$area,"reservationId":"$res"}""".trimIndent()), eng, "ENG", 201).get("id").asText()
        call(json(post("/api/v1/eqp/flight-plans/$plan/authority-approval"), """
            {"authorityName":"합성 지방항공청","approvalNo":"SYN-DOS-${UUID.randomUUID().toString().take(6)}",
             "validFrom":"${today().atStartOfDay(seoul).toInstant()}","validTo":"${today().plusDays(3).atStartOfDay(seoul).toInstant()}"}"""
            .trimIndent()), eng, "ENG", 200)
        call(post("/api/v1/eqp/flight-plans/$plan:submit"), eng, "ENG", 200)
        call(post("/api/v1/eqp/flight-plans/$plan:approve"), approver, "PM", 200)
        return Pair(plan, eng)
    }

    private fun logPut(plan: String, name: String, mime: String, body: ByteArray): MockHttpServletRequestBuilder =
        put("/api/v1/eqp/flight-plans/$plan/log-file").param("fileName", name).contentType(mime)
            .header("X-Content-Sha256", sha(body)).content(body)

    private fun storedText(attachmentId: String): String {
        val loc = jdbc.queryForMap("SELECT bucket, object_key FROM core.attachment WHERE id = ?::uuid", attachmentId)
        return storage.get(loc["bucket"] as String, loc["object_key"] as String).use { String(it.readAllBytes(), Charsets.UTF_8) }
    }

    @Test
    @DisplayName("비행 로그: CSV(CP949) → UTF-8 · 수식 칸 무력화 저장(숫자 칸 그대로) · DAT 허용 · 실행 파일 · zip · 숨은 HTML · 다른 용도 CSV 거부")
    fun flightLogCsvDat() {
        val (plan, eng) = approvedPlan()
        // CSV(CP949): 수식으로 읽힐 칸 2개(=HYPERLINK · @SUM), 음수 위도는 숫자라 그대로
        val csvText = "시각,위도,경도,고도,메모\r\n10:00:01,-33.8688,151.2093,30.5,=HYPERLINK(\"http://합성.invalid\")\r\n" +
            "10:00:02,-33.8689,151.2094,31.0,\"@SUM(A1:A2)\"\r\n"
        val cp949 = csvText.toByteArray(Charset.forName("x-windows-949"))
        val r = call(logPut(plan, "FLY001.csv", "text/csv", cp949), eng, "ENG", 200)
        assertThat(r.get("charset").asText()).isEqualTo("CP949")
        assertThat(r.get("neutralizedCells").asInt()).isEqualTo(2)
        assertThat(r.get("originalSha256").asText()).isEqualTo(sha(cp949))
        assertThat(r.get("sha256").asText()).isNotEqualTo(sha(cp949))
        val stored = storedText(r.get("attachmentId").asText())
        assertThat(stored).contains("'=HYPERLINK(").contains("\"'@SUM(A1:A2)\"").contains(",-33.8688,").contains("시각,위도")
        assertThat(jdbc.queryForObject("SELECT mime_type FROM core.attachment WHERE id = ?::uuid", String::class.java,
            r.get("attachmentId").asText())).isEqualTo("text/csv")
        // 원본 해시가 틀리면 422(전송 손상)
        call(put("/api/v1/eqp/flight-plans/$plan/log-file").param("fileName", "FLY001.csv").contentType("text/csv")
            .header("X-Content-Sha256", "0".repeat(64)).content(cp949), eng, "ENG", 422)

        // DAT(바이너리) — 확장자 .dat 만
        val dat = ByteArray(2048) { (it * 31 + 7).toByte() }
        dat[0] = 0x55
        dat[1] = 0x12
        val d = call(logPut(plan, "FLY001.DAT", "application/octet-stream", dat), eng, "ENG", 200)
        assertThat(d.get("sha256").asText()).isEqualTo(sha(dat))
        call(logPut(plan, "FLY001.bin", "application/octet-stream", dat), eng, "ENG", 422)

        // 거부: 실행 파일 · 압축(zip 폭탄 포함 — 풀지 않음) · 숨은 HTML · 텍스트 아닌 CSV
        fun reason(name: String, mime: String, body: ByteArray): String =
            call(logPut(plan, name, mime, body), eng, "ENG", 422).path("reason").asText()
        assertThat(reason("evil.dat", "application/octet-stream", "MZ\u0090\u0000synthetic-pe".toByteArray(Charsets.ISO_8859_1)))
            .isEqualTo("EXECUTABLE")
        assertThat(reason("elf.dat", "application/octet-stream", byteArrayOf(0x7F, 'E'.code.toByte(), 'L'.code.toByte(), 'F'.code.toByte(), 2, 1)))
            .isEqualTo("EXECUTABLE")
        assertThat(reason("bomb.dat", "application/octet-stream", byteArrayOf(0x50, 0x4B, 0x03, 0x04, 20, 0, 0, 0, 8, 0)))
            .isEqualTo("ARCHIVE")
        assertThat(reason("page.dat", "application/octet-stream", "\u0000\u0001<html><body onload=x>".toByteArray(Charsets.ISO_8859_1)))
            .isEqualTo("HIDDEN_HTML")
        assertThat(reason("x.csv", "text/csv", "a,b\r\n1,<script>alert(1)</script>\r\n".toByteArray())).isEqualTo("HIDDEN_HTML")
        assertThat(reason("gz.csv", "text/csv", byteArrayOf(0x1F, 0x8B.toByte(), 8, 0, 0))).isEqualTo("NOT_TEXT")
        call(logPut(plan, "tool.exe", "application/x-msdownload", "MZ".toByteArray()), eng, "ENG", 422)

        // presign 직접 경로: 수식 칸이 남은 CSV 는 거부(서버 경유 PUT 이 무력화해 저장한다)
        val formula = "a,b\r\n1,=1+1\r\n".toByteArray()
        val p = call(json(post("/api/v1/core/attachments:presign"), """
            {"fileName":"raw.csv","mimeType":"text/csv","sizeBytes":${formula.size},"sha256":"${sha(formula)}",
             "ownerModule":"EQP","ownerType":"FLIGHT_PLAN","ownerId":"$plan","chainScope":"$plan"}"""), eng, "ENG", 201)
        storage.put(Buckets.TEMP_UPLOAD, p.get("tempKey").asText(), ByteArrayInputStream(formula), "text/csv")
        assertThat(call(post("/api/v1/core/attachments/uploads/${p.get("uploadId").asText()}:complete"), eng, "ENG", 422)
            .get("reason").asText()).isEqualTo("CSV_FORMULA")

        // 다른 용도의 첨부(비행 로그가 아님)는 여전히 CSV · DAT 거부(용도별 허용 목록)
        for (m in listOf("text/csv" to "x.csv", "application/octet-stream" to "x.dat")) {
            val e = call(json(post("/api/v1/core/attachments:presign"), """
                {"fileName":"${m.second}","mimeType":"${m.first}","sizeBytes":10,"sha256":"${"a".repeat(64)}",
                 "ownerModule":"FLD","ownerType":"PHOTO","ownerId":"${UUID.randomUUID()}","chainScope":"${UUID.randomUUID()}"}"""),
                eng, "ENG", 422)
            assertThat(e.get("code").asText()).isEqualTo("CORE-422-014")
            assertThat(e.get("allowed").toString()).doesNotContain("text/csv")
        }
    }

    @Test
    @DisplayName("드론 영상 이어 올리기: 세션 생성(등록자만 · 재개 = 같은 세션) → PATCH 청크 · offset 불일치 409 · 체크섬 422 · HEAD → 마지막 청크 = 검증 · WORM 보관")
    fun resumableVideoUpload() {
        val pm = flow.employee("DVU-PM")
        val eng = flow.employee("DVU-ENG")
        val project = flow.project(pm)
        flow.member(project, eng, "PART")
        val mp4 = DroneFrameSamples.syntheticMp4(4096)
        val video = call(json(post("/api/v1/aip/drone-videos"), """
            {"projectId":"$project","fileName":"DJI_0101.MP4","mimeType":"video/mp4","sizeBytes":${mp4.size},"sha256":"${sha(mp4)}"}"""),
            eng, "ENG", 201)
        val id = video.get("id").asText()
        assertThat(video.get("resumableUploadPath").asText()).isEqualTo("/api/v1/aip/drone-videos/$id/uploads")

        call(post("/api/v1/aip/drone-videos/$id/uploads"), pm, "PM", 409)   // 등록한 사람만
        val created = raw(post("/api/v1/aip/drone-videos/$id/uploads"), eng, "ENG", 201)
        assertThat(created.response.getHeader("Tus-Resumable")).isEqualTo("1.0.0")
        assertThat(created.response.getHeader("Upload-Offset")).isEqualTo("0")
        assertThat(created.response.getHeader("Upload-Length")).isEqualTo(mp4.size.toString())
        assertThat(created.response.getHeader("Upload-Max-Chunk-Bytes")).isNotBlank()
        val upload = objectMapper.readTree(created.response.contentAsByteArray).get("uploadId").asText()
        assertThat(created.response.getHeader("Location")).isEqualTo("/api/v1/aip/uploads/$upload")
        // 다시 만들면 같은 세션(앱 재시작 뒤 재개)
        assertThat(call(post("/api/v1/aip/drone-videos/$id/uploads"), eng, "ENG", 200).get("uploadId").asText()).isEqualTo(upload)

        fun chunk(offset: Int, part: ByteArray, actor: UUID = eng, role: String = "ENG", expect: Int = 200,
                  sum: String = checksum(part)): JsonNode =
            call(patch("/api/v1/aip/uploads/$upload").contentType("application/offset+octet-stream")
                .header("Tus-Resumable", "1.0.0").header("Upload-Offset", offset).header("Upload-Checksum", sum).content(part),
                actor, role, expect)

        val first = mp4.copyOfRange(0, 1000)
        assertThat(chunk(0, first).get("offset").asLong()).isEqualTo(1000)
        // 같은 청크 재전송 = offset 불일치 409 + 서버 offset
        val dup = chunk(0, first, expect = 409)
        assertThat(dup.get("code").asText()).isEqualTo("AIP-409-004")
        assertThat(dup.get("currentOffset").asLong()).isEqualTo(1000)
        // 체크섬 틀림 422 — 저장 안 함
        val rest = mp4.copyOfRange(1000, mp4.size)
        assertThat(chunk(1000, rest, expect = 422, sum = checksum(first)).get("code").asText()).isEqualTo("AIP-422-003")
        // 다른 사람은 이어 올릴 수 없다
        chunk(1000, rest, pm, "PM", 409)
        val h = raw(head("/api/v1/aip/uploads/$upload"), eng, "ENG", 200)
        assertThat(h.response.getHeader("Upload-Offset")).isEqualTo("1000")
        // 마지막 청크 → 한 번 PUT 과 같은 검증(SHA-256 · 크기 · 형식) → STORED · WORM
        val done = chunk(1000, rest)
        assertThat(done.get("status").asText()).isEqualTo("COMPLETED")
        assertThat(done.get("videoStatus").asText()).isEqualTo("STORED")
        val v = call(get("/api/v1/aip/drone-videos/$id"), eng, "ENG", 200)
        assertThat(v.get("sizeBytes").asLong()).isEqualTo(mp4.size.toLong())
        assertThat(v.get("sha256").asText()).isEqualTo(sha(mp4))
        val key = jdbc.queryForObject("SELECT object_key FROM aip.drone_video WHERE id = ?::uuid", String::class.java, id)
        assertThat(storage.get(Buckets.FIELD_ORIGINAL, key!!).use { it.readAllBytes() }).isEqualTo(mp4)
        assertThat(jdbc.queryForObject("SELECT count(*) FROM aip.drone_video_upload_chunk WHERE upload_id = ?::uuid",
            Int::class.java, upload)).isZero()
        assertThat(chunk(mp4.size, first, expect = 409).get("code").asText()).isEqualTo("AIP-409-005")   // 끝난 세션
        call(put("/api/v1/aip/drone-videos/$id/content").contentType("video/mp4").content(mp4), eng, "ENG", 409)   // 한 번만

        // 해시 불일치 → 영상 REJECTED · 세션 REJECTED · 청크 삭제
        val bad = call(json(post("/api/v1/aip/drone-videos"), """
            {"projectId":"$project","fileName":"bad.mp4","mimeType":"video/mp4","sizeBytes":${mp4.size},"sha256":"${"0".repeat(64)}"}"""),
            eng, "ENG", 201).get("id").asText()
        val badUpload = call(post("/api/v1/aip/drone-videos/$bad/uploads"), eng, "ENG", 201).get("uploadId").asText()
        val rej = call(patch("/api/v1/aip/uploads/$badUpload").contentType("application/offset+octet-stream")
            .header("Upload-Offset", 0).content(mp4), eng, "ENG", 422)
        assertThat(rej.get("reason").asText()).isEqualTo("SHA256_MISMATCH")
        assertThat(jdbc.queryForObject("SELECT status FROM aip.drone_video_upload WHERE id = ?::uuid", String::class.java, badUpload))
            .isEqualTo("REJECTED")
        assertThat(call(get("/api/v1/aip/drone-videos/$bad"), eng, "ENG", 200).get("status").asText()).isEqualTo("REJECTED")

        // 만료: 청크 거부 410 → 정리 → 새 세션으로 처음부터
        val late = call(json(post("/api/v1/aip/drone-videos"), """
            {"projectId":"$project","fileName":"late.mp4","mimeType":"video/mp4","sizeBytes":${mp4.size},"sha256":"${sha(mp4)}"}"""),
            eng, "ENG", 201).get("id").asText()
        val lateUpload = call(post("/api/v1/aip/drone-videos/$late/uploads"), eng, "ENG", 201).get("uploadId").asText()
        call(patch("/api/v1/aip/uploads/$lateUpload").contentType("application/offset+octet-stream")
            .header("Upload-Offset", 0).content(first), eng, "ENG", 200)
        jdbc.update("UPDATE aip.drone_video_upload SET expires_at = now() - interval '1 minute' WHERE id = ?::uuid", lateUpload)
        assertThat(call(patch("/api/v1/aip/uploads/$lateUpload").contentType("application/offset+octet-stream")
            .header("Upload-Offset", 1000).content(rest), eng, "ENG", 410).get("code").asText()).isEqualTo("AIP-410-001")
        assertThat(videoUploads.expireSessions()).isGreaterThanOrEqualTo(1)
        assertThat(jdbc.queryForObject("SELECT status FROM aip.drone_video_upload WHERE id = ?::uuid", String::class.java, lateUpload))
            .isEqualTo("EXPIRED")
        val again = call(post("/api/v1/aip/drone-videos/$late/uploads"), eng, "ENG", 201)
        assertThat(again.get("uploadId").asText()).isNotEqualTo(lateUpload)
        assertThat(again.get("offset").asLong()).isZero()
    }
}
