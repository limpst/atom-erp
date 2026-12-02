package com.atomeng.erp.fcd.domain.dedup

import com.atomeng.erp.fcd.domain.ingest.CanonicalRow
import java.time.LocalDateTime

/**
 * 원천들로부터 거래 필드 재도출 (BR-FCD-002/007/008, Python `Ledger.recompute` 이식).
 * 금액 · 환율은 매입 &gt; 승인, 승인시각은 정밀도(SECOND&gt;MINUTE&gt;DATE) · 채널(API&gt;EXCEL&gt;CSV),
 * 가맹점 상세는 정보가 더 많은 원천, 취소는 취소키 중복 제외 누적 → 전액이면 CANCELLED, 일부면 PARTIALLY_CANCELLED.
 */
class TxnDerivation private constructor() {

    /** 현재 거래 값(재도출 시 일부 필드는 기존 값 유지) */
    @JvmRecord
    data class Current(val approvalNo: String?, val approvedAt: LocalDateTime?, val precision: String?, val fxRate: Double?,
                       val bizRegNo: String?, val categoryHint: String?, val currency: String?)

    @JvmRecord
    data class Derived(val amountKrw: Long, val approvalAmountKrw: Long?, val fxRate: Double?, val approvedAt: LocalDateTime,
                       val precision: String, val merchantName: String?, val bizRegNo: String?, val categoryHint: String?,
                       val approvalNo: String?, val cancelledAmountKrw: Long, val status: String)

    companion object {
        private val CH: Map<String, Int> = java.util.Map.of("API", 3, "EXCEL", 2, "CSV", 1)
        private val PREC: Map<String, Int> = java.util.Map.of("SECOND", 3, "MINUTE", 2, "DATE", 1)

        /** @param sources 분리되지 않은 원천(부착 순서). 승인 · 매입 원천이 없으면 null */
        @JvmStatic
        fun derive(cur: Current, sources: List<CanonicalRow>, fallbackMerchant: String?): Derived? {
            val main = sources.filter { r -> r.kind == "APPROVAL" || r.kind == "PURCHASE" }
            if (main.isEmpty()) {
                return null
            }
            val purch = main.filter { r -> r.kind == "PURCHASE" }
            val appr = main.filter { r -> r.kind == "APPROVAL" }
            val amount: Long = if (purch.isNotEmpty()) purch[0].amountKrw else appr[0].amountKrw
            val approvalAmount: Long? = if (appr.isNotEmpty()) appr[0].amountKrw else null
            var fx = cur.fxRate
            if (purch.isNotEmpty()) {
                val pfx = purch[0].fxRate
                if (pfx != null && pfx != 0.0) {
                    fx = pfx
                }
            }
            // max(): 같은 키면 먼저 온 원천(Python max 와 같음)
            var timed = main[0]
            for (r in main) {
                if (cmpTimed(r, timed) > 0) {
                    timed = r
                }
            }
            var rich = main[0]
            val rk = richKey()
            for (r in main) {
                if (rk.compare(r, rich) > 0) {
                    rich = r
                }
            }
            val merchant = rich.merchantName ?: fallbackMerchant
            val richBiz = rich.bizRegNo
            val biz = if (richBiz != null && richBiz.isNotEmpty()) richBiz else cur.bizRegNo
            val richHint = rich.categoryHint
            val hint = if (richHint != null && richHint.isNotEmpty()) richHint else cur.categoryHint
            var approvalNo = cur.approvalNo
            if (approvalNo == null || approvalNo.isEmpty()) {
                approvalNo = main.stream().map { it.approvalNo }.filter { x -> x != null && x.isNotEmpty() }.findFirst()
                    .orElse(null)
            }
            val cancels = sources.filter { r -> r.kind == "CANCEL" }
            var cancelled = 0L
            val seen: MutableSet<String> = hashSetOf()
            for (c in cancels) {
                if (seen.add(DedupEngine.cancelKey(c))) {
                    cancelled += c.cancelAmount ?: 0L
                }
            }
            val ref: Long = if (approvalAmount != null && approvalAmount != 0L) approvalAmount else amount
            val explicitFull = cancels.any { c -> c.partial == false && (c.cancelAmount ?: 0L) >= ref }
            val overseas = "KRW" != cur.currency
            val status: String
            if (cancelled > 0 && (explicitFull || cancelled >= amount || (overseas && cancelled >= 0.98 * amount))) {
                cancelled = Math.max(cancelled, amount)
                status = "CANCELLED"
            } else if (cancelled > 0) {
                status = "PARTIALLY_CANCELLED"
            } else {
                status = if (purch.isNotEmpty()) "PURCHASED" else "APPROVED"
            }
            return Derived(amount, approvalAmount, fx, timed.approvedAt, timed.precision, merchant, biz, hint,
                approvalNo, cancelled, status)
        }

        /** Java 원본은 Map.get 결과를 int 로 언박싱(모르는 값이면 NPE) — 같은 동작 */
        private fun cmpTimed(a: CanonicalRow, b: CanonicalRow): Int {
            val c = Integer.compare(PREC[a.precision]!!, PREC[b.precision]!!)
            return if (c != 0) c else Integer.compare(CH[a.channel]!!, CH[b.channel]!!)
        }

        /** 사업자번호 있음 → 업종 힌트 있음 → 가맹점명 길이 (false &lt; true) */
        private fun richKey(): Comparator<CanonicalRow> =
            compareBy<CanonicalRow>(
                { r -> r.bizRegNo != null && r.bizRegNo.isNotEmpty() },
                { r -> r.categoryHint != null && r.categoryHint.isNotEmpty() },
                { r -> r.merchantName?.length ?: 0 },
            )
    }
}
