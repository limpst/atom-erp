package com.atomeng.erp.aip.adapter.out.worker

import com.atomeng.common.core.text.isBlankJava
import com.atomeng.common.core.text.trimJava
import com.atomeng.erp.aip.api.AipJobApi.AipTimeoutException
import com.atomeng.erp.aip.api.AipJobApi.AipUnavailableException
import com.atomeng.erp.aip.application.port.AipWorkerPort
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import java.io.IOException
import java.net.ConnectException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.net.http.HttpTimeoutException
import java.nio.charset.StandardCharsets
import java.time.Clock
import java.time.Duration
import java.util.Locale

/**
 * 워커 HTTP 클라이언트 — JDK HttpClient(요청마다 타임아웃, 리다이렉트 안 따라감). 보안 검토 AIP-06: 워커 주소는 루프백이
 * 기본이고 그 밖은 atom.aip.worker.allowed-hosts 에 정확히 적은 호스트만(사설망 대역 전체 허용 안 함, BR-AIP-011),
 * 모든 요청에 HMAC 공유 비밀 서명([WorkerRequestSigner]). mTLS · Resilience4j 서킷브레이커는 운영 전환 Step 15.
 *
 * @param sharedSecret 32바이트 이상 공유 비밀(워커 ATOM_AIP_WORKER_SECRET 과 같은 값)
 * @param allowedHosts 루프백 밖에서 허용할 워커 호스트(정확히 일치, 기본 비어 있음)
 */
open class HttpAipWorkerClient(
    baseUrl: String, connectTimeout: Duration, private val mapper: ObjectMapper, sharedSecret: ByteArray?,
    allowedHosts: Collection<String?>?, clock: Clock,
) : AipWorkerPort {

    private val base: URI = URI.create(if (baseUrl.endsWith("/")) baseUrl.substring(0, baseUrl.length - 1) else baseUrl)
    private val signer: WorkerRequestSigner
    private val http: HttpClient

    init {
        requireAllowed(base, allowedHosts)
        this.signer = WorkerRequestSigner(sharedSecret, clock)
        this.http = HttpClient.newBuilder().connectTimeout(connectTimeout).version(HttpClient.Version.HTTP_1_1)
            .followRedirects(HttpClient.Redirect.NEVER).build()
    }

    override fun enabled(): Boolean = true

    override fun post(path: String, body: JsonNode?, timeout: Duration): AipWorkerPort.Response {
        val t0 = System.nanoTime()
        val req: HttpRequest
        try {
            val target = base.resolve(base.path + path)
            val payload = mapper.writeValueAsString(body).toByteArray(StandardCharsets.UTF_8)
            val b = HttpRequest.newBuilder(target).timeout(timeout)
                .header("Content-Type", "application/json").header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofByteArray(payload))
            signer.sign("POST", target.rawPath, payload).forEach { (k, v) -> b.header(k, v) }
            req = b.build()
        } catch (e: IOException) {
            throw IllegalArgumentException("요청 직렬화 실패", e)
        }
        val resp: HttpResponse<String>
        try {
            resp = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
        } catch (e: HttpTimeoutException) {
            throw AipTimeoutException("AIP 워커 응답 시간 초과($timeout): $path", e)
        } catch (e: ConnectException) {
            throw AipUnavailableException("AIP 워커 연결 실패: $base", e)
        } catch (e: IOException) {
            throw AipUnavailableException("AIP 워커 통신 오류: " + e.message, e)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            throw AipUnavailableException("AIP 워커 호출 중단", e)
        }
        val ms = (System.nanoTime() - t0) / 1_000_000
        val parsed: JsonNode
        try {
            val text: String? = resp.body()
            parsed = if (text == null || text.isBlankJava()) mapper.nullNode() else mapper.readTree(text)
        } catch (e: IOException) {
            throw AipUnavailableException("AIP 워커 응답이 JSON 이 아님(HTTP " + resp.statusCode() + ")", e)
        }
        if (resp.statusCode() / 100 != 2) {
            val code = parsed.path("code").asText("HTTP-" + resp.statusCode())
            throw AipUnavailableException("AIP 워커 오류 " + resp.statusCode() + " " + code + ": " +
                parsed.path("detail").asText(parsed.toString()), null)
        }
        return AipWorkerPort.Response(resp.statusCode(), parsed, ms)
    }

    companion object {
        @JvmStatic
        internal fun requireAllowed(u: URI, allowedHosts: Collection<String?>?) {
            val scheme = if (u.scheme == null) "" else u.scheme.lowercase(Locale.ROOT)
            val h = if (u.host == null) "" else u.host.lowercase(Locale.ROOT)
            val loopback = h == "localhost" || h.matches(Regex("^127\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}$")) ||
                h == "[::1]" || h == "::1"
            val listed = allowedHosts != null && allowedHosts.stream()
                .anyMatch { a -> a != null && a.trimJava().lowercase(Locale.ROOT) == h }
            if (!(scheme == "http" || scheme == "https") || u.rawUserInfo != null || u.rawQuery != null ||
                h.isEmpty() || !(loopback || listed)
            ) {
                throw IllegalArgumentException("AIP 워커는 루프백 또는 atom.aip.worker.allowed-hosts 에 적은 주소만 허용" +
                    "(BR-AIP-011 · AIP-06): " + u)
            }
        }
    }
}
