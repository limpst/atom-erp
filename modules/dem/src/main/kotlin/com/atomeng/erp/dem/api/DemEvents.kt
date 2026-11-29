package com.atomeng.erp.dem.api

import com.atomeng.common.events.DomainEvent
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/**
 * DEM 발행 이벤트 (설계 10 v0.3 B6 정본 이름). payload = 레코드 컴포넌트.
 * `dem.demolition.completed` 의 필드는 FAC 구독 계약(fac::api DemolitionCompletedContract)과 정확히 같아야 한다 —
 * 계약 테스트(apps DemFacContractTest)가 JSON 왕복(알 수 없는 필드 = 실패)으로 확인한다.
 */
class DemEvents private constructor() {

    /** dem.work-package.created — 소비: CST(예산 라인) */
    @JvmRecord
    data class WorkPackageCreated(val workPackageId: UUID?, val projectId: UUID?, val packageType: String?,
                                  val facilityId: UUID?) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "WorkPackage"
        override fun aggregateId(): UUID? = workPackageId

        companion object {
            const val TYPE = "dem.work-package.created"
        }
    }

    /** dem.supervisor.assigned — 소비: HRQ(투입 현황), CST */
    @JvmRecord
    data class SupervisorAssigned(val assignmentId: UUID?, val workPackageId: UUID?, val projectId: UUID?,
                                  val employeeId: UUID?, val role: String?, val validFrom: LocalDate?,
                                  val validTo: LocalDate?) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "WorkPackage"
        override fun aggregateId(): UUID? = workPackageId

        companion object {
            const val TYPE = "dem.supervisor.assigned"
        }
    }

    /** dem.supervisor.released — 해제(수동 · HRQ 퇴사). reason = MANUAL · HRQ_TERMINATED */
    @JvmRecord
    data class SupervisorReleased(val assignmentId: UUID?, val workPackageId: UUID?, val employeeId: UUID?,
                                  val releasedOn: LocalDate?, val reason: String?) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "WorkPackage"
        override fun aggregateId(): UUID? = workPackageId

        companion object {
            const val TYPE = "dem.supervisor.released"
        }
    }

    /** dem.supervisor-gap.detected — 감리자 공백(A8: 퇴사 · 자격 만료) → PM · EXEC 알림, 일지 작성 차단 */
    @JvmRecord
    data class SupervisorGapDetected(val workPackageId: UUID?, val projectId: UUID?, val employeeId: UUID?,
                                     val kind: String?, val effectiveOn: LocalDate?) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "WorkPackage"
        override fun aggregateId(): UUID? = workPackageId

        companion object {
            const val TYPE = "dem.supervisor-gap.detected"
        }
    }

    /** dem.daily-log.submitted — 소비: CST(인·일 실적), PTL */
    @JvmRecord
    data class DailyLogSubmitted(val logId: UUID?, val workPackageId: UUID?, val date: LocalDate?, val failCount: Int,
                                 val lateSync: Boolean) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "DailyLog"
        override fun aggregateId(): UUID? = logId

        companion object {
            const val TYPE = "dem.daily-log.submitted"
        }
    }

    /** dem.daily-log.locked — 자동 잠금(BR-DEM-006), 감사 */
    @JvmRecord
    data class DailyLogLocked(val logId: UUID?, val workPackageId: UUID?, val date: LocalDate?,
                              val contentSha256: String?, val wasSubmitted: Boolean) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "DailyLog"
        override fun aggregateId(): UUID? = logId

        companion object {
            const val TYPE = "dem.daily-log.locked"
        }
    }

    /** dem.corrective-order.issued — FAIL 항목 시정지시(CRITICAL 이면 stopWorkRequested) */
    @JvmRecord
    data class CorrectiveOrderIssued(val orderId: UUID?, val orderNo: String?, val workPackageId: UUID?,
                                     val severity: String?, val dueAt: Instant?, val stopWorkRequested: Boolean) :
        DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "WorkPackage"
        override fun aggregateId(): UUID? = workPackageId

        companion object {
            const val TYPE = "dem.corrective-order.issued"
        }
    }

    /** dem.evidence-photo.registered (v0.3) — 해시 검증 통과 사진. 소비: AIP(위험요소 후보 탐지, FR-DEM-020) */
    @JvmRecord
    data class EvidencePhotoRegistered(val photoId: UUID?, val attachmentId: UUID?, val sha256: String?,
                                       val workPackageId: UUID?, val checklistResultId: UUID?) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "EvidencePhoto"
        override fun aggregateId(): UUID? = photoId

        companion object {
            const val TYPE = "dem.evidence-photo.registered"
        }
    }

    @JvmRecord
    data class IssuedRevision(val revisionId: UUID?, val docNo: String?, val revCode: String?, val issuedRev: String?)

    /** dem.revision.issued — Transmittal 발행. 소비: PTL, 영향분석 핸들러 */
    @JvmRecord
    data class RevisionIssued(val transmittalId: UUID?, val transmittalNo: String?, val workPackageId: UUID?,
                              val purpose: String?, val revisions: List<IssuedRevision>?) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Transmittal"
        override fun aggregateId(): UUID? = transmittalId

        companion object {
            const val TYPE = "dem.revision.issued"
        }
    }

    /** dem.comment.closed — 의견 종결. 소비: QAR KPI */
    @JvmRecord
    data class CommentClosed(val commentId: UUID?, val revisionId: UUID?, val previousStatus: String?) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "ReviewComment"
        override fun aggregateId(): UUID? = commentId

        companion object {
            const val TYPE = "dem.comment.closed"
        }
    }

    /**
     * dem.demolition.completed (v0.3) — 해체 완료 신고 접수(프로젝트 COMPLETING 전이). 소비: FAC(건축물 멸실 · 점검주기 중지).
     * 필드 = fac::api DemolitionCompletedContract.
     */
    @JvmRecord
    data class DemolitionCompleted(val projectId: UUID?, val workPackageId: UUID?, val buildingId: UUID?,
                                   val completedOn: LocalDate?, val submissionId: UUID?) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "DemProject"
        override fun aggregateId(): UUID? = projectId

        companion object {
            const val TYPE = "dem.demolition.completed"
        }
    }

    /** dem.project.closed — 완료보고서 제출 · 종료. 소비: CST 정산, SAL 후속 영업 */
    @JvmRecord
    data class ProjectClosed(val projectId: UUID?, val buildingId: UUID?, val closedOn: LocalDate?) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "DemProject"
        override fun aggregateId(): UUID? = projectId

        companion object {
            const val TYPE = "dem.project.closed"
        }
    }
}
