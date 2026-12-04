package com.atomeng.erp

import com.atomeng.erp.fac.api.FacEvents
import com.atomeng.erp.fac.application.CycleRecomputeService
import com.atomeng.erp.sal.application.DueAutoLeadService
import com.atomeng.erp.sal.application.OpportunityService
import com.atomeng.erp.support.IntegrationTestBase
import com.fasterxml.jackson.databind.JsonNode
import java.time.Duration
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

/**
 * 점검 주기 기반 자동 영업 (V0062, Notion 설계 차별화 C) — FAC 주기 엔진이 계산한 도래(fac::api FacDueOutlookApi) →
 * SAL 영업기회 자동 등록 · 근거 · 제외 · 멱등 · 설정 · 권한. 내장 PostgreSQL + 전체 컨텍스트, 합성 데이터만.
 * 다른 시험 클래스의 도래와 섞이지 않게 시계를 15년 뒤로 옮기고, 판정은 이 시험이 만든 시설물로만 확인한다.
 */
class SalDueAutoLeadIntegrationTest : IntegrationTestBase() {

    @Autowired
    lateinit var cycle: CycleRecomputeService

    @Autowired
    lateinit var service: DueAutoLeadService

    @Autowired
    lateinit var opportunities: OpportunityService

    lateinit var actor: UUID
    lateinit var client: UUID

    @BeforeEach
    fun setUp() {
        clock.reset()
        clock.advance(Duration.ofDays(365L * 15))
        actor = actor()
        client = createClient(actor, "(합성) 점검도래 고객 " + UUID.randomUUID().toString().substring(0, 6))
        jdbc.update("UPDATE sal.due_auto_lead_setting SET enabled = true, lookahead_months = 6, " +
            "inspection_types = '{REGULAR,DETAILED,PRECISION_DIAG,BMA_CHECK}' WHERE id = 1")
    }

    @AfterEach
    fun tearDown() {
        jdbc.update("UPDATE sal.due_auto_lead_setting SET enabled = true, lookahead_months = 6, " +
            "inspection_types = '{REGULAR,DETAILED,PRECISION_DIAG,BMA_CHECK}' WHERE id = 1")
        clock.reset()
    }

    // ------------------------------------------------------------------ helpers

    private fun today(): LocalDate = LocalDate.now(clock.withZone(ZoneId.of("Asia/Seoul")))

    /**
     * 시특법 2종 · 등급 B 시설물 + 정밀안전점검 수행 이력(자사) → FAC 주기 엔진 재계산(V0075 원문 대조 규칙 DET-B 36개월).
     * 정밀안전점검 도래일 = [detDue] (2026-08-28 부터 별표 3 비고 8 "완료한 달의 마지막 날" 기준).
     * 정기안전점검은 정밀점검이 갈음해 기준일이 같다(6개월 → 이미 지남).
     */
    /** 2종 B 정밀안전점검 도래일(V0075): 2026-08-28 이후 수행이면 수행한 달 말일 + 36개월의 말일, 그 전이면 수행일 + 36개월 */
    private fun detDue(performed: LocalDate): LocalDate =
        if (performed.isBefore(LocalDate.of(2026, 8, 28))) performed.plusMonths(36)
        else YearMonth.from(performed).plusMonths(36).atEndOfMonth()

    private fun detRuleCode(performed: LocalDate): String =
        if (performed.isBefore(LocalDate.of(2026, 8, 28))) "SITBEOP-CLASS2-DET-B-L2018" else "SITBEOP-CLASS2-DET-B-L2026"

    private fun building(name: String, performedOn: LocalDate, owner: UUID? = client): UUID {
        val site = UUID.randomUUID()
        val b = UUID.randomUUID()
        jdbc.update("INSERT INTO fac.site(id, name, owner_client_id, created_by, updated_by) VALUES (?, ?, ?, ?, ?)",
            site, "$name 부지", owner, actor, actor)
        jdbc.update("""
            INSERT INTO fac.building(id, site_id, name, dong_name, road_address, approval_date, status, data_source,
                                     created_by, updated_by)
            VALUES (?, ?, ?, '본동', '합성시 합성로 1', DATE '1995-06-30', 'CLASSIFIED', 'MANUAL', ?, ?)""".trimIndent(),
            b, site, name, actor, actor)
        jdbc.update("""
            INSERT INTO fac.legal_classification(id, building_id, sitbeop_class, bma_target, rule_ids, evidence,
                                                 confirmed_by)
            VALUES (?, ?, 'CLASS2', false, '{}', '{"note":"합성 근거"}'::jsonb, ?)""".trimIndent(),
            UUID.randomUUID(), b, actor)
        jdbc.update("""
            INSERT INTO fac.grade_history(id, building_id, grade, inspection_type, performed_on, performer, source,
                                          recorded_by)
            VALUES (?, ?, 'B', 'DETAILED', ?, 'ATOM', 'MIGRATION', ?)""".trimIndent(),
            UUID.randomUUID(), b, java.sql.Date.valueOf(performedOn), actor)
        cycle.recompute(b)
        return b
    }

    private fun call(b: org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder, role: String):
        ResultActions = mvc.perform(`as`(b, actor, role))

    private fun body(r: ResultActions): JsonNode = json(r.andReturn())

    private fun items(run: JsonNode, building: UUID): List<JsonNode> =
        run.get("items").filter { it.get("buildingId").asText() == building.toString() }

    private fun oppsOf(building: UUID): List<Map<String, Any?>> =
        jdbc.queryForList("SELECT * FROM sal.opportunity WHERE facility_id = ? AND deleted_at IS NULL", building)

    // ------------------------------------------------------------------ tests

    @Test
    @DisplayName("미리보기는 쓰지 않음 → 지금 실행: 6개월 안 도래만 LEAD 등록(발주처 연결 · 근거 저장), 다시 실행하면 중복 없음")
    fun registersDueWithinWindowWithEvidenceIdempotently() {
        val performed = today().plusDays(60).minusMonths(36)        // 정밀점검 도래 = 오늘 + 약 60일
        val near = building("합성 도래 청사", performed)
        val far = building("합성 먼 청사", today().plusMonths(9).minusMonths(36)) // 9개월 뒤 → 구간 밖
        val due = detDue(performed)

        val preview = body(call(post("/api/v1/sal/due-auto-lead:preview"), "SALES").andExpect(status().isOk()))
        assertThat(preview.get("dryRun").asBoolean()).isTrue()
        assertThat(items(preview, near).map { it.get("inspectionType").asText() + ":" + it.get("decision").asText() })
            .containsExactly("DETAILED:CREATE")
        assertThat(items(preview, far)).isEmpty()
        assertThat(oppsOf(near)).isEmpty()

        val run = body(call(post("/api/v1/sal/due-auto-lead:run"), "SALES").andExpect(status().isOk()))
        assertThat(run.get("dryRun").asBoolean()).isFalse()
        assertThat(run.get("windowTo").asText()).isEqualTo(today().plusMonths(6).toString())
        val item = items(run, near).single()
        assertThat(item.get("decision").asText()).isEqualTo("CREATE")
        assertThat(item.get("relation").asText()).isEqualTo("REPEAT")
        assertThat(item.get("reason").asText()).contains("정밀안전점검 도래 $due").contains("안전등급 B")
            .contains("주기 36개월").contains("자사 수행 1건")
        val opps = oppsOf(near)
        assertThat(opps).hasSize(1)
        assertThat(opps[0]).containsEntry("source", "DUE_SOON").containsEntry("stage", "LEAD")
            .containsEntry("client_id", client).containsEntry("due_inspection_type", "DETAILED")
            .containsEntry("service_type", "PRECISE_INSP")
        assertThat(oppsOf(far)).isEmpty()
        val oppId = opps[0]["id"] as UUID
        assertThat(jdbc.queryForObject("SELECT note FROM sal.opportunity_stage_history WHERE opportunity_id = ?",
            String::class.java, oppId)).startsWith("점검 도래 자동 등록 — ")

        // 출처 표시 · 필터 · 근거 보기
        call(get("/api/v1/sal/opportunities/$oppId"), "SALES").andExpect(status().isOk())
            .andExpect(jsonPath("$.autoLead").value(true))
        val autoList = body(call(get("/api/v1/sal/opportunities").param("autoLead", "true").param("size", "500"),
            "SALES").andExpect(status().isOk()))
        assertThat(autoList.get("content").map { it.get("id").asText() }).contains(oppId.toString())
        assertThat(autoList.get("content").all { it.get("autoLead").asBoolean() }).isTrue()
        val manualList = body(call(get("/api/v1/sal/opportunities").param("autoLead", "false").param("size", "500"),
            "SALES").andExpect(status().isOk()))
        assertThat(manualList.get("content").map { it.get("id").asText() }).doesNotContain(oppId.toString())
        val ev = body(call(get("/api/v1/sal/opportunities/$oppId/due-evidence"), "PM").andExpect(status().isOk()))
        assertThat(ev.get("origin").asText()).isEqualTo("CREATED")
        assertThat(ev.get("idempotencyKey").asText()).isEqualTo("$near:DETAILED:$due")
        assertThat(ev.get("dueDate").asText()).isEqualTo(due.toString())
        assertThat(ev.get("lastInspectedOn").asText()).isEqualTo(performed.toString())
        assertThat(ev.get("grade").asText()).isEqualTo("B")
        assertThat(ev.get("cycleMonths").asInt()).isEqualTo(36)
        assertThat(ev.get("ruleCode").asText()).isEqualTo(detRuleCode(performed))
        assertThat(ev.get("atomPerformedCount").asInt()).isEqualTo(1)
        assertThat(ev.get("clientId").asText()).isEqualTo(client.toString())
        // V0075: 규칙이 법령 원문과 대조된 행 — 근거에 조문 · 대조 여부 · 원문 URL, 사유 문장 끝에 대조 표시
        assertThat(ev.get("evidence").get("legalReference").asText()).contains("별표 3").doesNotContain("예시")
        assertThat(ev.get("evidence").get("ruleVerified").asBoolean()).isTrue()
        assertThat(ev.get("evidence").get("ruleSourceUrl").asText()).startsWith("https://www.law.go.kr/")
        assertThat(item.get("reason").asText()).endsWith(" · 주기 규칙 법령 원문 대조됨")

        // 다시 실행 → 같은 키는 SKIP_DUPLICATE, 기회 1건 그대로
        val again = body(call(post("/api/v1/sal/due-auto-lead:run"), "EXEC").andExpect(status().isOk()))
        assertThat(items(again, near).single().get("decision").asText()).isEqualTo("SKIP_DUPLICATE")
        assertThat(oppsOf(near)).hasSize(1)
        assertThat(jdbc.queryForObject("SELECT count(*) FROM sal.due_auto_lead WHERE building_id = ?", Int::class.java,
            near)).isEqualTo(1)
        // 근거 없는 기회 → 404
        val manual = body(call(post("/api/v1/sal/opportunities").contentType(MediaType.APPLICATION_JSON)
            .content("{\"source\":\"INQUIRY\",\"serviceType\":\"PRECISE_INSP\",\"title\":\"합성 문의\"}"), "SALES")
            .andExpect(status().isCreated()))
        call(get("/api/v1/sal/opportunities/" + manual.get("id").asText() + "/due-evidence"), "SALES")
            .andExpect(status().isNotFound())
        // 실행 기록
        val runs = body(call(get("/api/v1/sal/due-auto-lead/runs"), "AUDITOR").andExpect(status().isOk()))
        assertThat(runs.map { it.get("id").asText() }).contains(run.get("runId").asText(), again.get("runId").asText())
    }

    @Test
    @DisplayName("제외: 진행 중 영업기회 · 수주(WON) · FAC 도래 CONTRACTED · 대상 아닌 점검 종류")
    fun excludesOpenWonContractedAndTypes() {
        val base = today().plusDays(90).minusMonths(36)
        val withOpen = building("합성 진행중 청사", base)
        val withWon = building("합성 수주 청사", base)
        val contracted = building("합성 계약 청사", base)
        val typeOff = building("합성 종류 제외 청사", base)
        call(post("/api/v1/sal/opportunities").contentType(MediaType.APPLICATION_JSON)
            .content("{\"source\":\"INQUIRY\",\"facilityId\":\"$withOpen\",\"serviceType\":\"PRECISE_INSP\"," +
                "\"title\":\"합성 진행 중 기회\"}"), "SALES").andExpect(status().isCreated())
        val owner = UUID.randomUUID()
        jdbc.update("INSERT INTO core.employee(id, emp_no, name, hire_date, created_by, updated_by) " +
            "VALUES (?, ?, '합성영업', DATE '2024-01-01', ?, ?)", owner, "D-" + owner.toString().substring(0, 12), owner, owner)
        jdbc.update("""
            INSERT INTO sal.opportunity(id, opp_no, source, facility_id, service_type, title, stage, owner_id,
                                        created_by, updated_by)
            VALUES (?, ?, 'INQUIRY', ?, 'PRECISE_INSP', '합성 수주 기회', 'WON', ?, ?, ?)""".trimIndent(),
            UUID.randomUUID(), "OPP-T-" + owner.toString().substring(0, 8), withWon, owner, owner, owner)
        jdbc.update("UPDATE fac.inspection_due SET status = 'CONTRACTED' WHERE building_id = ? " +
            "AND inspection_type = 'DETAILED' AND status NOT IN ('DONE','LOST','CANCELLED')", contracted)

        val run = service.run("MANUAL", false)
        @Suppress("UNCHECKED_CAST")
        val items = run["items"] as List<Map<String, Any?>>
        fun decisionOf(b: UUID): String = items.single { it["buildingId"] == b }["decision"].toString()
        assertThat(decisionOf(withOpen)).isEqualTo("SKIP_OPEN")
        assertThat(decisionOf(withWon)).isEqualTo("SKIP_CONTRACTED")
        assertThat(decisionOf(contracted)).isEqualTo("SKIP_CONTRACTED")
        assertThat(oppsOf(withOpen)).hasSize(1)
        assertThat(oppsOf(withWon)).hasSize(1)
        assertThat(oppsOf(contracted)).isEmpty()
        // 대상 점검 종류에서 정밀안전점검을 빼면 SKIP_TYPE
        jdbc.update("UPDATE sal.due_auto_lead_setting SET inspection_types = '{REGULAR,PRECISION_DIAG}' WHERE id = 1")
        @Suppress("UNCHECKED_CAST")
        val typed = (service.run("MANUAL", true)["items"] as List<Map<String, Any?>>)
            .single { it["buildingId"] == typeOff }
        assertThat(typed["decision"].toString()).isEqualTo("SKIP_TYPE")
    }

    @Test
    @DisplayName("기존 D-180 이벤트 리드(고객 · 근거 없음)는 같은 키면 근거만 보강하고 발주처를 채운다 — 기회는 1건")
    fun enrichesExistingEventLead() {
        val performed = today().plusDays(150).minusMonths(36)
        val b = building("합성 보강 청사", performed)
        val due = detDue(performed)
        val leadId = opportunities.onDueApproaching(
            FacEvents.InspectionDueApproaching(b, "DETAILED", due, 180, "$b:DETAILED:$due:180"))
        assertThat(leadId).isNotNull()
        assertThat(oppsOf(b).single()["client_id"]).isNull()

        val run = service.run("MANUAL", false)
        @Suppress("UNCHECKED_CAST")
        val item = (run["items"] as List<Map<String, Any?>>).single { it["buildingId"] == b }
        assertThat(item["decision"].toString()).isEqualTo("ENRICH")
        assertThat(item["opportunityId"]).isEqualTo(leadId)
        val opp = oppsOf(b).single()
        assertThat(opp["id"]).isEqualTo(leadId)
        assertThat(opp["client_id"]).isEqualTo(client)
        assertThat(jdbc.queryForObject("SELECT origin FROM sal.due_auto_lead WHERE opportunity_id = ?", String::class.java,
            leadId)).isEqualTo("ENRICHED")
    }

    @Test
    @DisplayName("설정: 조회 SALES · 변경 EXEC(If-Match) · 꺼지면 수동 실행 409 SAL-409-013 · 정기 실행은 꺼짐 기록 · 범위 검증 · ENG 403")
    fun settingsAndPermissions() {
        val s = mvc.perform(`as`(get("/api/v1/sal/due-auto-lead/settings"), actor, "SALES"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.enabled").value(true))
            .andExpect(jsonPath("$.lookaheadMonths").value(6)).andReturn()
        val etag = s.response.getHeader("ETag")!!
        mvc.perform(`as`(get("/api/v1/sal/due-auto-lead/settings"), actor, "ENG")).andExpect(status().isForbidden())
        val off = "{\"enabled\":false,\"lookaheadMonths\":3,\"inspectionTypes\":[\"DETAILED\",\"PRECISION_DIAG\"]}"
        mvc.perform(`as`(put("/api/v1/sal/due-auto-lead/settings"), actor, "SALES").header("If-Match", etag)
            .contentType(MediaType.APPLICATION_JSON).content(off)).andExpect(status().isForbidden())
        mvc.perform(`as`(put("/api/v1/sal/due-auto-lead/settings"), actor, "EXEC").header("If-Match", "\"v999\"")
            .contentType(MediaType.APPLICATION_JSON).content(off)).andExpect(status().isPreconditionFailed())
        mvc.perform(`as`(put("/api/v1/sal/due-auto-lead/settings"), actor, "EXEC").header("If-Match", etag)
            .contentType(MediaType.APPLICATION_JSON).content("{\"lookaheadMonths\":30}")).andExpect(status().isUnprocessableEntity())
        mvc.perform(`as`(put("/api/v1/sal/due-auto-lead/settings"), actor, "EXEC").header("If-Match", etag)
            .contentType(MediaType.APPLICATION_JSON).content("{\"inspectionTypes\":[\"EMERGENCY\"]}"))
            .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("SAL-422-001"))
        mvc.perform(`as`(put("/api/v1/sal/due-auto-lead/settings"), actor, "EXEC").header("If-Match", etag)
            .contentType(MediaType.APPLICATION_JSON).content(off))
            .andExpect(status().isOk()).andExpect(jsonPath("$.enabled").value(false))
            .andExpect(jsonPath("$.lookaheadMonths").value(3))
            .andExpect(jsonPath("$.inspectionTypes[0]").value("DETAILED"))

        mvc.perform(`as`(post("/api/v1/sal/due-auto-lead:run"), actor, "SALES"))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SAL-409-013"))
        mvc.perform(`as`(post("/api/v1/sal/due-auto-lead:run"), actor, "PM")).andExpect(status().isForbidden())
        mvc.perform(`as`(post("/api/v1/sal/due-auto-lead:preview"), actor, "SALES"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.enabled").value(false))
            .andExpect(jsonPath("$.windowTo").value(today().plusMonths(3).toString()))
        val scheduled = service.run("SCHEDULE", false)
        assertThat(scheduled["enabled"]).isEqualTo(false)
        assertThat(scheduled["candidates"]).isEqualTo(0)
        assertThat(jdbc.queryForObject("SELECT trigger_type || ':' || enabled FROM sal.due_auto_lead_run WHERE id = ?",
            String::class.java, scheduled["runId"])).isEqualTo("SCHEDULE:false")
    }
}
