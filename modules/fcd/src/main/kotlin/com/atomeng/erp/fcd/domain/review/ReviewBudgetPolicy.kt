package com.atomeng.erp.fcd.domain.review

import java.util.Comparator

/**
 * 월 예산 검토 큐 정책 — 거래 1,000건당 k건을 점수 상위 순으로 검토(프로토타입 라운드 3–5 채택 운영 정책,
 * Python `experiments.budget_flag`: kk = round(n·k/1000), 점수 내림차순 안정 정렬 상위 kk).
 * 운영 보완: minScore 미만은 예산이 남아도 뽑지 않는다(0점 거래 소명 요청 방지 — 프로토타입은 0).
 */
object ReviewBudgetPolicy {

    @JvmRecord
    data class Candidate(val txnId: String, val score: Int, val order: Long)

    @JvmStatic
    fun budget(nTxn: Int, kPer1000: Double): Int = Math.rint(nTxn * kPer1000 / 1000.0).toInt()

    @JvmStatic
    fun select(monthTxns: List<Candidate>, kPer1000: Double, minScore: Int): List<Candidate> {
        val kk = budget(monthTxns.size, kPer1000)
        val sorted = ArrayList(monthTxns)
        sorted.sortWith(Comparator.comparingLong { c: Candidate -> c.order })                 // 원래 순서
        sorted.sortWith(Comparator.comparingInt { c: Candidate -> c.score }.reversed())       // 안정 정렬(동점은 원래 순서)
        val out = mutableListOf<Candidate>()
        for (c in sorted) {
            if (out.size >= kk) {
                break
            }
            if (c.score >= minScore) {
                out.add(c)
            }
        }
        return out
    }
}
