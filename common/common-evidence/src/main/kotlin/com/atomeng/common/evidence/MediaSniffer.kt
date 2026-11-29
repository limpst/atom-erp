package com.atomeng.common.evidence

import java.io.IOException
import java.io.InputStream
import java.io.UncheckedIOException
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.Optional

/**
 * 매직 바이트로 실제 형식을 판별한다(보안 검토 CORE-01(c) · FLD-05) — 클라이언트가 신고한 MIME 을 믿지 않는다.
 * 허용 형식: JPEG · PNG · HEIC/HEIF · WebP · PDF.
 */
object MediaSniffer {

    /** 첨부로 받는 MIME 허용 목록 */
    @JvmField
    val ALLOWED: Set<String> = java.util.Set.of(
        "image/jpeg", "image/png", "image/heic", "image/heif",
        "image/webp", "application/pdf",
    )

    /** 판별에 읽는 앞부분 길이 */
    const val HEAD_BYTES = 16

    @JvmStatic
    fun normalize(mime: String?): String {
        var m = mime?.trim()?.lowercase(Locale.ROOT) ?: ""
        val semi = m.indexOf(';')
        m = if (semi < 0) m else m.substring(0, semi).trim()
        return if ("image/jpg" == m) "image/jpeg" else m
    }

    @JvmStatic
    fun allowed(mime: String?): Boolean = ALLOWED.contains(normalize(mime))

    /** 앞부분 바이트로 판별한 MIME (모르면 empty) */
    @JvmStatic
    fun sniff(head: ByteArray?): Optional<String> {
        if (head == null) {
            return Optional.empty()
        }
        if (starts(head, 0xFF, 0xD8, 0xFF)) {
            return Optional.of("image/jpeg")
        }
        if (starts(head, 0x89, 'P'.code, 'N'.code, 'G'.code, 0x0D, 0x0A, 0x1A, 0x0A)) {
            return Optional.of("image/png")
        }
        if (starts(head, '%'.code, 'P'.code, 'D'.code, 'F'.code, '-'.code)) {
            return Optional.of("application/pdf")
        }
        if (head.size >= 12 && starts(head, 'R'.code, 'I'.code, 'F'.code, 'F'.code) &&
            "WEBP" == String(head, 8, 4, StandardCharsets.US_ASCII)
        ) {
            return Optional.of("image/webp")
        }
        if (head.size >= 12 && "ftyp" == String(head, 4, 4, StandardCharsets.US_ASCII)) {
            val brand = String(head, 8, 4, StandardCharsets.US_ASCII)
            if (java.util.Set.of("heic", "heix", "hevc", "heim", "heis").contains(brand)) {
                return Optional.of("image/heic")
            }
            if (java.util.Set.of("mif1", "msf1").contains(brand)) {
                return Optional.of("image/heif")
            }
        }
        return Optional.empty()
    }

    /** 신고 MIME 과 실제 형식이 같은가(heic/heif 는 같은 계열로 본다) */
    @JvmStatic
    fun matches(declared: String?, head: ByteArray?): Boolean {
        val d = normalize(declared)
        return sniff(head).map { s -> s == d || (s.startsWith("image/hei") && d.startsWith("image/hei")) }
            .orElse(false)
    }

    @JvmStatic
    fun head(input: InputStream): ByteArray {
        try {
            input.use { return it.readNBytes(HEAD_BYTES) }
        } catch (e: IOException) {
            throw UncheckedIOException(e)
        }
    }

    private fun starts(b: ByteArray, vararg sig: Int): Boolean {
        if (b.size < sig.size) {
            return false
        }
        for (i in sig.indices) {
            if ((b[i].toInt() and 0xFF) != sig[i]) {
                return false
            }
        }
        return true
    }
}
