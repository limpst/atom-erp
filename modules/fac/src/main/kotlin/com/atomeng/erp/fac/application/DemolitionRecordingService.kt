package com.atomeng.erp.fac.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.erp.fac.adapter.out.persistence.BuildingRepository
import com.atomeng.erp.fac.api.DemolitionCompletedContract
import com.atomeng.erp.fac.api.FacEvents
import com.atomeng.erp.fac.domain.model.Building
import com.atomeng.erp.fac.domain.model.FacTypes.BuildingStatus
import java.util.LinkedHashMap
import java.util.UUID
import org.slf4j.LoggerFactory
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

/**
 * DEM 해체 완료 → 시설물 멸실 처리 (설계 10 v0.3 B6 구독자 FAC: "건축물 멸실 · 점검주기 중지").
 * 호출자(이벤트 리스너)의 트랜잭션 — processed_event INSERT 와 같은 트랜잭션에서 실행된다(멱등).
 *  - building.status → DEMOLISHED(이미 DEMOLISHED 면 변화 없음), 진행 중 점검 도래 → CANCELLED
 *  - 병합된(MERGED) 시설물이면 병합 대상(정본)으로 따라가 처리
 *  - `fac.building.demolished` 발행 + 감사 로그
 */
@Service
class DemolitionRecordingService(
    private val buildings: BuildingRepository,
    private val jdbc: JdbcTemplate,
    private val outbox: OutboxPublisher,
    private val audit: AuditLog,
) {

    /** @return 처리 결과(DEMOLISHED · ALREADY · NOT_FOUND) */
    @Transactional(propagation = Propagation.MANDATORY)
    fun record(e: DemolitionCompletedContract): String {
        if (e.buildingId == null) {
            log.warn("dem.demolition.completed 에 buildingId 없음 — 건너뜀 project={}", e.projectId)
            return "NOT_FOUND"
        }
        var b: Building? = buildings.findById(e.buildingId).orElse(null)
        var hop = 0
        while (b != null && b.status == BuildingStatus.MERGED && hop < 5) {
            val target = jdbc.queryForList("SELECT merged_into_id FROM fac.building WHERE id = ?", UUID::class.java,
                b.getId())
            b = if (target.isEmpty() || target[0] == null) null else buildings.findById(target[0]).orElse(null)
            hop++
        }
        if (b == null) {
            log.warn("해체 완료 이벤트의 시설물 없음 — 건너뜀 building={} project={}", e.buildingId, e.projectId)
            return "NOT_FOUND"
        }
        if (b.status == BuildingStatus.DEMOLISHED) {
            return "ALREADY"
        }
        val previous = b.status.name
        b.recordDemolition()
        buildings.saveAndFlush(b)
        val cancelled = jdbc.update("""
                UPDATE fac.inspection_due SET status = 'CANCELLED', updated_at = now(), version = version + 1
                 WHERE building_id = ? AND status NOT IN ('DONE','LOST','CANCELLED')""".trimIndent(), b.getId())
        val after = LinkedHashMap<String, Any?>()
        after["status"] = "DEMOLISHED"
        after["demolishedOn"] = e.completedOn
        after["projectId"] = e.projectId
        after["workPackageId"] = e.workPackageId
        after["cancelledDues"] = cancelled
        audit.append("FAC", AuditLog.Action.UPDATE, "building", b.getId(), java.util.Map.of("status", previous), after)
        outbox.publish(FacEvents.BuildingDemolished(b.getId(), previous, e.completedOn, e.projectId, cancelled))
        return "DEMOLISHED"
    }

    private companion object {
        val log = LoggerFactory.getLogger(DemolitionRecordingService::class.java)
    }
}
