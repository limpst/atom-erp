package com.atomeng.erp.qar

import com.atomeng.erp.qar.domain.Severity
import com.atomeng.erp.qar.domain.autocheck.AutoCheckEngine
import com.atomeng.erp.qar.domain.autocheck.AutoCheckEngine.Result
import com.atomeng.erp.qar.domain.autocheck.AutoCheckEngine.RuleDef
import com.atomeng.erp.qar.domain.autocheck.AutoCheckRule
import com.atomeng.erp.qar.domain.autocheck.Finding
import com.atomeng.erp.qar.domain.autocheck.ReviewContext
import com.atomeng.erp.qar.domain.autocheck.ReviewContext.ExternalEvidence
import com.atomeng.erp.qar.domain.autocheck.ReviewContext.Photo
import com.atomeng.erp.qar.domain.autocheck.ReviewContext.Qualification
import com.atomeng.erp.qar.domain.autocheck.RuleParams
import com.atomeng.erp.qar.domain.autocheck.rules.AutoCheckRules
import com.atomeng.erp.rpt.api.RptRevisionQuery
import com.atomeng.erp.rpt.api.RptRevisionQuery.Defect
import com.atomeng.erp.rpt.api.RptRevisionQuery.RevisionContent
import com.fasterxml.jackson.databind.ObjectMapper
import java.math.BigDecimal
import java.time.Duration
import java.time.LocalDate
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.ThrowingConsumer
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/** AUTO-CHECK 규칙 15종 단위 테스트(정상 · 위반 · 원천 미연동) — 합성 컨텍스트만 */
internal class AutoCheckRulesTest {

    @Test
    @DisplayName("규칙 15종 등록(AC-HRQ-002 제외) · 정상 보고서는 BLOCKING · WARNING 0, 원천 미연동 규칙은 INFO")
    fun cleanReport() {
        assertThat(AutoCheckRules.all()).hasSize(15)
        assertThat(AutoCheckRules.all().map { it.id() }).doesNotContain("AC-HRQ-002")
        val rs = run(Fixtures.content(CLEAN), ExternalEvidence.NONE)
        assertThat(rs.filter { r -> r.severity != Severity.INFO }).isEmpty()
        assertThat(rs.filter { r -> r.finding.message.contains("미연동") }.map { it.ruleId })
            .containsExactlyInAnyOrder("AC-GRD-003", "AC-PHO-001", "AC-PHO-002", "AC-HRQ-001", "AC-SEC-002")
    }

    @Test
    @DisplayName("TC-QAR-003: 본문 \"1F 기둥 균열이 3개소\" vs 물량표 2개소 → AC-NUM-001 BLOCKING, 앵커(blockId · start/end · quote) · 원천(물량표 셀)")
    fun tcQar003() {
        val text = "점검 결과 1F 기둥 균열이 3개소 확인되었다."
        val rs = of(run(Fixtures.content(text), ExternalEvidence.NONE), "AC-NUM-001", Severity.BLOCKING)
        assertThat(rs).hasSize(1)
        val f: Finding = rs[0].finding
        assertThat(f.reportAnchor).containsEntry("type", "TEXT_RANGE").containsEntry("blockId", Fixtures.OPINION_BLOCK)
            .containsEntry("quote", "3개소")
        val start = f.reportAnchor!!["start"] as Int
        assertThat(text.substring(start, f.reportAnchor["end"] as Int)).isEqualTo("3개소")
        assertThat(f.sourceRef).containsEntry("kind", "quantityTable").containsEntry("key", "B01/1F/COLUMN/CRACK")
            .containsEntry("field", "count").containsEntry("row", 0)
        assertThat(f.expected).isEqualTo("2개소")
        // 문맥 없는 수치는 INFO(오탐 피로 방지), 길이 · 폭 불일치는 BLOCKING
        val all = run(Fixtures.content("균열 길이 3.0m 와 폭 0.40mm 가 1F 기둥에서 관찰되었다. 기타 7개소."),
            ExternalEvidence.NONE)
        assertThat(of(all, "AC-NUM-001", Severity.BLOCKING).map { r -> r.finding.actual })
            .containsExactlyInAnyOrder("3.0m", "0.40mm")
        assertThat(of(all, "AC-NUM-001", Severity.INFO).map { r -> r.finding.message })
            .anyMatch { m -> m.contains("7개소") }
    }

    @Test
    @DisplayName("AC-NUM-001 바인딩 문장 변조 · AC-NUM-002 물량표 재계산 불일치 · 누락 행")
    fun numberTables() {
        val defects = Fixtures.defects()
        val rows = listOf(listOf("B01", "1F", "COLUMN", "CRACK", "3", "2.40", "0.00"))
        val rs = run(Fixtures.content(CLEAN, defects, rows, Fixtures.grade("C", "C", null, listOf())),
            ExternalEvidence.NONE)
        assertThat(of(rs, "AC-NUM-002", Severity.BLOCKING).map { r -> r.finding.message })
            .anyMatch { m -> m.contains("count") }.anyMatch { m -> m.contains("빠졌") }
        // 바인딩: 개요 "결함 4건" 인데 스냅샷 5건
        val five = ArrayList<Defect>(defects)
        five.add(Defect("D-0005", "B01", "1F", "COLUMN", "1F-COL-03", "CRACK", BigDecimal("0.25"),
            BigDecimal("1.20"), null, null, null, null, null))
        val c = Fixtures.content(CLEAN, defects, Fixtures.quantityRows(), Fixtures.grade("C", "C", null, listOf()))
        val tampered = RevisionContent(c.revision, c.facilityName, c.sections, c.grade,
            c.memberGroups, five, c.drawings)
        assertThat(of(run(tampered, ExternalEvidence.NONE), "AC-NUM-001", Severity.BLOCKING).map { r -> r.finding.message })
            .anyMatch { m -> m.contains("바인딩") }
    }

    @Test
    @DisplayName("다국어(en) 물량표: 칸은 번역 라벨(Column/Crack), 코드는 rowCodes → AC-NUM-001 · 002 는 코드로 비교(BLOCKING 0)")
    fun localizedQuantityTableComparesCodes() {
        val labels = listOf(listOf("B01", "1F", "Column", "Crack", "2", "2.40", "0.00"),
            listOf("B01", "2F", "Column", "Crack", "2", "2.40", "0.00"))
        val codes = listOf(listOf<String?>("B01", "1F", "COLUMN", "CRACK"), listOf<String?>("B01", "2F", "COLUMN", "CRACK"))
        val base = Fixtures.content(CLEAN, Fixtures.defects(), labels, Fixtures.grade("C", "C", null, listOf()))
        // rowCodes 없음(예전 동작): 라벨 키 "B01/1F/Column/Crack" 이 스냅샷 키와 달라 행 없음 2 + 누락 2
        assertThat(of(run(base, ExternalEvidence.NONE), "AC-NUM-002", Severity.BLOCKING)).hasSize(4)
        val withCodes = withQuantityCodes(base, codes)
        val rs = run(withCodes, ExternalEvidence.NONE)
        assertThat(rs.filter { r -> r.ruleId.startsWith("AC-NUM") && r.severity != Severity.INFO }).isEmpty()
        assertThat(ReviewContext(withCodes, AS_OF, ExternalEvidence.NONE).quantityRows().map { it.key() })
            .containsExactly("B01/1F/COLUMN/CRACK", "B01/2F/COLUMN/CRACK")
        // 값이 틀리면 코드 키로 정확히 짚는다(원천 셀 key = 코드)
        val wrong = withQuantityCodes(Fixtures.content(CLEAN, Fixtures.defects(),
            listOf(labels[0], listOf("B01", "2F", "Column", "Crack", "3", "2.40", "0.00")),
            Fixtures.grade("C", "C", null, listOf())), codes)
        assertThat(of(run(wrong, ExternalEvidence.NONE), "AC-NUM-002", Severity.BLOCKING).map { it.finding.sourceRef })
            .singleElement().satisfies(ThrowingConsumer { s ->
                assertThat(s).containsEntry("key", "B01/2F/COLUMN/CRACK").containsEntry("field", "count")
            })
        // rowCodes 행 수가 표와 다르면 쓰지 않는다(칸 값 그대로 — 예전 동작)
        assertThat(of(run(withQuantityCodes(base, codes.subList(0, 1)), ExternalEvidence.NONE), "AC-NUM-002",
            Severity.BLOCKING)).hasSize(4)
    }

    @Test
    @DisplayName("AC-GRD-001 · 002: 근거 없는 부재 등급 · 확정 전 · override 사유 부족 · 스냅샷에 없는 근거 결함")
    fun grades() {
        val noEvidence = RptRevisionQuery.Grade("C", "C", null, listOf(), BigDecimal.ONE,
            listOf(RptRevisionQuery.MemberRating("B01", "1F", "COLUMN", 10, "c", 0, listOf())))
        var rs = run(Fixtures.content(CLEAN, Fixtures.defects(), Fixtures.quantityRows(), noEvidence),
            ExternalEvidence.NONE)
        assertThat(of(rs, "AC-GRD-001", Severity.BLOCKING)).hasSize(2)   // 2F 그룹 평가 없음 + 1F 근거 없음
        rs = run(Fixtures.content(CLEAN, Fixtures.defects(), Fixtures.quantityRows(),
            Fixtures.grade("C", null, null, listOf())), ExternalEvidence.NONE)
        assertThat(of(rs, "AC-GRD-002", Severity.BLOCKING)).hasSize(1)
        rs = run(Fixtures.content(CLEAN, Fixtures.defects(), Fixtures.quantityRows(),
            Fixtures.grade("C", "D", "짧은 사유", listOf("D-9999"))), ExternalEvidence.NONE)
        assertThat(of(rs, "AC-GRD-002", Severity.BLOCKING)).hasSize(2)
        rs = run(Fixtures.content(CLEAN, Fixtures.defects(), Fixtures.quantityRows(),
            Fixtures.grade("C", "D", "가".repeat(100), listOf("D-0001"))), ExternalEvidence.NONE)
        assertThat(of(rs, "AC-GRD-002", Severity.BLOCKING)).isEmpty()
    }

    @Test
    @DisplayName("TC-QAR-004: 측정일 기준 검교정 무효 장비 측정값 → AC-EQP-001 BLOCKING(원천 = eqp 장비)")
    fun tcQar004() {
        val eq = UUID.randomUUID()
        val ds = ArrayList<Defect>(Fixtures.defects())
        ds[0] = Defect("D-0001", "B01", "1F", "COLUMN", "1F-COL-01", "CRACK", BigDecimal("0.25"),
            BigDecimal("1.20"), null, eq, LocalDate.of(2026, 9, 20), false, "EQP_CAL_EXPIRED")
        ds[1] = Defect("D-0002", "B01", "1F", "COLUMN", "1F-COL-02", "CRACK", BigDecimal("0.25"),
            BigDecimal("1.20"), null, eq, LocalDate.of(2026, 9, 20), true, null)
        val rs = of(run(Fixtures.content(CLEAN, ds, Fixtures.quantityRows(),
            Fixtures.grade("C", "C", null, listOf())), ExternalEvidence.NONE), "AC-EQP-001", Severity.BLOCKING)
        assertThat(rs).hasSize(1)
        assertThat(rs[0].finding.sourceRef).containsEntry("defectId", "D-0001").containsEntry("equipmentId", eq)
            .containsEntry("module", "eqp")
        assertThat(rs[0].finding.actual).contains("EQP_CAL_EXPIRED")
    }

    @Test
    @DisplayName("원천 연결 시 판정: AC-HRQ-001 자격 무효 · AC-PHO-001 사진 누락/번호 불일치 · AC-PHO-002 촬영일 · 중복 해시 · AC-SEC-002 · AC-GRD-003")
    fun externalSources() {
        val eng = UUID.randomUUID()
        val photos = listOf(Photo("P-1", "D-0001", LocalDate.of(2026, 9, 25), "h1"),
            Photo("P-2", "D-0002", LocalDate.of(2025, 1, 1), "h1"),
            Photo("P-3", "D-0003", LocalDate.of(2026, 9, 28), "h3"),
            Photo("P-9", "D-0099", LocalDate.of(2026, 9, 28), "h9"))
        val ev = ExternalEvidence(listOf(Qualification(eng, "책임기술자", false, "법정교육 미이수")),
            photos, ReviewContext.GradeHistory("D", LocalDate.of(2023, 9, 1), 0),
            mapOf("REBOUND_HAMMER" to 3, "CARBONATION" to 1))
        val rs = run(Fixtures.content(CLEAN), ev)
        assertThat(of(rs, "AC-HRQ-001", Severity.BLOCKING)).hasSize(1)
        assertThat(of(rs, "AC-PHO-001", Severity.BLOCKING).map { r -> r.finding.message })
            .anyMatch { m -> m.contains("D-0004") }.anyMatch { m -> m.contains("P-9") }
        assertThat(of(rs, "AC-PHO-002", Severity.WARNING)).hasSize(2)   // 촬영일 밖 1 + 같은 해시 1
        assertThat(of(rs, "AC-SEC-002", Severity.BLOCKING).map { r -> r.finding.sourceRef!!["test"] })
            .containsExactly("CARBONATION")
        assertThat(of(rs, "AC-GRD-003", Severity.WARNING)).hasSize(1)   // D → C 개선인데 보수 0건
    }

    @Test
    @DisplayName("AC-SEC-001 필수 섹션 · AC-TXT-001 AI 미수락 · AC-TXT-002 금지 표현(세트별 사전) · AC-DRW-001 망도 결함 수 · AC-DATE-001 날짜")
    fun textDrawingDate() {
        val base = Fixtures.content("이 건물은 완전히 안전하며 붕괴 위험이 전혀 없다.")
        var rs = run(base, ExternalEvidence.NONE)
        assertThat(of(rs, "AC-TXT-002", Severity.WARNING)).hasSize(2)
            .allSatisfy(ThrowingConsumer<Result> { r -> assertThat(r.finding.reportAnchor).containsEntry("type", "TEXT_RANGE") })
        // 2025.1 사전(붕괴 표현 없음) — 규칙 세트 버전별 파라미터
        val v2025 = ArrayList(defs2026())
        v2025.replaceAll { d ->
            if (d.ruleId == "AC-TXT-002") RuleDef(d.ruleId, d.severity,
                params("{\"phrases\":[{\"pattern\":\"완전히 안전\",\"suggest\":\"대체\"}]}"), true, listOf("*")) else d
        }
        val old = AutoCheckEngine(AutoCheckRules.all(), Duration.ofSeconds(10))
            .run(ReviewContext(base, AS_OF, ExternalEvidence.NONE), v2025)
        assertThat(of(old, "AC-TXT-002", Severity.WARNING)).hasSize(1)

        val c = Fixtures.content(CLEAN)
        val secs = ArrayList(c.sections)
        secs.removeIf { s -> s.sectionKey == "ch7.opinion" }
        val ai = RptRevisionQuery.Section("ch8.ai", "AI 초안", 6, "AI", listOf(
            Fixtures.block(UUID.randomUUID(), "ch8.ai", 1, "PARAGRAPH", "AI 가 쓴 문장", false, "AI", listOf())))
        secs.add(ai)
        val drawingsWrong = listOf(RptRevisionQuery.DrawingSheet("B01", "1F", 3))
        // Java 판 c.revision().revisionId() 역참조 — revision 이 null 이면 같은 NPE
        val rev = c.revision!!
        val bad = RevisionContent(RptRevisionQuery.RevisionInfo(rev.revisionId,
            rev.reportId, rev.projectId, rev.facilityId, "RT_PRC", 1, "IN_REVIEW", 1,
            "c".repeat(64), "p".repeat(64), true, AS_OF.plusDays(3)), c.facilityName, secs, c.grade,
            c.memberGroups, c.defects, drawingsWrong)
        rs = run(bad, ExternalEvidence.NONE)
        assertThat(of(rs, "AC-SEC-001", Severity.BLOCKING).map { r -> r.finding.message })
            .anyMatch { m -> m.contains("ch7.opinion") }
        assertThat(of(rs, "AC-TXT-001", Severity.BLOCKING)).hasSize(1)
        assertThat(of(rs, "AC-DRW-001", Severity.WARNING).map { r -> r.finding.message })
            .anyMatch { m -> m.contains("B01 2F") }
        assertThat(of(rs, "AC-DATE-001", Severity.WARNING).map { r -> r.finding.message })
            .anyMatch { m -> m.contains("제출일") }
    }

    @Test
    @DisplayName("RuleRunner: 규칙 예외 · 미구현 규칙은 INFO(RULE_ERROR)로 남기고 나머지는 계속, 적용 유형 밖 규칙은 건너뜀")
    fun engineResilience() {
        val boom = object : AutoCheckRule {
            override fun id(): String = "AC-XXX-001"

            override fun evaluate(ctx: ReviewContext, params: RuleParams): List<Finding> {
                throw IllegalStateException("합성 오류")
            }
        }
        val engine = AutoCheckEngine(listOf(boom), Duration.ofSeconds(1))
        val rs = engine.run(ReviewContext(Fixtures.content(CLEAN), AS_OF, ExternalEvidence.NONE), listOf(
            RuleDef("AC-XXX-001", Severity.BLOCKING, RuleParams.EMPTY, true, listOf("*")),
            RuleDef("AC-YYY-001", Severity.BLOCKING, RuleParams.EMPTY, true, listOf("*")),
            RuleDef("AC-ZZZ-001", Severity.BLOCKING, RuleParams.EMPTY, true, listOf("RT_REG"))))
        assertThat(rs).hasSize(2).allSatisfy(ThrowingConsumer<Result> { r ->
            assertThat(r.severity).isEqualTo(Severity.INFO)
            assertThat(r.finding.message).startsWith("RULE_ERROR")
        })
    }

    companion object {
        @JvmField
        val OM: ObjectMapper = ObjectMapper()

        const val CLEAN = "결함 4건을 조사하였으며 1F 기둥 균열은 2개소(폭 0.25mm, 총 길이 2.4m)로 확인되었다."

        @JvmField
        val AS_OF: LocalDate = LocalDate.of(2026, 10, 19)

        @JvmStatic
        fun params(json: String): RuleParams = try {
            RuleParams(OM.readTree(json))
        } catch (e: Exception) {
            throw IllegalStateException(e)
        }

        /** V0024 2026.1 세트와 같은 규칙 정의 */
        @JvmStatic
        fun defs2026(): List<RuleDef> {
            val m = LinkedHashMap<String, Array<String>>()
            m["AC-NUM-001"] = arrayOf("BLOCKING", "{\"countTolerance\":0,\"lengthToleranceM\":0.01,\"widthToleranceMm\":0.0}")
            m["AC-NUM-002"] = arrayOf("BLOCKING", "{\"scale\":2}")
            m["AC-GRD-001"] = arrayOf("BLOCKING", "{}")
            m["AC-GRD-002"] = arrayOf("BLOCKING", "{\"minReasonChars\":100}")
            m["AC-GRD-003"] = arrayOf("WARNING", "{}")
            m["AC-PHO-001"] = arrayOf("BLOCKING", "{\"requiredDefectTypes\":[\"CRACK\",\"SPALL\",\"REBAR_EXPOSURE\"]}")
            m["AC-PHO-002"] = arrayOf("WARNING", "{\"maxSurveyDays\":90}")
            m["AC-EQP-001"] = arrayOf("BLOCKING", "{}")
            m["AC-HRQ-001"] = arrayOf("BLOCKING", "{}")
            m["AC-SEC-001"] = arrayOf("BLOCKING", "{\"requiredSections\":[\"ch1.overview\",\"ch4.quantities\"," +
                "\"ch6.condition\",\"ch7.opinion\"],\"requiredTables\":[\"ch4.quantities\",\"ch6.condition\"]}")
            m["AC-SEC-002"] = arrayOf("BLOCKING", "{\"minTests\":{\"REBOUND_HAMMER\":3,\"CARBONATION\":3}}")
            m["AC-TXT-001"] = arrayOf("BLOCKING", "{}")
            m["AC-TXT-002"] = arrayOf("WARNING", "{\"phrases\":[{\"pattern\":\"완전히 안전\",\"suggest\":\"대체\"}," +
                "{\"pattern\":\"붕괴\\\\s*위험(이|은)?\\\\s*전혀\",\"suggest\":\"대체2\"}]}")
            m["AC-DRW-001"] = arrayOf("WARNING", "{}")
            m["AC-DATE-001"] = arrayOf("WARNING", "{\"maxSurveyDays\":90}")
            val out = ArrayList<RuleDef>()
            m.forEach { (k, v) -> out.add(RuleDef(k, Severity.valueOf(v[0]), params(v[1]), true, listOf("*"))) }
            return out
        }

        @JvmStatic
        fun run(c: RevisionContent, ev: ExternalEvidence): List<Result> =
            AutoCheckEngine(AutoCheckRules.all(), Duration.ofSeconds(10))
                .run(ReviewContext(c, AS_OF, ev), defs2026())

        /** 물량표 블록에 rowCodes(rpt 다국어 compose 가 싣는 코드)를 붙인 본문 */
        @JvmStatic
        fun withQuantityCodes(c: RevisionContent, codes: List<List<String?>>): RevisionContent =
            RevisionContent(c.revision, c.facilityName, c.sections.map { s ->
                if (s.sectionKey != "ch4.quantities") s else RptRevisionQuery.Section(s.sectionKey, s.title, s.orderNo,
                    s.source, s.blocks.map { b -> b.copy(rowCodes = codes) })
            }, c.grade, c.memberGroups, c.defects, c.drawings)

        @JvmStatic
        fun of(rs: List<Result>, rule: String, s: Severity): List<Result> =
            rs.filter { r -> r.ruleId == rule && r.severity == s }
    }
}
