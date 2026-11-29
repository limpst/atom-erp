package com.atomeng.common.audit

import com.atomeng.common.core.actor.CurrentActor
import com.fasterxml.jackson.databind.ObjectMapper
import java.util.Optional
import org.springframework.beans.factory.ObjectProvider
import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.annotation.Bean
import org.springframework.jdbc.core.JdbcTemplate

@AutoConfiguration
class AuditAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    fun auditLog(jdbc: JdbcTemplate, om: ObjectMapper, actor: ObjectProvider<CurrentActor>): AuditLog =
        AuditLog(jdbc, om, actor.getIfAvailable { CurrentActor { Optional.empty() } })

    @Bean
    fun auditAspect(auditLog: AuditLog): AuditAspect = AuditAspect(auditLog)

    @Bean
    @ConditionalOnProperty(prefix = "atom.audit", name = ["partition-maintenance-enabled"], havingValue = "true",
        matchIfMissing = true)
    fun auditPartitionMaintenance(jdbc: JdbcTemplate): AuditPartitionMaintenance = AuditPartitionMaintenance(jdbc)
}
