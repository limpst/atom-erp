package com.atomeng.erp.fcd.domain.ingest

import java.nio.charset.StandardCharsets
import java.security.GeneralSecurityException
import java.util.Arrays
import java.util.HexFormat
import java.util.regex.Matcher
import java.util.regex.Pattern
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * PAN(카드번호) 보호 — Luhn, HMAC-SHA256 토큰, 텍스트 마스킹, 스캐너 (BR-FCD-001, NFR-FCD-005, TC-FCD-001·030).
 * Python `atomeng_common.ingest.pan` 과 같은 규칙(같은 키면 같은 토큰).
 */
class PanTools private constructor() {

    @JvmRecord
    data class CardToken(val token: String, val keyVersion: Int, val first6: String, val last4: String) {
        fun masked(): String = first6 + "******" + last4
    }

    companion object {
        /** 13–19자리(공백·하이픈 허용) 숫자열. 소수(환율 등)는 제외 */
        private val PAN_RE: Pattern = Pattern.compile("(?<![\\d.])(?:\\d[ -]?){13,19}(?!\\d|\\.\\d)")
        private val NON_DIGIT: Pattern = Pattern.compile("\\D")

        @JvmStatic
        fun luhnValid(s: CharSequence): Boolean {
            val d = s.chars().filter { Character.isDigit(it) }.map { c -> c - '0'.code }.toArray()
            if (d.size < 12) {
                return false
            }
            var total = 0
            for (i in d.indices) {
                var x = d[d.size - 1 - i]
                if (i % 2 == 1) {
                    x *= 2
                    if (x > 9) {
                        x -= 9
                    }
                }
                total += x
            }
            return total % 10 == 0
        }

        /** 합성 PAN 생성용 — 체크 디지트를 붙인다 */
        @JvmStatic
        fun luhnComplete(prefix: String): String {
            for (c in '0'..'9') {
                if (luhnValid(prefix + c)) {
                    return prefix + c
                }
            }
            throw IllegalStateException("unreachable")
        }

        /** PAN → 토큰. 호출자 버퍼는 즉시 소거한다(PAN 은 메모리에서만 잠시 존재) */
        @JvmStatic
        fun tokenize(pan: CharArray, key: ByteArray, keyVersion: Int): CardToken {
            try {
                val sb = StringBuilder(19)
                for (c in pan) {
                    if (Character.isDigit(c)) {
                        sb.append(c)
                    }
                }
                if (sb.length < 13 || sb.length > 19 || !luhnValid(sb)) {
                    throw IllegalArgumentException("invalid PAN")
                }
                val mac = Mac.getInstance("HmacSHA256")
                mac.init(SecretKeySpec(key, "HmacSHA256"))
                val digits = sb.toString().toByteArray(StandardCharsets.US_ASCII)
                val token = HexFormat.of().formatHex(mac.doFinal(digits))
                val t = CardToken(token, keyVersion, sb.substring(0, 6), sb.substring(sb.length - 4))
                Arrays.fill(digits, 0.toByte())
                sb.setLength(0)
                return t
            } catch (e: GeneralSecurityException) {
                throw IllegalStateException(e)
            } finally {
                Arrays.fill(pan, '\u0000')
            }
        }

        /** 13–19자리 숫자열 중 Luhn 통과분을 앞6 · 뒤4 만 남기고 마스킹 */
        @JvmStatic
        fun maskPans(text: String?): String? {
            if (text == null) {
                return null
            }
            val m = PAN_RE.matcher(text)
            val sb = StringBuilder()
            while (m.find()) {
                val d = NON_DIGIT.matcher(m.group()).replaceAll("")
                val rep = if (d.length >= 13 && d.length <= 19 && luhnValid(d)) {
                    d.substring(0, 6) + "*".repeat(d.length - 10) + d.substring(d.length - 4)
                } else {
                    m.group()
                }
                m.appendReplacement(sb, Matcher.quoteReplacement(rep))
            }
            m.appendTail(sb)
            return sb.toString()
        }

        /** NFR-FCD-005 스캐너: 평문 PAN 후보(마스킹된 형태) */
        @JvmStatic
        fun scanPans(text: String?): List<String> {
            val out: MutableList<String> = mutableListOf()
            if (text == null) {
                return out
            }
            val m = PAN_RE.matcher(text)
            while (m.find()) {
                val d = NON_DIGIT.matcher(m.group()).replaceAll("")
                if (d.length >= 13 && d.length <= 19 && luhnValid(d)) {
                    out.add(d.substring(0, 6) + "******" + d.substring(d.length - 4))
                }
            }
            return out
        }
    }
}
