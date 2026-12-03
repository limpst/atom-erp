package com.atomeng.devserver

import com.atomeng.erp.hrq.application.DisabilityProfileService
import com.atomeng.erp.hrq.application.WageMonthService
import com.atomeng.erp.hrq.domain.workplace.StandardWorkplaceMetrics.Severity
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID
import org.springframework.context.ApplicationContext
import org.springframework.jdbc.core.JdbcTemplate

/**
 * 개발 서버 시드 — 장애 정보 · 월 임금 입력 화면(/hrq/disability · /hrq/wages, 2026-12-03 묶음 Q)에 이력이 보이게 하는 합성 데이터.
 * [DevSeedWorkplace] 뒤에 돈다(SW-001 ~ SW-030 합성 직원). 서버 빈으로 넣는다(입력 API 와 같은 서비스).
 * - SW-007(경증): 장애 정보 수정 1회(인정 끝 날짜 추가) → 이력 BASELINE · UPDATE
 * - SW-001: 지난달 임금 정정 1회(수당 반영) → 이력 BASELINE · MANUAL 2
 * - SW-031: 장애 정보 없는 새 합성 직원(등록 연습용) · 이번 달 임금 없음(등록 연습용)
 * 이름은 "합성직원NN" — 실제 개인정보 아님.
 */
class DevSeedHrqInput(ctx: ApplicationContext) {

    private val jdbc = ctx.getBean(JdbcTemplate::class.java)
    private val profiles = ctx.getBean(DisabilityProfileService::class.java)
    private val wages = ctx.getBean(WageMonthService::class.java)

    fun run() {
        if ((jdbc.queryForObject("SELECT count(*) FROM hrq.employee WHERE emp_no = 'SW-031'", Int::class.javaObjectType) ?: 0) > 0) {
            return
        }
        val sw7 = id("SW-007") ?: return
        val sw1 = id("SW-001") ?: return
        val actor = DevSeed.ADMIN
        profiles.update(sw7, null, Severity.MILD, LocalDate.of(2023, 6, 1), LocalDate.of(2027, 5, 31), null,
            "재판정 통지(합성) — 인정 끝 날짜 반영", actor)
        val last = YearMonth.now(ZoneId.of("Asia/Seoul")).minusMonths(1).format(DateTimeFormatter.ofPattern("yyyyMM"))
        val cur = wages.current(sw1, last)
        if (cur != null) {
            wages.correct(sw1, last, cur.first, cur.second.copy(paidAmount = cur.second.paidAmount.add(BigDecimal("50000")),
                basisNote = "급여대장(합성) — 야간수당 누락분"), "야간수당 누락분 반영(합성)", actor)
        }
        val id = DevSeed.user(5031)
        jdbc.update("INSERT INTO core.employee(id, emp_no, name, hire_date, created_by, updated_by) VALUES (?, 'SW-031', '합성직원31', DATE '2026-11-02', ?, ?)",
            id, actor, actor)
        jdbc.update(
            """
            INSERT INTO hrq.employee(id, emp_no, name, field, employment_type, status, hired_on, created_by, updated_by)
            VALUES (?, 'SW-031', '합성직원31', 'OTHER', 'FULLTIME', 'ACTIVE', DATE '2026-11-02', ?, ?)
            """.trimIndent(), id, actor, actor,
        )
        DevSeed.log("입력 화면 합성 시드: 장애 정보 수정 1 · 임금 정정 1 · 새 직원 SW-031")
    }

    private fun id(no: String): UUID? =
        jdbc.queryForList("SELECT id FROM hrq.employee WHERE emp_no = ?", UUID::class.java, no).firstOrNull()
}
