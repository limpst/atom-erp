package com.atomeng.erp.rpt.domain

import com.atomeng.common.core.text.stripJava as jstrip
import com.atomeng.common.core.util.Hashing
import com.fasterxml.jackson.core.JsonGenerator
import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.SerializationFeature
import com.fasterxml.jackson.databind.json.JsonMapper
import com.fasterxml.jackson.databind.node.JsonNodeFactory
import com.fasterxml.jackson.databind.node.ObjectNode
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule
import java.math.BigDecimal
import java.nio.charset.StandardCharsets
import java.text.Normalizer

/**
 * 정규(Canonical) JSON — 스냅샷 · 등급 결과 · 본문 해시의 재현성(NFR-RPT-03, 06-IMPL Step 3 팁).
 * 키 정렬, 소수는 BigDecimal(0.30 = 0.3, 지수 표기 금지), 날짜는 ISO 문자열. double 은 쓰지 않는다.
 */
object RptJson {

    private val NODES: JsonNodeFactory = JsonNodeFactory.instance

    /** Java 원본 "\s+" 는 Java 15 문자열 이스케이프(\s = 공백 1자)라 정규식 " +" 와 같다 — 그대로 유지 */
    private val SPACES = Regex(" +")

    /** 읽기 · 변환용(소수 → BigDecimal) */
    @JvmField
    val MAPPER: ObjectMapper = JsonMapper.builder()
        .addModule(JavaTimeModule())
        .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
        .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
        .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
        .enable(JsonGenerator.Feature.WRITE_BIGDECIMAL_AS_PLAIN)
        .build()

    @JvmStatic
    fun tree(value: Any?): JsonNode? = MAPPER.valueToTree(value)

    @JvmStatic
    fun canonicalBytes(value: Any?): ByteArray {
        val n = if (value is JsonNode) value else tree(value)
        try {
            return MAPPER.writeValueAsString(normalize(n)).toByteArray(StandardCharsets.UTF_8)
        } catch (e: JsonProcessingException) {
            throw IllegalStateException(e)
        }
    }

    @JvmStatic
    fun sha256(value: Any?): String = Hashing.sha256Hex(canonicalBytes(value))

    /** 블록 텍스트 해시(anchors.json textHash · rpt.block.text_hash): NFC · 공백 정리 후 SHA-256 */
    @JvmStatic
    fun textHash(text: String?): String {
        val t = if (text == null) "" else SPACES.replace(Normalizer.normalize(text, Normalizer.Form.NFC), " ").jstrip()
        return Hashing.sha256Hex(t)
    }

    @JvmStatic
    fun normalize(n: JsonNode?): JsonNode {
        if (n == null || n.isNull) {
            return NODES.nullNode()
        }
        if (n.isObject) {
            val out: ObjectNode = NODES.objectNode()
            val names = ArrayList<String>()
            n.properties().forEach { e -> names.add(e.key) }
            java.util.Collections.sort(names)
            for (k in names) {
                out.set<JsonNode>(k, normalize(n.get(k)))
            }
            return out
        }
        if (n.isArray) {
            val out = NODES.arrayNode()
            n.forEach { c -> out.add(normalize(c)) }
            return out
        }
        if (n.isNumber && !n.isIntegralNumber) {
            return NODES.numberNode(plain(n.decimalValue()))
        }
        if (n.isBigInteger || n.isLong || n.isInt) {
            return NODES.numberNode(BigDecimal(n.bigIntegerValue()))
        }
        return n
    }

    @JvmStatic
    fun plain(v: BigDecimal): BigDecimal {
        val s = v.stripTrailingZeros()
        return if (s.scale() < 0) s.setScale(0) else s
    }
}
