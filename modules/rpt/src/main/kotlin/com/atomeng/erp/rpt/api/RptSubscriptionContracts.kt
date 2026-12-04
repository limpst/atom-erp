package com.atomeng.erp.rpt.api

import java.time.LocalDate
import java.util.UUID

/**
 * RPT 구독 계약 — RPT 가 읽는 최소 필드를 RPT 쪽에 고정한다(설계 06 B6 구독). 생산자는 QAR 모듈(07)
 * `QarEvents.ReviewApproved/ReviewRejected` — 설계 07 B6 필드를 더 갖지만 이 4개 필드는 항상 포함(QarRptContractTest).
 * `qar.review.approved` → IN_REVIEW → APPROVED, `qar.review.rejected` → COMPOSING.
 */
class RptSubscriptionContracts private constructor() {

    @JvmRecord
    data class QarReviewDecided(val reviewId: UUID?, val revisionId: UUID?, val decidedBy: UUID?, val comment: String?) {
        companion object {
            const val APPROVED = "qar.review.approved"
            const val REJECTED = "qar.review.rejected"
        }
    }

    /**
     * fld.survey.completed (설계 05 v0.2 B6.2) — 조사 회차의 모든 구역 잠금 → 보고서 작성 가능 신호 · 스냅샷 원천 워터마크.
     * 생산자 fld::api FldEvents.SurveyCompleted 와 필드가 같아야 한다(FldContractTest).
     */
    @JvmRecord
    data class FldSurveyCompleted(val roundId: UUID?, val projectId: UUID?, val buildingId: UUID?, val roundNo: Int,
                                  val surveyType: String?, val zoneCount: Int, val defectCount: Int, val lastSeq: Long,
                                  val completedOn: LocalDate?) {
        companion object {
            const val TYPE = "fld.survey.completed"
        }
    }
}
