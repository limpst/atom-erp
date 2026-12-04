package com.atomeng.erp.cst

import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.cst.adapter.out.external.StubDouzoneVoucherAdapter
import com.atomeng.erp.cst.application.FxAccountMappingService
import com.atomeng.erp.cst.application.FxAccountMappingService.Mapping
import com.atomeng.erp.cst.application.port.DouzoneVoucherPort.FxRevaluationVoucherRequest
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.mockito.Mockito

/** 묶음 V — 더존 전표 스텁이 V0081 계정 매핑을 읽어 환산손익 전표 행을 만든다. 계정 코드 · 금액은 모두 합성 값 */
class FxRevaluationVoucherStubTest {

    private val date: LocalDate = LocalDate.of(2032, 2, 29)
    private val gain = Mapping(UUID.randomUUID(), "ATOM", LocalDate.of(2032, 1, 1), "GAIN", "UNREALIZED", "T9001", "합성 환산이익")
    private val loss = Mapping(UUID.randomUUID(), "ATOM", LocalDate.of(2032, 1, 1), "LOSS", "UNREALIZED", "T9002", "합성 환산손실")

    private fun adapter(vararg found: Mapping): StubDouzoneVoucherAdapter {
        val m = Mockito.mock(FxAccountMappingService::class.java)
        for (f in found) {
            Mockito.`when`(m.find("ATOM", f.gainLoss, date)).thenReturn(f)
        }
        return StubDouzoneVoucherAdapter(m)
    }

    private fun req(reversed: String?, posted: String?) = FxRevaluationVoucherRequest(UUID.nameUUIDFromBytes("r1".toByteArray()),
        "ATOM", "PRJ-2032-0001", "EUR", date, "203202", reversed?.let { BigDecimal(it) }, posted?.let { BigDecimal(it) })

    @Test
    @DisplayName("이익 누계 +5,000,000: 대변 환산이익(매핑 계정 코드) + 차변 상대 계정(코드 없음 ⚠️) · 전표번호 결정적")
    fun gainOnly() {
        val v = adapter(gain).syncFxRevaluationVoucher(req(null, "5000000"))
        assertThat(v.docNo).startsWith("DZ-STUB-203202-FX").hasSize("DZ-STUB-203202-FX".length + 8)
        assertThat(v.docNo).isEqualTo(adapter(gain).syncFxRevaluationVoucher(req(null, "5000000")).docNo)
        assertThat(v.lines.map { listOf(it.side, it.accountCode, it.amountKrw.toPlainString()) })
            .containsExactly(listOf("CREDIT", "T9001", "5000000"), listOf("DEBIT", null, "5000000"))
        assertThat(v.lines[0].accountName).isEqualTo("합성 환산이익")
        assertThat(v.lines[1].accountName).contains("확인 필요")
    }

    @Test
    @DisplayName("직전 +5,000,000 역분개 + 새 누계 −2,000,000: 차변 환산이익 · 차변 환산손실 · 대변 상대 계정 7,000,000 (차대 일치)")
    fun reversalThenLoss() {
        val v = adapter(gain, loss).syncFxRevaluationVoucher(req("5000000", "-2000000"))
        assertThat(v.lines.map { listOf(it.side, it.accountCode, it.amountKrw.toPlainString()) }).containsExactly(
            listOf("DEBIT", "T9001", "5000000"), listOf("DEBIT", "T9002", "2000000"), listOf("CREDIT", null, "7000000"))
        val debit = v.lines.filter { it.side == "DEBIT" }.fold(BigDecimal.ZERO) { a, l -> a.add(l.amountKrw) }
        val credit = v.lines.filter { it.side == "CREDIT" }.fold(BigDecimal.ZERO) { a, l -> a.add(l.amountKrw) }
        assertThat(debit).isEqualByComparingTo(credit)
    }

    @Test
    @DisplayName("손실 매핑이 없으면 CST-422-081 — 무엇이 빠졌는지(외화환산손실 · 회사 · 평가일) 오류에 담는다")
    fun missingMapping() {
        assertThatThrownBy { adapter(gain).syncFxRevaluationVoucher(req("5000000", "-2000000")) }
            .isInstanceOf(DomainException::class.java)
            .hasMessageContaining("외화환산손실(LOSS)").hasMessageContaining("ATOM").hasMessageContaining("2032-02-29")
            .satisfies({ e ->
                val d = e as DomainException
                assertThat(d.code()).isEqualTo("CST-422-081")
                assertThat(d.properties()["missingGainLoss"]).isEqualTo(listOf("LOSS"))
            })
        assertThatThrownBy { adapter().syncFxRevaluationVoucher(req(null, "1")) }.hasMessageContaining("외화환산이익(GAIN)")
    }
}
