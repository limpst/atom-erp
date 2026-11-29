package com.atomeng.erp.fac.application

import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.erp.fac.adapter.out.persistence.BuildingRepository
import com.atomeng.erp.fac.adapter.out.persistence.FacJdbc
import com.atomeng.erp.fac.api.FacEvents
import com.atomeng.erp.fac.api.ReportPublishedContract
import com.atomeng.erp.fac.domain.model.FacTypes.Grade
import com.atomeng.erp.fac.domain.model.FacTypes.InspectionType
import java.util.UUID
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

/**
 * 보고서 발행 → 안전등급 append (02-IMPL Step 9, BR-FAC-004·005·011, TC-FAC-003·005).
 * 호출자(이벤트 리스너)의 트랜잭션 — processed_event INSERT 와 같은 트랜잭션에서 실행된다.
 */
@Service
class GradeRecordingService(
    private val jdbc: FacJdbc,
    private val buildings: BuildingRepository,
    private val cycle: CycleRecomputeService,
    private val outbox: OutboxPublisher,
) {

    @Transactional(propagation = Propagation.MANDATORY)
    fun record(e: ReportPublishedContract): Int {
        if (e.grade == null || e.inspectionType == null || e.buildingIds == null) {
            log.info("등급 없는 보고서 발행 — 등급 이력 생략 report={} type={}", e.reportId, e.reportType)
            return 0
        }
        val grade = Grade.valueOf(e.grade)
        val type = InspectionType.valueOf(e.inspectionType)
        val by: UUID = e.approvedBy ?: CurrentActor.SYSTEM
        var recorded = 0
        for (bid in e.buildingIds) {
            val building = buildings.findById(bid)
            if (building.isEmpty) {
                log.warn("rpt 이벤트의 시설물 없음 — 건너뜀 building={} report={}", bid, e.reportId)
                continue
            }
            val prev: String? = jdbc.latestGrade(bid).map { it.name }.orElse(null)
            // RPT 정정본(같은 보고서의 Rev.2 이상): 이전 발행본 등급 행을 correction_of 로 잇는다(원 행은 불변)
            val correctionOf: UUID? = if (e.revNo > 1) jdbc.latestGradeRowOfReport(e.reportId, bid).orElse(null) else null
            jdbc.insertGrade(bid, grade, type, e.performedOn, e.reportId, "REPORT", by, correctionOf)
            cycle.recompute(bid)
            if (grade.isCritical()) {
                building.get().flagUseRestriction()
                buildings.saveAndFlush(building.get())
                outbox.publish(FacEvents.GradeCriticalDetected(bid, grade.name))
            }
            outbox.publish(FacEvents.GradeRecorded(bid, grade.name, prev, type.name, e.performedOn,
                e.reportId))
            recorded++
        }
        return recorded
    }

    private companion object {
        val log = LoggerFactory.getLogger(GradeRecordingService::class.java)
    }
}
