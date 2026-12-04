package com.atomeng.erp.qar.domain.autocheck

import com.atomeng.common.core.text.trimJava
import java.math.BigDecimal
import java.util.Locale
import java.util.regex.Pattern

/**
 * 한국어 수치 표현 추출기 (07-IMPL Step 4 NumberExtractor): "폭 0.3mm 수직균열이 3개소", "총 4건", "약 2.4m", "0.2~0.3mm".
 * 단위 정규화 ㎜→mm, ㎡·m2→m², 곳·EA·개·건→COUNT. 범위는 [v1, v2] 로 보존. 문맥(층 · 부재 · 결함 유형)은
 * 수치가 들어 있는 문장의 수치 앞쪽에서 가장 가까운 표현으로 정한다.
 */
class NumberExtractor private constructor() {

    // 이름 Unit 은 Java 시절 이름 그대로(JVM 이름 유지). 이 클래스 안에서는 kotlin.Unit 을 가린다.
    enum class Unit { COUNT, MM, M, M2, PERCENT }

    @JvmRecord
    data class Mention(
        val start: Int,
        val end: Int,
        val raw: String,
        val approx: Boolean,
        val v1: BigDecimal,
        val v2: BigDecimal?,
        val unit: Unit,
        val floor: String?,
        val member: String?,
        val defectType: String?,
        val total: Boolean,
    ) {
        fun matches(expected: BigDecimal?, tol: BigDecimal?): Boolean {
            if (expected == null) {
                return false
            }
            val t = tol ?: BigDecimal.ZERO
            if (v2 != null) {
                return expected.compareTo(v1.subtract(t)) >= 0 && expected.compareTo(v2.add(t)) <= 0
            }
            val allowed = if (approx) t.max(BigDecimal.ONE.movePointLeft(Math.max(v1.scale(), 0))) else t
            return expected.subtract(v1).abs().compareTo(allowed) <= 0
        }

        fun hasLocation(): Boolean = floor != null && member != null && defectType != null
    }

    companion object {
        private val NUM: Pattern = Pattern.compile(
            "(?<approx>약\\s*)?(?<v1>\\d+(?:\\.\\d+)?)(?:\\s*[–\\-~]\\s*(?<v2>\\d+(?:\\.\\d+)?))?\\s*" +
                "(?<unit>mm|㎜|m²|㎡|m2|m(?![a-zA-Z])|개소|곳|EA|개|건|%)")
        private val FLOOR: Pattern =
            Pattern.compile("(?<b>지하\\s*(?<bn>\\d+)\\s*층|B(?<bb>\\d+)F)|(?<f>(?<fn>\\d+)\\s*(?:층|F))")
        private val MEMBERS: Map<String, String> = mapOf("기둥" to "COLUMN", "보" to "BEAM", "슬래브" to "SLAB",
            "벽체" to "WALL", "벽" to "WALL", "계단" to "STAIR")
        private val DEFECTS: Map<String, String> = mapOf("균열" to "CRACK", "박리" to "SPALL", "박락" to "SPALL",
            "철근노출" to "REBAR_EXPOSURE", "철근 노출" to "REBAR_EXPOSURE", "백태" to "EFFLORESCENCE", "누수" to "LEAK")

        /**
         * 리비전 언어별 추출(2026-12-04 묶음 AD): ko(또는 null — 언어 열 이전 리비전)는 [extract] 그대로, en · vi 는
         * [LocalizedNumberExtractor]. 그 밖의 언어(ru 등)는 null — 자동 비교를 할 수 없다는 뜻(호출자가 INFO 로 남긴다).
         */
        @JvmStatic
        fun extract(text: String?, language: String?): List<Mention>? {
            if (language == null || language.equals("ko", ignoreCase = true)) {
                return extract(text)
            }
            val x = LocalizedNumberExtractor.of(language) ?: return null
            return if (text == null) listOf() else x.extract(text)
        }

        @JvmStatic
        fun extract(text: String?): List<Mention> {
            val out = mutableListOf<Mention>()
            if (text == null) {
                return out
            }
            val m = NUM.matcher(text)
            while (m.find()) {
                // 층 표기(1F · 2층) · 영문 식별자(D-0001, v1) 안의 숫자는 제외
                val s = m.start("v1")
                if (s > 0 && (Character.isLetter(text[s - 1]) && text[s - 1].code < 128 || text[s - 1] == '-')) {
                    continue
                }
                val unit = when (m.group("unit")) {
                    "mm", "㎜" -> Unit.MM
                    "m²", "㎡", "m2" -> Unit.M2
                    "m" -> Unit.M
                    "%" -> Unit.PERCENT
                    else -> Unit.COUNT
                }
                val sentenceStart = sentenceStart(text, m.start())
                val before = text.substring(sentenceStart, m.start())
                val after = text.substring(m.end(), sentenceEnd(text, m.end()))
                val floorBefore = lastFloor(before)
                val memberBefore = nearest(before, MEMBERS, "")
                val floor = floorBefore ?: firstFloor(after)
                val member = nearest(before, MEMBERS, after)
                val defect = nearest(before, DEFECTS, after)
                // 총수 표현: "총 N건" · "결함 N건"(수치 앞에 층 · 부재 한정이 없을 때)
                val total = before.contains("총") || before.contains("전체") || before.contains("합계") ||
                    (unit == Unit.COUNT && before.contains("결함") && floorBefore == null && memberBefore == null)
                out.add(Mention(m.start(), m.end(), m.group().trimJava(), m.group("approx") != null,
                    BigDecimal(m.group("v1")), if (m.group("v2") == null) null else BigDecimal(m.group("v2")), unit,
                    floor, member, defect, total))
            }
            return out
        }

        private fun sentenceStart(t: String, pos: Int): Int {
            for (i in pos - 1 downTo 0) {
                val c = t[i]
                if (c == '\n' || (c == '.' && (i + 1 >= t.length || !Character.isDigit(t[i + 1])))) {
                    return i + 1
                }
            }
            return 0
        }

        private fun sentenceEnd(t: String, pos: Int): Int {
            for (i in pos until t.length) {
                val c = t[i]
                if (c == '\n' || (c == '.' && (i + 1 >= t.length || !Character.isDigit(t[i + 1])))) {
                    return i
                }
            }
            return t.length
        }

        internal fun firstFloor(s: String): String? {
            val m = FLOOR.matcher(s)
            if (!m.find()) {
                return null
            }
            return if (m.group("b") != null) "B" + (m.group("bn") ?: m.group("bb")) else m.group("fn") + "F"
        }

        internal fun lastFloor(s: String): String? {
            val m = FLOOR.matcher(s)
            var last: String? = null
            while (m.find()) {
                last = if (m.group("b") != null) {
                    "B" + (m.group("bn") ?: m.group("bb"))
                } else {
                    m.group("fn") + "F"
                }
            }
            return last
        }

        /** 수치 앞쪽에서 가장 가까운(마지막) 사전 단어, 없으면 뒤쪽 첫 단어 */
        private fun nearest(before: String, dict: Map<String, String>, after: String): String? {
            var best = -1
            var value: String? = null
            for (e in dict.entries) {
                val i = before.lastIndexOf(e.key)
                if (i >= 0 && (i > best || (i == best && value != null && e.key.length > 1))) {
                    if (e.key == "보" && isPartOfWord(before, i)) {
                        continue
                    }
                    best = i
                    value = e.value
                }
            }
            if (value != null) {
                return value
            }
            var first = Int.MAX_VALUE
            for (e in dict.entries) {
                val i = after.indexOf(e.key)
                if (i >= 0 && i < first && !(e.key == "보" && isPartOfWord(after, i))) {
                    first = i
                    value = e.value
                }
            }
            return value
        }

        /** "보수" · "보강" · "확보" 의 '보' 는 부재(보)가 아니다 */
        private fun isPartOfWord(s: String, i: Int): Boolean {
            val prevHangul = i > 0 && Character.UnicodeBlock.of(s[i - 1]) == Character.UnicodeBlock.HANGUL_SYLLABLES
            val nextHangul = i + 1 < s.length &&
                Character.UnicodeBlock.of(s[i + 1]) == Character.UnicodeBlock.HANGUL_SYLLABLES &&
                "의에는가를와".indexOf(s[i + 1]) < 0
            return prevHangul || nextHangul
        }

        internal fun lower(s: String): String = s.lowercase(Locale.ROOT)
    }
}
