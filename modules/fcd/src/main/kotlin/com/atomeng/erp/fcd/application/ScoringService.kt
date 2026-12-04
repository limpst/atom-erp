package com.atomeng.erp.fcd.application

import com.atomeng.common.core.UuidV7
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.erp.fcd.api.FcdEvents
import com.atomeng.erp.fcd.application.port.FraudServicePort
import com.atomeng.erp.fcd.application.port.FraudServicePort.L3Result
import com.atomeng.erp.fcd.application.port.FraudServicePort.TxnRef
import com.atomeng.erp.fcd.domain.features.CategoryCatalog
import com.atomeng.erp.fcd.domain.features.HolidayCalendar
import com.atomeng.erp.fcd.domain.features.L1FeatureBuilder
import com.atomeng.erp.fcd.domain.features.L1FeatureBuilder.CardInfo
import com.atomeng.erp.fcd.domain.features.L1FeatureBuilder.MerchantInfo
import com.atomeng.erp.fcd.domain.features.L1FeatureBuilder.PortInput
import com.atomeng.erp.fcd.domain.features.L1FeatureBuilder.TxnInput
import com.atomeng.erp.fcd.domain.rules.PyOps
import com.atomeng.erp.fcd.domain.rules.RuleSet.RuleHit
import com.atomeng.erp.fcd.domain.scoring.RiskCombiner
import com.atomeng.erp.fcd.domain.scoring.RiskCombiner.ScoreResult
import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.databind.ObjectMapper
import java.sql.Timestamp
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.util.TreeSet
import java.util.UUID
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowCallbackHandler
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

/**
 * 채점 (12-IMPL Step 5–7): L1 특징(Java, 프로토타입과 패리티) + L2 맥락 · L3 이상점수(Python 서비스 포트) →
 * 같은 룰셋 YAML 평가 → L4 결합 · 등급 → risk_score append(특징 스냅샷 포함) · txn 최신 점수 갱신 →
 * 등급이 바뀌면 `fcd.risk.scored`. 열린 케이스 점수가 내려가도 자동 종결하지 않고 score_dropped 표시만.
 *
 * L1 특징은 카드 묶음 · 월 누계 · 쪼개기 · 정기결제 판정을 위해 대상 월 + 직전 5개월 전체 원장을 함께 계산한다.
 */
@Service
class ScoringService(
    private val jdbc: JdbcTemplate,
    private val rulesets: RuleSetService,
    private val fraud: FraudServicePort,
    private val outbox: OutboxPublisher,
    private val categories: CategoryCatalog,
    private val holidays: HolidayCalendar,
    private val om: ObjectMapper,
) {

    @JvmRecord
    data class Scored(val txnId: UUID?, val score: Int, val grade: String?, val gradeCode: String?, val hits: List<String>?)

    /** 기간(승인일 [from, to)) 전체 재채점 */
    @Transactional
    fun scorePeriod(from: LocalDate, to: LocalDate, trigger: String?): List<Scored> {
        val ids: List<UUID> = jdbc.query(
            "SELECT id FROM fcd.txn WHERE removed_at IS NULL AND approved_at >= ? AND approved_at < ?",
            RowMapper { rs, _ -> rs.getObject(1, UUID::class.java) }, Timestamp.valueOf(from.atStartOfDay()),
            Timestamp.valueOf(to.atStartOfDay()),
        )
        return score(ids, trigger)
    }

    @Transactional(propagation = Propagation.REQUIRED)
    fun score(targetIds: Collection<UUID>, trigger: String?): List<Scored> {
        if (targetIds.isEmpty()) {
            return java.util.List.of()
        }
        val targets: Set<UUID> = java.util.Set.copyOf(targetIds)
        val targetAt = hashMapOf<UUID, LocalDateTime>()
        for (id in targets) {
            jdbc.query(
                "SELECT approved_at FROM fcd.txn WHERE id = ? AND removed_at IS NULL",
                RowCallbackHandler { rs -> targetAt[id] = rs.getTimestamp(1).toLocalDateTime() }, id,
            )
        }
        if (targetAt.isEmpty()) {
            return java.util.List.of()
        }
        val months = TreeSet<YearMonth>()
        targetAt.values.forEach { t -> months.add(YearMonth.from(t)) }
        val from = months.first().minusMonths(5).atDay(1)
        val to = months.last().plusMonths(1).atDay(1)

        val cards = hashMapOf<String, CardInfo>()
        val merchants = hashMapOf<String, MerchantInfo>()
        val resigned = hashMapOf<String, LocalDate>()
        val window = mutableListOf<TxnInput>()
        val refs = mutableMapOf<UUID, TxnRef>()
        jdbc.query(
            """
            SELECT t.id, t.seq, t.card_id, t.employee_id, t.approved_at, t.approved_at_precision, t.amount_krw,
                   t.cancelled_amount_krw, t.status, t.currency, t.country, t.is_online, t.merchant_id, t.merchant_name,
                   t.category_hint, t.pg_unresolved
              FROM fcd.txn t WHERE t.removed_at IS NULL AND t.approved_at >= ? AND t.approved_at < ?
             ORDER BY t.approved_at, t.seq
            """.trimIndent(),
            RowCallbackHandler { rs ->
                val id: UUID = rs.getObject("id", UUID::class.java)
                val emp: UUID? = rs.getObject("employee_id", UUID::class.java)
                val mid: UUID? = rs.getObject("merchant_id", UUID::class.java)
                val input = TxnInput(
                    id.toString(), rs.getLong("seq"), rs.getObject("card_id", UUID::class.java).toString(),
                    emp?.toString(), rs.getTimestamp("approved_at").toLocalDateTime(),
                    rs.getString("approved_at_precision"), rs.getBigDecimal("amount_krw").longValueExact(),
                    rs.getBigDecimal("cancelled_amount_krw").longValueExact(), rs.getString("status"),
                    rs.getString("currency"), rs.getString("country"), rs.getObject("is_online") as Boolean?,
                    mid?.toString(), rs.getString("merchant_name"), rs.getString("category_hint"),
                    rs.getBoolean("pg_unresolved"),
                )
                window.add(input)
                if (targets.contains(id)) {
                    refs[id] = TxnRef(
                        id, emp, rs.getObject("card_id", UUID::class.java), input.approvedAt, input.merchantName,
                        mid, Math.max(0L, input.amountKrw - input.cancelledAmountKrw).toDouble(),
                    )
                }
            },
            Timestamp.valueOf(from.atStartOfDay()), Timestamp.valueOf(to.atStartOfDay()),
        )
        jdbc.query(
            """
            SELECT DISTINCT c.id, c.card_type, c.status, c.closed_on, c.limit_per_txn, c.limit_daily, c.limit_monthly
              FROM fcd.card c JOIN fcd.txn t ON t.card_id = c.id
             WHERE t.removed_at IS NULL AND t.approved_at >= ? AND t.approved_at < ?
            """.trimIndent(),
            RowCallbackHandler { rs ->
                val closed: java.sql.Date? = rs.getDate("closed_on")
                cards[rs.getObject("id", UUID::class.java).toString()] = CardInfo(
                    rs.getString("card_type"),
                    rs.getString("status"), closed?.toLocalDate(),
                    rs.getBigDecimal("limit_per_txn").longValueExact(), rs.getBigDecimal("limit_daily").longValueExact(),
                    rs.getBigDecimal("limit_monthly").longValueExact(),
                )
            },
            Timestamp.valueOf(from.atStartOfDay()), Timestamp.valueOf(to.atStartOfDay()),
        )
        jdbc.query(
            """
            SELECT DISTINCT m.id, m.name_raw, m.internal_category, m.is_online, m.country, m.blacklisted, m.related_party
              FROM fcd.merchant m JOIN fcd.txn t ON t.merchant_id = m.id
             WHERE t.removed_at IS NULL AND t.approved_at >= ? AND t.approved_at < ?
            """.trimIndent(),
            RowCallbackHandler { rs ->
                merchants[rs.getObject("id", UUID::class.java).toString()] = MerchantInfo(
                    rs.getString("name_raw"),
                    rs.getString("internal_category"), rs.getBoolean("is_online"), rs.getString("country"),
                    rs.getBoolean("blacklisted"), rs.getBoolean("related_party"),
                )
            },
            Timestamp.valueOf(from.atStartOfDay()), Timestamp.valueOf(to.atStartOfDay()),
        )
        jdbc.query(
            "SELECT employee_id, resigned_on FROM fcd.employee_status WHERE resigned_on IS NOT NULL",
            RowCallbackHandler { rs -> resigned[rs.getObject(1, UUID::class.java).toString()] = rs.getDate(2).toLocalDate() },
        )

        val refList: List<TxnRef> = ArrayList(refs.values)
        val ctxPort: Map<UUID, Map<String, Any?>> = fraud.context(refList)
        val port = hashMapOf<String, PortInput>()
        ctxPort.forEach { (id, c) ->
            port[id.toString()] = PortInput(
                PyOps.truthy(c["preapproved"]),
                PyOps.truthy(c["preapproved_cat"]), PyOps.truthy(c["trip_overseas"]), c["giftcard_recipients"],
            )
        }
        val registry = rulesets.registry()
        val params = registry.resolve(months.last().atEndOfMonth()).params()
        val rows: List<L1FeatureBuilder.Row> = L1FeatureBuilder.build(
            window, cards, merchants, resigned, port, params,
            categories, holidays,
        )
        val byId = hashMapOf<UUID, L1FeatureBuilder.Row>()
        val txFeatures = hashMapOf<UUID, Map<String, Any?>>()
        for (r in rows) {
            val id = UUID.fromString(r.txn.txnId)
            if (refs.containsKey(id)) {
                byId[id] = r
                txFeatures[id] = r.tx
            }
        }
        val l3: Map<UUID, L3Result> = fraud.anomaly(refList, txFeatures)
        val out = mutableListOf<Scored>()
        for (id in refs.keys) {
            val r = byId[id]!!
            val ctx = hashMapOf<String, Any?>()
            val pc = ctxPort[id]
            pc?.forEach { (k, v) -> ctx[k] = PyOps.normalize(v) }
            ctx.putAll(r.ctx)
            val l3r: L3Result = l3.getOrDefault(id, L3Result.DISABLED)
            @Suppress("UNCHECKED_CAST") // normalize 는 Map 을 Map 으로 돌려준다(원래 Java 의 무검사 cast)
            val l3map = PyOps.normalize(l3r.l3) as Map<String, Any?>?
            val s = RiskCombiner.score(registry, r.date, r.tx, ctx, l3map, RiskCombiner.ALL_LAYERS, null)
            persist(id, s, trigger, r.tx, ctx, l3map, l3r)
            out.add(Scored(id, s.score, s.grade, RiskCombiner.gradeCode(s.score), s.hits.map { it.ruleId }))
        }
        return out
    }

    private fun json(o: Any?): String {
        try {
            return om.writeValueAsString(o)
        } catch (e: JsonProcessingException) {
            throw IllegalStateException(e)
        }
    }

    private fun persist(
        txnId: UUID, s: ScoreResult, trigger: String?, tx: Map<String, Any?>?, ctx: Map<String, Any?>,
        l3: Map<String, Any?>?, l3r: L3Result,
    ) {
        val features = mutableMapOf<String, Any?>()
        features["tx"] = tx
        features["ctx"] = ctx
        features["l3"] = l3
        val l3Status = if (l3r.status == "OK" && !l3!!.isEmpty()) "OK" else l3r.status
        jdbc.update(
            """
            INSERT INTO fcd.risk_score(id, txn_id, trigger, rule_set_version, model_version, score, grade, r, r_mitigated,
                                       floor_score, hits, mitigations, flags, contributions, reasons, features, l3_status)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?::jsonb, ?::jsonb, ?::jsonb, ?::jsonb, ?::jsonb, ?)
            """.trimIndent(),
            UuidV7.next(), txnId, trigger, s.rulesetVersion, l3r.modelVersion, s.score,
            RiskCombiner.gradeCode(s.score), s.r, s.rMitigated, s.floor, json(hitsJson(s.hits)),
            json(hitsJson(s.mitigations)), json(hitsJson(s.flags)), json(s.contributions), json(s.reasons),
            json(features), l3Status,
        )
        val prev: String? = jdbc.queryForObject("SELECT risk_grade FROM fcd.txn WHERE id = ?", String::class.java, txnId)
        val grade = RiskCombiner.gradeCode(s.score)
        jdbc.update(
            "UPDATE fcd.txn SET risk_score = ?, risk_grade = ?, updated_at = now() WHERE id = ?", s.score, grade,
            txnId,
        )
        if (grade != prev) {
            outbox.publish(FcdEvents.RiskScored(txnId, s.score, grade, prev, s.reasons.take(3), s.rulesetVersion))
        }
        // 재채점으로 점수가 내려가도 열린 케이스는 자동 종결하지 않는다 — 표시만
        jdbc.update(
            """
            UPDATE fcd.fcd_case c SET score_dropped = true
              FROM fcd.case_txn ct WHERE ct.case_id = c.id AND ct.txn_id = ? AND c.score > ?
               AND c.status NOT IN ('RESOLVED_LEGIT','RESOLVED_MISUSE','RECOVERY','CLOSED')
            """.trimIndent(),
            txnId, s.score,
        )
    }

    private companion object {
        fun hitsJson(hits: List<RuleHit>): List<Map<String, Any?>> =
            hits.map { h ->
                val m = mutableMapOf<String, Any?>()
                m["code"] = h.ruleId
                m["layer"] = h.layer
                m["kind"] = h.kind
                m["s"] = h.strength
                m["w"] = h.weight
                m["floor"] = h.floorScore
                m["severity"] = h.severity
                m["message"] = h.message
                m["legal_basis"] = h.legalBasis
                m["evidence"] = h.evidence
                m
            }
    }
}
