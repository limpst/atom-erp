package com.atomeng.erp.dem.application

import com.atomeng.erp.core.api.AttachmentOwnerResolver
import com.atomeng.erp.dem.adapter.out.persistence.DemJdbc
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.util.Optional
import java.util.UUID
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Component

/**
 * DEM 첨부 소유자 해석 (보안 검토 CORE-01(a)) — 해시 체인 범위 = 업무 패키지(workPackageId) → 그 패키지의 프로젝트.
 * 투입 인원이 아니어도 그 패키지의 활성 감리자는 증거 사진을 올릴 수 있다(일지 작성 권한과 같은 기준).
 */
@Component
internal class DemAttachmentOwnerResolver(
    private val dem: DemJdbc,
    private val supervisors: SupervisorService,
    private val clock: Clock,
) : AttachmentOwnerResolver {

    override fun ownerModule(): String = "DEM"

    override fun projectOf(ownerType: String?, ownerId: UUID?, chainScope: UUID?): Optional<UUID> {
        if (chainScope == null) {
            return Optional.empty()
        }
        return dem.jdbc().query("SELECT project_id FROM dem.work_package WHERE id = ? AND deleted_at IS NULL",
            RowMapper { rs, _ -> rs.getObject(1, UUID::class.java) }, chainScope).stream().findFirst()
    }

    override fun mayAttach(employeeId: UUID?, ownerType: String?, ownerId: UUID?, chainScope: UUID?): Boolean =
        supervisors.isActiveSupervisor(chainScope, employeeId, LocalDate.now(clock.withZone(SEOUL)))

    private companion object {
        val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")
    }
}
