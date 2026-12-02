package com.atomeng.erp

import com.atomeng.common.events.OutboxRelay
import com.atomeng.common.evidence.Buckets
import com.atomeng.common.evidence.HashChain
import com.atomeng.common.evidence.ObjectStorage
import com.atomeng.erp.support.IntegrationTestBase
import com.atomeng.erp.support.RptFlow
import com.fasterxml.jackson.databind.JsonNode
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import javax.imageio.ImageIO
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.mock.web.MockMultipartFile
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.header
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

/**
 * FAC 도면 시트 그림(2026-12-03, V0058) + FLD 구역 sheetId 연결 + 앱 사진 업로드(PhotoAttached 먼저 → PNG 업로드) 통합 시험.
 * 도면 타일은 FAC 담당(2026-11-29 결정) — 이번 단계는 단일 이미지 모드. 모든 그림 · 데이터는 합성값.
 */
class FacDrawingSheetIntegrationTest : IntegrationTestBase() {

    @Autowired
    lateinit var storage: ObjectStorage

    @Autowired
    lateinit var relay: OutboxRelay

    lateinit var flow: RptFlow
    lateinit var pm: UUID

    @BeforeEach
    fun setUp() {
        clock.reset()
        pm = actor()
        flow = RptFlow(mvc, jdbc, objectMapper, relay)
    }

    private fun building(name: String): UUID {
        val site = UUID.randomUUID()
        val b = UUID.randomUUID()
        val by = UUID.randomUUID()
        jdbc.update("INSERT INTO fac.site(id, name, created_by, updated_by) VALUES (?, '합성 도면 단지', ?, ?)", site, by, by)
        jdbc.update(
            "INSERT INTO fac.building(id, site_id, name, status, data_source, created_by, updated_by) " +
                "VALUES (?, ?, ?, 'ACTIVE', 'MANUAL', ?, ?)",
            b, site, name, by, by,
        )
        return b
    }

    private fun upload(building: UUID, who: UUID, role: String, bytes: ByteArray, name: String, title: String?): ResultActions {
        val b = multipart("/api/v1/fac/buildings/$building/drawings")
            .file(MockMultipartFile("file", name, "application/octet-stream", bytes))
        if (title != null) {
            b.param("title", title)
        }
        b.param("drawingKind", "PLAN")
        return mvc.perform(`as`(b, who, role))
    }

    private fun addVersion(sheet: UUID, bytes: ByteArray): ResultActions =
        mvc.perform(`as`(multipart("/api/v1/fac/drawings/$sheet/versions")
            .file(MockMultipartFile("file", "v.png", "image/png", bytes)), pm, "PM"))

    private fun tree(r: ResultActions): JsonNode = objectMapper.readTree(r.andReturn().response.contentAsByteArray)

    private fun events(sheet: UUID): Int = jdbc.queryForObject(
        "SELECT count(*) FROM core.outbox_event WHERE event_type = 'fac.drawing.version-published' AND aggregate_id = ?",
        Int::class.java, sheet)!!

    @Test
    @DisplayName("도면 시트: PNG 올리기 → 크기 px · 단일 이미지 · 발행 이벤트 1회, 그림 GET 은 같은 바이트 + ETag(sha256) · If-None-Match 304")
    fun uploadAndServe() {
        val b = building("합성 도면 본관")
        val png = image(1200, 800, "png", 1)
        val created = tree(upload(b, pm, "PM", png, "1F.png", "1층 평면도").andExpect(status().isCreated())
            .andExpect(jsonPath("$.widthPx").value(1200)).andExpect(jsonPath("$.heightPx").value(800))
            .andExpect(jsonPath("$.mimeType").value("image/png")).andExpect(jsonPath("$.mode").value("SINGLE_IMAGE"))
            .andExpect(jsonPath("$.versionNo").value(1)).andExpect(jsonPath("$.sha256").value(sha(png))))
        val sheet = UUID.fromString(created.get("sheetId").asText())
        assertThat(events(sheet)).isEqualTo(1)
        // 원본은 drawings(WORM) 버킷에 내용 주소로
        val key = jdbc.queryForObject("SELECT object_key FROM fac.drawing_version WHERE drawing_id = ?", String::class.java, sheet)!!
        assertThat(key).endsWith(sha(png) + ".png")
        assertThat(storage.exists(Buckets.DRAWINGS, key)).isTrue()

        val eng = actor()
        val res = mvc.perform(`as`(get("/api/v1/fac/drawings/$sheet/image"), eng, "ENG")).andExpect(status().isOk())
            .andExpect(header().string("ETag", "\"" + sha(png) + "\""))
            .andExpect(header().string("X-Image-Width", "1200")).andExpect(header().string("X-Image-Height", "800"))
            .andExpect(header().string("Content-Type", "image/png")).andReturn().response
        assertThat(res.contentAsByteArray).isEqualTo(png)
        mvc.perform(`as`(get("/api/v1/fac/drawings/$sheet/image").header("If-None-Match", "\"" + sha(png) + "\""), eng, "ENG"))
            .andExpect(status().isNotModified())
        mvc.perform(`as`(get("/api/v1/fac/buildings/$b/drawings"), eng, "ENG")).andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].title").value("1층 평면도"))
            .andExpect(jsonPath("$[0].imagePath").value("/api/v1/fac/drawings/$sheet/image"))
    }

    @Test
    @DisplayName("도면 판: 같은 원본 재업로드는 200 replayed(새 판 · 이벤트 없음), 다른 원본은 2판 = 현재 판, 1판은 ?version=1 로 그대로")
    fun versionsAreIdempotentAndKept() {
        val b = building("합성 도면 별관")
        val v1 = image(400, 300, "png", 2)
        val sheet = UUID.fromString(tree(upload(b, pm, "PM", v1, "a.png", "별관 평면도").andExpect(status().isCreated()))
            .get("sheetId").asText())
        addVersion(sheet, v1).andExpect(status().isOk()).andExpect(jsonPath("$.replayed").value(true))
            .andExpect(jsonPath("$.versionNo").value(1))
        assertThat(events(sheet)).isEqualTo(1)
        val v2 = image(640, 480, "jpg", 3)
        addVersion(sheet, v2).andExpect(status().isCreated()).andExpect(jsonPath("$.versionNo").value(2))
            .andExpect(jsonPath("$.uploadedVersionNo").value(2)).andExpect(jsonPath("$.mimeType").value("image/jpeg"))
            .andExpect(jsonPath("$.widthPx").value(640))
        assertThat(events(sheet)).isEqualTo(2)
        mvc.perform(`as`(get("/api/v1/fac/drawings/$sheet"), pm, "PM")).andExpect(status().isOk())
            .andExpect(jsonPath("$.versions.length()").value(2)).andExpect(jsonPath("$.versions[0].current").value(true))
            .andExpect(jsonPath("$.versions[1].current").value(false))
        val old = mvc.perform(`as`(get("/api/v1/fac/drawings/$sheet/image?version=1"), pm, "PM")).andExpect(status().isOk())
            .andExpect(header().string("X-Drawing-Version", "1")).andReturn().response
        assertThat(old.contentAsByteArray).isEqualTo(v1)
        assertThat(old.getHeader("Cache-Control")).contains("immutable")
    }

    @Test
    @DisplayName("도면 거부: GIF · 깨진 파일 422 FAC-422-004, 제목 없음 422, 없는 시설물 404, 쓰기 권한 없는 역할(SALES) 403, 없는 시트 404")
    fun rejects() {
        val b = building("합성 도면 거부동")
        upload(b, pm, "PM", image(10, 10, "gif", 4), "x.gif", "GIF").andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.code").value("FAC-422-004")).andExpect(jsonPath("$.reason").value("FORMAT"))
        upload(b, pm, "PM", "합성 텍스트".toByteArray(), "x.png", "깨짐").andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.code").value("FAC-422-004"))
        upload(b, pm, "PM", image(10, 10, "png", 5), "  ", " ").andExpect(status().isUnprocessableEntity())
        upload(UUID.randomUUID(), pm, "PM", image(10, 10, "png", 6), "x.png", "없는 건물")
            .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("FAC-404-001"))
        upload(b, actor(), "SALES", image(10, 10, "png", 7), "x.png", "권한").andExpect(status().isForbidden())
        mvc.perform(`as`(get("/api/v1/fac/drawings/" + UUID.randomUUID() + "/image"), pm, "PM"))
            .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("FAC-404-003"))
    }

    @Test
    @DisplayName("FLD 구역 sheetId: 회차 건물의 시트만(다른 건물 시트 422), 회차 조회의 구역에 sheet 요약(크기 · 판 · 그림 경로)")
    fun fldZoneSheet() {
        val f = fldFixture()
        val png = image(800, 566, "png", 8)
        val sheet = UUID.fromString(tree(upload(f.building, f.pm, "PM", png, "1F.png", "1층").andExpect(status().isCreated()))
            .get("sheetId").asText())
        val otherSheet = UUID.fromString(tree(upload(building("합성 남의 건물"), f.pm, "PM", image(50, 50, "png", 9),
            "o.png", "남의 도면").andExpect(status().isCreated())).get("sheetId").asText())
        call(post("/api/v1/fld/rounds/" + f.round + "/zones"), f.pm, "PM",
            """{"zoneName":"남의도면","sheetId":"%s","assigneeId":"%s"}""".format(otherSheet, f.eng))
            .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("FLD-422-001"))
        call(post("/api/v1/fld/rounds/" + f.round + "/zones"), f.pm, "PM",
            """{"zoneName":"1F-도면","sheetId":"%s","assigneeId":"%s"}""".format(sheet, f.eng))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.sheetId").value(sheet.toString()))
            .andExpect(jsonPath("$.sheet.widthPx").value(800)).andExpect(jsonPath("$.sheet.heightPx").value(566))
        call(get("/api/v1/fld/rounds/" + f.round), f.eng, "ENG", null).andExpect(status().isOk())
            .andExpect(jsonPath("$.zones[?(@.zoneName == '1F-도면')].sheet.sha256").value(sha(png)))
            .andExpect(jsonPath("$.zones[?(@.zoneName == '1F-도면')].sheet.imagePath")
                .value("/api/v1/fac/drawings/$sheet/image"))
    }

    @Test
    @DisplayName("앱 사진: PhotoAttached 로 먼저 생긴 사진(mime 기본 jpeg)에 PNG 업로드 생성 → 신고 형식으로 맞춰 VERIFIED, 결함에 연결")
    fun photoAttachedThenPngUpload() {
        val f = fldFixture()
        val device = UUID.randomUUID()
        val defect = UUID.randomUUID()
        val photo = UUID.randomUUID()
        val png = image(120, 90, "png", 10)
        push(f, device, op(defect, "DefectCreated",
            """{"zoneId":"%s","typeCode":"CRK","geomNorm":{"type":"Point","coords":[0.25,0.5]}}""".format(f.zone)),
            op(defect, "PhotoAttached", """{"photoId":"%s","sha256":"%s","kind":"NEAR","sizeBytes":%d}"""
                .format(photo, sha(png), png.size)))
        assertThat(jdbc.queryForObject("SELECT mime_type FROM fld.photo WHERE id = ?", String::class.java, photo))
            .isEqualTo("image/jpeg")
        val up = tree(call(post("/api/v1/fld/uploads"), f.eng, "ENG",
            """{"photoId":"%s","roundId":"%s","defectId":"%s","deviceId":"%s","sha256":"%s","sizeBytes":%d,"mimeType":"image/png"}"""
                .format(photo, f.round, defect, device, sha(png), png.size)).andExpect(status().isCreated()))
        val upload = up.get("uploadId").asText()
        val half = png.size / 2
        mvc.perform(`as`(patch("/api/v1/fld/uploads/$upload").contentType("application/offset+octet-stream")
            .header("Upload-Offset", 0).content(png.copyOfRange(0, half)), f.eng, "ENG"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.offset").value(half))
        mvc.perform(`as`(patch("/api/v1/fld/uploads/$upload").contentType("application/offset+octet-stream")
            .header("Upload-Offset", half).content(png.copyOfRange(half, png.size)), f.eng, "ENG"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.photoState").value("VERIFIED"))
        assertThat(jdbc.queryForMap("SELECT mime_type, defect_id, upload_state FROM fld.photo WHERE id = ?", photo))
            .containsEntry("mime_type", "image/png").containsEntry("defect_id", defect).containsEntry("upload_state", "VERIFIED")
    }

    // ================================================================== FLD 합성 기준 데이터

    @JvmRecord
    data class Fx(val project: UUID, val building: UUID, val pm: UUID, val eng: UUID, val round: UUID, val zone: UUID)

    private fun fldFixture(): Fx {
        val pm = flow.employee("DRW")
        val eng = flow.employee("DRW")
        val project = flow.project(pm)
        flow.member(project, eng, "PART")
        val building = building("합성 FLD 도면동")
        flow.ensureOwnedBuilding(building, flow.clientOf(project))
        val round = UUID.fromString(tree(call(post("/api/v1/fld/rounds"), pm, "PM",
            """{"projectId":"%s","buildingId":"%s","surveyType":"PRECISE_INSPECTION"}""".format(project, building))
            .andExpect(status().isCreated())).get("id").asText())
        val zone = UUID.fromString(tree(call(post("/api/v1/fld/rounds/$round/zones"), pm, "PM",
            """{"zoneName":"1F-A","assigneeId":"%s"}""".format(eng)).andExpect(status().isCreated())).get("id").asText())
        return Fx(project, building, pm, eng, round, zone)
    }

    private fun call(
        b: org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder, who: UUID, role: String, body: String?,
    ): ResultActions {
        val builder = if (body != null) b.contentType("application/json").content(body) else b
        return mvc.perform(`as`(builder, who, role))
    }

    private fun push(f: Fx, device: UUID, vararg ops: String) {
        val r = tree(call(post("/api/v1/fld/sync/push"), f.eng, "ENG",
            """{"deviceId":"%s","roundId":"%s","clientLastPulledSeq":0,"ops":[%s]}""".format(device, f.round,
                ops.joinToString(","))).andExpect(status().isOk()))
        for (x in r.get("results")) {
            assertThat(x.get("status").asText()).`as`(x.toString()).isEqualTo("ACCEPTED")
        }
    }

    private fun op(defect: UUID, type: String, payload: String): String =
        """{"opId":"%s","defectId":"%s","eventType":"%s","hlc":"%016d:%04d:drw","payload":%s}""".format(
            UUID.randomUUID(), defect, type, clock.millis(), HLC.incrementAndGet() % 10_000, payload)

    companion object {
        private val HLC = AtomicInteger()

        private fun image(w: Int, h: Int, format: String, seed: Int): ByteArray {
            val img = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
            val g = img.createGraphics()
            g.color = Color.WHITE
            g.fillRect(0, 0, w, h)
            g.color = Color(seed * 20 % 256, 40, 90)
            g.drawRect(w / 10, h / 10, w * 8 / 10, h * 8 / 10)
            g.drawString("합성 도면 $seed", w / 5, h / 2)
            g.dispose()
            val out = ByteArrayOutputStream()
            ImageIO.write(img, format, out)
            return out.toByteArray()
        }

        private fun sha(b: ByteArray): String = HashChain.sha256(ByteArrayInputStream(b))
    }
}
