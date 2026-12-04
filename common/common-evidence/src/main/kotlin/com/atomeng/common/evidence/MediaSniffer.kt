package com.atomeng.common.evidence

import java.io.IOException
import java.io.InputStream
import java.io.UncheckedIOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.Optional

/**
 * 매직 바이트로 실제 형식을 판별한다(보안 검토 CORE-01(c) · FLD-05) — 클라이언트가 신고한 MIME 을 믿지 않는다.
 * 허용 형식: JPEG · PNG · HEIC/HEIF · WebP · PDF.
 *
 * 용도별 허용 목록(묶음 L, 2026-12-03): 드론 비행 로그 용도([PURPOSE_EQP_FLIGHT_LOG])에서만 CSV(텍스트) · DAT(DJI 등 바이너리)를
 * 더 받는다. 다른 용도의 첨부는 지금처럼 이미지 · PDF 만. 용도는 첨부 소유자로 정한다([purposeOf]) — 클라이언트가 고르지 않는다.
 * 실행 파일 · 압축 파일(zip 폭탄 포함 — 풀지 않고 거부) · 숨은 HTML 은 어느 용도든 [inspect] 가 거부한다.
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

    /** 일반 첨부 용도(이미지 · PDF) */
    const val PURPOSE_GENERAL = "GENERAL"

    /** 드론 비행 로그 용도(EQP 비행계획 첨부) — CSV · DAT 를 더 받는다 */
    const val PURPOSE_EQP_FLIGHT_LOG = "EQP_FLIGHT_LOG"

    const val CSV = "text/csv"
    const val DAT = "application/octet-stream"

    /** 비행 로그 용도 1건 상한(20 MiB — EQP PUT log-file 상한과 같다) */
    const val FLIGHT_LOG_MAX_BYTES: Long = 20L * 1024 * 1024

    /** 비행 로그 용도에서 더 받는 MIME */
    @JvmField
    val FLIGHT_LOG_EXTRA: Set<String> = java.util.Set.of(CSV, DAT)

    /** CP949(MS949) — 국내 기기 · 엑셀이 내보낸 CSV */
    private val CP949: Charset = Charset.forName("x-windows-949")

    /** 숨은 HTML · 스크립트 표지(대소문자 무시) */
    private val HTML_MARKERS = Regex(
        "<\\s*(!doctype|html|head|body|script|iframe|frame|object|embed|svg|meta|link|form|img\\s[^>]*on\\w+)|javascript:",
        RegexOption.IGNORE_CASE,
    )

    /** DAT 에서 숨은 HTML 을 찾는 앞부분 길이 */
    private const val DAT_SCAN_BYTES = 64 * 1024

    /**
     * 첨부 소유자 → 업로드 용도. EQP · FLIGHT_PLAN(드론 비행계획의 비행 로그 파일)만 비행 로그 용도이고 나머지는 일반.
     */
    @JvmStatic
    fun purposeOf(ownerModule: String?, ownerType: String?): String =
        if ("EQP" == ownerModule && "FLIGHT_PLAN" == ownerType) PURPOSE_EQP_FLIGHT_LOG else PURPOSE_GENERAL

    /** 용도별 허용 MIME 목록 */
    @JvmStatic
    fun allowedSet(purpose: String?): Set<String> =
        if (PURPOSE_EQP_FLIGHT_LOG == purpose) ALLOWED + FLIGHT_LOG_EXTRA else ALLOWED

    /**
     * 용도별 허용 — 일반 용도는 [allowed] 와 같다. 비행 로그 용도의 CSV 는 확장자 .csv, DAT 는 확장자 .dat 일 때만
     * (application/octet-stream 을 아무 확장자로 받지 않는다).
     */
    @JvmStatic
    fun allowedFor(purpose: String?, mime: String?, fileName: String?): Boolean {
        val m = normalize(mime)
        if (ALLOWED.contains(m)) {
            return true
        }
        if (PURPOSE_EQP_FLIGHT_LOG != purpose) {
            return false
        }
        val ext = extension(fileName)
        return (m == CSV && ext == "csv") || (m == DAT && ext == "dat")
    }

    /** 파일 이름 확장자(소문자, 없으면 "") */
    @JvmStatic
    fun extension(fileName: String?): String {
        val n = fileName ?: return ""
        val dot = n.lastIndexOf('.')
        return if (dot < 0 || dot == n.length - 1) "" else n.substring(dot + 1).lowercase(Locale.ROOT)
    }

    /**
     * 내용 검사 결과. ok=false 면 reason(EXECUTABLE · ARCHIVE · HIDDEN_HTML · NOT_TEXT · MIME_MISMATCH · NOT_ALLOWED ·
     * TOO_LARGE · EMPTY). CSV 면 charset(UTF-8 · CP949) · formulaCells(수식으로 읽힐 수 있는 칸 수, [CsvSafety]).
     */
    @JvmRecord
    data class Verdict(val ok: Boolean, val reason: String?, val charset: String?, val formulaCells: Int)

    /**
     * 용도별 전체 내용 검사 — 신고 MIME 을 믿지 않는다.
     * - 공통: 실행 파일(PE · ELF · Mach-O · Java class · shebang) · 압축(zip · gzip · 7z · rar · bzip2 · xz · zstd)은 거부
     * - 이미지 · PDF: 매직 바이트가 신고 형식과 같아야 한다([matches])
     * - CSV(비행 로그만): NUL 없는 텍스트, UTF-8(BOM 허용) 아니면 CP949 로 엄격 디코드, 숨은 HTML 거부, 수식 칸 수를 센다
     * - DAT(비행 로그만): 확장자 .dat · 크기 상한 · 앞 64 KiB 에 HTML 표지가 없어야 한다
     */
    @JvmStatic
    fun inspect(purpose: String?, declaredMime: String?, fileName: String?, content: ByteArray): Verdict {
        val m = normalize(declaredMime)
        if (content.isEmpty()) {
            return reject("EMPTY")
        }
        if (!allowedFor(purpose, m, fileName)) {
            return reject("NOT_ALLOWED")
        }
        dangerous(content)?.let { return reject(it) }
        if (ALLOWED.contains(m)) {
            return if (matches(m, content.copyOf(minOf(content.size, HEAD_BYTES)))) Verdict(true, null, null, 0)
            else reject("MIME_MISMATCH")
        }
        if (content.size > FLIGHT_LOG_MAX_BYTES) {
            return reject("TOO_LARGE")
        }
        if (m == DAT) {
            val scan = String(content, 0, minOf(content.size, DAT_SCAN_BYTES), StandardCharsets.ISO_8859_1)
            return if (HTML_MARKERS.containsMatchIn(scan)) reject("HIDDEN_HTML") else Verdict(true, null, null, 0)
        }
        // CSV
        val decoded = decodeText(content) ?: return reject("NOT_TEXT")
        if (HTML_MARKERS.containsMatchIn(decoded.second)) {
            return reject("HIDDEN_HTML")
        }
        return Verdict(true, null, decoded.first, CsvSafety.neutralize(decoded.second).cells)
    }

    /**
     * 텍스트 판별 — NUL 바이트가 있으면 텍스트가 아니다. UTF-8(앞 BOM 은 뗌) 엄격 디코드, 실패하면 CP949 엄격 디코드.
     * @return (charset 이름, 본문) 또는 null(텍스트 아님)
     */
    @JvmStatic
    fun decodeText(content: ByteArray): Pair<String, String>? {
        if (content.any { it.toInt() == 0 }) {
            return null
        }
        val bom = content.size >= 3 && (content[0].toInt() and 0xFF) == 0xEF && (content[1].toInt() and 0xFF) == 0xBB &&
            (content[2].toInt() and 0xFF) == 0xBF
        val body = if (bom) content.copyOfRange(3, content.size) else content
        strict(StandardCharsets.UTF_8, body)?.let { return Pair("UTF-8", it) }
        if (bom) {
            return null
        }
        return strict(CP949, body)?.let { Pair("CP949", it) }
    }

    private fun strict(cs: Charset, b: ByteArray): String? =
        try {
            cs.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(b)).toString()
        } catch (e: CharacterCodingException) {
            null
        }

    /** 실행 파일 · 압축 파일 매직 바이트 → 사유(없으면 null) */
    @JvmStatic
    fun dangerous(head: ByteArray): String? {
        if (starts(head, 'M'.code, 'Z'.code) || starts(head, 0x7F, 'E'.code, 'L'.code, 'F'.code) ||
            starts(head, 0xFE, 0xED, 0xFA, 0xCE) || starts(head, 0xFE, 0xED, 0xFA, 0xCF) ||
            starts(head, 0xCE, 0xFA, 0xED, 0xFE) || starts(head, 0xCF, 0xFA, 0xED, 0xFE) ||
            starts(head, 0xCA, 0xFE, 0xBA, 0xBE) || starts(head, '#'.code, '!'.code)
        ) {
            return "EXECUTABLE"
        }
        if (starts(head, 'P'.code, 'K'.code, 0x03, 0x04) || starts(head, 'P'.code, 'K'.code, 0x05, 0x06) ||
            starts(head, 'P'.code, 'K'.code, 0x07, 0x08) || starts(head, 0x1F, 0x8B) ||
            starts(head, '7'.code, 'z'.code, 0xBC, 0xAF, 0x27, 0x1C) || starts(head, 'R'.code, 'a'.code, 'r'.code, '!'.code) ||
            starts(head, 'B'.code, 'Z'.code, 'h'.code) || starts(head, 0xFD, '7'.code, 'z'.code, 'X'.code, 'Z'.code) ||
            starts(head, 0x28, 0xB5, 0x2F, 0xFD)
        ) {
            return "ARCHIVE"
        }
        return null
    }

    private fun reject(reason: String) = Verdict(false, reason, null, 0)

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
