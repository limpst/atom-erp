package com.atomeng.erp.sal.application

import com.atomeng.erp.sal.api.SalQueryApi
import java.util.Optional
import java.util.UUID
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/** [SalQueryApi] 구현 */
@Service
internal class SalQueryService(private val jdbc: JdbcTemplate) : SalQueryApi {

    @Transactional(readOnly = true)
    override fun clientOfOpportunity(opportunityId: UUID?): Optional<UUID> =
        jdbc.queryForList("SELECT client_id FROM sal.opportunity WHERE id = ? AND client_id IS NOT NULL",
            UUID::class.java, opportunityId).stream().findFirst()
}
