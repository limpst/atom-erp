package com.atomeng.erp.sal.domain.qual

import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.sal.domain.SalCodes
import com.fasterxml.jackson.databind.JsonNode
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * 적격심사 점수 계산 (설계 B7.2 · 01-IMPL Step 12, FR-SAL-006, BR-SAL-014). 순수 도메인.
 * 규칙(QUALIFICATION_CRITERIA JSON)에는 "항목 · 구간표 · 가격점수 유형 코드 + 계수"만 두고 산식은 코드에 고정한다(수식 문자열 금지).
 * 실적 근거는 sal.performance_record 만 — 공동도급은 지분율만큼만(호출자가 합산한 similarAmount 로 전달).
 * ⚠️ 배점 · 구간 · 산식 계수는 예시 — 발주기관 기준 최신본 확인 필요. 추천 투찰률은 참고용(B12-5).
 */
class QualificationScorer {

    /** 회사 수행능력 스냅샷 — similarAmount = Σ amount_krw × joint_share/100 (최근 N년, 같은 용역 종류) */
    @JvmRecord
    data class CompanySnapshot(val similarAmount: BigDecimal?, val similarCount: Int, val engineersQualified: Int?,
                               val engineersRequired: Int?, val creditGrade: String?,
                               val disabledStandardWorkplace: Boolean)

    @JvmRecord
    data class ItemScore(val key: String?, val raw: BigDecimal?, val ratio: BigDecimal?, val score: BigDecimal,
                         val max: BigDecimal?)

    @JvmRecord
    data class Capability(val items: List<ItemScore>, val total: BigDecimal)

    @JvmRecord
    data class Scenario(val bidRate: BigDecimal, val priceScore: BigDecimal, val total: BigDecimal, val pass: Boolean,
                        val belowLowerLimit: Boolean)

    @JvmRecord
    data class Result(val criteriaCode: String?, val passScore: BigDecimal?, val lowerLimitRate: BigDecimal?,
                      val capability: Capability, val scenarios: List<Scenario>, val recommendedBidRate: BigDecimal?,
                      val notice: String?)

    fun simulate(criteria: JsonNode, snap: CompanySnapshot, estPrice: BigDecimal?, bidRates: List<BigDecimal>): Result {
        if (estPrice == null || estPrice.signum() <= 0) {
            throw DomainException(SalCodes.INVALID, "추정가격이 필요합니다")
        }
        val cap = capability(criteria, snap, estPrice)
        val pass = criteria.path("passScore").decimalValue()
        val lower = criteria.path("lowerLimitRate").decimalValue()
        val pf = criteria.path("priceFormula")
        val scenarios = mutableListOf<Scenario>()
        for (r in bidRates) {
            val below = r.compareTo(lower) < 0
            val price = if (below) BigDecimal.ZERO.setScale(SCALE) else priceScore(pf, r)
            val total = cap.total.add(price).setScale(SCALE, RoundingMode.HALF_UP)
            scenarios.add(Scenario(r, price, total, !below && total.compareTo(pass) >= 0, below))
        }
        val recommended = scenarios.stream().filter(Scenario::pass).map(Scenario::bidRate)
            .min(Comparator.naturalOrder()).orElse(null)
        return Result(criteria.path("criteriaCode").asText(), pass, lower, cap, java.util.List.copyOf(scenarios),
            recommended, "추천 투찰률은 자사 데이터 · 공개 개찰결과 기반 참고값입니다(최종 판단은 사람)")
    }

    fun capability(criteria: JsonNode, snap: CompanySnapshot, estPrice: BigDecimal?): Capability {
        val items = mutableListOf<ItemScore>()
        var total = BigDecimal.ZERO
        for (item in criteria.path("capabilityItems")) {
            val key = item.path("key").asText()
            val max = item.path("max").decimalValue()
            val s = when (key) {
                "SIMILAR_PERFORMANCE" -> table(key, item, snap.similarAmount, estPrice, max)
                "ENGINEERS" -> table(key, item,
                    if (snap.engineersQualified == null) null else BigDecimal.valueOf(snap.engineersQualified.toLong()),
                    if (snap.engineersRequired == null) null else BigDecimal.valueOf(snap.engineersRequired.toLong()),
                    max)
                "CREDIT" -> {
                    val g: JsonNode? = if (snap.creditGrade == null) null else item.path("gradeTable").get(snap.creditGrade)
                    val score = if (g == null) BigDecimal.ZERO else g.decimalValue()
                    ItemScore(key, null, null, clamp(score, max), max)
                }
                "BONUS_DISABLED_STD" -> ItemScore(key, null, null,
                    clamp(if (snap.disabledStandardWorkplace) item.path("boolScore").decimalValue() else BigDecimal.ZERO,
                        max), max)
                else -> throw DomainException(SalCodes.RULE_INVALID, "알 수 없는 수행능력 항목: $key")
            }
            items.add(s)
            total = total.add(s.score)
        }
        return Capability(java.util.List.copyOf(items), total.setScale(SCALE, RoundingMode.HALF_UP))
    }

    companion object {
        private const val SCALE = 2

        /** 가격점수 — 유형 코드 + 계수(규칙)만 데이터, 산식은 코드. ⚠️ LOCAL_GOV_A 는 예시 산식 */
        @JvmStatic
        fun priceScore(spec: JsonNode, bidRate: BigDecimal): BigDecimal {
            val type = spec.path("type").asText()
            val p = spec.path("params")
            return when (type) {
                "LOCAL_GOV_A" -> {
                    // maxScore − k × |투찰률 − 기준률| × 100, [0, maxScore]
                    val maxScore = p.path("maxScore").decimalValue()
                    val k = p.path("k").decimalValue()
                    val anchor = p.path("anchorRate").decimalValue()
                    val diff = bidRate.subtract(anchor).abs().multiply(BigDecimal.valueOf(100))
                    clamp(maxScore.subtract(k.multiply(diff)), maxScore).setScale(SCALE, RoundingMode.HALF_UP)
                }
                else -> throw DomainException(SalCodes.PRICE_FORMULA, "지원하지 않는 가격점수 유형: $type")
            }
        }

        private fun table(key: String, item: JsonNode, raw: BigDecimal?, reference: BigDecimal?, max: BigDecimal): ItemScore {
            if (raw == null || reference == null || reference.signum() <= 0) {
                return ItemScore(key, raw, null, BigDecimal.ZERO, max)
            }
            val ratio = raw.divide(reference, 6, RoundingMode.HALF_UP)
            val rows = mutableListOf<JsonNode>()
            item.path("table").forEach { rows.add(it) }
            rows.sortWith(Comparator.comparing { r: JsonNode -> r.path("ratioGte").decimalValue() }.reversed())
            val hit = rows.stream().filter { ratio.compareTo(it.path("ratioGte").decimalValue()) >= 0 }.findFirst()
            val score = hit.map { it.path("score").decimalValue() }.orElse(BigDecimal.ZERO)
            return ItemScore(key, raw, ratio, clamp(score, max), max)
        }

        private fun clamp(v: BigDecimal, max: BigDecimal): BigDecimal {
            if (v.signum() < 0) {
                return BigDecimal.ZERO
            }
            return if (v.compareTo(max) > 0) max else v
        }

        /** 응답 · 스냅샷용 맵 */
        @JvmStatic
        fun view(s: ItemScore): Map<String, Any?> {
            val m = mutableMapOf<String, Any?>()
            m["key"] = s.key
            m["raw"] = s.raw
            m["ratio"] = s.ratio
            m["score"] = s.score
            m["max"] = s.max
            return m
        }
    }
}
