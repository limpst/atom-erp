package com.atomeng.erp.cst

import com.atomeng.erp.cst.domain.fx.CurrencyRules
import com.atomeng.erp.cst.domain.shared.Money
import java.math.BigDecimal
import java.util.Currency
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/** 다통화 금액 규칙(2026-12-03, Notion 설계 아이디어 H) — ISO 4217 자릿수 · 환율 6자리 · KRW 환산 1회 반올림. 합성 값 */
class CurrencyRulesTest {

    private fun bd(s: String) = BigDecimal(s)

    @Test
    @DisplayName("FX: ISO 4217 소수 자릿수 — KRW · VND · JPY 0, USD · EUR · KGS 2, 모르는 코드 · 금속은 거부")
    fun minorDigits() {
        assertThat(CurrencyRules.SUPPORTED.associateWith { CurrencyRules.minorDigits(it) })
            .containsEntry("KRW", 0).containsEntry("VND", 0).containsEntry("JPY", 0)
            .containsEntry("USD", 2).containsEntry("EUR", 2).containsEntry("KGS", 2)
        assertThat(CurrencyRules.requireCurrency("usd")).isEqualTo("USD")
        assertThatThrownBy { CurrencyRules.requireCurrency("ZZZ") }.isInstanceOf(IllegalArgumentException::class.java)
        assertThatThrownBy { CurrencyRules.requireCurrency("XAU") }.hasMessageContaining("minor unit")
        assertThatThrownBy { CurrencyRules.requireCurrency("US") }.isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    @DisplayName("FX: 원통화 금액은 자릿수로 맞추고, 넘는 소수는 반올림하지 않고 거부")
    fun normalizeAmount() {
        assertThat(CurrencyRules.normalizeAmount("USD", bd("10"))).isEqualTo(bd("10.00"))
        assertThat(CurrencyRules.normalizeAmount("USD", bd("10.500"))).isEqualTo(bd("10.50"))
        assertThat(CurrencyRules.normalizeAmount("VND", bd("1500000.0"))).isEqualTo(bd("1500000"))
        assertThatThrownBy { CurrencyRules.normalizeAmount("USD", bd("10.005")) }.hasMessageContaining("소수 2자리")
        assertThatThrownBy { CurrencyRules.normalizeAmount("VND", bd("100.5")) }.hasMessageContaining("소수 0자리")
        assertThatThrownBy { CurrencyRules.normalizeRate(bd("0.0547123")) }.hasMessageContaining("6자리")
        assertThatThrownBy { CurrencyRules.normalizeRate(bd("0")) }.isInstanceOf(IllegalArgumentException::class.java)
        assertThat(CurrencyRules.normalizeRate(bd("1390.5"))).isEqualTo(bd("1390.500000"))
    }

    @Test
    @DisplayName("FX: KRW 환산 = 원통화 × 환율 → 원 단위 HALF_UP 1회, 역환산은 통화 자릿수 HALF_UP (손 계산 대조)")
    fun conversions() {
        // 12,345.67 USD × 1,390.25 = 17,163,567.7175 → 17,163,568
        assertThat(CurrencyRules.toKrw(bd("12345.67"), bd("1390.250000"))).isEqualTo(bd("17163568"))
        // 1,000,000 VND × 0.054712 = 54,712 KRW
        assertThat(CurrencyRules.toKrw(bd("1000000"), bd("0.054712"))).isEqualTo(bd("54712"))
        // 0.5 경계: 1 VND × 0.5 = 0.5 → 1 (HALF_UP)
        assertThat(CurrencyRules.toKrw(bd("1"), bd("0.500000"))).isEqualTo(bd("1"))
        // 250,000 KGS × 16.123456 = 4,030,864 KRW
        assertThat(CurrencyRules.toKrw(bd("250000.00"), bd("16.123456"))).isEqualTo(bd("4030864"))
        // 17,163,568 KRW ÷ 1,390.25 = 12,345.6700… → 12,345.67 USD
        assertThat(CurrencyRules.fromKrw(bd("17163568"), bd("1390.250000"), "USD")).isEqualTo(bd("12345.67"))
        // 54,712 KRW ÷ 0.054712 = 1,000,000 VND (0 자리)
        assertThat(CurrencyRules.fromKrw(bd("54712"), bd("0.054712"), "VND")).isEqualTo(bd("1000000"))
    }

    @Test
    @DisplayName("FX: Money — KRW · USD 자릿수는 예전과 같고(0 · 2), VND · JPY 는 ISO 0 자리")
    fun moneyScale() {
        assertThat(Money.krw(bd("1234.5")).amount).isEqualTo(bd("1235"))
        assertThat(Money(bd("10.005"), Currency.getInstance("USD")).amount).isEqualTo(bd("10.01"))
        assertThat(Money(bd("1500.5"), Currency.getInstance("VND")).amount).isEqualTo(bd("1501"))
        assertThat(Money(bd("99.4"), Currency.getInstance("JPY")).amount).isEqualTo(bd("99"))
        assertThat(Money(bd("1.234"), Currency.getInstance("KGS")).amount).isEqualTo(bd("1.23"))
    }
}
