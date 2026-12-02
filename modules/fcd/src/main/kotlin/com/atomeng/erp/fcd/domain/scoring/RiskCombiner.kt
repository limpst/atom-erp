package com.atomeng.erp.fcd.domain.scoring

import com.atomeng.erp.fcd.domain.rules.PyOps
import com.atomeng.erp.fcd.domain.rules.RuleSet.RuleHit
import com.atomeng.erp.fcd.domain.rules.RuleSetRegistry
import java.time.LocalDate
import java.util.Comparator

/**
 * L4 결합 · 등급 · 설명 (설계 B7.6) — Python `detect/engine.py score_frame` 의 거래 1건 이식.
 *
 * ```
 * R  = 1 − Π(1 − w_i s_i)            (noisy-OR)
 * R' = 1 − Π_out(1−ws) · (1 − (1 − Π_in(1−ws)) · Π(1 − m_j))   완화는 effect.mitigates 범위의 비하한 규칙에만
 * score = max(round_half_even(100 R'), max floor)
 * ```
 * 전액 취소 거래는 applies_to_cancelled 규칙만, L3 게이팅(params.l3_gate): 지정 L3 규칙은 L1/L2 위험 신호가 함께
 * 있을 때만 기여(단독이면 s3 ≥ τ 일 때만).
 */
object RiskCombiner {

    @JvmField
    val ALL_LAYERS: Set<String> = java.util.Set.of("L1", "L2", "L3")

    @JvmRecord
    data class Contribution(val ruleId: String, val layer: String, val c: Double, val message: String,
                            val legalBasis: List<String>)

    @JvmRecord
    data class ScoreResult(
        val score: Int,
        val grade: String,
        val r: Double,
        val rMitigated: Double,
        val floor: Int,
        val hits: List<RuleHit>,
        val mitigations: List<RuleHit>,
        val flags: List<RuleHit>,
        val contributions: List<Contribution>,
        val reasons: List<String>,
        val rulesetVersion: String,
        val l3Status: String,
        val unverifiedUsed: Boolean,
        val reviewRequired: Boolean,
        val hard: Boolean,
        val strengths: Map<String, Double>,
    )

    /** 위험 등급 (BR-FCD-010) */
    @JvmStatic
    fun gradeOf(score: Int): String {
        if (score >= 80) {
            return "고위험"
        }
        if (score >= 60) {
            return "소명요청"
        }
        if (score >= 30) {
            return "주의"
        }
        return "정상"
    }

    /** 등급 코드(DB·API 용 영문) */
    @JvmStatic
    fun gradeCode(score: Int): String {
        if (score >= 80) {
            return "HIGH"
        }
        if (score >= 60) {
            return "EXPLAIN"
        }
        if (score >= 30) {
            return "WATCH"
        }
        return "NORMAL"
    }

    /**
     * @param tx  tx 네임스페이스(특히 cancelled)
     * @param l3  l3 네임스페이스(없으면 빈 맵)
     */
    @JvmStatic
    fun score(registry: RuleSetRegistry, date: LocalDate, tx: Map<String, Any?>,
              ctx: Map<String, Any?>?, l3: Map<String, Any?>?, layers: Set<String>,
              weightOverrides: Map<String, Double>?): ScoreResult {
        val rs = registry.resolve(date)
        val env = hashMapOf<String, Any?>()
        env["tx"] = tx
        env["ctx"] = ctx
        env["l3"] = l3 ?: java.util.Map.of<String, Any?>()
        env["params"] = rs.params()
        var hits: List<RuleHit> = rs.evaluate(env, date, layers, weightOverrides)
        if (PyOps.truthy(tx["cancelled"])) {   // 전액 취소 거래는 취소 후 규칙(R-320 등)만
            val ok = hashSetOf<String>()
            rs.rules().stream().filter { x -> PyOps.truthy(x.effect()["applies_to_cancelled"]) }
                .forEach { x -> ok.add(x.ruleId()) }
            hits = hits.stream().filter { h -> ok.contains(h.ruleId) }.toList()
        }
        val risk = ArrayList(hits.stream().filter { h -> h.kind == "risk" }.toList())
        val gateObj = rs.params()["l3_gate"]
        if (gateObj is Map<*, *> && !gateObj.isEmpty()) {
            val gated = hashSetOf<String>()
            val gateRules = gateObj["rules"]
            if (gateRules is List<*>) {
                gateRules.forEach { x -> gated.add(x.toString()) }
            }
            val others = risk.stream().anyMatch { h -> !gated.contains(h.ruleId) &&
                (h.layer == "L1" || h.layer == "L2") }
            val s3o = l3?.get("s3")
            val s3 = if (PyOps.truthy(s3o)) PyOps.toFloat(s3o) else 0.0
            val tau = gateObj["solo_s3_min"]
            val t = if (tau == null) 1.01 else PyOps.toFloat(tau)
            if (!others && s3 < t) {
                risk.removeIf { h -> gated.contains(h.ruleId) }
            }
        }
        val mits: List<RuleHit> = hits.stream().filter { h -> h.kind == "mitigation" }.toList()
        val flags: List<RuleHit> = hits.stream().filter { h -> h.kind == "flag" || h.reviewRequired }.toList()
        val scope = hashSetOf<String>()
        var global = false
        for (m in mits) {
            val lst = rs.rule(m.ruleId).effect()["mitigates"]
            if (lst == null) {
                global = true
                break
            }
            (lst as List<*>).forEach { x -> scope.add(x.toString()) }
        }
        var mProd = 1.0
        for (m in mits) {
            mProd *= (1 - m.strength)
        }
        var survIn = 1.0
        var survOut = 1.0
        var floor = 0
        val parts = mutableListOf<Contribution>()
        for (h in risk) {
            val ws = Math.min(0.999999, h.weight * h.strength)
            val hasFloor = h.floorScore != null && h.floorScore != 0
            if ((global || scope.contains(h.ruleId)) && !hasFloor) {
                survIn *= (1 - ws)
            } else {
                survOut *= (1 - ws)
            }
            floor = Math.max(floor, h.floorScore ?: 0)
            parts.add(Contribution(h.ruleId, h.layer, PyOps.round(-Math.log(1 - ws), 4), h.message,
                h.legalBasis))
        }
        val r = 1 - survIn * survOut
        val rm = if (!mits.isEmpty()) 1 - survOut * (1 - (1 - survIn) * mProd) else r
        val score = Math.max(PyOps.roundHalfEven(100 * rm).toInt(), floor)
        parts.sortWith(Comparator.comparingDouble { p: Contribution -> p.c }.reversed())   // 안정 정렬(동률은 적중 순서)
        val reasons = mutableListOf<String>()
        parts.stream().limit(3).forEach { p -> reasons.add(p.message) }
        if (layers.contains("L3") && l3 != null && PyOps.truthy(l3["top"])) {
            val s3: Any? = l3.getOrDefault("s3", 0L)
            val top = l3["top"]
            if (PyOps.gt(s3, 0.9) && top is List<*>) {
                top.stream().limit(2).forEach { x -> reasons.add("이상탐지 기여: " +
                    (if (x is Map<*, *>) x["label"].toString() else x.toString())) }
            }
        }
        if (!mits.isEmpty()) {
            reasons.add(mits[0].message)
        }
        val sVec = mutableMapOf<String, Double>()
        for (h in risk) {
            val hasFloor = h.floorScore != null && h.floorScore != 0
            val scoped = (global || scope.contains(h.ruleId)) && !hasFloor
            sVec[h.ruleId] = h.strength * (if (scoped) mProd else 1.0)
        }
        val l3Status = if (layers.contains("L3") && l3 != null && !l3.isEmpty()) "OK" else "DISABLED"
        return ScoreResult(score, gradeOf(score), r, rm, floor, java.util.List.copyOf(risk), mits, flags, parts, reasons,
            rs.version(), l3Status, rs.usesUnverified(hits), hits.stream().anyMatch { h -> h.reviewRequired },
            risk.stream().anyMatch { h -> h.severity == "hard" }, sVec)
    }
}
