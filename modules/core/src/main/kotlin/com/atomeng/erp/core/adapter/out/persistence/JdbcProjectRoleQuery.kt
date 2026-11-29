package com.atomeng.erp.core.adapter.out.persistence

import com.atomeng.erp.core.api.ProjectRoleQuery
import java.time.LocalDate
import java.util.LinkedHashSet
import java.util.UUID
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Component

/** core::api [ProjectRoleQuery] 구현 — 투입 기간(from_date~to_date) 안의 역할 */
@Component
internal class JdbcProjectRoleQuery(private val jdbc: JdbcTemplate) : ProjectRoleQuery {

    override fun hasRole(employeeId: UUID?, projectId: UUID?, roleInProject: String?, asOf: LocalDate?): Boolean {
        if (employeeId == null || projectId == null || roleInProject == null) {
            return false
        }
        val exists = jdbc.queryForObject(
            """
            SELECT EXISTS (SELECT 1 FROM core.project_member
                            WHERE employee_id = ? AND project_id = ? AND role_in_project = ?
                              AND ? BETWEEN from_date AND to_date)
            """.trimIndent(),
            Boolean::class.javaObjectType, employeeId, projectId, roleInProject, asOf,
        )
        return true == exists
    }

    override fun projectsWithRole(employeeId: UUID?, roleInProject: String?, asOf: LocalDate?): Set<UUID> {
        if (employeeId == null || asOf == null || roleInProject == null || !ROLES.contains(roleInProject)) {
            return java.util.Set.of()
        }
        return LinkedHashSet(
            jdbc.queryForList(
                """
                SELECT DISTINCT m.project_id FROM core.project_member m JOIN core.project p ON p.id = m.project_id
                 WHERE m.employee_id = ? AND m.role_in_project = ? AND ? BETWEEN m.from_date AND m.to_date
                   AND p.deleted_at IS NULL
                """.trimIndent(),
                UUID::class.java, employeeId, roleInProject, asOf,
            ),
        )
    }

    private companion object {
        val ROLES: Set<String> = java.util.Set.of("RESP", "PART", "QA", "SUPPORT")
    }
}
