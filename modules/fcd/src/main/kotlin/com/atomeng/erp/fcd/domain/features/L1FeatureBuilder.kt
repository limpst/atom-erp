package com.atomeng.erp.fcd.domain.features

import com.atomeng.erp.fcd.domain.rules.PyOps
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * L1 결정적 특징(tx.*) — Python `detect/features.py` 의 build_features · _limits_and_splits · _recurring 이식.
 * 룰셋 YAML 의 condition_expr 는 이 네임스페이스만 참조하므로, 특징 이름·값 정의를 프로토타입과 똑같이 유지한다.
 *
 * 입력은 순수 값(거래·카드·가맹점·임직원·포트 맥락)이고 DB·Spring 에 의존하지 않는다. 같은 카드 묶음·기간의
 * 거래 전체를 넣어야 일 합계·월 누계·쪼개기·정기결제 판정이 맞다.
 */
class L1FeatureBuilder private constructor() {

    /** 원장 거래(정규화) — seq 는 같은 승인시각일 때의 원장 순서(안정 정렬 키) */
    @JvmRecord
    data class TxnInput(val txnId: String, val seq: Long, val cardId: String, val employeeId: String?,
                        val approvedAt: LocalDateTime, val precision: String?, val amountKrw: Long,
                        val cancelledAmountKrw: Long, val status: String?, val currency: String?, val country: String?,
                        val isOnline: Boolean?, val merchantId: String?, val merchantName: String?,
                        val categoryHint: String?, val pgUnresolved: Boolean) {
        internal fun netAmount(): Long = Math.max(0, amountKrw - cancelledAmountKrw)
    }

    @JvmRecord
    data class CardInfo(val cardType: String?, val status: String?, val closedOn: LocalDate?, val limitPerTxn: Long,
                        val limitDaily: Long, val limitMonthly: Long)

    @JvmRecord
    data class MerchantInfo(val name: String?, val category: String?, val isOnline: Boolean, val country: String?,
                            val blacklisted: Boolean, val relatedParty: Boolean)

    /** L2 포트가 주는 L1 입력(사전결재 · 해외출장 · 상품권 명세) — 없으면 기본값 */
    @JvmRecord
    data class PortInput(val preapproved: Boolean, val preapprovedCat: Boolean, val tripOverseas: Boolean,
                         val giftcardRecipients: Any?) {
        companion object {
            @JvmField
            val NONE: PortInput = PortInput(false, false, false, null)
        }
    }

    /** tx · ctx 는 빌드 뒤에도 채워 넣는 가변 맵(LinkedHashMap) */
    @JvmRecord
    data class Row(val txn: TxnInput, val date: LocalDate, val tx: MutableMap<String, Any?>,
                   val ctx: MutableMap<String, Any?>)

    companion object {
        private val PERSONAL_KW: List<String> = java.util.List.of("생활", "패션", "뷰티", "키즈", "화장품")
        private val HHMM: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

        @JvmStatic
        fun build(txns: List<TxnInput>, cards: Map<String, CardInfo>, merchants: Map<String, MerchantInfo>,
                  resignedOn: Map<String, LocalDate>, port: Map<String, PortInput>,
                  params: Map<String, Any?>, categories: CategoryCatalog, holidays: HolidayCalendar): List<Row> {
            val sorted: MutableList<TxnInput> = ArrayList(txns)
            sorted.sortWith(Comparator.comparing<TxnInput, LocalDateTime> { it.approvedAt }.thenComparingLong { it.seq })
            val nf = PyOps.toInt(params.getOrDefault("night_from", 23L)).toInt()
            val nt = PyOps.toInt(params.getOrDefault("night_to", 6L)).toInt()
            val rows: MutableList<Row> = ArrayList(sorted.size)
            for (t in sorted) {
                // Java 원본: 카드가 없으면 아래 card.closedOn() 에서 NPE — 같은 동작
                val card = cards[t.cardId]!!
                val m: MerchantInfo? = if (t.merchantId == null) null else merchants[t.merchantId]
                var cat: String? = if (m != null) m.category else "UNKNOWN"
                if ("UNKNOWN" == cat && t.categoryHint != null && t.categoryHint.isNotEmpty()) {
                    cat = categories.fromHint(t.categoryHint).orElse("UNKNOWN")
                }
                val emp = t.employeeId
                val at = t.approvedAt
                val d = at.toLocalDate()
                val pol = policy(cat, params)
                val closed = card.closedOn
                val resigned: LocalDate? = if (emp == null) null else resignedOn[emp]
                val inactive = (closed != null && !d.isBefore(closed)) || (resigned != null && !d.isBefore(resigned))
                val hour: Long? = if ("DATE" == t.precision) null else at.hour.toLong()
                val isNight = hour != null && (hour >= nf || hour < nt)
                val pi = port.getOrDefault(t.txnId, PortInput.NONE)
                val tx: MutableMap<String, Any?> = mutableMapOf()
                tx["amount"] = t.netAmount().toDouble()
                tx["gross_amount"] = t.amountKrw.toDouble()
                tx["cancelled"] = "CANCELLED" == t.status
                tx["cancelled_amount"] = t.cancelledAmountKrw.toDouble()
                tx["status"] = t.status
                tx["hour"] = hour
                tx["local_time"] = if (hour != null) at.format(HHMM) else "시각없음"
                tx["date"] = d.toString()
                tx["weekday"] = (d.dayOfWeek.value - 1).toLong()
                tx["precision"] = t.precision
                tx["is_night"] = isNight
                tx["is_deep_night"] = hour != null && 1 <= hour && hour < 5
                tx["is_holiday"] = d.dayOfWeek.value >= 6 || holidays.isHoliday(d)
                tx["category"] = cat
                tx["category_name"] = categories.name(cat)
                tx["policy"] = pol[0]
                tx["cat_max"] = pol[1]
                tx["is_online"] = if (m != null) m.isOnline else true == t.isOnline
                tx["is_overseas"] = "KRW" != t.currency
                val country = if (t.country != null && t.country.isNotEmpty()) t.country else m?.country
                tx["country"] = country
                tx["blacklisted"] = m != null && m.blacklisted
                tx["related_party"] = m != null && m.relatedParty
                tx["pg_unresolved"] = t.pgUnresolved
                tx["merchant_name"] = t.merchantName
                tx["card_id"] = t.cardId
                tx["card_type"] = card.cardType
                tx["card_status"] = if (inactive) card.status else "ACTIVE"
                tx["card_closed_on"] = closed?.toString()
                tx["card_inactive"] = inactive
                tx["limit_txn"] = card.limitPerTxn.toDouble()
                tx["limit_day"] = card.limitDaily.toDouble()
                tx["limit_month"] = card.limitMonthly.toDouble()
                // Java 원본: 온라인 가맹점 이름이 null 이면 NPE — 같은 동작
                tx["online_personal"] = m != null && m.isOnline && PERSONAL_KW.stream().anyMatch { k -> m.name!!.contains(k) }
                tx["preapproved"] = pi.preapproved
                tx["preapproved_cat"] = pi.preapprovedCat
                val ctx: MutableMap<String, Any?> = mutableMapOf()
                ctx["shared_unassigned"] = "SHARED" == card.cardType && emp == null
                ctx["trip_overseas"] = pi.tripOverseas
                ctx["giftcard_recipients"] = pi.giftcardRecipients
                ctx["preapproved"] = pi.preapproved
                ctx["preapproved_cat"] = pi.preapprovedCat
                rows.add(Row(t, d, tx, ctx))
            }
            limitsAndSplits(rows)
            recurring(rows)
            return rows
        }

        private fun policy(cat: String?, params: Map<String, Any?>): Array<Any?> {
            val polObj = params["category_policy"]
            val pol: Map<*, *> = if (polObj is Map<*, *>) polObj else java.util.Map.of<Any, Any>()
            val block = pol["BLOCK"]
            if (block is List<*> && block.contains(cat)) {
                return arrayOf("BLOCK", null)
            }
            val rest = pol["RESTRICT"]
            if (rest is Map<*, *> && rest.containsKey(cat)) {
                return arrayOf("RESTRICT", PyOps.toFloat(rest[cat]))
            }
            return arrayOf("ALLOW", null)
        }

        private fun cancelled(r: Row): Boolean = r.tx["cancelled"] as Boolean

        private fun amt(r: Row): Double = r.tx["amount"] as Double

        private fun limit(r: Row): Double = r.tx["limit_txn"] as Double

        private fun person(r: Row): String = r.txn.employeeId ?: r.txn.cardId

        /** Map.merge(k, v, Double::sum) 와 같은 순서(기존값 + 새 값) */
        private fun mergeSum(m: MutableMap<String, Double>, k: String, v: Double): Double {
            val old = m[k]
            val nv = if (old == null) v else old + v
            m[k] = nv
            return nv
        }

        @JvmStatic
        internal fun limitsAndSplits(rows: List<Row>) {
            val dayTot: MutableMap<String, Double> = hashMapOf()
            val monthCum: MutableMap<String, Double> = hashMapOf()
            for (r in rows) {
                if (cancelled(r)) {
                    r.tx["day_total"] = 0.0
                    r.tx["month_cum"] = 0.0
                    continue
                }
                val kd = r.txn.cardId + "|" + r.date
                mergeSum(dayTot, kd, amt(r))
                val km = r.txn.cardId + "|" + r.date.toString().substring(0, 7)
                val mc = mergeSum(monthCum, km, amt(r))
                r.tx["month_cum"] = mc
            }
            for (r in rows) {
                if (!cancelled(r)) {
                    r.tx["day_total"] = dayTot[r.txn.cardId + "|" + r.date]
                }
                r.tx["hug"] = false
                r.tx["hug_level"] = null
                for (lv in doubleArrayOf(limit(r), 100_000.0, 500_000.0)) {
                    if (0.95 * lv <= amt(r) && amt(r) < lv) {
                        r.tx["hug"] = true
                        r.tx["hug_level"] = lv
                        break
                    }
                }
                r.tx["split_hit"] = false
                r.tx["split_cnt"] = 0L
                r.tx["split_total"] = 0.0
                r.tx["split_intent"] = 0.0
                r.tx["split_group"] = null
                r.tx["split_multi_hit"] = false
                r.tx["split_multi_users"] = 0L
                r.tx["split_multi_total"] = 0.0
            }
            // R-SPLIT: 같은 사용자(카드) · 같은 가맹점 · ±60분, 각 건 ≤ 1회 한도 < 합계 (v3.0 G3.3 의도성)
            val grp: MutableMap<String, MutableList<Row>> = mutableMapOf()
            for (r in rows) {
                if (!cancelled(r)) {
                    grp.computeIfAbsent(person(r) + "|" + r.txn.merchantId) { mutableListOf() }.add(r)
                }
            }
            for (lst in grp.values) {
                if (lst.size < 2) {
                    continue
                }
                lst.sortWith(Comparator.comparing<Row, LocalDateTime> { x -> x.txn.approvedAt })
                for (r in lst) {
                    val win = lst.filter { x ->
                        Math.abs(ChronoUnit.SECONDS.between(r.txn.approvedAt, x.txn.approvedAt)) <= 3600
                    }
                    val lv = limit(r)
                    if (win.size >= 2 && win.all { x -> amt(x) <= lv }) {
                        var tot = 0.0
                        for (x in win) {
                            tot += amt(x)
                        }
                        if (tot > lv) {
                            val mx = win.stream().map { x -> x.txn.approvedAt }.max(Comparator.naturalOrder()).get()
                            val mn = win.stream().map { x -> x.txn.approvedAt }.min(Comparator.naturalOrder()).get()
                            val span = ChronoUnit.SECONDS.between(mn, mx) / 60.0
                            val minAmt = win.stream().mapToDouble { x -> amt(x) }.min().getAsDouble()
                            val intent = 0.5 * minAmt / lv + 0.3 * Math.exp(-span / 30) + 0.2 * 2 / win.size
                            r.tx["split_hit"] = true
                            r.tx["split_cnt"] = win.size.toLong()
                            r.tx["split_total"] = tot
                            r.tx["split_intent"] = PyOps.round(intent, 3)
                            r.tx["split_group"] = win.stream().map { x -> x.txn.txnId }.min(Comparator.naturalOrder()).get()
                        }
                    }
                }
            }
            // R-SPLIT-MULTI: 같은 가맹점 · 10분 창 · 서로 다른 사용자 ≥ 2 · 합계 > 관련 카드 최소 1회 한도, 쪼개기 모양만
            val bym: MutableMap<String, MutableList<Row>> = mutableMapOf()
            for (r in rows) {
                if (!cancelled(r) && !(r.tx["is_online"] as Boolean)) {
                    bym.computeIfAbsent(r.txn.merchantId.toString()) { mutableListOf() }.add(r)
                }
            }
            for (lst in bym.values) {
                if (lst.size < 2) {
                    continue
                }
                lst.sortWith(Comparator.comparing<Row, LocalDateTime> { x -> x.txn.approvedAt })
                var j = 0
                for (i in lst.indices) {
                    val r = lst[i]
                    while (ChronoUnit.SECONDS.between(lst[j].txn.approvedAt, r.txn.approvedAt) > 600) {
                        j++
                    }
                    val win = lst.subList(j, i + 1)
                    val users: MutableSet<String> = hashSetOf()
                    win.forEach { x -> users.add(person(x)) }
                    if (users.size >= 2) {
                        var tot = 0.0
                        for (x in win) {
                            tot += amt(x)
                        }
                        val lv = win.stream().mapToDouble { x -> limit(x) }.min().getAsDouble()
                        val total = tot
                        if (tot > lv && win.all { x -> 0.5 * lv <= amt(x) && amt(x) < lv }) {
                            val minId = win.stream().map { x -> x.txn.txnId }.min(Comparator.naturalOrder()).get()
                            for (x in win) {
                                x.tx["split_multi_hit"] = true
                                x.tx["split_multi_users"] = users.size.toLong()
                                x.tx["split_multi_total"] = total
                                val g = x.tx["split_group"]
                                x.tx["split_group"] = if (PyOps.truthy(g)) g else "M$minId"
                            }
                        }
                    }
                }
            }
        }

        /** 부록 A 결함 3: 같은 카드 · 가맹점이 3개월 이상 유사 일자(±3일) · 유사 금액(±15%)으로 반복 → recurring */
        @JvmStatic
        internal fun recurring(rows: List<Row>) {
            val grp: MutableMap<String, MutableList<Row>> = mutableMapOf()
            for (r in rows) {
                grp.computeIfAbsent(r.txn.cardId + "|" + r.txn.merchantId) { mutableListOf() }.add(r)
                r.tx["recurring"] = false
            }
            for (lst in grp.values) {
                val months: MutableSet<String> = hashSetOf()
                lst.forEach { x -> months.add(x.date.toString().substring(0, 7)) }
                if (months.size < 3) {
                    continue
                }
                val doms = lst.stream().mapToDouble { x -> x.date.dayOfMonth.toDouble() }.toArray()
                val amts = lst.stream().mapToDouble { x -> x.tx["gross_amount"] as Double }.toArray()
                val med = median(amts)
                if (pstd(doms) <= 3.0 && lst.size <= months.size + 2) {
                    for (x in lst) {
                        val g = x.tx["gross_amount"] as Double
                        if (med > 0 && Math.abs(g - med) <= 0.15 * med) {
                            x.tx["recurring"] = true
                        }
                    }
                }
            }
        }

        @JvmStatic
        internal fun median(a: DoubleArray): Double {
            val s = a.clone()
            java.util.Arrays.sort(s)
            val n = s.size
            return if (n % 2 == 1) s[n / 2] else (s[n / 2 - 1] + s[n / 2]) / 2.0
        }

        /** numpy.std (모집단, 2-pass) */
        @JvmStatic
        internal fun pstd(a: DoubleArray): Double {
            var mean = 0.0
            for (x in a) {
                mean += x
            }
            mean /= a.size
            var ss = 0.0
            for (x in a) {
                ss += (x - mean) * (x - mean)
            }
            return Math.sqrt(ss / a.size)
        }
    }
}
