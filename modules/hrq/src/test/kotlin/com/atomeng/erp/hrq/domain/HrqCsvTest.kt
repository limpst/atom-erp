package com.atomeng.erp.hrq.domain

import com.atomeng.erp.hrq.domain.input.HrqCsv
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/** 묶음 Q — CSV 일괄 업로드 파서 · 형식 검사(합성 값만) */
class HrqCsvTest {

    private val latest = YearMonth.of(2026, 12)

    private fun wage(text: String) = HrqCsv.parse(text, HrqCsv.WAGE_COLUMNS, HrqCsv.WAGE_REQUIRED)

    @Test
    @DisplayName("RFC 4180: BOM · 따옴표 안 쉼표 · 줄바꿈 · \"\" · CRLF · 빈 줄, 한글 머리 이름, 줄 번호는 원래 파일 기준")
    fun parsesQuotedCells() {
        val p = wage("﻿사번,연월,지급액,근로시간,근거\r\nSW-001,202611,\"2,300,000\",209,\"급여대장, 11월\"\r\n\r\n" +
            "SW-002,2026-11,2000000,209.5,\"두 줄\n메모 \"\"인용\"\"\"\nSW-003,202611,1,1,x\n")
        assertThat(p.fatal).isNull()
        assertThat(p.lines.map { it.lineNo }).containsExactly(2, 4, 6)
        assertThat(p.lines[0].cells["paid_amount"]).isEqualTo("2,300,000")
        assertThat(p.lines[0].cells["basis_note"]).isEqualTo("급여대장, 11월")
        assertThat(p.lines[1].cells["basis_note"]).isEqualTo("두 줄\n메모 \"인용\"")
        val r = HrqCsv.wageRow(p.lines[0], latest)
        assertThat(r.errors).isEmpty()
        assertThat(r.paidAmount).isEqualByComparingTo("2300000")
        assertThat(HrqCsv.wageRow(p.lines[1], latest).yearMonth).isEqualTo("202611")
        assertThat(HrqCsv.wageRow(p.lines[1], latest).paidHours).isEqualByComparingTo(BigDecimal("209.5"))
    }

    @Test
    @DisplayName("치명 오류: 머리 줄 없음 · 필수 칸 없음 · 모르는 칸 · 같은 칸 두 번 · 2,000행 초과")
    fun fatalErrors() {
        assertThat(wage("").fatal).contains("머리 줄")
        assertThat(wage("emp_no,year_month,paid_amount\nA,202611,1").fatal).contains("paid_hours")
        assertThat(wage("emp_no,year_month,paid_amount,paid_hours,salary\n").fatal).contains("모르는 머리 칸").contains("salary")
        assertThat(wage("emp_no,사번,year_month,paid_amount,paid_hours\n").fatal).contains("두 번")
        val many = StringBuilder("emp_no,year_month,paid_amount,paid_hours\n")
        repeat(HrqCsv.MAX_ROWS + 1) { many.append("A,202611,1,1\n") }
        assertThat(wage(many.toString()).fatal).contains("행이 너무 많습니다")
    }

    @Test
    @DisplayName("formula injection: = + - @ 탭으로 시작하는 칸은 그 칸 이름으로 오류, 값은 저장 대상에서 비움 · 음수 금액도 거절")
    fun formulaInjectionRejected() {
        val p = wage("emp_no,year_month,paid_amount,paid_hours,basis_note,exempt_basis\n" +
            "SW-001,202611,=1+1,209,\"=HYPERLINK(\"\"http://x\"\")\",\n" +
            "SW-002,202611,-100,209,+memo,\n" +
            "SW-003,202611,100,209,@SUM(A1),\"\tcmd\"\n")
        val rows = p.lines.map { HrqCsv.wageRow(it, latest) }
        assertThat(rows[0].errors).anyMatch { it.startsWith("paid_amount: 수식") }.anyMatch { it.startsWith("basis_note: 수식") }
        assertThat(rows[0].basisNote).isNull()
        assertThat(rows[1].errors).anyMatch { it.startsWith("paid_amount: 수식") }.anyMatch { it.startsWith("basis_note: 수식") }
        assertThat(rows[2].errors).anyMatch { it.startsWith("basis_note: 수식") }.anyMatch { it.startsWith("exempt_basis: 수식") }
        assertThat(HrqCsv.looksLikeFormula("정상 메모")).isFalse()
        assertThat(HrqCsv.looksLikeFormula("-")).isTrue()
    }

    @Test
    @DisplayName("월 임금 행 규칙: 연월 형식 · 미래 달 · 금액 정수 · 시간 0 초과 744 이하 소수 1자리 · 인가면 근거 필수 · 불리언 표기")
    fun wageRowRules() {
        val p = wage("emp_no,year_month,paid_amount,paid_hours,min_wage_exempt,exempt_basis\n" +
            "SW-001,202613,100.5,0,maybe,\n" +
            "SW-002,202701,100,745,예,\n" +
            "SW-003,202612,100,209.25,Y,인가 제2026-1호\n" +
            ",202611,100,209,N,\n")
        val r = p.lines.map { HrqCsv.wageRow(it, latest) }
        assertThat(r[0].errors).anyMatch { it.startsWith("year_month") }.anyMatch { it.startsWith("paid_amount") }
            .anyMatch { it.startsWith("paid_hours") }.anyMatch { it.startsWith("min_wage_exempt") }
        assertThat(r[1].errors).anyMatch { it.contains("아직 오지 않은 달") }.anyMatch { it.startsWith("paid_hours") }
            .anyMatch { it.startsWith("exempt_basis") }
        assertThat(r[2].errors).containsExactly("paid_hours: 0 초과 744 이하, 소수 1자리")
        assertThat(r[2].minWageExempt).isTrue()
        assertThat(r[3].errors).containsExactly("emp_no: 필수")
    }

    @Test
    @DisplayName("장애 정보 행: 중증/경증 한글 · 날짜 · 끝 < 시작 오류, 오류 문구에 장애 정도 값을 넣지 않는다")
    fun disabilityRows() {
        val p = HrqCsv.parse("사번,장애정도,인정시작일,인정종료일,사유\nSW-001,중증,2023-06-01,,\nSW-002,SEVERE-X,2023/06/01,2022-01-01,\n" +
            "SW-003,mild,2023-06-01,2023-01-01,정정\n", HrqCsv.DISABILITY_COLUMNS, HrqCsv.DISABILITY_REQUIRED)
        val r = p.lines.map { HrqCsv.disabilityRow(it) }
        assertThat(r[0].errors).isEmpty()
        assertThat(r[0].severity).isEqualTo("SEVERE")
        assertThat(r[0].recognizedOn).isEqualTo(LocalDate.of(2023, 6, 1))
        assertThat(r[1].errors).hasSize(2).noneMatch { it.contains("SEVERE-X") }
        assertThat(r[2].severity).isEqualTo("MILD")
        assertThat(r[2].errors).containsExactly("valid_to: 인정 시작일보다 앞")
    }
}
