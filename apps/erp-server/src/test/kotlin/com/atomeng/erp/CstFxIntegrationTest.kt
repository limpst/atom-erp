package com.atomeng.erp

import com.atomeng.erp.support.IntegrationTestBase
import com.fasterxml.jackson.databind.JsonNode
import java.math.BigDecimal
import java.time.LocalDate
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
 * CST 다통화 원가 (Notion 설계 아이디어 H "해외 · 다국어 지원", 2026-12-03, V0067) — 환율 수동 입력 · 계약 통화 · 외화 원가 전기 ·
 * 수익성/EVM KRW · 원통화 두 벌. 환율 · 금액은 모두 합성 값. 다른 시험과 겹치지 않게 2031년 날짜와 시험마다 다른 통화를 쓴다.
 */
class CstFxIntegrationTest : IntegrationTestBase() {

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

    private fun putJson(url: String, body: String): MockHttpServletRequestBuilder =
        put(url).contentType(MediaType.APPLICATION_JSON).content(body)

    private fun fx(cur: String, date: String, rate: String, expect: Int = 201, supersedes: String? = null): JsonNode =
        call(postJson("/api/v1/cst/fx-rates", """{"currency":"$cur","rateDate":"$date","krwPerUnit":$rate,
            "source":"합성 · 수동 고시표 $date"${if (supersedes == null) "" else ",\"supersedes\":\"$supersedes\""}}"""),
            fin, "FIN", expect)

    private fun project(): UUID {
        val client = createClient(actor(), "합성 해외발주처-" + UUID.randomUUID())
        val p = call(postJson("/api/v1/core/projects",
            "{\"name\":\"합성 해외 진단\",\"serviceType\":\"PRECISE_DIAG\",\"clientId\":\"$client\"}"), pm, "PM", 201)
        val id = UUID.fromString(p.get("id").asText())
        jdbc.update("INSERT INTO core.employee(id, emp_no, name, hire_date, created_by, updated_by) VALUES " +
            "(?, ?, '합성PM', DATE '2020-01-01', ?, ?) ON CONFLICT (id) DO NOTHING", pm, "FX-" + pm.toString().substring(0, 13), pm, pm)
        jdbc.update("INSERT INTO core.project_member(project_id, employee_id, role_in_project, from_date, to_date) " +
            "VALUES (?, ?, 'RESP', DATE '2020-01-01', DATE '2099-12-31') ON CONFLICT DO NOTHING", id, pm)
        return id
    }

    @Test
    @DisplayName("FX: 환율 수동 입력(재무) · append-only 정정 · 기준일 적용(이전 마지막 · 같은 날은 늦게 넣은 값) · 권한 · 값 검사")
    fun fxRates() {
        assertThat(call(get("/api/v1/cst/currencies"), pm, "PM", 200).map { it.get("code").asText() })
            .contains("KRW", "USD", "VND", "KGS")
        call(get("/api/v1/cst/fx-rates/effective").param("currency", "KGS").param("date", "2031-01-01"), pm, "PM", 404)
            .let { assertThat(it.get("code").asText()).isEqualTo("CST-404-040") }
        val first = fx("KGS", "2031-01-10", "16.123456")
        assertThat(first.get("krwPerUnit").decimalValue()).isEqualByComparingTo("16.123456")
        val fixed = fx("KGS", "2031-01-10", "16.2", supersedes = first.get("id").asText())
        val eff = call(get("/api/v1/cst/fx-rates/effective").param("currency", "KGS").param("date", "2031-01-13"), pm, "PM", 200)
        assertThat(eff.get("id").asText()).isEqualTo(fixed.get("id").asText())
        assertThat(eff.get("staleDays").asLong()).isEqualTo(3)
        assertThat(call(get("/api/v1/cst/fx-rates").param("currency", "KGS"), pm, "PM", 200)
            .first { it.get("id").asText() == first.get("id").asText() }.get("superseded").asBoolean()).isTrue()
        // 권한 · 값 검사
        call(postJson("/api/v1/cst/fx-rates", "{\"currency\":\"KGS\",\"rateDate\":\"2031-01-11\",\"krwPerUnit\":16,\"source\":\"x\"}"),
            pm, "PM", 403)
        assertThat(fx("KRW", "2031-01-11", "1", 422).get("code").asText()).isEqualTo("CST-422-040")
        assertThat(fx("KGS", "2031-01-11", "16.1234567", 422).get("code").asText()).isEqualTo("CST-422-040")
        assertThat(fx("ZZZ", "2031-01-11", "1", 422).get("code").asText()).isEqualTo("CST-422-040")
        fx("KGS", "2030-12-31", "16", supersedes = first.get("id").asText(), expect = 422)   // 정정 대상은 같은 일자
        // DB 도 고칠 수 없다
        assertThatThrownBy { jdbc.update("UPDATE cst.fx_rate SET krw_per_unit = 1 WHERE id = ?::uuid", first.get("id").asText()) }
            .hasMessageContaining("CST-409-040")
    }

    @Test
    @DisplayName("FX: 계약 통화 USD(초안 · If-Match) → KRW 계약금액 = 원통화 × 환율 HALF_UP 1회, 외화 원가 VND 전기(멱등) → 두 벌 보기")
    fun contractForeignCostAndCurrencyView() {
        fx("USD", "2031-03-02", "1390.25")
        fx("VND", "2031-03-02", "0.054712")
        val prj = project()
        val rev = UUID.randomUUID()
        jdbc.update("INSERT INTO cst.budget_revision(id, project_id, rev_no, status, bac_krw, contract_amount_krw, created_by) " +
            "VALUES (?, ?, 0, 'DRAFT', 80000000, 100000000, ?)", rev, prj, fin)
        val url = "/api/v1/cst/projects/$prj/budget-revisions/$rev/contract-currency"
        // 소수 자릿수 초과(USD 2자리) 는 반올림하지 않고 거부
        call(putJson(url, "{\"currency\":\"USD\",\"amount\":71929.475,\"fxDate\":\"2031-03-05\"}").header("If-Match", "\"v0\""),
            pm, "PM", 422)
        call(putJson(url, "{\"currency\":\"USD\",\"amount\":71929.47}").header("If-Match", "\"v9\""), pm, "PM", 412)
        val b = call(putJson(url, "{\"currency\":\"USD\",\"amount\":71929.47,\"fxDate\":\"2031-03-05\"}")
            .header("If-Match", "\"v0\""), pm, "PM", 200)
        // 71,929.47 × 1,390.25 = 99,999,945.6675 → 99,999,946
        assertThat(b.get("contractAmountKrw").decimalValue()).isEqualByComparingTo("99999946")
        assertThat(b.get("contractCurrency").asText()).isEqualTo("USD")
        assertThat(b.get("contractAmountOrig").decimalValue()).isEqualByComparingTo("71929.47")
        assertThat(b.get("contractFxDate").asText()).isEqualTo("2031-03-02")
        assertThat(b.get("version").asLong()).isEqualTo(1)

        // 외화 원가(VND) — 재무, 멱등 sourceId
        val wbs = UUID.randomUUID()
        jdbc.update("INSERT INTO cst.wbs_node(id, project_id, code, name, weight_pct, sort_order) VALUES (?, ?, '10-FIELD', " +
            "'현장조사', 100, 10)", wbs, prj)
        jdbc.update("INSERT INTO cst.budget_line(id, revision_id, wbs_id, cost_element, qty, unit_cost_krw, planned_start, " +
            "planned_end) VALUES (gen_random_uuid(), ?, ?, 'SUBCONTRACT', 1, 80000000, DATE '2031-03-01', DATE '2031-06-30')", rev, wbs)
        val src = UUID.randomUUID()
        val body = """{"sourceId":"$src","wbsCode":"10-FIELD","costElement":"SUBCONTRACT","postingDate":"2031-03-10",
            "currency":"VND","origAmount":1000000,"memo":"합성 현지 외주"}"""
        val cost = call(postJson("/api/v1/cst/projects/$prj/ledger/foreign-costs", body), fin, "FIN", 201)
        assertThat(cost.get("posted").asBoolean()).isTrue()
        assertThat(cost.get("amountKrw").decimalValue()).isEqualByComparingTo("54712")
        assertThat(cost.at("/fx/rateDate").asText()).isEqualTo("2031-03-02")
        assertThat(call(postJson("/api/v1/cst/projects/$prj/ledger/foreign-costs", body), fin, "FIN", 200)
            .get("posted").asBoolean()).isFalse()
        call(postJson("/api/v1/cst/projects/$prj/ledger/foreign-costs", body), pm, "PM", 403)
        call(postJson("/api/v1/cst/projects/$prj/ledger/foreign-costs", body.replace("SUBCONTRACT", "LABOR")
            .replace("$src", UUID.randomUUID().toString())), fin, "FIN", 422)
        call(postJson("/api/v1/cst/projects/$prj/ledger/foreign-costs", body.replace("1000000", "1000000.5")
            .replace("$src", UUID.randomUUID().toString())), fin, "FIN", 422)
        val rows = call(get("/api/v1/cst/projects/$prj/ledger/currency"), actor(), "EXEC", 200)
        assertThat(rows.size()).isEqualTo(1)
        assertThat(rows.get(0).get("origCurrency").asText()).isEqualTo("VND")
        assertThat(rows.get(0).get("flags").toString()).contains("FX_MANUAL")
        assertThat(rows.get(0).at("/fx/source").asText()).contains("합성 · 수동")
        // 기존 원장 API 는 그대로(새 필드 없음)
        assertThat(call(get("/api/v1/cst/projects/$prj/ledger"), actor(), "EXEC", 200).get(0).has("origCurrency")).isFalse()

        // 승인 뒤 두 벌 보기 — 평가 환율이 바뀌면 원통화 AC · 환산 차이가 바뀐다
        jdbc.update("UPDATE cst.budget_revision SET status = 'APPROVED' WHERE id = ?", rev)
        fx("USD", "2031-03-20", "1400")
        val v = call(get("/api/v1/cst/projects/$prj/currency-view").param("asOf", "2031-03-21"), actor(), "EXEC", 200)
        assertThat(v.get("contractCurrency").asText()).isEqualTo("USD")
        assertThat(v.at("/valuationRate/krwPerUnit").decimalValue()).isEqualByComparingTo("1400")
        assertThat(v.at("/profitabilityKrw/contract").decimalValue()).isEqualByComparingTo("99999946")
        assertThat(v.at("/profitabilityKrw/ac").decimalValue()).isEqualByComparingTo("54712")
        assertThat(v.at("/profitabilityOrig/contract").decimalValue()).isEqualByComparingTo("71929.47")
        // 54,712 ÷ 1,400 = 39.08 USD
        assertThat(v.at("/profitabilityOrig/ac").decimalValue()).isEqualByComparingTo("39.08")
        assertThat(v.at("/profitabilityOrig/margin").decimalValue()).isEqualByComparingTo("71890.39")
        // 71,929.47 × 1,400 = 100,701,258 − 99,999,946 = 701,312
        assertThat(v.at("/contractRevaluation/differenceKrw").decimalValue()).isEqualByComparingTo("701312")
        assertThat(v.get("actualByCurrency").map { it.get("currency").asText() }).containsExactly("VND")
        assertThat(v.at("/actualByCurrency/0/origAmount").decimalValue()).isEqualByComparingTo("1000000")
        assertThat(v.at("/evm/krw/bac").decimalValue()).isEqualByComparingTo("80000000")
        assertThat(v.at("/evm/orig/bac").decimalValue()).isEqualByComparingTo("57142.86")   // 80,000,000 ÷ 1,400
        assertThat(v.at("/evm/krw/ac").decimalValue()).isEqualByComparingTo("54712")
        // 환율이 없는 날짜면 원통화 값 없이 경고
        val old = call(get("/api/v1/cst/projects/$prj/currency-view").param("asOf", "2031-03-01"), actor(), "EXEC", 200)
        assertThat(old.path("profitabilityOrig").isMissingNode).isTrue()
        assertThat(old.get("warnings").toString()).contains("환율이 없어")
        // 승인된 Baseline 은 계약 통화를 바꿀 수 없다
        call(putJson(url, "{\"currency\":\"KRW\",\"amount\":100000000}").header("If-Match", "\"v1\""), pm, "PM", 409)
    }

    @Test
    @DisplayName("FX: 기존 KRW 계산은 그대로 — 계약 통화 KRW 기본 · 두 벌 보기의 원통화 = KRW 값")
    fun krwDefaultUnchanged() {
        val prj = project()
        val rev = UUID.randomUUID()
        jdbc.update("INSERT INTO cst.budget_revision(id, project_id, rev_no, status, bac_krw, contract_amount_krw, created_by) " +
            "VALUES (?, ?, 0, 'APPROVED', 50000000, 60000000, ?)", rev, prj, fin)
        val prof = call(get("/api/v1/cst/projects/$prj/profitability"), actor(), "EXEC", 200)
        val v = call(get("/api/v1/cst/projects/$prj/currency-view").param("asOf", LocalDate.of(2031, 5, 1).toString()),
            actor(), "EXEC", 200)
        assertThat(v.get("contractCurrency").asText()).isEqualTo("KRW")
        assertThat(v.get("profitabilityOrig")).isEqualTo(v.get("profitabilityKrw"))
        assertThat(v.at("/profitabilityKrw/contract").decimalValue()).isEqualByComparingTo(prof.get("contractAmountKrw").decimalValue())
        assertThat(v.at("/profitabilityKrw/marginPct").decimalValue()).isEqualByComparingTo(BigDecimal("100.00"))
        val budgets = call(get("/api/v1/cst/projects/$prj/budget-revisions"), actor(), "EXEC", 200)
        assertThat(budgets.get(0).get("contractCurrency").asText()).isEqualTo("KRW")
        assertThat(budgets.get(0).get("contractAmountOrig").isNull).isTrue()
    }
}
