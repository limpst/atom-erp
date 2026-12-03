package com.atomeng.devserver

import com.atomeng.erp.hrq.application.DisabilityProfileService
import com.atomeng.erp.hrq.domain.workplace.StandardWorkplaceMetrics.Severity
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID
import org.springframework.context.ApplicationContext
import org.springframework.jdbc.core.JdbcTemplate

/**
 * 개발 서버 시드 — 표준사업장 고용 지표 화면(/hrq/standard-workplace)에 숫자가 보이게 하는 합성 데이터(2026-12-03).
 * 합성 직원 30명(SW-001 ~ SW-030, 이름 "합성직원NN" — 실제 개인정보 아님) + 장애 정보 12명(중증 6 · 경증 6, 암호화 저장 API 로) +
 * 모든 HRQ 직원의 최근 12개월 월 임금. 경증 1명은 이번 달 시간급이 최저임금 미만(FAIL 예시), 비장애 1명은 월 50시간 단시간(상시근로자 제외 예시).
 * HTTP 가 아니라 서버 빈(DisabilityProfileService · JdbcTemplate)으로 넣는다 — 장애 정보 · 임금 쓰기 API 가 아직 없다.
 */
class DevSeedWorkplace(ctx: ApplicationContext) {

    private val jdbc = ctx.getBean(JdbcTemplate::class.java)
    private val profiles = ctx.getBean(DisabilityProfileService::class.java)

    fun run() {
        if ((jdbc.queryForObject("SELECT count(*) FROM hrq.employee WHERE emp_no = 'SW-001'", Int::class.javaObjectType) ?: 0) > 0) {
            return
        }
        val actor = DevSeed.ADMIN
        val ids = ArrayList<UUID>()
        for (i in 1..30) {
            val id = DevSeed.user(5000 + i)
            val no = "SW-%03d".format(i)
            val name = "합성직원%02d".format(i)
            jdbc.update("INSERT INTO core.employee(id, emp_no, name, hire_date, created_by, updated_by) VALUES (?, ?, ?, DATE '2024-01-02', ?, ?)",
                id, no, name, actor, actor)
            jdbc.update(
                """
                INSERT INTO hrq.employee(id, emp_no, name, field, employment_type, status, hired_on, created_by, updated_by)
                VALUES (?, ?, ?, 'OTHER', ?, 'ACTIVE', DATE '2024-01-02', ?, ?)
                """.trimIndent(), id, no, name, if (i == 30) "PARTTIME" else "FULLTIME", actor, actor,
            )
            ids.add(id)
        }
        for (i in 0 until 12) {
            profiles.upsert(ids[i], if (i < 6) Severity.SEVERE else Severity.MILD, LocalDate.of(2023, 6, 1), null, actor)
        }
        val now = YearMonth.now(ZoneId.of("Asia/Seoul"))
        val ymf = DateTimeFormatter.ofPattern("yyyyMM")
        val everyone = jdbc.queryForList("SELECT id FROM hrq.employee WHERE deleted_at IS NULL", UUID::class.java)
        for (back in 0L until 12L) {
            val ym = now.minusMonths(back)
            for ((k, id) in everyone.withIndex()) {
                val belowThisMonth = back == 0L && id == ids[11]          // 경증 1명, 이번 달 2,090,000원 ÷ 209시간 = 10,000원
                val partTime = id == ids[29]                                // 월 50시간 단시간
                val hours = if (partTime) 50 else 209
                val amount = when {
                    belowThisMonth -> 2_090_000L
                    partTime -> 560_000L
                    else -> 2_300_000L + (k % 7) * 50_000L
                }
                jdbc.update(
                    """
                    INSERT INTO hrq.wage_month(employee_id, year_month, paid_amount, paid_hours, min_wage_exempt, created_by)
                    VALUES (?, ?, ?, ?, false, ?) ON CONFLICT DO NOTHING
                    """.trimIndent(), id, ym.format(ymf), amount, hours, actor,
                )
            }
        }
        DevSeed.log("표준사업장 합성 시드: 직원 30 · 장애 정보 12(암호화) · 월 임금 12개월 × ${everyone.size}명")
    }
}
