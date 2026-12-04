package com.atomeng.erp.aip.adapter.out.worker

import java.nio.charset.StandardCharsets
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Clock
import java.util.HexFormat
import java.util.Locale
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * ERP → AIP 워커 요청 서명 (보안 검토 AIP-06). 워커(services/aip-worker atomeng_aip/auth.py)가 같은 규칙으로 검증한다.
 * <pre>
 * X-Atom-Timestamp: 유닉스 초
 * X-Atom-Nonce:     임의 32 hex(재전송 차단 — 워커가 허용 창 동안 기억)
 * X-Atom-Signature: v1=hex(HMAC-SHA256(secret, ts + "\n" + nonce + "\n" + METHOD + "\n" + path + "\n" + hex(sha256(body))))
 * </pre>
 * 비밀은 32바이트 이상(ATOM_AIP_WORKER_SECRET). 값은 로그에 남기지 않는다.
 */
class WorkerRequestSigner(secret: ByteArray?, private val clock: Clock) {

    private val secret: ByteArray

    init {
        if (secret == null || secret.size < MIN_SECRET_BYTES) {
            throw IllegalArgumentException("AIP 워커 공유 비밀(atom.aip.worker.shared-secret)은 " +
                MIN_SECRET_BYTES + "바이트 이상이어야 합니다")
        }
        this.secret = secret.clone()
    }

    /** 요청 헤더 3종 */
    fun sign(method: String, path: String, body: ByteArray): Map<String, String> {
        val ts = clock.instant().epochSecond.toString()
        val n = ByteArray(16)
        RANDOM.nextBytes(n)
        val nonce = HexFormat.of().formatHex(n)
        val h = LinkedHashMap<String, String>()
        h[TIMESTAMP] = ts
        h[NONCE] = nonce
        h[SIGNATURE] = "v1=" + signature(secret, ts, nonce, method, path, body)
        return h
    }

    companion object {
        const val TIMESTAMP = "X-Atom-Timestamp"
        const val NONCE = "X-Atom-Nonce"
        const val SIGNATURE = "X-Atom-Signature"
        const val MIN_SECRET_BYTES = 32

        private val RANDOM = SecureRandom()

        @JvmStatic
        fun signature(secret: ByteArray, ts: String?, nonce: String?, method: String, path: String?, body: ByteArray): String {
            try {
                val bodyHash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(body))
                val canonical = ts + "\n" + nonce + "\n" + method.uppercase(Locale.ROOT) + "\n" + path + "\n" + bodyHash
                val mac = Mac.getInstance("HmacSHA256")
                mac.init(SecretKeySpec(secret, "HmacSHA256"))
                return HexFormat.of().formatHex(mac.doFinal(canonical.toByteArray(StandardCharsets.UTF_8)))
            } catch (e: GeneralSecurityException) {
                throw IllegalStateException(e)
            }
        }
    }
}
