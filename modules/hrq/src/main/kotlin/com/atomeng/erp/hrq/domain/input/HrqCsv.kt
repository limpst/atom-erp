package com.atomeng.erp.hrq.domain.input

import com.atomeng.common.core.text.stripJava
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/**
 * HRQ CSV 일괄 업로드(월 임금 · 장애 정보, 2026-12-03 묶음 Q) — 순수 파서 · 형식 검사. DB 를 보는 검사(사번 · 기존 행)는 서비스가 한다.
 *
 * - RFC 4180: 쉼표 구분, 큰따옴표로 감싼 칸 안의 쉼표 · 줄바꿈 · `""` 허용. UTF-8 BOM 은 지운다. 빈 줄은 건너뛴다.
 * - 머리 줄 필수. 영문 이름(`emp_no`)과 한글 이름(`사번`) 둘 다 받는다 — [WAGE_COLUMNS] · [DISABILITY_COLUMNS].
 * - formula injection 방지: 칸 값이 `=` `+` `-` `@` 탭 · CR 로 시작하면 그 행은 오류(스프레드시트가 수식으로 실행할 수 있는 값을 저장하지 않는다).
 *   숫자 칸은 정규식으로만 읽으므로 수식 · 음수가 숫자로 바뀌지 않는다.
 * - 오류 문구에는 칸 이름과 규칙만 넣는다. 장애 정도 같은 값 자체는 넣지 않는다(응답 · 로그 노출 최소화).
 */
object HrqCsv {

    const val MAX_ROWS = 2000
    const val MAX_CHARS = 1_000_000

    /** 줄 번호(머리 줄 = 1) + 칸 이름 → 값 */
    data class Line(val lineNo: Int, val cells: Map<String, String>)

    data class Parsed(val lines: List<Line>, val fatal: String?)

    /** 표준 칸 이름 → 받는 머리 이름들(소문자 · 공백 제거 뒤 비교) */
    val WAGE_COLUMNS: Map<String, List<String>> = linkedMapOf(
        "emp_no" to listOf("emp_no", "사번"),
        "year_month" to listOf("year_month", "연월", "귀속연월"),
        "paid_amount" to listOf("paid_amount", "지급액", "지급액(원)"),
        "paid_hours" to listOf("paid_hours", "근로시간", "지급시간"),
        "min_wage_exempt" to listOf("min_wage_exempt", "적용제외인가", "적용제외"),
        "exempt_basis" to listOf("exempt_basis", "인가근거"),
        "basis_note" to listOf("basis_note", "근거"),
        "correction_reason" to listOf("correction_reason", "정정사유"),
    )
    val WAGE_REQUIRED = listOf("emp_no", "year_month", "paid_amount", "paid_hours")

    val DISABILITY_COLUMNS: Map<String, List<String>> = linkedMapOf(
        "emp_no" to listOf("emp_no", "사번"),
        "severity" to listOf("severity", "장애정도"),
        "recognized_on" to listOf("recognized_on", "인정시작일", "인정일"),
        "valid_to" to listOf("valid_to", "인정종료일"),
        "reason" to listOf("reason", "사유", "수정사유"),
    )
    val DISABILITY_REQUIRED = listOf("emp_no", "severity", "recognized_on")

    private val FORMULA_START = charArrayOf('=', '+', '-', '@', '\t', '\r')
    private val AMOUNT = Regex("^\\d{1,13}$")
    private val HOURS = Regex("^\\d{1,4}(\\.\\d)?$")
    private val YM = Regex("^\\d{4}(0[1-9]|1[0-2])$")
    private val YM_DASH = Regex("^\\d{4}-(0[1-9]|1[0-2])$")
    private val DATE: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    /** 수식으로 읽힐 수 있는 값인가(맨 앞 글자 기준) */
    @JvmStatic
    fun looksLikeFormula(v: String): Boolean = v.isNotEmpty() && v[0] in FORMULA_START

    /** 문자열 → 행(머리 이름을 표준 이름으로). 치명 오류(머리 없음 · 필수 칸 없음 · 너무 큼)는 fatal */
    @JvmStatic
    fun parse(text: String, columns: Map<String, List<String>>, required: List<String>): Parsed {
        if (text.length > MAX_CHARS) {
            return Parsed(emptyList(), "파일이 너무 큽니다(최대 ${MAX_CHARS / 1000} KB)")
        }
        val records = records(text.removePrefix("﻿"))
        if (records.isEmpty()) {
            return Parsed(emptyList(), "머리 줄이 없습니다")
        }
        val (headerLine, header) = records.first()
        val index = HashMap<Int, String>()
        val unknown = ArrayList<String>()
        for ((i, h) in header.withIndex()) {
            val key = h.stripJava().lowercase().replace(" ", "")
            val std = columns.entries.firstOrNull { (_, names) -> names.any { it.lowercase() == key } }?.key
            if (std == null) {
                if (key.isNotEmpty()) unknown.add(h.stripJava().take(40))
            } else if (index.containsValue(std)) {
                return Parsed(emptyList(), "머리 칸이 두 번 있습니다: $std")
            } else {
                index[i] = std
            }
        }
        if (unknown.isNotEmpty()) {
            return Parsed(emptyList(), "모르는 머리 칸: ${unknown.joinToString(", ")} (줄 $headerLine)")
        }
        val missing = required.filter { it !in index.values }
        if (missing.isNotEmpty()) {
            return Parsed(emptyList(), "필수 칸이 없습니다: ${missing.joinToString(", ")}")
        }
        val body = records.drop(1)
        if (body.size > MAX_ROWS) {
            return Parsed(emptyList(), "행이 너무 많습니다(최대 $MAX_ROWS 행)")
        }
        val lines = body.map { (no, cells) ->
            val m = LinkedHashMap<String, String>()
            for ((i, std) in index) {
                m[std] = cells.getOrNull(i) ?: ""
            }
            Line(no, m)
        }
        return Parsed(lines, null)
    }

    // ------------------------------------------------------------------ 월 임금 행

    data class WageRow(
        val lineNo: Int,
        val empNo: String,
        val yearMonth: String?,
        val paidAmount: BigDecimal?,
        val paidHours: BigDecimal?,
        val minWageExempt: Boolean,
        val exemptBasis: String?,
        val basisNote: String?,
        val correctionReason: String?,
        val errors: List<String>,
    )

    /** 형식 검사만(사번 존재 · 기존 행 여부는 서비스). [latest] 보다 뒤 달은 오류 */
    @JvmStatic
    fun wageRow(line: Line, latest: YearMonth): WageRow {
        val errors = ArrayList<String>()
        val c = cleaned(line, errors)
        val empNo = c["emp_no"].orEmpty()
        if (empNo.isEmpty()) errors.add("emp_no: 필수")
        if (empNo.length > 20) errors.add("emp_no: 20자 이하")
        val ymRaw = c["year_month"].orEmpty()
        val ym = when {
            YM.matches(ymRaw) -> ymRaw
            YM_DASH.matches(ymRaw) -> ymRaw.replace("-", "")
            else -> null
        }
        if (ym == null) {
            errors.add("year_month: YYYYMM 형식")
        } else if (YearMonth.of(ym.substring(0, 4).toInt(), ym.substring(4).toInt()).isAfter(latest)) {
            errors.add("year_month: 아직 오지 않은 달")
        }
        val amountRaw = c["paid_amount"].orEmpty().replace(",", "")
        val amount = if (AMOUNT.matches(amountRaw)) BigDecimal(amountRaw) else null
        if (amount == null) errors.add("paid_amount: 0 이상 정수(원)")
        val hoursRaw = c["paid_hours"].orEmpty()
        val hours = if (HOURS.matches(hoursRaw)) BigDecimal(hoursRaw) else null
        if (hours == null || hours.signum() <= 0 || hours > MAX_MONTH_HOURS) {
            errors.add("paid_hours: 0 초과 744 이하, 소수 1자리")
        }
        val exemptRaw = c["min_wage_exempt"].orEmpty()
        val exempt = bool(exemptRaw)
        if (exempt == null) errors.add("min_wage_exempt: true/false · Y/N · 예/아니오")
        val basis = c["exempt_basis"]?.ifEmpty { null }
        if (exempt == true && basis == null) errors.add("exempt_basis: 적용 제외 인가면 인가 근거 필수")
        if (basis != null && basis.length > 200) errors.add("exempt_basis: 200자 이하")
        val note = c["basis_note"]?.ifEmpty { null }
        if (note != null && note.length > 500) errors.add("basis_note: 500자 이하")
        val reason = c["correction_reason"]?.ifEmpty { null }
        if (reason != null && reason.length > 500) errors.add("correction_reason: 500자 이하")
        return WageRow(line.lineNo, empNo, ym, amount, if (errors.any { it.startsWith("paid_hours") }) null else hours,
            exempt ?: false, basis, note, reason, errors)
    }

    // ------------------------------------------------------------------ 장애 정보 행

    data class DisabilityRow(
        val lineNo: Int,
        val empNo: String,
        val severity: String?,
        val recognizedOn: LocalDate?,
        val validTo: LocalDate?,
        val reason: String?,
        val errors: List<String>,
    )

    @JvmStatic
    fun disabilityRow(line: Line): DisabilityRow {
        val errors = ArrayList<String>()
        val c = cleaned(line, errors)
        val empNo = c["emp_no"].orEmpty()
        if (empNo.isEmpty()) errors.add("emp_no: 필수")
        if (empNo.length > 20) errors.add("emp_no: 20자 이하")
        val severity = when (c["severity"].orEmpty().uppercase()) {
            "SEVERE", "중증" -> "SEVERE"
            "MILD", "경증" -> "MILD"
            else -> null
        }
        // 값 자체를 오류 문구에 넣지 않는다(민감정보)
        if (severity == null) errors.add("severity: SEVERE · MILD · 중증 · 경증 중 하나")
        val from = date(c["recognized_on"].orEmpty())
        if (from == null) errors.add("recognized_on: yyyy-MM-dd")
        val toRaw = c["valid_to"].orEmpty()
        val to = if (toRaw.isEmpty()) null else date(toRaw)
        if (toRaw.isNotEmpty() && to == null) errors.add("valid_to: yyyy-MM-dd 또는 빈칸")
        if (from != null && to != null && to.isBefore(from)) errors.add("valid_to: 인정 시작일보다 앞")
        val reason = c["reason"]?.ifEmpty { null }
        if (reason != null && reason.length > 500) errors.add("reason: 500자 이하")
        return DisabilityRow(line.lineNo, empNo, severity, from, to, reason, errors)
    }

    // ------------------------------------------------------------------ 내부

    private val MAX_MONTH_HOURS = BigDecimal("744")

    /** 칸 앞뒤 공백 제거 + 수식 검사(오류는 칸 이름만) */
    private fun cleaned(line: Line, errors: MutableList<String>): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for ((k, raw) in line.cells) {
            if (looksLikeFormula(raw) || looksLikeFormula(raw.stripJava())) {
                errors.add("$k: 수식으로 읽힐 수 있는 값(= + - @ 탭으로 시작) — 저장하지 않습니다")
                out[k] = ""
            } else {
                out[k] = raw.stripJava()
            }
        }
        return out
    }

    private fun bool(s: String): Boolean? = when (s.lowercase()) {
        "", "false", "n", "no", "0", "아니오", "x" -> false
        "true", "y", "yes", "1", "예", "o" -> true
        else -> null
    }

    private fun date(s: String): LocalDate? = try {
        LocalDate.parse(s, DATE)
    } catch (e: DateTimeParseException) {
        null
    }

    /** RFC 4180 레코드(시작 줄 번호, 칸들). 빈 줄은 건너뛴다 */
    private fun records(text: String): List<Pair<Int, List<String>>> {
        val out = ArrayList<Pair<Int, List<String>>>()
        var line = 1
        var start = 1
        val cells = ArrayList<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        fun endRecord() {
            cells.add(cell.toString())
            cell.setLength(0)
            if (!(cells.size == 1 && cells[0].isEmpty())) {
                out.add(start to ArrayList(cells))
            }
            cells.clear()
        }
        while (i < text.length) {
            val ch = text[i]
            if (quoted) {
                if (ch == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') {
                        cell.append('"')
                        i++
                    } else {
                        quoted = false
                    }
                } else {
                    if (ch == '\n') line++
                    cell.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> if (cell.isEmpty()) quoted = true else cell.append(ch)
                    ',' -> {
                        cells.add(cell.toString())
                        cell.setLength(0)
                    }
                    '\r' -> if (!(i + 1 < text.length && text[i + 1] == '\n')) {
                        endRecord()
                        line++
                        start = line
                    }
                    '\n' -> {
                        endRecord()
                        line++
                        start = line
                    }
                    else -> cell.append(ch)
                }
            }
            i++
        }
        if (cell.isNotEmpty() || cells.isNotEmpty()) {
            endRecord()
        }
        return out
    }
}
