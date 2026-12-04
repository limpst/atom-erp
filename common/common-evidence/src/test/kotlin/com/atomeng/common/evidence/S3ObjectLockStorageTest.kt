package com.atomeng.common.evidence

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.io.ByteArrayInputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.util.Base64
import java.util.HexFormat
import java.util.Locale
import java.util.TreeMap
import java.util.concurrent.ConcurrentHashMap
import java.util.regex.Pattern
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatCode
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.mock.env.MockEnvironment

/**
 * 보안 검토 CMN-07 — S3 호환 Object Lock 어댑터를 프로세스 안 가짜 S3(com.sun.net.httpserver)로 검증한다.
 * 가짜 S3 는 서명(SigV4 헤더 · 쿼리)을 이 시험의 **독립 구현**으로 다시 계산하고, Content-MD5 · x-amz-content-sha256 ·
 * Object Lock 헤더 · 조건부 쓰기(If-None-Match)를 실제 S3/MinIO 처럼 검사한다. 자격 증명은 합성 값.
 */
class S3ObjectLockStorageTest {

    lateinit var s3: FakeS3
    lateinit var storage: S3ObjectLockStorage
    val clock: Clock = Clock.fixed(Instant.parse("2026-10-26T01:02:03Z"), ZoneOffset.UTC)

    @BeforeEach
    fun start() {
        s3 = FakeS3(AK, SK, java.util.Set.of("atom-field-original", "atom-drawings", "atom-reports"))
        storage = S3ObjectLockStorage(
            S3ObjectLockStorage.Config(s3.endpoint(), REGION, "atom-", Duration.ofDays(3650), Duration.ofSeconds(10)),
            AK, SK, Buckets.WORM, clock,
        )
    }

    @AfterEach
    fun stop() {
        s3.stop()
    }

    @Test
    @DisplayName("CMN-07: SigV4 서명이 AWS 문서 예시값과 같다(헤더 서명 GET · presigned URL)")
    fun sigV4KnownAnswers() {
        val c = SigV4.Credentials("AKIAIOSFODNN7EXAMPLE", "wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY")
        val u = URI.create("https://examplebucket.s3.amazonaws.com/test.txt")
        val h: Map<String, String> = TreeMap(
            java.util.Map.of(
                "host", "examplebucket.s3.amazonaws.com", "range", "bytes=0-9",
                "x-amz-content-sha256", SigV4.EMPTY_SHA256, "x-amz-date", "20130524T000000Z",
            ),
        )
        assertThat(SigV4.authorization("GET", u, h, SigV4.EMPTY_SHA256, "20130524T000000Z", "us-east-1", c))
            .endsWith("Signature=f0e8bdb87c964420e857bd35b5d6ed310bd44f0170aba48dd91039c6036bdb41")
            .contains("SignedHeaders=host;range;x-amz-content-sha256;x-amz-date")
        assertThat(SigV4.presignQuery("GET", u, 86400, "20130524T000000Z", "us-east-1", c))
            .endsWith("X-Amz-Signature=aeeed9bbccd4d02ee5c0109b86d86835f995330da4c265957d157751f604d404")
        assertThat(c.toString()).doesNotContain("wJalr")
    }

    @Test
    @DisplayName("CMN-07: WORM 버킷 PUT = COMPLIANCE 잠금 · 보존 기한 · If-None-Match · Content-MD5 · sha256 서명, GET/HEAD 왕복")
    fun wormPutCarriesLockAndIntegrityHeaders() {
        val pdf = bytes("%PDF-1.7 synthetic report")
        storage.put(Buckets.REPORTS, "rpt/2026/r-1.pdf", ByteArrayInputStream(pdf), "application/pdf")
        val put = s3.last("PUT")
        assertThat(put.path).isEqualTo("/atom-reports/rpt/2026/r-1.pdf")
        assertThat(put.header("x-amz-object-lock-mode")).isEqualTo("COMPLIANCE")
        assertThat(Instant.parse(put.header("x-amz-object-lock-retain-until-date")))
            .isEqualTo(clock.instant().plus(Duration.ofDays(3650)))
        assertThat(put.header("if-none-match")).isEqualTo("*")
        assertThat(put.header("content-md5")).isEqualTo(Base64.getEncoder().encodeToString(md5(pdf)))
        assertThat(put.header("x-amz-content-sha256")).isEqualTo(HashChain.sha256(ByteArrayInputStream(pdf)))
        assertThat(put.header("authorization")).contains("SignedHeaders=").contains("x-amz-object-lock-mode")
            .contains("content-md5")
        assertThat(s3.verified).isGreaterThanOrEqualTo(2) // HEAD + PUT 모두 서명 검증 통과

        storage.get(Buckets.REPORTS, "rpt/2026/r-1.pdf").use { input ->
            assertThat(input.readAllBytes()).isEqualTo(pdf)
        }
        assertThat(storage.exists(Buckets.REPORTS, "rpt/2026/r-1.pdf")).isTrue()
        assertThat(storage.size(Buckets.REPORTS, "rpt/2026/r-1.pdf")).isEqualTo(pdf.size.toLong())
        assertThat(storage.exists(Buckets.REPORTS, "rpt/2026/none.pdf")).isFalse()
        assertThatThrownBy { storage.get(Buckets.REPORTS, "rpt/2026/none.pdf") }
            .isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    @DisplayName("CMN-07: 잠긴 키 덮어쓰기 · 삭제 금지 — 덮어쓰기는 PUT 전 거부(경합 시 412 도 거부), WORM 삭제는 DELETE 를 보내지 않음")
    fun noOverwriteOrDeleteOfLockedKeys() {
        storage.put(Buckets.FIELD_ORIGINAL, "fld/a.jpg", ByteArrayInputStream(bytes("jpeg-1")), "image/jpeg")
        val puts = s3.count("PUT")
        assertThatThrownBy {
            storage.put(Buckets.FIELD_ORIGINAL, "fld/a.jpg", ByteArrayInputStream(bytes("jpeg-2")), "image/jpeg")
        }.isInstanceOf(ObjectLockedException::class.java)
        assertThat(s3.count("PUT")).isEqualTo(puts)
        s3.hideFromHead = true // HEAD 와 PUT 사이에 다른 프로세스가 같은 키를 쓴 경합
        assertThatThrownBy {
            storage.put(Buckets.FIELD_ORIGINAL, "fld/a.jpg", ByteArrayInputStream(bytes("jpeg-3")), "image/jpeg")
        }.isInstanceOf(ObjectLockedException::class.java)
        s3.hideFromHead = false
        assertThat(s3.obj("atom-field-original/fld/a.jpg")).isEqualTo(bytes("jpeg-1"))

        assertThatThrownBy { storage.delete(Buckets.FIELD_ORIGINAL, "fld/a.jpg") }
            .isInstanceOf(ObjectLockedException::class.java)
        assertThat(s3.count("DELETE")).isZero()
        assertThat(s3.obj("atom-field-original/fld/a.jpg")).isNotNull()

        // 비 WORM(temp-upload)은 덮어쓰기 · 삭제 가능, 잠금 헤더 없음
        storage.put(Buckets.TEMP_UPLOAD, "u/1", ByteArrayInputStream(bytes("t1")), null)
        storage.put(Buckets.TEMP_UPLOAD, "u/1", ByteArrayInputStream(bytes("t2")), null)
        assertThat(s3.last("PUT").header("x-amz-object-lock-mode")).isNull()
        storage.delete(Buckets.TEMP_UPLOAD, "u/1")
        assertThat(s3.count("DELETE")).isEqualTo(1)
        assertThat(s3.obj("atom-temp-upload/u/1")).isNull()
    }

    @Test
    @DisplayName("CMN-07: temp-upload → field-original 복사는 COMPLIANCE 잠금으로 쓰고, presign PUT 은 쿼리 서명이 유효(WORM 버킷 presign 거부)")
    fun copyAndPresign() {
        val p = storage.presignPut(Buckets.TEMP_UPLOAD, "u/photo-1", Duration.ofMinutes(15))
        assertThat(p.expiresAt).isEqualTo(clock.instant().plus(Duration.ofMinutes(15)))
        assertThat(p.url.query).contains("X-Amz-Signature=").doesNotContain(SK)
        // 가짜 S3 의 시각 검사는 고정 시계 기준 — 클라이언트가 서명 URL 로 직접 PUT
        val r = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()
            .send(
                HttpRequest.newBuilder(p.url).PUT(HttpRequest.BodyPublishers.ofByteArray(bytes("raw-photo"))).build(),
                HttpResponse.BodyHandlers.ofString(),
            )
        assertThat(r.statusCode()).`as`(r.body()).isEqualTo(200)
        assertThatThrownBy { storage.presignPut(Buckets.REPORTS, "x", Duration.ofMinutes(1)) }
            .isInstanceOf(IllegalArgumentException::class.java)

        storage.copy(Buckets.TEMP_UPLOAD, "u/photo-1", Buckets.FIELD_ORIGINAL, "fld/photo-1.jpg")
        assertThat(s3.last("PUT").header("x-amz-object-lock-mode")).isEqualTo("COMPLIANCE")
        assertThat(s3.obj("atom-field-original/fld/photo-1.jpg")).isEqualTo(bytes("raw-photo"))
    }

    @Test
    @DisplayName("CMN-07: 서명 불일치(잘못된 비밀) · ETag 무결성 불일치 · 위험한 키는 실패")
    fun failures() {
        val wrong = S3ObjectLockStorage(
            S3ObjectLockStorage.Config(s3.endpoint(), REGION, "atom-", null, null),
            AK, "not-the-secret", Buckets.WORM, clock,
        )
        assertThatThrownBy { wrong.put(Buckets.TEMP_UPLOAD, "u/x", ByteArrayInputStream(bytes("x")), null) }
            .isInstanceOf(IllegalStateException::class.java).hasMessageContaining("403")
        s3.corruptEtag = true
        assertThatThrownBy { storage.put(Buckets.TEMP_UPLOAD, "u/y", ByteArrayInputStream(bytes("y")), null) }
            .hasMessageContaining("무결성")
        assertThatThrownBy { storage.exists(Buckets.TEMP_UPLOAD, "../etc/passwd") }
            .isInstanceOf(IllegalArgumentException::class.java)
        assertThatThrownBy { storage.exists(".", "a") }.isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    @DisplayName("CMN-07: 선택 · 운영 가드 — prod 는 store=s3 만(로컬은 allow-local-in-prod 명시 재정의), 자격 증명은 환경변수에서만")
    fun selectionAndProdGuard() {
        val prod = MockEnvironment()
        prod.setActiveProfiles("prod")
        assertThatThrownBy { EvidenceAutoConfiguration.requireObjectLockStoreInProd(prod, "local") }
            .hasMessageContaining("CMN-07")
        assertThatCode { EvidenceAutoConfiguration.requireObjectLockStoreInProd(prod, "s3") }.doesNotThrowAnyException()
        val ack = MockEnvironment()
        ack.setActiveProfiles("production")
        ack.setProperty("atom.evidence.allow-local-in-prod", "true")
        assertThatCode { EvidenceAutoConfiguration.requireObjectLockStoreInProd(ack, "local") }.doesNotThrowAnyException()
        assertThatCode { EvidenceAutoConfiguration.requireObjectLockStoreInProd(MockEnvironment(), "local") }
            .doesNotThrowAnyException()

        val cfg = MockEnvironment()
        cfg.setProperty("atom.evidence.s3.endpoint", s3.endpoint().toString())
        val osEnv: Map<String, String> = java.util.Map.of(
            EvidenceAutoConfiguration.ACCESS_KEY_ENV, AK,
            EvidenceAutoConfiguration.SECRET_KEY_ENV, SK,
        )
        val fromEnv = EvidenceAutoConfiguration.s3(cfg, osEnv, clock)
        fromEnv.put(Buckets.DRAWINGS, "d/1.dxf", ByteArrayInputStream(bytes("0\nSECTION")), null)
        assertThat(s3.obj("drawings/d/1.dxf")).isNotNull() // 접두어 없음 = 논리 버킷 이름 그대로
        assertThatThrownBy { EvidenceAutoConfiguration.s3(cfg, java.util.Map.of(), clock) }.hasMessageContaining("CMN-07")
        cfg.setProperty("atom.evidence.s3.secret-key", "from-config-file")
        assertThatThrownBy { EvidenceAutoConfiguration.s3(cfg, osEnv, clock) }.hasMessageContaining("환경변수")
        assertThatThrownBy { EvidenceAutoConfiguration.s3(MockEnvironment(), osEnv, clock) }
            .hasMessageContaining("endpoint")
    }

    // ================================================================== 가짜 S3 (독립 SigV4 검증)

    class FakeS3(private val ak: String, private val sk: String, private val lockedBuckets: Set<String>) {
        @JvmRecord
        data class Req(val method: String, val path: String, val headers: Map<String, String>) {
            fun header(n: String): String? = headers[n.lowercase(Locale.ROOT)]
        }

        private val server: HttpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        private val objects: MutableMap<String, ByteArray> = ConcurrentHashMap()
        val requests: MutableList<Req> = ArrayList()

        @Volatile
        var verified = 0

        @Volatile
        var hideFromHead = false

        @Volatile
        var corruptEtag = false

        init {
            server.createContext("/") { ex -> handle(ex) }
            server.start()
        }

        fun endpoint(): URI = URI.create("http://127.0.0.1:" + server.address.port)

        fun stop() {
            server.stop(0)
        }

        fun obj(bucketKey: String): ByteArray? = objects[bucketKey]

        @Synchronized
        fun last(method: String): Req {
            for (i in requests.indices.reversed()) {
                if (requests[i].method == method) {
                    return requests[i]
                }
            }
            throw AssertionError("요청 없음: $method")
        }

        @Synchronized
        fun count(method: String): Int = requests.count { r -> r.method == method }

        @Throws(IOException::class)
        private fun handle(ex: HttpExchange) {
            ex.use {
                val body = ex.requestBody.readAllBytes()
                val h: MutableMap<String, String> = TreeMap()
                ex.requestHeaders.forEach { (k, v) -> h[k.lowercase(Locale.ROOT)] = v[0] }
                val method = ex.requestMethod
                val path = ex.requestURI.rawPath
                val rawQuery: String? = ex.requestURI.rawQuery
                synchronized(this) {
                    requests.add(Req(method, path, h))
                }
                val authError = if (rawQuery != null && rawQuery.contains("X-Amz-Signature=")) {
                    verifyPresigned(method, path, rawQuery, h)
                } else {
                    verifyHeaderAuth(method, path, h, body)
                }
                if (authError != null) {
                    reply(ex, 403, authError)
                    return
                }
                verified++
                val key = path.substring(1) // bucket/key
                val bucket = key.substring(0, key.indexOf('/'))
                when (method) {
                    "PUT" -> {
                        if (h.containsKey("content-md5") &&
                            h["content-md5"] != Base64.getEncoder().encodeToString(md5(body))
                        ) {
                            reply(ex, 400, "BadDigest")
                            return
                        }
                        if (lockedBuckets.contains(bucket)) {
                            if ("COMPLIANCE" != h["x-amz-object-lock-mode"] ||
                                !h.containsKey("x-amz-object-lock-retain-until-date")
                            ) {
                                reply(ex, 400, "MissingObjectLockHeaders")
                                return
                            }
                            if (objects.containsKey(key)) {
                                reply(ex, if ("*" == h["if-none-match"]) 412 else 409, "PreconditionFailed")
                                return
                            }
                        }
                        objects[key] = body
                        val etag = if (corruptEtag) "0".repeat(32) else HexFormat.of().formatHex(md5(body))
                        ex.responseHeaders.set("ETag", "\"" + etag + "\"")
                        ex.sendResponseHeaders(200, -1)
                    }
                    "GET" -> {
                        val o = objects[key]
                        if (o == null) {
                            reply(ex, 404, "NoSuchKey")
                            return
                        }
                        ex.sendResponseHeaders(200, o.size.toLong())
                        ex.responseBody.write(o)
                    }
                    "HEAD" -> {
                        val o = if (hideFromHead) null else objects[key]
                        if (o == null) {
                            ex.sendResponseHeaders(404, -1)
                            return
                        }
                        ex.responseHeaders.set("Content-Length", o.size.toString())
                        ex.sendResponseHeaders(200, -1)
                    }
                    "DELETE" -> {
                        if (lockedBuckets.contains(bucket) && objects.containsKey(key)) {
                            reply(ex, 403, "AccessDenied: object is WORM protected")
                            return
                        }
                        objects.remove(key)
                        ex.sendResponseHeaders(204, -1)
                    }
                    else -> reply(ex, 405, "MethodNotAllowed")
                }
            }
        }

        private fun verifyHeaderAuth(method: String, path: String, h: Map<String, String>, body: ByteArray): String? {
            val auth = h["authorization"]
            if (auth == null || !auth.startsWith("AWS4-HMAC-SHA256 ")) {
                return "MissingAuth"
            }
            val parts: MutableMap<String, String> = TreeMap()
            for (p in jsplit(auth.substring("AWS4-HMAC-SHA256 ".length), ",\\s*")) {
                parts[p.substring(0, p.indexOf('='))] = p.substring(p.indexOf('=') + 1)
            }
            val cred = jsplit(parts["Credential"]!!, "/")
            if (cred[0] != ak || cred[2] != REGION || cred[3] != "s3") {
                return "InvalidAccessKeyId"
            }
            val payloadHash = h["x-amz-content-sha256"]
            if (hex(sha256(body)) != payloadHash) {
                return "XAmzContentSHA256Mismatch"
            }
            val amzDate = h["x-amz-date"]!!
            val signedHeaders = parts["SignedHeaders"]!!
            for (must in listOf("host", "x-amz-date", "x-amz-content-sha256")) {
                if (!jsplit(signedHeaders, ";").contains(must)) {
                    return "UnsignedRequiredHeader:$must"
                }
            }
            val canonical = method + "\n" + path + "\n\n" +
                jsplit(signedHeaders, ";").joinToString("") { n -> n + ":" + h.getOrDefault(n, "").trim() + "\n" } +
                "\n" + signedHeaders + "\n" + payloadHash
            val expect = sign(canonical, amzDate, cred[1])
            return if (expect == parts["Signature"]) null else "SignatureDoesNotMatch"
        }

        private fun verifyPresigned(method: String, path: String, rawQuery: String, h: Map<String, String>): String? {
            val q: MutableMap<String, String> = TreeMap()
            for (p in jsplit(rawQuery, "&")) {
                q[p.substring(0, p.indexOf('='))] = p.substring(p.indexOf('=') + 1)
            }
            val sig = q.remove("X-Amz-Signature")
            val amzDate = q["X-Amz-Date"]!!
            val date = amzDate.substring(0, 8)
            if (q["X-Amz-Credential"] != ak + "%2F" + date + "%2F" + REGION + "%2Fs3%2Faws4_request") {
                return "InvalidCredential"
            }
            val canonical = method + "\n" + path + "\n" +
                q.entries.joinToString("&") { e -> e.key + "=" + e.value } +
                "\nhost:" + h["host"] + "\n\nhost\nUNSIGNED-PAYLOAD"
            return if (sign(canonical, amzDate, date) == sig) null else "SignatureDoesNotMatch"
        }

        private fun sign(canonical: String, amzDate: String, date: String): String {
            val scope = "$date/$REGION/s3/aws4_request"
            val toSign = "AWS4-HMAC-SHA256\n" + amzDate + "\n" + scope + "\n" +
                hex(sha256(canonical.toByteArray(StandardCharsets.UTF_8)))
            var k = mac(("AWS4$sk").toByteArray(StandardCharsets.UTF_8), date)
            k = mac(k, REGION)
            k = mac(k, "s3")
            k = mac(k, "aws4_request")
            return hex(mac(k, toSign))
        }

        private companion object {
            @Throws(IOException::class)
            fun reply(ex: HttpExchange, status: Int, msg: String) {
                val b = msg.toByteArray(StandardCharsets.UTF_8)
                if ("HEAD" == ex.requestMethod) {
                    ex.sendResponseHeaders(status, -1)
                    return
                }
                ex.sendResponseHeaders(status, b.size.toLong())
                ex.responseBody.write(b)
            }

            /** Java String.split 과 같은 규칙(정규식 · 끝 빈 조각 버림) */
            fun jsplit(s: String, regex: String): List<String> = Pattern.compile(regex).split(s).toList()

            fun mac(key: ByteArray, data: String): ByteArray {
                try {
                    val m = Mac.getInstance("HmacSHA256")
                    m.init(SecretKeySpec(key, "HmacSHA256"))
                    return m.doFinal(data.toByteArray(StandardCharsets.UTF_8))
                } catch (e: Exception) {
                    throw IllegalStateException(e)
                }
            }

            fun sha256(b: ByteArray): ByteArray {
                try {
                    return MessageDigest.getInstance("SHA-256").digest(b)
                } catch (e: Exception) {
                    throw IllegalStateException(e)
                }
            }

            fun hex(b: ByteArray): String = HexFormat.of().formatHex(b)
        }
    }

    companion object {
        const val AK = "SYNTHETIC-TEST-AK-0001"
        const val SK = "synthetic/secret/key/for/fake/s3/0000000"
        const val REGION = "us-east-1"

        fun bytes(s: String): ByteArray = s.toByteArray(StandardCharsets.UTF_8)

        fun md5(b: ByteArray): ByteArray {
            try {
                return MessageDigest.getInstance("MD5").digest(b)
            } catch (e: Exception) {
                throw IllegalStateException(e)
            }
        }
    }
}
