package com.atomeng.erp.core.adapter.`in`.web

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.audit.Audited
import com.atomeng.common.core.error.CoreErrors
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.core.pii.Pii
import com.atomeng.common.identity.authz.RequirePermission
import java.util.UUID
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowMapper
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/**
 * 직원 민감정보 조회 (설계 8.3-4: 장애 여부 등 민감정보 조회는 VIEW_PII 감사 필수) — TC-CORE-010.
 * 응답은 권한 있는 사용자에게 원문으로 주되, 감사 로그(after_json)에는 @Pii 마스킹 값만 남는다.
 */
@RestController
@RequestMapping("/api/v1/core/employees")
internal class EmployeeController(private val jdbc: JdbcTemplate) {

    @JvmRecord
    data class EmployeeSensitiveResponse(
        val id: UUID,
        val empNo: String,
        @Pii(Pii.Kind.NAME) val name: String,
        @Pii val disabledWorker: Boolean,
        val status: String,
    )

    @GetMapping("/{id}/sensitive")
    @RequirePermission("core:employee-sensitive:read")
    @Audited(module = "CORE", action = AuditLog.Action.VIEW_PII, targetType = "Employee", targetIdExpr = "#id")
    fun sensitive(@PathVariable id: UUID): EmployeeSensitiveResponse =
        jdbc.query(
            """
            SELECT id, emp_no, name, is_disabled_worker, status FROM core.employee
             WHERE id = ? AND deleted_at IS NULL
            """.trimIndent(),
            RowMapper { rs, _ ->
                EmployeeSensitiveResponse(
                    rs.getObject("id", UUID::class.java), rs.getString("emp_no"),
                    rs.getString("name"), rs.getBoolean("is_disabled_worker"), rs.getString("status"),
                )
            },
            id,
        ).stream().findFirst()
            .orElseThrow { DomainException(CoreErrors.NOT_FOUND, "직원을 찾을 수 없습니다: $id") }
}
