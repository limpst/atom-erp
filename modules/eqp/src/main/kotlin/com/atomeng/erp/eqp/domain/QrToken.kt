package com.atomeng.erp.eqp.domain

import java.nio.charset.StandardCharsets
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.util.Base64
import java.util.regex.Pattern
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * QR 토큰 (설계 B7.4): `eqp1.{code}.{issuedEpoch}.{base64url(HMAC-SHA256(qr_secret, code|issuedEpoch))[0:16]}`.
 * 위조 라벨 · 다른 회사 장비 오인식을 막는다. 라벨 재출력 시 qr_secret 회전 → 이전 라벨 서명 불일치.
 * 서명 비교는 상수 시간(MessageDigest.isEqual).
 */
class QrToken private constructor() {

    /** 서명 검증 전 파싱 결과(코드로 장비를 찾아 그 장비의 secret 으로 검증한다) */
    @JvmRecord
    data class Parsed(val code: String, val issuedEpoch: Long, val signature: String)

    companion object {
        const val PREFIX = "eqp1"
        private const val SIG_LEN = 16
        private val CODE: Pattern = Pattern.compile("^EQ-[A-Z0-9-]{3,24}$")
        private val EPOCH: Pattern = Pattern.compile("^\\d{1,12}$")

        @JvmStatic
        fun issue(code: String, issuedEpoch: Long, secret: ByteArray?): String =
            PREFIX + "." + code + "." + issuedEpoch + "." + sign(code, issuedEpoch, secret)

        /** @throws IllegalArgumentException 형식 오류 */
        @JvmStatic
        fun parse(token: String?): Parsed {
            if (token == null || token.length > 200) {
                throw IllegalArgumentException("QR 토큰 형식 오류")
            }
            // Java token.split("\\.", -1) 과 같은 결과(빈 조각 유지 · 개수 제한 없음)
            val p = token.split(".")
            if (p.size != 4 || PREFIX != p[0] || !CODE.matcher(p[1]).matches() || !EPOCH.matcher(p[2]).matches() ||
                p[3].length != SIG_LEN
            ) {
                throw IllegalArgumentException("QR 토큰 형식 오류")
            }
            return Parsed(p[1], p[2].toLong(), p[3])
        }

        @JvmStatic
        fun verify(parsed: Parsed, secret: ByteArray?): Boolean {
            val expected = sign(parsed.code, parsed.issuedEpoch, secret).toByteArray(StandardCharsets.US_ASCII)
            return MessageDigest.isEqual(expected, parsed.signature.toByteArray(StandardCharsets.US_ASCII))
        }

        private fun sign(code: String, issuedEpoch: Long, secret: ByteArray?): String {
            try {
                val mac = Mac.getInstance("HmacSHA256")
                mac.init(SecretKeySpec(secret, "HmacSHA256"))
                val h = mac.doFinal("$code|$issuedEpoch".toByteArray(StandardCharsets.UTF_8))
                return Base64.getUrlEncoder().withoutPadding().encodeToString(h).substring(0, SIG_LEN)
            } catch (e: GeneralSecurityException) {
                throw IllegalStateException("HmacSHA256 사용 불가", e)
            }
        }
    }
}
