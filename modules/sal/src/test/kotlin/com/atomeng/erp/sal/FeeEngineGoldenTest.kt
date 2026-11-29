package com.atomeng.erp.sal

import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.sal.domain.fee.FeeEngine
import com.atomeng.erp.sal.domain.fee.FeeModels.Expense
import com.atomeng.erp.sal.domain.fee.FeeModels.FacilityProfile
import com.atomeng.erp.sal.domain.fee.FeeModels.FeeCalcCommand
import com.atomeng.erp.sal.domain.fee.FeeModels.FeeCalcResult
import com.atomeng.erp.sal.domain.fee.FeeModels.FeeLine
import com.atomeng.erp.sal.domain.fee.FeeModels.ManDayOverride
import com.atomeng.erp.sal.domain.fee.FeeRuleSet
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ObjectNode
import java.io.IOException
import java.math.BigDecimal
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate
import java.util.UUID
import java.util.stream.Stream
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.assertj.core.api.SoftAssertions
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource
import org.junit.jupiter.params.provider.ValueSource

/**
 * FR-SAL-009 골든 마스터 (01-IMPL Step 5 FeeEngineGoldenTest). 기대값은 tools/sal_golden_gen.py 가 Python Decimal 로
 * **독립 구현**해 만든 합성 사례 22건(실제 수기 견적 20건이 오면 교체) — 원 단위 · 라인 단위 완전 일치.
 * 규칙 값은 ⚠️ 예시(법령 최신본 확인 필요).
 */
internal class FeeEngineGoldenTest {

    @Test
    @DisplayName("골든 픽스처는 20건 이상(01-IMPL Step 0 DoD: 20건)")
    fun enoughGoldenCases() {
        assertThat(cases().count()).isGreaterThanOrEqualTo(20)
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("cases")
    @DisplayName("FR-SAL-009 골든 마스터: 직접인건비 · 직접경비 · 제경비 · 기술료 · 합계 · VAT · 라인별 인·일/금액 원 단위 일치")
    fun matchesGoldenToTheWon(caseId: String, c: JsonNode) {
        val asOf = LocalDate.parse(c.get("asOfDate").asText())
        val r: FeeCalcResult = ENGINE.calculate(command(asOf, c.get("command")), rule(c.get("ruleFixture").asText()),
            facility(c.get("facility")))
        val e = c.get("expected")
        val s = SoftAssertions()
        s.assertThat(r.directLabor).`as`("직접인건비").isEqualByComparingTo(e.get("directLabor").decimalValue())
        s.assertThat(r.directExpense).`as`("직접경비").isEqualByComparingTo(e.get("directExpense").decimalValue())
        s.assertThat(r.overhead).`as`("제경비").isEqualByComparingTo(e.get("overhead").decimalValue())
        s.assertThat(r.techFee).`as`("기술료").isEqualByComparingTo(e.get("techFee").decimalValue())
        s.assertThat(r.subtotal).`as`("합계").isEqualByComparingTo(e.get("subtotal").decimalValue())
        s.assertThat(r.vat).`as`("VAT").isEqualByComparingTo(e.get("vat").decimalValue())
        val labor: List<FeeLine> = r.lines.stream().filter { "LABOR" == it.lineType }.toList()
        s.assertThat(labor).`as`("라인 수").hasSize(e.get("lines").size())
        for (i in 0 until Math.min(labor.size, e.get("lines").size())) {
            val el = e.get("lines").get(i)
            s.assertThat(labor[i].workItem + "/" + labor[i].grade).`as`("라인 %d", i)
                .isEqualTo(el.get("workItem").asText() + "/" + el.get("grade").asText())
            s.assertThat(labor[i].manDays).`as`("라인 %d 인·일", i).isEqualByComparingTo(el.get("manDays").asText())
            s.assertThat(labor[i].amount).`as`("라인 %d 금액", i).isEqualByComparingTo(el.get("amount").decimalValue())
        }
        s.assertAll()
        // 속성(설계 B10): 합계 ≥ 직접인건비, 합계 절사 단위 준수
        assertThat(r.subtotal).isGreaterThanOrEqualTo(r.directLabor)
    }

    @Test
    @DisplayName("TC-SAL-011: 제경비율 1.30(범위 1.10–1.20 밖) → SAL-422-002, 기술료율 0.19 도 거부")
    fun rateOutOfRange() {
        val r = rule("fee-rule-2026.json")
        assertThatThrownBy { ENGINE.calculate(cmd(BigDecimal("1.30"), null), r, small()) }
            .isInstanceOf(DomainException::class.java).extracting { (it as DomainException).code() }
            .isEqualTo("SAL-422-002")
        assertThatThrownBy { ENGINE.calculate(cmd(null, BigDecimal("0.19")), r, small()) }
            .extracting { (it as DomainException).code() }.isEqualTo("SAL-422-002")
        // 경계값(상 · 하한)은 허용
        assertThat(ENGINE.calculate(cmd(BigDecimal("1.20"), BigDecimal("0.40")), r, small()).subtotal)
            .isPositive()
    }

    @ParameterizedTest
    @ValueSource(strings = ["50000", "250000", "-1"])
    @DisplayName("TC-SAL-012: 연면적이 모든 구간 밖 → SAL-422-005 수동 산정 필요(보간 · 외삽 금지)")
    fun outsideBands(area: String) {
        val fac = FacilityProfile("BUILDING", BigDecimal(area), "RC", 1, 8, 2005, false)
        assertThatThrownBy { ENGINE.calculate(cmd(null, null), rule("fee-rule-2026.json"), fac) }
            .extracting { (it as DomainException).code() }.isEqualTo("SAL-422-005")
        // 규칙에 없는 시설 분류도 수동 산정
        val bridge = FacilityProfile("BRIDGE", BigDecimal("1000"), "RC", 0, 1, 2005, false)
        assertThatThrownBy { ENGINE.calculate(cmd(null, null), rule("fee-rule-2026.json"), bridge) }
            .extracting { (it as DomainException).code() }.isEqualTo("SAL-422-005")
    }

    @Test
    @DisplayName("01-IMPL Step 4 보안 경계: 보정계수 조건은 화이트리스트 변수 한 단 비교만 — 코드 실행 문자열 거부(SAL-422-008)")
    fun rejectsArbitraryExpressions() {
        val body = resource("rules/fee-rule-2026.json").deepCopy<ObjectNode>()
        (body.get("adjustmentFactors").get(0) as ObjectNode).put("when", "Runtime.exec('x')")
        assertThatThrownBy { FeeRuleSet.parse(UUID.randomUUID(), body) }
            .extracting { (it as DomainException).code() }.isEqualTo("SAL-422-008")
        val body2 = resource("rules/fee-rule-2026.json").deepCopy<ObjectNode>()
        (body2.get("adjustmentFactors").get(0) as ObjectNode).put("when", "salary >= 30")
        assertThatThrownBy { FeeRuleSet.parse(UUID.randomUUID(), body2) }
            .extracting { (it as DomainException).code() }.isEqualTo("SAL-422-008")
    }

    @Test
    @DisplayName("규칙 의미 검증(FeeRuleSemanticValidator): 예시 규칙 4종 오류 0, gradeMix 합 0.95 · 구간 불연속은 오류")
    fun semanticValidation() {
        for (f in java.util.List.of("fee-rule-2025.json", "fee-rule-2026.json", "fee-rule-2026-rounding.json",
            "fee-rule-2026-floor10.json")) {
            assertThat(rule(f).semanticErrors()).`as`(f).isEmpty()
        }
        val body = resource("rules/fee-rule-2026.json").deepCopy<ObjectNode>()
        val svc = body.get("baseManDays").get(0) as ObjectNode
        (svc.get("gradeMix") as ObjectNode).put("BEGINNER", 0.25)
        (svc.get("areaBands").get(1) as ObjectNode).put("fromM2", 12000)
        assertThat(FeeRuleSet.parse(UUID.randomUUID(), body).semanticErrors())
            .anyMatch { it.contains("gradeMix 합계=0.95") }.anyMatch { it.contains("불연속") }
    }

    @Test
    @DisplayName("산정 근거: 보정계수 적용 · 미적용 모두 설명(설계 B4.1 explanations), override 사유 기록")
    fun explanations() {
        val fac = FacilityProfile("BUILDING", BigDecimal("42350"), "RC", 4, 18, 1998, true)
        val c = FeeCalcCommand(LocalDate.of(2026, 10, 15), "PRECISE_DIAG", null, null, java.util.List.of(),
            java.util.List.of(ManDayOverride("FIELD", BigDecimal("1.25"), "합성 야간작업")))
        val r = ENGINE.calculate(c, rule("fee-rule-2026.json"), fac)
        assertThat(r.explanations).anyMatch { it.startsWith("AGE 보정 1.1 미적용 (years=28") }
            .anyMatch { it.startsWith("UNDERGROUND 보정 1.05 적용") }.anyMatch { it.startsWith("OCCUPIED 보정 1.1 적용") }
            .anyMatch { it.contains("FIELD 공종 보정계수 1.25 수동 적용 (합성 야간작업)") }
        assertThat(r.warnings).anyMatch { it.contains("30000–50000") }
        assertThat(r.overheadRate).isEqualByComparingTo("1.10")
    }

    companion object {
        @JvmField
        val OM = ObjectMapper()

        @JvmField
        val ENGINE = FeeEngine()

        @JvmStatic
        fun resource(path: String): JsonNode {
            try {
                FeeEngineGoldenTest::class.java.getResourceAsStream("/golden/$path").use { input ->
                    if (input == null) {
                        throw IllegalStateException("픽스처 없음: $path")
                    }
                    return OM.readTree(input)
                }
            } catch (e: IOException) {
                throw IllegalStateException(e)
            }
        }

        @JvmStatic
        fun rule(file: String): FeeRuleSet =
            FeeRuleSet.parse(UUID.nameUUIDFromBytes(file.toByteArray(java.nio.charset.StandardCharsets.UTF_8)),
                resource("rules/$file"))

        @JvmStatic
        fun facility(f: JsonNode): FacilityProfile =
            FacilityProfile(f.get("facilityClass").asText(), f.get("grossAreaM2").decimalValue(),
                f.get("structure").asText(), f.get("basementFloors").asInt(), f.get("floors").asInt(),
                f.get("completionYear").asInt(), f.get("inUse").asBoolean())

        @JvmStatic
        fun command(asOf: LocalDate, c: JsonNode): FeeCalcCommand {
            val ex = ArrayList<Expense>()
            c.path("expenses").forEach { e ->
                ex.add(Expense(e.get("item").asText(), e.get("quantity").decimalValue(), e.get("unitPrice").decimalValue()))
            }
            val ov = ArrayList<ManDayOverride>()
            c.path("manDayOverrides").forEach { o ->
                ov.add(ManDayOverride(o.get("workItem").asText(), o.get("adjFactor").decimalValue(),
                    o.path("reason").asText(null)))
            }
            return FeeCalcCommand(asOf, c.get("serviceType").asText(),
                if (c.has("overheadRate")) c.get("overheadRate").decimalValue() else null,
                if (c.has("techFeeRate")) c.get("techFeeRate").decimalValue() else null, ex, ov)
        }

        @JvmStatic
        fun cases(): Stream<Arguments> {
            val dir: Path = try {
                Path.of(FeeEngineGoldenTest::class.java.getResource("/golden/estimates")!!.toURI())
            } catch (e: java.net.URISyntaxException) {
                throw IOException(e)
            }
            val files: List<Path> = Files.list(dir).use { s ->
                s.filter { p -> p.fileName.toString().matches(Regex("G-\\d+\\.json")) }.sorted().toList()
            }
            val out = ArrayList<Arguments>()
            for (p in files) {
                val n = OM.readTree(p.toFile())
                out.add(Arguments.of(n.get("caseId").asText(), n))
            }
            return out.stream()
        }

        @JvmStatic
        fun small(): FacilityProfile = FacilityProfile("BUILDING", BigDecimal("8500"), "RC", 1, 8, 2005, false)

        @JvmStatic
        fun cmd(overhead: BigDecimal?, techFee: BigDecimal?): FeeCalcCommand =
            FeeCalcCommand(LocalDate.of(2026, 3, 2), "PRECISE_DIAG", overhead, techFee, java.util.List.of(),
                java.util.List.of())
    }
}
