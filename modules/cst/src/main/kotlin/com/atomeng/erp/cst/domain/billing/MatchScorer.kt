package com.atomeng.erp.cst.domain.billing

import com.atomeng.erp.cst.domain.shared.Money
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * 입금 ↔ 청구 짝 점수 (BR-CST-BIL-008, 순수 도메인). 점수 = 금액 50 + 이름 30 + 날짜 20 (0~100).
 * - 금액: 입금액 = 청구 합계(VAT 포함) 50 · 입금액 = 공급가액(VAT 별도 입금) 35 · 그 밖 0
 * - 이름: 정규화한 거래처명과 통장 거래내용의 bigram Dice 유사도 × 30 (HALF_UP). 한쪽이 다른 쪽을 포함하면 30
 * - 날짜: 입금일 − 발행일. 0~30일 20 · 31~90일 10 · 91~180일 5 · 그 밖(발행 전 입금 포함) 0
 *
 * 90점 이상만 자동 짝 후보이고, 확정은 언제나 사람(제안자와 다른 사람)이 한다.
 * 같은 규칙을 Python 으로 따로 구현한 합성 정답(tools/cst_billing_golden_gen.py)과 값이 같아야 한다.
 */
class MatchScorer private constructor() {

    @JvmRecord
    data class Score(val amount: Int, val name: Int, val date: Int) {
        fun total(): Int = amount + name + date

        fun autoCandidate(): Boolean = total() >= AUTO_CANDIDATE_MIN
    }

    companion object {
        const val AUTO_CANDIDATE_MIN: Int = 90

        @JvmStatic
        fun score(invoiceTotal: Money, invoiceSupply: Money, clientName: String?, issueDate: LocalDate?,
                  receiptAmount: Money, payerText: String?, valueDate: LocalDate?): Score =
            Score(amountScore(invoiceTotal, invoiceSupply, receiptAmount), nameScore(clientName, payerText),
                dateScore(issueDate, valueDate))

        @JvmStatic
        internal fun amountScore(total: Money, supply: Money, receipt: Money): Int {
            if (receipt.compareTo(total) == 0) {
                return 50
            }
            return if (receipt.compareTo(supply) == 0) 35 else 0
        }

        @JvmStatic
        internal fun dateScore(issueDate: LocalDate?, valueDate: LocalDate?): Int {
            val lag = ChronoUnit.DAYS.between(issueDate, valueDate)
            if (lag < 0) {
                return 0
            }
            if (lag <= 30) {
                return 20
            }
            if (lag <= 90) {
                return 10
            }
            return if (lag <= 180) 5 else 0
        }

        @JvmStatic
        internal fun nameScore(clientName: String?, payerText: String?): Int {
            val a = PartyName.normalize(clientName)
            val b = PartyName.normalize(payerText)
            if (a.isEmpty() || b.isEmpty()) {
                return 0
            }
            val shorter = if (a.length <= b.length) a else b
            val longer = if (a.length <= b.length) b else a
            if (shorter.length >= 2 && longer.contains(shorter)) {
                return 30
            }
            val ga = bigrams(a)
            val gb = bigrams(b)
            var inter = 0
            for ((k, v) in ga) {
                inter += Math.min(v, gb.getOrDefault(k, 0))
            }
            val sizes = size(ga) + size(gb)
            return BigDecimal.valueOf(30L * 2 * inter).divide(BigDecimal.valueOf(sizes.toLong()), 0, RoundingMode.HALF_UP)
                .intValueExact()
        }

        private fun bigrams(s: String): Map<String, Int> {
            val m = HashMap<String, Int>()
            if (s.length < 2) {
                m.merge(s, 1) { x, y -> x + y }
                return m
            }
            var i = 0
            while (i + 2 <= s.length) {
                m.merge(s.substring(i, i + 2), 1) { x, y -> x + y }
                i++
            }
            return m
        }

        private fun size(m: Map<String, Int>): Int {
            var n = 0
            for (v in m.values) {
                n += v
            }
            return n
        }
    }
}
