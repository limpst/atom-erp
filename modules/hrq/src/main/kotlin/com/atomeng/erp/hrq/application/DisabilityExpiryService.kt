package com.atomeng.erp.hrq.application

import com.atomeng.common.core.error.DomainException
import java.sql.Date
import java.time.Clock
import java.time.LocalDate
import org.springframework.beans.factory.annotation.Value
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 장애 인정 만료 임박 집계 (묶음 AA 2026-12-04, V0087) — "내 할 일" 배지 전용.
 *
 * 인정 끝(valid_to)이 오늘 ~ 오늘 + days 일(양 끝 포함)인 현재 장애 정보 행 **건수만** 센다. 삭제된 직원은 뺀다
 * (개인별 명단 `GET /hrq/disability-profiles` 와 같은 대상). 장애 정도 암호문은 읽지 않는다 — 인정 끝 날짜는 설계상 평문이다.
 * 직원 id · 사번 · 이름 · 날짜 목록은 돌려주지 않는다. 그래서 VIEW_PII 감사 대상이 아니다(표준사업장 지표와 같은 집계 규칙).
 *
 * 기준 일수 기본값: `atom.hrq.disability.expiring-days`(30). 요청 `days` 는 1 ~ [MAX_DAYS] 만.
 */
@Service
class DisabilityExpiryService(
    private val jdbc: JdbcTemplate,
    private val clock: Clock,
    @Value("\${atom.hrq.disability.expiring-days:30}") private val defaultDays: Int,
) {

    /** 집계 결과 — asOf(오늘, Asia/Seoul) · days · until(= asOf + days) · count */
    @JvmRecord
    data class ExpiringSummary(val asOf: LocalDate, val days: Int, val until: LocalDate, val count: Int)

    @Transactional(readOnly = true)
    fun summary(days: Int?): ExpiringSummary {
        val d = window(days, defaultDays)
        val today = HrqErrors.today(clock)
        val until = today.plusDays(d.toLong())
        val n = jdbc.queryForObject(
            """
            SELECT count(*) FROM hrq.disability_profile p JOIN hrq.employee e ON e.id = p.employee_id
             WHERE e.deleted_at IS NULL AND p.valid_to IS NOT NULL AND p.valid_to BETWEEN ? AND ?
            """.trimIndent(),
            Int::class.javaObjectType, Date.valueOf(today), Date.valueOf(until),
        ) ?: 0
        return ExpiringSummary(today, d, until, n)
    }

    companion object {
        /** 요청 일수 상한 — 1년 남짓. 더 긴 창은 명단 화면에서 본다 */
        const val MAX_DAYS: Int = 366

        /** 요청 값(없으면 설정 기본값)을 검사한다. 범위 밖이면 422 HRQ-422-001 */
        @JvmStatic
        fun window(days: Int?, defaultDays: Int): Int {
            val d = days ?: defaultDays
            if (d < 1 || d > MAX_DAYS) {
                throw DomainException(HrqErrors.INVALID, "days 는 1 ~ $MAX_DAYS 사이: $d")
            }
            return d
        }
    }
}
