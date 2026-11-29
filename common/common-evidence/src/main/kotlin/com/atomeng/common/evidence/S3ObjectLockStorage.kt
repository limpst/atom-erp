package com.atomeng.common.evidence

import java.io.IOException
import java.io.InputStream
import java.io.UncheckedIOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Clock
import java.time.Duration
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Base64
import java.util.HexFormat
import java.util.LinkedHashMap
import java.util.Locale
import java.util.Objects
import java.util.regex.Pattern

/**
 * S3 호환(MinIO · AWS S3) Object Lock 저장소 — 보안 검토 CMN-07 의 실제 WORM 저장소. JDK HttpClient + SigV4 서명만 쓴다(SDK 없음).
 *
 * - **WORM 버킷**([Buckets.WORM]) PUT: `x-amz-object-lock-mode: COMPLIANCE` +
 *   `x-amz-object-lock-retain-until-date`(지금 + 보존 기간) + `If-None-Match: *`(기존 키 덮어쓰기 금지 —
 *   Object Lock 버킷은 버전 관리라 덮어쓰면 새 버전이 생기므로 조건부 쓰기로 막는다). 먼저 HEAD 로 있으면 즉시
 *   [ObjectLockedException], 서버가 412 를 주어도 같은 예외
 * - 무결성: 모든 PUT 에 `Content-MD5`(서버가 검증) + 서명된 `x-amz-content-sha256`(서버가 본문 해시 검증),
 *   응답 ETag(단일 PUT = MD5)가 다르면 실패
 * - 삭제: WORM 버킷 키는 DELETE 요청을 보내지 않고 [ObjectLockedException](COMPLIANCE 는 서버도 거부)
 * - 자격 증명은 환경변수에서만(ATOM_EVIDENCE_S3_ACCESS_KEY · ATOM_EVIDENCE_S3_SECRET_KEY, EvidenceAutoConfiguration)
 * - 경로 방식 URL(`endpoint/bucket/key`) — 버킷 이름 = `bucketPrefix + 논리 버킷`
 *
 * 버킷은 Object Lock 을 켠 상태로 미리 만들어 두어야 한다(운영 절차, deploy/prod/erp.env.example).
 */
open class S3ObjectLockStorage(
    private val cfg: Config,
    accessKey: String?,
    secretKey: String?,
    wormBuckets: Set<String>,
    private val clock: Clock,
) : ObjectStorage {

    /**
     * 설정 값. Java record 의 compact constructor 처럼 생성자에서 기본값을 채운다(null · 빈 region → us-east-1 등).
     * Kotlin 전환: @JvmRecord data class 는 생성자 인자를 바꿔 저장할 수 없어 같은 접근자(endpoint() …)·equals·toString
     * 을 가진 일반 클래스로 옮겼다.
     *
     * @param endpoint     S3 엔드포인트(예: https://minio.internal:9000)
     * @param region       서명 영역(MinIO 기본 us-east-1)
     * @param bucketPrefix 실제 버킷 이름 접두어(예: "atom-prod-"), 없으면 ""
     * @param retention    COMPLIANCE 보존 기간(예: 10년)
     */
    class Config(endpoint: URI?, region: String?, bucketPrefix: String?, retention: Duration?, timeout: Duration?) {
        private val endpoint: URI
        private val region: String
        private val bucketPrefix: String
        private val retention: Duration
        private val timeout: Duration

        init {
            if (endpoint == null || endpoint.host == null ||
                !("https" == endpoint.scheme || "http" == endpoint.scheme)
            ) {
                throw IllegalStateException("atom.evidence.s3.endpoint 는 http(s)://host[:port] 여야 합니다: $endpoint")
            }
            this.endpoint = endpoint
            this.region = if (region == null || region.isBlank()) "us-east-1" else region
            this.bucketPrefix = bucketPrefix ?: ""
            this.retention = retention ?: Duration.ofDays(3650)
            this.timeout = timeout ?: Duration.ofSeconds(60)
            if (this.retention.isNegative || this.retention.isZero) {
                throw IllegalStateException("atom.evidence.s3.retention 은 양수여야 합니다")
            }
        }

        fun endpoint(): URI = endpoint
        fun region(): String = region
        fun bucketPrefix(): String = bucketPrefix
        fun retention(): Duration = retention
        fun timeout(): Duration = timeout

        override fun equals(other: Any?): Boolean =
            other is Config && endpoint == other.endpoint && region == other.region &&
                bucketPrefix == other.bucketPrefix && retention == other.retention && timeout == other.timeout

        override fun hashCode(): Int = Objects.hash(endpoint, region, bucketPrefix, retention, timeout)

        override fun toString(): String =
            "Config[endpoint=$endpoint, region=$region, bucketPrefix=$bucketPrefix, retention=$retention, timeout=$timeout]"
    }

    private val creds = SigV4.Credentials(accessKey, secretKey)
    private val wormBuckets: Set<String> = java.util.Set.copyOf(wormBuckets)
    private val http: HttpClient = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
        .followRedirects(HttpClient.Redirect.NEVER).connectTimeout(Duration.ofSeconds(10)).build()

    // ------------------------------------------------------------------ ObjectStorage

    override fun presignPut(bucket: String, key: String, ttl: Duration): ObjectStorage.PresignedUpload {
        if (wormBuckets.contains(bucket)) {
            // WORM 버킷에는 클라이언트가 직접 올리지 않는다(잠금 헤더 · 해시 검사는 서버 경유 put/copy 로만)
            throw IllegalArgumentException("WORM 버킷에는 서명 URL 을 발급하지 않습니다: $bucket")
        }
        val secs = maxOf(1L, minOf(ttl.toSeconds(), 7L * 24 * 3600))
        val now = clock.instant()
        val base = uri(bucket, key)
        val q = SigV4.presignQuery("PUT", base, secs, SigV4.amzDate(now), cfg.region(), creds)
        return ObjectStorage.PresignedUpload(URI.create("$base?$q"), now.plusSeconds(secs))
    }

    override fun put(bucket: String, key: String, content: InputStream, contentType: String?) {
        val body: ByteArray
        try {
            body = content.readNBytes(minOf((Int.MAX_VALUE - 8).toLong(), MAX_PUT_BYTES + 1).toInt())
        } catch (e: IOException) {
            throw UncheckedIOException(e)
        }
        if (body.size > MAX_PUT_BYTES) {
            throw IllegalArgumentException("서버 경유 PUT 상한($MAX_PUT_BYTES 바이트) 초과: $bucket/$key")
        }
        val worm = wormBuckets.contains(bucket)
        if (worm && exists(bucket, key)) {
            throw ObjectLockedException(bucket, key)
        }
        val md5 = SigV4.digest("MD5", body)
        val h = LinkedHashMap<String, String>()
        h["Content-MD5"] = Base64.getEncoder().encodeToString(md5)
        h["Content-Type"] = if (contentType == null || contentType.isBlank()) "application/octet-stream" else contentType
        if (worm) {
            h["If-None-Match"] = "*"
            h["x-amz-object-lock-mode"] = "COMPLIANCE"
            h["x-amz-object-lock-retain-until-date"] =
                RETAIN.format(clock.instant().plus(cfg.retention()).truncatedTo(ChronoUnit.SECONDS))
        }
        val r = send("PUT", bucket, key, body, h)
        if (worm && (r.statusCode() == 412 || r.statusCode() == 409)) {
            throw ObjectLockedException(bucket, key)
        }
        requireOk(r, "PUT", bucket, key)
        val etag: String? = r.headers().firstValue("ETag").map { v -> v.replace("\"", "").lowercase(Locale.ROOT) }
            .orElse(null)
        if (etag != null && ETAG_MD5.matches(etag) && etag != HexFormat.of().formatHex(md5)) {
            throw IllegalStateException("S3 PUT 무결성 불일치(ETag ≠ MD5): $bucket/$key")
        }
    }

    override fun get(bucket: String, key: String): InputStream {
        val r = exchange("GET", bucket, key, null, mapOf(), HttpResponse.BodyHandlers.ofInputStream())
        if (r.statusCode() == 200) {
            return r.body()
        }
        try {
            r.body().close()
        } catch (ignored: IOException) {
            // 오류 응답 본문은 버린다
        }
        if (r.statusCode() == 404) {
            throw IllegalArgumentException("object not found: $bucket/$key")
        }
        throw IllegalStateException("S3 GET 실패 " + r.statusCode() + ": " + bucket + "/" + key)
    }

    override fun exists(bucket: String, key: String): Boolean {
        val r = send("HEAD", bucket, key, null, mapOf())
        if (r.statusCode() == 404) {
            return false
        }
        requireOk(r, "HEAD", bucket, key)
        return true
    }

    override fun size(bucket: String, key: String): Long {
        val r = send("HEAD", bucket, key, null, mapOf())
        if (r.statusCode() == 404) {
            throw IllegalArgumentException("object not found: $bucket/$key")
        }
        requireOk(r, "HEAD", bucket, key)
        return r.headers().firstValueAsLong("Content-Length").orElseThrow()
    }

    /** 서버측 복사 대신 GET → 잠금 · 해시 헤더를 붙인 PUT(대상이 WORM 이면 COMPLIANCE 잠금 · 덮어쓰기 금지 동일 적용) */
    override fun copy(srcBucket: String, srcKey: String, dstBucket: String, dstKey: String) {
        try {
            get(srcBucket, srcKey).use { input -> put(dstBucket, dstKey, input, null) }
        } catch (e: IOException) {
            throw UncheckedIOException(e)
        }
    }

    override fun delete(bucket: String, key: String) {
        if (wormBuckets.contains(bucket)) {
            if (exists(bucket, key)) {
                throw ObjectLockedException(bucket, key) // DELETE 요청 자체를 보내지 않는다
            }
            return
        }
        val r = send("DELETE", bucket, key, null, mapOf())
        if (r.statusCode() != 404) {
            requireOk(r, "DELETE", bucket, key)
        }
    }

    // ------------------------------------------------------------------ HTTP

    internal fun uri(bucket: String, key: String?): URI {
        if (!SAFE_BUCKET.matcher(cfg.bucketPrefix() + bucket).matches() || bucket.contains("..")) {
            throw IllegalArgumentException("unsafe bucket: $bucket")
        }
        if (key == null || !SAFE_KEY.matcher(key).matches() || key.contains("..") || key.startsWith("/")) {
            throw IllegalArgumentException("unsafe key: $key")
        }
        val base = cfg.endpoint().toString().replace(TRAILING_SLASHES, "")
        return URI.create(base + "/" + cfg.bucketPrefix() + bucket + "/" + key)
    }

    private fun send(method: String, bucket: String, key: String, body: ByteArray?, extra: Map<String, String>): HttpResponse<ByteArray> =
        exchange(method, bucket, key, body, extra, HttpResponse.BodyHandlers.ofByteArray())

    private fun <T> exchange(
        method: String, bucket: String, key: String, body: ByteArray?, extra: Map<String, String>,
        handler: HttpResponse.BodyHandler<T>,
    ): HttpResponse<T> {
        val u = uri(bucket, key)
        val payload = body ?: ByteArray(0)
        val payloadHash = if (body == null) SigV4.EMPTY_SHA256 else SigV4.sha256Hex(payload)
        val amzDate = SigV4.amzDate(clock.instant())
        val signed = LinkedHashMap(extra)
        signed["host"] = SigV4.host(u)
        signed["x-amz-date"] = amzDate
        signed["x-amz-content-sha256"] = payloadHash
        val auth = SigV4.authorization(method, u, signed, payloadHash, amzDate, cfg.region(), creds)
        val b = HttpRequest.newBuilder(u).timeout(cfg.timeout())
            .method(
                method,
                if (body == null) HttpRequest.BodyPublishers.noBody() else HttpRequest.BodyPublishers.ofByteArray(payload),
            )
        signed.forEach { (k, v) ->
            if ("host" != k) {
                b.header(k, v)
            }
        }
        b.header("Authorization", auth)
        try {
            return http.send(b.build(), handler)
        } catch (e: IOException) {
            throw UncheckedIOException("S3 $method 실패: $bucket/$key", e)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            throw IllegalStateException("S3 $method 중단: $bucket/$key", e)
        }
    }

    companion object {
        private val SAFE_KEY: Pattern = Pattern.compile("^[A-Za-z0-9._\\-/]+$")
        private val SAFE_BUCKET: Pattern = Pattern.compile("^[a-z0-9][a-z0-9.\\-]{1,61}[a-z0-9]$")
        private val RETAIN: DateTimeFormatter = DateTimeFormatter.ISO_INSTANT
        private val ETAG_MD5 = Regex("[0-9a-f]{32}")
        private val TRAILING_SLASHES = Regex("/+$")

        /** 서버 경유 PUT 한 건 상한(첨부 상한 50MB + 여유) — 메모리 적재 방지 */
        internal const val MAX_PUT_BYTES: Long = 256L * 1024 * 1024

        private fun requireOk(r: HttpResponse<*>, method: String, bucket: String, key: String) {
            if (r.statusCode() / 100 != 2) {
                throw IllegalStateException("S3 " + method + " 실패 " + r.statusCode() + ": " + bucket + "/" + key)
            }
        }
    }
}
