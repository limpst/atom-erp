package com.atomeng.erp.sal.domain.fee

import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.sal.domain.SalCodes
import com.fasterxml.jackson.databind.JsonNode
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Optional
import java.util.UUID
import java.util.regex.Pattern

/**
 * FEE_STANDARD 규칙 본문(설계 01 B3.1 JSON) — 기준일에 ACTIVE 인 sal.fee_rule_set 1행. 값은 ⚠️ 예시(법령 최신본 확인 필요).
 * 보정계수 조건은 SpEL 이 아니라 "변수 연산자 리터럴" 한 단(화이트리스트 변수)만 허용한다(01-IMPL Step 4 보안 경계).
 */
@JvmRecord
data class FeeRuleSet(val id: UUID?, val ruleVersion: String?, val legalBasis: String?,
                      val laborUnitPrices: Map<String, BigDecimal>, val overheadRate: RateRange,
                      val techFeeRate: RateRange, val lineRounding: Rounding, val totalRounding: Rounding,
                      val baseManDays: List<ServiceBand>, val adjustmentFactors: List<AdjustmentFactor>) {

    @JvmRecord
    data class RateRange(val min: BigDecimal, val max: BigDecimal, val defaultValue: BigDecimal) {
        /** BR-SAL-004 / TC-SAL-011: 범위 밖 → 422 SAL-422-002 */
        fun requireWithin(v: BigDecimal?, label: String?): BigDecimal {
            val x = v ?: defaultValue
            if (x.compareTo(min) < 0 || x.compareTo(max) > 0) {
                throw DomainException(SalCodes.RATE_OUT_OF_RANGE,
                    "%s %s 는 허용 범위 %s–%s 밖입니다".format(label, x.toPlainString(), min.toPlainString(),
                        max.toPlainString()))
                    .with("rate", label).with("min", min).with("max", max)
            }
            return x
        }
    }

    /** BR-SAL-005 절사 단위 */
    enum class Rounding {
        FLOOR_1, FLOOR_10, HALF_UP_1, FLOOR_1000, FLOOR_10000;

        fun apply(v: BigDecimal): BigDecimal = when (this) {
            FLOOR_1 -> v.setScale(0, RoundingMode.FLOOR)
            HALF_UP_1 -> v.setScale(0, RoundingMode.HALF_UP)
            FLOOR_10 -> floorTo(v, 10)
            FLOOR_1000 -> floorTo(v, 1000)
            FLOOR_10000 -> floorTo(v, 10000)
        }

        private companion object {
            fun floorTo(v: BigDecimal, unit: Int): BigDecimal {
                val u = BigDecimal.valueOf(unit.toLong())
                return v.divide(u, 0, RoundingMode.FLOOR).multiply(u)
            }
        }
    }

    @JvmRecord
    data class AreaBand(val fromM2: BigDecimal, val toM2: BigDecimal, val workItems: Map<String, BigDecimal>) {
        /** [from, to) — 보간 · 외삽 금지 */
        fun contains(area: BigDecimal): Boolean = area.compareTo(fromM2) >= 0 && area.compareTo(toM2) < 0
    }

    @JvmRecord
    data class ServiceBand(val serviceType: String, val facilityClass: String, val areaBands: List<AreaBand>,
                           val gradeMix: Map<String, BigDecimal>) {
        fun findBand(area: BigDecimal): Optional<AreaBand> = areaBands.stream().filter { it.contains(area) }.findFirst()
    }

    @JvmRecord
    data class AdjustmentFactor(val key: String?, val `when`: String?, val factor: BigDecimal) {

        init {
            val m = P.matcher(`when` ?: "")
            if (!m.matches() || !VARS.contains(m.group(1))) {
                throw DomainException(SalCodes.RULE_INVALID, "허용되지 않는 보정계수 조건: " + `when`)
            }
        }

        fun matches(f: FeeModels.FacilityProfile, asOfYear: Int): Boolean {
            val m = P.matcher(`when`!!)
            if (!m.matches()) {
                return false
            }
            val left = f.variable(m.group(1), asOfYear)
            val op = m.group(2)
            val right = m.group(4)
            return when (left) {
                null -> false
                is Boolean -> "==" == op && left == right.toBoolean()
                is String -> "==" == op && left == right
                is BigDecimal -> compare(left, op, BigDecimal(right))
                is Number -> compare(BigDecimal(left.toString()), op, BigDecimal(right))
                else -> false
            }
        }

        companion object {
            private val P: Pattern = Pattern.compile("^(\\w+) (>=|<=|==|>|<) ('?)([\\w.]+)\\3$")

            @JvmField
            val VARS: Set<String> = java.util.Set.of("years", "structure", "basementFloors", "inUse", "grossAreaM2",
                "floors")

            private fun compare(l: BigDecimal, op: String, r: BigDecimal): Boolean {
                val c = l.compareTo(r)
                return when (op) {
                    ">=" -> c >= 0
                    "<=" -> c <= 0
                    "==" -> c == 0
                    ">" -> c > 0
                    else -> c < 0
                }
            }
        }
    }

    fun service(serviceType: String?, facilityClass: String?): Optional<ServiceBand> =
        baseManDays.stream()
            .filter { it.serviceType == serviceType && it.facilityClass == facilityClass }
            .findFirst()

    fun laborUnitPrice(grade: String): BigDecimal =
        laborUnitPrices[grade] ?: throw DomainException(SalCodes.RULE_INVALID, "노임단가 없음: $grade")

    /** 01-IMPL Step 4 FeeRuleSemanticValidator — gradeMix 합 1.0, 면적 구간 연속, 요율 min ≤ default ≤ max */
    fun semanticErrors(): List<String> {
        val errors = mutableListOf<String>()
        for (s in baseManDays) {
            val mix = s.gradeMix.values.fold(BigDecimal.ZERO) { a, b -> a.add(b) }
            if (mix.compareTo(BigDecimal.ONE) != 0) {
                errors.add(s.serviceType + " gradeMix 합계=" + mix.toPlainString())
            }
            for (i in 1 until s.areaBands.size) {
                if (s.areaBands[i].fromM2.compareTo(s.areaBands[i - 1].toM2) != 0) {
                    errors.add(s.serviceType + " 면적 구간 불연속: " + s.areaBands[i - 1].toM2 + "–" +
                            s.areaBands[i].fromM2)
                }
            }
            for (g in s.gradeMix.keys) {
                if (!laborUnitPrices.containsKey(g)) {
                    errors.add(s.serviceType + " 노임단가 없는 등급: " + g)
                }
            }
        }
        for (rr in listOf(overheadRate, techFeeRate)) {
            if (rr.min.compareTo(rr.max) > 0 || rr.defaultValue.compareTo(rr.min) < 0 ||
                rr.defaultValue.compareTo(rr.max) > 0) {
                errors.add("요율 범위 오류 min=" + rr.min + " max=" + rr.max + " default=" + rr.defaultValue)
            }
        }
        return errors
    }

    companion object {
        /**
         * 공종 · 등급 표준 순서. jsonb 는 키 순서를 보존하지 않으므로(길이 · 사전순 재정렬) 산출내역 라인 순서를 이 순서로 고정한다.
         * 목록에 없는 키는 뒤에 사전순.
         */
        @JvmField
        internal val CANONICAL_ORDER: List<String> = java.util.List.of("DATA", "FIELD", "TEST", "ANALYSIS", "REPORT",
            "SPECIAL", "ADVANCED", "INTERMEDIATE", "BEGINNER")

        /** 규칙 본문 JSON → 도메인 (구조 오류는 SAL-422-008) */
        @JvmStatic
        fun parse(id: UUID?, b: JsonNode): FeeRuleSet {
            try {
                val prices = mutableMapOf<String, BigDecimal>()
                for (e in b.path("laborUnitPrices").properties()) {
                    if (!e.key.startsWith("_")) {
                        prices[e.key] = e.value.decimalValue()
                    }
                }
                val services = mutableListOf<ServiceBand>()
                for (s in b.path("baseManDays")) {
                    val bands = mutableListOf<AreaBand>()
                    for (a in s.path("areaBands")) {
                        bands.add(AreaBand(a.get("fromM2").decimalValue(), a.get("toM2").decimalValue(),
                            decimalMap(a.path("workItems"))))
                    }
                    val mix = decimalMap(s.path("gradeMix"))
                    services.add(ServiceBand(s.get("serviceType").asText(), s.get("facilityClass").asText(),
                        java.util.List.copyOf(bands), mix))
                }
                val factors = mutableListOf<AdjustmentFactor>()
                for (f in b.path("adjustmentFactors")) {
                    factors.add(AdjustmentFactor(f.get("key").asText(), f.get("when").asText(),
                        f.get("factor").decimalValue()))
                }
                val r = b.path("rounding")
                return FeeRuleSet(id, b.get("ruleVersion").asText(), b.path("legalBasis").asText(""),
                    prices, range(b.get("overheadRate")), range(b.get("techFeeRate")),
                    Rounding.valueOf(r.path("line").asText("FLOOR_1")),
                    Rounding.valueOf(r.path("total").asText("FLOOR_1000")), java.util.List.copyOf(services),
                    java.util.List.copyOf(factors))
            } catch (e: DomainException) {
                throw e
            } catch (e: RuntimeException) {
                throw DomainException(SalCodes.RULE_INVALID, "대가 규칙 본문 구조 오류: " + e.message)
            }
        }

        private fun range(n: JsonNode): RateRange =
            RateRange(n.get("min").decimalValue(), n.get("max").decimalValue(), n.get("default").decimalValue())

        private fun decimalMap(n: JsonNode): Map<String, BigDecimal> {
            val entries = mutableListOf<Map.Entry<String, JsonNode>>()
            n.properties().forEach { entries.add(it) }
            entries.sortWith { a, b ->
                val ia = CANONICAL_ORDER.indexOf(a.key)
                val ib = CANONICAL_ORDER.indexOf(b.key)
                if (ia >= 0 && ib >= 0) {
                    Integer.compare(ia, ib)
                } else if (ia >= 0 || ib >= 0) {
                    if (ia >= 0) -1 else 1
                } else {
                    a.key.compareTo(b.key)
                }
            }
            val m = mutableMapOf<String, BigDecimal>()
            entries.forEach { m[it.key] = it.value.decimalValue() }
            return m
        }
    }
}
