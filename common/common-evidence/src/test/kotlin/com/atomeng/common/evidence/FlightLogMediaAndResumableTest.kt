package com.atomeng.common.evidence

import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import java.nio.file.Path
import java.security.MessageDigest
import java.time.Instant
import java.util.Base64
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/**
 * 묶음 L(2026-12-03): 용도별 허용 목록(비행 로그 CSV · DAT) · 내용 검사(실행 파일 · 압축 · 숨은 HTML) · CSV 수식 무력화 ·
 * 이어 올리기 공용 규칙(tus). 합성 바이트만.
 */
class FlightLogMediaAndResumableTest {

    private val flight = MediaSniffer.PURPOSE_EQP_FLIGHT_LOG
    private val general = MediaSniffer.PURPOSE_GENERAL

    @Test
    @DisplayName("용도: EQP · FLIGHT_PLAN 만 비행 로그, CSV(.csv) · DAT(.dat)는 비행 로그 용도에서만 — 일반 용도는 예전 그대로")
    fun purposeAllowList() {
        assertThat(MediaSniffer.purposeOf("EQP", "FLIGHT_PLAN")).isEqualTo(flight)
        assertThat(MediaSniffer.purposeOf("FLD", "PHOTO")).isEqualTo(general)
        assertThat(MediaSniffer.purposeOf(null, null)).isEqualTo(general)
        assertThat(MediaSniffer.allowedFor(flight, "text/csv", "FLY001.CSV")).isTrue()
        assertThat(MediaSniffer.allowedFor(flight, "text/csv; charset=utf-8", "a.csv")).isTrue()
        assertThat(MediaSniffer.allowedFor(flight, "application/octet-stream", "FLY001.DAT")).isTrue()
        assertThat(MediaSniffer.allowedFor(flight, "application/octet-stream", "tool.exe")).isFalse()
        assertThat(MediaSniffer.allowedFor(flight, "application/octet-stream", "noext")).isFalse()
        assertThat(MediaSniffer.allowedFor(flight, "text/csv", "x.txt")).isFalse()
        assertThat(MediaSniffer.allowedFor(flight, "application/pdf", "log.pdf")).isTrue()
        assertThat(MediaSniffer.allowedFor(general, "text/csv", "x.csv")).isFalse()
        assertThat(MediaSniffer.allowedFor(general, "application/octet-stream", "x.dat")).isFalse()
        assertThat(MediaSniffer.allowedFor(general, "image/png", "x.png")).isTrue()
        assertThat(MediaSniffer.allowedSet(general)).isEqualTo(MediaSniffer.ALLOWED)
        assertThat(MediaSniffer.allowedSet(flight)).contains("text/csv", "application/octet-stream", "application/pdf")
    }

    @Test
    @DisplayName("내용 검사: 실행 파일(PE · ELF · Mach-O · shebang) · 압축(zip · gzip · 7z · rar) · 숨은 HTML · 비텍스트 CSV 거부, 정상 DAT · CSV 통과")
    fun inspect() {
        fun reason(mime: String, name: String, b: ByteArray) = MediaSniffer.inspect(flight, mime, name, b).reason
        val dat = "application/octet-stream"
        assertThat(reason(dat, "a.dat", bytes(0x4D, 0x5A, 0x90, 0x00))).isEqualTo("EXECUTABLE")
        assertThat(reason(dat, "a.dat", bytes(0x7F, 0x45, 0x4C, 0x46, 2))).isEqualTo("EXECUTABLE")
        assertThat(reason(dat, "a.dat", bytes(0xCF, 0xFA, 0xED, 0xFE))).isEqualTo("EXECUTABLE")
        assertThat(reason(dat, "a.dat", "#!/bin/sh\nrm -rf /".toByteArray())).isEqualTo("EXECUTABLE")
        assertThat(reason(dat, "a.dat", bytes(0x50, 0x4B, 0x03, 0x04, 0x14))).isEqualTo("ARCHIVE")
        assertThat(reason(dat, "a.dat", bytes(0x1F, 0x8B, 0x08))).isEqualTo("ARCHIVE")
        assertThat(reason(dat, "a.dat", bytes(0x37, 0x7A, 0xBC, 0xAF, 0x27, 0x1C))).isEqualTo("ARCHIVE")
        assertThat(reason(dat, "a.dat", "Rar!\u001a\u0007".toByteArray(StandardCharsets.ISO_8859_1))).isEqualTo("ARCHIVE")
        assertThat(reason(dat, "a.dat", "\u0001\u0002 <SCRIPT>x</SCRIPT>".toByteArray(StandardCharsets.ISO_8859_1)))
            .isEqualTo("HIDDEN_HTML")
        assertThat(reason("text/csv", "a.csv", "a,b\n1,<iframe src=x>".toByteArray())).isEqualTo("HIDDEN_HTML")
        assertThat(reason("text/csv", "a.csv", "a,b\n1,javascript:alert(1)".toByteArray())).isEqualTo("HIDDEN_HTML")
        assertThat(reason("text/csv", "a.csv", bytes(0x61, 0x00, 0x62))).isEqualTo("NOT_TEXT")
        assertThat(reason("text/csv", "a.csv", ByteArray(0))).isEqualTo("EMPTY")
        assertThat(reason("text/csv", "a.txt", "a".toByteArray())).isEqualTo("NOT_ALLOWED")
        // 이미지 · PDF 는 매직 바이트 = 신고 형식
        assertThat(reason("application/pdf", "a.pdf", "%PDF-1.7\n".toByteArray())).isNull()
        assertThat(reason("application/pdf", "a.pdf", bytes(0x50, 0x4B, 0x03, 0x04))).isEqualTo("ARCHIVE")
        assertThat(reason("image/png", "a.png", "%PDF-1.7\n".toByteArray())).isEqualTo("MIME_MISMATCH")
        // DAT 크기 상한(20 MiB)
        assertThat(reason(dat, "big.dat", ByteArray((MediaSniffer.FLIGHT_LOG_MAX_BYTES + 1).toInt()) { 0x11 })).isEqualTo("TOO_LARGE")
        // 정상: 바이너리 DAT · UTF-8(BOM) CSV · CP949 CSV
        val ok = MediaSniffer.inspect(flight, dat, "FLY.DAT", ByteArray(4096) { (it * 13 + 5).toByte() })
        assertThat(ok.ok).isTrue()
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "시각,고도\n1,30\n".toByteArray()
        assertThat(MediaSniffer.inspect(flight, "text/csv", "a.csv", bom).charset).isEqualTo("UTF-8")
        val cp = MediaSniffer.inspect(flight, "text/csv", "a.csv", "시각,고도,메모\n1,30,=1+2\n".toByteArray(Charset.forName("x-windows-949")))
        assertThat(cp.ok).isTrue()
        assertThat(cp.charset).isEqualTo("CP949")
        assertThat(cp.formulaCells).isEqualTo(1)
    }

    @Test
    @DisplayName("CSV 수식 무력화: = + - @ 로 시작하는 칸(숫자 제외) 앞에 ' — 따옴표 칸은 따옴표 안, 구분자 · 줄바꿈 · 다른 칸은 그대로")
    fun neutralize() {
        val src = "t,lat,memo\r\n1,-33.86,=HYPERLINK(\"http://x\")\r\n2,+1.5e3,\"@SUM(A1)\"\r\n3,-,\"a,\"\"b\"\"\"\r\n4;-cmd;ok\n"
        val r = CsvSafety.neutralize(src)
        assertThat(r.text).isEqualTo(
            "t,lat,memo\r\n1,-33.86,'=HYPERLINK(\"http://x\")\r\n2,+1.5e3,\"'@SUM(A1)\"\r\n3,'-,\"a,\"\"b\"\"\"\r\n4;'-cmd;ok\n")
        assertThat(r.cells).isEqualTo(4)
        assertThat(CsvSafety.neutralize("").text).isEmpty()
        assertThat(CsvSafety.neutralize("a,b,\n,,").text).isEqualTo("a,b,\n,,")
        // 이미 무력화한 본문은 다시 바뀌지 않는다
        assertThat(CsvSafety.neutralize(r.text).cells).isZero()
    }

    @Test
    @DisplayName("tus 공용: 체크섬(sha256 base64 · 틀린 형식 = 불일치) · 머리 순서 · 청크 검사 순서(빈 → 상한 → 체크섬, OPEN → 만료 → offset → 길이)")
    fun resumable(@TempDir dir: Path) {
        val data = "합성 청크".toByteArray()
        val hex = ResumableChunks.sha256Hex(data)
        val b64 = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(data))
        assertThat(TusProtocol.checksumMatches(null, hex)).isTrue()
        assertThat(TusProtocol.checksumMatches("sha256 $b64", hex)).isTrue()
        assertThat(TusProtocol.checksumMatches("SHA256  $b64 ", hex)).isTrue()
        assertThat(TusProtocol.checksumMatches("md5 $b64", hex)).isFalse()
        assertThat(TusProtocol.checksumMatches("sha256 ***", hex)).isFalse()
        assertThat(TusProtocol.headers(3, 9)).containsExactly(
            java.util.Map.entry("Tus-Resumable", "1.0.0"), java.util.Map.entry("Upload-Offset", "3"),
            java.util.Map.entry("Upload-Length", "9"))

        val chunks = ResumableChunks(LocalFsObjectStorage(dir, Buckets.WORM, java.time.Clock.systemUTC()), "test")
        fun violation(f: () -> Unit): ResumableChunks.Violation? =
            try {
                f()
                null
            } catch (r: ResumableChunks.Rejected) {
                r.violation
            }
        assertThat(violation { chunks.precheck(ByteArray(0), 10, null, 0) }).isEqualTo(ResumableChunks.Violation.EMPTY_CHUNK)
        assertThat(violation { chunks.precheck(ByteArray(11), 10, "sha256 x", 0) })
            .isEqualTo(ResumableChunks.Violation.CHUNK_TOO_LARGE)
        assertThat(violation { chunks.precheck(data, 100, "sha256 AAAA", 0) })
            .isEqualTo(ResumableChunks.Violation.CHECKSUM_MISMATCH)
        assertThat(chunks.precheck(data, 100, "sha256 $b64", 0)).isEqualTo(hex)

        val now = Instant.parse("2032-01-01T00:00:00Z")
        val later = now.plusSeconds(60)
        assertThat(violation { chunks.accept(ResumableChunks.Session("COMPLETED", 0, 10, later), 0, 5, now) })
            .isEqualTo(ResumableChunks.Violation.NOT_OPEN)
        assertThat(violation { chunks.accept(ResumableChunks.Session("OPEN", 0, 10, now), 0, 5, now) })
            .isEqualTo(ResumableChunks.Violation.EXPIRED)
        assertThatThrownBy { chunks.accept(ResumableChunks.Session("OPEN", 4, 10, later), 0, 5, now) }
            .isInstanceOfSatisfying(ResumableChunks.Rejected::class.java) { r ->
                assertThat(r.violation).isEqualTo(ResumableChunks.Violation.OFFSET_MISMATCH)
                assertThat(r.currentOffset).isEqualTo(4L)
            }
        assertThat(violation { chunks.accept(ResumableChunks.Session("OPEN", 4, 10, later), 4, 7, now) })
            .isEqualTo(ResumableChunks.Violation.EXCEEDS_LENGTH)
        chunks.accept(ResumableChunks.Session("OPEN", 4, 10, later), 4, 6, now)

        // 저장 · 조립 · 삭제
        val id = UUID.randomUUID()
        val k1 = chunks.store(id, 0, "ab".toByteArray())
        val k2 = chunks.store(id, 2, "cd".toByteArray())
        assertThat(k1).isEqualTo("test/$id/000000000000000")
        assertThat(chunks.open(listOf(k1, k2)).use { String(it.readAllBytes()) }).isEqualTo("abcd")
        chunks.discard(listOf(k1, k2))
        assertThat(LocalFsObjectStorage(dir, Buckets.WORM, java.time.Clock.systemUTC()).exists(Buckets.TEMP_UPLOAD, k1)).isFalse()
    }

    private fun bytes(vararg v: Int): ByteArray = ByteArray(v.size) { v[it].toByte() }
}
