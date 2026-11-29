package com.atomeng.erp.hrq.application

import com.atomeng.common.core.error.DomainException
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** HRQ 오류 코드·공통 도우미 */
object HrqErrors {

    const val NOT_FOUND = "HRQ-404-001"
    /** 마감 월 수정·정정 (BR-HRQ-009·014, TC-HRQ-007·012) */
    const val MONTH_CLOSED = "HRQ-409-001"
    const val INVALID_STATE = "HRQ-409-002"
    const val MONTH_ALREADY_CLOSED = "HRQ-409-003"
    const val UNAPPROVED_EXIST = "HRQ-409-004"
    const val INVALID = "HRQ-422-001"
    /** HRQ-01: 타임시트 승인은 그 프로젝트의 책임기술자(RESP)만 — EXEC · ADMIN 은 사유와 함께 대리 승인 */
    const val NOT_PROJECT_RESPONSIBLE = "HRQ-403-001"
    /** HRQ-01 · HRQ-02 · HRQ-06: 본인 타임시트 승인 · 본인 자격 승인/반려 · 본인 등급 변경 금지(역할과 무관) */
    const val SELF_APPROVAL = "HRQ-403-002"
    /** HRQ-01: 대리 승인(EXEC · ADMIN) 사유 필수(5자 이상) */
    const val DELEGATION_REASON_REQUIRED = "HRQ-422-002"
    /** HRQ-03: 근무일에 투입(core.project_member)되지 않은 프로젝트 */
    const val NOT_ASSIGNED = "HRQ-422-003"
    /** HRQ-03: 하루 합계 24시간 초과(프로젝트 합산) */
    const val DAY_LIMIT = "HRQ-422-004"

    internal val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")
    private val YM: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMM")
    private val YM_FORMAT = Regex("^\\d{4}(0[1-9]|1[0-2])$")

    internal fun today(clock: Clock): LocalDate = LocalDate.now(clock.withZone(SEOUL))

    internal fun ym(d: LocalDate): String = YearMonth.from(d).format(YM)

    internal fun parseYm(ym: String?): YearMonth {
        if (ym == null || !YM_FORMAT.matches(ym)) {
            throw DomainException(INVALID, "연월은 YYYYMM 형식: $ym")
        }
        return YearMonth.parse(ym, YM)
    }

    internal fun ym(m: YearMonth): String = m.format(YM)
}
