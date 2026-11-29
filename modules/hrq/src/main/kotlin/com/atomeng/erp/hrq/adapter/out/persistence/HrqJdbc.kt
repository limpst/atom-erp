package com.atomeng.erp.hrq.adapter.out.persistence

import com.atomeng.common.core.UuidV7
import com.atomeng.erp.hrq.domain.compliance.ComplianceEngine.Grade
import com.atomeng.erp.hrq.domain.compliance.ComplianceEngine.Rule
import com.atomeng.erp.hrq.domain.compliance.ComplianceEngine.Staff
import java.math.BigDecimal
import java.sql.Date
import java.sql.ResultSet
import java.sql.Timestamp
import java.time.Instant
import java.time.LocalDate
import java.util.Optional
import java.util.UUID
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowCallbackHandler
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Repository

/** hrq 스키마 JDBC 저장소 (이력·리비전 테이블은 JPA 대신 JDBC — 불변 행을 dirty checking 으로 건드리지 않게) */
@Repository
class HrqJdbc(private val jdbc: JdbcTemplate) {

    @JvmRecord
    data class EmployeeRow(
        val id: UUID,
        val empNo: String,
        val name: String,
        val field: String,
        val employmentType: String,
        val status: String,
        val registeredField: Boolean,
        val hiredOn: LocalDate,
        val resignPlannedOn: LocalDate?,
        val resignedOn: LocalDate?,
        val version: Long,
    )

    @JvmRecord
    data class GradeRow(val id: UUID, val grade: String, val validFrom: LocalDate, val validTo: LocalDate?)

    @JvmRecord
    data class CredentialRow(
        val id: UUID,
        val employeeId: UUID,
        val typeCode: String,
        val certNo: String?,
        val acquiredOn: LocalDate,
        val expiresOn: LocalDate?,
        val status: String,
    )

    /**
     * 타임시트 행. approvedBy · approvalMode(RESP · DELEGATED) · delegationReason 은 승인 이력 표시용(HRQ-01, V0039) —
     * 정정으로 바로 확정된 리비전은 approvalMode 가 없다(정정자 = approvedBy).
     */
    @JvmRecord
    data class TimesheetRow(
        val id: UUID,
        val employeeId: UUID,
        val projectId: UUID,
        val workDate: LocalDate,
        val workType: String,
        val hours: BigDecimal,
        val status: String,
        val timesheetKey: UUID,
        val revisionNo: Int,
        val supersedesId: UUID?,
        val correctionReason: String?,
        val postingPeriod: String?,
        val approvedBy: UUID?,
        val approvalMode: String?,
        val delegationReason: String?,
    ) {
        constructor(
            id: UUID, employeeId: UUID, projectId: UUID, workDate: LocalDate, workType: String,
            hours: BigDecimal, status: String, timesheetKey: UUID, revisionNo: Int, supersedesId: UUID?,
            correctionReason: String?, postingPeriod: String?,
        ) : this(
            id, employeeId, projectId, workDate, workType, hours, status, timesheetKey, revisionNo, supersedesId,
            correctionReason, postingPeriod, null, null, null,
        )
    }

    private val empRow = RowMapper { rs, _ ->
        EmployeeRow(
            rs.getObject("id", UUID::class.java), rs.getString("emp_no"), rs.getString("name"),
            rs.getString("field"), rs.getString("employment_type"), rs.getString("status"),
            rs.getBoolean("registered_field"), ldn(rs, "hired_on"), ld(rs, "resign_planned_on"),
            ld(rs, "resigned_on"), rs.getLong("version"),
        )
    }

    private val credRow = RowMapper { rs, _ ->
        CredentialRow(
            rs.getObject("id", UUID::class.java), rs.getObject("employee_id", UUID::class.java),
            rs.getString("type_code"), rs.getString("cert_no"), ldn(rs, "acquired_on"), ld(rs, "expires_on"),
            rs.getString("status"),
        )
    }

    private val tsRow = RowMapper { rs, _ ->
        TimesheetRow(
            rs.getObject("id", UUID::class.java), rs.getObject("employee_id", UUID::class.java),
            rs.getObject("project_id", UUID::class.java), ldn(rs, "work_date"), rs.getString("work_type"),
            rs.getBigDecimal("hours"), rs.getString("status"), rs.getObject("timesheet_key", UUID::class.java),
            rs.getInt("revision_no"), rs.getObject("supersedes_id", UUID::class.java), rs.getString("correction_reason"),
            rs.getString("posting_period"), rs.getObject("approved_by", UUID::class.java), rs.getString("approval_mode"),
            rs.getString("delegation_reason"),
        )
    }

    // ================================================================ employee
    fun insertEmployee(e: EmployeeRow, by: UUID?) {
        jdbc.update(
            """
            INSERT INTO hrq.employee(id, emp_no, name, field, employment_type, status, registered_field, hired_on,
                                     created_by, updated_by)
            VALUES (?, ?, ?, ?, ?, 'ACTIVE', ?, ?, ?, ?)""".trimIndent(),
            e.id, e.empNo, e.name, e.field, e.employmentType, e.registeredField, d(e.hiredOn), by, by,
        )
    }

    fun employee(id: UUID?): Optional<EmployeeRow> =
        jdbc.query("SELECT * FROM hrq.employee WHERE id = ? AND deleted_at IS NULL", empRow, id)
            .stream().findFirst()

    /** 배정·퇴사 등 직원 단위 직렬화 (03-IMPL Step 10: employee 행 락) */
    fun lockEmployee(id: UUID?): Optional<EmployeeRow> =
        jdbc.query("SELECT * FROM hrq.employee WHERE id = ? AND deleted_at IS NULL FOR UPDATE", empRow, id)
            .stream().findFirst()

    fun employees(field: String?): List<EmployeeRow> =
        jdbc.query(
            "SELECT * FROM hrq.employee WHERE deleted_at IS NULL AND (?::text IS NULL OR field = ?) " +
                "ORDER BY emp_no",
            empRow, field, field,
        )

    fun updateEmployeeStatus(id: UUID?, status: String?, resignPlannedOn: LocalDate?, resignedOn: LocalDate?, by: UUID?) {
        jdbc.update(
            """
            UPDATE hrq.employee SET status = ?, resign_planned_on = coalesce(?, resign_planned_on),
                   resigned_on = coalesce(?, resigned_on), updated_at = now(), updated_by = ?, version = version + 1
             WHERE id = ?""".trimIndent(),
            status, d(resignPlannedOn), d(resignedOn), by, id,
        )
    }

    fun insertTermination(empId: UUID?, resignedOn: LocalDate?, source: String?, eventId: UUID?): Boolean =
        jdbc.update(
            """
            INSERT INTO hrq.employee_termination(employee_id, resigned_on, source, event_id) VALUES (?, ?, ?, ?)
            ON CONFLICT DO NOTHING""".trimIndent(),
            empId, d(resignedOn), source, eventId,
        ) == 1

    fun setTerminationEvent(empId: UUID?, resignedOn: LocalDate?, eventId: UUID?) {
        jdbc.update(
            "UPDATE hrq.employee_termination SET event_id = ? WHERE employee_id = ? AND resigned_on = ?",
            eventId, empId, d(resignedOn),
        )
    }

    fun activeAllocations(empId: UUID?): List<UUID> =
        jdbc.queryForList(
            "SELECT id FROM hrq.allocation WHERE employee_id = ? AND status IN " +
                "('CONFIRMED','ACTIVE','PENDING_OVERRIDE') ORDER BY start_on",
            UUID::class.java, empId,
        )

    // ================================================================ grade
    fun grades(empId: UUID?): List<GradeRow> =
        jdbc.query(
            "SELECT * FROM hrq.grade_history WHERE employee_id = ? ORDER BY valid_from",
            RowMapper { rs, _ ->
                GradeRow(rs.getObject("id", UUID::class.java), rs.getString("grade"), ldn(rs, "valid_from"), ld(rs, "valid_to"))
            },
            empId,
        )

    fun gradeAt(empId: UUID?, at: LocalDate?): Optional<String> =
        jdbc.queryForList(
            """
            SELECT grade FROM hrq.grade_history WHERE employee_id = ? AND valid_from <= ?
               AND (valid_to IS NULL OR valid_to > ?)""".trimIndent(),
            String::class.java, empId, d(at), d(at),
        ).stream().findFirst()

    fun openGrade(empId: UUID?): Optional<GradeRow> =
        jdbc.query(
            "SELECT * FROM hrq.grade_history WHERE employee_id = ? AND valid_to IS NULL",
            RowMapper { rs, _ -> GradeRow(rs.getObject("id", UUID::class.java), rs.getString("grade"), ldn(rs, "valid_from"), null) },
            empId,
        ).stream().findFirst()

    fun closeGrade(gradeId: UUID?, validTo: LocalDate?) {
        jdbc.update("UPDATE hrq.grade_history SET valid_to = ? WHERE id = ?", d(validTo), gradeId)
    }

    fun insertGrade(empId: UUID?, grade: String?, from: LocalDate?, evidence: UUID?, by: UUID?): UUID {
        val id = UuidV7.next()
        jdbc.update(
            """
            INSERT INTO hrq.grade_history(id, employee_id, grade, valid_from, evidence_attachment_id, created_by)
            VALUES (?, ?, ?, ?, ?, ?)""".trimIndent(),
            id, empId, grade, d(from), evidence, by,
        )
        return id
    }

    // ================================================================ credential
    fun insertCredential(empId: UUID?, type: String?, certNo: String?, acquired: LocalDate?, expires: LocalDate?, by: UUID?): UUID {
        val id = UuidV7.next()
        jdbc.update(
            """
            INSERT INTO hrq.credential(id, employee_id, type_code, cert_no, acquired_on, expires_on, created_by, updated_by)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)""".trimIndent(),
            id, empId, type, certNo, d(acquired), d(expires), by, by,
        )
        return id
    }

    fun lockCredential(id: UUID?): Optional<CredentialRow> =
        jdbc.query("SELECT * FROM hrq.credential WHERE id = ? FOR UPDATE", credRow, id).stream().findFirst()

    fun credentials(empId: UUID?): List<CredentialRow> =
        jdbc.query("SELECT * FROM hrq.credential WHERE employee_id = ? ORDER BY acquired_on DESC", credRow, empId)

    /** 웹 목록(자격 승인 큐 · 만료 칩): 직원 · 자격 종류 이름 포함. employeeId 가 있으면 그 직원 것만 */
    fun credentialList(status: String?, employeeId: UUID?): List<Map<String, Any?>> =
        jdbc.queryForList(
            """
            SELECT c.id, c.employee_id, e.emp_no, e.name AS employee_name, c.type_code, t.name AS type_name,
                   t.has_expiry, c.cert_no, c.acquired_on, c.expires_on, c.status, c.reject_reason, c.approved_by,
                   c.approved_at, c.created_at
              FROM hrq.credential c JOIN hrq.employee e ON e.id = c.employee_id
              JOIN hrq.credential_type t ON t.code = c.type_code
             WHERE (?::text IS NULL OR c.status = ?) AND (?::uuid IS NULL OR c.employee_id = ?)
             ORDER BY (c.status = 'PENDING') DESC, c.expires_on NULLS LAST, e.emp_no""".trimIndent(),
            status, status, employeeId, employeeId,
        )

    fun setCredentialStatus(id: UUID?, status: String?, by: UUID?, rejectReason: String?, approved: Boolean) {
        jdbc.update(
            """
            UPDATE hrq.credential SET status = ?, reject_reason = coalesce(?, reject_reason),
                   approved_by = CASE WHEN ? THEN ? ELSE approved_by END,
                   approved_at = CASE WHEN ? THEN now() ELSE approved_at END,
                   updated_at = now(), updated_by = ?, version = version + 1 WHERE id = ?""".trimIndent(),
            status, rejectReason, approved, by, approved, by, id,
        )
    }

    fun supersedeOthers(empId: UUID?, type: String?, keepId: UUID?, by: UUID?): Int =
        jdbc.update(
            """
            UPDATE hrq.credential SET status = 'SUPERSEDED', updated_at = now(), updated_by = ?, version = version + 1
             WHERE employee_id = ? AND type_code = ? AND id <> ? AND status IN ('VALID','EXPIRING','EXPIRED')""".trimIndent(),
            by, empId, type, keepId,
        )

    /** VALID → EXPIRING (D-90 이내) */
    fun markExpiring(today: LocalDate?, days: Int): Int =
        jdbc.update(
            """
            UPDATE hrq.credential SET status = 'EXPIRING', updated_at = now(), version = version + 1
             WHERE status = 'VALID' AND expires_on IS NOT NULL AND expires_on - ?::date <= ?""".trimIndent(),
            d(today), days,
        )

    /** VALID|EXPIRING → EXPIRED (만료일 경과) — 전이된 행만 반환(이벤트 1회) */
    fun markExpired(today: LocalDate?): List<CredentialRow> =
        jdbc.query(
            """
            UPDATE hrq.credential SET status = 'EXPIRED', updated_at = now(), version = version + 1
             WHERE status IN ('VALID','EXPIRING') AND expires_on < ? RETURNING *""".trimIndent(),
            credRow, d(today),
        )

    fun expiringWithin(today: LocalDate?, maxDays: Int): List<CredentialRow> =
        jdbc.query(
            """
            SELECT * FROM hrq.credential WHERE status IN ('VALID','EXPIRING') AND expires_on IS NOT NULL
               AND expires_on >= ? AND expires_on - ?::date <= ?""".trimIndent(),
            credRow, d(today), d(today), maxDays,
        )

    fun insertNotificationIfAbsent(key: String?, recordId: UUID?, threshold: Int): Boolean =
        jdbc.update(
            """
            INSERT INTO hrq.notification_log(idempotency_key, record_id, threshold_days) VALUES (?, ?, ?)
            ON CONFLICT DO NOTHING""".trimIndent(),
            key, recordId, threshold,
        ) == 1

    // ================================================================ compliance
    fun registrationRules(at: LocalDate?): List<Rule> =
        jdbc.query(
            """
            SELECT * FROM hrq.registration_rule WHERE effective_from <= ? AND (effective_to IS NULL OR effective_to > ?)
             ORDER BY field, min_grade""".trimIndent(),
            RowMapper { rs, _ ->
                Rule(
                    rs.getObject("id", UUID::class.java), rs.getString("field"),
                    Grade.valueOf(rs.getString("min_grade")), rs.getInt("min_count"), rs.getString("required_credential"),
                    rs.getBoolean("count_leave"), rs.getBoolean("count_upward"), rs.getString("legal_reference"),
                )
            },
            d(at), d(at),
        )

    /**
     * 평가일 D 시점 인원 (BR-HRQ-006): 등록분야·상근, 입사 ≤ D, 퇴사(예정)일 당일까지 재직(그 다음날부터 제외).
     * 자격은 승인(VALID·EXPIRING)·D 시점 미만료만 인정(BR-HRQ-005: PENDING 미보유).
     */
    fun staffAt(at: LocalDate?): List<Staff> {
        val creds = HashMap<UUID, MutableSet<String>>()
        jdbc.query(
            """
            SELECT employee_id, type_code FROM hrq.credential
             WHERE status IN ('VALID','EXPIRING') AND acquired_on <= ? AND (expires_on IS NULL OR expires_on >= ?)""".trimIndent(),
            RowCallbackHandler { rs ->
                creds.computeIfAbsent(rs.getObject(1, UUID::class.java)) { HashSet() }.add(rs.getString(2))
            },
            d(at), d(at),
        )
        return jdbc.query(
            """
            SELECT e.id, e.emp_no, e.field, e.status,
                   (SELECT g.grade FROM hrq.grade_history g WHERE g.employee_id = e.id AND g.valid_from <= ?
                       AND (g.valid_to IS NULL OR g.valid_to > ?)) AS grade
              FROM hrq.employee e
             WHERE e.deleted_at IS NULL AND e.registered_field AND e.employment_type = 'FULLTIME'
               AND e.hired_on <= ?
               AND (e.resigned_on IS NULL OR e.resigned_on >= ?)
               AND (e.resign_planned_on IS NULL OR e.resign_planned_on >= ?)""".trimIndent(),
            RowMapper { rs, _ ->
                val id = rs.getObject("id", UUID::class.java)
                val g: String? = rs.getString("grade")
                Staff(
                    id, rs.getString("emp_no"), rs.getString("field"), if (g == null) null else Grade.valueOf(g),
                    "LEAVE" == rs.getString("status"), creds.getOrDefault(id, java.util.Set.of()),
                )
            },
            d(at), d(at), d(at), d(at), d(at),
        )
    }

    /** 변화점: 퇴사(예정)일 다음날, 자격 만료 다음날, 규칙 시행일, 등급 변경일 */
    fun changePoints(from: LocalDate?, to: LocalDate?): List<LocalDate> =
        jdbc.queryForList(
            """
            SELECT DISTINCT d FROM (
              SELECT resign_planned_on + 1 AS d FROM hrq.employee WHERE resign_planned_on IS NOT NULL
              UNION SELECT resigned_on + 1 FROM hrq.employee WHERE resigned_on IS NOT NULL
              UNION SELECT expires_on + 1 FROM hrq.credential WHERE status IN ('VALID','EXPIRING') AND expires_on IS NOT NULL
              UNION SELECT effective_from FROM hrq.registration_rule
              UNION SELECT effective_to FROM hrq.registration_rule WHERE effective_to IS NOT NULL
              UNION SELECT valid_from FROM hrq.grade_history
              UNION SELECT hired_on FROM hrq.employee) t
             WHERE d > ? AND d <= ? ORDER BY d""".trimIndent(),
            LocalDate::class.java, d(from), d(to),
        )

    // ================================================================ timesheet
    fun insertTimesheet(t: TimesheetRow, by: UUID?, approvedBy: UUID?) {
        jdbc.update(
            """
            INSERT INTO hrq.timesheet_entry(id, employee_id, project_id, work_date, work_type, hours, status,
                timesheet_key, revision_no, supersedes_id, correction_reason, posting_period, approved_by, approved_at,
                created_by, updated_by)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CASE WHEN ?::uuid IS NULL THEN NULL ELSE now() END, ?, ?)""".trimIndent(),
            t.id, t.employeeId, t.projectId, d(t.workDate), t.workType, t.hours, t.status,
            t.timesheetKey, t.revisionNo, t.supersedesId, t.correctionReason, t.postingPeriod, approvedBy,
            approvedBy, by, by,
        )
    }

    fun deleteOpenEntries(empId: UUID?, from: LocalDate?, to: LocalDate?): Int =
        // 정정 리비전(revision_no > 1, 재승인 대기 SUBMITTED)은 주간 저장으로 지우지 않는다(HRQ-02)
        jdbc.update(
            "DELETE FROM hrq.timesheet_entry WHERE employee_id = ? AND work_date BETWEEN ? AND ? " +
                "AND status IN ('DRAFT','SUBMITTED') AND revision_no = 1",
            empId, d(from), d(to),
        )

    /**
     * 하루 합계(시간) — 주간 저장으로 교체되지 않는 행만: SUPERSEDED 제외, 최초 리비전의 DRAFT · SUBMITTED 제외
     * (확정 행 · 재승인 대기 정정 리비전은 포함). HRQ-03 하루 24h 상한.
     */
    fun retainedHoursOn(empId: UUID?, day: LocalDate?): BigDecimal =
        jdbc.queryForObject(
            """
            SELECT coalesce(sum(hours), 0) FROM hrq.timesheet_entry
             WHERE employee_id = ? AND work_date = ? AND status <> 'SUPERSEDED'
               AND NOT (status IN ('DRAFT','SUBMITTED') AND revision_no = 1)""".trimIndent(),
            BigDecimal::class.java, empId, d(day),
        )!!

    /** 하루 합계(시간) — SUPERSEDED 만 제외(정정 시 상한 검사용, 열린 입력 포함) */
    fun activeHoursOn(empId: UUID?, day: LocalDate?): BigDecimal =
        jdbc.queryForObject(
            """
            SELECT coalesce(sum(hours), 0) FROM hrq.timesheet_entry
             WHERE employee_id = ? AND work_date = ? AND status <> 'SUPERSEDED'""".trimIndent(),
            BigDecimal::class.java, empId, d(day),
        )!!

    /** 근무일 기준 프로젝트 투입(core.project_member, 역할 무관) — HRQ-03 */
    fun assignedOn(empId: UUID?, projectId: UUID?, on: LocalDate?): Boolean =
        jdbc.queryForObject(
            """
            SELECT EXISTS (SELECT 1 FROM core.project_member
                            WHERE employee_id = ? AND project_id = ? AND ? BETWEEN from_date AND to_date)""".trimIndent(),
            Boolean::class.javaObjectType, empId, projectId, d(on),
        ) == true

    /** 기준일에 그 프로젝트의 책임기술자(RESP)로 투입 중인가 — HRQ-01 · HRQ-02 */
    fun responsibleOn(empId: UUID?, projectId: UUID?, on: LocalDate?): Boolean =
        jdbc.queryForObject(
            """
            SELECT EXISTS (SELECT 1 FROM core.project_member
                            WHERE employee_id = ? AND project_id = ? AND role_in_project = 'RESP'
                              AND ? BETWEEN from_date AND to_date)""".trimIndent(),
            Boolean::class.javaObjectType, empId, projectId, d(on),
        ) == true

    fun timesheetCreatedBy(id: UUID?): UUID? =
        jdbc.queryForObject("SELECT created_by FROM hrq.timesheet_entry WHERE id = ?", UUID::class.java, id)

    /** SUBMITTED → APPROVED + 승인 방식(RESP · DELEGATED) · 대리 승인 사유 기록 */
    fun approveTimesheet(id: UUID?, by: UUID?, mode: String?, delegationReason: String?) {
        jdbc.update(
            """
            UPDATE hrq.timesheet_entry SET status = 'APPROVED', approved_by = ?, approved_at = now(),
                   approval_mode = ?, delegation_reason = ?,
                   updated_at = now(), updated_by = ?, version = version + 1 WHERE id = ?""".trimIndent(),
            by, mode, delegationReason, by, id,
        )
    }

    fun entries(empId: UUID?, from: LocalDate?, to: LocalDate?): List<TimesheetRow> =
        jdbc.query(
            "SELECT * FROM hrq.timesheet_entry WHERE employee_id = ? AND work_date BETWEEN ? AND ? " +
                "ORDER BY work_date, created_at, revision_no",
            tsRow, empId, d(from), d(to),
        )

    fun lockTimesheet(id: UUID?): Optional<TimesheetRow> =
        jdbc.query("SELECT * FROM hrq.timesheet_entry WHERE id = ? FOR UPDATE", tsRow, id).stream().findFirst()

    fun revisions(key: UUID?): List<TimesheetRow> =
        jdbc.query("SELECT * FROM hrq.timesheet_entry WHERE timesheet_key = ? ORDER BY revision_no", tsRow, key)

    fun setTimesheetStatus(id: UUID?, status: String?, by: UUID?, approve: Boolean) {
        jdbc.update(
            """
            UPDATE hrq.timesheet_entry SET status = ?,
                   approved_by = CASE WHEN ? THEN ? ELSE approved_by END,
                   approved_at = CASE WHEN ? THEN now() ELSE approved_at END,
                   updated_at = now(), updated_by = ?, version = version + 1 WHERE id = ?""".trimIndent(),
            status, approve, by, approve, by, id,
        )
    }

    fun countOpenInMonth(monthStart: LocalDate?, nextMonthStart: LocalDate?): Int =
        jdbc.queryForObject(
            "SELECT count(*) FROM hrq.timesheet_entry WHERE work_date >= ? AND work_date < ? " +
                "AND status IN ('DRAFT','SUBMITTED')",
            Int::class.javaObjectType, d(monthStart), d(nextMonthStart),
        )!!

    /** 원가 귀속 월(posting_period) 기준 인·일 집계 (8h = 1 인·일), 근무일 시점 등급으로 분할 */
    fun aggregateMandays(ym: String?): List<Map<String, Any?>> =
        jdbc.queryForList(
            """
            SELECT t.project_id, t.employee_id, coalesce(g.grade, 'UNGRADED') AS grade, t.work_type,
                   round(sum(t.hours) / 8.0, 2) AS mandays
              FROM hrq.timesheet_entry t
              LEFT JOIN hrq.grade_history g
                ON g.employee_id = t.employee_id AND t.work_date >= g.valid_from
               AND (g.valid_to IS NULL OR t.work_date < g.valid_to)
             WHERE t.posting_period = ? AND t.status IN ('APPROVED','LOCKED')
             GROUP BY t.project_id, t.employee_id, coalesce(g.grade, 'UNGRADED'), t.work_type
             ORDER BY t.project_id, t.employee_id, t.work_type""".trimIndent(),
            ym,
        )

    fun lockApproved(ym: String?, by: UUID?): Int =
        jdbc.update(
            """
            UPDATE hrq.timesheet_entry SET status = 'LOCKED', updated_at = now(), updated_by = ?, version = version + 1
             WHERE posting_period = ? AND status = 'APPROVED'""".trimIndent(),
            by, ym,
        )

    // ================================================================ month close
    fun monthStatus(ym: String?): Optional<String> =
        jdbc.queryForList("SELECT status FROM hrq.month_close WHERE year_month = ?", String::class.java, ym)
            .stream().findFirst()

    fun lockMonth(ym: String?): Optional<String> {
        jdbc.update("INSERT INTO hrq.month_close(year_month, status) VALUES (?, 'OPEN') ON CONFLICT DO NOTHING", ym)
        return jdbc.queryForList("SELECT status FROM hrq.month_close WHERE year_month = ? FOR UPDATE", String::class.java, ym)
            .stream().findFirst()
    }

    fun closeMonth(ym: String?, total: BigDecimal?, eventId: UUID?, by: UUID?) {
        jdbc.update(
            """
            UPDATE hrq.month_close SET status = 'CLOSED', total_mandays = ?, event_id = ?, closed_at = now(),
                   closed_by = ? WHERE year_month = ?""".trimIndent(),
            total, eventId, by, ym,
        )
    }

    fun reopenMonth(ym: String?, reason: String?, by: UUID?) {
        jdbc.update(
            """
            UPDATE hrq.month_close SET status = 'REOPENED', reopened_at = now(), reopened_by = ?, reopen_reason = ?
             WHERE year_month = ?""".trimIndent(),
            by, reason, ym,
        )
    }

    /** 웹 목록: 월 마감 이력(최근 월부터) */
    fun monthCloses(): List<Map<String, Any?>> =
        jdbc.queryForList(
            """
            SELECT year_month, status, total_mandays, closed_at, closed_by, reopened_at, reopened_by, reopen_reason
              FROM hrq.month_close ORDER BY year_month DESC LIMIT 36""".trimIndent(),
        )

    fun monthClose(ym: String?): Map<String, Any?> =
        jdbc.queryForMap("SELECT * FROM hrq.month_close WHERE year_month = ?", ym)

    companion object {
        private fun d(x: LocalDate?): Date? = if (x == null) null else Date.valueOf(x)

        private fun ld(rs: ResultSet, c: String): LocalDate? {
            val x: Date? = rs.getDate(c)
            return x?.toLocalDate()
        }

        /** NOT NULL 컬럼 — 원본은 null 을 그대로 넘겼지만 스키마상 null 이 올 수 없다 */
        private fun ldn(rs: ResultSet, c: String): LocalDate = rs.getDate(c).toLocalDate()

        @JvmStatic
        fun ids(rows: List<TimesheetRow>): List<UUID> {
            val out = ArrayList<UUID>()
            rows.forEach { r -> out.add(r.id) }
            return out
        }

        @JvmStatic
        fun ts(i: Instant): Timestamp = Timestamp.from(i)
    }
}
