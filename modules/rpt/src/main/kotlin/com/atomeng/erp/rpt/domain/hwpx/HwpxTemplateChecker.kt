package com.atomeng.erp.rpt.domain.hwpx

import com.atomeng.common.core.text.stripJava as jstrip
import com.fasterxml.jackson.databind.JsonNode
import java.util.TreeSet
import org.w3c.dom.Element
import org.w3c.dom.Node

/**
 * 템플릿 검증 (06-IMPL Step 8 TemplateValidator, TC-RPT-005): run 분할 정규화 후
 * 필수 placeholder 존재 · 매니페스트에 없는 placeholder 금지 · `{{#each}}`/`{{/each}}` 같은 표 행 안 짝.
 */
object HwpxTemplateChecker {

    @JvmRecord
    data class Result(val errors: List<String>, val placeholders: Set<String>, val normalizedRuns: Int) {
        fun valid(): Boolean = errors.isEmpty()
    }

    @JvmStatic
    fun check(template: HwpxPackage, manifest: JsonNode): Result {
        val errors = ArrayList<String>()
        val sec = Owpml.parse(template.get(HwpxPackage.SECTION0), HwpxPackage.SECTION0)
        val merged = RunNormalizer.normalize(sec)
        val found: MutableSet<String> = TreeSet()
        for (t in Owpml.all(sec, Owpml.HP, "t")) {
            val m = RunNormalizer.PLACEHOLDER.matcher(t.textContent)
            while (m.find()) {
                found.add(m.group())
            }
        }
        val ph = manifest.path("placeholders")
        val repeats: MutableSet<String> = TreeSet()
        manifest.path("repeats").properties().forEach { e -> repeats.add(e.key) }
        for (p in found) {
            val inner = p.substring(2, p.length - 2).jstrip()
            if (inner.startsWith("#each ")) {
                if (!repeats.contains(inner.substring(6).jstrip())) {
                    errors.add("UNKNOWN_REPEAT: $p")
                }
            } else if (inner == "/each" || inner.startsWith("this.") || p == HwpxBinder.BLOCKS_PLACEHOLDER) {
                continue
            } else if (!ph.has(inner)) {
                errors.add("UNKNOWN_PLACEHOLDER: $p")
            }
        }
        ph.properties().forEach { e ->
            if (e.value.path("required").asBoolean(false) && !found.contains("{{" + e.key + "}}")) {
                errors.add("REQUIRED_PLACEHOLDER_MISSING: " + e.key)
            }
        }
        for (tr in Owpml.all(sec, Owpml.HP, "tr")) {
            val text = tr.textContent
            val open = HwpxBinder.EACH.matcher(text).find()
            val close = text.contains("{{/each}}")
            if (open != close) {
                errors.add("UNPAIRED_EACH: " + text.jstrip())
            }
        }
        for (p in Owpml.all(sec, Owpml.HP, "p")) {
            val text = Owpml.paragraphText(p)
            if (text.contains("{{#each") && !isInRow(p)) {
                errors.add("EACH_OUTSIDE_TABLE_ROW: " + text.jstrip())
            }
        }
        return Result(java.util.List.copyOf(errors), found, merged)
    }

    private fun isInRow(p: Element): Boolean {
        var n: Node? = p.parentNode
        while (n != null) {
            if (n is Element && Owpml.HP == n.namespaceURI && "tr" == n.localName) {
                return true
            }
            n = n.parentNode
        }
        return false
    }
}
