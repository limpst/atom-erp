package com.atomeng.erp.aip

import com.atomeng.erp.aip.application.DroneFrameStep
import com.atomeng.erp.aip.domain.DroneFrameRules
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ObjectNode
import com.networknt.schema.JsonSchemaFactory
import com.networknt.schema.SpecVersion
import com.networknt.schema.ValidationMessage
import java.math.BigDecimal
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/** 드론 영상 · 프레임 순수 규칙(V0065) + FRAME_EXTRACT 워커 계약 문서(contract/frame-extract.openapi.json) — 합성 값만 */
class DroneFrameRulesTest {

    private val start: Instant = Instant.parse("2026-12-10T01:00:00Z")
    private val end: Instant = Instant.parse("2026-12-10T01:00:20Z")
    private val track = listOf(doubleArrayOf(127.0, 37.5, 10.0), doubleArrayOf(127.002, 37.502, 30.0),
        doubleArrayOf(127.004, 37.500, 50.0))

    @Test
    @DisplayName("위치 보간: 시작 = 첫 점, 끝 = 마지막 점, 1/4 지점 = 첫 구간 중간, 비행 시간 밖 · 빈 경로 = 위치 없음")
    fun locate() {
        val a = DroneFrameRules.locate(track, start, end, start)!!
        assertThat(a.lat).isEqualByComparingTo("37.500000")
        assertThat(a.lng).isEqualByComparingTo("127.000000")
        assertThat(a.altM).isEqualByComparingTo("10.0")
        val q = DroneFrameRules.locate(track, start, end, start.plusSeconds(5))!!
        assertThat(q.lat).isEqualByComparingTo("37.501000")
        assertThat(q.lng).isEqualByComparingTo("127.001000")
        assertThat(q.altM).isEqualByComparingTo("20.0")
        val z = DroneFrameRules.locate(track, start, end, end)!!
        assertThat(z.lng).isEqualByComparingTo("127.004000")
        assertThat(z.altM).isEqualByComparingTo("50.0")
        assertThat(DroneFrameRules.locate(track, start, end, end.plusMillis(1))).isNull()
        assertThat(DroneFrameRules.locate(track, start, end, start.minusMillis(1))).isNull()
        assertThat(DroneFrameRules.locate(listOf(), start, end, start)).isNull()
        assertThat(DroneFrameRules.locate(track, end, start, start)).isNull()
        // 점 1개 · 고도 없는 경로
        val one = DroneFrameRules.locate(listOf(doubleArrayOf(127.1, 37.6)), start, end, start.plusSeconds(3))!!
        assertThat(one.lat).isEqualByComparingTo("37.600000")
        assertThat(one.altM).isNull()
    }

    @Test
    @DisplayName("영상 형식: ftyp isom → mp4, ftyp qt → quicktime, HEIC 이미지 · JPEG · 짧은 바이트 = 영상 아님")
    fun videoMime() {
        fun head(brand: String): ByteArray = byteArrayOf(0, 0, 0, 0x18) + "ftyp$brand".toByteArray(StandardCharsets.US_ASCII)
        assertThat(DroneFrameRules.videoMime(head("isom"))).isEqualTo("video/mp4")
        assertThat(DroneFrameRules.videoMime(head("mp42"))).isEqualTo("video/mp4")
        assertThat(DroneFrameRules.videoMime(head("qt  "))).isEqualTo("video/quicktime")
        assertThat(DroneFrameRules.videoMime(head("heic"))).isNull()
        assertThat(DroneFrameRules.videoMime(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0, 0, 0, 0, 0, 0, 0, 0, 0)))
            .isNull()
        assertThat(DroneFrameRules.videoMime(byteArrayOf(0, 0))).isNull()
    }

    @Test
    @DisplayName("결함 메모: 프레임 번호 · 영상 시각 · 촬영 시각(KST) · GPS · 고도 · 출처 · 현장, 위치 없으면 '위치 없음'")
    fun memo() {
        assertThat(DroneFrameRules.clock(24_049)).isEqualTo("00:24.0")
        assertThat(DroneFrameRules.clock(24_050)).isEqualTo("00:24.1")
        assertThat(DroneFrameRules.clock(3_723_400)).isEqualTo("1:02:03.4")
        val m = DroneFrameRules.memo(3, 6000, start.plusSeconds(6), BigDecimal("37.501200"), BigDecimal("127.001200"),
            BigDecimal("22.0"), "TRACK_INTERPOLATED", "합성 현장", "합성 교량")
        assertThat(m).isEqualTo("드론 프레임 #3 · 영상 00:06.0 · 촬영 2026-12-10 10:00:06 KST · GPS 37.501200, 127.001200 · " +
            "고도 22.0 m(비행 기록 보간) · 현장 합성 현장 · 시설물 합성 교량")
        assertThat(DroneFrameRules.memo(0, 0, null, null, null, null, "NONE", null, null))
            .isEqualTo("드론 프레임 #0 · 영상 00:00.0 · 위치 없음(텔레메트리 · 비행 기록 없음)")
        assertThat(DroneFrameRules.memo(1, 2000, null, BigDecimal("37.5"), BigDecimal("127.0"), null, "TELEMETRY", null, null))
            .contains("(영상 텔레메트리)").doesNotContain("고도")
    }

    @Test
    @DisplayName("FRAME_EXTRACT 계약 문서: 예시 요청 · 응답(DroneFrameStep.frameNode 프레임) 통과, 모르는 필드 · 영상 본문 동봉 · 잘못된 해시 거부")
    fun contract() {
        val spec = M.readTree(Files.readString(Path.of("contract", "frame-extract.openapi.json")))
        val req = M.readTree("""
            {"jobId":"01930000-0000-7000-8000-000000000001","video":{"bucket":"field-original",
             "objectKey":"aip-video/2026/12/x/y.mp4","sha256":"${"a".repeat(64)}","sizeBytes":1234,"mimeType":"video/mp4"},
             "everyMs":2000,"maxFrames":60,"maxWidth":1920,"format":"jpeg"}""".trimIndent())
        assertThat(validate(spec, "FrameExtractRequest", req)).isEmpty()
        val withBlob = req.deepCopy<ObjectNode>()
        (withBlob.get("video") as ObjectNode).put("videoB64", "AAAA")
        assertThat(validate(spec, "FrameExtractRequest", withBlob)).isNotEmpty()   // 영상 본문은 요청에 싣지 않는다
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 1, 2, 3)
        val res = M.createObjectNode()
        res.put("jobId", "01930000-0000-7000-8000-000000000001")
        res.putObject("video").put("durationMs", 12000).put("width", 3840).put("height", 2160).put("fps", 29.97)
            .put("codec", "h264").put("telemetry", "NONE")
        res.putArray("frames").add(DroneFrameStep.frameNode(0, 0, jpeg, 640, 384))
        res.putObject("provenance").put("tool", "ffmpeg 7.1")
        assertThat(validate(spec, "FrameExtractResponse", res)).isEmpty()
        val bad = res.deepCopy()
        (bad.get("frames").get(0) as ObjectNode).put("sha256", "XYZ")
        assertThat(validate(spec, "FrameExtractResponse", bad)).isNotEmpty()
        val extra = res.deepCopy()
        (extra.get("frames").get(0) as ObjectNode).put("pathOnWorker", "/tmp/f.jpg")
        assertThat(validate(spec, "FrameExtractResponse", extra)).isNotEmpty()
    }

    private fun validate(spec: JsonNode, schema: String, body: JsonNode): Set<ValidationMessage> {
        val root = M.createObjectNode()
        root.put("\$schema", "https://json-schema.org/draft/2020-12/schema")
        root.set<JsonNode>("components", spec.path("components"))
        root.put("\$ref", "#/components/schemas/$schema")
        return JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012).getSchema(root).validate(body)
    }

    private companion object {
        val M = ObjectMapper()
    }
}
