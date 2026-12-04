package com.atomeng.erp.fac

import com.atomeng.erp.fac.domain.cycle.InspectionCycleEngine
import com.atomeng.erp.fac.domain.cycle.InspectionCycleEngine.BuildingSnapshot
import com.atomeng.erp.fac.domain.cycle.InspectionCycleEngine.CycleRule
import com.atomeng.erp.fac.domain.cycle.InspectionCycleEngine.DueCalculation
import com.atomeng.erp.fac.domain.model.FacTypes.Grade
import com.atomeng.erp.fac.domain.model.FacTypes.InspectionType
import com.atomeng.erp.fac.domain.model.FacTypes.SitbeopClass
import java.time.LocalDate
import java.util.EnumMap
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

/**
 * 점검주기 엔진 골든 테스트 (02-IMPL Step 10). 규칙 값은 테스트 전용 합성값 — 실제 법정 주기와 무관.
 */
internal class InspectionCycleEngineTest {

    @ParameterizedTest(name = "{0}: {1}/{2} {3} last={4} → {5} ({6})")
    @CsvSource(
        // caseId, cls, grade, type, lastPerformed, expectedDue, ruleCode
        "G01, CLASS1, B, DETAILED, 2024-03-14, 2027-03-14, DET-B-v2018",   // 시행일 이전 기준일 → 구 규칙 36개월
        "G02, CLASS1, B, DETAILED, 2026-08-01, 2029-02-01, DET-B-v2026",   // 시행일 이후 기준일 → 신 규칙 30개월
        "G03, CLASS1, D, DETAILED, 2024-03-14, 2026-03-14, DET-D-v2018",   // 등급 일치 규칙 우선
        "G04, CLASS1, C, DETAILED, 2024-03-14, 2027-03-14, DET-NG-v2018",  // C 규칙 없음 → 등급 무관 규칙
        "G05, CLASS2, B, REGULAR,  2026-06-30, 2026-12-30, REG-ALL2-v2018",
        "G06, CLASS1, D, REGULAR,  2026-06-30, 2026-10-30, REG-D-v2018",
        "G07, CLASS1, B, DETAILED, 2026-06-30, 2029-06-30, DET-B-v2018",   // 시행일 전날 → 구 규칙
        "G08, CLASS1, B, DETAILED, 2026-07-01, 2029-01-01, DET-B-v2026",   // 시행일 당일 → 신 규칙
    )
    @DisplayName("TC-FAC-004 골든: 기준일 시점에 유효한 규칙 선택, 등급 일치 우선")
    fun golden(caseId: String, cls: SitbeopClass, grade: Grade, type: InspectionType, lastPerformed: LocalDate,
               expectedDue: LocalDate, ruleCode: String) {
        val calcs = ENGINE.compute(snap(cls, grade, LocalDate.of(1990, 1, 1), last(type, lastPerformed.toString())),
            TODAY)
        val d = due(calcs, type)
        assertThat(d.dueDate).`as`(caseId).isEqualTo(expectedDue)
        assertThat(d.trace["ruleCode"]).`as`(caseId).isEqualTo(ruleCode)
    }

    @Test
    @DisplayName("TC-FAC-003(엔진): 같은 수행일에서 등급 B→D 하향 시 도래일 단축 (36→24개월)")
    fun downgradeShortensCycle() {
        val lastDet = last(InspectionType.DETAILED, "2024-03-14")
        val b = due(ENGINE.compute(snap(SitbeopClass.CLASS1, Grade.B, null, lastDet), TODAY), InspectionType.DETAILED)
        val d = due(ENGINE.compute(snap(SitbeopClass.CLASS1, Grade.D, null, lastDet), TODAY), InspectionType.DETAILED)
        assertThat(d.dueDate).isBefore(b.dueDate).isEqualTo(LocalDate.of(2026, 3, 14))
    }

    @Test
    @DisplayName("BR-FAC-007: 정밀점검 수행이 정기점검을 갈음 — 정기점검 기준일이 정밀점검 수행일로 당겨짐")
    fun substitution() {
        val m: MutableMap<InspectionType, LocalDate?> = EnumMap(InspectionType::class.java)
        m[InspectionType.REGULAR] = LocalDate.of(2026, 1, 10)
        m[InspectionType.DETAILED] = LocalDate.of(2026, 5, 20)
        val reg = due(ENGINE.compute(snap(SitbeopClass.CLASS1, Grade.B, null, m), TODAY), InspectionType.REGULAR)
        assertThat(reg.baseDate).isEqualTo(LocalDate.of(2026, 5, 20))
        assertThat(reg.dueDate).isEqualTo(LocalDate.of(2026, 11, 20))
        assertThat(reg.trace["basisFrom"]).isEqualTo("DETAILED")
    }

    @Test
    @DisplayName("최초 점검: 이력이 없으면 first_due_basis=APPROVAL_DATE + first_due_months, 없으면 도래 미생성")
    fun firstDueFromApprovalDate() {
        val calcs = ENGINE.compute(snap(SitbeopClass.CLASS1, null, LocalDate.of(2020, 4, 1), java.util.Map.of()), TODAY)
        val det = due(calcs, InspectionType.DETAILED)
        assertThat(det.baseDate).isNull()
        assertThat(det.dueDate).isEqualTo(LocalDate.of(2023, 4, 1))
        assertThat(det.trace["dueBasis"]).isEqualTo("APPROVAL_DATE")
        assertThat(calcs).noneMatch { c -> c.type == InspectionType.REGULAR } // 기준일 없음
        assertThat(ENGINE.compute(snap(SitbeopClass.NONE, Grade.B, null, java.util.Map.of()), TODAY)).isEmpty()
    }

    @Test
    @DisplayName("BR-FAC-006: 계산 근거(calc_trace)에 규칙 ID·코드·주기·법령 근거가 남는다")
    fun traceHasLegalBasis() {
        val d = due(ENGINE.compute(snap(SitbeopClass.CLASS1, Grade.B, null, last(InspectionType.DETAILED,
            "2024-03-14")), TODAY), InspectionType.DETAILED)
        assertThat(d.trace).containsKeys("ruleId", "ruleCode", "cycleMonths", "legalRef", "basis", "grade")
        assertThat(d.trace["cycleMonths"]).isEqualTo(36)
    }

    @Test
    @DisplayName("비고 8(2026-08-28~): basis_month_end 규칙은 완료한 달의 마지막 날 기준 — 1/15 · 1/31 완료 모두 같은 달 말일 도래")
    fun monthEndBasis() {
        val rule = CycleRule(UUID.randomUUID(), "ME", "SITBEOP", "CLASS2", Grade.B, InspectionType.DETAILED, 36, null, null,
            listOf(InspectionType.REGULAR), LocalDate.parse("2026-08-28"), null, "합성 비고 8", basisMonthEnd = true)
        val engine = InspectionCycleEngine(InspectionCycleEngine.inMemory(listOf(rule)))
        val mid = due(engine.compute(snap(SitbeopClass.CLASS2, Grade.B, null, last(InspectionType.DETAILED, "2027-01-15")),
            TODAY), InspectionType.DETAILED)
        val end = due(engine.compute(snap(SitbeopClass.CLASS2, Grade.B, null, last(InspectionType.DETAILED, "2027-01-31")),
            TODAY), InspectionType.DETAILED)
        assertThat(mid.dueDate).isEqualTo(LocalDate.of(2030, 1, 31)).isEqualTo(end.dueDate)
        assertThat(mid.trace["basisMonthEnd"]).isEqualTo(true)
        // 달 단위로 센 뒤 그 달 말일(2027-02 + 36개월 = 2030-02 → 28일)
        val feb = due(engine.compute(snap(SitbeopClass.CLASS2, Grade.B, null, last(InspectionType.DETAILED, "2027-02-10")),
            TODAY), InspectionType.DETAILED)
        assertThat(feb.dueDate).isEqualTo(LocalDate.of(2030, 2, 28))
    }

    @Test
    @DisplayName("비고 5의2: 제3종 D 등급 최초 정밀안전점검 = 등급을 정한 정기안전점검 완료일 + 12개월(first_due_basis LAST_PERFORMED)")
    fun class3FirstDetailedFromLatestInspection() {
        val det = CycleRule(UUID.randomUUID(), "C3-DET-D", "SITBEOP", "CLASS3", Grade.D, InspectionType.DETAILED, 24,
            "LAST_PERFORMED", 12, listOf(InspectionType.REGULAR), LocalDate.parse("2023-05-16"), null, "합성 5의2")
        val engine = InspectionCycleEngine(InspectionCycleEngine.inMemory(listOf(det)))
        val d = due(engine.compute(snap(SitbeopClass.CLASS3, Grade.D, LocalDate.of(1995, 1, 1),
            last(InspectionType.REGULAR, "2026-05-20")), TODAY), InspectionType.DETAILED)
        assertThat(d.baseDate).isNull()
        assertThat(d.dueDate).isEqualTo(LocalDate.of(2027, 5, 20))
        assertThat(d.trace["dueBasis"]).isEqualTo("LATEST_INSPECTION")
        assertThat(d.trace["basis"]).isEqualTo("2026-05-20")
        // B 등급(규칙 없음) → 제3종 정밀안전점검 대상 아님
        assertThat(engine.compute(snap(SitbeopClass.CLASS3, Grade.B, null, last(InspectionType.REGULAR, "2026-05-20")), TODAY))
            .noneMatch { c -> c.type == InspectionType.DETAILED }
        // 그 뒤 정밀점검을 했으면 주기 24개월
        val m: MutableMap<InspectionType, LocalDate?> = EnumMap(InspectionType::class.java)
        m[InspectionType.REGULAR] = LocalDate.of(2026, 5, 20)
        m[InspectionType.DETAILED] = LocalDate.of(2027, 3, 2)
        assertThat(due(engine.compute(snap(SitbeopClass.CLASS3, Grade.D, null, m), TODAY), InspectionType.DETAILED).dueDate)
            .isEqualTo(LocalDate.of(2029, 3, 2))
    }

    @Test
    @DisplayName("건축물관리법 제13조제3항: 3년마다 '기준일과 같은 날 전날까지' — due_offset_days -1, 최초는 사용승인 + 60개월")
    fun bmaOffsetAndFirstDue() {
        val bma = CycleRule(UUID.randomUUID(), "BMA", "BMA", "BMA", null, InspectionType.BMA_CHECK, 36, "APPROVAL_DATE", 60,
            listOf(), LocalDate.parse("2020-05-01"), null, "합성 건축물관리법", dueOffsetDays = -1, verified = true,
            sourceUrl = "https://www.law.go.kr/x")
        val engine = InspectionCycleEngine(InspectionCycleEngine.inMemory(listOf(bma)))
        fun s(last: Map<InspectionType, LocalDate?>) =
            BuildingSnapshot(UUID.randomUUID(), SitbeopClass.NONE, true, LocalDate.of(2022, 3, 10), null, last)
        val first = due(engine.compute(s(java.util.Map.of()), TODAY), InspectionType.BMA_CHECK)
        assertThat(first.dueDate).isEqualTo(LocalDate.of(2027, 3, 10))
        val next = due(engine.compute(s(last(InspectionType.BMA_CHECK, "2026-04-01")), TODAY), InspectionType.BMA_CHECK)
        assertThat(next.dueDate).isEqualTo(LocalDate.of(2029, 3, 31))
        assertThat(next.trace["ruleVerified"]).isEqualTo(true)
        assertThat(next.trace["sourceUrl"]).isEqualTo("https://www.law.go.kr/x")
    }

    companion object {
        @JvmField
        val TODAY: LocalDate = LocalDate.of(2027, 1, 1)

        @JvmStatic
        fun r(code: String, cls: String, g: Grade?, t: InspectionType, months: Int, from: String, to: String?,
              subs: List<InspectionType>, firstBasis: String?, firstMonths: Int?): CycleRule =
            CycleRule(UUID.nameUUIDFromBytes(code.toByteArray()), code, "SITBEOP", cls, g, t, months, firstBasis,
                firstMonths, subs, LocalDate.parse(from), if (to == null) null else LocalDate.parse(to), "합성 규칙 $code")

        @JvmField
        val RULES: List<CycleRule> = java.util.List.of(
            // 정밀점검: 등급별 (2018 규칙), 2026-07-01 부터 B 등급 주기가 30개월로 바뀌는 가상 개정
            r("DET-B-v2018", "CLASS1", Grade.B, InspectionType.DETAILED, 36, "2018-01-18", "2026-07-01",
                java.util.List.of(InspectionType.REGULAR), null, null),
            r("DET-B-v2026", "CLASS1", Grade.B, InspectionType.DETAILED, 30, "2026-07-01", null,
                java.util.List.of(InspectionType.REGULAR), null, null),
            r("DET-D-v2018", "CLASS1", Grade.D, InspectionType.DETAILED, 24, "2018-01-18", null,
                java.util.List.of(InspectionType.REGULAR), null, null),
            r("DET-NG-v2018", "CLASS1", null, InspectionType.DETAILED, 36, "2018-01-18", null,
                java.util.List.of(InspectionType.REGULAR), "APPROVAL_DATE", 36),
            r("REG-ALL-v2018", "CLASS1", null, InspectionType.REGULAR, 6, "2018-01-18", null, java.util.List.of(), null, null),
            r("REG-D-v2018", "CLASS1", Grade.D, InspectionType.REGULAR, 4, "2018-01-18", null, java.util.List.of(), null, null),
            r("REG-ALL2-v2018", "CLASS2", null, InspectionType.REGULAR, 6, "2018-01-18", null, java.util.List.of(), null, null))

        @JvmField
        val ENGINE: InspectionCycleEngine = InspectionCycleEngine(InspectionCycleEngine.inMemory(RULES))

        @JvmStatic
        fun snap(cls: SitbeopClass?, g: Grade?, approval: LocalDate?, last: Map<InspectionType, LocalDate?>): BuildingSnapshot =
            BuildingSnapshot(UUID.randomUUID(), cls, false, approval, g, last)

        @JvmStatic
        fun due(calcs: List<DueCalculation>, t: InspectionType): DueCalculation =
            calcs.stream().filter { c -> c.type == t }.findFirst().orElseThrow()

        @JvmStatic
        fun last(t: InspectionType, date: String?): Map<InspectionType, LocalDate?> {
            val m: MutableMap<InspectionType, LocalDate?> = EnumMap(InspectionType::class.java)
            if (date != null) {
                m[t] = LocalDate.parse(date)
            }
            return m
        }
    }
}
