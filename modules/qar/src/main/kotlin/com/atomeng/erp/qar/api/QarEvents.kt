package com.atomeng.erp.qar.api

import com.atomeng.common.events.DomainEvent
import java.time.Instant
import java.util.UUID

/**
 * QAR 발행 이벤트 (설계 07 B6). payload = 레코드 컴포넌트, 모두 전이 트랜잭션 안에서 core.outbox_event 에 기록된다(NFR-QAR-04).
 * approved · rejected 는 RPT 구독 계약 `RptSubscriptionContracts.QarReviewDecided`(reviewId · revisionId · decidedBy ·
 * comment)를 그대로 포함하고 설계 B6 필드를 덧붙인다(계약 테스트 QarRptContractTest).
 *
 * Kotlin 전환: aggregateId() 는 non-null 로 선언(DomainEvent 가 Kotlin 으로 바뀌어도 맞도록). 집계 id 는 항상 DB 행 id 라 null 이 아니다.
 */
class QarEvents private constructor() {

    /** qar.review.submitted — 제출(라운드 고정): RPT 편집 잠금 확인 · CST 검토 공수 */
    @JvmRecord
    data class ReviewSubmitted(
        val reviewId: UUID?,
        val reportId: UUID?,
        val roundNo: Int,
        val revisionId: UUID?,
        val pdfSha256: String?,
        val ruleVersions: Map<String, String>?,
    ) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Review"
        override fun aggregateId(): UUID = reviewId!!

        companion object {
            const val TYPE = "qar.review.submitted"
        }
    }

    /** qar.review.assigned — 검토자 배정(알림) */
    @JvmRecord
    data class ReviewAssigned(
        val reviewId: UUID?,
        val roundId: UUID?,
        val step: String?,
        val assigneeId: UUID?,
        val assignedBy: String?,
        val dueAt: Instant?,
    ) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Review"
        override fun aggregateId(): UUID = reviewId!!

        companion object {
            const val TYPE = "qar.review.assigned"
        }
    }

    /** qar.review.rejected — RPT: IN_REVIEW → COMPOSING(편집 잠금 해제). comment = 반려 요약 */
    @JvmRecord
    data class ReviewRejected(
        val reviewId: UUID?,
        val revisionId: UUID?,
        val decidedBy: UUID?,
        val comment: String?,
        val roundNo: Int,
        val step: String?,
        val rejectSummary: String?,
        val openCounts: Map<String, Int>?,
    ) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Review"
        override fun aggregateId(): UUID = reviewId!!

        companion object {
            const val TYPE = "qar.review.rejected"
        }
    }

    /** qar.review.approved — RPT: IN_REVIEW → APPROVED(서명 · 발행 가능). waivers = 승인된 WARNING 예외 */
    @JvmRecord
    data class ReviewApproved(
        val reviewId: UUID?,
        val revisionId: UUID?,
        val decidedBy: UUID?,
        val comment: String?,
        val roundNo: Int,
        val approverId: UUID?,
        val waivers: List<UUID>?,
        val pdfSha256: String?,
    ) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Review"
        override fun aggregateId(): UUID = reviewId!!

        companion object {
            const val TYPE = "qar.review.approved"
        }
    }

    /** qar.review.escalated — 라운드 3회 초과 반려(BR-QAR-008, reason=ROUND_LIMIT) */
    @JvmRecord
    data class ReviewEscalated(val reviewId: UUID?, val reason: String?, val roundNo: Int) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Review"
        override fun aggregateId(): UUID = reviewId!!

        companion object {
            const val TYPE = "qar.review.escalated"
        }
    }

    /** qar.ai-finding.decided — AI 제안 채택/기각(AIP 평가셋 · 정밀도) */
    @JvmRecord
    data class AiFindingDecided(
        val findingId: UUID?,
        val roundId: UUID?,
        val decision: String?,
        val reason: String?,
        val category: String?,
        val model: String?,
        val promptHash: String?,
    ) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "AiFinding"
        override fun aggregateId(): UUID = findingId!!

        companion object {
            const val TYPE = "qar.ai-finding.decided"
        }
    }
}
