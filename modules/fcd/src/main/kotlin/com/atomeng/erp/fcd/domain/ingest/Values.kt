package com.atomeng.erp.fcd.domain.ingest

import java.math.BigDecimal
import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeParseException
import java.util.regex.Pattern

/** 셀 값 변환 — 금액 · 날짜 · 시간 (설계 B7.1 Values, Python `atomeng_common.ingest.values` 이식) */
class Values private constructor() {

    class ValueParseException(private val code: String, raw: String?) : RuntimeException("$code: '$raw'") {

        fun code(): String = code

        private companion object {
            private const val serialVersionUID: Long = 1L
        }
    }

    @JvmRecord
    data class Timed(val at: LocalDateTime, val precision: String)

    companion object {
        private val AMT_STRIP: Pattern = Pattern.compile("(?i)[\\s,원₩\\\\]|KRW")
        private val AMT: Pattern = Pattern.compile("\\d+(\\.\\d{1,4})?")
        private val EXCEL_SERIAL_RE: Pattern = Pattern.compile("\\d{5}(\\.\\d+)?")
        private val SPACE1: Pattern = Pattern.compile(" ")

        /** '1,234,500원' '(12,000)' '12,000-' '₩ 9,900' '-5000' → BigDecimal */
        @JvmStatic
        fun parseAmount(raw: Any?): BigDecimal {
            if (raw == null) {
                throw ValueParseException("E-AMOUNT", "")
            }
            var s = AMT_STRIP.matcher(raw.toString()).replaceAll("")
            if (s.isEmpty()) {
                throw ValueParseException("E-AMOUNT", raw.toString())
            }
            var neg = false
            if (s.startsWith("(") && s.endsWith(")")) {
                neg = true
                s = s.substring(1, s.length - 1)
            }
            if (s.endsWith("-")) {
                neg = true
                s = s.substring(0, s.length - 1)
            }
            if (s.startsWith("-")) {
                neg = !neg
                s = s.substring(1)
            }
            if (s.startsWith("+")) {
                s = s.substring(1)
            }
            if (!AMT.matcher(s).matches()) {
                throw ValueParseException("E-AMOUNT", raw.toString())
            }
            val v = BigDecimal(s)
            return if (neg) v.negate() else v
        }

        /** Python strptime 형식 → java 패턴 */
        private val DATE_FORMATS: List<String> = java.util.List.of("%Y-%m-%d", "%Y.%m.%d", "%Y/%m/%d", "%Y%m%d",
            "%y.%m.%d", "%y-%m-%d")
        private val EXCEL_EPOCH: LocalDate = LocalDate.of(1899, 12, 30)

        /** strptime 은 월·일 1자리도 허용하므로 숫자 그룹으로 직접 해석 */
        @JvmStatic
        internal fun strptimeDate(s: String, py: String): LocalDate {
            val regex = Pattern.quote(py).replace("%Y", "\\E(\\d{4})\\Q").replace("%y", "\\E(\\d{2})\\Q")
                .replace("%m", "\\E(\\d{1,2})\\Q").replace("%d", "\\E(\\d{1,2})\\Q")
            val m = Pattern.compile(regex).matcher(s)
            if (!m.matches()) {
                throw DateTimeParseException("no match", s, 0)
            }
            val yi = if (py.indexOf("%Y") >= 0) py.indexOf("%Y") else py.indexOf("%y")
            val mi = py.indexOf("%m")
            val di = py.indexOf("%d")
            val order = intArrayOf(yi, mi, di)
            val rank = IntArray(3)
            for (a in 0 until 3) {
                for (b in 0 until 3) {
                    if (order[b] < order[a]) {
                        rank[a]++
                    }
                }
            }
            var y = Integer.parseInt(m.group(rank[0] + 1))
            if (py.contains("%y")) {
                y += if (y < 69) 2000 else 1900   // Python %y 규칙
            }
            return LocalDate.of(y, Integer.parseInt(m.group(rank[1] + 1)), Integer.parseInt(m.group(rank[2] + 1)))
        }

        @JvmStatic
        fun parseDate(raw: Any?, fmt: String?): LocalDate {
            if (raw is LocalDateTime) {
                return raw.toLocalDate()
            }
            if (raw is LocalDate) {
                return raw
            }
            var s = raw?.toString()?.trim { Character.isWhitespace(it) } ?: ""
            if (s.isEmpty()) {
                throw ValueParseException("E-DATE", s)
            }
            if ("EXCEL_SERIAL" == fmt || EXCEL_SERIAL_RE.matcher(s).matches()) {
                try {
                    return EXCEL_EPOCH.plusDays(java.lang.Double.parseDouble(s).toLong())
                } catch (e: NumberFormatException) {
                    throw ValueParseException("E-DATE", s)
                }
            }
            if (s.contains("T") && s.length >= 10 && s[4] == '-') {
                s = s.substring(0, 10)
            }
            val head = SPACE1.split(s, 2)[0]
            val fmts: List<String> = if (fmt != null) java.util.List.of(fmt) else DATE_FORMATS
            for (f in fmts) {
                try {
                    return strptimeDate(head, f)
                } catch (e: DateTimeException) {
                    // 다음 형식
                } catch (e: IllegalStateException) {
                    // 다음 형식
                }
            }
            throw ValueParseException("E-DATE", s)
        }

        private val TIME: Pattern = Pattern.compile("(\\d{1,2}):?(\\d{2})(?::?(\\d{2}))?")

        /** (시각, 정밀도 SECOND | MINUTE | DATE) */
        @JvmStatic
        fun parseTime(raw: Any?): Array<Any?> {
            if (raw == null) {
                return arrayOf(null, "DATE")
            }
            if (raw is LocalDateTime) {
                val t = raw.toLocalTime()
                return arrayOf(t, if (t.second != 0) "SECOND" else "MINUTE")
            }
            val s = raw.toString().trim { Character.isWhitespace(it) }
            if (s.isEmpty()) {
                return arrayOf(null, "DATE")
            }
            val m = TIME.matcher(s)
            if (!m.matches()) {
                throw ValueParseException("E-TIME", s)
            }
            val h = Integer.parseInt(m.group(1))
            val mi = Integer.parseInt(m.group(2))
            val se = if (m.group(3) == null) 0 else Integer.parseInt(m.group(3))
            if (h > 23 || mi > 59 || se > 59) {
                throw ValueParseException("E-TIME", s)
            }
            return arrayOf(LocalTime.of(h, mi, se), if (m.group(3) != null) "SECOND" else "MINUTE")
        }

        /** '2026-03-05 13:05' 결합형 또는 Excel datetime → (일시, 정밀도) */
        @JvmStatic
        fun parseDatetime(raw: Any?, dateFmt: String?): Timed {
            if (raw is LocalDateTime) {
                val prec = if (raw.second != 0) "SECOND" else (if (raw.hour != 0 || raw.minute != 0) "MINUTE" else "DATE")
                return Timed(raw, prec)
            }
            val s = raw?.toString()?.trim { Character.isWhitespace(it) }?.replace("T", " ") ?: ""
            val parts = SPACE1.split(s, 2)
            val d = parseDate(parts[0], dateFmt)
            if (parts.size == 1) {
                return Timed(d.atStartOfDay(), "DATE")
            }
            val t = parseTime(parts[1])
            return Timed(d.atTime(if (t[0] == null) LocalTime.MIDNIGHT else t[0] as LocalTime), t[1] as String)
        }
    }
}
