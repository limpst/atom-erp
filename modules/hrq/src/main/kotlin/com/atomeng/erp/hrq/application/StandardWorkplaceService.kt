package com.atomeng.erp.hrq.application

import com.atomeng.common.core.error.DomainException
import com.atomeng.common.core.pii.Pii
import com.atomeng.common.core.pii.PiiMasking
import com.atomeng.erp.hrq.domain.workplace.StandardWorkplaceMetrics
import com.atomeng.erp.hrq.domain.workplace.StandardWorkplaceMetrics.RuleValue
import com.atomeng.erp.hrq.domain.workplace.StandardWorkplaceMetrics.Severity
import com.atomeng.erp.hrq.domain.workplace.StandardWorkplaceMetrics.Staff
import com.atomeng.erp.hrq.domain.workplace.StandardWorkplaceMetrics.Wage
import java.math.BigDecimal
import java.sql.Date
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.util.UUID
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 장애인 표준사업장 인증 유지 지표(월별) — hrq 직원 대장 · 장애 정보(V0069) · 월 임금으로 계산한다.
 * 재직자 = 그 달 말일에 입사했고 퇴사하지 않은 직원. 상시근로자는 그중 월 60시간 미만(중증 제외)을 뺀 수(법 제2조제5호 · 시행령 제5조,
 * ⚠️ 표준사업장 전용 산정식은 원문에서 못 찾음 — docs/STANDARD_WORKPLACE_RULES.md).
 * 장애 정도는 암호문(V0071)이라 [DisabilityProfileService] 로 한 번 읽어(복호화) 서버 안에서 세기만 한다.
 * 집계 지표는 개인 식별 정보를 돌려주지 않는다. 개인별 명단은 이름을 가리고(홍*동) 컨트롤러가 VIEW_PII 감사를 남긴다.
 */
@Service
class StandardWorkplaceService(
    private val jdbc: JdbcTemplate,
    private val clock: Clock,
    private val disability: DisabilityProfileService,
) {

    /** 개인별 명단 한 줄(이름 가림). 감사 로그에는 @Pii 로 다시 가린 값만 남는다 */
    @JvmRecord
    data class RosterRow(
        val employeeId: UUID,
        val empNo: String,
        @Pii(Pii.Kind.NAME) val maskedName: String?,
        @Pii val disabled: Boolean,
        @Pii val severity: String?,
        val hourlyWage: BigDecimal?,
        val minWageExempt: Boolean,
        val minWageStatus: String,
    )

    @JvmRecord
    data class Roster(val yearMonth: String, val minWageHourly: BigDecimal?, val rows: List<RosterRow>)

    /** 월별 지표 from..to(YYYYMM, 최대 24개월). 비우면 최근 12개월(이번 달 포함) */
    @Transactional(readOnly = true)
    fun metrics(fromYm: String?, toYm: String?): Map<String, Any?> {
        val today = HrqErrors.today(clock)
        val to = if (toYm.isNullOrEmpty()) YearMonth.from(today) else HrqErrors.parseYm(toYm)
        val from = if (fromYm.isNullOrEmpty()) to.minusMonths(11) else HrqErrors.parseYm(fromYm)
        if (from.isAfter(to)) {
            throw DomainException(HrqErrors.INVALID, "from 은 to 보다 앞이어야 합니다")
        }
        if (ChronoUnit.MONTHS.between(from, to) >= MAX_MONTHS) {
            throw DomainException(HrqErrors.INVALID, "한 번에 ${MAX_MONTHS}개월까지")
        }
        val months = ArrayList<Map<String, Any?>>()
        val profiles = disability.all()
        var m = from
        while (!m.isAfter(to)) {
            months.add(monthView(m, profiles))
            m = m.plusMonths(1)
        }
        val out = LinkedHashMap<String, Any?>()
        out["from"] = HrqErrors.ym(from)
        out["to"] = HrqErrors.ym(to)
        out["months"] = months
        out["rules"] = rules()
        out["basis"] = "MONTH_END_HEADCOUNT_60H"   // 월말 재직 · 월 60시간 미만(중증 제외) 제외(⚠️ 표준사업장 상시근로자 산정식 사람 확인)
        return out
    }

    /** 규칙 행 전부(시행일 순) — verified=false 는 화면에서 "⚠️ 확인 필요" */
    fun rules(): List<Map<String, Any?>> = jdbc.queryForList(
        """
        SELECT code, effective_from, headcount_min, headcount_max, value, plus_persons, unit, verified, source_note,
               article, source_url, checked_on
          FROM hrq.standard_workplace_rule ORDER BY code, effective_from, headcount_min
        """.trimIndent(),
    ).map { r ->
        linkedMapOf<String, Any?>(
            "code" to r["code"], "effectiveFrom" to (r["effective_from"] as Date).toLocalDate().toString(),
            "headcountMin" to r["headcount_min"], "headcountMax" to r["headcount_max"],
            "value" to (r["value"] as BigDecimal).stripTrailingZeros().toPlainString(), "plusPersons" to r["plus_persons"],
            "unit" to r["unit"], "verified" to r["verified"], "sourceNote" to r["source_note"],
            "article" to r["article"], "sourceUrl" to r["source_url"],
            "checkedOn" to (r["checked_on"] as Date?)?.toLocalDate()?.toString(),
        )
    }

    /** 개인별 명단(그 달 말일 재직자) — 이름 가림 · 장애 정도 · 시간당 임금 */
    @Transactional(readOnly = true)
    fun roster(ym: String?): Roster {
        val month = if (ym.isNullOrEmpty()) YearMonth.from(HrqErrors.today(clock)) else HrqErrors.parseYm(ym)
        val minWage = rule("MIN_WAGE_HOURLY", month.atEndOfMonth())?.value
        val rows = staffRows(month, disability.all()).map { r ->
            val wage = r.wage
            val hourly = if (wage == null) null else StandardWorkplaceMetrics.hourly(wage)
            val status = when {
                wage == null -> "UNKNOWN"
                wage.exempt -> "EXEMPT"
                minWage == null -> "UNKNOWN"
                hourly!! < minWage -> "FAIL"
                else -> "PASS"
            }
            RosterRow(r.id, r.empNo, PiiMasking.mask(Pii.Kind.NAME, r.name), r.severity != null, r.severity?.name, hourly,
                wage?.exempt ?: false, status)
        }
        return Roster(HrqErrors.ym(month), minWage, rows)
    }

    // ------------------------------------------------------------------ 내부

    private class Row(val id: UUID, val empNo: String, val name: String, val severity: Severity?, val wage: Wage?)

    private fun monthView(m: YearMonth, profiles: Map<UUID, DisabilityProfileService.Profile>): Map<String, Any?> {
        val end = m.atEndOfMonth()
        val staff = staffRows(m, profiles).map { Staff(it.severity, it.wage) }
        val rules = StandardWorkplaceMetrics.Rules(
            rule("MIN_DISABLED_COUNT", end), rule("MIN_DISABLED_RATIO", end), rule("MIN_SEVERE_SHARE", end),
            rule("MIN_WAGE_HOURLY", end), severeTiers(end),
        )
        val r = StandardWorkplaceMetrics.compute(staff, rules)
        val v = LinkedHashMap<String, Any?>()
        v["yearMonth"] = HrqErrors.ym(m)
        v["headcount"] = r.headcount
        v["excludedShortHours"] = r.excludedShortHours
        v["disabledCount"] = r.disabledCount
        v["severeCount"] = r.severeCount
        v["disabledRatio"] = r.disabledRatio
        v["severeShare"] = r.severeShare
        v["wageChecked"] = r.wageChecked
        v["wageMissing"] = r.wageMissing
        v["wageBelowMinimum"] = r.wageBelowMinimum
        v["wageExempt"] = r.wageExempt
        v["checks"] = r.checks.map { c ->
            linkedMapOf<String, Any?>("code" to c.code, "actual" to c.actual, "threshold" to c.threshold?.stripTrailingZeros()?.toPlainString(),
                "status" to c.status.name, "verified" to c.verified, "required" to c.required)
        }
        v["overall"] = r.overall.name
        v["allRulesVerified"] = r.allRulesVerified
        return v
    }

    private fun rule(code: String, asOf: LocalDate): RuleValue? = jdbc.query(
        """
        SELECT value, verified FROM hrq.standard_workplace_rule
         WHERE code = ? AND effective_from <= ? ORDER BY effective_from DESC LIMIT 1
        """.trimIndent(),
        RowMapper { rs, _ -> RuleValue(rs.getBigDecimal("value"), rs.getBoolean("verified")) }, code, Date.valueOf(asOf),
    ).firstOrNull()

    /** 그 달 유효한 중증 요건 구간(가장 늦은 시행일의 구간 행 전부) */
    private fun severeTiers(asOf: LocalDate): List<StandardWorkplaceMetrics.SevereTier> = jdbc.query(
        """
        SELECT headcount_min, headcount_max, value, plus_persons, verified FROM hrq.standard_workplace_rule
         WHERE code = 'MIN_SEVERE_COUNT_RATIO'
           AND effective_from = (SELECT max(effective_from) FROM hrq.standard_workplace_rule
                                  WHERE code = 'MIN_SEVERE_COUNT_RATIO' AND effective_from <= ?)
         ORDER BY headcount_min
        """.trimIndent(),
        RowMapper { rs, _ ->
            val max = rs.getInt("headcount_max")
            val maxOrNull = if (rs.wasNull()) null else max
            StandardWorkplaceMetrics.SevereTier(
                rs.getInt("headcount_min"), maxOrNull, rs.getBigDecimal("value"),
                rs.getInt("plus_persons"), rs.getBoolean("verified"),
            )
        },
        Date.valueOf(asOf),
    )

    private fun staffRows(m: YearMonth, profiles: Map<UUID, DisabilityProfileService.Profile>): List<Row> {
        val endDay = m.atEndOfMonth()
        val end = Date.valueOf(endDay)
        return jdbc.query(
            """
            SELECT e.id, e.emp_no, e.name, w.paid_amount, w.paid_hours, w.min_wage_exempt
              FROM hrq.employee e
              LEFT JOIN hrq.wage_month w ON w.employee_id = e.id AND w.year_month = ?
             WHERE e.deleted_at IS NULL AND e.hired_on <= ? AND (e.resigned_on IS NULL OR e.resigned_on > ?)
             ORDER BY e.emp_no
            """.trimIndent(),
            RowMapper { rs, _ ->
                val id = rs.getObject("id", UUID::class.java)
                val p = profiles[id]
                val amount = rs.getBigDecimal("paid_amount")
                Row(
                    id, rs.getString("emp_no"), rs.getString("name"),
                    if (p != null && p.activeOn(endDay)) p.severity else null,
                    if (amount == null) null else Wage(amount, rs.getBigDecimal("paid_hours"), rs.getBoolean("min_wage_exempt")),
                )
            },
            HrqErrors.ym(m), end, end,
        )
    }

    private companion object {
        const val MAX_MONTHS = 24L
    }
}
