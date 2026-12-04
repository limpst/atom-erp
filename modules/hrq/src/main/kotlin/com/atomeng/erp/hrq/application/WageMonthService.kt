package com.atomeng.erp.hrq.application

import com.atomeng.common.core.error.DomainException
import com.atomeng.common.core.pii.Pii
import com.atomeng.common.core.pii.PiiMasking
import com.atomeng.erp.hrq.domain.workplace.StandardWorkplaceMetrics
import java.math.BigDecimal
import java.sql.Date
import java.time.Clock
import java.time.Instant
import java.time.YearMonth
import java.util.UUID
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 월 임금 입력(V0069 hrq.wage_month + V0079 이력) — 표준사업장 최저임금 판정 자료(BR-HRQ-010). 더존 연동 전 수기 · CSV.
 *
 * - 등록: 그 직원 · 그 달 행이 없을 때만(revision 1). 있으면 409 HRQ-409-005 → 정정.
 * - 정정: 현재 값을 바꾸고 `wage_month_revision` 에 새 revision(사유 필수)을 남긴다. 이력 행은 지우거나 바꿀 수 없다(트리거).
 * - 최저임금 적용 제외 인가(최저임금법 제7조)면 인가 근거(exemptBasis) 필수. 인가자도 표준사업장 최저임금 판정에 넣는다
 *   (사용자 결정 2026-12-03 "포함 유지" — StandardWorkplaceMetrics 는 인가자 수만 따로 센다).
 * - 아직 오지 않은 달은 받지 않는다(서울 기준 이번 달까지).
 */
@Service
class WageMonthService(private val jdbc: JdbcTemplate, private val clock: Clock) {

    data class Input(
        val paidAmount: BigDecimal,
        val paidHours: BigDecimal,
        val minWageExempt: Boolean,
        val exemptBasis: String?,
        val basisNote: String?,
    )

    enum class Source { MANUAL, CSV }

    @JvmRecord
    data class WageRow(
        val employeeId: UUID,
        val empNo: String,
        @Pii(Pii.Kind.NAME) val maskedName: String?,
        val yearMonth: String,
        val paidAmount: BigDecimal?,
        val paidHours: BigDecimal?,
        val hourlyWage: BigDecimal?,
        val minWageExempt: Boolean,
        val exemptBasis: String?,
        val basisNote: String?,
        val revision: Int?,
        val updatedAt: Instant?,
    )

    @JvmRecord
    data class Revision(
        val revision: Int,
        val paidAmount: BigDecimal,
        val paidHours: BigDecimal,
        val minWageExempt: Boolean,
        val exemptBasis: String?,
        val basisNote: String?,
        val reason: String?,
        val source: String,
        val recordedAt: Instant?,
        val recordedBy: UUID,
    )

    /** 그 달 말일 재직자 전원 + 그 달 임금(없으면 값 null) */
    @Transactional(readOnly = true)
    fun month(ym: String?): List<WageRow> {
        val m = if (ym.isNullOrEmpty()) YearMonth.from(HrqErrors.today(clock)) else HrqErrors.parseYm(ym)
        val end = Date.valueOf(m.atEndOfMonth())
        val start = Date.valueOf(m.atDay(1))
        return jdbc.query(
            """
            SELECT e.id, e.emp_no, e.name, w.paid_amount, w.paid_hours, w.min_wage_exempt, w.exempt_basis, w.basis_note, w.revision,
                   coalesce(w.updated_at, w.created_at) AS changed_at
              FROM hrq.employee e
              LEFT JOIN hrq.wage_month w ON w.employee_id = e.id AND w.year_month = ?
             WHERE e.deleted_at IS NULL AND e.hired_on <= ? AND (e.resigned_on IS NULL OR e.resigned_on >= ?)
             ORDER BY e.emp_no
            """.trimIndent(),
            RowMapper { rs, _ ->
                val amount = rs.getBigDecimal("paid_amount")
                val hours = rs.getBigDecimal("paid_hours")
                val exempt = rs.getBoolean("min_wage_exempt")
                val rev = rs.getInt("revision")
                WageRow(
                    rs.getObject("id", UUID::class.java), rs.getString("emp_no"), PiiMasking.mask(Pii.Kind.NAME, rs.getString("name")),
                    HrqErrors.ym(m), amount, hours,
                    if (amount == null || hours == null) null else StandardWorkplaceMetrics.hourly(StandardWorkplaceMetrics.Wage(amount, hours, exempt)),
                    exempt, rs.getString("exempt_basis"), rs.getString("basis_note"), if (amount == null) null else rev,
                    rs.getTimestamp("changed_at")?.toInstant(),
                )
            },
            HrqErrors.ym(m), end, start,
        )
    }

    /** 이력(최신 revision 먼저) */
    @Transactional(readOnly = true)
    fun revisions(employeeId: UUID, ym: String): List<Revision> {
        HrqErrors.parseYm(ym)
        return jdbc.query(
            """
            SELECT revision, paid_amount, paid_hours, min_wage_exempt, exempt_basis, basis_note, reason, source, recorded_at, recorded_by
              FROM hrq.wage_month_revision WHERE employee_id = ? AND year_month = ? ORDER BY revision DESC
            """.trimIndent(),
            RowMapper { rs, _ ->
                Revision(rs.getInt("revision"), rs.getBigDecimal("paid_amount"), rs.getBigDecimal("paid_hours"),
                    rs.getBoolean("min_wage_exempt"), rs.getString("exempt_basis"), rs.getString("basis_note"), rs.getString("reason"),
                    rs.getString("source"), rs.getTimestamp("recorded_at")?.toInstant(), rs.getObject("recorded_by", UUID::class.java))
            },
            employeeId, ym,
        )
    }

    /** 현재 revision(없으면 null) — CSV 미리보기 판정용 */
    @Transactional(readOnly = true)
    fun current(employeeId: UUID, ym: String): Pair<Int, Input>? = jdbc.query(
        """
        SELECT revision, paid_amount, paid_hours, min_wage_exempt, exempt_basis, basis_note
          FROM hrq.wage_month WHERE employee_id = ? AND year_month = ?
        """.trimIndent(),
        RowMapper { rs, _ ->
            rs.getInt("revision") to Input(rs.getBigDecimal("paid_amount"), rs.getBigDecimal("paid_hours"), rs.getBoolean("min_wage_exempt"),
                rs.getString("exempt_basis"), rs.getString("basis_note"))
        },
        employeeId, ym,
    ).firstOrNull()

    @Transactional
    fun register(employeeId: UUID, ym: String, input: Input, by: UUID, source: Source = Source.MANUAL, importBatchId: UUID? = null): Revision {
        validate(employeeId, ym, input)
        val inserted = jdbc.update(
            """
            INSERT INTO hrq.wage_month(employee_id, year_month, paid_amount, paid_hours, min_wage_exempt, exempt_basis, basis_note,
                                       revision, created_by)
            VALUES (?, ?, ?, ?, ?, ?, ?, 1, ?) ON CONFLICT (employee_id, year_month) DO NOTHING
            """.trimIndent(),
            employeeId, ym, input.paidAmount, input.paidHours, input.minWageExempt, input.exemptBasis, input.basisNote, by,
        )
        if (inserted == 0) {
            throw DomainException(HrqInputErrors.ALREADY_EXISTS, "그 달 임금이 이미 있습니다 — 정정을 쓰세요")
        }
        appendRevision(employeeId, ym, 1, input, null, source.name, importBatchId, by)
        return revisions(employeeId, ym).first()
    }

    /** 정정 — 새 revision(사유 필수). [expectedRevision] 이 있으면 낙관적 잠금 */
    @Transactional
    fun correct(
        employeeId: UUID,
        ym: String,
        expectedRevision: Int?,
        input: Input,
        reason: String?,
        by: UUID,
        source: Source = Source.MANUAL,
        importBatchId: UUID? = null,
    ): Revision {
        validate(employeeId, ym, input)
        val r = reason?.trim().orEmpty()
        if (r.length < 2 || r.length > 500) {
            throw DomainException(HrqErrors.INVALID, "정정 사유를 2~500자로 적어 주세요")
        }
        val revision = jdbc.query(
            "SELECT revision FROM hrq.wage_month WHERE employee_id = ? AND year_month = ? FOR UPDATE",
            RowMapper { rs, _ -> rs.getInt("revision") },
            employeeId, ym,
        ).firstOrNull() ?: throw DomainException(HrqErrors.NOT_FOUND, "그 달 임금이 없습니다 — 먼저 등록하세요")
        if (expectedRevision != null && expectedRevision != revision) {
            throw DomainException(HrqInputErrors.STALE_REVISION, "다른 사용자가 먼저 고쳤습니다(현재 revision $revision)")
                .with("currentRevision", revision)
        }
        // V0079 뒤 직접 SQL 로 들어온 행(이력 없음) — 현재 값을 BASELINE 으로 먼저 남긴다
        val has = (jdbc.queryForObject(
            "SELECT count(*) FROM hrq.wage_month_revision WHERE employee_id = ? AND year_month = ? AND revision = ?",
            Int::class.javaObjectType, employeeId, ym, revision,
        ) ?: 0) > 0
        if (!has) {
            jdbc.update(
                """
                INSERT INTO hrq.wage_month_revision(employee_id, year_month, revision, paid_amount, paid_hours, min_wage_exempt, source,
                                                    recorded_at, recorded_by)
                SELECT employee_id, year_month, revision, paid_amount, paid_hours, min_wage_exempt, 'BASELINE', created_at, created_by
                  FROM hrq.wage_month WHERE employee_id = ? AND year_month = ?
                """.trimIndent(),
                employeeId, ym,
            )
        }
        val next = revision + 1
        jdbc.update(
            """
            UPDATE hrq.wage_month SET paid_amount = ?, paid_hours = ?, min_wage_exempt = ?, exempt_basis = ?, basis_note = ?, revision = ?,
                   updated_at = now(), updated_by = ?
             WHERE employee_id = ? AND year_month = ?
            """.trimIndent(),
            input.paidAmount, input.paidHours, input.minWageExempt, input.exemptBasis, input.basisNote, next, by, employeeId, ym,
        )
        appendRevision(employeeId, ym, next, input, r, source.name, importBatchId, by)
        return revisions(employeeId, ym).first()
    }

    // ------------------------------------------------------------------ 내부

    private fun validate(employeeId: UUID, ym: String, input: Input) {
        val m = HrqErrors.parseYm(ym)
        if (m.isAfter(YearMonth.from(HrqErrors.today(clock)))) {
            throw DomainException(HrqErrors.INVALID, "아직 오지 않은 달입니다: $ym")
        }
        val exists = (jdbc.queryForObject("SELECT count(*) FROM hrq.employee WHERE id = ? AND deleted_at IS NULL",
            Int::class.javaObjectType, employeeId) ?: 0) > 0
        if (!exists) {
            throw DomainException(HrqErrors.NOT_FOUND, "직원 없음: $employeeId")
        }
        if (input.paidAmount.signum() < 0 || input.paidAmount.stripTrailingZeros().scale() > 0 || input.paidAmount > MAX_AMOUNT) {
            throw DomainException(HrqErrors.INVALID, "지급액은 0 이상 정수(원)")
        }
        if (input.paidHours.signum() <= 0 || input.paidHours > MAX_HOURS || input.paidHours.stripTrailingZeros().scale() > 1) {
            throw DomainException(HrqErrors.INVALID, "근로시간은 0 초과 744 이하, 소수 1자리")
        }
        if (input.minWageExempt && input.exemptBasis.isNullOrBlank()) {
            throw DomainException(HrqErrors.INVALID, "최저임금 적용 제외 인가면 인가 근거(인가 번호 · 일자)를 적어 주세요")
        }
    }

    private fun appendRevision(
        employeeId: UUID, ym: String, revision: Int, input: Input, reason: String?, source: String, importBatchId: UUID?, by: UUID,
    ) {
        jdbc.update(
            """
            INSERT INTO hrq.wage_month_revision(employee_id, year_month, revision, paid_amount, paid_hours, min_wage_exempt, exempt_basis,
                                                basis_note, reason, source, import_batch_id, recorded_by)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent(),
            employeeId, ym, revision, input.paidAmount, input.paidHours, input.minWageExempt, input.exemptBasis, input.basisNote, reason,
            source, importBatchId, by,
        )
    }

    private companion object {
        val MAX_AMOUNT = BigDecimal("9999999999999")
        val MAX_HOURS = BigDecimal("744")
    }
}
