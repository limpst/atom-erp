package com.atomeng.erp.cst.domain.shared

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Currency
import java.util.Objects

/**
 * 금액 값 객체 (08-IMPL Step 2, NFR-CST-02). BigDecimal + 통화, HALF_UP 일원화. KRW 는 원 단위(scale 0), 외화 scale 2.
 * 부동소수(double/float)는 생성자·연산 어디에도 받지 않는다.
 *
 * Kotlin 전환: Java record 의 compact constructor(scale 정규화)는 @JvmRecord 로 옮길 수 없어, 같은 접근자(amount() · currency()) ·
 * equals · hashCode · toString 을 가진 final class 로 둔다.
 */
class Money(amount: BigDecimal?, currency: Currency?) : Comparable<Money> {

    @get:JvmName("amount")
    val amount: BigDecimal

    @get:JvmName("currency")
    val currency: Currency

    init {
        val a = Objects.requireNonNull(amount, "amount")!!
        val c = Objects.requireNonNull(currency, "currency")!!
        this.currency = c
        this.amount = a.setScale(scaleOf(c), RM)
    }

    fun plus(o: Money): Money {
        sameCurrency(o)
        return Money(amount.add(o.amount), currency)
    }

    fun minus(o: Money): Money {
        sameCurrency(o)
        return Money(amount.subtract(o.amount), currency)
    }

    /** 곱셈은 원 단위로 한 번만 반올림(중간 결과 반올림 금지) */
    fun times(factor: BigDecimal): Money = Money(amount.multiply(factor), currency)

    fun negate(): Money = Money(amount.negate(), currency)

    fun isNegative(): Boolean = amount.signum() < 0

    /** fxRate = 외화 1 단위당 KRW */
    fun toKrw(fxRate: BigDecimal): Money = if (currency == KRW) this else Money(amount.multiply(fxRate), KRW)

    private fun sameCurrency(o: Money) {
        if (currency != o.currency) {
            throw IllegalArgumentException("currency mismatch " + currency + "/" + o.currency)
        }
    }

    override fun compareTo(other: Money): Int {
        sameCurrency(other)
        return amount.compareTo(other.amount)
    }

    /** record 와 같은 의미: 성분별 equals(BigDecimal 은 scale 까지 비교) */
    override fun equals(other: Any?): Boolean =
        this === other || (other is Money && amount == other.amount && currency == other.currency)

    override fun hashCode(): Int = 31 * amount.hashCode() + currency.hashCode()

    override fun toString(): String = "Money[amount=$amount, currency=$currency]"

    companion object {
        @JvmField
        val KRW: Currency = Currency.getInstance("KRW")

        @JvmField
        val RM: RoundingMode = RoundingMode.HALF_UP

        @JvmStatic
        fun krw(won: Long): Money = Money(BigDecimal.valueOf(won), KRW)

        @JvmStatic
        fun krw(v: BigDecimal?): Money = Money(v, KRW)

        @JvmStatic
        fun zero(c: Currency?): Money = Money(BigDecimal.ZERO, c)

        /**
         * 소수 자릿수: KRW 0(예전과 같음). 외화는 ISO 4217 minor unit(2026-12-03 다통화 — VND · JPY 0, USD · EUR · KGS 2),
         * minor unit 이 없는 코드(XAU 등)는 예전처럼 2.
         */
        internal fun scaleOf(c: Currency): Int = if (c == KRW) 0 else c.defaultFractionDigits.let { if (it < 0) 2 else it }
    }
}
