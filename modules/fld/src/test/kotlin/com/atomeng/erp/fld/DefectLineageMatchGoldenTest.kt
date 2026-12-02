package com.atomeng.erp.fld

import com.atomeng.erp.fld.domain.lineage.DefectLineage
import com.atomeng.erp.fld.domain.lineage.LineageAssignment
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Random
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/**
 * TC-FLD-010 — 결함 계보 회차 사이 1:1 최적 매칭(Hungarian) 골든 패리티.
 * 기대 짝은 tools/fld_golden_gen.py 가 같은 규칙을 Python 으로 따로 계산한 합성 사례다(완전 탐색 + scipy 교차 확인,
 * 최적 짝이 하나뿐인 사례만). 실제 결함 · 실제 보고서 아님.
 */
class DefectLineageMatchGoldenTest {

    private fun golden(): JsonNode = ObjectMapper().readTree(
        javaClass.getResourceAsStream("/golden/lineage/match_golden.json") ?: error("golden 파일 없음"))

    private fun text(n: JsonNode, k: String): String? = n.get(k)?.takeIf { !it.isNull }?.asText()

    private fun point(n: JsonNode): DefectLineage.Point = DefectLineage.Point(
        UUID.fromString(n.get("id").asText()), UUID.fromString(n.get("round").asText()), LocalDate.parse(n.get("on").asText()),
        n.get("type").asText(), text(n, "node")?.let { UUID.fromString(it) }, text(n, "floor"), text(n, "member"),
        n.get("u")?.takeIf { !it.isNull }?.asDouble(), n.get("v")?.takeIf { !it.isNull }?.asDouble(),
        text(n, "w")?.let { BigDecimal(it) }, text(n, "l")?.let { BigDecimal(it) },
    )

    @Test
    @DisplayName("TC-FLD-010 골든: 회차 사이 짝 · 점수 · 근거 · 추천 승계 상태 · 남는 결함이 Python 정답 7건과 같다(입력 순서를 뒤집어도 같다)")
    fun goldenParity() {
        val cases = golden().get("cases")
        assertThat(cases.size()).isGreaterThanOrEqualTo(7)
        for (c in cases) {
            val id = c.get("id").asText()
            val prev = c.get("prev").map { point(it) }
            val next = c.get("next").map { point(it) }
            val min = BigDecimal(c.get("minScore").asText())
            val e = c.get("expected")
            for (m in listOf(DefectLineage.matchRounds(prev, next, min), DefectLineage.matchRounds(prev.reversed(), next.reversed(), min))) {
                assertThat(m.pairs).`as`("$id 짝 수").hasSize(e.get("pairs").size())
                for ((k, p) in e.get("pairs").withIndex()) {
                    val got = m.pairs[k]
                    assertThat(got.nextDefectId.toString()).`as`("$id 짝 $k next").isEqualTo(p.get("nextDefectId").asText())
                    assertThat(got.prevDefectId.toString()).`as`("$id 짝 $k prev").isEqualTo(p.get("prevDefectId").asText())
                    assertThat(got.candidate.score).`as`("$id 짝 $k score").isEqualByComparingTo(p.get("score").asText())
                    assertThat(got.candidate.level).`as`("$id 짝 $k level").isEqualTo(p.get("level").asText())
                    assertThat(got.candidate.location).`as`("$id 짝 $k location").isEqualByComparingTo(p.get("location").asText())
                    assertThat(got.candidate.geometry).`as`("$id 짝 $k geometry").isEqualByComparingTo(p.get("geometry").asText())
                    assertThat(got.candidate.size).`as`("$id 짝 $k size").isEqualByComparingTo(p.get("size").asText())
                    assertThat(got.candidate.suggestedSuccession).`as`("$id 짝 $k succession")
                        .isEqualTo(p.get("suggestedSuccession").asText())
                }
                assertThat(m.unmatchedNext.map { it.toString() }).`as`("$id 남는 다음 결함")
                    .containsExactlyElementsOf(e.get("unmatchedNext").map { it.asText() })
                assertThat(m.unmatchedPrev.map { it.toString() }).`as`("$id 남는 이전 결함")
                    .containsExactlyElementsOf(e.get("unmatchedPrev").map { it.asText() })
                assertThat(m.totalScore).`as`("$id 총점").isEqualByComparingTo(e.get("totalScore").asText())
            }
        }
    }

    @Test
    @DisplayName("TC-FLD-010: 탐욕적 짝보다 총점이 높은 사례(G-01 · G-05)가 골든에 들어 있다 — 최적 매칭이 실제로 다른 답을 낸다")
    fun goldenHasGreedyCounterExamples() {
        val better = golden().get("cases").filter {
            BigDecimal(it.at("/expected/totalScore").asText()) > BigDecimal(it.at("/expected/greedyTotalScore").asText())
        }.map { it.get("id").asText() }
        assertThat(better).contains("G-01", "G-05")
    }

    @Test
    @DisplayName("Hungarian 정수 배정: 무작위 0~6 × 0~6 행렬 500개에서 완전 탐색 최대 합과 같고, 짝은 1:1 이다")
    fun assignmentMatchesBruteForce() {
        val rnd = Random(20261203L)
        repeat(500) {
            val n = rnd.nextInt(7)
            val m = rnd.nextInt(7)
            val w = Array(n) { LongArray(m) { if (rnd.nextInt(3) == 0) 0L else 550L + rnd.nextInt(451) } }
            val a = LineageAssignment.maximize(w)
            assertThat(a).hasSize(n)
            val cols = a.filter { it >= 0 }
            assertThat(cols).doesNotHaveDuplicates()
            val got = a.withIndex().sumOf { (i, j) -> if (j >= 0) w[i][j] else 0L }
            assertThat(got).isEqualTo(best(w, 0, BooleanArray(m)))
        }
    }

    private fun best(w: Array<LongArray>, i: Int, used: BooleanArray): Long {
        if (i == w.size) {
            return 0L
        }
        var b = best(w, i + 1, used)
        for (j in used.indices) {
            if (!used[j] && w[i][j] > 0) {
                used[j] = true
                b = maxOf(b, w[i][j] + best(w, i + 1, used))
                used[j] = false
            }
        }
        return b
    }
}
