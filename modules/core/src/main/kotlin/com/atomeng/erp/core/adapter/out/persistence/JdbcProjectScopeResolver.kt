package com.atomeng.erp.core.adapter.out.persistence

import com.atomeng.common.identity.authz.ProjectScopeResolver
import java.time.LocalDate
import java.util.Optional
import java.util.UUID
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Component

/**
 * 행 수준 권한 판정 (설계 8.3-3). 투입 기간(from_date~to_date) 안의 core.project_member 소속 여부.
 * TODO(Step 4 후속): Redis 5분 캐시 + core.project.member-changed 이벤트 무효화.
 */
@Component
internal class JdbcProjectScopeResolver(private val jdbc: JdbcTemplate) : ProjectScopeResolver {

    override fun isMember(employeeId: UUID?, projectId: UUID?, asOf: LocalDate?): Boolean {
        if (employeeId == null || projectId == null || asOf == null) return false   // Java 판: SQL 행 없음 → false
        val exists = jdbc.queryForObject(
            """
            SELECT EXISTS (SELECT 1 FROM core.project_member
                            WHERE employee_id = ? AND project_id = ? AND ? BETWEEN from_date AND to_date)
            """.trimIndent(),
            Boolean::class.javaObjectType, employeeId, projectId, asOf,
        )
        return true == exists
    }

    override fun clientOf(projectId: UUID?): Optional<UUID> =
        if (projectId == null) Optional.empty() else   // Java 판: SQL 행 없음 → empty
        jdbc.query(
            "SELECT client_id FROM core.project WHERE id = ? AND deleted_at IS NULL",
            RowMapper { rs, _ -> rs.getObject(1, UUID::class.java) }, projectId,
        ).stream().findFirst()
}
