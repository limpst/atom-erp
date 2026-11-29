package com.atomeng.erp.fac.api

import com.atomeng.common.events.DomainEvent
import java.time.LocalDate
import java.util.UUID

/** FAC 발행 이벤트 (설계 02 B6 정본 이름). payload = 레코드 컴포넌트. */
class FacEvents private constructor() {

    /** fac.building.registered — 소비: SAL, PTL */
    @JvmRecord
    data class BuildingRegistered(
        val buildingId: UUID?,
        val siteId: UUID?,
        val pnu: String?,
        val name: String?,
        val ownerClientId: UUID?,
    ) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Building"
        override fun aggregateId(): UUID? = buildingId

        companion object {
            const val TYPE: String = "fac.building.registered"
        }
    }

    /** fac.building.merged — 중복 병합(source → survivor target), 소비: 전 모듈(참조 갱신, FLD 결함 재매핑) */
    @JvmRecord
    data class BuildingMerged(val sourceId: UUID?, val targetId: UUID?, val movedNodes: Int, val copiedGrades: Int) :
        DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Building"
        override fun aggregateId(): UUID? = sourceId

        companion object {
            const val TYPE: String = "fac.building.merged"
        }
    }

    /** fac.grade.recorded — 소비: PTL, CST, SAL */
    @JvmRecord
    data class GradeRecorded(
        val buildingId: UUID?,
        val grade: String?,
        val previousGrade: String?,
        val inspectionType: String?,
        val performedOn: LocalDate?,
        val reportId: UUID?,
    ) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Building"
        override fun aggregateId(): UUID? = buildingId

        companion object {
            const val TYPE: String = "fac.grade.recorded"
        }
    }

    /** fac.grade.critical-detected — D·E 판정 (BR-FAC-011) */
    @JvmRecord
    data class GradeCriticalDetected(val buildingId: UUID?, val grade: String?) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Building"
        override fun aggregateId(): UUID? = buildingId

        companion object {
            const val TYPE: String = "fac.grade.critical-detected"
        }
    }

    /** fac.inspection.due-approaching — D-180/90/30, 소비: SAL(리드). idempotencyKey = BR-FAC-008 */
    @JvmRecord
    data class InspectionDueApproaching(
        val buildingId: UUID?,
        val inspectionType: String?,
        val dueDate: LocalDate?,
        val threshold: Int,
        val idempotencyKey: String?,
    ) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Building"
        override fun aggregateId(): UUID? = buildingId

        companion object {
            const val TYPE: String = "fac.inspection.due-approaching"
        }
    }

    /** fac.inspection.overdue — 도래일 경과, 소비: SAL, EXEC */
    @JvmRecord
    data class InspectionOverdue(val buildingId: UUID?, val inspectionType: String?, val dueDate: LocalDate?) :
        DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Building"
        override fun aggregateId(): UUID? = buildingId

        companion object {
            const val TYPE: String = "fac.inspection.overdue"
        }
    }

    /**
     * fac.building.demolished — DEM 해체 완료(dem.demolition.completed) 반영으로 시설물 멸실 처리.
     * 진행 중 점검 도래(inspection_due)는 CANCELLED, 이후 주기 계산 대상 아님. 소비: SAL, CST, PTL
     */
    @JvmRecord
    data class BuildingDemolished(
        val buildingId: UUID?,
        val previousStatus: String?,
        val demolishedOn: LocalDate?,
        val projectId: UUID?,
        val cancelledDues: Int,
    ) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Building"
        override fun aggregateId(): UUID? = buildingId

        companion object {
            const val TYPE: String = "fac.building.demolished"
        }
    }
}
