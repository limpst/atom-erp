package com.atomeng.erp.cst.domain.billing

import com.atomeng.common.core.text.isBlankJava as jIsBlank
import com.atomeng.common.core.text.trimJava as jtrim
import java.io.ByteArrayInputStream
import java.io.IOException
import java.math.BigDecimal
import java.math.RoundingMode
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.NoSuchAlgorithmException
import java.time.DateTimeException
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.HexFormat
import java.util.Locale
import java.util.regex.Pattern
import org.apache.poi.ss.usermodel.Cell
import org.apache.poi.ss.usermodel.CellType
import org.apache.poi.ss.usermodel.DataFormatter
import org.apache.poi.ss.usermodel.DateUtil
import org.apache.poi.ss.usermodel.WorkbookFactory

/**
 * 통장 명세(CSV · XLSX) → 입금 · 출금 줄 (docs/CST_BILLING_COLLECTION_DESIGN.md §12, 순수 도메인 · DB 없음).
 * - 형식은 매직넘버(PK = xlsx)로, 인코딩은 BOM → UTF-8 엄격 → CP949 순서로 판별한다(은행 CSV 는 대부분 CP949).
 * - 머리글 행은 앞 20줄 중 "거래일 · 입금 · 출금 · 잔액 · 거래내용" 비슷한 말이 가장 많은 줄이다(안내 문구 줄은 건너뛴다).
 * - 금액은 쉼표 · 원 · 공백을 지운 정수(원). 입금 · 출금이 한 열("금액" + 부호 또는 구분 열)인 은행도 받는다.
 * - statement_key = sha256(파일)[:16] + ":" + 줄번호 → 같은 파일을 다시 올려도 DB 유일 제약으로 한 번만.
 * - 잔액 열이 있으면 줄마다 "앞 잔액 + 입금 − 출금 = 잔액"을 확인하고 어긋난 줄 번호를 모은다(저장은 하지 않는다).
 *
 * 계좌번호 · 개인 이름은 이 클래스가 해석하지 않는다. 거래내용은 그대로 넘기고 저장 쪽에서 길이만 자른다.
 */
class BankStatementParser private constructor() {

    enum class Direction { IN, OUT }

    @JvmRecord
    data class Line(val rowNo: Int, val valueDate: LocalDate, val direction: Direction, val amountKrw: BigDecimal,
                    val memo: String, val balanceKrw: BigDecimal?, val lineKey: String)

    @JvmRecord
    data class Mapping(val dateCol: Int, val inCol: Int, val outCol: Int, val amountCol: Int, val signCol: Int,
                       val memoCol: Int, val balanceCol: Int)

    @JvmRecord
    data class Result(val fileSha256: String, val kind: String, val encoding: String, val headerRow: Int,
                      val headers: List<String?>, val mapping: Mapping, val lines: List<Line>,
                      val balanceMismatchRows: List<Int>, val warnings: List<String>, val rowsTotal: Int,
                      val rowsSkipped: Int) {
        fun inflowCount(): Long = lines.stream().filter { it.direction == Direction.IN }.count()
    }

    class FormatException(m: String) : RuntimeException(m) {
        companion object {
            private const val serialVersionUID: Long = 1L
        }
    }

    /** 작은 CSV 읽기(RFC 4180 따옴표 · 구분자 자동: 쉼표 · 탭 · 세미콜론 중 첫 10줄에서 가장 많은 것) */
    internal class CsvText private constructor() {
        companion object {
            private val LINE_BREAK: Pattern = Pattern.compile("\r?\n")

            @JvmStatic
            fun parse(text: String): MutableList<MutableList<String?>> {
                val delim = sniff(text)
                val rows = ArrayList<MutableList<String?>>()
                var cur: MutableList<String?> = ArrayList()
                val sb = StringBuilder()
                var q = false
                var i = 0
                while (i < text.length) {
                    val ch = text[i]
                    if (q) {
                        if (ch == '"') {
                            if (i + 1 < text.length && text[i + 1] == '"') {
                                sb.append('"')
                                i++
                            } else {
                                q = false
                            }
                        } else {
                            sb.append(ch)
                        }
                    } else if (ch == '"') {
                        q = true
                    } else if (ch == delim) {
                        cur.add(sb.toString())
                        sb.setLength(0)
                    } else if (ch == '\n' || ch == '\r') {
                        if (ch == '\r' && i + 1 < text.length && text[i + 1] == '\n') {
                            i++
                        }
                        cur.add(sb.toString())
                        sb.setLength(0)
                        rows.add(cur)
                        cur = ArrayList()
                        if (rows.size > MAX_ROWS) {
                            throw FormatException("행이 너무 많습니다 > $MAX_ROWS")
                        }
                    } else {
                        sb.append(ch)
                    }
                    i++
                }
                if (sb.isNotEmpty() || cur.isNotEmpty()) {
                    cur.add(sb.toString())
                    rows.add(cur)
                }
                return rows
            }

            @JvmStatic
            fun sniff(text: String): Char {
                val head = LINE_BREAK.split(text, 11)
                var comma = 0L
                var tab = 0L
                var semi = 0L
                for (i in 0 until Math.min(10, head.size)) {
                    comma += head[i].count { it == ',' }
                    tab += head[i].count { it == '\t' }
                    semi += head[i].count { it == ';' }
                }
                return if (tab > comma && tab >= semi) '\t' else if (semi > comma) ';' else ','
            }
        }
    }

    companion object {
        const val MAX_ROWS: Int = 200_000
        const val MAX_COLS: Int = 64

        /** 머리글 비슷한 말(정규화: 공백 · 괄호 제거, 소문자) */
        @JvmField
        internal val SYNONYMS: MutableMap<String, List<String>> = LinkedHashMap()

        init {
            SYNONYMS["date"] = java.util.List.of("거래일", "거래일자", "거래일시", "일자", "날짜", "거래날짜", "date", "transdate")
            SYNONYMS["in"] = java.util.List.of("입금", "입금액", "입금금액", "맡기신금액", "맡긴금액", "deposit", "credit")
            SYNONYMS["out"] = java.util.List.of("출금", "출금액", "출금금액", "찾으신금액", "찾은금액", "withdrawal", "debit")
            SYNONYMS["amount"] = java.util.List.of("금액", "거래금액", "amount")
            SYNONYMS["sign"] = java.util.List.of("구분", "입출구분", "거래구분", "입출금구분", "type")
            SYNONYMS["memo"] = java.util.List.of("거래내용", "내용", "적요", "기재내용", "보내신분", "받는분", "의뢰인", "비고", "memo",
                "description")
            SYNONYMS["balance"] = java.util.List.of("잔액", "거래후잔액", "잔고", "balance")
        }

        private val NON_NUM: Pattern = Pattern.compile("[^0-9.\\-]")
        private val DATE_PREFIX: Pattern = Pattern.compile("^(\\d{4})[.\\-/년 ]?\\s*(\\d{1,2})[.\\-/월 ]?\\s*(\\d{1,2})")
        private val DATE_YY: Pattern = Pattern.compile("^(\\d{2})[.\\-/](\\d{1,2})[.\\-/](\\d{1,2})")
        private val NORM: Pattern = Pattern.compile("[\\s()\\[\\]_\\-·:]+")
        private val FMT = DataFormatter(Locale.KOREA)

        @JvmStatic
        fun parse(data: ByteArray?): Result {
            if (data == null || data.isEmpty()) {
                throw FormatException("빈 파일")
            }
            val sha = sha256(data)
            val kind = if (isXlsx(data)) "XLSX" else "CSV"
            var encoding = "binary"
            val rows: List<List<String?>>
            if (kind == "XLSX") {
                rows = readXlsx(data)
            } else {
                encoding = detectEncoding(data)
                rows = CsvText.parse(decode(data, encoding))
            }
            if (rows.size > MAX_ROWS) {
                throw FormatException("행이 너무 많습니다: " + rows.size + " > " + MAX_ROWS)
            }
            val headerRow = findHeader(rows)
            val headers = rows[headerRow]
            val m = map(headers)
            val lines = ArrayList<Line>()
            val mismatch = ArrayList<Int>()
            val warnings = ArrayList<String>()
            var skipped = 0
            var prevBalance: BigDecimal? = null
            for (i in headerRow + 1 until rows.size) {
                val r = rows[i]
                val rowNo = i + 1
                if (r.all { c -> c == null || c.jIsBlank() }) {
                    continue
                }
                val d = parseDate(cell(r, m.dateCol))
                if (d == null) {
                    skipped++
                    continue   // 합계 · 안내 줄
                }
                var inAmt: BigDecimal? = if (m.inCol >= 0) money(cell(r, m.inCol)) else null
                var outAmt: BigDecimal? = if (m.outCol >= 0) money(cell(r, m.outCol)) else null
                if (m.inCol < 0 && m.outCol < 0 && m.amountCol >= 0) {
                    val amt = money(cell(r, m.amountCol))
                    val sign = if (m.signCol >= 0) cell(r, m.signCol) else ""
                    val isOut = (amt != null && amt.signum() < 0) || sign.contains("출") ||
                        sign.lowercase(Locale.ROOT).contains("debit") || sign.lowercase(Locale.ROOT).contains("withdraw")
                    if (amt != null) {
                        if (isOut) {
                            outAmt = amt.abs()
                        } else {
                            inAmt = amt.abs()
                        }
                    }
                }
                val bal = if (m.balanceCol >= 0) money(cell(r, m.balanceCol)) else null
                val memo = if (m.memoCol >= 0) cell(r, m.memoCol).jtrim() else ""
                val key = sha.substring(0, 16) + ":" + rowNo
                if (inAmt != null && inAmt.signum() > 0) {
                    lines.add(Line(rowNo, d, Direction.IN, inAmt, memo, bal, key))
                } else if (outAmt != null && outAmt.signum() > 0) {
                    lines.add(Line(rowNo, d, Direction.OUT, outAmt, memo, bal, key))
                } else {
                    skipped++
                    continue
                }
                if (bal != null && prevBalance != null) {
                    val expect = prevBalance.add(inAmt ?: BigDecimal.ZERO).subtract(outAmt ?: BigDecimal.ZERO)
                    if (expect.compareTo(bal) != 0) {
                        mismatch.add(rowNo)
                    }
                }
                if (bal != null) {
                    prevBalance = bal
                }
            }
            if (lines.isEmpty()) {
                warnings.add("입금 · 출금 줄을 하나도 읽지 못했습니다 — 머리글 매핑을 확인하세요: $headers")
            }
            if (mismatch.isNotEmpty()) {
                warnings.add("잔액 검증 불일치 " + mismatch.size + "줄 (명세서가 역순이거나 중간 줄이 빠졌을 수 있음)")
            }
            return Result(sha, kind, encoding, headerRow + 1, headers, m, lines, mismatch, warnings, rows.size, skipped)
        }

        // ------------------------------------------------------------------ 머리글

        @JvmStatic
        internal fun norm(s: String?): String = if (s == null) "" else NORM.matcher(s).replaceAll("").lowercase(Locale.ROOT)

        @JvmStatic
        internal fun findHeader(rows: List<List<String?>>): Int {
            var best = -1
            var bestHits = 0
            for (i in 0 until Math.min(20, rows.size)) {
                var hits = 0
                for (c in rows[i]) {
                    val n = norm(c)
                    for (syn in SYNONYMS.values) {
                        if (syn.any { x -> norm(x) == n }) {
                            hits++
                            break
                        }
                    }
                }
                if (hits > bestHits) {
                    bestHits = hits
                    best = i
                }
            }
            if (best < 0 || bestHits < 2) {
                throw FormatException("머리글 행을 찾지 못했습니다(거래일 · 입금 · 출금 · 잔액 · 거래내용 중 2개 이상 필요)")
            }
            return best
        }

        @JvmStatic
        internal fun map(headers: List<String?>): Mapping {
            val idx = LinkedHashMap<String, Int>()
            var c = 0
            while (c < headers.size && c < MAX_COLS) {
                val n = norm(headers[c])
                for ((k, v) in SYNONYMS) {
                    if (!idx.containsKey(k) && v.any { x -> norm(x) == n }) {
                        idx[k] = c
                    }
                }
                c++
            }
            if (!idx.containsKey("date")) {
                throw FormatException("거래일 열이 없습니다: $headers")
            }
            if (!idx.containsKey("in") && !idx.containsKey("out") && !idx.containsKey("amount")) {
                throw FormatException("입금 · 출금(또는 금액) 열이 없습니다: $headers")
            }
            return Mapping(idx["date"]!!, idx.getOrDefault("in", -1), idx.getOrDefault("out", -1),
                idx.getOrDefault("amount", -1), idx.getOrDefault("sign", -1), idx.getOrDefault("memo", -1),
                idx.getOrDefault("balance", -1))
        }

        // ------------------------------------------------------------------ 값

        @JvmStatic
        internal fun cell(r: List<String?>, c: Int): String = if (c < 0 || c >= r.size) "" else (r[c] ?: "")

        @JvmStatic
        internal fun money(s: String?): BigDecimal? {
            if (s == null) {
                return null
            }
            val t = NON_NUM.matcher(s.replace("−", "-")).replaceAll("")
            if (t.isEmpty() || t == "-" || t == ".") {
                return null
            }
            return try {
                BigDecimal(t).setScale(0, RoundingMode.HALF_UP)
            } catch (e: NumberFormatException) {
                null
            }
        }

        @JvmStatic
        internal fun parseDate(s: String?): LocalDate? {
            if (s == null || s.jIsBlank()) {
                return null
            }
            val t = s.jtrim()
            val m = DATE_PREFIX.matcher(t)
            if (m.find()) {
                return safeDate(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)))
            }
            val y = DATE_YY.matcher(t)
            if (y.find()) {
                return safeDate(2000 + Integer.parseInt(y.group(1)), Integer.parseInt(y.group(2)),
                    Integer.parseInt(y.group(3)))
            }
            return try {
                LocalDate.parse(t.substring(0, Math.min(10, t.length)), DateTimeFormatter.ISO_LOCAL_DATE)
            } catch (e: DateTimeParseException) {
                null
            } catch (e: StringIndexOutOfBoundsException) {
                null
            }
        }

        private fun safeDate(y: Int, mo: Int, d: Int): LocalDate? =
            try {
                LocalDate.of(y, mo, d)
            } catch (e: DateTimeException) {
                null
            }

        // ------------------------------------------------------------------ 파일

        @JvmStatic
        internal fun isXlsx(d: ByteArray): Boolean =
            d.size >= 4 && d[0] == 'P'.code.toByte() && d[1] == 'K'.code.toByte() && d[2] == 3.toByte() && d[3] == 4.toByte()

        @JvmStatic
        internal fun detectEncoding(d: ByteArray): String {
            if (d.size >= 3 && (d[0].toInt() and 0xFF) == 0xEF && (d[1].toInt() and 0xFF) == 0xBB &&
                (d[2].toInt() and 0xFF) == 0xBF) {
                return "UTF-8-BOM"
            }
            if (decodes(d, StandardCharsets.UTF_8)) {
                return "UTF-8"
            }
            if (decodes(d, Charset.forName("MS949"))) {
                return "MS949"
            }
            throw FormatException("인코딩을 판별하지 못했습니다(UTF-8 · CP949 모두 실패)")
        }

        private fun decodes(d: ByteArray, cs: Charset): Boolean =
            try {
                cs.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(d, 0, Math.min(d.size, 65536)))
                true
            } catch (e: CharacterCodingException) {
                false
            }

        @JvmStatic
        internal fun decode(d: ByteArray, enc: String): String {
            if (enc == "UTF-8-BOM") {
                return String(d, 3, d.size - 3, StandardCharsets.UTF_8)
            }
            return String(d, if (enc == "MS949") Charset.forName("MS949") else StandardCharsets.UTF_8)
        }

        @JvmStatic
        internal fun readXlsx(data: ByteArray): List<List<String?>> {
            val out = ArrayList<List<String?>>()
            try {
                WorkbookFactory.create(ByteArrayInputStream(data)).use { wb ->
                    val sh = wb.getSheetAt(0)
                    for (row in sh) {
                        if (out.size > MAX_ROWS) {
                            throw FormatException("행이 너무 많습니다 > $MAX_ROWS")
                        }
                        val cells = ArrayList<String?>()
                        val last = Math.min(row.lastCellNum.toInt(), MAX_COLS)
                        for (c in 0 until last) {
                            val cell = row.getCell(c)
                            cells.add(if (cell == null) "" else cellText(cell))
                        }
                        out.add(cells)
                    }
                }
            } catch (e: IOException) {
                throw FormatException("XLSX 를 읽지 못했습니다: " + e.message)
            }
            return out
        }

        private fun cellText(cell: Cell): String {
            if (cell.cellType == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
                return cell.localDateTimeCellValue.toLocalDate().toString()
            }
            if (cell.cellType == CellType.NUMERIC) {
                return BigDecimal(cell.numericCellValue).setScale(0, RoundingMode.HALF_UP).toPlainString()
            }
            return FMT.formatCellValue(cell)
        }

        @JvmStatic
        internal fun sha256(d: ByteArray): String =
            try {
                HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(d))
            } catch (e: NoSuchAlgorithmException) {
                throw IllegalStateException(e)
            }
    }
}
