package com.atomeng.erp

import com.atomeng.common.events.EventNames
import com.atomeng.erp.qar.api.QarEvents
import com.atomeng.erp.rpt.api.RptSubscriptionContracts.QarReviewDecided
import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.json.JsonMapper
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/**
 * QAR → RPT 이벤트 계약: QAR 의 qar.review.approved/rejected payload 는 RPT 구독 계약 [QarReviewDecided] 의
 * 모든 필드를 같은 이름 · 같은 값으로 포함한다(QAR 은 설계 07 B6 필드를 덧붙일 수 있음 — RPT 는 모르는 필드 무시).
 */
class QarRptContractTest {

    @Test
    @DisplayName("qar.review.approved · rejected payload ⊇ RptSubscriptionContracts.QarReviewDecided(reviewId · revisionId · decidedBy · comment)")
    fun approvedAndRejectedCarryRptContract() {
        val review = UUID.randomUUID()
        val rev = UUID.randomUUID()
        val pm = UUID.randomUUID()
        val contract: List<String> = QarReviewDecided::class.java.recordComponents.map { c -> c.name }
        val approved = QarEvents.ReviewApproved(
            review, rev, pm, "승인", 1, pm, java.util.List.of(UUID.randomUUID()),
            "a".repeat(64),
        )
        val rejected = QarEvents.ReviewRejected(
            review, rev, pm, "반려 요약", 2, "QA_REVIEW", "반려 요약",
            java.util.Map.of("MAJOR", 1),
        )
        for (e in java.util.List.of<Any>(approved, rejected)) {
            val payload: JsonNode = OM.valueToTree(e)
            contract.forEach { f -> assertThat(payload.has(f)).`as`("필드 %s", f).isTrue() }
            val d: QarReviewDecided = OM.convertValue(payload, QarReviewDecided::class.java)
            assertThat(d.reviewId).isEqualTo(review)
            assertThat(d.revisionId).isEqualTo(rev)
            assertThat(d.decidedBy).isEqualTo(pm)
            assertThat(d.comment).isNotBlank()
        }
        assertThat(approved.eventType()).isEqualTo(QarReviewDecided.APPROVED)
        assertThat(rejected.eventType()).isEqualTo(QarReviewDecided.REJECTED)
    }

    @Test
    @DisplayName("QAR 발행 이벤트 이름 규칙({mod}.{aggregate}.{과거형}) 통과")
    fun eventNames() {
        for (t in java.util.List.of(
            QarEvents.ReviewSubmitted.TYPE, QarEvents.ReviewAssigned.TYPE, QarEvents.ReviewRejected.TYPE,
            QarEvents.ReviewApproved.TYPE, QarEvents.ReviewEscalated.TYPE, QarEvents.AiFindingDecided.TYPE,
        )) {
            assertThat(EventNames.requireValid(t)).isEqualTo(t)
        }
    }

    companion object {
        private val OM: ObjectMapper = JsonMapper.builder().findAndAddModules()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build()
    }
}
