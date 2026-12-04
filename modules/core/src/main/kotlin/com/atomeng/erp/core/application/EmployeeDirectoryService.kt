package com.atomeng.erp.core.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.CoreErrors
import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.core.adapter.out.persistence.ProjectMemberJdbc
import com.atomeng.erp.core.api.EmployeeDirectoryApi
import com.atomeng.erp.core.api.EmployeeDirectoryApi.EmployeeRecord
import java.util.UUID
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/** core::api [EmployeeDirectoryApi] 구현 — 직원 대장 행 보장(호출자 트랜잭션 참여) + 새로 만들면 감사 로그 */
@Service
class EmployeeDirectoryService(
    private val jdbc: ProjectMemberJdbc,
    private val audit: AuditLog,
    private val actor: CurrentActor,
) : EmployeeDirectoryApi {

    @Transactional
    override fun ensureEmployee(e: EmployeeRecord): Boolean {
        val id = e.id
        val empNo = e.empNo
        val name = e.name
        val hireDate = e.hireDate
        if (id == null || empNo == null || empNo.isBlank() || name == null || name.isBlank() || hireDate == null) {
            throw DomainException(CoreErrors.VALIDATION_FAILED, "직원 id · 사번 · 이름 · 입사일 필수")
        }
        val created = jdbc.ensureEmployee(id, empNo, name, hireDate, actor.actorIdOrSystem())
        if (created) {
            audit.append(
                "CORE", AuditLog.Action.CREATE, "Employee", id, null,
                java.util.Map.of("empNo", empNo, "source", "HRQ_MANUAL"),
            )
        }
        return created
    }

    override fun isActiveEmployee(id: UUID?): Boolean = id != null && jdbc.activeEmployee(id)
}
