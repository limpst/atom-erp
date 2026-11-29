package com.atomeng.erp.fac.application

import com.atomeng.erp.fac.adapter.out.persistence.BuildingRepository
import com.atomeng.erp.fac.adapter.out.persistence.FacJdbc
import com.atomeng.erp.fac.domain.cycle.InspectionCycleEngine
import com.atomeng.erp.fac.domain.cycle.InspectionCycleEngine.BuildingSnapshot
import com.atomeng.erp.fac.domain.cycle.InspectionCycleEngine.DueCalculation
import com.atomeng.erp.fac.domain.model.FacTypes.DueStatus
import com.atomeng.erp.fac.domain.model.FacTypes.InspectionType
import com.atomeng.erp.fac.domain.model.FacTypes.SitbeopClass
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.util.HashMap
import java.util.UUID
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 시설물 1건의 차기 도래일 재계산 (02-IMPL Step 10 CycleRecomputeService).
 * 결과가 같으면 기존 due 유지(알림 상태 보존), 다르면 기존 due 종료(수행됨=DONE, 그 외 CANCELLED) 후 새 due.
 */
@Service
class CycleRecomputeService(
    private val jdbc: FacJdbc,
    private val buildings: BuildingRepository,
    private val clock: Clock,
) {

    private val engine: InspectionCycleEngine = InspectionCycleEngine(jdbc)

    fun snapshot(buildingId: UUID): BuildingSnapshot {
        val b = buildings.findById(buildingId).orElseThrow()
        val cls = jdbc.currentClassification(buildingId)
        return BuildingSnapshot(buildingId,
            cls.map { it.sitbeopClass }.orElse(SitbeopClass.NONE),
            cls.map { it.bmaTarget }.orElse(false),
            b.approvalDate, jdbc.latestGrade(buildingId).orElse(null), jdbc.lastPerformed(buildingId))
    }

    @Transactional
    fun recompute(buildingId: UUID): List<DueCalculation> {
        val today = LocalDate.now(clock.withZone(SEOUL))
        val calcs = engine.compute(snapshot(buildingId), today)
        val active = HashMap<String?, FacJdbc.DueRow>()
        jdbc.activeDues(buildingId).forEach { d -> active[d.inspectionType] = d }
        for (c in calcs) {
            val existing = active.remove(c.type.name)
            if (existing != null) {
                if (existing.dueDate!! == c.dueDate && existing.ruleId!! == c.rule.id) {
                    continue // 변화 없음
                }
                val performed = c.baseDate != null
                    && (existing.baseDate == null || c.baseDate.isAfter(existing.baseDate))
                jdbc.closeDue(existing.id, if (performed) DueStatus.DONE else DueStatus.CANCELLED)
            }
            jdbc.insertDue(buildingId, c.type, c.baseDate, c.dueDate, c.rule.id, c.trace)
        }
        // 더 이상 대상이 아닌 유형(분류 변경 등)은 취소
        active.values.forEach { d -> jdbc.closeDue(d.id, DueStatus.CANCELLED) }
        return calcs
    }

    companion object {
        @JvmField
        val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")

        @JvmStatic
        fun isPeriodic(type: String): Boolean = InspectionType.periodic().contains(InspectionType.valueOf(type))
    }
}
