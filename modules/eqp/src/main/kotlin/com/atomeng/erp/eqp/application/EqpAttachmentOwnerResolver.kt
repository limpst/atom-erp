package com.atomeng.erp.eqp.application

import com.atomeng.erp.core.api.AttachmentOwnerResolver
import com.atomeng.erp.eqp.adapter.out.persistence.EqpJdbc
import java.util.Optional
import java.util.UUID
import org.springframework.stereotype.Component

/**
 * EQP 첨부 소유자 해석 (보안 검토 CORE-01(a)) — 드론 비행 로그 파일(V0064 비행계획 비행 기록).
 * 소유자 = FLIGHT_PLAN · 계획 id, 해시 체인 범위 = 같은 계획 id → 그 계획의 프로젝트. 다른 소유자 형식은 받지 않는다.
 */
@Component
class EqpAttachmentOwnerResolver(private val eqp: EqpJdbc) : AttachmentOwnerResolver {

    override fun ownerModule(): String = MODULE

    override fun projectOf(ownerType: String?, ownerId: UUID?, chainScope: UUID?): Optional<UUID> {
        if (OWNER_TYPE != ownerType || ownerId == null || ownerId != chainScope) {
            return Optional.empty()
        }
        return eqp.jdbc().queryForList("SELECT project_id FROM eqp.flight_plan WHERE id = ?", UUID::class.java, ownerId)
            .stream().findFirst()
    }

    companion object {
        const val MODULE = "EQP"
        const val OWNER_TYPE = "FLIGHT_PLAN"
    }
}
