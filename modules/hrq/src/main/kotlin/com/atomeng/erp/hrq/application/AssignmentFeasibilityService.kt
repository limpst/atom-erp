package com.atomeng.erp.hrq.application

import com.atomeng.erp.hrq.api.AssignmentFeasibilityQuery
import com.atomeng.erp.hrq.api.AssignmentFeasibilityQuery.Conflict
import com.atomeng.erp.hrq.api.AssignmentFeasibilityQuery.Feasibility
import com.atomeng.erp.hrq.api.AssignmentFeasibilityQuery.Request
import com.atomeng.erp.hrq.domain.assignment.FeasibilityEngine
import com.atomeng.erp.hrq.domain.compliance.ComplianceEngine.Grade
import java.math.BigDecimal
import java.sql.Date
import java.time.LocalDate
import java.util.UUID
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * [AssignmentFeasibilityQuery] 구현 — 읽기 전용. 입력 검사 → 재직 · 등급(기간 시작일) · 기존 투입 · 동시 수행 규칙을 한 번에 읽고
 * [FeasibilityEngine] 이 메모리에서 판정한다.
 *
 * 기존 투입(겹치는 기간만):
 * - hrq.allocation: CONFIRMED · ACTIVE · PENDING_OVERRIDE (03-IMPL ConcurrencyRule 이 세는 상태), 투입률 = ratio
 * - core.project_member: 프로젝트 투입 기록(RESP → RESPONSIBLE, 그 밖 → PARTICIPANT), 투입률 1.0 으로 본다(⚠️ 기록에 투입률이 없음).
 *   같은 직원 · 프로젝트가 hrq.allocation 에도 있으면 allocation 쪽만 센다(이중 집계 방지).
 */
@Service
internal class AssignmentFeasibilityService(private val jdbc: JdbcTemplate) : AssignmentFeasibilityQuery {

    @Transactional(readOnly = true)
    override fun check(request: Request): Feasibility {
        val from = request.from
        val to = request.to
        if (from == null || to == null || to < from) {
            return hardInput("기간이 없거나 끝이 시작보다 앞섬: $from~$to")
        }
        val planned = ArrayList<FeasibilityEngine.Planned>()
        for (p in request.plannedEngineers) {
            val role = p.role ?: "PARTICIPANT"
            val ratio = p.ratio ?: BigDecimal.ONE
            val grade = if (p.grade == null) null else Grade.entries.firstOrNull { it.name == p.grade }
            if (p.employeeId == null || role !in ROLES || ratio.signum() <= 0 || ratio > FeasibilityEngine.LOAD_HARD_LIMIT ||
                (p.grade != null && grade == null) || ((p.from == null) != (p.to == null))) {
                return hardInput("지명 기술자 입력 오류: id=${p.employeeId} role=$role ratio=$ratio grade=${p.grade} 기간=${p.from}~${p.to}")
            }
            planned.add(FeasibilityEngine.Planned(p.employeeId, role, ratio, grade, p.from, p.to))
        }
        // 기술자 기간이 요청 기간 밖으로 나가면 기존 투입도 그 범위까지 읽는다
        val loadFrom = (planned.mapNotNull { it.from } + from).min()
        val loadTo = (planned.mapNotNull { it.to } + to).max()
        val demands = ArrayList<FeasibilityEngine.Demand>()
        for (d in request.gradeDemands) {
            val g = Grade.entries.firstOrNull { it.name == d.grade }
            if (g == null || d.manDays == null || d.manDays.signum() < 0) {
                return hardInput("등급별 수요 입력 오류: grade=${d.grade} manDays=${d.manDays}")
            }
            demands.add(FeasibilityEngine.Demand(g, d.manDays))
        }
        val r = FeasibilityEngine.evaluate(from, to, planned, demands, staff(from), loads(loadFrom, loadTo, request.excludeProjectId),
            concurrency(from))
        return Feasibility(r.ok, r.hard.map(::conflict), r.soft.map(::conflict))
    }

    @Transactional(readOnly = true)
    override fun candidates(on: LocalDate): List<AssignmentFeasibilityQuery.Candidate> = jdbc.query(
        """
        SELECT e.id, e.emp_no, e.name, e.field, g.grade,
               LEAST(e.resigned_on, e.resign_planned_on) AS last_day
          FROM hrq.employee e
          JOIN hrq.grade_history g ON g.employee_id = e.id AND g.valid_from <= ? AND (g.valid_to IS NULL OR g.valid_to > ?)
         WHERE e.deleted_at IS NULL AND e.status <> 'RESIGNED' AND e.hired_on <= ?
           AND (e.resigned_on IS NULL OR e.resigned_on >= ?) AND (e.resign_planned_on IS NULL OR e.resign_planned_on >= ?)
         ORDER BY e.emp_no
        """.trimIndent(),
        RowMapper { rs, _ ->
            AssignmentFeasibilityQuery.Candidate(
                rs.getObject("id", UUID::class.java), rs.getString("emp_no"), rs.getString("name"), rs.getString("field"),
                rs.getString("grade"), rs.getDate("last_day")?.toLocalDate(),
            )
        },
        Date.valueOf(on), Date.valueOf(on), Date.valueOf(on), Date.valueOf(on), Date.valueOf(on),
    )

    private fun hardInput(reason: String): Feasibility =
        Feasibility(false, listOf(Conflict(FeasibilityEngine.INPUT, "HARD", null, null, reason)), listOf())

    private fun conflict(v: FeasibilityEngine.Violation): Conflict = Conflict(v.code, v.severity, v.employeeId, v.grade, v.reason)

    /** 삭제되지 않은 HRQ 직원 전원(재직 판정은 엔진이 기간으로 한다), 등급은 기간 시작일 기준 */
    private fun staff(from: LocalDate): Map<UUID, FeasibilityEngine.Staff> = jdbc.query(
        """
        SELECT e.id, e.hired_on, e.resigned_on, e.resign_planned_on,
               (SELECT g.grade FROM hrq.grade_history g WHERE g.employee_id = e.id AND g.valid_from <= ?
                   AND (g.valid_to IS NULL OR g.valid_to > ?)) AS grade
          FROM hrq.employee e
         WHERE e.deleted_at IS NULL AND e.status <> 'RESIGNED'
        """.trimIndent(),
        RowMapper { rs, _ ->
            val g = rs.getString("grade")
            val last = listOfNotNull(rs.getDate("resigned_on")?.toLocalDate(), rs.getDate("resign_planned_on")?.toLocalDate()).minOrNull()
            FeasibilityEngine.Staff(
                rs.getObject("id", UUID::class.java), if (g == null) null else Grade.valueOf(g),
                rs.getDate("hired_on").toLocalDate(), last,
            )
        },
        Date.valueOf(from), Date.valueOf(from),
    ).associateBy { it.id }

    private fun loads(from: LocalDate, to: LocalDate, exclude: UUID?): List<FeasibilityEngine.Load> = jdbc.query(
        """
        SELECT a.employee_id, a.role, a.start_on, a.end_on, a.ratio FROM hrq.allocation a
         WHERE a.status IN ('CONFIRMED','ACTIVE','PENDING_OVERRIDE') AND a.start_on <= ? AND a.end_on >= ?
           AND (?::uuid IS NULL OR a.project_id <> ?::uuid)
        UNION ALL
        SELECT m.employee_id, CASE WHEN m.role_in_project = 'RESP' THEN 'RESPONSIBLE' ELSE 'PARTICIPANT' END,
               m.from_date, m.to_date, 1.00
          FROM core.project_member m
         WHERE m.from_date <= ? AND m.to_date >= ?
           AND (?::uuid IS NULL OR m.project_id <> ?::uuid)
           AND NOT EXISTS (SELECT 1 FROM hrq.allocation a2 WHERE a2.employee_id = m.employee_id AND a2.project_id = m.project_id
                              AND a2.status IN ('CONFIRMED','ACTIVE','PENDING_OVERRIDE'))
        """.trimIndent(),
        RowMapper { rs, _ ->
            FeasibilityEngine.Load(
                rs.getObject(1, UUID::class.java), rs.getString(2), rs.getDate(3).toLocalDate(), rs.getDate(4).toLocalDate(),
                rs.getBigDecimal(5),
            )
        },
        Date.valueOf(to), Date.valueOf(from), exclude, exclude, Date.valueOf(to), Date.valueOf(from), exclude, exclude,
    )

    private fun concurrency(at: LocalDate): List<FeasibilityEngine.Concurrency> = jdbc.query(
        """
        SELECT code, role, max_concurrent, severity FROM hrq.concurrency_rule
         WHERE effective_from <= ? AND (effective_to IS NULL OR effective_to > ?) ORDER BY code
        """.trimIndent(),
        RowMapper { rs, _ ->
            FeasibilityEngine.Concurrency(rs.getString(1), rs.getString(2), rs.getInt(3), rs.getString(4))
        },
        Date.valueOf(at), Date.valueOf(at),
    )

    private companion object {
        val ROLES = setOf("RESPONSIBLE", "PARTICIPANT")
    }
}
