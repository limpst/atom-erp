package com.atomeng.erp

import com.atomeng.common.events.DomainEvent
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.common.events.OutboxRelay
import com.atomeng.common.web.http.IfMatch
import com.atomeng.erp.fac.api.FacEvents
import com.atomeng.erp.sal.adapter.out.g2b.G2bApiClient
import com.atomeng.erp.sal.adapter.out.hrq.StubAssignmentFeasibilityAdapter
import com.atomeng.erp.sal.application.port.AssignmentFeasibilityPort
import com.atomeng.erp.sal.domain.DiscountPolicy
import com.atomeng.erp.support.IntegrationTestBase
import com.atomeng.erp.support.TestBeans.FakeAssignmentFeasibility
import com.fasterxml.jackson.databind.JsonNode
import com.github.tomakehurst.wiremock.client.WireMock
import com.github.tomakehurst.wiremock.client.WireMock.aResponse
import com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor
import com.github.tomakehurst.wiremock.client.WireMock.okJson
import com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo
import java.math.BigDecimal
import java.sql.Timestamp
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.LinkedHashMap
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.assertj.core.data.Offset
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.core.env.StandardEnvironment
import org.springframework.dao.DataAccessException
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.transaction.support.TransactionTemplate

/**
 * 01 SAL 통합 시험 (01-IMPL Step 1·4–6·8–10·12 일부) — 내장 PostgreSQL + 전체 컨텍스트, 나라장터는 WireMock(합성 응답).
 * 모든 데이터는 합성값. 규칙 · 기준 값은 ⚠️ 예시.
 */
class SalIntegrationTest : IntegrationTestBase() {

    @Autowired
    lateinit var relay: OutboxRelay

    @Autowired
    lateinit var outbox: OutboxPublisher

    @Autowired
    lateinit var tx: TransactionTemplate

    @Autowired
    lateinit var discountPolicy: DiscountPolicy

    @Autowired
    lateinit var feasibility: FakeAssignmentFeasibility

    lateinit var sales: UUID
    lateinit var lead: UUID
    lateinit var exec: UUID
    lateinit var admin: UUID

    @BeforeEach
    fun setUp() {
        clock.reset()
        jdbc.execute("TRUNCATE core.outbox_event, core.outbox_dead")
        sales = employee("영업")
        lead = employee("영업팀장")
        exec = employee("임원")
        admin = employee("경영지원")
        jdbc.update("INSERT INTO sal.sales_group_member(employee_id, group_code) VALUES (?, 'SALES_LEAD')", lead)
    }

    @AfterEach
    fun tearDown() {
        clock.reset()
    }

    // ------------------------------------------------------------------ helpers

    fun employee(name: String): UUID {
        val id = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO core.employee(id, emp_no, name, hire_date, created_by, updated_by) " +
                "VALUES (?, ?, ?, DATE '2024-01-01', ?, ?)",
            id, "S-" + id.toString().substring(0, 12), "합성" + name,
            id, id,
        )
        return id
    }

    fun post(url: String, body: Any, actor: UUID, roles: String): ResultActions {
        return mvc.perform(`as`(postJson(url, objectMapper.writeValueAsString(body)), actor, roles))
    }

    fun postIfMatch(url: String, body: Any, version: Long, actor: UUID, roles: String): ResultActions {
        return mvc.perform(
            `as`(
                postJson(url, objectMapper.writeValueAsString(body))
                    .header("If-Match", IfMatch.etagOf(version)),
                actor, roles,
            ),
        )
    }

    fun get(url: String, actor: UUID, roles: String): JsonNode {
        return json(mvc.perform(`as`(MockMvcRequestBuilders.get(url), actor, roles)).andExpect(status().isOk()).andReturn())
    }

    /** SALES 담당 기회 → QUALIFYING → PROPOSING */
    fun proposingOpportunity(client: UUID, serviceType: String): UUID {
        val o = json(
            post(
                "/api/v1/sal/opportunities",
                map(
                    "source", "INQUIRY", "clientId", client, "facilityId",
                    UUID.randomUUID(), "serviceType", serviceType, "title", "합성 정밀안전진단 문의", "ownerId", sales,
                ),
                sales, "SALES",
            ).andExpect(status().isCreated()).andReturn(),
        )
        val id = UUID.fromString(o.get("id").asText())
        var v = o.get("version").asLong()
        v = json(
            postIfMatch(
                "/api/v1/sal/opportunities/$id:move", map("toStage", "QUALIFYING"), v, sales,
                "SALES",
            ).andExpect(status().isOk()).andReturn(),
        ).get("version").asLong()
        postIfMatch("/api/v1/sal/opportunities/$id:move", map("toStage", "PROPOSING"), v, sales, "SALES")
            .andExpect(status().isOk()).andExpect(jsonPath("$.stage").value("PROPOSING"))
        return id
    }

    fun createEstimate(opp: UUID, discount: String, actor: UUID, roles: String): JsonNode {
        return json(
            post(
                "/api/v1/sal/opportunities/$opp/estimates",
                feeRequest(
                    "2026-10-15",
                    BigDecimal(discount),
                ),
                actor, roles,
            ).andExpect(status().isCreated()).andReturn(),
        )
    }

    fun issue(estimateId: UUID, actor: UUID, roles: String): JsonNode {
        return json(
            post("/api/v1/sal/estimates/$estimateId:issue", java.util.Map.of<String, Any>(), actor, roles)
                .andExpect(status().isOk()).andReturn(),
        )
    }

    fun events(type: String): List<JsonNode> {
        val payloads: List<String> = jdbc.queryForList(
            "SELECT payload::text FROM core.outbox_event WHERE event_type = ? " +
                "ORDER BY occurred_at, id",
            String::class.java, type,
        )
        val out: MutableList<JsonNode> = java.util.ArrayList()
        for (p in payloads) {
            out.add(objectMapper.readTree(p))
        }
        return out
    }

    fun publish(e: DomainEvent) {
        tx.executeWithoutResult { outbox.publish(e) }
    }

    /** 테스트 전용 PTL 이벤트(스텁 계약과 같은 필드) */
    @JvmRecord
    data class PtlRequest(
        val serviceRequestId: UUID,
        val clientId: UUID?,
        val facilityId: UUID?,
        val requestType: String,
        val message: String,
    ) : DomainEvent {
        override fun eventType(): String {
            return "ptl.service-request.submitted"
        }

        override fun aggregateType(): String {
            return "ServiceRequest"
        }

        override fun aggregateId(): UUID {
            return serviceRequestId
        }
    }

    // ------------------------------------------------------------------ 규칙 · 설정

    @Test
    @DisplayName("시드 규칙 본문 = 골든 픽스처(fee-rule-2025/2026 · qual) JSON 동일, 할인 한도 설정 바인딩(SALES 0.05 · SALES_LEAD 0.10 · EXEC 0.49)")
    fun seedsAndConfig() {
        val rules = java.nio.file.Path.of(
            System.getProperty("atom.repo.root"),
            "modules/sal/src/test/resources/golden/rules",
        )
        for (e in java.util.Map.of("2025.1", "fee-rule-2025.json", "2026.1", "fee-rule-2026.json").entries) {
            val db = objectMapper.readTree(
                jdbc.queryForObject(
                    "SELECT body::text FROM sal.fee_rule_set WHERE rule_version = ?", String::class.java, e.key,
                ),
            )
            assertThat(db).`as`(e.key).isEqualTo(objectMapper.readTree(rules.resolve(e.value).toFile()))
        }
        assertThat(
            objectMapper.readTree(
                jdbc.queryForObject(
                    "SELECT body::text FROM sal.qual_criteria " +
                        "WHERE criteria_code = 'LOCAL_GOV_SERVICE_V2025'",
                    String::class.java,
                ),
            ),
        )
            .isEqualTo(objectMapper.readTree(rules.resolve("qual-local-gov-v2025.json").toFile()))
        assertThat(discountPolicy.limits()).containsOnlyKeys("SALES", "SALES_LEAD", "EXEC")
        assertThat(discountPolicy.limitFor(java.util.Set.of("SALES", "SALES_LEAD"))).isEqualByComparingTo("0.10")
        assertThat(discountPolicy.execLimit()).isEqualByComparingTo("0.49")
    }

    @Test
    @DisplayName("TC-SAL-010 · 011 · 012 · A8-5: 기준일 2025-12-31 → 2025.1 / 2026-01-01 → 2026.1(골든 G-09 · G-10 합계), 요율 · 면적 · 규칙 공백 422")
    fun feeCalculationApi() {
        val r25 = json(
            post("/api/v1/sal/fee-calculations", feeRequest("2025-12-31", null), sales, "SALES")
                .andExpect(status().isOk()).andReturn(),
        )
        val r26 = json(
            post("/api/v1/sal/fee-calculations", feeRequest("2026-01-01", null), sales, "SALES")
                .andExpect(status().isOk()).andReturn(),
        )
        assertThat(r25.get("ruleVersion").asText()).isEqualTo("2025.1")
        assertThat(r26.get("ruleVersion").asText()).isEqualTo("2026.1")
        assertThat(r25.get("subtotal").decimalValue()).isEqualByComparingTo("50069000") // G-09
        assertThat(r26.get("subtotal").decimalValue()).isEqualByComparingTo("51977000") // G-10
        assertThat(r25.get("lines").get(0).get("unitPrice").asLong())
            .isNotEqualTo(r26.get("lines").get(0).get("unitPrice").asLong())
        assertThat(r26.get("ruleRanges").get("overhead").get("max").decimalValue()).isEqualByComparingTo("1.2")
        assertThat(r26.get("explanations").toString()).contains("AGE 보정")

        val bad = feeRequest("2026-03-01", null)
        bad["overheadRate"] = 1.30
        post("/api/v1/sal/fee-calculations", bad, sales, "SALES").andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.code").value("SAL-422-002"))
        val huge = feeRequest("2026-03-01", null)
        huge["facility"] = map("facilityClass", "BUILDING", "grossAreaM2", 250000)
        post("/api/v1/sal/fee-calculations", huge, sales, "SALES").andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.code").value("SAL-422-005"))
        post("/api/v1/sal/fee-calculations", feeRequest("2024-06-30", null), sales, "SALES")
            .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("SAL-422-004"))
        // ENG 는 대가 산정 권한 없음
        post("/api/v1/sal/fee-calculations", feeRequest("2026-03-01", null), sales, "ENG")
            .andExpect(status().isForbidden())
    }

    // ------------------------------------------------------------------ 견적 · 할인 승인 (BR-SAL-006)

    @Test
    @DisplayName("TC-SAL-013 · 015 · 016: SALES 7% → PENDING_APPROVAL · 발송 차단 / SALES_LEAD :approve-discount 403 / EXEC 승인(If-Match) 후 :issue → ISSUED · approved_by · sal.estimate.issued")
    fun discountApprovalFlow() {
        val client = createClient(sales, "합성발주처-sal-" + UUID.randomUUID())
        val opp = proposingOpportunity(client, "PRECISE_DIAG")
        val v1 = createEstimate(opp, "0.07", sales, "SALES")
        val e1 = UUID.fromString(v1.get("id").asText())
        assertThat(v1.get("versionNo").asInt()).isEqualTo(1)
        assertThat(v1.get("estimateNo").asText()).matches("EST-\\d{4}-\\d{4}")
        assertThat(v1.get("subtotal").decimalValue()).isEqualByComparingTo("51977000") // 골든 G-10 과 같은 입력(2026 규칙)
        assertThat(v1.get("offerAmount").decimalValue()).isEqualByComparingTo("48338000") // 51,977,000 × 0.93 천원 절사
        assertThat(v1.get("vat").decimalValue()).isEqualByComparingTo("4833800")
        assertThat(v1.get("lines")).hasSize(5 * 4 + 1)

        // TC-SAL-013
        val pending = issue(e1, sales, "SALES")
        assertThat(pending.get("status").asText()).isEqualTo("PENDING_APPROVAL")
        assertThat(pending.get("discountLimit").decimalValue()).isEqualByComparingTo("0.05")
        post("/api/v1/sal/estimates/$e1:send", java.util.Map.of<String, Any>(), sales, "SALES")
            .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("SAL-422-007"))
        assertThat(events("sal.estimate.issued")).isEmpty()

        // TC-SAL-015: 영업팀장(SALES + SALES_LEAD 그룹)은 승인 권한 없음
        val ver = pending.get("version").asLong()
        postIfMatch("/api/v1/sal/estimates/$e1:approve-discount", map("decision", "APPROVE"), ver, lead, "SALES")
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CORE-403-001"))
        assertThat(get("/api/v1/sal/estimates/$e1", sales, "SALES").get("status").asText()).isEqualTo("PENDING_APPROVAL")

        // TC-SAL-016: If-Match 없음 428 · 불일치 412 → 맞으면 승인
        post("/api/v1/sal/estimates/$e1:approve-discount", map("decision", "APPROVE"), exec, "EXEC")
            .andExpect(status().`is`(428))
        postIfMatch("/api/v1/sal/estimates/$e1:approve-discount", map("decision", "APPROVE"), ver + 5, exec, "EXEC")
            .andExpect(status().isPreconditionFailed()).andExpect(jsonPath("$.code").value("CORE-412-001"))
        val approved = json(
            postIfMatch(
                "/api/v1/sal/estimates/$e1:approve-discount",
                map("decision", "APPROVE", "comment", "합성: 전략 고객"), ver, exec, "EXEC",
            )
                .andExpect(status().isOk()).andReturn(),
        )
        assertThat(approved.get("approvedBy").asText()).isEqualTo(exec.toString())
        assertThat(approved.get("status").asText()).isEqualTo("PENDING_APPROVAL")
        val issued = issue(e1, sales, "SALES")
        assertThat(issued.get("status").asText()).isEqualTo("ISSUED")
        assertThat(issued.get("approvedBy").asText()).isEqualTo(exec.toString())
        val ev = events("sal.estimate.issued")
        assertThat(ev).hasSize(1)
        assertThat(ev[0].get("offerAmount").decimalValue()).isEqualByComparingTo("48338000")
        assertThat(ev[0].get("version").asInt()).isEqualTo(1)

        // TC-SAL-014(API 경로 밖 직접 SQL): 발행 견적 금액 · 라인 수정 → 트리거 SAL-409-010
        assertThatThrownBy { jdbc.update("UPDATE sal.estimate SET offer_amount = offer_amount - 1 WHERE id = ?", e1) }
            .isInstanceOf(DataAccessException::class.java).hasMessageContaining("SAL-409-010")
        assertThatThrownBy { jdbc.update("UPDATE sal.estimate_line SET amount = 0 WHERE estimate_id = ?", e1) }
            .hasMessageContaining("SAL-409-010")

        // 발송 → 기회 NEGOTIATING, 새 버전(3%) → v1 SUPERSEDED · 금액 불변, v2 는 SALES 한도 안이라 바로 ISSUED
        post("/api/v1/sal/estimates/$e1:send", map("contacts", java.util.List.of("합성 담당자")), sales, "SALES")
            .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("SENT"))
        assertThat(get("/api/v1/sal/opportunities/$opp", sales, "SALES").get("stage").asText()).isEqualTo("NEGOTIATING")
        val v2 = createEstimate(opp, "0.03", sales, "SALES")
        assertThat(v2.get("versionNo").asInt()).isEqualTo(2)
        assertThat(v2.get("estimateNo").asText()).isEqualTo(v1.get("estimateNo").asText())
        val old = get("/api/v1/sal/estimates/$e1", sales, "SALES")
        assertThat(old.get("status").asText()).isEqualTo("SUPERSEDED")
        assertThat(old.get("offerAmount").decimalValue()).isEqualByComparingTo("48338000")
        assertThat(issue(UUID.fromString(v2.get("id").asText()), sales, "SALES").get("status").asText()).isEqualTo("ISSUED")
    }

    @Test
    @DisplayName("BR-SAL-006: SALES_LEAD 8% → 바로 ISSUED(10% 한도) · 12% → PENDING → EXEC REJECT → DRAFT / EXEC 한도 49% 초과(49.5%) 승인 422")
    fun leadLimitRejectAndExecCap() {
        val client = createClient(sales, "합성발주처-sal-" + UUID.randomUUID())
        val opp = proposingOpportunity(client, "PRECISE_DIAG")
        val e8 = createEstimate(opp, "0.08", lead, "SALES")
        assertThat(issue(UUID.fromString(e8.get("id").asText()), lead, "SALES").get("status").asText()).isEqualTo("ISSUED")
        assertThat(
            issue(UUID.fromString(createEstimate(opp, "0.08", sales, "SALES").get("id").asText()), sales, "SALES")
                .get("status").asText(),
        ).isEqualTo("PENDING_APPROVAL") // 같은 8% 도 SALES 는 승인 대기

        val e12 = createEstimate(opp, "0.12", lead, "SALES")
        val id12 = UUID.fromString(e12.get("id").asText())
        val p = issue(id12, lead, "SALES")
        assertThat(p.get("status").asText()).isEqualTo("PENDING_APPROVAL")
        val rejected = json(
            postIfMatch(
                "/api/v1/sal/estimates/$id12:approve-discount",
                map("decision", "REJECT", "comment", "합성: 할인 과다"), p.get("version").asLong(), exec, "EXEC",
            )
                .andExpect(status().isOk()).andReturn(),
        )
        assertThat(rejected.get("status").asText()).isEqualTo("DRAFT")
        assertThat(rejected.get("approvedBy").isNull()).isTrue()

        val e495 = createEstimate(opp, "0.495", sales, "SALES")
        val id495 = UUID.fromString(e495.get("id").asText())
        val p495 = issue(id495, sales, "SALES")
        postIfMatch(
            "/api/v1/sal/estimates/$id495:approve-discount", map("decision", "APPROVE"),
            p495.get("version").asLong(), exec, "EXEC",
        ).andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.code").value("SAL-422-006"))
        post(
            "/api/v1/sal/opportunities/$opp/estimates", feeRequest("2026-10-15", BigDecimal("0.5")), sales,
            "SALES",
        ).andExpect(status().isUnprocessableEntity())
    }

    // ------------------------------------------------------------------ 보안 검토 2026-10-19 회귀 시험

    @Test
    @DisplayName("SEC-SAL-01: EXEC A 승인 후 EXEC B 반려 → DRAFT · approved_by 해제, 다시 :issue 하면 ISSUED 가 아니라 PENDING_APPROVAL")
    fun rejectAfterApproveClearsApproval() {
        val exec2 = employee("임원2")
        val client = createClient(sales, "합성발주처-sal-" + UUID.randomUUID())
        val opp = proposingOpportunity(client, "PRECISE_DIAG")
        val id = UUID.fromString(createEstimate(opp, "0.07", sales, "SALES").get("id").asText())
        val p = issue(id, sales, "SALES")
        assertThat(p.get("status").asText()).isEqualTo("PENDING_APPROVAL")
        val approved = json(
            postIfMatch(
                "/api/v1/sal/estimates/$id:approve-discount",
                map("decision", "APPROVE"), p.get("version").asLong(), exec, "EXEC",
            ).andExpect(status().isOk()).andReturn(),
        )
        val rejected = json(
            postIfMatch(
                "/api/v1/sal/estimates/$id:approve-discount",
                map("decision", "REJECT", "comment", "합성: 재검토"), approved.get("version").asLong(), exec2, "EXEC",
            )
                .andExpect(status().isOk()).andReturn(),
        )
        assertThat(rejected.get("status").asText()).isEqualTo("DRAFT")
        assertThat(rejected.get("approvedBy").isNull()).isTrue()
        val again = issue(id, sales, "SALES")
        assertThat(again.get("status").asText()).isEqualTo("PENDING_APPROVAL")
        assertThat(events("sal.estimate.issued")).isEmpty()
    }

    @Test
    @DisplayName("SEC-SAL-02: 다른 영업 기회의 ACCEPTED 견적을 계약에 연결 → 422 SAL-422-001, 계약 0건")
    fun contractRejectsEstimateOfOtherOpportunity() {
        val a = wonWithAcceptedEstimate()
        val b = wonWithAcceptedEstimate()
        val offerB = get("/api/v1/sal/estimates/" + b[1], sales, "SALES").get("offerAmount").decimalValue()
        post("/api/v1/sal/contracts", contractBody(a[0], b[1], "PRIVATE_SECTOR", offerB), sales, "SALES")
            .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("SAL-422-001"))
        assertThat(jdbc.queryForObject("SELECT count(*) FROM sal.contract WHERE opportunity_id = ?", Int::class.java, a[0]))
            .isZero()
    }

    @Test
    @DisplayName("SEC-SAL-03: page=2147483647 → int 곱 오버플로(음수 OFFSET) 500 이 아니라 200 빈 목록")
    fun pagingOverflowIsNot500() {
        mvc.perform(`as`(MockMvcRequestBuilders.get("/api/v1/sal/opportunities?page=2147483647&size=500"), sales, "SALES"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.content").isEmpty())
        mvc.perform(`as`(MockMvcRequestBuilders.get("/api/v1/sal/bid-notices?page=2147483647&size=500"), sales, "SALES"))
            .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty())
    }

    // ------------------------------------------------------------------ 계약 → 프로젝트 → CST 실행예산 (TC-SAL-031 · 030 · 032, TC-CST-01)

    /** WON 기회 + ACCEPTED 견적 */
    fun wonWithAcceptedEstimate(): Array<UUID> {
        val client = createClient(sales, "합성발주처-sal-" + UUID.randomUUID())
        val opp = proposingOpportunity(client, "PRECISE_DIAG")
        val est = UUID.fromString(createEstimate(opp, "0.03", sales, "SALES").get("id").asText())
        issue(est, sales, "SALES")
        post("/api/v1/sal/estimates/$est:send", java.util.Map.of<String, Any>(), sales, "SALES").andExpect(status().isOk())
        post("/api/v1/sal/estimates/$est:accept", java.util.Map.of<String, Any>(), sales, "SALES").andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("ACCEPTED"))
        assertThat(get("/api/v1/sal/opportunities/$opp", sales, "SALES").get("stage").asText()).isEqualTo("WON")
        return arrayOf(opp, est, client)
    }

    fun contractBody(opp: UUID, est: UUID?, method: String, amount: Any?): MutableMap<String, Any?> {
        return map(
            "opportunityId", opp, "estimateId", est, "title", "합성 정밀안전진단 용역 계약", "contractMethod", method,
            "amount", amount, "signDate", "2026-10-19", "startDate", "2026-11-01", "endDate", "2027-02-28",
        )
    }

    @Test
    @DisplayName("TC-SAL-031 · TC-CST-01: 계약 등록 → EXEC 결재(ready-to-sign) → 서명 기록 → PRJ 채번 · 기회 CONTRACTED · sal.contract.signed → CST 실행예산 초안 1건(중복 수신 2종에도 1건)")
    fun contractToProjectAndBudget() {
        val w = wonWithAcceptedEstimate()
        val opp = w[0]
        val est = w[1]
        val offer = get("/api/v1/sal/estimates/$est", sales, "SALES").get("offerAmount").decimalValue()

        // TC-SAL-032: 수의계약 사유 누락 → DB CHECK → 422 / A8-8: 견적과 2% 차이 사유 누락 → 422
        post("/api/v1/sal/contracts", contractBody(opp, est, "PRIVATE_NEGOTIATED", offer), sales, "SALES")
            .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("SAL-422-011"))
        post(
            "/api/v1/sal/contracts", contractBody(opp, est, "PRIVATE_SECTOR", offer.multiply(BigDecimal("1.02"))),
            sales, "SALES",
        ).andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.code").value("SAL-422-012"))

        val c = json(
            post("/api/v1/sal/contracts", contractBody(opp, est, "PRIVATE_SECTOR", offer), sales, "SALES")
                .andExpect(status().isCreated()).andReturn(),
        )
        val cid = UUID.fromString(c.get("id").asText())
        assertThat(c.get("status").asText()).isEqualTo("DRAFT")
        assertThat(c.get("contractNo").asText()).startsWith("CTR-2026-")

        // 사내 결재: SALES 403, EXEC → PENDING + ready-to-sign 1회
        postIfMatch("/api/v1/sal/contracts/$cid:approve", java.util.Map.of<String, Any>(), c.get("version").asLong(), sales, "SALES")
            .andExpect(status().isForbidden())
        val pending = json(
            postIfMatch(
                "/api/v1/sal/contracts/$cid:approve",
                map("signers", java.util.List.of("합성 발주처 대표")), c.get("version").asLong(), exec, "EXEC",
            )
                .andExpect(status().isOk()).andReturn(),
        )
        assertThat(pending.get("status").asText()).isEqualTo("PENDING")
        val rts = events("sal.contract.ready-to-sign")
        assertThat(rts).hasSize(1)
        assertThat(rts[0].get("contractId").asText()).isEqualTo(cid.toString())
        assertThat(rts[0].get("signDeadline").asText()).isEqualTo("2026-11-02")
        assertThat(rts[0].get("signers").get(0).asText()).isEqualTo("합성 발주처 대표")

        // 고객 서명 기록 → 프로젝트 생성(같은 트랜잭션) · sal.contract.signed
        val signed = json(
            postIfMatch(
                "/api/v1/sal/contracts/$cid:sign", map("signedOn", "2026-10-19"),
                pending.get("version").asLong(), sales, "SALES",
            ).andExpect(status().isOk()).andReturn(),
        )
        assertThat(signed.get("status").asText()).isEqualTo("APPROVED")
        assertThat(signed.get("projectNo").asText()).matches("PRJ-2026-\\d{4}")
        val projectId = UUID.fromString(signed.get("projectId").asText())
        assertThat(jdbc.queryForObject("SELECT contract_id FROM core.project WHERE id = ?", UUID::class.java, projectId))
            .isEqualTo(cid)
        assertThat(
            jdbc.queryForObject(
                "SELECT contract_amount FROM core.project WHERE id = ?", BigDecimal::class.java,
                projectId,
            ),
        ).isEqualByComparingTo(offer)
        assertThat(get("/api/v1/sal/opportunities/$opp", sales, "SALES").get("stage").asText()).isEqualTo("CONTRACTED")
        val sig = events("sal.contract.signed")
        assertThat(sig).hasSize(1)
        assertThat(sig[0].get("projectId").asText()).isEqualTo(projectId.toString())
        assertThat(sig[0].get("estimateLines")).hasSize(21)
        assertThat(events("core.project.created")).hasSize(1)

        // CST 구독 → 실행예산 Rev.0 DRAFT (TC-CST-01)
        relay.pollOnce()
        assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM cst.budget_revision WHERE project_id = ?", Int::class.java,
                projectId,
            ),
        ).isEqualTo(1)
        val rev = jdbc.queryForMap("SELECT * FROM cst.budget_revision WHERE project_id = ?", projectId)
        assertThat(rev).containsEntry("status", "DRAFT").containsEntry("rev_no", 0)
        val estimateCost = jdbc.queryForObject(
            "SELECT direct_labor + direct_expense FROM sal.estimate WHERE id = ?",
            BigDecimal::class.java, est,
        )
        assertThat(rev["bac_krw"] as BigDecimal).isCloseTo(
            estimateCost,
            Offset.offset(
                BigDecimal("50"),
            ),
        ) // 라인 금액 = round(인·일 × 단가) — 견적 라인 절사와 원 단위 차이만
        assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM cst.budget_line WHERE revision_id = ?", Int::class.java,
                rev["id"],
            ),
        ).isEqualTo(21)
        assertThat(
            jdbc.queryForList(
                "SELECT code FROM cst.wbs_node WHERE project_id = ? ORDER BY sort_order",
                String::class.java, projectId,
            ),
        ).containsExactly(
            "10-DATA", "20-FIELD", "30-TEST", "40-ANALYSIS", "50-REPORT",
            "90-EXPENSE",
        )
        assertThat(
            jdbc.queryForObject(
                "SELECT sum(weight_pct) FROM cst.wbs_node WHERE project_id = ?", BigDecimal::class.java,
                projectId,
            ),
        ).isEqualByComparingTo("100")
        // 현장조사 WBS 는 FLD 조사 완료로 진척 100%(마일스톤) — 골든 패스 시험에서 드러난 누락 회귀
        assertThat(
            jdbc.queryForList(
                "SELECT code FROM cst.wbs_node WHERE project_id = ? AND milestone_event = " +
                    "'fld.survey.completed'",
                String::class.java, projectId,
            ),
        ).containsExactly("20-FIELD")

        // 중복 수신 ① 같은 eventId 재전달(published_at 초기화) ② 새 eventId 같은 payload → 여전히 1건
        jdbc.update("UPDATE core.outbox_event SET published_at = NULL WHERE event_type = 'sal.contract.signed'")
        val now = Timestamp.from(clock.instant())
        jdbc.update(
            """
            INSERT INTO core.outbox_event(id, aggregate_type, aggregate_id, event_type, event_version, payload, headers,
                                          occurred_at, next_attempt_at)
            SELECT gen_random_uuid(), aggregate_type, aggregate_id, event_type, event_version, payload, headers, ?, ?
              FROM core.outbox_event WHERE event_type = 'sal.contract.signed'""".trimIndent(),
            now, now,
        )
        relay.pollOnce()
        assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM cst.budget_revision WHERE project_id = ?", Int::class.java,
                projectId,
            ),
        ).isEqualTo(1)
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core.outbox_dead", Int::class.java)).isZero()
        // 서명 완료 계약은 다시 서명 불가
        postIfMatch("/api/v1/sal/contracts/$cid:sign", java.util.Map.of<String, Any>(), signed.get("version").asLong(), sales, "SALES")
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SAL-409-005"))
    }

    @Test
    @DisplayName("TC-SAL-030: 서명 기록 시 기술자 투입 중복 → 409 SAL-409-003, 프로젝트 · sal.contract.signed 0건, 계약 PENDING 유지")
    fun assignmentConflictRollsBack() {
        val w = wonWithAcceptedEstimate()
        val offer = get("/api/v1/sal/estimates/" + w[1], sales, "SALES").get("offerAmount").decimalValue()
        val c = json(
            post("/api/v1/sal/contracts", contractBody(w[0], w[1], "PRIVATE_SECTOR", offer), sales, "SALES")
                .andExpect(status().isCreated()).andReturn(),
        )
        val cid = UUID.fromString(c.get("id").asText())
        val pending = json(
            postIfMatch(
                "/api/v1/sal/contracts/$cid:approve", java.util.Map.of<String, Any>(),
                c.get("version").asLong(), exec, "EXEC",
            ).andExpect(status().isOk()).andReturn(),
        )
        feasibility.markConflict(cid)
        postIfMatch("/api/v1/sal/contracts/$cid:sign", java.util.Map.of<String, Any>(), pending.get("version").asLong(), sales, "SALES")
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SAL-409-003"))
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core.project WHERE contract_id = ?", Int::class.java, cid)).isZero()
        assertThat(events("sal.contract.signed")).isEmpty()
        assertThat(get("/api/v1/sal/contracts/$cid", sales, "SALES").get("status").asText()).isEqualTo("PENDING")
    }

    // ------------------------------------------------------------------ 구독: 점검 도래 · 포털 (BR-SAL-007)

    @Test
    @DisplayName("TC-SAL-020: fac.inspection.due-approaching 중복(같은 eventId 재전달 + D-90 새 이벤트) → 기회 1건 · 이후는 활동, processed_event 멱등")
    fun dueApproachingLeadIdempotent() {
        val building = UUID.randomUUID()
        val due = LocalDate.of(2027, 5, 1)
        publish(FacEvents.InspectionDueApproaching(building, "PRECISE_INSP", due, 180, "$building:PRECISE_INSP:180"))
        relay.pollOnce()
        val opps: List<Map<String, Any?>> = jdbc.queryForList("SELECT * FROM sal.opportunity WHERE facility_id = ?", building)
        assertThat(opps).hasSize(1)
        assertThat(opps[0]).containsEntry("source", "DUE_SOON").containsEntry("stage", "LEAD")
            .containsEntry("due_inspection_type", "PRECISE_INSP").containsEntry("service_type", "PRECISE_INSP")
        val eventId = jdbc.queryForObject(
            "SELECT id FROM core.outbox_event WHERE event_type = " +
                "'fac.inspection.due-approaching' AND aggregate_id = ?",
            UUID::class.java, building,
        )
        jdbc.update("UPDATE core.outbox_event SET published_at = NULL WHERE id = ?", eventId)
        relay.pollOnce()
        assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM core.processed_event WHERE consumer = 'sal.due-soon-lead' " +
                    "AND event_id = ?",
                Int::class.java, eventId,
            ),
        ).isEqualTo(1)
        publish(FacEvents.InspectionDueApproaching(building, "PRECISE_INSP", due, 90, "$building:PRECISE_INSP:90"))
        relay.pollOnce()
        assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM sal.opportunity WHERE facility_id = ?", Int::class.java,
                building,
            ),
        ).isEqualTo(1)
        assertThat(
            jdbc.queryForList(
                "SELECT summary FROM sal.activity WHERE opportunity_id = ?", String::class.java,
                opps[0]["id"],
            ),
        ).containsExactly("점검 도래 D-90 (PRECISE_INSP, 2027-05-01)")
    }

    @Test
    @DisplayName("ptl.service-request.submitted(스텁 계약) → PORTAL 리드, 같은 요청 2회(다른 eventId) → 1건")
    fun portalRequestLead() {
        val req = UUID.randomUUID()
        publish(PtlRequest(req, null, UUID.randomUUID(), "PRECISE_INSP", "합성: 점검 견적 요청"))
        publish(PtlRequest(req, null, null, "PRECISE_INSP", "합성: 같은 요청 재전송"))
        relay.pollOnce()
        assertThat(
            jdbc.queryForList(
                "SELECT title FROM sal.opportunity WHERE source = 'PORTAL' AND source_ref = ?",
                String::class.java, req.toString(),
            ),
        ).containsExactly("포털 요청: 합성: 점검 견적 요청")
    }

    // ------------------------------------------------------------------ 적격심사 · 실적 (BR-SAL-014)

    @Test
    @DisplayName("TC-SAL-041: 실적 이관 cert_no 중복(배치 안 · DB) 거부 리포트, 공동도급 40% 실적은 금액 × 0.4 로 수행능력 반영(performance_record 만)")
    fun performanceImportAndSimulation() {
        val svc = "PD" + UUID.randomUUID().toString().substring(0, 8)
        val p = "CERT-" + UUID.randomUUID().toString().substring(0, 8) + "-"
        val rows = java.util.List.of(
            map(
                "certNo", p + "A", "serviceType", svc, "clientName", "합성시", "amountKrw", 100000000,
                "startDate", "2025-01-02", "endDate", "2025-06-30",
            ),
            map(
                "certNo", p + "B", "serviceType", svc, "clientName", "합성공단", "amountKrw", 200000000,
                "jointShare", 40, "startDate", "2024-03-01", "endDate", "2024-12-31",
            ),
            map(
                "certNo", p + "A", "serviceType", svc, "clientName", "합성시", "amountKrw", 100000000,
                "startDate", "2025-01-02", "endDate", "2025-06-30",
            ),
            map(
                "certNo", p + "OLD", "serviceType", svc, "clientName", "합성구", "amountKrw", 900000000,
                "startDate", "2019-01-01", "endDate", "2019-12-31",
            ),
            map(
                "certNo", p + "X", "serviceType", "OTHER_SVC", "clientName", "합성군", "amountKrw", 500000000,
                "startDate", "2025-01-01", "endDate", "2025-03-31",
            ),
        )
        val rep = json(
            post("/api/v1/sal/performance-records:import", map("rows", rows), admin, "ADMIN")
                .andExpect(status().isOk()).andReturn(),
        )
        assertThat(rep.get("inserted").asInt()).isEqualTo(4)
        assertThat(rep.get("rejected").toString()).contains(p + "A").contains("DUPLICATE_IN_BATCH")
        val rep2 = json(
            post(
                "/api/v1/sal/performance-records:import", map("rows", java.util.List.of(rows[1])), admin,
                "ADMIN",
            ).andExpect(status().isOk()).andReturn(),
        )
        assertThat(rep2.get("inserted").asInt()).isZero()
        assertThat(rep2.get("rejected").get(0).get("reason").asText()).isEqualTo("DUPLICATE_CERT_NO")

        val o = json(
            post(
                "/api/v1/sal/opportunities",
                map(
                    "source", "G2B", "serviceType", svc, "title",
                    "합성 공고 기회", "ownerId", sales,
                ),
                sales, "SALES",
            ).andExpect(status().isCreated()).andReturn(),
        )
        val sim = json(
            post(
                "/api/v1/sal/opportunities/" + o.get("id").asText() + "/simulations",
                map(
                    "noticeDate", "2026-10-12", "estPrice", 182000000, "bidRates", java.util.List.of(0.877, 0.882, 0.9),
                    "engineersQualified", 6, "engineersRequired", 5, "creditGrade", "BBB0",
                ),
                sales, "SALES",
            )
                .andExpect(status().isOk()).andReturn(),
        )
        // 100,000,000 + 200,000,000 × 0.4 = 180,000,000 (2019 실적 · 다른 용역 제외) → 비율 0.989 → 13.2
        assertThat(sim.get("inputs").get("similarAmount").decimalValue()).isEqualByComparingTo("180000000")
        assertThat(sim.get("inputs").get("performanceRecords")).hasSize(2)
        assertThat(sim.get("inputs").get("performanceSource").asText()).isEqualTo("sal.performance_record")
        assertThat(sim.get("capability").get("total").decimalValue()).isEqualByComparingTo("41.2")
        assertThat(sim.get("scenarios").get(0).get("belowLowerLimit").asBoolean()).isTrue()
        assertThat(sim.get("scenarios").get(1).get("total").decimalValue()).isEqualByComparingTo("95.8")
        assertThat(sim.get("recommendedBidRate").decimalValue()).isEqualByComparingTo("0.882")
        assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM sal.qual_simulation WHERE opportunity_id = ?::uuid",
                Int::class.java, o.get("id").asText(),
            ),
        ).isEqualTo(1)
    }

    // ------------------------------------------------------------------ 나라장터 수집 (BR-SAL-001 · 013)

    fun stubG2b(body: String) {
        PUBLIC_API.stubFor(WireMock.get(urlPathEqualTo(G2B_OP)).willReturn(okJson(body)))
    }

    fun collectNow(): JsonNode {
        return json(
            post("/api/v1/sal/bid-notices:collect-now", java.util.Map.of<String, Any>(), admin, "ADMIN").andExpect(status().isOk())
                .andReturn(),
        )
    }

    @Test
    @DisplayName("TC-SAL-001 · 002 · A8-3: 같은 응답 2회 → 1행 · updated_at 불변 / 정정(001차) → 000차 SUPERSEDED · 기회 기준변경 / 취소공고 → 기회 DROPPED")
    fun collectUpsertSupersedeCancel() {
        val bidNo = "R26BK" + String.format("%08d", (Math.random() * 1e8).toInt())
        stubG2b(g2bPage(g2bItem(bidNo, "000", "등록공고", "182000000")))
        val r1 = collectNow()
        assertThat(r1.get("success").asBoolean()).isTrue()
        assertThat(r1.get("inserted").asInt()).isEqualTo(1)
        val n0 = jdbc.queryForObject("SELECT id FROM sal.bid_notice WHERE bid_no = ? AND bid_seq = '000'", UUID::class.java, bidNo)
        val before = jdbc.queryForObject("SELECT updated_at FROM sal.bid_notice WHERE id = ?", Timestamp::class.java, n0)
        assertThat(events("sal.bid-notice.collected")).hasSize(1)
        clock.advance(Duration.ofMinutes(30))
        val r2 = collectNow()
        assertThat(r2.get("upserted").asInt()).isZero()
        assertThat(jdbc.queryForObject("SELECT count(*) FROM sal.bid_notice WHERE bid_no = ?", Int::class.java, bidNo)).isEqualTo(1)
        assertThat(jdbc.queryForObject("SELECT updated_at FROM sal.bid_notice WHERE id = ?", Timestamp::class.java, n0))
            .isEqualTo(before)

        val opp = json(
            post(
                "/api/v1/sal/opportunities",
                map(
                    "source", "G2B", "bidNoticeId", n0, "serviceType",
                    "PRECISE_DIAG", "title", "합성 공고 기회",
                ),
                sales, "SALES",
            ).andExpect(status().isCreated()).andReturn(),
        )
        assertThat(jdbc.queryForObject("SELECT status FROM sal.bid_notice WHERE id = ?", String::class.java, n0))
            .isEqualTo("CONVERTED")

        stubG2b(g2bPage(g2bItem(bidNo, "001", "정정공고", "190000000")))
        clock.advance(Duration.ofMinutes(30))
        assertThat(collectNow().get("inserted").asInt()).isEqualTo(1)
        val n1 = jdbc.queryForObject("SELECT id FROM sal.bid_notice WHERE bid_no = ? AND bid_seq = '001'", UUID::class.java, bidNo)
        val old = jdbc.queryForMap("SELECT status, superseded_by FROM sal.bid_notice WHERE id = ?", n0)
        assertThat(old).containsEntry("status", "SUPERSEDED").containsEntry("superseded_by", n1)
        val o2 = get("/api/v1/sal/opportunities/" + opp.get("id").asText(), sales, "SALES")
        assertThat(o2.get("criteriaChanged").asBoolean()).isTrue()
        assertThat(o2.get("bidNoticeId").asText()).isEqualTo(n1.toString())

        stubG2b(g2bPage(g2bItem(bidNo, "002", "취소공고", "190000000")))
        clock.advance(Duration.ofMinutes(30))
        collectNow()
        assertThat(get("/api/v1/sal/opportunities/" + opp.get("id").asText(), sales, "SALES").get("stage").asText())
            .isEqualTo("DROPPED")
        assertThat(
            jdbc.queryForObject(
                "SELECT status FROM sal.bid_notice WHERE bid_no = ? AND bid_seq = '002'",
                String::class.java, bidNo,
            ),
        ).isEqualTo("CANCELLED")
        assertThat(get("/api/v1/sal/bid-notices?q=" + bidNo.substring(0, 5), sales, "SALES").isArray()).isTrue()
    }

    @Test
    @DisplayName("TC-SAL-004 · TC-SAL-003(부분): 성공 → 실패(500 ×3, collect_log success=false) → 다음 실행 구간 시작 = 마지막 성공 range_to − 10분(KST 파라미터), 실패 구간 누락 0")
    fun collectWindowBackfillsAfterFailure() {
        stubG2b(g2bPage())
        val ok = collectNow()
        assertThat(ok.get("success").asBoolean()).isTrue()
        val lastTo = jdbc.queryForObject(
            "SELECT range_to FROM sal.collect_log WHERE id = ?", Timestamp::class.java,
            ok.get("logId").asLong(),
        )!!.toInstant().atOffset(ZoneOffset.UTC)

        PUBLIC_API.stubFor(WireMock.get(urlPathEqualTo(G2B_OP)).willReturn(aResponse().withStatus(500)))
        clock.advance(Duration.ofMinutes(30))
        val before = PUBLIC_API.findAll(getRequestedFor(urlPathEqualTo(G2B_OP))).size
        val fail = collectNow()
        assertThat(fail.get("success").asBoolean()).isFalse()
        assertThat(fail.get("error").asText()).isEqualTo("HTTP_5XX")
        assertThat(PUBLIC_API.findAll(getRequestedFor(urlPathEqualTo(G2B_OP))).size - before).isEqualTo(3)
        val failRow = jdbc.queryForMap(
            "SELECT success, range_from FROM sal.collect_log WHERE id = ?",
            fail.get("logId").asLong(),
        )
        assertThat(failRow["success"]).isEqualTo(false)
        assertThat((failRow["range_from"] as Timestamp).toInstant()).isEqualTo(lastTo.minusMinutes(10).toInstant())

        stubG2b(g2bPage())
        clock.advance(Duration.ofMinutes(30))
        val next = collectNow()
        assertThat(next.get("success").asBoolean()).isTrue()
        val nextFrom = jdbc.queryForObject(
            "SELECT range_from FROM sal.collect_log WHERE id = ?", Timestamp::class.java,
            next.get("logId").asLong(),
        )!!.toInstant()
        assertThat(nextFrom).isEqualTo(lastTo.minusMinutes(10).toInstant()) // 실패 구간 포함(백필)
        val reqs = PUBLIC_API.findAll(getRequestedFor(urlPathEqualTo(G2B_OP)))
        assertThat(reqs[reqs.size - 1].queryParameter("inqryBgnDt").firstValue())
            .isEqualTo(G2bApiClient.kst(lastTo.minusMinutes(10)))

        // 수동 백필은 BACKFILL 로 기록되고 정기 구간 기준이 되지 않음
        val bf = json(
            post(
                "/api/v1/sal/bid-notices:collect",
                map(
                    "from", "2026-10-01T00:00:00Z", "to",
                    "2026-10-02T00:00:00Z",
                ),
                admin, "ADMIN",
            ).andExpect(status().isOk()).andReturn(),
        )
        assertThat(bf.get("jobType").asText()).isEqualTo("BACKFILL")
        post(
            "/api/v1/sal/bid-notices:collect", map("from", "2026-10-01T00:00:00Z", "to", "2026-10-02T00:00:00Z"),
            sales, "SALES",
        ).andExpect(status().isForbidden())
    }

    // ------------------------------------------------------------------ 보안 검토 2026-10-19 정책 결정(권장안) 회귀

    @Test
    @DisplayName(
        "SAL-03: SALES 의 →BID_APPROVED 403 SAL-403-001 · EXEC :approve-bid 200, 수동 →WON 409 SAL-409-012, " +
            "영업 기회 계약에 estimateId 없음 422 SAL-422-013",
    )
    fun sal03StageControls() {
        val client = createClient(sales, "합성발주처-sal03-" + UUID.randomUUID())
        val o = json(
            post(
                "/api/v1/sal/opportunities",
                map(
                    "source", "G2B", "clientId", client, "serviceType",
                    "PRECISE_DIAG", "title", "합성 입찰 공고", "ownerId", sales,
                ),
                sales, "SALES",
            )
                .andExpect(status().isCreated()).andReturn(),
        )
        val bid = UUID.fromString(o.get("id").asText())
        var v = o.get("version").asLong()
        v = json(
            postIfMatch(
                "/api/v1/sal/opportunities/$bid:move", map("toStage", "QUALIFYING"), v, sales,
                "SALES",
            ).andExpect(status().isOk()).andReturn(),
        ).get("version").asLong()
        v = json(
            postIfMatch("/api/v1/sal/opportunities/$bid:move", map("toStage", "BIDDING"), v, sales, "SALES")
                .andExpect(status().isOk()).andReturn(),
        ).get("version").asLong()
        postIfMatch("/api/v1/sal/opportunities/$bid:move", map("toStage", "BID_APPROVED"), v, sales, "SALES")
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SAL-403-001"))
        postIfMatch("/api/v1/sal/opportunities/$bid:approve-bid", java.util.Map.of<String, Any>(), v, sales, "SALES")
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CORE-403-001"))
        postIfMatch("/api/v1/sal/opportunities/$bid:approve-bid", map("note", "합성 품의 승인"), v, exec, "EXEC")
            .andExpect(status().isOk()).andExpect(jsonPath("$.stage").value("BID_APPROVED"))

        // 수동 →WON 금지(견적 수락으로만)
        val opp = proposingOpportunity(client, "PRECISE_DIAG")
        var ov = get("/api/v1/sal/opportunities/$opp", sales, "SALES").get("version").asLong()
        ov = json(
            postIfMatch(
                "/api/v1/sal/opportunities/$opp:move", map("toStage", "NEGOTIATING"), ov, sales,
                "SALES",
            ).andExpect(status().isOk()).andReturn(),
        ).get("version").asLong()
        postIfMatch("/api/v1/sal/opportunities/$opp:move", map("toStage", "WON"), ov, sales, "SALES")
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SAL-409-012"))
        assertThat(get("/api/v1/sal/opportunities/$opp", sales, "SALES").get("stage").asText()).isEqualTo("NEGOTIATING")

        // 견적 수락으로 WON → 계약은 estimateId 필수
        val w = wonWithAcceptedEstimate()
        val offer = get("/api/v1/sal/estimates/" + w[1], sales, "SALES").get("offerAmount").decimalValue()
        val noEstimate = contractBody(w[0], null, "PRIVATE_SECTOR", offer)
        noEstimate.remove("estimateId")
        post("/api/v1/sal/contracts", noEstimate, sales, "SALES").andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.code").value("SAL-422-013"))
        post("/api/v1/sal/contracts", contractBody(w[0], w[1], "PRIVATE_SECTOR", offer), sales, "SALES")
            .andExpect(status().isCreated())
    }

    @Test
    @DisplayName(
        "SAL-05: PM 은 영업기회 · 장비 목록/단건/이력/활동 · 스캔 · 유효성 조회 200(ALL), 기회 이동 · 활동 추가 · " +
            "장비 등록/수정 403",
    )
    fun sal05PmReadsAllNoWrites() {
        val pm = employee("PM")
        val client = createClient(sales, "합성발주처-sal05-" + UUID.randomUUID())
        val opp = proposingOpportunity(client, "PRECISE_DIAG")
        mvc.perform(`as`(MockMvcRequestBuilders.get("/api/v1/sal/opportunities"), pm, "PM")).andExpect(status().isOk())
        val o = get("/api/v1/sal/opportunities/$opp", pm, "PM")
        get("/api/v1/sal/opportunities/$opp/history", pm, "PM")
        get("/api/v1/sal/opportunities/$opp/activities", pm, "PM")
        postIfMatch(
            "/api/v1/sal/opportunities/$opp:move", map("toStage", "NEGOTIATING"),
            o.get("version").asLong(), pm, "PM",
        ).andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("CORE-403-001"))
        post("/api/v1/sal/opportunities/$opp/activities", map("type", "NOTE", "summary", "합성 메모"), pm, "PM")
            .andExpect(status().isForbidden())

        post("/api/v1/eqp/equipment", map("typeCode", "MSR-CRK", "serialNo", "SYN-SAL05-" + UUID.randomUUID()), pm, "PM")
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CORE-403-001"))
        val eq = json(
            post(
                "/api/v1/eqp/equipment",
                map(
                    "typeCode", "MSR-CRK", "serialNo",
                    "SYN-SAL05-" + UUID.randomUUID(),
                ),
                admin, "ADMIN",
            ).andExpect(status().isCreated()).andReturn(),
        )
        val eqId = eq.get("id").asText()
        mvc.perform(`as`(MockMvcRequestBuilders.get("/api/v1/eqp/equipment?size=5"), pm, "PM")).andExpect(status().isOk())
        get("/api/v1/eqp/equipment/$eqId", pm, "PM")
        get("/api/v1/eqp/equipment/$eqId/validity", pm, "PM")
        mvc.perform(
            `as`(
                MockMvcRequestBuilders.patch("/api/v1/eqp/equipment/$eqId")
                    .contentType(MediaType.APPLICATION_JSON).content("{\"model\":\"x\"}")
                    .header("If-Match", "\"v0\""),
                pm, "PM",
            ),
        )
            .andExpect(status().isForbidden())
        val token = json(
            post("/api/v1/eqp/equipment/$eqId/labels", map("rotate", false), admin, "ADMIN")
                .andExpect(status().isOk()).andReturn(),
        ).get("token").asText()
        get("/api/v1/eqp/scan/$token", pm, "PM")
    }

    @Test
    @DisplayName(
        "SAL-06: 다중 역할(SALES+EXEC) 작성자는 본인 할인 승인 403 SAL-403-002 · 작성자 한도(EXEC 제외 5%) 적용, " +
            "EXEC 가 남의 7% 견적을 직접 발행해도 작성자 한도라 PENDING_APPROVAL → 다른 사람 승인 기록 후 ISSUED, " +
            "계약 작성자 본인 결재 403",
    )
    fun sal06AuthorBasedLimitAndSoD() {
        val dual = employee("영업임원")
        val client = createClient(sales, "합성발주처-sal06-" + UUID.randomUUID())
        val opp = proposingOpportunity(client, "PRECISE_DIAG")
        // (1) SALES+EXEC 작성 20% → 본인 발행해도 PENDING(작성자 한도 = SALES 5%), 본인 승인 403, 다른 EXEC 승인 → ISSUED
        val e20 = createEstimate(opp, "0.20", dual, "SALES,EXEC")
        assertThat(e20.get("authorDiscountLimit").decimalValue()).isEqualByComparingTo("0.05")
        val id20 = UUID.fromString(e20.get("id").asText())
        val p20 = issue(id20, dual, "SALES,EXEC")
        assertThat(p20.get("status").asText()).isEqualTo("PENDING_APPROVAL")
        postIfMatch(
            "/api/v1/sal/estimates/$id20:approve-discount", map("decision", "APPROVE"),
            p20.get("version").asLong(), dual, "SALES,EXEC",
        ).andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("SAL-403-002"))
        val ok20 = json(
            postIfMatch(
                "/api/v1/sal/estimates/$id20:approve-discount", map("decision", "APPROVE"),
                p20.get("version").asLong(), exec, "EXEC",
            ).andExpect(status().isOk()).andReturn(),
        )
        assertThat(ok20.get("approvedBy").asText()).isEqualTo(exec.toString())
        assertThat(issue(id20, dual, "SALES,EXEC").get("status").asText()).isEqualTo("ISSUED")

        // (2) SALES 작성 7% → EXEC 가 직접 :issue 해도 작성자 한도(5%) 기준 PENDING, 승인 기록 후에만 ISSUED
        val opp2 = proposingOpportunity(client, "PRECISE_DIAG")
        val id7 = UUID.fromString(createEstimate(opp2, "0.07", sales, "SALES").get("id").asText())
        val p7 = issue(id7, exec, "EXEC")
        assertThat(p7.get("status").asText()).isEqualTo("PENDING_APPROVAL")
        assertThat(p7.get("discountLimit").decimalValue()).isEqualByComparingTo("0.05")
        assertThat(events("sal.estimate.issued")).hasSize(1) // (1) 의 발행 1건만
        val a7 = json(
            postIfMatch(
                "/api/v1/sal/estimates/$id7:approve-discount", map("decision", "APPROVE"),
                p7.get("version").asLong(), exec, "EXEC",
            ).andExpect(status().isOk()).andReturn(),
        )
        val i7 = issue(id7, exec, "EXEC")
        assertThat(i7.get("status").asText()).isEqualTo("ISSUED")
        assertThat(i7.get("approvedBy").asText()).isEqualTo(exec.toString()).isNotEqualTo(i7.get("createdBy").asText())
        assertThat(a7.get("createdBy").asText()).isEqualTo(sales.toString())

        // (3) 계약: SALES+EXEC 가 등록한 계약을 본인이 결재 403, 다른 EXEC 200
        val w = wonWithAcceptedEstimate()
        val offer = get("/api/v1/sal/estimates/" + w[1], sales, "SALES").get("offerAmount").decimalValue()
        val c = json(
            post(
                "/api/v1/sal/contracts", contractBody(w[0], w[1], "PRIVATE_SECTOR", offer), dual,
                "SALES,EXEC",
            ).andExpect(status().isCreated()).andReturn(),
        )
        postIfMatch(
            "/api/v1/sal/contracts/" + c.get("id").asText() + ":approve", java.util.Map.of<String, Any>(), c.get("version").asLong(),
            dual, "SALES,EXEC",
        ).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SAL-403-002"))
        postIfMatch(
            "/api/v1/sal/contracts/" + c.get("id").asText() + ":approve", java.util.Map.of<String, Any>(), c.get("version").asLong(),
            exec, "EXEC",
        ).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PENDING"))
    }

    @Test
    @DisplayName("SAL-08: 운영 프로필(prod · production)에서 투입 가능성 검사 스텁 생성 → 기동 실패, 그 밖 프로필은 OK")
    fun sal08StubForbiddenInProd() {
        for (profile in java.util.List.of("prod", "production")) {
            val env = StandardEnvironment()
            env.setActiveProfiles(profile)
            assertThatThrownBy { StubAssignmentFeasibilityAdapter(env) }
                .isInstanceOf(IllegalStateException::class.java).hasMessageContaining("SAL-08")
        }
        val dev = StandardEnvironment()
        dev.setActiveProfiles("local-noauth")
        assertThat(
            StubAssignmentFeasibilityAdapter(dev)
                .check(AssignmentFeasibilityPort.Request(UUID.randomUUID(), null, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 12, 1),
                    java.util.List.of())).ok,
        ).isTrue()
    }

    companion object {
        const val G2B_OP = "/g2b/getBidPblancListInfoServc"

        @JvmStatic
        fun map(vararg kv: Any?): MutableMap<String, Any?> {
            val m: MutableMap<String, Any?> = LinkedHashMap()
            var i = 0
            while (i < kv.size) {
                m[kv[i] as String] = kv[i + 1]
                i += 2
            }
            return m
        }

        /** G-02 형 시설물(18,420㎡ · 1994 준공) */
        @JvmStatic
        fun facility(): MutableMap<String, Any?> {
            return map(
                "facilityClass", "BUILDING", "grossAreaM2", 18420, "structure", "RC", "basementFloors", 1,
                "floors", 8, "completionYear", 1994, "inUse", false,
            )
        }

        @JvmStatic
        fun feeRequest(asOf: String, discount: Any?): MutableMap<String, Any?> {
            return map(
                "asOfDate", asOf, "serviceType", "PRECISE_DIAG", "facility", facility(),
                "expenses", java.util.List.of(map("item", "TRAVEL", "quantity", 12, "unitPrice", 150000)),
                "discountRate", discount,
            )
        }

        @JvmStatic
        fun g2bPage(vararg items: String): String {
            return """
                {"response":{"header":{"resultCode":"00","resultMsg":"정상"},
                 "body":{"items":[%s],"numOfRows":100,"pageNo":1,"totalCount":%d}}}""".trimIndent().format(
                items.joinToString(","),
                items.size,
            )
        }

        @JvmStatic
        fun g2bItem(bidNo: String, seq: String, kind: String, price: String): String {
            return """
                {"bidNtceNo":"%s","bidNtceOrd":"%s","bidNtceNm":"합성시 청사 정밀안전진단 용역(%s)","ntceInsttNm":"합성시",
                 "ntceKindNm":"%s","presmptPrce":"%s","bidNtceDt":"2026-10-12 10:00:00","bidClseDt":"2026-10-26 18:00:00"}"""
                .trimIndent()
                .format(bidNo, seq, seq, kind, price)
        }
    }
}
