package com.atomeng.erp.rpt.i18n

import com.atomeng.erp.rpt.GradeEngineGoldenTest
import com.atomeng.erp.rpt.application.ComposeContent
import com.atomeng.erp.rpt.application.ComposeService
import com.atomeng.erp.rpt.application.SectionService
import com.atomeng.erp.rpt.domain.ReportType
import com.atomeng.erp.rpt.domain.RptJson
import com.atomeng.erp.rpt.domain.grade.GradeResult
import com.atomeng.erp.rpt.domain.grade.QuantityAggregator
import com.atomeng.erp.rpt.domain.i18n.ReportGlossaries
import com.atomeng.erp.rpt.domain.snapshot.SnapshotDocument
import java.time.LocalDate
import java.util.TreeMap
import java.util.UUID
import java.util.stream.Stream
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource

/**
 * 다국어 도입(2026-12-03) 뒤에도 한국어 compose 결과가 예전과 한 글자도 다르지 않은지.
 * [legacy] 는 9d35b05 의 ComposeService.compose 본문 생성 코드를 그대로 옮긴 것이다(고치지 않는다).
 */
class KoGlossaryParityTest {

    @ParameterizedTest(name = "{0} × {1}")
    @MethodSource("cases")
    @DisplayName("i18n: ko 용어집으로 만든 compose 본문 = 예전 코드(골든 12건 × 보고서 유형 9종)")
    fun koComposeEqualsLegacy(id: String, type: ReportType) {
        val c = GradeEngineGoldenTest.resource("cases/$id.json")
        val asOf = LocalDate.parse(c.get("asOf").asText())
        val doc = withMeta(GradeEngineGoldenTest.snapshot(c), "합성 시설물 $id", asOf)
        val grade = GradeEngineGoldenTest.ENGINE.compute(doc, GradeEngineGoldenTest.ruleAt(asOf))
        val drawings = drawings(doc)
        val sha = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
        val now = ComposeContent.build(ReportGlossaries.of("ko"), doc, grade, type, 3, sha, drawings)
        assertThat(now).isEqualTo(legacy(doc, grade, type, 3, sha, drawings))
        assertThat(now.keys).containsExactlyElementsOf(ComposeService.SECTIONS.map { it[0] })
    }

    @Test
    @DisplayName("i18n: ko 섹션 제목 · 보고서 유형 이름 · 미확정 · 망도 캡션 = 예전 문자열")
    fun koTermsEqualLegacy() {
        val ko = ReportGlossaries.of("ko")
        assertThat(ComposeContent.sections(ko).map { it.toList() }).isEqualTo(ComposeService.SECTIONS.map { it.toList() })
        for (t in ReportType.values()) {
            assertThat(ko.reportType(t.name)).`as`(t.name).isEqualTo(t.displayName())
        }
        assertThat(ko.text("undecided")).isEqualTo("미확정")
        assertThat(ComposeContent.caption(ko, ComposeContent.Drawing("B01", "1F", 3, null)))
            .isEqualTo("%s %s 외관조사망도 — 결함 %d건".format("B01", "1F", 3))
        assertThat(ko.localizeCodes).isFalse()
        assertThat(ko.memberType("COLUMN")).isEqualTo("COLUMN")
        assertThat(ko.defectType("CRACK")).isEqualTo("CRACK")
    }

    companion object {
        @JvmStatic
        fun cases(): Stream<Array<Any>> = GradeEngineGoldenTest.CASES.stream()
            .flatMap { id -> ReportType.values().map { t -> arrayOf<Any>(id, t) }.stream() }

        fun withMeta(d: SnapshotDocument, name: String, asOf: LocalDate): SnapshotDocument =
            SnapshotDocument(d.schemaVersion, SnapshotDocument.Meta(UUID.fromString("0192e000-0000-7000-8000-0000000000aa"),
                "RT_PRC", name, "BLD_RC", asOf), d.buildings, d.memberGroups, d.defects)

        internal fun drawings(doc: SnapshotDocument): List<ComposeContent.Drawing> {
            val byFloor = TreeMap<String, Int>()
            doc.defects.forEach { d -> byFloor.merge(d.buildingCode + "\u0000" + d.floorCode, 1, Int::plus) }
            return byFloor.entries.map { e ->
                val k = e.key.split("\u0000")
                ComposeContent.Drawing(k[0], k[1], e.value, "rev/drawings/" + k[0] + "-" + k[1] + ".png")
            }
        }

        /** 9d35b05 ComposeService.compose 의 "섹션 · 블록" 부분 — 글자 그대로 옮김(snapshot 값만 인자로) */
        internal fun legacy(doc: SnapshotDocument, grade: GradeResult, type: ReportType, snapshotVer: Int, sha: String,
                   drawingRefs: List<ComposeContent.Drawing>): LinkedHashMap<String, List<SectionService.NewBlock>> {
            val drawings = drawingRefs.map { d ->
                java.util.Map.of("buildingCode", d.buildingCode, "floorCode", d.floorCode, "key", d.key!!,
                    "caption", "%s %s 외관조사망도 — 결함 %d건".format(d.buildingCode, d.floorCode, d.defects))
            }
            val content = LinkedHashMap<String, List<SectionService.NewBlock>>()
            val floors = HashSet<String>()
            doc.memberGroups.forEach { g -> floors.add(g.buildingCode + "/" + g.floorCode) }
            val meta = doc.meta!!
            content["ch1.overview"] = java.util.List.of(SectionService.NewBlock.locked("PARAGRAPH",
                "%s %s — 점검일 %s, 조사 동 %d개 · 층 %d개 · 부재 그룹 %d개 · 결함 %d건(스냅샷 v%d, SHA-256 %s…)."
                    .format(meta.facilityName, type.displayName(), meta.inspectionDate,
                        doc.buildings.size, floors.size, doc.memberGroups.size, doc.defects.size,
                        snapshotVer, sha.substring(0, 12)),
                java.util.Map.of("bound", java.util.List.of("meta.facilityName", "meta.inspectionDate", "defects.length"))))
            val qrows = ArrayList<List<String?>>()
            for (r in QuantityAggregator.aggregate(doc)) {
                qrows.add(java.util.List.of(r.buildingCode, r.floorCode, r.memberType, r.defectType,
                    r.count.toString(), r.lengthM.toPlainString(), r.areaM2.toPlainString()))
            }
            content["ch4.quantities"] = java.util.List.of(SectionService.NewBlock.table(
                java.util.List.of("동", "층", "부재", "결함", "개소", "길이(m)", "면적(m²)"), qrows))
            val drawingBlocks = ArrayList<SectionService.NewBlock>()
            for (d in drawings) {
                drawingBlocks.add(SectionService.NewBlock.image(d["caption"], d["key"]))
            }
            if (drawingBlocks.isEmpty()) {
                drawingBlocks.add(SectionService.NewBlock.locked("PARAGRAPH", "기록된 결함이 없어 외관조사망도를 생략합니다.", null))
            }
            content["ch5.drawings"] = drawingBlocks
            val grows = ArrayList<List<String?>>()
            for (m in grade.memberRatings) {
                val ev = StringBuilder()
                for (e in m.evidence) {
                    if (e.defectIds.isNotEmpty()) {
                        ev.append(if (ev.isEmpty()) "" else "; ").append(e.indicator).append(' ')
                            .append(RptJson.plain(e.value).toPlainString()).append(if (e.unit == "mm") "mm" else "")
                            .append("→").append(e.rating)
                    }
                }
                grows.add(java.util.List.of(m.buildingCode, m.floorCode, m.memberType, m.memberCount.toString(),
                    m.rating, RptJson.plain(m.score!!).toPlainString(), m.weight.toPlainString(),
                    if (ev.isEmpty()) "결함 없음" else ev.toString()))
            }
            val summary = "가중 점수 %s → 산정 등급 %s (rule %s)%s".format(grade.facilityScore.toPlainString(),
                grade.computedGrade, grade.ruleVersions.values.distinct().joinToString(", "),
                if (grade.appliedFloorRules.isEmpty()) "" else " · 하한 규칙 " + grade.appliedFloorRules.joinToString(", "))
            content["ch6.condition"] = java.util.List.of(
                SectionService.NewBlock.table(java.util.List.of("동", "층", "부재", "부재 수", "등급", "점수", "가중치", "판정 근거"), grows),
                SectionService.NewBlock.locked("PARAGRAPH", summary, java.util.Map.of("bound", java.util.List.of("grade.facilityScore",
                    "grade.computedGrade"))))
            content["ch7.opinion"] = java.util.List.of(SectionService.NewBlock.editable("PARAGRAPH",
                "결함 %d건을 조사하였으며 상태평가 결과는 위 표와 같다. 보수·보강 우선순위와 종합 의견은 책임기술자가 작성한다."
                    .format(doc.defects.size)))
            return content
        }
    }
}
