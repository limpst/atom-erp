package com.atomeng.erp.qar.domain.autocheck

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.node.JsonNodeFactory
import java.math.BigDecimal

/**
 * 규칙 파라미터(qar.autocheck_rule_def.params) 읽기 도우미 — 세트 버전마다 값이 다를 수 있다(BR-QAR-007).
 * Kotlin 전환: Java compact constructor 의 null → 빈 객체 정규화는 [of] 가 한다(record 의 canonical 생성자는 값을 바꿀 수 없음).
 */
@JvmRecord
data class RuleParams(val node: JsonNode) {

    fun integer(key: String, dflt: Int): Int = if (node.path(key).isNumber) node.path(key).asInt() else dflt

    fun decimal(key: String, dflt: BigDecimal?): BigDecimal? =
        if (node.path(key).isNumber) node.path(key).decimalValue() else dflt

    fun strings(key: String): List<String> {
        val out = mutableListOf<String>()
        node.path(key).forEach { n -> out.add(n.asText()) }
        return out
    }

    fun get(key: String): JsonNode = node.path(key)

    companion object {
        @JvmField
        val EMPTY: RuleParams = RuleParams(JsonNodeFactory.instance.objectNode())

        /** null 파라미터(JSON 없음) → 빈 객체 — Java compact constructor 와 같은 정규화 */
        @JvmStatic
        fun of(node: JsonNode?): RuleParams = RuleParams(node ?: JsonNodeFactory.instance.objectNode())
    }
}
