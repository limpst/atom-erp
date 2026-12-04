package com.atomeng.erp.cst.domain.fx

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Currency

/**
 * 다통화 금액 규칙 (Notion 설계 아이디어 H "해외 · 다국어 지원", 2026-12-03). 부동소수는 받지 않는다.
 *
 * 1. 통화 코드 = ISO 4217 세 글자(java.util.Currency 가 아는 것). 화면 목록은 [SUPPORTED].
 * 2. 원통화 금액 소수 자릿수 = ISO 4217 minor unit(KRW · VND · JPY 0, USD · EUR · KGS 2). 자릿수를 넘으면 **거부**한다
 *    (몰래 반올림하지 않는다). 받은 값은 그 자릿수로 맞춘다(10 → 10.00 USD).
 * 3. 환율 = 외화 1 단위당 KRW, 소수 6자리까지(원장 fx_rate numeric(14,6)). 넘으면 거부.
 * 4. KRW 환산 = 원통화 금액 × 환율 → 원 단위 HALF_UP **1회** 반올림(중간 반올림 없음, Money.times 와 같은 규칙).
 * 5. KRW → 원통화(보기용) = KRW ÷ 환율 → 그 통화 자릿수 HALF_UP.
 */
object CurrencyRules {

    const val KRW: String = "KRW"

    const val RATE_SCALE: Int = 6

    @JvmField
    val RM: RoundingMode = RoundingMode.HALF_UP

    /** 화면 통화 목록(해외 실적: 동티모르 USD · 베트남 VND · 키르기스스탄 KGS + 자주 쓰는 EUR · JPY) */
    @JvmField
    val SUPPORTED: List<String> = listOf("KRW", "USD", "VND", "KGS", "EUR", "JPY")

    /** ISO 4217 통화 코드 검사 → 대문자 코드 */
    @JvmStatic
    fun requireCurrency(code: String?): String {
        val c = code?.uppercase() ?: throw IllegalArgumentException("통화 코드가 없습니다")
        require(Regex("[A-Z]{3}").matches(c)) { "통화 코드는 ISO 4217 세 글자: $code" }
        val cur = try {
            Currency.getInstance(c)
        } catch (e: IllegalArgumentException) {
            throw IllegalArgumentException("모르는 ISO 4217 통화: $code", e)
        }
        require(cur.defaultFractionDigits >= 0) { "금액 통화가 아님(ISO 4217 minor unit 없음): $code" }
        return c
    }

    /** ISO 4217 소수 자릿수 */
    @JvmStatic
    fun minorDigits(code: String): Int = Currency.getInstance(requireCurrency(code)).defaultFractionDigits

    /** 원통화 금액을 통화 자릿수로 — 자릿수를 넘는 소수는 거부 */
    @JvmStatic
    fun normalizeAmount(code: String, amount: BigDecimal?): BigDecimal {
        requireNotNull(amount) { "금액이 없습니다" }
        val d = minorDigits(code)
        val stripped = amount.stripTrailingZeros()
        require(stripped.scale() <= d) { "$code 금액은 소수 ${d}자리까지(ISO 4217): ${amount.toPlainString()}" }
        return amount.setScale(d, RM)
    }

    /** 환율(외화 1 단위당 KRW) — 0 보다 크고 소수 6자리까지 */
    @JvmStatic
    fun normalizeRate(rate: BigDecimal?): BigDecimal {
        requireNotNull(rate) { "환율이 없습니다" }
        require(rate.signum() > 0) { "환율은 0 보다 커야 합니다: ${rate.toPlainString()}" }
        require(rate.stripTrailingZeros().scale() <= RATE_SCALE) { "환율은 소수 ${RATE_SCALE}자리까지: ${rate.toPlainString()}" }
        return rate.setScale(RATE_SCALE, RM)
    }

    /** 원통화 → KRW: 곱한 뒤 원 단위 HALF_UP 1회 */
    @JvmStatic
    fun toKrw(amount: BigDecimal, krwPerUnit: BigDecimal): BigDecimal = amount.multiply(krwPerUnit).setScale(0, RM)

    /** KRW → 원통화(보기용): 나눈 뒤 그 통화 자릿수 HALF_UP */
    @JvmStatic
    fun fromKrw(krw: BigDecimal, krwPerUnit: BigDecimal, code: String): BigDecimal =
        krw.divide(krwPerUnit, minorDigits(code), RM)
}
