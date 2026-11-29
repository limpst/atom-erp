package com.atomeng.erp.sal.domain.fee

import com.fasterxml.jackson.annotation.JsonProperty
import com.fasterxml.jackson.annotation.JsonPropertyOrder
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Objects
import java.util.UUID

/** 대가 산정 입력 · 출력 모델 (설계 B4.1 FeeCalcRequest / FeeCalcResult) */
class FeeModels private constructor() {

    /**
     * 산정 시점 시설물 규모(BR-SAL-002 스냅샷). FAC 조회 API 가 아직 없어 요청에서 받는다(⚠️ fac::api 조회 포트 공개 후 자동 채움).
     * years = 기준일 연도 − 준공연도.
     */
    @JvmRecord
    data class FacilityProfile(val facilityClass: String?, val grossAreaM2: BigDecimal?, val structure: String?,
                               val basementFloors: Int?, val floors: Int?, val completionYear: Int?,
                               val inUse: Boolean?) {

        fun variable(name: String?, asOfYear: Int): Any? = when (name) {
            "years" -> if (completionYear == null) null else asOfYear - completionYear
            "structure" -> structure
            "basementFloors" -> basementFloors
            "inUse" -> inUse
            "grossAreaM2" -> grossAreaM2
            "floors" -> floors
            else -> null
        }
    }

    @JvmRecord
    data class Expense(val item: String?, val quantity: BigDecimal?, val unitPrice: BigDecimal?)

    @JvmRecord
    data class ManDayOverride(val workItem: String?, val adjFactor: BigDecimal?, val reason: String?)

    /**
     * Java record 의 컴팩트 생성자(expenses · manDayOverrides 의 null → 빈 목록, 불변 복사)는 `@JvmRecord` 로 옮길 수 없어
     * 일반 클래스로 둔다. accessor 이름(`asOfDate()` …) · Jackson 직렬화 이름 · 순서(calc_trace.command) · equals 는 record 와 같다.
     */
    @JsonPropertyOrder("asOfDate", "serviceType", "overheadRate", "techFeeRate", "expenses", "manDayOverrides")
    class FeeCalcCommand(asOfDate: LocalDate?, serviceType: String?, overheadRate: BigDecimal?, techFeeRate: BigDecimal?,
                         expenses: List<Expense>?, manDayOverrides: List<ManDayOverride>?) {

        @get:JvmName("asOfDate") @get:JsonProperty("asOfDate")
        val asOfDate: LocalDate? = asOfDate

        @get:JvmName("serviceType") @get:JsonProperty("serviceType")
        val serviceType: String? = serviceType

        @get:JvmName("overheadRate") @get:JsonProperty("overheadRate")
        val overheadRate: BigDecimal? = overheadRate

        @get:JvmName("techFeeRate") @get:JsonProperty("techFeeRate")
        val techFeeRate: BigDecimal? = techFeeRate

        @get:JvmName("expenses") @get:JsonProperty("expenses")
        val expenses: List<Expense> = if (expenses == null) java.util.List.of() else java.util.List.copyOf(expenses)

        @get:JvmName("manDayOverrides") @get:JsonProperty("manDayOverrides")
        val manDayOverrides: List<ManDayOverride> =
            if (manDayOverrides == null) java.util.List.of() else java.util.List.copyOf(manDayOverrides)

        override fun equals(other: Any?): Boolean = this === other || (other is FeeCalcCommand
                && asOfDate == other.asOfDate && serviceType == other.serviceType
                && overheadRate == other.overheadRate && techFeeRate == other.techFeeRate
                && expenses == other.expenses && manDayOverrides == other.manDayOverrides)

        override fun hashCode(): Int = Objects.hash(asOfDate, serviceType, overheadRate, techFeeRate, expenses,
            manDayOverrides)

        override fun toString(): String = "FeeCalcCommand[asOfDate=$asOfDate, serviceType=$serviceType, " +
                "overheadRate=$overheadRate, techFeeRate=$techFeeRate, expenses=$expenses, manDayOverrides=$manDayOverrides]"
    }

    /** 산출내역 1줄 — LABOR(공종 × 등급) / EXPENSE(경비 항목) */
    @JvmRecord
    data class FeeLine(val lineType: String?, val workItem: String?, val grade: String?, val baseManDays: BigDecimal?,
                       val adjFactor: BigDecimal?, val manDays: BigDecimal?, val unitPrice: BigDecimal?,
                       val quantity: BigDecimal?, val amount: BigDecimal?)

    @JvmRecord
    data class FeeCalcResult(val ruleSetId: UUID?, val ruleVersion: String?, val legalBasis: String?,
                             val lines: List<FeeLine>, val directLabor: BigDecimal, val directExpense: BigDecimal,
                             val overheadRate: BigDecimal, val overhead: BigDecimal, val techFeeRate: BigDecimal,
                             val techFee: BigDecimal, val subtotal: BigDecimal, val vat: BigDecimal,
                             val explanations: List<String>, val warnings: List<String>,
                             val overheadRange: FeeRuleSet.RateRange, val techFeeRange: FeeRuleSet.RateRange)
}
