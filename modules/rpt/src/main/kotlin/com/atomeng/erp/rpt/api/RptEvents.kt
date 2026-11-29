package com.atomeng.erp.rpt.api

import com.atomeng.common.events.DomainEvent
import com.atomeng.erp.fac.api.ReportPublishedContract
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/**
 * RPT 발행 이벤트 (설계 06 B6 v0.2 정식 세트 drafted · published · delivered · superseded + snapshot.frozen).
 * payload = 레코드 컴포넌트. 모두 업무 트랜잭션 안에서 core.outbox_event 에 기록된다.
 */
class RptEvents private constructor() {

    /** rpt.snapshot.frozen — 스냅샷 동결 + 사전검증 결과(BLOCKING 수 → FLD 보완 요청) */
    @JvmRecord
    data class SnapshotFrozen(val reportId: UUID, val revisionId: UUID, val snapshotVer: Int, val sha256: String?,
                              val blockingCount: Int) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Report"
        override fun aggregateId(): UUID = reportId

        companion object {
            const val TYPE = "rpt.snapshot.frozen"
        }
    }

    /** rpt.report.drafted (v0.2) — 리비전 최초 compose 완료(CST 진척 마일스톤 "보고서 초안"). 리비전당 1회 */
    @JvmRecord
    data class ReportDrafted(val reportId: UUID, val revisionId: UUID, val projectId: UUID?, val revNo: Int,
                             val composedAt: Instant?) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Report"
        override fun aggregateId(): UUID = reportId

        companion object {
            const val TYPE = "rpt.report.drafted"
        }
    }

    /**
     * rpt.report.published — 발행(불변 보관 + 해시). 필드는 FAC 구독 계약(fac::api [ReportPublishedContract])과
     * 정확히 같다(계약 테스트 RptFacContractTest: 알 수 없는 필드 = 실패). grade = 책임기술자 확정 등급,
     * inspectionType = FAC 점검 종류(RT_REG → REGULAR …, 등급 없는 유형은 null), performedOn = 점검 수행일.
     */
    @JvmRecord
    data class ReportPublished(val reportId: UUID, val revisionId: UUID, val revNo: Int, val projectId: UUID?,
                               val reportType: String?, val buildingIds: List<UUID>?, val grade: String?,
                               val inspectionType: String?, val performedOn: LocalDate?, val approvedBy: UUID?,
                               val pdfSha256: String?) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Report"
        override fun aggregateId(): UUID = reportId

        companion object {
            const val TYPE: String = ReportPublishedContract.TYPE   // "rpt.report.published" — FAC 와 같은 정식명
        }
    }

    /** rpt.report.delivered (v0.2) — 발주처 납품 확인(CST 준공 기성 BR-CST-009 · PTL · SAL) */
    @JvmRecord
    data class ReportDelivered(val reportId: UUID, val revisionId: UUID, val revNo: Int, val projectId: UUID?,
                               val deliveredAt: Instant?, val packageId: UUID?, val receiptAttachmentId: UUID?) :
        DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Report"
        override fun aggregateId(): UUID = reportId

        companion object {
            const val TYPE = "rpt.report.delivered"
        }
    }

    /** rpt.report.superseded — 정정본 발행으로 이전 발행본 대체(BR-RPT-008) */
    @JvmRecord
    data class ReportSuperseded(val reportId: UUID, val oldRevId: UUID, val newRevId: UUID, val oldRevNo: Int,
                                val newRevNo: Int, val reason: String?) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Report"
        override fun aggregateId(): UUID = reportId

        companion object {
            const val TYPE = "rpt.report.superseded"
        }
    }
}
