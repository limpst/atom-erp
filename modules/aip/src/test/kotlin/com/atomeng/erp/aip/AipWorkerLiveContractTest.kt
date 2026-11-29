package com.atomeng.erp.aip

import com.atomeng.erp.aip.adapter.out.persistence.AipJdbc
import com.atomeng.erp.aip.adapter.out.worker.HttpAipWorkerClient
import com.atomeng.erp.aip.adapter.out.worker.WorkerRequestSigner
import com.atomeng.erp.aip.api.AipServiceCode
import com.atomeng.erp.aip.application.AipProperties
import com.atomeng.erp.aip.application.JobExecutor
import com.atomeng.erp.aip.application.port.AipWorkerPort
import com.atomeng.erp.aip.application.port.JobImageLoader
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.ServerSocket
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.time.Clock
import java.time.Duration
import java.util.Base64
import java.util.UUID
import javax.imageio.ImageIO
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/**
 * 실제 Python 워커를 이 시험 동안만 로컬(127.0.0.1, 임의 포트)로 띄워 클라이언트와 주고받는 계약 시험.
 * services/aip-worker/.venv 가 없으면(uv sync 전) 건너뛴다 — 그때는 [AipWorkerContractTest](WireMock, 같은 스키마)가 대신한다.
 * vLLM 이 필요 없는 엔드포인트(health · 측정 · 지식 검색)만 호출한다(health 는 vLLM 에 /models 조회 요청만 보냄 — 기동 · 중지 없음).
 * 이미지는 직접 그린 합성 띠(폭 7px)이고 스케일은 MANUAL(0.042857 mm/px → 0.300mm).
 */
class AipWorkerLiveContractTest {

    @Test
    @DisplayName("실워커 보안 AIP-06: 서명 없는 요청 · 틀린 서명 · 재전송(같은 nonce)은 401, 올바른 서명은 200")
    fun hmacRejectsUnsignedAndReplay() {
        val http = HttpClient.newHttpClient()
        val path = AipWorkerPort.KB_SEARCH
        val body = "{\"query\":\"균열\"}".toByteArray(StandardCharsets.UTF_8)
        val unsigned = http.send(HttpRequest.newBuilder(URI.create(base + path))
            .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofByteArray(body)).build(),
            HttpResponse.BodyHandlers.ofString())
        assertThat(unsigned.statusCode()).isEqualTo(401)
        val signer = WorkerRequestSigner(AipWorkerContractTest.SECRET, Clock.systemUTC())
        val h = signer.sign("POST", path, body)
        val ok = HttpRequest.newBuilder(URI.create(base + path)).header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofByteArray(body))
        h.forEach { (k, v) -> ok.header(k, v) }
        assertThat(http.send(ok.build(), HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(200)
        assertThat(http.send(ok.build(), HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(401)   // 재전송
        val h2 = signer.sign("POST", path, body)
        val tampered = HttpRequest.newBuilder(URI.create(base + path))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString("{\"query\":\"다른 본문\"}"))
        h2.forEach { (k, v) -> tampered.header(k, v) }
        assertThat(http.send(tampered.build(), HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(401)
    }

    @Test
    @DisplayName("실워커 계약: health 응답이 기록 스키마와 일치")
    fun health() {
        val r = HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create(base + AipWorkerPort.HEALTH))
            .timeout(Duration.ofSeconds(20)).build(), HttpResponse.BodyHandlers.ofString())
        assertThat(contract.validateResponse(AipWorkerPort.HEALTH, "get", "200", AipJdbc.MAPPER.readTree(r.body()))).isEmpty()
    }

    @Test
    @DisplayName("실워커 계약: Java → CRACK_MEASURE(합성 7px 띠, MANUAL 스케일) → 0.300mm · 경계 플래그, 응답 스키마 일치")
    fun measure() {
        val ex = JobExecutor(HttpAipWorkerClient(base, Duration.ofSeconds(5), AipJdbc.MAPPER,
            AipWorkerContractTest.SECRET, listOf(), Clock.systemUTC()),
            AipProperties(null, null, null, null), JobImageLoader { BAND })
        val p = AipJdbc.MAPPER.createObjectNode()
        p.putObject("scale").put("source", "MANUAL").put("mmPerPx", 0.3 / 7).put("mmPerPxUncert", 0.00003)
        val r = ex.execute(AipServiceCode.CRACK_MEASURE, UUID.randomUUID(), p, null, Duration.ofSeconds(60),
            UUID.randomUUID())
        val out = r.output!!
        assertThat(contract.validateResponse(AipWorkerPort.CRACK_MEASURE, "post", "200", out)).isEmpty()
        val c = out.path("components").get(0)
        assertThat(c.path("widthMaxMm").asDouble()).isEqualTo(0.3)
        assertThat(c.path("flags").toString()).contains("NEAR_GRADE_BOUNDARY_0_3MM")
        assertThat(out.path("image").path("scaleSource").asText()).isEqualTo("MANUAL")
    }

    @Test
    @DisplayName("실워커 계약: Java → KB_SEARCH(kiwipiepy 키워드 OR) — 권한 범위 밖 청크 제외, 응답 스키마 일치(TC-AIP-018)")
    fun kbSearch() {
        val ex = JobExecutor(HttpAipWorkerClient(base, Duration.ofSeconds(5), AipJdbc.MAPPER,
            AipWorkerContractTest.SECRET, listOf(), Clock.systemUTC()),
            AipProperties(null, null, null, null), JobImageLoader { BAND })
        val body = AipJdbc.MAPPER.readTree("{\"query\":\"지하주차장 슬래브 백태를 동반한 균열 소견\",\"scopes\":[\"INTERNAL\"]}")
        val r = ex.execute(AipServiceCode.KB_SEARCH, UUID.randomUUID(), body, null, Duration.ofSeconds(60),
            null)
        val out = r.output!!
        assertThat(contract.validateResponse(AipWorkerPort.KB_SEARCH, "post", "200", out)).isEmpty()
        assertThat(out.path("keywords").toString()).contains("백태")
        assertThat(out.path("hits").toString()).contains("백태").doesNotContain("권한 범위 밖")
    }

    companion object {
        var proc: Process? = null
        lateinit var base: String
        internal lateinit var contract: OpenApiContract

        /** 서버가 첨부에서 읽은 원본이라고 가정하는 합성 띠(폭 7px) PNG */
        @JvmField
        val BAND: ByteArray = try {
            Base64.getDecoder().decode(bandPng(7))
        } catch (e: Exception) {
            throw ExceptionInInitializerError(e)
        }

        @JvmStatic
        fun python(): Path? {
            val svc = OpenApiContract.specPath().parent.parent
            val win = svc.resolve(".venv/Scripts/python.exe")
            val nix = svc.resolve(".venv/bin/python")
            return if (Files.isRegularFile(win)) win else if (Files.isRegularFile(nix)) nix else null
        }

        @BeforeAll
        @JvmStatic
        fun startWorker() {
            val py = python()
            assumeTrue(py != null, "services/aip-worker/.venv 없음 — uv sync 후 실행됨")
            val port: Int = ServerSocket(0).use { s -> s.localPort }
            val log: File = Files.createTempFile("aip-worker", ".log").toFile()
            val pb = ProcessBuilder(py.toString(), "-m", "uvicorn", "atomeng_aip.app:app", "--host", "127.0.0.1",
                "--port", port.toString(), "--log-level", "warning")
                .directory(OpenApiContract.specPath().parent.parent.toFile())
                .redirectErrorStream(true).redirectOutput(log)
            pb.environment()["PYTHONIOENCODING"] = "utf-8"
            // AIP-06: 시험 전용 합성 공유 비밀 — 서명을 실제 Python 검증기가 받아들이는지 확인
            pb.environment()["ATOM_AIP_WORKER_SECRET"] = String(AipWorkerContractTest.SECRET, StandardCharsets.UTF_8)
            val started = pb.start()
            proc = started
            base = "http://127.0.0.1:$port"
            val http = HttpClient.newHttpClient()
            val until = System.nanoTime() + Duration.ofSeconds(90).toNanos()
            var up = false
            while (System.nanoTime() < until && started.isAlive) {
                try {
                    val r = http.send(HttpRequest.newBuilder(URI.create(base + AipWorkerPort.HEALTH))
                        .timeout(Duration.ofSeconds(10)).build(), HttpResponse.BodyHandlers.ofString())
                    if (r.statusCode() == 200) {
                        up = true
                        break
                    }
                } catch (e: IOException) {
                    Thread.sleep(300)
                }
            }
            assumeTrue(up, "워커 기동 실패(로그: $log)")
            contract = OpenApiContract.load()
        }

        @AfterAll
        @JvmStatic
        fun stopWorker() {
            val p = proc
            if (p != null) {
                p.descendants().forEach { it.destroy() }
                p.destroy()
            }
        }

        @JvmStatic
        fun bandPng(widthPx: Int): String {
            val img = BufferedImage(600, 200, BufferedImage.TYPE_BYTE_GRAY)
            val g = img.createGraphics()
            g.color = Color(180, 180, 180)
            g.fillRect(0, 0, 600, 200)
            g.color = Color(40, 40, 40)
            g.fillRect(50, 97, 500, widthPx)
            g.dispose()
            val out = ByteArrayOutputStream()
            ImageIO.write(img, "png", out)
            return Base64.getEncoder().encodeToString(out.toByteArray())
        }
    }
}
