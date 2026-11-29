package com.atomeng.erp.fld.application

import com.atomeng.erp.core.api.AttachmentOwnerResolver
import com.atomeng.erp.fld.adapter.out.persistence.FldJdbc
import java.util.Optional
import java.util.UUID
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Component

/**
 * FLD 첨부 소유자 해석 (보안 검토 CORE-01(a)) — 해시 체인 범위 = 조사 회차(roundId) → 그 회차의 프로젝트.
 * ownerId 가 이미 등록된 FLD 사진이면 같은 회차의 사진이어야 한다(다른 회차 사진을 소유자로 끌어오기 금지).
 */
@Component
internal class FldAttachmentOwnerResolver(private val fld: FldJdbc) : AttachmentOwnerResolver {

    override fun ownerModule(): String = "FLD"

    override fun projectOf(ownerType: String?, ownerId: UUID?, chainScope: UUID?): Optional<UUID> {
        if (chainScope == null) {
            return Optional.empty()
        }
        val project: Optional<UUID> = fld.jdbc().query("SELECT project_id FROM fld.survey_round WHERE id = ?",
            RowMapper { rs, _ -> rs.getObject(1, UUID::class.java) }, chainScope).stream().findFirst()
        if (project.isEmpty || ownerId == null) {
            return project
        }
        val photoRound: Optional<UUID> = fld.jdbc().query("SELECT round_id FROM fld.photo WHERE id = ?",
            RowMapper { rs, _ -> rs.getObject(1, UUID::class.java) }, ownerId).stream().findFirst()
        return if (photoRound.isPresent && photoRound.get() != chainScope) Optional.empty() else project
    }
}
