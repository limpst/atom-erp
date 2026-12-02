package com.atomeng.erp.aip.application

import com.atomeng.erp.aip.adapter.out.persistence.AipJdbc
import com.atomeng.erp.core.api.AttachmentOwnerResolver
import java.util.Optional
import java.util.UUID
import org.springframework.stereotype.Component

/**
 * AIP 첨부 소유자 해석 (보안 검토 CORE-01(a) · AIP-03) — 드론 영상에서 추출한 프레임(V0065).
 * 소유자 = VIDEO_FRAME · 영상 id, 해시 체인 범위 = 같은 영상 id → 보관(STORED)된 영상의 프로젝트.
 * 그 밖의 소유자 형식은 풀지 않는다(core 가 첨부를 거부). core 는 모듈당 해석기 1개만 쓰므로 AIP 의 다른 첨부 소유자 형식은
 * 이 클래스에 분기로 더한다.
 */
@Component
class AipAttachmentOwnerResolver(private val db: AipJdbc) : AttachmentOwnerResolver {

    override fun ownerModule(): String = DroneFrameStep.OWNER_MODULE

    override fun projectOf(ownerType: String?, ownerId: UUID?, chainScope: UUID?): Optional<UUID> {
        if (DroneFrameStep.OWNER_TYPE != ownerType || ownerId == null || ownerId != chainScope) {
            return Optional.empty()
        }
        return db.jdbc().queryForList("SELECT project_id FROM aip.drone_video WHERE id = ? AND status = 'STORED'",
            UUID::class.java, ownerId).stream().findFirst()
    }
}
