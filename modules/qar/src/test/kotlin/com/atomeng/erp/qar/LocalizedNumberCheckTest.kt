package com.atomeng.erp.qar

import com.atomeng.erp.qar.domain.Severity
import com.atomeng.erp.qar.domain.autocheck.AutoCheckEngine.Result
import com.atomeng.erp.qar.domain.autocheck.NumberExtractor
import com.atomeng.erp.qar.domain.autocheck.ReviewContext.ExternalEvidence
import com.atomeng.erp.rpt.api.RptRevisionQuery
import com.atomeng.erp.rpt.api.RptRevisionQuery.BoundValue
import com.atomeng.erp.rpt.api.RptRevisionQuery.Defect
import com.atomeng.erp.rpt.api.RptRevisionQuery.RevisionContent
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import java.math.BigDecimal
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

/**
 * 2026-12-04 묶음 AD — AC-NUM-001 다국어(en · vi). 예전에는 본문 수치 · 바인딩 문장 해석이 한국어 정규식("결함 N건")뿐이라
 * en · vi 보고서는 검사 없이 통과했다.
 * - 잠금 바인딩 문장: rpt 가 실은 구조화 값(Block.boundValues — 경로 · 값 · 본문 위치)으로 비교(언어 무관, 묶음 W rowCodes 와 같은 방식)
 * - 사람이 쓰는 서술: 언어별 낱말(rpt 용어집 memberTypes · defectTypes · 문구 틀)로 수치를 뽑아 물량표 · 스냅샷과 비교
 * - 그 밖의 언어(ru): 자동 비교 불가를 INFO 로 남긴다(조용히 통과하지 않음)
 * 합성 컨텍스트만 쓴다.
 */
internal class LocalizedNumberCheckTest {

    @Test
    @DisplayName("en: 문구 틀 그대로의 본문(개요 바인딩 · 종합 의견 총수 · 위치별 개소 · 길이 · 폭)은 AC-NUM-001 BLOCKING · WARNING 0")
    fun englishClean() {
        val c = english(EN_CLEAN, Fixtures.defects())
        val rs = AutoCheckRulesTest.run(c, ExternalEvidence.NONE).filter { it.ruleId.startsWith("AC-NUM") }
        assertThat(rs.filter { it.severity != Severity.INFO }).`as`(rs.toString()).isEmpty()
        // 자동 비교가 실제로 돌았다 — 서술 수치 4개(총수 · 개소 · 폭 · 길이)가 모두 근거와 맞아 INFO 도 없다
        assertThat(NumberExtractor.extract(EN_CLEAN, "en")!!.map { it.raw })
            .containsExactly("4 defect(s)", "2 cracks", "0.25 mm", "2.4 m")
        assertThat(rs).isEmpty()
    }

    @Test
    @DisplayName("en: 서술 수치 불일치(총수 5 · 1F 기둥 균열 3) → AC-NUM-001 BLOCKING 2건, 앵커 = 그 글자 · 원천 = 스냅샷 · 물량표 셀(코드 키)")
    fun englishNarrativeMismatch() {
        val text = "5 defect(s) were surveyed; 3 cracks on 1F columns were confirmed."
        val rs = of(AutoCheckRulesTest.run(english(text, Fixtures.defects()), ExternalEvidence.NONE))
        assertThat(rs.map { it.finding.reportAnchor!!["quote"] }).containsExactlyInAnyOrder("5 defect(s)", "3 cracks")
        assertThat(rs.map { it.finding.expected }).containsExactlyInAnyOrder("4건", "2개소")
        assertThat(rs.mapNotNull { it.finding.sourceRef?.get("key") }).containsExactly("B01/1F/COLUMN/CRACK")
    }

    @Test
    @DisplayName("en: 잠금 개요 바인딩 — 본문 숫자만 바뀜(구조화 값 4 · 본문 5) · 스냅샷이 5건(구조화 값 4) 둘 다 BLOCKING")
    fun englishBoundTampering() {
        val tampered = english(EN_CLEAN, Fixtures.defects()) { it.replace("4 defect(s)", "5 defect(s)") }
        assertThat(of(AutoCheckRulesTest.run(tampered, ExternalEvidence.NONE)).map { it.finding.message })
            .singleElement().asString().contains("구조화 값과 다릅니다")
        val five = ArrayList<Defect>(Fixtures.defects())
        five.add(Defect("D-0005", "B01", "1F", "COLUMN", "1F-COL-03", "CRACK", BigDecimal("0.25"),
            BigDecimal("1.20"), null, null, null, null, null))
        val base = english(EN_CLEAN, Fixtures.defects())
        val moreInSnapshot = RevisionContent(base.revision, base.facilityName, base.sections, base.grade,
            base.memberGroups, five, base.drawings, "en")
        assertThat(of(AutoCheckRulesTest.run(moreInSnapshot, ExternalEvidence.NONE))
            .filter { it.finding.message.contains("바인딩 값이 스냅샷과") }.map { it.finding.actual })
            .containsExactly("4")
    }

    @Test
    @DisplayName("vi: 소수점 쉼표 · 베트남어 부재/결함 낱말 — 맞으면 0, \"3 vết nứt\"(물량표 2)이면 BLOCKING 1")
    fun vietnamese() {
        val clean = "Đã khảo sát 4 khuyết tật; cột tầng 1 có 2 vết nứt, rộng 0,25 mm, tổng chiều dài 2,4 m."
        val c = localized("vi", VI_OVERVIEW, clean, Fixtures.defects())
        assertThat(AutoCheckRulesTest.run(c, ExternalEvidence.NONE).filter { it.ruleId == "AC-NUM-001" }).isEmpty()
        assertThat(NumberExtractor.extract(clean, "vi")!!.map { it.unit.name + ":" + it.floor + "/" + it.member + "/" +
            it.defectType + "/" + it.total })
            .containsExactly("COUNT:null/null/null/true", "COUNT:1F/COLUMN/CRACK/false", "MM:1F/COLUMN/CRACK/false",
                "M:1F/COLUMN/CRACK/true")
        val wrong = localized("vi", VI_OVERVIEW, clean.replace("2 vết nứt", "3 vết nứt"), Fixtures.defects())
        assertThat(of(AutoCheckRulesTest.run(wrong, ExternalEvidence.NONE)).map { it.finding.actual })
            .containsExactly("3 vết nứt")
    }

    @Test
    @DisplayName("ru(언어별 낱말 없음): 서술 수치 · 구조화 값 없는 바인딩은 INFO \"수동 확인\" — 조용히 통과하지 않는다")
    fun unsupportedLanguageIsInfo() {
        val c = RevisionContent(Fixtures.info(), "Synthetic Tower", Fixtures.content("Обследовано 9 дефектов.").sections,
            Fixtures.grade("C", "C", null, listOf()), Fixtures.content(AutoCheckRulesTest.CLEAN).memberGroups,
            Fixtures.defects(), listOf(), "ru")
        val rs = AutoCheckRulesTest.run(c, ExternalEvidence.NONE).filter { it.ruleId == "AC-NUM-001" }
        assertThat(rs.map { it.severity }).containsOnly(Severity.INFO)
        assertThat(rs.map { it.finding.message }).anyMatch { it.contains("지원하지 않는 언어") }
            .anyMatch { it.contains("구조화 값이 없어") }
    }

    @ParameterizedTest(name = "언어 [{0}]")
    @ValueSource(strings = ["", "ko"])
    @DisplayName("ko · 언어 없음: 결과가 예전과 같다(한국어 추출기 그대로) — TC-QAR-003 본문으로 비교")
    fun koreanUnchanged(lang: String) {
        val text = "점검 결과 1F 기둥 균열이 3개소 확인되었다. 결함 총 4건. 균열 길이 3.0m 와 폭 0.40mm 가 1F 기둥에서 관찰되었다."
        val base = Fixtures.content(text)
        val withLang = RevisionContent(base.revision, base.facilityName, base.sections, base.grade, base.memberGroups,
            base.defects, base.drawings, lang.ifEmpty { null })
        val key = { r: Result -> r.ruleId + r.severity + r.finding.reportAnchor + r.finding.expected + r.finding.message }
        assertThat(AutoCheckRulesTest.run(withLang, ExternalEvidence.NONE).map(key))
            .isEqualTo(AutoCheckRulesTest.run(base, ExternalEvidence.NONE).map(key))
        assertThat(NumberExtractor.extract(text, lang.ifEmpty { null })).isEqualTo(NumberExtractor.extract(text))
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = ["en", "vi"])
    @DisplayName("용어집 정합: rpt 용어집의 부재 · 결함 용어와 종합 의견 문구 틀을 언어별 추출기가 모두 읽는다")
    fun glossaryTermsRecognized(lang: String) {
        val g: JsonNode = javaClass.getResourceAsStream("/rpt/i18n/glossary/$lang.json")!!.use { ObjectMapper().readTree(it) }
        val unit = if (lang == "en") "locations" else "vị trí"
        g.get("memberTypes").properties().forEach { (code, term) ->
            val m = NumberExtractor.extract("1F ${term.asText()}: 2 $unit.", lang)!!.single()
            assertThat(m.member).`as`("$lang member $code '${term.asText()}'").isEqualTo(code)
        }
        g.get("defectTypes").properties().forEach { (code, term) ->
            val m = NumberExtractor.extract("1F ${term.asText()}: 2 $unit.", lang)!!.single()
            assertThat(m.defectType).`as`("$lang defect $code '${term.asText()}'").isEqualTo(code)
        }
        // 종합 의견 문구 틀(text.opinion)의 %d = 결함 총수
        val opinion = g.get("text").get("opinion").asText().format(7)
        val total = NumberExtractor.extract(opinion, lang)!!.single()
        assertThat(total.total).`as`(opinion).isTrue()
        assertThat(total.v1).isEqualByComparingTo("7")
        assertThat(total.defectType).isNull()
    }

    companion object {
        /** en 용어집 overview 문구 틀(rpt en.json text.overview)로 만든 개요 — 결함 수 4 */
        const val EN_OVERVIEW = "Synthetic Tower Detailed Safety Inspection — inspected on 2026-09-30; 1 building(s), " +
            "2 floor(s), 2 member group(s), 4 defect(s) (snapshot v1, SHA-256 abc…)."
        const val VI_OVERVIEW = "Synthetic Tower Kiểm tra an toàn chi tiết — ngày kiểm tra 2026-09-30; 1 tòa nhà, 2 tầng, " +
            "2 nhóm cấu kiện, 4 khuyết tật (snapshot v1, SHA-256 abc…)."
        const val EN_CLEAN = "4 defect(s) were surveyed; 2 cracks on 1F columns (width 0.25 mm, total length 2.4 m)."

        fun english(opinion: String, defects: List<Defect>, overviewEdit: (String) -> String = { it }): RevisionContent =
            localized("en", EN_OVERVIEW, opinion, defects, overviewEdit)

        /**
         * 번역 리비전 모양: 개요 = 문구 틀 문장 + boundValues(defects.length 4 의 위치), 물량표 = 번역 라벨 + rowCodes,
         * 종합 의견 = [opinion]. [overviewEdit] 는 구조화 값을 그대로 두고 본문만 바꾼다(변조 흉내).
         */
        fun localized(lang: String, overview: String, opinion: String, defects: List<Defect>,
                      overviewEdit: (String) -> String = { it }): RevisionContent {
            val marker = if (lang == "en") "4 defect(s)" else "4 khuyết tật"
            val start = overview.indexOf(marker)
            val bound = BoundValue("defects.length", "4", start, start + 1)
            val labels = if (lang == "en") listOf("Column", "Crack") else listOf("Cột", "Vết nứt")
            val rows = listOf(listOf("B01", "1F", labels[0], labels[1], "2", "2.40", "0.00"),
                listOf("B01", "2F", labels[0], labels[1], "2", "2.40", "0.00"))
            val codes = listOf(listOf<String?>("B01", "1F", "COLUMN", "CRACK"), listOf<String?>("B01", "2F", "COLUMN", "CRACK"))
            val c = AutoCheckRulesTest.withQuantityCodes(
                Fixtures.content(opinion, defects, rows, Fixtures.grade("C", "C", null, listOf())), codes)
            val sections = c.sections.map { s ->
                if (s.sectionKey != "ch1.overview") s else RptRevisionQuery.Section(s.sectionKey, s.title, s.orderNo,
                    s.source, s.blocks.map { b -> b.copy(text = overviewEdit(overview), boundValues = listOf(bound)) })
            }
            return RevisionContent(c.revision, c.facilityName, sections, c.grade, c.memberGroups, c.defects, c.drawings,
                lang)
        }

        fun of(rs: List<Result>): List<Result> = AutoCheckRulesTest.of(rs, "AC-NUM-001", Severity.BLOCKING)
    }
}
