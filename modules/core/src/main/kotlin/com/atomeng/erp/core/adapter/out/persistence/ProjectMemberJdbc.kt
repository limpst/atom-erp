package com.atomeng.erp.core.adapter.out.persistence

import com.atomeng.erp.core.domain.model.ProjectMember
import java.sql.Date
import java.time.LocalDate
import java.util.UUID
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Repository

/** core.project_member · core.employee 조회/쓰기 (JDBC) */
@Repository
class ProjectMemberJdbc(private val jdbc: JdbcTemplate) {

    fun activeEmployee(employeeId: UUID?): Boolean {
        val b = jdbc.queryForObject(
            "SELECT EXISTS (SELECT 1 FROM core.employee WHERE id = ? AND deleted_at IS NULL " +
                "AND status <> 'RETIRED')",
            Boolean::class.javaObjectType, employeeId,
        )
        return true == b
    }

    /** 같은 (프로젝트, 직원, 역할)이면 기간만 갱신 → 행 id */
    fun upsert(m: ProjectMember): UUID? =
        jdbc.queryForObject(
            """
            INSERT INTO core.project_member(project_id, employee_id, role_in_project, from_date, to_date)
            VALUES (?, ?, ?, ?, ?)
            ON CONFLICT (project_id, employee_id, role_in_project)
            DO UPDATE SET from_date = EXCLUDED.from_date, to_date = EXCLUDED.to_date
            RETURNING id
            """.trimIndent(),
            UUID::class.java, m.projectId, m.employeeId, m.roleInProject,
            Date.valueOf(m.fromDate), Date.valueOf(m.toDate),
        )

    fun members(projectId: UUID): List<Map<String, Any?>> =
        jdbc.queryForList(
            """
            SELECT m.id, m.employee_id AS "employeeId", e.emp_no AS "empNo", m.role_in_project AS "roleInProject",
                   m.from_date AS "fromDate", m.to_date AS "toDate"
              FROM core.project_member m JOIN core.employee e ON e.id = m.employee_id
             WHERE m.project_id = ? ORDER BY m.role_in_project, m.from_date, m.id
            """.trimIndent(),
            projectId,
        )

    /** 기준일에 투입 중인 프로젝트 ID — JdbcProjectScopeResolver.isMember 와 같은 조건(목록 범위 필터) */
    fun activeProjectIds(employeeId: UUID, on: LocalDate): List<UUID> =
        jdbc.queryForList(
            """
            SELECT DISTINCT project_id FROM core.project_member
             WHERE employee_id = ? AND ? BETWEEN from_date AND to_date
            """.trimIndent(),
            UUID::class.java, employeeId, Date.valueOf(on),
        )

    /** 직원 대장 행 보장(HRQ 수동 등록 = 더존 연동 전 직원 대장). 이미 있으면 그대로 둔다 → 새로 만들었는가 */
    fun ensureEmployee(id: UUID, empNo: String, name: String, hireDate: LocalDate, by: UUID): Boolean =
        jdbc.update(
            """
            INSERT INTO core.employee(id, emp_no, name, hire_date, created_by, updated_by)
            VALUES (?, ?, ?, ?, ?, ?) ON CONFLICT (id) DO NOTHING
            """.trimIndent(),
            id, empNo, name, Date.valueOf(hireDate), by, by,
        ) == 1
}
