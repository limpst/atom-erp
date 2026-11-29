package com.atomeng.erp.fcd.domain

import com.atomeng.erp.fcd.domain.rules.PyOps
import com.atomeng.erp.fcd.domain.rules.RuleSet
import com.atomeng.erp.fcd.domain.rules.RuleSetRegistry
import com.fasterxml.jackson.core.json.JsonReadFeature
import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.json.JsonMapper
import java.io.IOException
import java.io.UncheckedIOException
import java.nio.charset.StandardCharsets
import java.util.Objects
import java.util.TreeMap

/** 테스트 픽스처 로더 — 패리티 JSON(NaN 허용) · 클래스패스 룰셋 */
object Fixtures {

    @JvmField
    val JSON: ObjectMapper = JsonMapper.builder()
        .enable(JsonReadFeature.ALLOW_NON_NUMERIC_NUMBERS)
        .enable(DeserializationFeature.USE_LONG_FOR_INTS)
        .build()

    @JvmField
    val RULESET_FILES: Array<String> = arrayOf(
        "_draft_2026.2.0-cal.20261018.yaml", "_draft_2026.3.0-cal.20261018.yaml",
        "fcd-2025.2.0.yaml", "fcd-2026.1.0.yaml", "fcd-2026.2.0.yaml", "fcd-2026.3.0.yaml", "fcd-2026.4.0.yaml",
        "fcd-2026.5.0.yaml",
    )

    @JvmStatic
    @Suppress("UNCHECKED_CAST")
    fun json(resource: String): Map<String, Any?> {
        try {
            Objects.requireNonNull(Fixtures::class.java.getResourceAsStream(resource), resource).use { inp ->
                return PyOps.normalize(JSON.readValue(inp, Map::class.java)) as Map<String, Any?>
            }
        } catch (e: IOException) {
            throw UncheckedIOException(e)
        }
    }

    @JvmStatic
    fun text(resource: String): String {
        try {
            Objects.requireNonNull(Fixtures::class.java.getResourceAsStream(resource), resource).use { inp ->
                return String(inp.readAllBytes(), StandardCharsets.UTF_8)
            }
        } catch (e: IOException) {
            throw UncheckedIOException(e)
        }
    }

    /** 프로토타입 RuleSetRegistry.from_dir 와 같게: _draft* 는 항상 DRAFT */
    @JvmStatic
    fun rulesets(): Map<String, RuleSet> {
        val out: MutableMap<String, RuleSet> = TreeMap()
        for (f in RULESET_FILES) {
            val rs = RuleSet.parse(text("/fcd/rulesets/$f"), "fcd")
            if (f.startsWith("_draft")) {
                rs.markDraft()
            }
            out[f] = rs
        }
        return out
    }

    @JvmStatic
    fun registry(): RuleSetRegistry {
        val reg = RuleSetRegistry()
        rulesets().values.forEach { reg.add(it) }
        return reg
    }
}
