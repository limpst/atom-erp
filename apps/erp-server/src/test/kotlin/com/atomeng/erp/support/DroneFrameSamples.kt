package com.atomeng.erp.support

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ObjectNode
import java.awt.BasicStroke
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.Base64
import java.util.HexFormat
import java.util.Random
import javax.imageio.ImageIO

/**
 * 드론 영상 프레임 추출(FRAME_EXTRACT) 워커 대역의 합성 응답 — 시험(FakeAipWorker)과 dev 서버(DevAipWorker)가 같이 쓴다.
 * 실제 ffmpeg 호출 없음. 프레임 = 회색 콘크리트 질감 위에 어두운 균열 선 1개(합성 JPEG, 균열 검출 대역 응답의 bbox 위치와 비슷하게).
 * 계약: modules/aip/contract/frame-extract.openapi.json
 */
object DroneFrameSamples {

    private val M = ObjectMapper()

    /** 합성 영상 길이(ms) — 요청 everyMs · maxFrames 와 함께 프레임 수를 정한다 */
    const val DURATION_MS = 12_000L

    /** 합성 JPEG(width × height, seed 로 질감 고정) */
    @JvmStatic
    fun jpeg(width: Int, height: Int, seed: Long): ByteArray {
        val img = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        val rnd = Random(seed)
        g.color = Color(150, 150, 146)
        g.fillRect(0, 0, width, height)
        repeat(width * height / 40) {
            val v = 120 + rnd.nextInt(60)
            g.color = Color(v, v, v - 4)
            g.fillRect(rnd.nextInt(width), rnd.nextInt(height), 2, 2)
        }
        g.color = Color(35, 32, 30)
        g.stroke = BasicStroke(Math.max(1f, width / 320f))
        val y = height / 2 + (seed % 7).toInt()
        g.drawLine((width * 0.62).toInt(), y, (width * 0.97).toInt(), y + height / 60)
        g.dispose()
        val out = ByteArrayOutputStream()
        ImageIO.write(img, "jpg", out)
        return out.toByteArray()
    }

    /** 워커 응답(FrameExtractResponse) — 요청의 everyMs · maxFrames 대로, 프레임 크기 640×384(5:3) */
    @JvmStatic
    fun reply(request: JsonNode, withGps: Boolean = false): JsonNode {
        val every = request.path("everyMs").asLong(2000)
        val max = request.path("maxFrames").asInt(60)
        val out: ObjectNode = M.createObjectNode()
        out.put("jobId", request.path("jobId").asText())
        val video = out.putObject("video")
        video.put("durationMs", DURATION_MS)
        video.put("fps", 29.97)
        video.put("width", 3840)
        video.put("height", 2160)
        video.put("codec", "h264")
        video.put("telemetry", if (withGps) "SRT" else "NONE")
        val frames = out.putArray("frames")
        var t = 0L
        var i = 0
        while (t <= DURATION_MS && i < max) {
            val bytes = jpeg(640, 384, 1000L + i)
            val f = frames.addObject()
            f.put("index", i)
            f.put("tMs", t)
            f.put("width", 640)
            f.put("height", 384)
            f.put("sha256", HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)))
            f.put("imageB64", Base64.getEncoder().encodeToString(bytes))
            if (withGps) {
                val gps = f.putObject("gps")
                gps.put("lat", 37.5 + i * 0.0001)
                gps.put("lng", 127.0 + i * 0.0001)
                gps.put("altM", 30.0 + i)
            }
            t += every
            i++
        }
        val prov = out.putObject("provenance")
        prov.put("tool", "synthetic (ffmpeg 대역)")
        prov.put("worker", "test")
        return out
    }

    /** 앞부분이 ISO BMFF(ftyp isom)인 합성 "mp4" 바이트 — 서버 형식 확인 통과용(재생 불가, 시험 전용) */
    @JvmStatic
    fun syntheticMp4(bodyBytes: Int): ByteArray {
        val head = byteArrayOf(0, 0, 0, 0x18, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(),
            'i'.code.toByte(), 's'.code.toByte(), 'o'.code.toByte(), 'm'.code.toByte(), 0, 0, 2, 0,
            'i'.code.toByte(), 's'.code.toByte(), 'o'.code.toByte(), 'm'.code.toByte(),
            'm'.code.toByte(), 'p'.code.toByte(), '4'.code.toByte(), '1'.code.toByte())
        val body = ByteArray(bodyBytes)
        Random(7).nextBytes(body)
        return head + body
    }
}
