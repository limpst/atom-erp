package com.atomeng.erp.fcd.domain

import com.atomeng.erp.fcd.domain.features.CategoryCatalog
import com.atomeng.erp.fcd.domain.features.HolidayCalendar
import com.atomeng.erp.fcd.domain.features.L1FeatureBuilder
import com.atomeng.erp.fcd.domain.features.L1FeatureBuilder.CardInfo
import com.atomeng.erp.fcd.domain.features.L1FeatureBuilder.MerchantInfo
import com.atomeng.erp.fcd.domain.features.L1FeatureBuilder.PortInput
import com.atomeng.erp.fcd.domain.features.L1FeatureBuilder.TxnInput
import com.atomeng.erp.fcd.domain.rules.PyOps
import com.atomeng.erp.fcd.domain.rules.RuleSet
import com.atomeng.erp.fcd.domain.rules.RuleSet.RuleHit
import com.atomeng.erp.fcd.domain.rules.RuleSetRegistry
import com.atomeng.erp.fcd.domain.scoring.RiskCombiner
import com.atomeng.erp.fcd.domain.scoring.RiskCombiner.ScoreResult
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.TreeMap
import java.util.TreeSet
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/**
 * 골든 패리티 — Python 프로토타입(atom-fcd)을 읽기 전용으로 실행해 내보낸 기대값(tools/fcd_parity_export.py)과
 * Java 이식의 결과가 **완전히 같은지** 확인한다. 데이터는 전부 합성.
 * (A) 같은 env(tx·ctx·l3) → 같은 룰셋 선택 · 적중(강도·메시지·근거 포함) · L4 점수
 * (B) 원장 거래(카드 20장 · 4개월) → Java L1 특징 = Python 특징, L1 적중 · 점수 동일
 */
class GoldenParityTest {

    companion object {
        lateinit var registry: RuleSetRegistry
        lateinit var envs: Map<String, Any?>
        lateinit var l1: Map<String, Any?>

        @JvmStatic
        @BeforeAll
        fun load() {
            registry = Fixtures.registry()
            envs = Fixtures.json("/fcd/parity/fcd-parity-envs.json")
            l1 = Fixtures.json("/fcd/parity/fcd-parity-l1.json")
        }

        @Suppress("UNCHECKED_CAST")
        fun map(o: Any?): Map<String, Any?> = o as Map<String, Any?>

        @Suppress("UNCHECKED_CAST")
        fun list(o: Any?): List<Any?> = o as List<Any?>

        fun assertHits(tid: String, actual: List<RuleHit>, expected: List<Any?>) {
            assertThat(actual.map { it.ruleId }).`as`("$tid rule ids")
                .isEqualTo(expected.map { e -> map(e)["rule_id"] })
            for (i in actual.indices) {
                val h = actual[i]
                val e = map(expected[i])
                val at = tid + "/" + h.ruleId
                assertThat(h.layer).`as`(at).isEqualTo(e["layer"])
                assertThat(h.kind).`as`(at).isEqualTo(e["kind"])
                assertThat(h.strength).`as`("$at strength").isEqualTo(PyOps.toFloat(e["strength"]))
                assertThat(h.weight).`as`("$at weight").isEqualTo(PyOps.toFloat(e["weight"]))
                assertThat(h.floorScore?.toLong()).`as`(at).isEqualTo(e["floor"])
                assertThat(h.severity).`as`(at).isEqualTo(e["severity"])
                assertThat(h.message).`as`("$at message").isEqualTo(e["message"])
                assertThat(h.reviewRequired).`as`(at).isEqualTo(e["review_required"])
                assertThat(PyOps.pyEq(PyOps.normalize(h.evidence), e["evidence"]))
                    .`as`(at + " evidence " + h.evidence + " vs " + e["evidence"]).isTrue()
            }
        }

        fun assertScore(tid: String, s: ScoreResult, e: Map<String, Any?>) {
            assertThat(s.score).`as`("$tid score").isEqualTo((e["score"] as Long).toInt())
            assertThat(s.grade).`as`(tid).isEqualTo(e["grade"])
            assertThat(s.r).`as`("$tid R").isEqualTo(PyOps.toFloat(e["R"]))
            assertThat(s.rMitigated).`as`("$tid Rm").isEqualTo(PyOps.toFloat(e["Rm"]))
            assertThat(s.floor.toLong()).`as`(tid).isEqualTo(e["floor"])
            assertThat(s.rulesetVersion).`as`(tid).isEqualTo(e["ruleset"])
            assertThat(s.hits.map { it.ruleId }).`as`(tid).isEqualTo(e["hits"])
            assertThat(s.mitigations.map { it.ruleId }).`as`(tid).isEqualTo(e["mitigations"])
            assertThat(s.flags.map { it.ruleId }).`as`(tid).isEqualTo(e["flags"])
            assertThat(s.reasons).`as`("$tid reasons").isEqualTo(e["reasons"])
            val ec = list(e["contributions"])
            assertThat(s.contributions).hasSameSizeAs(ec)
            for (i in ec.indices) {
                assertThat(s.contributions[i].ruleId).`as`(tid).isEqualTo(map(ec[i])["rule_id"])
                assertThat(s.contributions[i].c).`as`(tid).isEqualTo(PyOps.toFloat(map(ec[i])["c"]))
            }
            assertThat(s.hard).`as`(tid).isEqualTo(e["hard"])
            assertThat(s.reviewRequired).`as`(tid).isEqualTo(e["review_required"])
            assertThat(s.unverifiedUsed).`as`(tid).isEqualTo(e["unverified_used"])
        }
    }

    @Test
    @DisplayName("패리티 0: 룰셋 YAML 은 프로토타입 원본과 바이트 동일(sha256, 줄끝 LF) · 8개 파일 로드 · 초안 비활성")
    fun rulesetsIdentical() {
        val sha = map(map(envs["meta"])["ruleset_sha256"])
        val loaded: Map<String, RuleSet> = Fixtures.rulesets()
        assertThat(TreeMap(sha).keys).isEqualTo(loaded.keys)
        for ((f, rs) in loaded) {
            assertThat(rs.sha256()).`as`(f).isEqualTo(sha[f])
        }
        assertThat(registry.resolve(LocalDate.of(2026, 7, 1)).version()).isEqualTo("2026.5.0")
        assertThat(registry.resolve(LocalDate.of(2025, 11, 1)).version()).isEqualTo("2025.2.0")
        assertThat(registry.resolve(LocalDate.of(2026, 2, 1)).version()).isEqualTo("2026.1.0")
        assertThat(registry.all().filter { r -> r.version().contains("-cal.") }.all { r -> r.status() == "DRAFT" })
            .isTrue()
    }

    @Test
    @DisplayName("패리티 A: Python env 843건 → 룰셋 선택 · L1/L2/L3 적중(강도·메시지·근거) · L4 점수·등급·사유 완전 일치")
    fun evaluatorAndCombinerParity() {
        val rows = list(envs["rows"])
        assertThat(rows).hasSizeGreaterThan(500)
        val hitRules: MutableSet<String> = TreeSet()
        for (o in rows) {
            val r = map(o)
            val tid = r["txn_id"] as String
            val d = LocalDate.parse(r["date"] as String)
            val rs = registry.resolve(d)
            assertThat(rs.version()).`as`(tid).isEqualTo(r["ruleset"])
            val env: MutableMap<String, Any?> = HashMap()
            env["tx"] = map(r["tx"])
            env["ctx"] = map(r["ctx"])
            env["l3"] = map(r["l3"])
            env["params"] = rs.params()
            val raw: List<RuleHit> = rs.evaluate(env, d, setOf("L1", "L2", "L3"), null)
            assertHits(tid, raw, list(r["raw_hits"]))
            raw.forEach { h -> hitRules.add(h.ruleId) }
            val s = RiskCombiner.score(
                registry, d, map(r["tx"]), map(r["ctx"]), map(r["l3"]),
                RiskCombiner.ALL_LAYERS, null,
            )
            assertScore(tid, s, map(r["score"]))
        }
        assertThat(hitRules).hasSizeGreaterThanOrEqualTo(40)
    }

    @Test
    @DisplayName("패리티 B: 원장 거래 → Java L1 특징(tx.* 48종) = Python, L1 적중 · L1 점수 완전 일치")
    fun l1FeaturesAndHitsParity() {
        val cards: MutableMap<String, CardInfo> = HashMap()
        for ((id, o) in map(l1["cards"])) {
            val c = map(o)
            cards[id] = CardInfo(
                c["card_type"] as String, c["status"] as String,
                if (c["closed_on"] == null) null else LocalDate.parse(c["closed_on"] as String),
                c["limit_per_txn"] as Long, c["limit_daily"] as Long, c["limit_monthly"] as Long,
            )
        }
        val merchants: MutableMap<String, MerchantInfo> = HashMap()
        for ((id, o) in map(l1["merchants"])) {
            val m = map(o)
            merchants[id] = MerchantInfo(
                m["name"] as String, m["category"] as String,
                m["is_online"] as Boolean, m["country"] as String, m["blacklisted"] as Boolean,
                m["related_party"] as Boolean,
            )
        }
        val resigned: MutableMap<String, LocalDate> = HashMap()
        for ((id, o) in map(l1["employees"])) {
            val r = map(o)["resigned_on"]
            if (r != null) {
                resigned[id] = LocalDate.parse(r as String)
            }
        }
        val txns: MutableList<TxnInput> = ArrayList()
        val port: MutableMap<String, PortInput> = HashMap()
        val expected: MutableMap<String, Map<String, Any?>> = HashMap()
        for (o in list(l1["rows"])) {
            val r = map(o)
            val tid = r["txn_id"] as String
            txns.add(
                TxnInput(
                    tid, r["seq"] as Long, r["card_id"] as String, r["emp_id"] as String?,
                    LocalDateTime.parse(r["approved_at"] as String), r["precision"] as String,
                    r["amount_krw"] as Long, r["cancelled_amount_krw"] as Long, r["status"] as String,
                    r["currency"] as String, r["country"] as String?, r["is_online"] as Boolean?,
                    r["merchant_id"] as String?, r["merchant_name"] as String?, r["category_hint"] as String?,
                    r["pg_unresolved"] as Boolean,
                ),
            )
            val p = map(r["port"])
            port[tid] = PortInput(
                p["preapproved"] as Boolean, p["preapproved_cat"] as Boolean,
                p["trip_overseas"] as Boolean, p["giftcard_recipients"],
            )
            expected[tid] = r
        }
        val paramsRs = registry.get(l1["params_ruleset"] as String).orElseThrow()
        val rows = L1FeatureBuilder.build(
            txns, cards, merchants, resigned, port, paramsRs.params(),
            CategoryCatalog.fromClasspath(), HolidayCalendar.fromClasspath(),
        )
        assertThat(rows).hasSize(txns.size)
        val hitRules: MutableSet<String> = TreeSet()
        for (row in rows) {
            val tid = row.txn.txnId
            val e = expected.getValue(tid)
            val etx = map(e["expected_tx"])
            for (k in etx.entries) {
                val actual = row.tx[k.key]
                assertThat(PyOps.typeName(actual) + ":" + PyOps.pyEq(actual, k.value))
                    .`as`(tid + " tx." + k.key + " java=" + actual + " python=" + k.value)
                    .isEqualTo(PyOps.typeName(k.value) + ":true")
            }
            assertThat(row.ctx["shared_unassigned"]).`as`(tid).isEqualTo(e["expected_shared_unassigned"])
            val rs = registry.resolve(row.date)
            val env: MutableMap<String, Any?> = HashMap()
            env["tx"] = row.tx
            env["ctx"] = row.ctx
            env["l3"] = mapOf<String, Any?>()
            env["params"] = rs.params()
            val raw: List<RuleHit> = rs.evaluate(env, row.date, setOf("L1"), null)
            assertHits(tid, raw, list(e["raw_hits"]))
            raw.forEach { h -> hitRules.add(h.ruleId) }
            assertScore(
                tid, RiskCombiner.score(registry, row.date, row.tx, row.ctx, mapOf(), setOf("L1"), null),
                map(e["score"]),
            )
        }
        assertThat(hitRules).contains(
            "R-SPLIT", "R-SPLIT-MULTI", "R-LIMIT", "R-NIGHT", "R-HOLIDAY", "R-CAT-BLOCK",
            "R-CAT-RESTRICT", "R-CARD-INACTIVE", "R-SHARED-UNASSIGNED", "R-OVERSEAS", "R-137", "R-310",
        )
    }
}
