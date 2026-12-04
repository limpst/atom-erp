package com.atomeng.erp.rpt.i18n

import com.atomeng.erp.rpt.GradeEngineGoldenTest
import com.atomeng.erp.rpt.application.ComposeContent
import com.atomeng.erp.rpt.domain.ReportType
import com.atomeng.erp.rpt.domain.i18n.ReportGlossaries
import java.time.LocalDate
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

/**
 * 2026-12-04 묶음 AD — 번역 언어의 잠금 바인딩 문장(개요)에 결함 수의 구조화 값(경로 · 값 · 본문 위치)을 싣는다.
 * QAR AC-NUM-001 이 문구 틀(언어)과 무관하게 본문 변조와 스냅샷 불일치를 비교하는 입력이다. ko 는 싣지 않는다(본문 해시 불변).
 */
class BoundValuesTest {

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = ["ko", "en", "vi", "ru"])
    @DisplayName("i18n: 개요 boundValues — 번역 언어는 defects.length 값 · 본문 위치를 싣고(위치의 글자 = 값 = 스냅샷 결함 수), ko 는 싣지 않는다")
    fun overviewBoundValues(lang: String) {
        val g = ReportGlossaries.of(lang)
        for (id in GradeEngineGoldenTest.CASES) {
            val c = GradeEngineGoldenTest.resource("cases/$id.json")
            val asOf = LocalDate.parse(c.get("asOf").asText())
            val doc = KoGlossaryParityTest.withMeta(GradeEngineGoldenTest.snapshot(c), "Synthetic Tower", asOf)
            val grade = GradeEngineGoldenTest.ENGINE.compute(doc, GradeEngineGoldenTest.ruleAt(asOf))
            val overview = ComposeContent.build(g, doc, grade, ReportType.RT_PRC, 1, "f".repeat(64),
                KoGlossaryParityTest.drawings(doc))["ch1.overview"]!!.single()
            val data = overview.data!!
            if (lang == "ko") {
                assertThat(data).`as`("ko $id").doesNotContainKey(ComposeContent.BOUND_VALUES)
                continue
            }
            @Suppress("UNCHECKED_CAST")   // ComposeContent 가 넣은 [{path, value, start, end}]
            val values = data[ComposeContent.BOUND_VALUES] as List<Map<String, Any?>>
            val v = values.single()
            assertThat(v["path"]).isEqualTo("defects.length")
            assertThat(v["value"]).isEqualTo(doc.defects.size.toString())
            assertThat(overview.text!!.substring(v["start"] as Int, v["end"] as Int)).`as`("$lang $id ${overview.text}")
                .isEqualTo(doc.defects.size.toString())
        }
    }

    @Test
    @DisplayName("i18n: boundValues 위치 계산 — %% · 앞 인자 길이를 반영하고, 위치 지정 틀(%1\$s)이나 본문 불일치면 싣지 않는다")
    fun spanEdgeCases() {
        val args = arrayOf<Any?>("가나다", 12, 7)
        val t = "%s 100%% · %d개 · 결함 %d건"
        val text = t.format(*args)
        val v = ComposeContent.boundValues(t, args, text, 2, "defects.length").single()
        assertThat(text.substring(v["start"] as Int, v["end"] as Int)).isEqualTo("7")
        assertThat(ComposeContent.boundValues("%1\$s 결함 %2\$d건", args, "가나다 결함 12건", 1, "defects.length")).isEmpty()
        assertThat(ComposeContent.boundValues(t, args, text.replace("7건", "8건"), 2, "defects.length")).isEmpty()
        assertThat(ComposeContent.boundValues(t, args, text, 5, "defects.length")).isEmpty()
    }
}
