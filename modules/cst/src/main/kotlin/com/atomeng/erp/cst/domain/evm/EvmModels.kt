package com.atomeng.erp.cst.domain.evm

import java.math.BigDecimal
import java.time.LocalDate
import java.util.Objects

/**
 * EVM 입력·출력·경보 모델 (설계 B7.2, FR-CST-010·011). 모든 금액은 KRW BigDecimal
 *
 * Kotlin 전환: 기본값을 채우는 compact constructor 가 있던 record(PlannedLine · WbsProgress · EvmInput)는 @JvmRecord 로
 * 옮길 수 없어, 같은 접근자 · equals · hashCode · toString 을 가진 final class 로 둔다. 나머지는 @JvmRecord.
 */
class EvmModels private constructor() {

    /** 실행예산 라인의 PV 분포. start/end 가 없으면 PV 에 기여하지 않는다(일정 미정 라인) */
    class PlannedLine(amount: BigDecimal?, plannedStart: LocalDate?, plannedEnd: LocalDate?, distribution: Distribution?) {
        @get:JvmName("amount")
        val amount: BigDecimal = Objects.requireNonNull(amount, "amount")!!

        @get:JvmName("plannedStart")
        val plannedStart: LocalDate? = plannedStart

        @get:JvmName("plannedEnd")
        val plannedEnd: LocalDate? = plannedEnd

        @get:JvmName("distribution")
        val distribution: Distribution = distribution ?: Distribution.LINEAR

        override fun equals(other: Any?): Boolean =
            this === other || (other is PlannedLine && amount == other.amount && plannedStart == other.plannedStart
                && plannedEnd == other.plannedEnd && distribution == other.distribution)

        override fun hashCode(): Int = Objects.hash(amount, plannedStart, plannedEnd, distribution)

        override fun toString(): String =
            "PlannedLine[amount=$amount, plannedStart=$plannedStart, plannedEnd=$plannedEnd, distribution=$distribution]"
    }

    /** WBS 단위: 예산(라인 합) · 최신 진척률(%) · 실적원가(WBS 지정 원장 합, 미지정은 0) */
    class WbsProgress(wbsCode: String?, budget: BigDecimal?, pctComplete: BigDecimal?, actualCost: BigDecimal?) {
        @get:JvmName("wbsCode")
        val wbsCode: String? = wbsCode

        @get:JvmName("budget")
        val budget: BigDecimal = Objects.requireNonNull(budget, "budget")!!

        @get:JvmName("pctComplete")
        val pctComplete: BigDecimal = pctComplete ?: BigDecimal.ZERO

        @get:JvmName("actualCost")
        val actualCost: BigDecimal = actualCost ?: BigDecimal.ZERO

        override fun equals(other: Any?): Boolean =
            this === other || (other is WbsProgress && wbsCode == other.wbsCode && budget == other.budget
                && pctComplete == other.pctComplete && actualCost == other.actualCost)

        override fun hashCode(): Int = Objects.hash(wbsCode, budget, pctComplete, actualCost)

        override fun toString(): String =
            "WbsProgress[wbsCode=$wbsCode, budget=$budget, pctComplete=$pctComplete, actualCost=$actualCost]"
    }

    /**
     * @param cpiSlope3w 최근 3주 CPI 기울기(주당). 정보가 없으면 0
     */
    class EvmInput(asOf: LocalDate?, bac: BigDecimal?, contractAmount: BigDecimal?, lines: List<PlannedLine>,
                   wbs: List<WbsProgress>, actualCost: BigDecimal?, cpiSlope3w: BigDecimal?) {
        @get:JvmName("asOf")
        val asOf: LocalDate = Objects.requireNonNull(asOf, "asOf")!!

        @get:JvmName("bac")
        val bac: BigDecimal = Objects.requireNonNull(bac, "bac")!!

        @get:JvmName("contractAmount")
        val contractAmount: BigDecimal

        @get:JvmName("lines")
        val lines: List<PlannedLine>

        @get:JvmName("wbs")
        val wbs: List<WbsProgress>

        @get:JvmName("actualCost")
        val actualCost: BigDecimal = Objects.requireNonNull(actualCost, "actualCost")!!

        @get:JvmName("cpiSlope3w")
        val cpiSlope3w: BigDecimal

        init {
            this.contractAmount = contractAmount ?: BigDecimal.ZERO
            this.lines = java.util.List.copyOf(lines)
            this.wbs = java.util.List.copyOf(wbs)
            this.cpiSlope3w = cpiSlope3w ?: BigDecimal.ZERO
        }

        override fun equals(other: Any?): Boolean =
            this === other || (other is EvmInput && asOf == other.asOf && bac == other.bac
                && contractAmount == other.contractAmount && lines == other.lines && wbs == other.wbs
                && actualCost == other.actualCost && cpiSlope3w == other.cpiSlope3w)

        override fun hashCode(): Int = Objects.hash(asOf, bac, contractAmount, lines, wbs, actualCost, cpiSlope3w)

        override fun toString(): String =
            "EvmInput[asOf=$asOf, bac=$bac, contractAmount=$contractAmount, lines=$lines, wbs=$wbs, " +
                "actualCost=$actualCost, cpiSlope3w=$cpiSlope3w]"
    }

    enum class EacMethod { EARLY_REMAINING_AS_PLANNED, CPI_SPI_COMPOSITE, BAC_OVER_CPI }

    /** tcpi 는 BAC = AC 일 때 정의되지 않아 null */
    @JvmRecord
    data class EvmResult(val bac: BigDecimal, val pv: BigDecimal, val ev: BigDecimal, val ac: BigDecimal,
                         val cv: BigDecimal, val sv: BigDecimal, val cpi: BigDecimal, val spi: BigDecimal,
                         val eac: BigDecimal, val etc: BigDecimal, val vac: BigDecimal, val tcpi: BigDecimal?,
                         val eacMethod: EacMethod)

    enum class AlertLevel {
        GREEN, YELLOW, RED;

        fun max(o: AlertLevel): AlertLevel = if (o.ordinal > ordinal) o else this
    }

    @JvmRecord
    data class EvmAlert(val code: String, val level: AlertLevel, val wbs: String?, val message: String,
                        val requiresComment: Boolean)

    @JvmRecord
    data class Assessment(val level: AlertLevel, val alerts: List<EvmAlert>)

    /**
     * 경보 정책 (설계 B7.2 · 08-IMPL Step 11 기본값). burnGapPctPoint = 예산 소진율 - 진척률 허용 차(설계 A3.2-8, 20%p).
     * wbsOverrunRatio = WBS 실적/예산 초과 비율(1.0 = 예산 초과 즉시 경보).
     */
    @JvmRecord
    data class AlertPolicy(val redCpi: BigDecimal, val redSpi: BigDecimal, val yellowCpi: BigDecimal,
                           val yellowSpi: BigDecimal, val yellowEacRatio: BigDecimal, val burnGapPctPoint: BigDecimal,
                           val wbsOverrunRatio: BigDecimal) {
        companion object {
            @JvmStatic
            fun defaults(): AlertPolicy =
                AlertPolicy(BigDecimal("0.85"), BigDecimal("0.80"), BigDecimal("0.95"),
                    BigDecimal("0.90"), BigDecimal("0.90"), BigDecimal("20"), BigDecimal.ONE)
        }
    }
}
