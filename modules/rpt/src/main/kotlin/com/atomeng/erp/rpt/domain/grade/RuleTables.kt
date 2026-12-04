package com.atomeng.erp.rpt.domain.grade

import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.rpt.domain.RptCodes
import com.atomeng.common.core.text.isBlankJava as jblank
import com.fasterxml.jackson.databind.JsonNode
import java.math.BigDecimal
import java.util.EnumMap
import java.util.TreeMap

/**
 * 상태평가 · 등급 rule table 묶음 (설계 06 B7.1, 06-IMPL Step 2) — COND_RATING · GRADE_WEIGHT · GRADE_BAND.
 * 본문 형식은 골든 픽스처(golden/rules/BLD_RC-*.json)와 같고, DB(rpt.rule_set · rule_item)도 같은 JSON 으로 조립된다.
 * ⚠️ 값은 예시 — 세부지침 상태평가 기준표로 교체(법령 최신본 확인 필요).
 */
@JvmRecord
data class RuleTables(
    val facilityClass: String,
    val versions: Map<String, String>,
    val items: Map<String, BandRule>,
    val extent: Extent?,
    val weights: Map<String, BigDecimal>,
    val floorAgg: FloorAgg,
    val scores: Map<Rating, BigDecimal>,
    val bands: List<GradeBand>,
    val floorRules: List<FloorRule>,
) {

    /** 구간: lt == null 이면 else(마지막) */
    @JvmRecord
    data class Band(val lt: BigDecimal?, val rating: Rating)

    @JvmRecord
    data class BandRule(val key: String, val unit: String, val bands: List<Band>) {

        fun rate(value: BigDecimal): Band {
            for (b in bands) {
                if (b.lt == null || value.compareTo(b.lt) < 0) {
                    return b
                }
            }
            throw DomainException(RptCodes.RULE_INVALID, "구간 없음: $key")
        }
    }

    /** 분포 보정: 결함 부재 비율 &lt; lt 이고 등급이 floor 보다 나쁘면 max(등급+delta, floor) */
    @JvmRecord
    data class Extent(val lt: BigDecimal, val delta: Int, val floor: Rating)

    /** 동 점수 집계: AVG 또는 AVG_WORST_BLEND((1−w)×평균 + w×최악층) */
    @JvmRecord
    data class FloorAgg(val mode: String, val worstWeight: BigDecimal?)

    @JvmRecord
    data class GradeBand(val lt: BigDecimal?, val grade: SafetyGrade)

    /** 하한 규칙: memberTypes 중 rating 이상(나쁨)인 부재가 있으면 최소 minGrade */
    @JvmRecord
    data class FloorRule(val id: String, val memberTypes: List<String>, val rating: Rating, val minGrade: SafetyGrade)

    fun item(key: String): BandRule? = items[key]

    fun weightOf(memberType: String?): BigDecimal =
        weights[memberType]
            ?: throw DomainException(RptCodes.RULE_INVALID, "GRADE_WEIGHT 에 부재유형 가중치 없음: $memberType")

    fun gradeOf(score: BigDecimal): SafetyGrade {
        for (b in bands) {
            if (b.lt == null || score.compareTo(b.lt) < 0) {
                return b.grade
            }
        }
        throw DomainException(RptCodes.RULE_INVALID, "GRADE_BAND 구간 없음")
    }

    /** 고정 버전 표기 {"COND_RATING":"BLD_RC@2026.1", …} — snapshot.rule_set_versions (BR-RPT-002) */
    fun pinned(): Map<String, String> {
        val m: MutableMap<String, String> = TreeMap()
        versions.forEach { (k, v) -> m[k] = "$facilityClass@$v" }
        return m
    }

    companion object {
        const val COND_RATING = "COND_RATING"
        const val GRADE_WEIGHT = "GRADE_WEIGHT"
        const val GRADE_BAND = "GRADE_BAND"

        @JvmField
        val KINDS: List<String> = java.util.List.of(COND_RATING, GRADE_WEIGHT, GRADE_BAND)

        /** 픽스처 · DB 조립 JSON 파싱 + 의미 검증(구간 오름차순 · else 마지막 · 단위 필수 · 단조성 · 가중치 양수) */
        @JvmStatic
        fun parse(n: JsonNode): RuleTables {
            try {
                val fc = text(n, "facilityClass")
                val versions: MutableMap<String, String> = TreeMap()
                if (n.has("versions")) {
                    n.get("versions").properties().forEach { e -> versions[e.key] = e.value.asText() }
                } else {
                    val v = text(n, "version")
                    KINDS.forEach { k -> versions[k] = v }
                }
                val cond = n.get("condRating")
                val items: MutableMap<String, BandRule> = TreeMap()
                cond.get("items").properties().forEach { e -> items[e.key] = bandRule(e.key, e.value) }
                var extent: Extent? = null
                val ex: JsonNode? = cond.get("extent")
                if (ex != null && !ex.isNull) {
                    extent = Extent(BigDecimal(text(ex, "lt")), ex.get("delta").asInt(), Rating.of(text(ex, "floor")))
                }
                val gw = n.get("gradeWeight")
                val weights: MutableMap<String, BigDecimal> = TreeMap()
                gw.get("weights").properties().forEach { e ->
                    val w = BigDecimal(e.value.asText())
                    if (w.signum() <= 0) {
                        throw DomainException(RptCodes.RULE_INVALID, "가중치는 양수: " + e.key)
                    }
                    weights[e.key] = w
                }
                val fa = gw.get("floorAgg")
                val mode = text(fa, "mode")
                if (mode != "AVG" && mode != "AVG_WORST_BLEND") {
                    throw DomainException(RptCodes.RULE_INVALID, "floorAgg.mode: $mode")
                }
                val ww = if (fa.hasNonNull("worstWeight")) BigDecimal(text(fa, "worstWeight")) else null
                if (mode == "AVG_WORST_BLEND" && ww == null) {
                    throw DomainException(RptCodes.RULE_INVALID, "AVG_WORST_BLEND 에는 worstWeight 필요")
                }
                val gb = n.get("gradeBand")
                val scores: MutableMap<Rating, BigDecimal> = EnumMap(Rating::class.java)
                gb.get("scores").properties().forEach { e -> scores[Rating.of(e.key)] = BigDecimal(e.value.asText()) }
                if (scores.size != Rating.entries.size) {
                    throw DomainException(RptCodes.RULE_INVALID, "GRADE_BAND.scores 는 a~e 5개")
                }
                val bands = ArrayList<GradeBand>()
                var prev: BigDecimal? = null
                for (b in gb.get("bands")) {
                    val lt = if (b.path("else").asBoolean(false)) null else BigDecimal(text(b, "lt"))
                    prev = ascending(prev, lt, "GRADE_BAND.bands")
                    bands.add(GradeBand(lt, SafetyGrade.valueOf(text(b, "grade"))))
                }
                requireElseLast(if (bands.isEmpty()) BigDecimal.ONE else bands[bands.size - 1].lt, "GRADE_BAND.bands")
                val floorRules = ArrayList<FloorRule>()
                for (r in gb.path("floorRules")) {
                    val types = ArrayList<String>()
                    r.get("memberTypes").forEach { t -> types.add(t.asText()) }
                    floorRules.add(FloorRule(text(r, "id"), java.util.List.copyOf(types), Rating.of(text(r, "rating")),
                        SafetyGrade.valueOf(text(r, "minGrade"))))
                }
                return RuleTables(fc, java.util.Map.copyOf(versions), java.util.Map.copyOf(items), extent,
                    java.util.Map.copyOf(weights), agg(mode, ww), java.util.Map.copyOf(scores), java.util.List.copyOf(bands),
                    java.util.List.copyOf(floorRules))
            } catch (e: DomainException) {
                throw e
            } catch (e: RuntimeException) {
                throw DomainException(RptCodes.RULE_INVALID, "rule table 형식 오류: $e")
            }
        }

        private fun agg(mode: String, ww: BigDecimal?): FloorAgg = FloorAgg(mode, ww)

        private fun bandRule(key: String, n: JsonNode): BandRule {
            if (!n.hasNonNull("unit") || n.get("unit").asText().jblank()) {
                throw DomainException(RptCodes.RULE_INVALID, "단위(unit) 누락: $key")   // 06-IMPL Step 2 팁
            }
            val bands = ArrayList<Band>()
            var prev: BigDecimal? = null
            for (b in n.get("bands")) {
                val lt = if (b.path("else").asBoolean(false)) null else BigDecimal(text(b, "lt"))
                prev = ascending(prev, lt, key)
                bands.add(Band(lt, Rating.of(text(b, "rating"))))
            }
            requireElseLast(if (bands.isEmpty()) BigDecimal.ONE else bands[bands.size - 1].lt, key)
            for (i in 1 until bands.size) {
                if (bands[i].rating.ordinal < bands[i - 1].rating.ordinal) {
                    throw DomainException(RptCodes.RULE_INVALID, "값이 커지면 등급이 나빠지거나 같아야 함(단조성): $key")
                }
            }
            return BandRule(key, n.get("unit").asText(), java.util.List.copyOf(bands))
        }

        private fun ascending(prev: BigDecimal?, lt: BigDecimal?, key: String): BigDecimal? {
            if (lt != null && prev != null && lt.compareTo(prev) <= 0) {
                throw DomainException(RptCodes.RULE_INVALID, "구간 상한은 오름차순: $key")
            }
            return lt ?: prev
        }

        private fun requireElseLast(lastLt: BigDecimal?, key: String) {
            if (lastLt != null) {
                throw DomainException(RptCodes.RULE_INVALID, "마지막 구간은 else: $key")
            }
        }

        private fun text(n: JsonNode, field: String): String {
            val v: JsonNode? = n.get(field)
            if (v == null || v.isNull) {
                throw DomainException(RptCodes.RULE_INVALID, "필드 누락: $field")
            }
            return v.asText()
        }
    }
}
