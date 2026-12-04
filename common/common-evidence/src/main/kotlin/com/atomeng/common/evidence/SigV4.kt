package com.atomeng.common.evidence

import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.NoSuchAlgorithmException
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.HexFormat
import java.util.Locale
import java.util.SortedMap
import java.util.TreeMap
import java.util.regex.Pattern
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * AWS Signature Version 4 (S3) — JDK 만으로 구현(SDK 없음). 헤더 서명([authorization])과 쿼리 서명(presign,
 * [presignQuery])을 지원한다. 보안 검토 CMN-07 Object Lock 어댑터([S3ObjectLockStorage])용.
 * AWS 문서의 예시 서명값으로 검증한다(S3ObjectLockStorageTest).
 */
internal object SigV4 {

    const val ALGORITHM = "AWS4-HMAC-SHA256"
    const val UNSIGNED_PAYLOAD = "UNSIGNED-PAYLOAD"
    const val EMPTY_SHA256 = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"
    val AMZ_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC)

    /** Java String.split 과 같은 규칙(끝 빈 조각 버림) */
    private val AMP: Pattern = Pattern.compile("&")

    @JvmRecord
    data class Credentials(val accessKey: String?, val secretKey: String?) {
        init {
            if (accessKey == null || accessKey.isBlank() || secretKey == null || secretKey.isBlank()) {
                throw IllegalStateException("S3 자격 증명(access key · secret key)이 없습니다")
            }
        }

        override fun toString(): String = "Credentials[accessKey=$accessKey, secretKey=***]"
    }

    fun amzDate(t: Instant): String = AMZ_DATE.format(t)

    /** Host 헤더 값(기본 포트면 포트 생략) */
    fun host(uri: URI): String {
        val port = uri.port
        val dflt = port == -1 || ("http" == uri.scheme && port == 80) || ("https" == uri.scheme && port == 443)
        return if (dflt) uri.host else uri.host + ":" + port
    }

    /**
     * 헤더 서명 Authorization 값. headers 에는 서명할 헤더 전부(host · x-amz-date · x-amz-content-sha256 포함)를 넣는다.
     */
    fun authorization(
        method: String, uri: URI, headers: Map<String, String>, payloadHash: String, amzDate: String,
        region: String, c: Credentials,
    ): String {
        val h = lower(headers)
        val signed = java.lang.String.join(";", h.keys)
        val canonical = method + "\n" + canonicalUri(uri) + "\n" + canonicalQuery(uri.rawQuery) + "\n" +
            h.entries.joinToString("") { e -> e.key + ":" + e.value.trim() + "\n" } +
            "\n" + signed + "\n" + payloadHash
        val scope = scope(amzDate, region)
        val signature = signature(canonical, amzDate, scope, region, c.secretKey!!)
        return ALGORITHM + " Credential=" + c.accessKey + "/" + scope + ", SignedHeaders=" + signed +
            ", Signature=" + signature
    }

    /** 쿼리 서명(presigned URL) — 서명 헤더는 host 만, 본문 해시는 UNSIGNED-PAYLOAD */
    fun presignQuery(method: String, uri: URI, expiresSeconds: Long, amzDate: String, region: String, c: Credentials): String {
        val scope = scope(amzDate, region)
        val q: SortedMap<String, String> = TreeMap()
        q["X-Amz-Algorithm"] = ALGORITHM
        q["X-Amz-Credential"] = c.accessKey + "/" + scope
        q["X-Amz-Date"] = amzDate
        q["X-Amz-Expires"] = expiresSeconds.toString()
        q["X-Amz-SignedHeaders"] = "host"
        val query = q.entries.joinToString("&") { e -> enc(e.key) + "=" + enc(e.value) }
        val canonical = method + "\n" + canonicalUri(uri) + "\n" + query + "\n" + "host:" + host(uri) + "\n\n" +
            "host\n" + UNSIGNED_PAYLOAD
        return query + "&X-Amz-Signature=" + signature(canonical, amzDate, scope, region, c.secretKey!!)
    }

    fun scope(amzDate: String, region: String): String = amzDate.substring(0, 8) + "/" + region + "/s3/aws4_request"

    fun signature(canonicalRequest: String, amzDate: String, scope: String, region: String, secret: String): String {
        val toSign = ALGORITHM + "\n" + amzDate + "\n" + scope + "\n" +
            sha256Hex(canonicalRequest.toByteArray(StandardCharsets.UTF_8))
        var k = hmac(("AWS4$secret").toByteArray(StandardCharsets.UTF_8), amzDate.substring(0, 8))
        k = hmac(k, region)
        k = hmac(k, "s3")
        k = hmac(k, "aws4_request")
        return HexFormat.of().formatHex(hmac(k, toSign))
    }

    /** S3 경로: 각 세그먼트를 RFC 3986 로 인코딩(슬래시 유지). 키는 이미 SAFE_KEY 문자만이라 대부분 그대로 */
    fun canonicalUri(uri: URI): String {
        val raw: String? = uri.rawPath
        return if (raw.isNullOrEmpty()) "/" else raw
    }

    fun canonicalQuery(rawQuery: String?): String {
        if (rawQuery.isNullOrEmpty()) {
            return ""
        }
        val q: SortedMap<String, String> = TreeMap()
        for (part in AMP.split(rawQuery)) {
            val i = part.indexOf('=')
            q[if (i < 0) part else part.substring(0, i)] = if (i < 0) "" else part.substring(i + 1)
        }
        return q.entries.joinToString("&") { e -> e.key + "=" + e.value }
    }

    /** RFC 3986 인코딩(SigV4 규칙: 공백 %20, ~ 그대로) */
    fun enc(s: String): String =
        URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20").replace("*", "%2A").replace("%7E", "~")

    fun lower(headers: Map<String, String>): SortedMap<String, String> {
        val h: SortedMap<String, String> = TreeMap()
        headers.forEach { (k, v) -> h[k.lowercase(Locale.ROOT)] = v }
        return h
    }

    fun sha256Hex(data: ByteArray): String = HexFormat.of().formatHex(digest("SHA-256", data))

    fun digest(alg: String, data: ByteArray): ByteArray {
        try {
            return MessageDigest.getInstance(alg).digest(data)
        } catch (e: NoSuchAlgorithmException) {
            throw IllegalStateException(e)
        }
    }

    fun hmac(key: ByteArray, data: String): ByteArray {
        try {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(key, "HmacSHA256"))
            return mac.doFinal(data.toByteArray(StandardCharsets.UTF_8))
        } catch (e: Exception) {
            throw IllegalStateException(e)
        }
    }
}
