package com.atomeng.erp.fcd.domain.ingest

import com.atomeng.common.core.text.stripJava
import com.atomeng.common.core.text.stripLeadingJava
import com.atomeng.erp.fcd.domain.rules.PyFormat
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.UncheckedIOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.time.LocalDateTime
import java.util.Locale
import java.util.regex.Pattern
import javax.xml.parsers.ParserConfigurationException
import org.apache.poi.hssf.usermodel.HSSFWorkbook
import org.apache.poi.openxml4j.exceptions.OpenXML4JException
import org.apache.poi.openxml4j.opc.OPCPackage
import org.apache.poi.openxml4j.util.ZipSecureFile
import org.apache.poi.ss.usermodel.Cell
import org.apache.poi.ss.usermodel.CellType
import org.apache.poi.ss.usermodel.DataFormatter
import org.apache.poi.ss.usermodel.DateUtil
import org.apache.poi.ss.usermodel.Row
import org.apache.poi.ss.usermodel.Sheet
import org.apache.poi.ss.util.CellReference
import org.apache.poi.util.XMLHelper
import org.apache.poi.xssf.eventusermodel.ReadOnlySharedStringsTable
import org.apache.poi.xssf.eventusermodel.XSSFReader
import org.apache.poi.xssf.eventusermodel.XSSFSheetXMLHandler
import org.apache.poi.xssf.eventusermodel.XSSFSheetXMLHandler.SheetContentsHandler
import org.apache.poi.xssf.usermodel.XSSFComment
import org.xml.sax.InputSource
import org.xml.sax.SAXException

/**
 * CSV · XLSX · XLS(BIFF8) · HTML-as-XLS 를 같은 행 스트림(List&lt;List&lt;Object&gt;&gt;)으로 만든다 — 채널 차이는 여기서 끝난다
 * (설계 B7.1 Step 1–3, Python `atomeng_common.ingest.rowsource · text` 이식).
 * 셀 값은 String 또는 [LocalDateTime](Excel 날짜 셀).
 * - 형식은 매직넘버로 판별(확장자 무시)
 * - 인코딩: BOM → UTF-8 엄격 → CP949(64KB 프로브, 2바이트 경계 절단 보정)
 * - XLSX: POI XSSF SAX 이벤트 파서(스트리밍) — DataFormatter 없이 숫자를 읽으면 승인번호 선행 0 이 사라지므로
 *   표시형식 '0000…' 이면 0 채움 복원
 */
class RowSource private constructor() {

    @JvmRecord
    data class Result(val kind: String, val rows: List<List<Any?>>, val encoding: String?, val delimiter: String?,
                      val replacementRatio: Double, val sheet: String?, val warnings: List<String>)

    class FormatException(private val code: String, message: String?) : RuntimeException(message) {

        fun code(): String = code

        private companion object {
            private const val serialVersionUID: Long = 1L
        }
    }

    /** 숫자 셀 → Python _xlsx_cell 과 같은 문자열 / 날짜 셀 → 표식(DT_MARK + ISO) */
    internal class PyCellFormatter : DataFormatter() {
        override fun formatRawCellContents(value: Double, formatIndex: Int, formatString: String?): String =
            formatNumeric(value, formatIndex, formatString)

        override fun formatRawCellContents(value: Double, formatIndex: Int, formatString: String?, use1904: Boolean): String =
            formatNumeric(value, formatIndex, formatString)

        companion object {
            @JvmStatic
            fun formatNumeric(v: Double, formatIndex: Int, fmt: String?): String {
                if (fmt != null && DateUtil.isADateFormat(formatIndex, fmt) && DateUtil.isValidExcelDate(v)) {
                    return DT_MARK + DateUtil.getLocalDateTime(v).withNano(0)
                }
                val integral = v == Math.rint(v) && !java.lang.Double.isInfinite(v)
                if (fmt != null && ZEROS.matcher(fmt).matches() && integral) {
                    val s = java.lang.Long.toString(v.toLong())
                    return if (s.length >= fmt.length) s else "0".repeat(fmt.length - s.length) + s
                }
                if (integral && Math.abs(v) < 9.0e18) {
                    return java.lang.Long.toString(v.toLong())
                }
                return PyFormat.floatRepr(v)
            }
        }
    }

    companion object {
        @JvmStatic
        fun sniffKind(data: ByteArray): String {
            if (data.size >= 4 && data[0] == 'P'.code.toByte() && data[1] == 'K'.code.toByte() && data[2] == 3.toByte()
                && data[3] == 4.toByte()) {
                return "XLSX"
            }
            if (data.size >= 4 && (data[0].toInt() and 0xff) == 0xd0 && (data[1].toInt() and 0xff) == 0xcf
                && (data[2].toInt() and 0xff) == 0x11 && (data[3].toInt() and 0xff) == 0xe0) {
                return "XLS"
            }
            val head = String(data, 0, Math.min(512, data.size), StandardCharsets.ISO_8859_1)
                .stripLeadingJava()
                .lowercase(Locale.ROOT)
            if (head.startsWith("<table") || head.startsWith("<html") || head.startsWith("<!doctype html")) {
                return "HTML_AS_XLS"
            }
            return "CSV"
        }

        @JvmStatic
        fun hasBom(d: ByteArray): Boolean =
            d.size >= 3 && (d[0].toInt() and 0xff) == 0xef && (d[1].toInt() and 0xff) == 0xbb
                && (d[2].toInt() and 0xff) == 0xbf

        private fun decodes(data: ByteArray, n: Int, cs: Charset): Boolean {
            val dec = cs.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            return try {
                dec.decode(ByteBuffer.wrap(data, 0, n))
                true
            } catch (e: CharacterCodingException) {
                false
            }
        }

        /** BOM → UTF-8 엄격 → CP949. 반환: UTF-8-BOM | UTF-8 | CP949 */
        @JvmStatic
        fun detectEncoding(data: ByteArray): String {
            if (hasBom(data)) {
                return "UTF-8-BOM"
            }
            val probe = 64 * 1024
            var n = Math.min(data.size, probe)
            if (n < data.size) {
                n = Math.max(0, n - 3)   // 다중바이트 절단 방지
            }
            if (decodes(data, n, StandardCharsets.UTF_8)) {
                return "UTF-8"
            }
            val cp949 = Charset.forName("x-windows-949")
            for (cut in intArrayOf(0, 1)) {   // 프로브 경계에서 2바이트 문자가 잘린 경우 1바이트 줄여 재시도
                if (decodes(data, Math.max(0, n - cut), cp949)) {
                    return "CP949"
                }
            }
            throw FormatException("E-ENCODING", "UTF-8/CP949 모두 디코딩 실패")
        }

        @JvmStatic
        internal fun decode(data: ByteArray, enc: String): String = when (enc) {
            "UTF-8-BOM" -> String(data, 3, data.size - 3, StandardCharsets.UTF_8)
            "UTF-8" -> String(data, StandardCharsets.UTF_8)
            else -> String(data, Charset.forName("x-windows-949"))
        }

        /** SEC-FCD-007: 행 · 열 상한(빈 행 보존 패딩 · 압축 폭탄으로 메모리 고갈 방지). 카드사 월 명세서는 수만 행 수준. */
        const val MAX_ROWS: Int = 200_000
        const val MAX_COLS: Int = 512

        /** XLSX 압축 해제 시 항목 하나의 최대 크기(POI 기본 4GB → 200MB) */
        const val MAX_XLSX_ENTRY_BYTES: Long = 200L * 1024 * 1024

        @JvmStatic
        internal fun checkRows(n: Long) {
            if (n > MAX_ROWS) {
                throw FormatException("E-TOO-MANY-ROWS", "행 수가 상한($MAX_ROWS)을 넘습니다")
            }
        }

        @JvmStatic
        internal fun checkCols(n: Long) {
            if (n > MAX_COLS) {
                throw FormatException("E-TOO-MANY-COLS", "열 수가 상한($MAX_COLS)을 넘습니다")
            }
        }

        @JvmStatic
        fun read(data: ByteArray): Result {
            val kind = sniffKind(data)
            val warnings: MutableList<String> = mutableListOf()
            when (kind) {
                "XLSX" -> {
                    return readXlsx(data, warnings)
                }
                "XLS" -> {
                    return readXls(data, warnings)
                }
                "HTML_AS_XLS" -> {
                    val enc = detectEncoding(data)
                    val text = decode(data, enc)
                    warnings.add("W-HTML-XLS")
                    return Result(kind, htmlRows(text), enc, null, replacement(text), null, warnings)
                }
                else -> {
                    val enc = detectEncoding(data)
                    val text = decode(data, enc)
                    val bad = replacement(text)
                    if (bad > 0.01) {
                        warnings.add(String.format(Locale.ROOT, "W-REPLACEMENT-CHARS %.2f%%", bad * 100))
                    }
                    val delim = detectDelimiter(text)
                    val rows: MutableList<List<Any?>> = mutableListOf()
                    for (r in CsvParser.parse(text, delim[0])) {
                        checkRows(rows.size + 1L)
                        checkCols(r.size.toLong())
                        rows.add(ArrayList<Any?>(r))
                    }
                    return Result("CSV", rows, enc, delim, bad, null, warnings)
                }
            }
        }

        private fun replacement(text: String): Double {
            val bad = text.chars().filter { c -> c == 0xFFFD }.count()
            return bad.toDouble() / Math.max(1, text.length)
        }

        private val LINE_BREAK: Pattern = Pattern.compile("\r\n|\n|\r")

        /** 앞 20행에서 행별 구분자 수 분산(상위 절반)이 가장 작고 평균 ≥ 2 인 문자 (따옴표 안 구분자는 파서로 정확히 셈) */
        @JvmStatic
        fun detectDelimiter(text: String): String {
            val lines = LINE_BREAK.split(text, -1)
            val sample = StringBuilder()
            for (i in 0 until Math.min(40, lines.size)) {
                if (i > 0) {
                    sample.append('\n')
                }
                sample.append(lines[i])
            }
            var best = ","
            var bestKey: DoubleArray? = null
            for (d in charArrayOf(',', '\t', ';', '|')) {
                val rows = CsvParser.parse(sample.toString(), d)
                val counts: MutableList<Int> = mutableListOf()
                for (i in 0 until Math.min(20, rows.size)) {
                    val r = rows[i]
                    if (!(r.size == 1 && r[0].isEmpty()) && r.isNotEmpty()) {
                        counts.add(r.size - 1)
                    }
                }
                if (counts.isEmpty()) {
                    continue
                }
                val mean = counts.stream().mapToInt { it }.average().orElse(0.0)
                if (mean < 2) {
                    continue
                }
                val sorted: MutableList<Int> = ArrayList(counts)
                sorted.sortWith(Comparator.naturalOrder())
                val top = sorted.subList(sorted.size / 2, sorted.size)
                var variance = 0.0
                if (top.size > 1) {
                    val m = top.stream().mapToInt { it }.average().orElse(0.0)
                    for (x in top) {
                        variance += (x - m) * (x - m)
                    }
                    variance /= top.size
                }
                val key = doubleArrayOf(variance, -mean)
                if (bestKey == null || key[0] < bestKey[0] || (key[0] == bestKey[0] && key[1] < bestKey[1])) {
                    best = d.toString()
                    bestKey = key
                }
            }
            return best
        }

        // ------------------------------------------------------------------ XLSX (SAX 스트리밍)

        private const val DT_MARK: String = "\u0000DT:"
        private val ZEROS: Pattern = Pattern.compile("0+")

        private fun cellValue(formatted: String?): Any {
            if (formatted == null) {
                return ""
            }
            if (formatted.startsWith(DT_MARK)) {
                return LocalDateTime.parse(formatted.substring(DT_MARK.length))
            }
            return formatted.stripJava()
        }

        private fun readXlsx(data: ByteArray, warnings: List<String>): Result {
            ZipSecureFile.setMinInflateRatio(0.01)   // zip bomb 방지
            ZipSecureFile.setMaxEntrySize(MAX_XLSX_ENTRY_BYTES)
            try {
                OPCPackage.open(ByteArrayInputStream(data)).use { pkg ->
                    val reader = XSSFReader(pkg)
                    val strings = ReadOnlySharedStringsTable(pkg)
                    val styles = reader.getStylesTable()
                    val iter = reader.getSheetsData() as XSSFReader.SheetIterator
                    var best: List<List<Any?>>? = null
                    var bestName: String? = null
                    var bestCount = -1
                    while (iter.hasNext()) {
                        iter.next().use { sheet ->
                            val name = iter.getSheetName()
                            val rows: MutableList<MutableList<Any?>> = mutableListOf()
                            val h: SheetContentsHandler = object : SheetContentsHandler {
                                lateinit var cur: MutableList<Any?>
                                var lastRow = -1

                                override fun startRow(rowNum: Int) {
                                    checkRows(rowNum + 1L)
                                    while (lastRow + 1 < rowNum) {   // 빈 행 보존(행 번호 = 파일 행 번호)
                                        rows.add(mutableListOf())
                                        lastRow++
                                    }
                                    cur = mutableListOf()
                                }

                                override fun endRow(rowNum: Int) {
                                    rows.add(cur)
                                    lastRow = rowNum
                                }

                                override fun cell(ref: String?, formattedValue: String?, comment: XSSFComment?) {
                                    val col = CellReference(ref).getCol().toInt()
                                    checkCols(col + 1L)
                                    while (cur.size < col) {
                                        cur.add("")
                                    }
                                    cur.add(cellValue(formattedValue))
                                }
                            }
                            val parser = XMLHelper.newXMLReader()
                            parser.setContentHandler(XSSFSheetXMLHandler(styles, null, strings, h, PyCellFormatter(),
                                false))
                            parser.parse(InputSource(sheet))
                            val width = rows.stream().mapToInt { r -> r.size }.max().orElse(0)
                            rows.forEach { r ->
                                while (r.size < width) {
                                    r.add("")
                                }
                            }
                            val nonEmpty = rows.stream().filter { r -> r.stream().anyMatch { c -> "" != c } }.count().toInt()
                            if (nonEmpty > bestCount) {
                                best = rows
                                bestName = name
                                bestCount = nonEmpty
                            }
                        }
                    }
                    return Result("XLSX", best ?: java.util.List.of(), null, null, 0.0, bestName, warnings)
                }
            } catch (e: IOException) {
                throw UncheckedIOException(e)
            } catch (e: SAXException) {
                throw FormatException("E-XLSX", "XLSX 파싱 실패: " + e.message)
            } catch (e: ParserConfigurationException) {
                throw FormatException("E-XLSX", "XLSX 파싱 실패: " + e.message)
            } catch (e: OpenXML4JException) {
                throw FormatException("E-XLSX", "XLSX 파싱 실패: " + e.message)
            }
        }

        // ------------------------------------------------------------------ XLS (BIFF8, POI HSSF)

        private fun readXls(data: ByteArray, warnings: List<String>): Result {
            try {
                HSSFWorkbook(ByteArrayInputStream(data)).use { wb ->
                    var best: Sheet? = null
                    var bestCount = -1
                    for (s in wb) {
                        val n = s.getPhysicalNumberOfRows()
                        if (n > bestCount) {
                            best = s
                            bestCount = n
                        }
                    }
                    val rows: MutableList<List<Any?>> = mutableListOf()
                    if (best != null) {
                        var width = 0
                        checkRows(best.getLastRowNum() + 1L)
                        for (r in best) {
                            width = Math.max(width, r.getLastCellNum().toInt())
                        }
                        checkCols(width.toLong())
                        for (i in 0..best.getLastRowNum()) {
                            val r: Row? = best.getRow(i)
                            val out: MutableList<Any?> = mutableListOf()
                            for (c in 0 until width) {
                                val cell: Cell? = r?.getCell(c)
                                out.add(xlsCell(cell))
                            }
                            rows.add(out)
                        }
                    }
                    return Result("XLS", rows, null, null, 0.0, best?.getSheetName(), warnings)
                }
            } catch (e: IOException) {
                throw FormatException("E-XLS", "XLS(BIFF8) 파싱 실패: " + e.message)
            }
        }

        private fun xlsCell(cell: Cell?): Any {
            if (cell == null) {
                return ""
            }
            val t = if (cell.getCellType() == CellType.FORMULA) cell.getCachedFormulaResultType() else cell.getCellType()
            return when (t) {
                CellType.NUMERIC -> cellValue(PyCellFormatter.formatNumeric(cell.getNumericCellValue(),
                    cell.getCellStyle().getDataFormat().toInt(), cell.getCellStyle().getDataFormatString()))
                CellType.STRING -> cell.getStringCellValue().stripJava()
                CellType.BOOLEAN -> if (cell.getBooleanCellValue()) "TRUE" else "FALSE"
                else -> ""
            }
        }

        // ------------------------------------------------------------------ HTML 표

        private val TR: Pattern = Pattern.compile("(?is)<tr[^>]*>(.*?)</tr>")
        private val TD: Pattern = Pattern.compile("(?is)<t[dh][^>]*>(.*?)</t[dh]>")
        private val TAG: Pattern = Pattern.compile("(?s)<[^>]+>")

        @JvmStatic
        internal fun htmlRows(html: String): List<List<Any?>> {
            val rows: MutableList<List<Any?>> = mutableListOf()
            val tr = TR.matcher(html)
            while (tr.find()) {
                val row: MutableList<Any?> = mutableListOf()
                checkRows(rows.size + 1L)
                val td = TD.matcher(tr.group(1))
                while (td.find()) {
                    row.add(unescape(TAG.matcher(td.group(1)).replaceAll("")).stripJava())
                }
                rows.add(row)
            }
            return rows
        }

        private fun unescape(s: String): String =
            s.replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
                .replace("&#39;", "'").replace("&amp;", "&")
    }
}
