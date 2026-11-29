package com.atomeng.common.core.util

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import java.io.IOException
import java.nio.charset.StandardCharsets

/**
 * 키를 정렬한 정규(Canonical) JSON. 멱등 키 요청 해시가 JSON 키 순서·공백에 흔들리지 않게 한다
 * (00-IMPL Step 5 함정·팁). JSON이 아니면 원문 문자열을 그대로 쓴다.
 */
object CanonicalJson {

    private val MAPPER = ObjectMapper()

    @JvmStatic
    fun canonicalize(body: ByteArray?): String {
        if (body == null || body.isEmpty()) {
            return ""
        }
        return try {
            val node: JsonNode? = MAPPER.readTree(body)
            if (node == null || node.isMissingNode) {
                ""
            } else {
                MAPPER.writeValueAsString(sort(node))
            }
        } catch (e: IOException) {
            String(body, StandardCharsets.UTF_8)
        }
    }

    private fun sort(node: JsonNode): JsonNode {
        if (node.isObject) {
            val sorted = MAPPER.createObjectNode()
            val names = ArrayList<String>()
            node.fieldNames().forEachRemaining { names.add(it) }
            names.sort()
            for (n in names) {
                sorted.set<JsonNode>(n, sort(node.get(n)))
            }
            return sorted
        }
        if (node.isArray) {
            val arr = MAPPER.createArrayNode()
            node.forEach { child -> arr.add(sort(child)) }
            return arr
        }
        return node
    }
}
