package com.atomeng.erp

import com.atomeng.erp.cst.api.CstEvents
import com.atomeng.erp.cst.api.CstSubscriptionContracts
import com.atomeng.erp.fcd.api.FcdEvents
import com.atomeng.erp.fcd.api.FcdSubscriptionContracts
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
 * FCD ↔ CST 이벤트 계약 테스트 — 두 모듈은 서로의 내부를 모르고(fcd 는 core::api · hrq::api 만), payload 만 맞춘다.
 * 알 수 없는 필드는 실패시켜(FAIL_ON_UNKNOWN_PROPERTIES) 이름 · 타입 어긋남을 잡는다.
 */
class FcdCstContractTest {

    @Test
    @DisplayName("fcd.expense.posted · reversed (FCD 발행) = CST 구독 계약(CstSubscriptionContracts) — 이름 · 필드 · 값 왕복 일치")
    fun fcdToCst() {
        val posted = FcdEvents.ExpensePosted(
            UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "WBS-1", "TRAVEL",
            BigDecimal("10909"), BigDecimal("1091"), LocalDate.of(2026, 5, 5), "fcd:" + UUID.randomUUID(),
            UUID.randomUUID(),
        )
        val c = OM.readValue(OM.writeValueAsString(posted), CstSubscriptionContracts.FcdExpensePosted::class.java)
        assertThat(FcdEvents.ExpensePosted.TYPE).isEqualTo(CstSubscriptionContracts.FcdExpensePosted.TYPE)
        assertThat(
            java.util.List.of<Any>(
                c.expenseReportId, c.lineId, c.projectId, c.wbsCode, c.costElement, c.amountKrw,
                c.vatKrw, c.txnDate, c.cardTxnKey, c.employeeId,
            ),
        ).isEqualTo(
            java.util.List.of<Any>(
                posted.expenseReportId, posted.lineId, posted.projectId, posted.wbsCode,
                posted.costElement, posted.amountKrw, posted.vatKrw, posted.txnDate, posted.cardTxnKey,
                posted.employeeId,
            ),
        )
        val rev = FcdEvents.ExpenseReversed(UUID.randomUUID(), UUID.randomUUID(), "부당 판정", LocalDate.of(2026, 5, 20))
        val r = OM.readValue(OM.writeValueAsString(rev), CstSubscriptionContracts.FcdExpenseReversed::class.java)
        assertThat(FcdEvents.ExpenseReversed.TYPE).isEqualTo(CstSubscriptionContracts.FcdExpenseReversed.TYPE)
        assertThat(java.util.List.of<Any>(r.expenseReportId, r.lineId, r.reason, r.reversedOn))
            .isEqualTo(java.util.List.of<Any>(rev.expenseReportId, rev.lineId, rev.reason, rev.reversedOn))
    }

    @Test
    @DisplayName("cst.voucher.synced (CST 발행) = FCD 구독 계약(FcdSubscriptionContracts.CstVoucherSynced)")
    fun cstToFcd() {
        val v = CstEvents.VoucherSynced(
            UUID.randomUUID(), java.util.List.of(UUID.randomUUID()), "DZ-STUB-202605-0001", "202605",
            "SYNCED", "POSTED",
        )
        val f = OM.readValue(OM.writeValueAsString(v), FcdSubscriptionContracts.CstVoucherSynced::class.java)
        assertThat(FcdSubscriptionContracts.CstVoucherSynced.TYPE).isEqualTo(CstEvents.VoucherSynced.TYPE)
        assertThat(java.util.List.of<Any>(f.expenseReportId, f.lineIds, f.douzoneDocNo, f.periodYm, f.status, f.kind))
            .isEqualTo(java.util.List.of<Any>(v.expenseReportId, v.lineIds, v.douzoneDocNo, v.periodYm, v.status, v.kind))
    }

    companion object {
        private val OM: ObjectMapper = ObjectMapper().registerModule(JavaTimeModule())
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, true)
    }
}
