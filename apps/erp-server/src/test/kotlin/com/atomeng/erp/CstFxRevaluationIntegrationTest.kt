package com.atomeng.erp

import com.atomeng.erp.support.IntegrationTestBase
import com.fasterxml.jackson.databind.JsonNode
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

/**
 * 외화환산손익(FX revaluation gain/loss, 미실현) 원장 기록 (V0073, 묶음 L 2026-12-03).
 * 계약 EUR 100,000.00 · 계약 환율 1,300 → 고정 KRW 130,000,000. 평가 환율 1,350 → +5,000,000(이익) · 1,280 → −2,000,000(손실).
 * 환율 · 금액 · 프로젝트는 모두 합성 값. 다른 시험과 겹치지 않게 2032년 날짜와 EUR 를 쓴다.
 */
class CstFxRevaluationIntegrationTest : IntegrationTestBase() {

    lateinit var pm: UUID
    lateinit var fin: UUID

    @BeforeEach
    fun setUp() {
        clock.reset()
        pm = actor()
        fin = actor()
    }

    private fun call(b: MockHttpServletRequestBuilder, actor: UUID, role: String, expect: Int): JsonNode {
        val r = mvc.perform(`as`(b, actor, role)).andExpect(status().`is`(expect)).andReturn()
        val body = r.response.contentAsByteArray
        return if (body.isEmpty()) objectMapper.createObjectNode() else objectMapper.readTree(body)
    }

    private fun fx(cur: String, date: String, rate: String): JsonNode =
        call(postJson("/api/v1/cst/fx-rates", """{"currency":"$cur","rateDate":"$date","krwPerUnit":$rate,
            "source":"합성 · 수동 고시표 $date"}"""), fin, "FIN", 201)

    private fun run(date: String, project: UUID?, actor: UUID = fin, role: String = "FIN", expect: Int = 200): JsonNode =
        call(postJson("/api/v1/cst/fx-revaluations:run",
            """{"valuationDate":"$date"${if (project == null) "" else ",\"projectId\":\"$project\""},"note":"합성 평가"}"""),
            actor, role, expect)

    private fun resultOf(r: JsonNode, project: UUID): JsonNode =
        r.get("results").first { it.get("projectId").asText() == project.toString() }

    private fun fxRows(project: UUID): List<Map<String, Any?>> = jdbc.queryForList(
        "SELECT source_type, cost_element::text AS ce, amount_krw, amount_std_krw, period_ym, flags::text AS flags, reversal_of " +
            "FROM cst.cost_ledger_entry WHERE project_id = ? AND cost_element::text = 'FX_REVAL' ORDER BY created_at, id", project)

    /** EUR 계약(100,000.00 @ 1,300) 실행예산 승인 + WBS · 예산 라인 + 외화 원가 1건(EUR 1,000.00) */
    private fun project(): UUID {
        val client = createClient(actor(), "합성 해외발주처-" + UUID.randomUUID())
        val p = call(postJson("/api/v1/core/projects",
            "{\"name\":\"합성 해외 진단 FX\",\"serviceType\":\"PRECISE_DIAG\",\"clientId\":\"$client\"}"), pm, "PM", 201)
        val id = UUID.fromString(p.get("id").asText())
        jdbc.update("INSERT INTO core.employee(id, emp_no, name, hire_date, created_by, updated_by) VALUES " +
            "(?, ?, '합성PM', DATE '2020-01-01', ?, ?) ON CONFLICT (id) DO NOTHING", pm, "FXR-" + pm.toString().substring(0, 13), pm, pm)
        jdbc.update("INSERT INTO core.project_member(project_id, employee_id, role_in_project, from_date, to_date) " +
            "VALUES (?, ?, 'RESP', DATE '2020-01-01', DATE '2099-12-31') ON CONFLICT DO NOTHING", id, pm)
        val rev = UUID.randomUUID()
        jdbc.update("INSERT INTO cst.budget_revision(id, project_id, rev_no, status, bac_krw, contract_amount_krw, created_by) " +
            "VALUES (?, ?, 0, 'DRAFT', 90000000, 100000000, ?)", rev, id, fin)
        call(put("/api/v1/cst/projects/$id/budget-revisions/$rev/contract-currency").contentType(MediaType.APPLICATION_JSON)
            .content("{\"currency\":\"EUR\",\"amount\":100000.00,\"fxDate\":\"2032-01-05\"}").header("If-Match", "\"v0\""),
            pm, "PM", 200)
        val wbs = UUID.randomUUID()
        jdbc.update("INSERT INTO cst.wbs_node(id, project_id, code, name, weight_pct, sort_order) VALUES (?, ?, '10-FIELD', " +
            "'현장조사', 100, 10)", wbs, id)
        jdbc.update("INSERT INTO cst.budget_line(id, revision_id, wbs_id, cost_element, qty, unit_cost_krw, planned_start, " +
            "planned_end) VALUES (gen_random_uuid(), ?, ?, 'SUBCONTRACT', 1, 90000000, DATE '2032-01-01', DATE '2032-06-30')", rev, wbs)
        jdbc.update("UPDATE cst.budget_revision SET status = 'APPROVED' WHERE id = ?", rev)
        call(postJson("/api/v1/cst/projects/$id/ledger/foreign-costs", """{"sourceId":"${UUID.randomUUID()}","wbsCode":"10-FIELD",
            "costElement":"SUBCONTRACT","postingDate":"2032-01-10","currency":"EUR","origAmount":1000.00,"memo":"합성 현지 외주"}"""),
            fin, "FIN", 201)
        return id
    }

    @Test
    @DisplayName("FX 환산손익: 수동 평가 → 원장 FX_REVAL 행(이익 = 음수 원가) · AC 불변 · 수익성/EVM 새 칸 · 같은 날 멱등 · 이른 날 건너뜀 · 권한")
    fun manualRevaluation() {
        fx("EUR", "2032-01-05", "1300")
        val prj = project()
        val before = call(get("/api/v1/cst/projects/$prj/profitability"), actor(), "EXEC", 200)
        // 외화 원가 EUR 1,000.00 × 1,300 = 1,300,000
        assertThat(before.get("acKrw").decimalValue()).isEqualByComparingTo("1300000")
        assertThat(before.get("fxRevaluationKrw").decimalValue()).isEqualByComparingTo("0")

        // 권한: PM 은 실행 · 전체 기록 조회 불가, 프로젝트 기록은 읽기
        run("2032-01-31", prj, pm, "PM", 403)
        call(get("/api/v1/cst/fx-revaluations"), pm, "PM", 403)

        fx("EUR", "2032-01-30", "1350")
        val r = run("2032-01-31", prj)
        val one = resultOf(r, prj)
        assertThat(one.get("status").asText()).isEqualTo("POSTED")
        // 100,000.00 × 1,350 = 135,000,000 − 130,000,000 = +5,000,000
        assertThat(one.at("/revaluation/revaluedKrw").decimalValue()).isEqualByComparingTo("135000000")
        assertThat(one.at("/revaluation/differenceKrw").decimalValue()).isEqualByComparingTo("5000000")
        assertThat(one.at("/revaluation/deltaKrw").decimalValue()).isEqualByComparingTo("5000000")
        assertThat(one.at("/revaluation/valuationRateDate").asText()).isEqualTo("2032-01-30")
        assertThat(one.at("/revaluation/trigger").asText()).isEqualTo("MANUAL")
        val rows = fxRows(prj)
        assertThat(rows).hasSize(1)
        assertThat(rows[0]["source_type"]).isEqualTo("ADJUST")
        assertThat(rows[0]["amount_krw"].toString()).isEqualTo("-5000000")
        assertThat(rows[0]["amount_std_krw"].toString()).isEqualTo("-5000000")
        assertThat(rows[0]["period_ym"]).isEqualTo("203201")
        assertThat(rows[0]["flags"].toString()).contains("FX_REVAL").contains("UNREALIZED")
        assertThat(jdbc.queryForObject("SELECT x.currency FROM cst.ledger_fx x JOIN cst.cost_ledger_entry e ON e.id = x.entry_id " +
            "AND e.period_ym = x.period_ym WHERE e.project_id = ? AND e.cost_element::text = 'FX_REVAL'", String::class.java, prj))
            .isEqualTo("EUR")

        // 수익성: AC · 원가요소별은 그대로, 환산손익은 따로 + 환산 반영 마진
        val after = call(get("/api/v1/cst/projects/$prj/profitability"), actor(), "EXEC", 200)
        assertThat(after.get("acKrw").decimalValue()).isEqualByComparingTo("1300000")
        assertThat(after.get("marginKrw").decimalValue()).isEqualByComparingTo(before.get("marginKrw").decimalValue())
        assertThat(after.get("byElement").has("FX_REVAL")).isFalse()
        assertThat(after.get("fxRevaluationKrw").decimalValue()).isEqualByComparingTo("5000000")
        assertThat(after.get("marginAfterFxKrw").decimalValue())
            .isEqualByComparingTo(after.get("marginKrw").decimalValue().add(java.math.BigDecimal("5000000")))
        // EVM: AC 그대로, 환산손익 칸
        val evm = call(get("/api/v1/cst/projects/$prj/evm").param("asOf", "2032-02-01"), actor(), "EXEC", 200)
        assertThat(evm.at("/result/ac").decimalValue()).isEqualByComparingTo("1300000")
        assertThat(evm.get("fxRevaluationKrw").decimalValue()).isEqualByComparingTo("5000000")
        // currency-view: 원장 기록 누계 · 마지막 평가
        val view = call(get("/api/v1/cst/projects/$prj/currency-view").param("asOf", "2032-02-01"), actor(), "EXEC", 200)
        assertThat(view.get("fxRevaluationKrw").decimalValue()).isEqualByComparingTo("5000000")
        assertThat(view.at("/contractRevaluation/recordedKrw").decimalValue()).isEqualByComparingTo("5000000")
        assertThat(view.at("/latestRevaluation/valuationDate").asText()).isEqualTo("2032-01-31")
        assertThat(view.at("/profitabilityKrw/ac").decimalValue()).isEqualByComparingTo("1300000")

        // 같은 평가일 = 멱등(원장 행 늘지 않음), 이른 날 = 건너뜀
        assertThat(resultOf(run("2032-01-31", prj), prj).get("status").asText()).isEqualTo("UNCHANGED")
        assertThat(resultOf(run("2032-01-20", prj), prj).get("status").asText()).isEqualTo("SKIPPED_EARLIER")
        assertThat(fxRows(prj)).hasSize(1)

        // 같은 누계(환율 그대로) 다음 평가일 → 원장은 그대로, 기록만
        val same = resultOf(run("2032-02-03", prj), prj)
        assertThat(same.get("status").asText()).isEqualTo("POSTED")
        assertThat(same.at("/revaluation/deltaKrw").decimalValue()).isEqualByComparingTo("0")
        assertThat(same.at("/revaluation/entryId").asText()).isEqualTo(one.at("/revaluation/entryId").asText())
        assertThat(fxRows(prj)).hasSize(1)

        // 조회: 재무 전체 · PM 투입 프로젝트
        assertThat(call(get("/api/v1/cst/fx-revaluations").param("projectId", prj.toString()), fin, "FIN", 200).size()).isEqualTo(2)
        assertThat(call(get("/api/v1/cst/projects/$prj/fx-revaluations"), pm, "PM", 200).size()).isEqualTo(2)
        call(get("/api/v1/cst/projects/$prj/fx-revaluations"), actor(), "PM", 403)

        // KRW 계약 프로젝트를 지정하면 평가할 것이 없다
        val krwPrj = UUID.fromString(call(postJson("/api/v1/core/projects",
            "{\"name\":\"합성 국내\",\"serviceType\":\"PRECISE_DIAG\",\"clientId\":\"${createClient(actor(), "합성-" + UUID.randomUUID())}\"}"),
            pm, "PM", 201).get("id").asText())
        assertThat(resultOf(run("2032-01-31", krwPrj), krwPrj).get("status").asText()).isEqualTo("NOT_FOREIGN")

        // 평가 기록 · 원장은 고칠 수 없다
        assertThatThrownBy { jdbc.update("UPDATE cst.fx_revaluation SET note = 'x' WHERE project_id = ?", prj) }
            .hasMessageContaining("CST-409-040")
        assertThatThrownBy { jdbc.update("DELETE FROM cst.cost_ledger_entry WHERE project_id = ? AND cost_element::text = 'FX_REVAL'", prj) }
            .hasMessageContaining("CST-409-001")
    }

    @Test
    @DisplayName("FX 환산손익: 월 마감 → 말일 평가(직전 행 역분개 + 새 누계 재기록, 손실 = 양수 원가) · 마감 뒤 같은 날 재실행 멱등")
    fun periodCloseRevaluation() {
        fx("EUR", "2032-01-05", "1300")
        val prj = project()
        fx("EUR", "2032-01-30", "1350")
        run("2032-01-31", prj)
        fx("EUR", "2032-02-27", "1280")
        // 마감 체크리스트(HRQ 마감 · 대사 MATCHED)를 합성으로 채운다
        jdbc.queryForObject("SELECT cst.ensure_ledger_partition('203202')::text", String::class.java)
        jdbc.update("UPDATE cst.accounting_period SET hrq_closed_at = now() WHERE period_ym = '203202'")
        jdbc.update("INSERT INTO cst.manday_reconciliation(id, period_ym, source_event_id, source_hash, hrq_total_mandays, " +
            "cst_total_mandays, diff_mandays, status, detail) VALUES (gen_random_uuid(), '203202', gen_random_uuid(), ?, 0, 0, 0, " +
            "'MATCHED', '{}'::jsonb)", UUID.randomUUID().toString().replace("-", "").repeat(2))
        // 묶음 V: 월 마감은 평가 대상 통화에 말일 유효 환율이 없으면 409(CST-409-041). 이 시험의 EUR 는 2032-02-27 값이 있다.
        // 같은 DB 를 쓰는 다른 시험의 외화 계약(예: CstFxIntegrationTest USD 2031)도 2032-02 평가 대상이라, 실행 순서에 따라
        // 막히지 않게 그 통화의 마지막 환율을 말일로 복사한다(값은 같음). EUR 는 2일 전 값이 있어 복사하지 않는다
        assertThat(com.atomeng.erp.support.FxCloseRates.topUp(jdbc, "203202", fin)).doesNotContain("EUR")
        val admin = actor()
        try {
            closeAndCheck(prj, admin)
        } finally {
            // 다른 시험(요율 소급 검사 CST-02)이 미래 마감 월에 막히지 않게 다시 연다
            jdbc.update("UPDATE cst.accounting_period SET status = 'REOPENED', reopen_reason = '시험 정리(합성)' " +
                "WHERE period_ym = '203202' AND status = 'CLOSED'")
        }
    }

    private fun closeAndCheck(prj: UUID, admin: UUID) {
        val closed = call(postJson("/api/v1/cst/periods/203202:close", "{}"), admin, "ADMIN", 200)
        assertThat(closed.get("closed").asBoolean()).isTrue()
        val mine = closed.get("fxRevaluations").first { it.get("projectId").asText() == prj.toString() }
        assertThat(mine.get("status").asText()).isEqualTo("POSTED")
        // 2032-02-29(윤년 말일), 100,000.00 × 1,280 = 128,000,000 − 130,000,000 = −2,000,000, 직전 +5,000,000 → 변화 −7,000,000
        assertThat(mine.at("/revaluation/valuationDate").asText()).isEqualTo("2032-02-29")
        assertThat(mine.at("/revaluation/trigger").asText()).isEqualTo("PERIOD_CLOSE")
        assertThat(mine.at("/revaluation/differenceKrw").decimalValue()).isEqualByComparingTo("-2000000")
        assertThat(mine.at("/revaluation/deltaKrw").decimalValue()).isEqualByComparingTo("-7000000")
        assertThat(mine.at("/revaluation/reversedEntryId").isNull).isFalse()
        val rows = fxRows(prj)
        assertThat(rows.map { it["source_type"] }).containsExactly("ADJUST", "REVERSAL", "ADJUST")
        assertThat(rows.map { it["amount_krw"].toString() }).containsExactly("-5000000", "5000000", "2000000")
        assertThat(rows.map { it["period_ym"] }).containsExactly("203201", "203202", "203202")
        val prof = call(get("/api/v1/cst/projects/$prj/profitability"), actor(), "EXEC", 200)
        assertThat(prof.get("fxRevaluationKrw").decimalValue()).isEqualByComparingTo("-2000000")
        assertThat(prof.get("acKrw").decimalValue()).isEqualByComparingTo("1300000")
        // 마감 뒤 같은 평가일 다시 실행 = 멱등(마감 월에 쓰지 않음)
        assertThat(resultOf(run("2032-02-29", prj), prj).get("status").asText()).isEqualTo("UNCHANGED")
        assertThat(fxRows(prj)).hasSize(3)
    }
}
