package com.atomeng.erp

import com.atomeng.common.events.EventNames
import com.atomeng.erp.cst.api.CstSubscriptionContracts
import com.atomeng.erp.sal.api.SalEvents
import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/**
 * SAL ↔ CST 이벤트 계약 테스트 (01-IMPL Step 9 "sal.contract.signed 스키마를 CST 컨슈머와 공유").
 * CST 구독 계약(cst::api CstSubscriptionContracts.SalContractSigned)에 실제 SAL 발행 레코드(sal::api SalEvents.ContractSigned)가
 * 이름 · 필드 · 값까지 맞는지 JSON 왕복으로 확인한다. 알 수 없는 필드는 실패(FAIL_ON_UNKNOWN_PROPERTIES).
 */
class SalCstContractTest {

    @Test
    @DisplayName("sal.contract.signed (SAL 발행) = CST 구독 계약 — 산출내역 라인 포함 양방향 왕복")
    fun contractSignedToCst() {
        val ev = SalEvents.ContractSigned(
            UUID.randomUUID(), UUID.randomUUID(), "PRJ-2026-0007", UUID.randomUUID(),
            java.util.List.of(UUID.randomUUID()), UUID.randomUUID(), BigDecimal("72800000"), "KRW", BigDecimal("40.00"),
            LocalDate.of(2026, 10, 19), LocalDate.of(2026, 11, 1), LocalDate.of(2027, 2, 28),
            java.util.List.of(
                SalEvents.EstimateLine(
                    "LABOR", "FIELD", "ADVANCED", BigDecimal("7.50"),
                    BigDecimal("336000"), null, BigDecimal("2520000"),
                ),
                SalEvents.EstimateLine(
                    "EXPENSE", "TRAVEL", null, null, BigDecimal("150000"),
                    BigDecimal("12"), BigDecimal("1800000"),
                ),
            ),
        )
        val json = OM.writeValueAsString(ev)
        val c = OM.readValue(json, CstSubscriptionContracts.SalContractSigned::class.java)
        assertThat(SalEvents.ContractSigned.TYPE).isEqualTo(CstSubscriptionContracts.SalContractSigned.TYPE)
        assertThat(OM.readValue(OM.writeValueAsString(c), SalEvents.ContractSigned::class.java)).isEqualTo(ev)
        assertThat(c.estimateLines).hasSize(2)
        assertThat(c.estimateLines!![0].manDays).isEqualByComparingTo("7.50")
        assertThat(OM.readTree(json).fieldNames()).toIterable().containsExactlyInAnyOrder(
            "contractId", "projectId",
            "projectNo", "clientId", "facilityIds", "estimateId", "amount", "currency", "jointShare", "signedDate",
            "startDate", "endDate", "estimateLines",
        )
    }

    @Test
    @DisplayName("SAL 발행 이벤트명 5종 = 설계 01 B6 v0.3 이름 · {mod}.{aggregate}.{과거형} 규칙(ready-to-sign 은 정식 상태명)")
    fun eventNames() {
        val names: List<String> = java.util.List.of(
            SalEvents.BidNoticeCollected.TYPE, SalEvents.OpportunityStageChanged.TYPE,
            SalEvents.EstimateIssued.TYPE, SalEvents.ContractReadyToSign.TYPE, SalEvents.ContractSigned.TYPE,
        )
        names.forEach { n -> EventNames.requireValid(n) }
        assertThat(names).containsExactly(
            "sal.bid-notice.collected", "sal.opportunity.stage-changed",
            "sal.estimate.issued", "sal.contract.ready-to-sign", "sal.contract.signed",
        )
    }

    companion object {
        private val OM: ObjectMapper = ObjectMapper().registerModule(JavaTimeModule())
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, true)
    }
}
