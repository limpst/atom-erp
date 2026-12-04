package com.atomeng.erp.qar.domain.autocheck

import com.atomeng.common.core.text.trimJava
import com.atomeng.erp.qar.domain.autocheck.NumberExtractor.Mention
import java.math.BigDecimal
import java.util.Locale
import java.util.regex.Pattern

/**
 * 번역 보고서(en · vi) 본문 수치 추출기 (2026-12-04 묶음 AD — AC-NUM-001 다국어).
 * 한국어 [NumberExtractor] 와 같은 [Mention] 을 낸다: 수치 · 단위(COUNT · MM · M · M2 · PERCENT) · 문맥(층 · 부재 코드 · 결함 코드) · 총수 여부.
 *
 * 낱말은 rpt 용어집(`rpt/i18n/glossary/{en,vi}.json`)의 memberTypes · defectTypes · text.overview · text.opinion 문구 틀과 맞춘다
 * (용어집 낱말이 모두 인식되는지 `LocalizedNumberExtractorTest` 가 용어집 파일을 읽어 확인한다). 문구 틀이 "%d defect(s)" ·
 * "%d khuyết tật" 처럼 결함 총수를 쓰므로, 그 낱말이 단위 자리에 오면 총수로 본다.
 * 한국어(ko) 추출 결과는 바꾸지 않는다 — ko 는 언제나 [NumberExtractor.extract] 를 쓴다.
 */
internal class LocalizedNumberExtractor private constructor(
    private val num: Pattern,
    private val floors: List<Pair<Regex, (MatchResult) -> String>>,
    private val members: List<Pair<Regex, String>>,
    private val defects: List<Pair<Regex, String>>,
    private val genericDefect: Regex,
    private val countUnits: Regex,
    private val totalMarkers: Regex,
) {

    fun extract(text: String): List<Mention> {
        val out = mutableListOf<Mention>()
        val m = num.matcher(text)
        while (m.find()) {
            val s = m.start("v1")
            // 층 · 식별자(1F · B1 · D-0001 · v1) 안의 숫자는 제외 — ko 와 같은 기준
            if (s > 0 && (Character.isLetter(text[s - 1]) && text[s - 1].code < 128 || text[s - 1] == '-')) {
                continue
            }
            val unitText = m.group("unit")
            val unit = unitOf(unitText) ?: continue
            val sentenceStart = sentenceStart(text, m.start())
            val before = text.substring(sentenceStart, m.start())
            val after = text.substring(m.end(), sentenceEnd(text, m.end()))
            val floorBefore = lastFloor(before)
            val floor = floorBefore ?: firstFloor(after)
            val memberBefore = nearest(before, members, "")
            val member = nearest(before, members, after)
            val unitDefect = defects.firstOrNull { (r, _) -> r.matches(unitText) }?.second
            val generic = genericDefect.matches(unitText)
            val defect = when {
                unitDefect != null -> unitDefect
                generic -> null
                else -> nearest(before, defects, after)
            }
            val total = totalMarkers.containsMatchIn(before) ||
                (generic && floorBefore == null && memberBefore == null)
            val v2 = m.group("v2")
            out.add(Mention(m.start(), m.end(), m.group().trimJava(), m.group("approx") != null, decimal(m.group("v1")),
                if (v2 == null) null else decimal(v2), unit, floor, member, defect, total))
        }
        return out
    }

    private fun unitOf(u: String): NumberExtractor.Unit? = when {
        u == "mm" || u == "㎜" -> NumberExtractor.Unit.MM
        u == "m²" || u == "㎡" || u == "m2" -> NumberExtractor.Unit.M2
        u == "m" -> NumberExtractor.Unit.M
        u == "%" -> NumberExtractor.Unit.PERCENT
        genericDefect.matches(u) || countUnits.matches(u) || defects.any { (r, _) -> r.matches(u) } ->
            NumberExtractor.Unit.COUNT
        else -> null
    }

    private fun firstFloor(s: String): String? =
        floors.mapNotNull { (r, f) -> r.find(s)?.let { it.range.first to f(it) } }.minByOrNull { it.first }?.second

    private fun lastFloor(s: String): String? =
        floors.mapNotNull { (r, f) -> r.findAll(s).lastOrNull()?.let { it.range.first to f(it) } }
            .maxByOrNull { it.first }?.second

    companion object {
        private const val L = "(?<![\\p{L}\\p{M}])"   // 낱말 앞 경계(베트남어 성조 결합 문자 포함)
        private const val R = "(?![\\p{L}\\p{M}])"
        private val OPTS = setOf(RegexOption.IGNORE_CASE)

        private fun word(w: String): Regex = Regex("$L(?:$w)$R", OPTS)

        /** 영어 — 용어집 en.json memberTypes · defectTypes · "%d defect(s)" */
        private val EN = LocalizedNumberExtractor(
            Pattern.compile(
                "(?<approx>(?:about|approximately|around|roughly)\\s+)?(?<v1>\\d+(?:\\.\\d+)?)" +
                    "(?:\\s*(?:[–\\-~]|to)\\s*(?<v2>\\d+(?:\\.\\d+)?))?\\s*" +
                    "(?<unit>mm|㎜|m²|㎡|m2|m(?![a-zA-Z²])|%|defects?\\(s\\)|defects?|cracks?\\(s\\)|cracks?|cracking" +
                    "|spalls?|spalling|rebar exposures?|exposed rebars?|efflorescences?|leaks?|leakages?" +
                    "|locations?\\(s\\)|locations?|places?|spots?|points?|EA|pcs)(?![\\p{L}\\p{M}])",
                Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE,
            ),
            listOf(
                Regex("\\bB(\\d+)F\\b") to { m: MatchResult -> "B" + m.groupValues[1] },
                Regex("\\bbasement(?:\\s+level)?\\s*(\\d+)\\b", OPTS) to { m: MatchResult -> "B" + m.groupValues[1] },
                Regex("(?<![A-Za-z0-9])(\\d+)F\\b") to { m: MatchResult -> m.groupValues[1] + "F" },
                Regex("\\b(\\d+)(?:st|nd|rd|th)\\s+floor\\b", OPTS) to { m: MatchResult -> m.groupValues[1] + "F" },
                Regex("\\b(?:floor|level)\\s+(\\d+)\\b", OPTS) to { m: MatchResult -> m.groupValues[1] + "F" },
            ),
            listOf(word("columns?") to "COLUMN", word("beams?") to "BEAM", word("slabs?") to "SLAB",
                word("walls?") to "WALL", word("stair(?:case|way)?s?") to "STAIR", word("foundations?") to "FOUNDATION",
                word("roofs?") to "ROOF"),
            listOf(word("cracks?(?:\\(s\\))?|cracking") to "CRACK", word("spalls?|spalling") to "SPALL",
                word("rebar exposures?|exposed rebars?") to "REBAR_EXPOSURE", word("efflorescences?") to "EFFLORESCENCE",
                word("leaks?|leakages?") to "LEAK"),
            Regex("defects?(?:\\(s\\))?", OPTS),
            Regex("locations?(?:\\(s\\))?|places?|spots?|points?|EA|pcs", OPTS),
            Regex(L + "(?:total|overall|in all|altogether)" + R, OPTS),
        )

        /** 베트남어 — 용어집 vi.json memberTypes · defectTypes · "%d khuyết tật" · 소수점 쉼표(0,3 mm) */
        private val VI = LocalizedNumberExtractor(
            Pattern.compile(
                "(?<approx>(?:khoảng|chừng|gần)\\s+)?(?<v1>\\d+(?:[.,]\\d+)?)" +
                    "(?:\\s*(?:[–\\-~]|đến)\\s*(?<v2>\\d+(?:[.,]\\d+)?))?\\s*" +
                    "(?<unit>mm|㎜|m²|㎡|m2|m(?![\\p{L}²])|%|khuyết tật|vết nứt|chỗ nứt|chỗ bong tróc|vị trí|chỗ|điểm|cái|EA)" +
                    "(?![\\p{L}\\p{M}])",
                Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE,
            ),
            listOf(
                Regex("\\bB(\\d+)F\\b") to { m: MatchResult -> "B" + m.groupValues[1] },
                Regex(L + "tầng hầm\\s*(\\d+)", OPTS) to { m: MatchResult -> "B" + m.groupValues[1] },
                Regex("(?<![A-Za-z0-9])(\\d+)F\\b") to { m: MatchResult -> m.groupValues[1] + "F" },
                Regex(L + "tầng\\s*(\\d+)", OPTS) to { m: MatchResult -> m.groupValues[1] + "F" },
            ),
            listOf(word("cột") to "COLUMN", word("dầm") to "BEAM", word("sàn") to "SLAB", word("tường") to "WALL",
                word("cầu thang") to "STAIR", word("móng") to "FOUNDATION", word("mái") to "ROOF"),
            listOf(word("vết nứt|chỗ nứt|nứt") to "CRACK", word("bong tróc|chỗ bong tróc") to "SPALL",
                word("lộ cốt thép") to "REBAR_EXPOSURE", word("vệt muối|efflorescence") to "EFFLORESCENCE",
                word("thấm dột|thấm|rò rỉ") to "LEAK"),
            Regex("khuyết tật", OPTS),
            Regex("vị trí|chỗ|điểm|cái|EA", OPTS),
            Regex(L + "(?:tổng cộng|tổng|toàn bộ|tất cả)" + R, OPTS),
        )

        private val BY_LANGUAGE: Map<String, LocalizedNumberExtractor> = mapOf("en" to EN, "vi" to VI)

        /** 지원 언어(ko 제외) — 이 밖의 번역 언어(ru 등)는 본문 수치 자동 비교를 하지 않는다(AC-NUM-001 이 INFO 로 남김) */
        @JvmStatic
        fun supported(language: String?): Boolean = language != null && BY_LANGUAGE.containsKey(normalize(language))

        @JvmStatic
        fun of(language: String?): LocalizedNumberExtractor? = language?.let { BY_LANGUAGE[normalize(it)] }

        private fun normalize(language: String): String = language.lowercase(Locale.ROOT)

        private fun decimal(s: String): BigDecimal = BigDecimal(s.replace(',', '.'))

        /** 수치 앞쪽에서 가장 가까운(마지막) 낱말, 없으면 뒤쪽 첫 낱말 — ko [NumberExtractor] 와 같은 규칙 */
        private fun nearest(before: String, dict: List<Pair<Regex, String>>, after: String): String? {
            var best = -1
            var bestLen = 0
            var value: String? = null
            for ((r, code) in dict) {
                val hit = r.findAll(before).lastOrNull() ?: continue
                val i = hit.range.first
                if (i > best || (i == best && hit.value.length > bestLen)) {
                    best = i
                    bestLen = hit.value.length
                    value = code
                }
            }
            if (value != null) {
                return value
            }
            var first = Int.MAX_VALUE
            for ((r, code) in dict) {
                val hit = r.find(after) ?: continue
                if (hit.range.first < first) {
                    first = hit.range.first
                    value = code
                }
            }
            return value
        }

        private fun sentenceStart(t: String, pos: Int): Int {
            for (i in pos - 1 downTo 0) {
                val c = t[i]
                if (c == '\n' || c == ';' || (c == '.' && (i + 1 >= t.length || !Character.isDigit(t[i + 1])))) {
                    return i + 1
                }
            }
            return 0
        }

        private fun sentenceEnd(t: String, pos: Int): Int {
            for (i in pos until t.length) {
                val c = t[i]
                if (c == '\n' || c == ';' || (c == '.' && (i + 1 >= t.length || !Character.isDigit(t[i + 1])))) {
                    return i
                }
            }
            return t.length
        }
    }
}
