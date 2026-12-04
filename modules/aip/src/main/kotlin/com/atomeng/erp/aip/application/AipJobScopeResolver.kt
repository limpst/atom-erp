package com.atomeng.erp.aip.application

import com.atomeng.common.identity.authz.ScopeResolver
import com.atomeng.common.identity.authz.ScopeResolver.ScopeTarget
import com.atomeng.erp.aip.adapter.out.persistence.AipJdbc
import java.util.Optional
import java.util.UUID
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Component

/**
 * Job id → 범위 판정 대상 (보안 검토 CMN-05). 프로젝트가 있으면 투입 인원, 없으면 요청자 본인만(AIP-05 와 같은 규칙).
 * `@RequirePermission(scopeResolver = AipJobScopeResolver.class, resourceParam = "id")`
 */
@Component
class AipJobScopeResolver(private val db: AipJdbc) : ScopeResolver {

    override fun resolve(resourceKey: Any?): Optional<ScopeTarget> {
        if (resourceKey !is UUID) {
            return Optional.empty()
        }
        return db.jdbc().query("SELECT project_id, requested_by FROM aip.job WHERE id = ?",
            RowMapper { rs, _ ->
                ScopeTarget(rs.getObject("project_id", UUID::class.java), rs.getObject("requested_by", UUID::class.java), null)
            }, resourceKey).stream().findFirst()
    }
}
