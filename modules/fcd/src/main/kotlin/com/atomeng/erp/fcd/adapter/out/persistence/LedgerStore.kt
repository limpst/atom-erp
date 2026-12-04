package com.atomeng.erp.fcd.adapter.out.persistence

import com.atomeng.common.core.UuidV7
import com.atomeng.erp.fcd.domain.dedup.DedupEngine
import com.atomeng.erp.fcd.domain.dedup.DedupEngine.TxnView
import com.atomeng.erp.fcd.domain.dedup.TxnDerivation
import com.atomeng.erp.fcd.domain.ingest.CanonicalRow
import com.atomeng.erp.fcd.domain.ingest.MerchantText
import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.databind.ObjectMapper
import java.math.BigDecimal
import java.sql.ResultSet
import java.sql.SQLException
import java.sql.Timestamp
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Optional
import java.util.UUID
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowCallbackHandler
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Repository

/**
 * 정규화 거래 원장 저장소 — [DedupEngine.LedgerLookup] 구현(판정 조회) + 적용(거래 · 원천 쓰기 · 재도출 · 고아 취소 재매칭).
 * 원장에서 제외된 거래(removed_at)와 분리된 원천(detached)은 모든 조회에서 빠진다.
 */
@Repository
class LedgerStore(
    private val jdbc: JdbcTemplate,
    private val om: ObjectMapper,
) : DedupEngine.LedgerLookup {

    // ------------------------------------------------------------------ JSON

    fun toJson(o: Any?): String {
        try {
            return om.writeValueAsString(o)
        } catch (e: JsonProcessingException) {
            throw IllegalStateException(e)
        }
    }

    fun canonical(json: String?): CanonicalRow {
        try {
            return om.readValue(json, CanonicalRow::class.java)
        } catch (e: JsonProcessingException) {
            throw IllegalStateException(e)
        }
    }

    // ------------------------------------------------------------------ LedgerLookup

    override fun rawHashExists(channel: String, kind: String, rawHash: String): Boolean =
        jdbc.queryForObject(
            """
            SELECT EXISTS (SELECT 1 FROM fcd.txn_source WHERE channel = ? AND kind = ? AND raw_hash = ? AND NOT detached)
            """.trimIndent(),
            Boolean::class.javaObjectType, channel, kind, rawHash,
        ) == true

    @Throws(SQLException::class)
    private fun view(rs: ResultSet): TxnView {
        val aa: BigDecimal? = rs.getBigDecimal("approval_amount_krw")
        @Suppress("UNCHECKED_CAST") // PostgreSQL text[] → String[]
        val keys = rs.getArray("cancel_keys").array as Array<String>
        return TxnView(
            rs.getObject("id", UUID::class.java), rs.getObject("card_id", UUID::class.java), rs.getString("approval_no"),
            rs.getTimestamp("approved_at").toLocalDateTime(), rs.getString("approved_at_precision"),
            rs.getBigDecimal("amount_krw").longValueExact(), aa?.longValueExact(),
            rs.getString("currency"), rs.getString("merchant_name"), rs.getString("biz_reg_no"), java.util.List.of(*keys),
        )
    }

    override fun byApproval(cardId: UUID?, approvalNo: String): List<TxnView> =
        jdbc.query(
            "$VIEW_SQL WHERE t.card_id = ? AND t.approval_no = ? AND t.removed_at IS NULL ORDER BY t.seq",
            RowMapper { rs, _ -> view(rs) }, cardId, approvalNo,
        )

    override fun byCardDay(cardId: UUID?, day: LocalDate): List<TxnView> =
        jdbc.query(
            "$VIEW_SQL WHERE t.card_id = ? AND t.approved_at >= ? AND t.approved_at < ? " +
                "AND t.removed_at IS NULL ORDER BY t.seq",
            RowMapper { rs, _ -> view(rs) }, cardId,
            Timestamp.valueOf(day.atStartOfDay()), Timestamp.valueOf(day.plusDays(1).atStartOfDay()),
        )

    override fun hasSameChannelKind(txnId: UUID, channel: String, kind: String): Boolean =
        jdbc.queryForObject(
            """
            SELECT EXISTS (SELECT 1 FROM fcd.txn_source WHERE txn_id = ? AND channel = ? AND kind = ? AND NOT detached)
            """.trimIndent(),
            Boolean::class.javaObjectType, txnId, channel, kind,
        ) == true

    // ------------------------------------------------------------------ 쓰기

    fun insertTxn(r: CanonicalRow, merchantId: UUID?, pg: Boolean, batchId: UUID?, employeeId: UUID?): UUID {
        val id = UuidV7.next()
        jdbc.update(
            """
            INSERT INTO fcd.txn(id, card_id, employee_id, attribution, approval_no, approved_at, approved_at_precision,
                                amount_krw, approval_amount_krw, currency, amount_foreign, fx_rate, is_online, country,
                                merchant_id, merchant_name, biz_reg_no, category_hint, pg_unresolved, status,
                                created_batch_id)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent(),
            id, r.cardId, employeeId, if (employeeId == null) "UNASSIGNED" else "RESOLVED", r.approvalNo,
            Timestamp.valueOf(r.approvedAt), r.precision, r.amountKrw,
            if ("APPROVAL" == r.kind) r.amountKrw else null, r.currency, r.amountForeign, r.fxRate,
            r.isOnline, r.country, merchantId, r.merchantName, r.bizRegNo, r.categoryHint, pg,
            if ("PURCHASE" == r.kind) "PURCHASED" else "APPROVED", batchId,
        )
        return id
    }

    fun attachSource(txnId: UUID?, r: CanonicalRow, batchId: UUID?, method: String?, score: Double?, cancelKey: String?): UUID {
        val id = UuidV7.next()
        jdbc.update(
            """
            INSERT INTO fcd.txn_source(id, txn_id, channel, kind, batch_id, row_no, canonical, raw_hash, match_method,
                                       match_score, cancel_key)
            VALUES (?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?, ?)
            """.trimIndent(),
            id, txnId, r.channel, r.kind, batchId, r.rowNo, toJson(r), r.rawHash, method, score, cancelKey,
        )
        return id
    }

    @JvmRecord
    data class SourceRow(
        val id: UUID?, val txnId: UUID?, val batchId: UUID?, val kind: String?, val matchMethod: String?,
        val row: CanonicalRow,
    )

    fun sourcesOf(txnId: UUID?): List<SourceRow> =
        jdbc.query(
            "SELECT id, txn_id, batch_id, kind, match_method, canonical::text AS c FROM fcd.txn_source " +
                "WHERE txn_id = ? AND NOT detached ORDER BY seq",
            RowMapper { rs, _ ->
                SourceRow(
                    rs.getObject("id", UUID::class.java), rs.getObject("txn_id", UUID::class.java),
                    rs.getObject("batch_id", UUID::class.java), rs.getString("kind"), rs.getString("match_method"),
                    canonical(rs.getString("c")),
                )
            },
            txnId,
        )

    /** 원천들로부터 거래 필드 재도출 + 자연키 · 귀속 갱신 (BR-FCD-002/006/007/008) */
    fun recompute(txnId: UUID?) {
        val t: Map<String, Any?> = jdbc.queryForMap(
            """
            SELECT t.approval_no, t.approved_at, t.approved_at_precision, t.fx_rate, t.biz_reg_no, t.category_hint,
                   t.currency, t.merchant_name, c.card_token
              FROM fcd.txn t JOIN fcd.card c ON c.id = t.card_id WHERE t.id = ?
            """.trimIndent(),
            txnId,
        )
        val rows: List<CanonicalRow> = sourcesOf(txnId).map { it.row }
        val fx = t["fx_rate"] as BigDecimal?
        val d = TxnDerivation.derive(
            TxnDerivation.Current(
                t["approval_no"] as String?,
                (t["approved_at"] as Timestamp).toLocalDateTime(), t["approved_at_precision"] as String?,
                fx?.toDouble(), t["biz_reg_no"] as String?, t["category_hint"] as String?,
                t["currency"] as String?,
            ),
            rows, t["merchant_name"] as String?,
        ) ?: return
        val aa = d.approvalAmountKrw
        val nk: String? = if (d.approvalNo == null || "DATE" == d.precision) {
            null
        } else {
            t["card_token"].toString() + "|" + d.approvalNo + "|" + d.approvedAt.format(MINUTE) + "|" +
                (if (aa != null && aa != 0L) aa else d.amountKrw)
        }
        jdbc.update(
            """
            UPDATE fcd.txn SET amount_krw = ?, approval_amount_krw = ?, fx_rate = ?, approved_at = ?,
                   approved_at_precision = ?, merchant_name = ?, biz_reg_no = ?, category_hint = ?, approval_no = ?,
                   cancelled_amount_krw = ?, status = ?, natural_key = ?, updated_at = now(), version = version + 1
             WHERE id = ?
            """.trimIndent(),
            d.amountKrw, d.approvalAmountKrw, d.fxRate, Timestamp.valueOf(d.approvedAt), d.precision,
            d.merchantName, d.bizRegNo, d.categoryHint, d.approvalNo, d.cancelledAmountKrw, d.status, nk,
            txnId,
        )
        reattribute(txnId)
    }

    /** 실사용자: 개인카드는 소지자, 공용카드는 승인일시가 포함된 대여 기록(BR-FCD-006), 없으면 미귀속 */
    fun reattribute(txnId: UUID?) {
        jdbc.update(
            """
            UPDATE fcd.txn t SET employee_id = x.emp, attribution = CASE WHEN x.emp IS NULL THEN 'UNASSIGNED' ELSE 'RESOLVED' END
              FROM (SELECT t2.id, CASE WHEN c.card_type = 'SHARED' THEN
                             (SELECT a.employee_id FROM fcd.card_assignment a WHERE a.card_id = c.id
                               AND t2.approved_at BETWEEN a.period_start AND a.period_end ORDER BY a.period_start LIMIT 1)
                           ELSE c.holder_employee_id END AS emp
                      FROM fcd.txn t2 JOIN fcd.card c ON c.id = t2.card_id WHERE t2.id = ?) x
             WHERE t.id = x.id
            """.trimIndent(),
            txnId,
        )
    }

    /** 원거래보다 먼저 온 고아 취소를 새 거래에 재매칭(BR-FCD-007) */
    fun retryOrphans(txnId: UUID?) {
        val t: Map<String, Any?> = jdbc.queryForMap("SELECT card_id, approval_no FROM fcd.txn WHERE id = ?", txnId)
        val appr = t["approval_no"] as String? ?: return
        val orphans: List<SourceRow> = jdbc.query(
            """
            SELECT id, txn_id, batch_id, kind, match_method, canonical::text AS c FROM fcd.txn_source
             WHERE txn_id IS NULL AND match_method = 'ORPHAN' AND NOT detached
               AND canonical->>'cardId' = ? AND canonical->>'approvalNo' = ? ORDER BY seq
            """.trimIndent(),
            RowMapper { rs, _ ->
                SourceRow(
                    rs.getObject("id", UUID::class.java), null, rs.getObject("batch_id", UUID::class.java),
                    rs.getString("kind"), rs.getString("match_method"), canonical(rs.getString("c")),
                )
            },
            t["card_id"]!!.toString(), appr,
        )
        for (o in orphans) {
            jdbc.update(
                "UPDATE fcd.txn_source SET txn_id = ?, match_method = 'CANCEL', cancel_key = ? WHERE id = ?",
                txnId, DedupEngine.cancelKey(o.row), o.id,
            )
        }
        if (orphans.isNotEmpty()) {
            recompute(txnId)
        }
    }

    // ------------------------------------------------------------------ 가맹점 해석

    /** 사업자번호 → 정규화명 정확 일치(유일) → Jaro-Winkler ≥ 0.95 → 신규(UNKNOWN · PG). 배치 1건 동안 메모리 캐시 */
    inner class MerchantResolver internal constructor() {
        private val byBiz = hashMapOf<String, UUID>()
        private val byNorm = hashMapOf<String, MutableList<UUID>>()
        private val pg = hashMapOf<UUID, Boolean>()

        init {
            jdbc.query(
                "SELECT id, biz_reg_no, name_raw, is_pg FROM fcd.merchant ORDER BY first_seen_at, id",
                RowCallbackHandler { rs ->
                    val id: UUID = rs.getObject("id", UUID::class.java)
                    if (rs.getString("biz_reg_no") != null) {
                        byBiz[rs.getString("biz_reg_no")] = id
                    }
                    byNorm.computeIfAbsent(MerchantText.normalize(rs.getString("name_raw"), false)) { mutableListOf() }.add(id)
                    pg[id] = rs.getBoolean("is_pg")
                },
            )
        }

        fun resolve(name: String?, biz: String?, hint: String?): Map.Entry<UUID, Boolean> {
            // 값이 non-null 인 map 이라 containsKey + get 은 get 하나와 같다
            val bizId = if (biz != null) byBiz[biz] else null
            if (bizId != null) {
                return java.util.Map.entry(bizId, pg[bizId]!!)   // Java 판 Map.entry(id, null) — NPE 같음
            }
            val n = MerchantText.normalize(name, false)
            val sameName = byNorm[n]
            if (sameName != null && sameName.size == 1) {
                val id = sameName[0]
                return java.util.Map.entry(id, pg[id]!!)
            }
            var best: UUID? = null
            var bs = 0.0
            for (e in byNorm.entries) {
                if (Math.abs(e.key.length - n.length) > 4) {
                    continue
                }
                val s = MerchantText.jaroWinkler(n, e.key)
                if (s > bs) {
                    best = e.value[0]
                    bs = s
                }
            }
            if (best != null && bs >= 0.95) {
                return java.util.Map.entry(best, pg[best]!!)
            }
            val isPg = MerchantText.isPg(biz, name)
            val id = UuidV7.next()
            jdbc.update(
                """
                INSERT INTO fcd.merchant(id, biz_reg_no, name_raw, name_norm, card_category_name, internal_category, is_pg)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(),
                id, biz, name, MerchantText.normalize(name, true), hint,
                if (isPg) "PG" else "UNKNOWN", isPg,
            )
            if (biz != null) {
                byBiz[biz] = id
            }
            byNorm.computeIfAbsent(n) { mutableListOf() }.add(id)
            pg[id] = isPg
            return java.util.Map.entry(id, isPg)
        }
    }

    fun merchantResolver(): MerchantResolver = MerchantResolver()

    fun cardHolder(cardId: UUID?, at: LocalDateTime?): Optional<UUID> {
        val l: List<UUID?> = jdbc.query(
            """
            SELECT CASE WHEN c.card_type = 'SHARED' THEN
                     (SELECT a.employee_id FROM fcd.card_assignment a WHERE a.card_id = c.id
                       AND ? BETWEEN a.period_start AND a.period_end ORDER BY a.period_start LIMIT 1)
                   ELSE c.holder_employee_id END AS emp FROM fcd.card c WHERE c.id = ?
            """.trimIndent(),
            RowMapper<UUID?> { rs, _ -> rs.getObject("emp", UUID::class.java) }, Timestamp.valueOf(at), cardId,
        )
        return if (l.isEmpty()) Optional.empty() else Optional.ofNullable(l[0])
    }

    private companion object {
        val MINUTE: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMddHHmm")

        val VIEW_SQL: String = """
            SELECT t.id, t.card_id, t.approval_no, t.approved_at, t.approved_at_precision, t.amount_krw,
                   t.approval_amount_krw, t.currency, t.merchant_name, t.biz_reg_no,
                   coalesce((SELECT array_agg(s.cancel_key ORDER BY s.seq) FROM fcd.txn_source s
                             WHERE s.txn_id = t.id AND NOT s.detached AND s.cancel_key IS NOT NULL), '{}') AS cancel_keys
              FROM fcd.txn t
""".trimIndent() + "\n"
    }
}
