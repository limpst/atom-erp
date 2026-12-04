package com.atomeng.erp.qar.domain.anchor

import com.atomeng.common.core.text.isBlankJava
import com.atomeng.common.core.text.trimJava
import com.atomeng.erp.rpt.api.RptRevisionQuery.Block
import com.atomeng.erp.rpt.api.RptRevisionQuery.Section
import java.util.Optional
import java.util.UUID

/**
 * 코멘트 앵커 검증 · 재매핑 (FR-QAR-004 · 005, B7.5, TC-QAR-007 · 014).
 * - TEXT_RANGE: blockId 가 리비전 블록에 있고 [start, end) 원문 = quote 여야 한다(오프셋은 블록 원문 기준).
 *   start/end 가 없으면 quote 의 첫 위치로 계산
 * - 재매핑: ① 같은 블록 quote 정확 일치 → OK(오프셋 같음) / REMAPPED ② 같은 블록 퍼지(레벤슈타인 비율 ≤ 15%) → REMAPPED
 *   ③ 같은 섹션 다른 블록에서 정확 · 퍼지 → REMAPPED(블록 이동) ④ 실패 → LOST(원 인용문 유지)
 */
class AnchorResolver private constructor() {

    enum class Status { OK, REMAPPED, LOST }

    @JvmRecord
    data class Remap(val status: Status, val anchor: Map<String, Any?>)

    companion object {
        const val FUZZY_RATIO = 0.15

        /** TEXT_RANGE 검증 → 정규화된 앵커(start · end · quote 확정) 또는 empty(불일치) */
        @JvmStatic
        fun validateTextRange(anchor: Map<String, Any?>, block: Block): Optional<Map<String, Any?>> {
            val text: String = block.text ?: ""
            val q = anchor["quote"]
            val quote = q?.toString()
            var start = intOf(anchor["start"])
            var end = intOf(anchor["end"])
            if (quote == null || quote.isEmpty()) {
                return Optional.empty()
            }
            if (start == null || end == null) {
                val i = text.indexOf(quote)
                if (i < 0) {
                    return Optional.empty()
                }
                start = i
                end = i + quote.length
            }
            if (start < 0 || end > text.length || start >= end || text.substring(start, end) != quote) {
                return Optional.empty()
            }
            val a = LinkedHashMap(anchor)
            a["type"] = "TEXT_RANGE"
            a["blockId"] = block.blockId
            a["sectionKey"] = block.sectionKey
            a["start"] = start
            a["end"] = end
            a["quote"] = quote
            return Optional.of(a)
        }

        @JvmStatic
        fun remap(old: Map<String, Any?>, newRevisionId: UUID?, sections: List<Section>): Remap {
            val type = old["type"].toString()
            val base = LinkedHashMap(old)
            base["revisionId"] = newRevisionId
            val sectionKey = old["sectionKey"]?.toString()
            if ("SECTION" == type) {
                val exists = sections.any { it.sectionKey == sectionKey }
                return Remap(if (exists) Status.OK else Status.LOST, base)
            }
            val blockId = old["blockId"]?.let { UUID.fromString(it.toString()) }
            val same: Block? = sections.asSequence().flatMap { it.blocks.asSequence() }.firstOrNull { it.blockId == blockId }
            if ("TEXT_RANGE" != type) {
                return Remap(if (same != null) Status.OK else Status.LOST, base)
            }
            val quote = old["quote"].toString()
            if (same != null) {
                val text: String = same.text!!   // Java 판 same.text().indexOf(..) 역참조 — null 이면 같은 NPE
                val i = text.indexOf(quote)
                if (i >= 0) {
                    val moved = i != intOf(old["start"])
                    return Remap(if (moved) Status.REMAPPED else Status.OK, at(base, same, i, i + quote.length))
                }
                val f = fuzzy(text, quote)
                if (f != null) {
                    return Remap(Status.REMAPPED, at(base, same, f[0], f[1]))
                }
            }
            for (s in sections) {
                if (s.sectionKey != sectionKey) {
                    continue
                }
                for (b in s.blocks) {
                    val i = b.text!!.indexOf(quote)   // Java 판도 역참조(NPE 같음)
                    if (i >= 0) {
                        return Remap(Status.REMAPPED, at(base, b, i, i + quote.length))
                    }
                }
                for (b in s.blocks) {
                    val f = fuzzy(b.text, quote)
                    if (f != null) {
                        return Remap(Status.REMAPPED, at(base, b, f[0], f[1]))
                    }
                }
            }
            base["lostQuote"] = quote
            return Remap(Status.LOST, base)
        }

        private fun at(base: Map<String, Any?>, b: Block, start: Int, end: Int): Map<String, Any?> {
            val a = LinkedHashMap(base)
            a["blockId"] = b.blockId
            a["sectionKey"] = b.sectionKey
            a["start"] = start
            a["end"] = end
            a["quote"] = b.text!!.substring(start, end)   // Java 판도 역참조(NPE 같음)
            return a
        }

        /** 길이 ±15% 창 중 레벤슈타인 비율 최소(≤ 15%) 구간 — [start, end] 또는 null */
        internal fun fuzzy(text: String?, quote: String): IntArray? {
            if (text == null || quote.isEmpty()) {
                return null
            }
            val q = quote.length
            val slack = Math.max(1, Math.ceil(q * FUZZY_RATIO).toInt())
            var best = Double.MAX_VALUE
            var span: IntArray? = null
            for (len in Math.max(1, q - slack)..q + slack) {
                var s = 0
                while (s + len <= text.length) {
                    val d = TextNorm.levenshtein(text.substring(s, s + len), quote)
                    val r = d.toDouble() / q
                    if (r < best) {
                        best = r
                        span = intArrayOf(s, s + len)
                    }
                    s++
                }
            }
            return if (best <= FUZZY_RATIO) span else null
        }

        internal fun intOf(o: Any?): Int? {
            if (o is Number) {
                return o.toInt()
            }
            if (o is String && !o.isBlankJava()) {
                return try {
                    Integer.parseInt(o.trimJava())
                } catch (e: NumberFormatException) {
                    null
                }
            }
            return null
        }
    }
}
