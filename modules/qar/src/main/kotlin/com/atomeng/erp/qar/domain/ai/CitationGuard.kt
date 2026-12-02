package com.atomeng.erp.qar.domain.ai

import com.atomeng.erp.qar.domain.anchor.TextNorm
import com.atomeng.common.core.text.isBlankJava
import com.atomeng.common.core.text.trimJava
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.node.IntNode
import com.fasterxml.jackson.databind.node.MissingNode
import java.math.BigDecimal
import java.util.Optional
import java.util.UUID
import java.util.regex.Pattern

/**
 * AI 지적 근거 인용 검증 (설계 B7.4 · 07-IMPL Step 9, 환각 방지). 모든 AI 지적은 보고서 위치를 인용해야 하며:
 * - 인용 없음 → NO_CITATION, 보고서 인용 없음 → NO_REPORT_CITATION
 * - report 인용의 blockId 가 리비전에 없음 → UNKNOWN_BLOCK, anchors.json 이 있는데 그 블록 앵커가 없음 → UNKNOWN_ANCHOR
 * - 인용문(quote)이 블록 원문(정규화)에 없음 → QUOTE_NOT_FOUND
 * - data 인용 ref 를 facts 에서 못 찾거나 값이 다름 → DATA_MISMATCH
 * - NUM_MISMATCH 인데 report + data 인용이 함께 없음 → INSUFFICIENT_EVIDENCE
 *
 * 거부된 지적은 guard_passed=false 로 저장만 하고(모델 평가용) 검토자에게 보이지 않는다(TC-QAR-005).
 */
class CitationGuard private constructor() {

    @JvmRecord
    data class Citation(val kind: String?, val blockId: UUID?, val quote: String?, val ref: String?, val value: Any?)

    @JvmRecord
    data class Draft(val category: String?, val severity: String?, val statement: String?, val citations: List<Citation>?)

    @JvmRecord
    data class Verdict(val passed: Boolean, val reason: String?) {
        companion object {
            internal fun reject(reason: String): Verdict = Verdict(false, reason)

            internal val ACCEPT: Verdict = Verdict(true, null)
        }
    }

    /**
     * @param blockTexts      리비전 블록 id → 원문
     * @param anchorBlockIds  anchors.json 블록 id 집합(렌더 전이면 null → 블록 존재만 확인)
     * @param facts           AI 요청에 실어 보낸 근거 데이터(JSON)
     */
    @JvmRecord
    data class Context(val blockTexts: Map<UUID?, String?>, val anchorBlockIds: Set<UUID?>?, val facts: JsonNode?)

    companion object {
        @JvmField
        val CATEGORIES: Set<String> = setOf("NUM_MISMATCH", "MISSING_EVIDENCE", "LOGIC_GAP", "RISKY_PHRASE",
            "MISSING_SECTION")

        private val TOKEN: Pattern = Pattern.compile("^([A-Za-z_][A-Za-z0-9_]*)(?:\\[([^\\]]+)])?$")
        /** Java String.split("\\.") 과 같게(끝의 빈 조각 제거) Pattern.split 사용 */
        private val DOT: Pattern = Pattern.compile("\\.")
        private val DIGITS: Pattern = Pattern.compile("\\d+")

        @JvmStatic
        fun guard(f: Draft, ctx: Context): Verdict {
            if (f.category == null || !CATEGORIES.contains(f.category)) {
                return Verdict.reject("INVALID_CATEGORY")
            }
            if (f.citations == null || f.citations.isEmpty()) {
                return Verdict.reject("NO_CITATION")
            }
            var hasReport = false
            var hasData = false
            for (c in f.citations) {
                if ("report".equals(c.kind, ignoreCase = true)) {
                    if (c.blockId == null || !ctx.blockTexts.containsKey(c.blockId)) {
                        return Verdict.reject("UNKNOWN_BLOCK")
                    }
                    if (ctx.anchorBlockIds != null && !ctx.anchorBlockIds.contains(c.blockId)) {
                        return Verdict.reject("UNKNOWN_ANCHOR")
                    }
                    val quote = TextNorm.normalize(c.quote)
                    if (quote.isEmpty() || !TextNorm.normalize(ctx.blockTexts[c.blockId]).contains(quote)) {
                        return Verdict.reject("QUOTE_NOT_FOUND")
                    }
                    hasReport = true
                } else if ("data".equals(c.kind, ignoreCase = true)) {
                    val actual = resolve(ctx.facts, c.ref)
                    if (actual.isEmpty || !sameValue(actual.get(), c.value)) {
                        return Verdict.reject("DATA_MISMATCH")
                    }
                    hasData = true
                } else {
                    return Verdict.reject("UNKNOWN_CITATION_KIND")
                }
            }
            if (!hasReport) {
                return Verdict.reject("NO_REPORT_CITATION")
            }
            if ("NUM_MISMATCH" == f.category && !hasData) {
                return Verdict.reject("INSUFFICIENT_EVIDENCE")
            }
            return Verdict.ACCEPT
        }

        /** "quantityTable[0].count" · "grade.computed" · "defects.length" · "defects[D-0001].widthMm" */
        @JvmStatic
        fun resolve(root: JsonNode?, ref: String?): Optional<JsonNode> {
            if (root == null || ref == null || ref.isBlankJava()) {
                return Optional.empty()
            }
            var cur: JsonNode = root
            for (part in DOT.split(ref)) {
                if ("length" == part && cur.isArray) {
                    cur = IntNode.valueOf(cur.size())
                    continue
                }
                val m = TOKEN.matcher(part)
                if (!m.matches()) {
                    return Optional.empty()
                }
                cur = cur.path(m.group(1))
                val idx: String? = m.group(2)
                if (idx != null) {
                    if (DIGITS.matcher(idx).matches()) {
                        cur = cur.path(Integer.parseInt(idx))
                    } else {
                        var found: JsonNode? = null
                        for (e in cur) {
                            if (idx == e.path("id").asText()) {
                                found = e
                            }
                        }
                        cur = found ?: MissingNode.getInstance()
                    }
                }
                if (cur.isMissingNode || cur.isNull) {
                    return Optional.empty()
                }
            }
            return Optional.of(cur)
        }

        internal fun sameValue(actual: JsonNode, claimed: Any?): Boolean {
            if (claimed == null) {
                return false
            }
            val a = decimal(actual.asText())
            val c = decimal(claimed.toString())
            if (a != null && c != null) {
                return a.compareTo(c) == 0
            }
            return TextNorm.normalize(actual.asText()) == TextNorm.normalize(claimed.toString())
        }

        private fun decimal(s: String?): BigDecimal? {
            if (s == null) {
                return null
            }
            return try {
                BigDecimal(s.trimJava())
            } catch (e: NumberFormatException) {
                null
            }
        }
    }
}
