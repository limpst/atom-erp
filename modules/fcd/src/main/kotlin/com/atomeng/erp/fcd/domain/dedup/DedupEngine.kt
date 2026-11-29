package com.atomeng.erp.fcd.domain.dedup

import com.atomeng.erp.fcd.domain.ingest.CanonicalRow
import com.atomeng.erp.fcd.domain.ingest.MerchantText
import com.atomeng.erp.fcd.domain.rules.PyOps
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.Objects
import java.util.UUID
import java.util.regex.Pattern

/**
 * 채널 간 중복 제거 · 병합 판정 (설계 B7.2 · BR-FCD-002/003/007, Python `ingest/ledger.py decide` 이식).
 * 결정(decide)은 쓰기가 없어 미리보기(드라이런)와 커밋이 같은 코드 경로를 탄다.
 * 1. 원천 원문 해시가 같으면 완전 중복(DUPLICATE)
 * 2. 승인번호 있음: 같은 카드 · 승인번호 · ±1일 · 금액 일치(해외 ±2%) → 병합(분·금액 정확 = NATURAL_KEY, 아니면 APPROVAL_NO)
 * 3. 퍼지: 같은 카드 · ±1일 · 금액 ±2% 후보 중 S = Σw·s/Σw(시간 .35 · 금액 .35 · 가맹점 .20 · 승인번호 .10)
 *    ≥ 0.92 자동 병합, 0.75–0.92 확인 큐, 미만 신규
 * 4. 같은 채널 · 종류 원천은 거래당 1개(같은 파일 안 동일 행 2개 = 별개 거래, TC-FCD-011)
 */
class DedupEngine private constructor() {

    /** 원장 거래 스냅샷(판정에 필요한 값만) */
    @JvmRecord
    data class TxnView(val id: UUID, val cardId: UUID?, val approvalNo: String?, val approvedAt: LocalDateTime,
                       val precision: String?, val amountKrw: Long, val approvalAmountKrw: Long?, val currency: String?,
                       val merchantName: String?, val bizRegNo: String?, val cancelKeys: List<String>) {
        fun overseas(): Boolean = "KRW" != currency

        internal fun refAmount(): Long =
            if (approvalAmountKrw != null && approvalAmountKrw != 0L) approvalAmountKrw else amountKrw
    }

    /** 원장 조회 포트 (JDBC 구현은 adapter) — 목록은 원장 생성 순서 */
    interface LedgerLookup {
        fun rawHashExists(channel: String, kind: String, rawHash: String): Boolean

        fun byApproval(cardId: UUID?, approvalNo: String): List<TxnView>

        fun byCardDay(cardId: UUID?, day: LocalDate): List<TxnView>

        fun hasSameChannelKind(txnId: UUID, channel: String, kind: String): Boolean
    }

    @JvmRecord
    data class Decision(val bucket: String, val txnId: UUID?, val method: String, val score: Double?,
                        val features: Map<String, Any?>) {
        companion object {
            @JvmStatic
            internal fun of(bucket: String): Decision =
                Decision(bucket, null, if (bucket == "NEW") "NEW" else bucket, null, java.util.Map.of())
        }
    }

    companion object {
        const val AUTO_MERGE: Double = 0.92
        const val REVIEW_MIN: Double = 0.75

        private val PIPE: Pattern = Pattern.compile("\\|")

        @JvmStatic
        fun decide(r: CanonicalRow, l: LedgerLookup): Decision {
            if (l.rawHashExists(r.channel, r.kind, r.rawHash)) {
                return Decision("DUPLICATE", null, "RAW_HASH", null, java.util.Map.of())
            }
            if ("CANCEL" == r.kind) {
                return decideCancel(r, l)
            }
            if (r.approvalNo != null) {
                for (t in l.byApproval(r.cardId, r.approvalNo)) {
                    if (Math.abs(ChronoUnit.DAYS.between(r.approvedAt.toLocalDate(), t.approvedAt.toLocalDate())) > 1) {
                        continue
                    }
                    if (l.hasSameChannelKind(t.id, r.channel, r.kind)) {
                        continue
                    }
                    val ref = t.refAmount()
                    val exact = r.amountKrw == ref || r.amountKrw == t.amountKrw
                    val fxOk = (r.isOverseas() || t.overseas()) && Math.abs(r.amountKrw - ref) <= 0.02 * Math.max(ref, 1L)
                    if (!(exact || fxOk)) {
                        continue
                    }
                    val sameMin = "DATE" != r.precision && "DATE" != t.precision
                        && r.approvedAt.withSecond(0).withNano(0) == t.approvedAt.withSecond(0).withNano(0)
                    return Decision("MERGED", t.id, if (sameMin && exact) "NATURAL_KEY" else "APPROVAL_NO", 1.0,
                        java.util.Map.of())
                }
            }
            var best: TxnView? = null
            var bestS = 0.0
            var bestF: Map<String, Any?> = java.util.Map.of()
            for (k in -1..1) {
                for (t in l.byCardDay(r.cardId, r.approvedAt.toLocalDate().plusDays(k.toLong()))) {
                    if (r.approvalNo != null && t.approvalNo != null && r.approvalNo != t.approvalNo) {
                        continue
                    }
                    if (l.hasSameChannelKind(t.id, r.channel, r.kind)) {
                        continue
                    }
                    val ref = t.refAmount()
                    if (Math.abs(r.amountKrw - ref) > 0.02 * Math.max(ref, 1L)) {
                        continue
                    }
                    val f: MutableMap<String, Any?> = LinkedHashMap()
                    val s = fuzzyScore(r, t, MerchantText.normalize(t.merchantName, true), f)
                    if (s > bestS) {
                        best = t
                        bestS = s
                        bestF = f
                    }
                }
            }
            if (best != null && bestS >= AUTO_MERGE) {
                return Decision("MERGED", best.id, "FUZZY", PyOps.round(bestS, 4), bestF)
            }
            if (best != null && bestS >= REVIEW_MIN) {
                return Decision("REVIEW", best.id, "FUZZY", PyOps.round(bestS, 4), bestF)
            }
            return Decision.of("NEW")
        }

        /** B7.2 퍼지 점수 */
        @JvmStatic
        fun fuzzyScore(r: CanonicalRow, t: TxnView, merchNormT: String, feats: MutableMap<String, Any?>): Double {
            val sTime: Double
            if ("DATE" == r.precision || "DATE" == t.precision) {
                sTime = if (r.approvedAt.toLocalDate() == t.approvedAt.toLocalDate()) 0.7 else 0.0
            } else {
                val mins = Math.abs(Duration.between(r.approvedAt, t.approvedAt).toMillis()) / 60000.0
                sTime = Math.max(0.0, 1 - mins / 10)
            }
            feats["s_time"] = sTime
            val ref = t.refAmount()
            val sAmt: Double = if (r.isOverseas() || t.overseas()) {
                Math.max(0.0, 1 - Math.abs(r.amountKrw - ref) / (0.02 * Math.max(ref, 1L)))
            } else {
                if (r.amountKrw == ref || r.amountKrw == t.amountKrw) 1.0 else 0.0
            }
            feats["s_amt"] = sAmt
            val sM = if (r.bizRegNo != null && t.bizRegNo != null && r.bizRegNo == t.bizRegNo) {
                1.0
            } else {
                MerchantText.jaroWinkler(r.merchantNorm(), merchNormT)
            }
            feats["s_merch"] = PyOps.round(sM, 4)
            var num = 0.35 * sTime + 0.35 * sAmt + 0.20 * sM
            var den = 0.90
            if (r.approvalNo != null && t.approvalNo != null) {
                num += 0.10
                den += 0.10
            }
            return num / den
        }

        /** 취소 식별키(금액|일자) — 채널 간 중복 취소 방지 */
        @JvmStatic
        fun cancelKey(r: CanonicalRow): String {
            val at = r.cancelAt ?: r.approvedAt
            return r.cancelAmount.toString() + "|" + at.toLocalDate()
        }

        @JvmStatic
        internal fun decideCancel(r: CanonicalRow, l: LedgerLookup): Decision {
            val t = findOriginal(r, l) ?: return Decision("ORPHAN_CANCEL", null, "ORPHAN", null, java.util.Map.of())
            val key = cancelKey(r)
            val kp = PIPE.split(key)
            for (k in t.cancelKeys) {
                val p = PIPE.split(k)
                val sameAmt = Objects.equals(p[0], kp[0])
                val days = Math.abs(ChronoUnit.DAYS.between(LocalDate.parse(p[1]), LocalDate.parse(kp[1])))
                if (k == key || (days <= 1 && sameAmt)) {
                    return Decision("CANCEL_DUP", t.id, "CANCEL", null, java.util.Map.of())
                }
            }
            return Decision("CANCEL", t.id, "CANCEL", null, java.util.Map.of())
        }

        @JvmStatic
        internal fun findOriginal(r: CanonicalRow, l: LedgerLookup): TxnView? {
            val at = r.cancelAt ?: r.approvedAt
            if (r.approvalNo != null) {
                var best: TxnView? = null
                for (t in l.byApproval(r.cardId, r.approvalNo)) {
                    val d = Duration.between(t.approvedAt, at)
                    if (d >= Duration.ofDays(-2) && d <= Duration.ofDays(31)
                        && (best == null || t.approvedAt.isAfter(best.approvedAt))) {
                        best = t
                    }
                }
                if (best != null) {
                    return best
                }
            }
            // 승인번호 없는 취소: 같은 카드 · 가맹점 유사 · 금액 ≤ 원승인 · 30일 이내
            var best: TxnView? = null
            var bs = 0.0
            for (k in 0 until 31) {
                for (t in l.byCardDay(r.cardId, at.toLocalDate().minusDays(k.toLong()))) {
                    val ca = r.cancelAmount ?: 0L
                    if (ca > t.amountKrw) {
                        continue
                    }
                    val s = MerchantText.jaroWinkler(r.merchantNorm(), MerchantText.normalize(t.merchantName, true))
                    if (s > bs && s >= 0.9) {
                        best = t
                        bs = s
                    }
                }
            }
            return best
        }
    }
}
