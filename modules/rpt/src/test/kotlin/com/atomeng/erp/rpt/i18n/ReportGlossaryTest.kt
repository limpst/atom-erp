package com.atomeng.erp.rpt.i18n

import com.atomeng.erp.rpt.GradeEngineGoldenTest
import com.atomeng.erp.rpt.application.ComposeContent
import com.atomeng.erp.rpt.domain.ReportType
import com.atomeng.erp.rpt.domain.hwpx.HwpxBinder
import com.atomeng.erp.rpt.domain.hwpx.HwpxPackage
import com.atomeng.erp.rpt.domain.hwpx.HwpxValidator
import com.atomeng.erp.rpt.domain.hwpx.RenderModel
import com.atomeng.erp.rpt.domain.i18n.ReportGlossaries
import java.time.LocalDate
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

/** 다국어 용어집 · 언어별 템플릿 (Notion 설계 아이디어 H, 2026-12-03) — 합성 데이터만 */
class ReportGlossaryTest {

    @Test
    @DisplayName("i18n: 모든 언어 용어집은 ko 와 키가 같고, 문구의 %s · %d 순서도 ko 와 같다")
    fun keysAndFormatSpecifiersMatchKo() {
        val ko = ReportGlossaries.reference()
        for (g in ReportGlossaries.all()) {
            assertThat(g.leafPaths()).`as`(g.language).containsExactlyInAnyOrderElementsOf(ko.leafPaths())
            for (p in ko.leafPaths().filter { it.startsWith("text.") }) {
                val key = p.removePrefix("text.")
                assertThat(SPEC.findAll(g.text(key)).map { it.value }.toList()).`as`("${g.language} $p")
                    .isEqualTo(SPEC.findAll(ko.text(key)).map { it.value }.toList())
            }
            for (kind in listOf("quantities", "condition")) {
                assertThat(g.columns(kind)).`as`("${g.language} $kind").hasSameSizeAs(ko.columns(kind))
            }
        }
    }

    @Test
    @DisplayName("i18n: 검수 상태 — ko SOURCE · en/vi NEEDS_REVIEW(빈 키 0) · ru SKELETON(모든 키가 en 으로 대체)")
    fun reviewStatusAndFallback() {
        val ko = ReportGlossaries.reference()
        assertThat(ReportGlossaries.of("ko").reviewStatus).isEqualTo("SOURCE")
        for (l in listOf("en", "vi")) {
            val g = ReportGlossaries.of(l)
            assertThat(g.reviewStatus).isEqualTo("NEEDS_REVIEW")
            assertThat(g.missingKeys(ko)).`as`(l).isEmpty()
        }
        val ru = ReportGlossaries.of("ru")
        assertThat(ru.reviewStatus).isEqualTo("SKELETON")
        assertThat(ru.fallbackLanguage).isEqualTo("en")
        assertThat(ru.missingKeys(ko)).hasSize(ko.leafPaths().size)
        assertThat(ru.section("ch1.overview")).isEqualTo("1. Overview")
        assertThat(ru.columns("quantities")).isEqualTo(ReportGlossaries.of("en").columns("quantities"))
        assertThatThrownBy { ReportGlossaries.of("fr") }.isInstanceOf(IllegalArgumentException::class.java)
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = ["en", "vi", "ru"])
    @DisplayName("i18n: 다른 언어 compose 본문에는 한글이 없고, 부재 · 결함 코드는 그 언어 용어로 바뀐다")
    fun foreignComposeHasNoHangul(lang: String) {
        val g = ReportGlossaries.of(lang)
        for (id in GradeEngineGoldenTest.CASES) {
            val c = GradeEngineGoldenTest.resource("cases/$id.json")
            val asOf = LocalDate.parse(c.get("asOf").asText())
            val doc = KoGlossaryParityTest.withMeta(GradeEngineGoldenTest.snapshot(c), "Synthetic Tower", asOf)
            val grade = GradeEngineGoldenTest.ENGINE.compute(doc, GradeEngineGoldenTest.ruleAt(asOf))
            val content = ComposeContent.build(g, doc, grade, ReportType.RT_PRC, 1, "f".repeat(64),
                KoGlossaryParityTest.drawings(doc))
            val all = content.values.flatten().joinToString("\n") { b -> b.text + " " + b.data }
            assertThat(HANGUL.containsMatchIn(all)).`as`("$lang $id: $all").isFalse()
            assertThat(all).doesNotContain("COLUMN").doesNotContain("CRACK")
        }
        assertThat(g.memberType("COLUMN")).isNotEqualTo("COLUMN")
        assertThat(g.grade("A")).isNotEqualTo("A")
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = ["en", "vi", "ru"])
    @DisplayName("i18n: 언어별 템플릿 바인딩 → 유효한 HWPX · placeholder 0 · 고정 문구에 한글 없음 · opf:language")
    fun localizedTemplateBinds(lang: String) {
        val g = ReportGlossaries.of(lang)
        val base = KoBaselineHashTest.model()
        val values = HashMap(base.values)
        values["report.title"] = "Synthetic Tower report"
        values["report.typeName"] = g.reportType("RT_PRC")
        values["facility.name"] = "Synthetic Tower"
        values["grade.final"] = g.text("undecided")
        values["grade.computedName"] = g.grade("C")
        values["i18n.notice"] = g.notice()
        val model = RenderModel(values, base.repeats, listOf(RenderModel.Section("ch1.overview", g.section("ch1.overview"),
            listOf(RenderModel.Block(null, "PARAGRAPH", "Body.", listOf(), listOf(), null)))), mapOf())
        val pkg = HwpxBinder.bind(HwpxPackage.fromClasspath(KoBaselineHashTest.KO_TEMPLATE + "-" + lang), model)
        val r = HwpxValidator.validate(pkg.toZip())
        assertThat(r.errors).isEmpty()
        val sec = pkg.text(HwpxPackage.SECTION0)!!
        assertThat(sec).doesNotContain("{{")
        assertThat(HANGUL.containsMatchIn(sec)).`as`(sec).isFalse()
        assertThat(sec).contains(g.notice())
        assertThat(pkg.text(HwpxPackage.CONTENT_HPF)).contains("<opf:language>$lang</opf:language>")
    }

    companion object {
        val SPEC = Regex("%[sd]")
        val HANGUL = Regex("[\\uAC00-\\uD7A3\\u3131-\\u318E]")
    }
}
