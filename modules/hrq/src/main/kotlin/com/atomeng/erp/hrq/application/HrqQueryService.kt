package com.atomeng.erp.hrq.application

import com.atomeng.erp.hrq.adapter.out.persistence.HrqJdbc
import com.atomeng.erp.hrq.api.HrqQueryApi
import com.atomeng.erp.hrq.api.HrqQueryApi.CredentialView
import java.time.LocalDate
import java.util.Optional
import java.util.UUID
import org.springframework.stereotype.Service

/** [HrqQueryApi] 구현 — 등급 이력(hrq.grade_history, [valid_from, valid_to)) · 자격(hrq.credential) 조회 */
@Service
internal class HrqQueryService(private val jdbc: HrqJdbc) : HrqQueryApi {

    override fun gradeOf(employeeId: UUID?, date: LocalDate?): Optional<String> = jdbc.gradeAt(employeeId, date)

    override fun credentialsOf(employeeId: UUID?): List<CredentialView> =
        jdbc.credentials(employeeId)
            .map { c -> CredentialView(c.id, c.typeCode, c.status, c.acquiredOn, c.expiresOn) }
}
