package com.atomeng.erp.sal.application

import java.math.BigDecimal
import java.time.Duration
import java.util.Objects
import org.springframework.boot.context.properties.ConfigurationProperties

/**
 * SAL 설정 (설계 01 · 01-IMPL Step 2·10).
 * discountLimits — BR-SAL-006 역할 · 그룹별 할인 한도(초과 시 EXEC 승인). 비우면 SALES 0.05 · SALES_LEAD 0.10 · EXEC 0.49.
 * collectOverlap — BR-SAL-013 직전 성공 range_to 에서 겹쳐 다시 읽는 시간(10분), initialLookback — 첫 실행 조회 구간(2일).
 *
 * Java record 의 컴팩트 생성자(기본값 채우기)는 `@JvmRecord` 로 옮길 수 없어 일반 클래스로 둔다(생성자 바인딩 · accessor 이름 같음).
 */
@ConfigurationProperties("atom.sal")
class SalProperties(discountLimits: Map<String, BigDecimal>?, estimateValidDays: Int?, collectOverlap: Duration?,
                    initialLookback: Duration?) {

    @get:JvmName("discountLimits")
    val discountLimits: Map<String, BigDecimal> = java.util.Map.copyOf(
        if (discountLimits == null || discountLimits.isEmpty()) {
            val m = LinkedHashMap<String, BigDecimal>()
            m["SALES"] = BigDecimal("0.05")
            m["SALES_LEAD"] = BigDecimal("0.10")
            m["EXEC"] = BigDecimal("0.49")
            m
        } else {
            discountLimits
        })

    @get:JvmName("estimateValidDays")
    val estimateValidDays: Int? = estimateValidDays ?: 30

    @get:JvmName("collectOverlap")
    val collectOverlap: Duration = collectOverlap ?: Duration.ofMinutes(10)

    @get:JvmName("initialLookback")
    val initialLookback: Duration = initialLookback ?: Duration.ofDays(2)

    override fun equals(other: Any?): Boolean = this === other || (other is SalProperties
            && discountLimits == other.discountLimits && estimateValidDays == other.estimateValidDays
            && collectOverlap == other.collectOverlap && initialLookback == other.initialLookback)

    override fun hashCode(): Int = Objects.hash(discountLimits, estimateValidDays, collectOverlap, initialLookback)

    override fun toString(): String = "SalProperties[discountLimits=$discountLimits, estimateValidDays=$estimateValidDays, " +
            "collectOverlap=$collectOverlap, initialLookback=$initialLookback]"
}
