package com.atomeng.erp

import com.atomeng.common.web.http.IfMatch
import com.atomeng.erp.SalIntegrationTest.Companion.feeRequest
import com.atomeng.erp.SalIntegrationTest.Companion.map
import com.atomeng.erp.sal.application.port.AssignmentFeasibilityPort
import com.atomeng.erp.support.IntegrationTestBase
import com.atomeng.erp.support.TestBeans.FakeAssignmentFeasibility
import com.fasterxml.jackson.databind.JsonNode
import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.header
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

/**
 * 묶음 O — SAL 제안 기술자(plannedEngineers, V0078) · 계약 서명 차단(BR-SAL-011, 2026-12-03 사용자 결정 "등급 여력 부족이면 409").
 * 합성 직원 · 합성 고객만. 실제 HRQ 판정이 필요한 시험만 [FakeAssignmentFeasibility.useReal] 로 실제 어댑터를 쓴다.
 */
class SalPlannedEngineerIntegrationTest : IntegrationTestBase() {

    @Autowired
    lateinit var feasibility: FakeAssignmentFeasibility

    lateinit var sales: UUID
    lateinit var exec: UUID
    lateinit var pm: UUID

    @BeforeEach
    fun setUp() {
        clock.reset()
        feasibility.reset()
        sales = coreEmployee("영업")
        exec = coreEmployee("임원")
        pm = coreEmployee("책임")
    }

    @AfterEach
    fun tearDown() {
        feasibility.reset()
        clock.reset()
    }

    // ------------------------------------------------------------------ helpers

    fun coreEmployee(name: String): UUID {
        val id = UUID.randomUUID()
        jdbc.update("INSERT INTO core.employee(id, emp_no, name, hire_date, created_by, updated_by) VALUES (?, ?, ?, DATE '2020-01-01', ?, ?)",
            id, "PE-" + id.toString().substring(0, 12), "합성" + name, id, id)
        return id
    }

    /** HRQ 기술자(core + hrq + 등급 이력). 합성 값만 */
    fun engineer(grade: String, resignPlanned: LocalDate? = null): UUID {
        val id = coreEmployee("기술자")
        jdbc.update(
            """
            INSERT INTO hrq.employee(id, emp_no, name, field, employment_type, status, hired_on, resign_planned_on, created_by, updated_by)
            VALUES (?, ?, '합성 기술자', 'STRUCT', 'FULLTIME', ?, DATE '2020-01-01', ?, ?, ?)
            """.trimIndent(), id, "PE-" + id.toString().substring(0, 12), if (resignPlanned == null) "ACTIVE" else "RESIGN_PLANNED",
            resignPlanned, id, id,
        )
        jdbc.update("INSERT INTO hrq.grade_history(id, employee_id, grade, valid_from, created_by) VALUES (?, ?, ?, DATE '2020-01-01', ?)",
            UUID.randomUUID(), id, grade, id)
        return id
    }

    fun send(b: MockHttpServletRequestBuilder, body: Any?, actor: UUID, roles: String, version: Long? = null): ResultActions {
        var r = b.contentType(MediaType.APPLICATION_JSON)
        if (body != null) r = r.content(objectMapper.writeValueAsString(body))
        if (version != null) r = r.header("If-Match", IfMatch.etagOf(version))
        return mvc.perform(`as`(r, actor, roles))
    }

    fun post(url: String, body: Any?, actor: UUID, roles: String, version: Long? = null): ResultActions =
        send(MockMvcRequestBuilders.post(url), body ?: java.util.Map.of<String, Any>(), actor, roles, version)

    fun put(url: String, body: Any?, actor: UUID, roles: String, version: Long? = null): ResultActions =
        send(MockMvcRequestBuilders.put(url), body, actor, roles, version)

    fun get(url: String, actor: UUID, roles: String): JsonNode =
        json(mvc.perform(`as`(MockMvcRequestBuilders.get(url), actor, roles)).andExpect(status().isOk()).andReturn())

    fun ok(r: ResultActions): JsonNode = json(r.andExpect(status().isOk()).andReturn())

    /** WON 기회 + ACCEPTED 견적 → [opp, estimate] */
    fun wonWithAcceptedEstimate(): Array<UUID> {
        val client = createClient(sales, "합성발주처-pe-" + UUID.randomUUID())
        val o = json(post("/api/v1/sal/opportunities", map("source", "INQUIRY", "clientId", client, "facilityId", UUID.randomUUID(),
            "serviceType", "PRECISE_DIAG", "title", "합성 제안 기술자 기회", "ownerId", sales), sales, "SALES")
            .andExpect(status().isCreated()).andReturn())
        val opp = UUID.fromString(o.get("id").asText())
        var v = o.get("version").asLong()
        for (stage in listOf("QUALIFYING", "PROPOSING")) {
            v = ok(post("/api/v1/sal/opportunities/$opp:move", map("toStage", stage), sales, "SALES", v)).get("version").asLong()
        }
        val est = UUID.fromString(json(post("/api/v1/sal/opportunities/$opp/estimates", feeRequest("2026-10-15", BigDecimal("0.03")),
            sales, "SALES").andExpect(status().isCreated()).andReturn()).get("id").asText())
        for (action in listOf("issue", "send", "accept")) {
            ok(post("/api/v1/sal/estimates/$est:$action", null, sales, "SALES"))
        }
        return arrayOf(opp, est)
    }

    /** 계약 등록 → EXEC 결재 → PENDING 계약 [id, version] */
    fun pendingContract(opp: UUID, est: UUID): Pair<UUID, Long> {
        val offer = get("/api/v1/sal/estimates/$est", sales, "SALES").get("offerAmount").decimalValue()
        val c = json(post("/api/v1/sal/contracts", map("opportunityId", opp, "estimateId", est, "title", "합성 계약",
            "contractMethod", "PRIVATE_SECTOR", "amount", offer, "signDate", "2026-10-19", "startDate", FROM.toString(),
            "endDate", TO.toString()), sales, "SALES").andExpect(status().isCreated()).andReturn())
        val id = UUID.fromString(c.get("id").asText())
        val p = ok(post("/api/v1/sal/contracts/$id:approve", null, exec, "EXEC", c.get("version").asLong()))
        return id to p.get("version").asLong()
    }

    fun row(emp: UUID, role: String, grade: String, ratio: String, from: LocalDate? = null, to: LocalDate? = null): Map<String, Any?> =
        map("employeeId", emp, "role", role, "grade", grade, "ratio", BigDecimal(ratio), "fromDate", from?.toString(),
            "toDate", to?.toString(), "note", "합성")

    // ------------------------------------------------------------------ 시험

    @Test
    @DisplayName("묶음 O: 제안 기술자 GET(v0 · 빈 명단) → PUT(If-Match) v1 → 같은 v0 재전송 412 · If-Match 없음 428 · EXEC 쓰기 403 · PM 쓰기 200 · 책임 2명 · 같은 직원 · 투입률 2.0 · 직원 아님 422")
    fun planCrud() {
        val opp = wonWithAcceptedEstimate()[0]
        val url = "/api/v1/sal/opportunities/$opp/planned-engineers"
        mvc.perform(`as`(MockMvcRequestBuilders.get(url), sales, "SALES")).andExpect(status().isOk())
            .andExpect(header().string("ETag", "\"v0\"")).andExpect(jsonPath("$.engineers").isEmpty())
            .andExpect(jsonPath("$.locked").value(false))
        val a = engineer("MASTER")
        val b = engineer("SENIOR")
        val body = map("engineers", listOf(row(a, "RESPONSIBLE", "SPECIAL", "0.50"), row(b, "PARTICIPANT", "ADVANCED", "1.00")))

        put(url, body, sales, "SALES").andExpect(status().`is`(428))
        put(url, body, exec, "EXEC", 0).andExpect(status().isForbidden())
        val v1 = ok(put(url, body, sales, "SALES", 0))
        assertThat(v1.get("version").asLong()).isEqualTo(1)
        assertThat(v1.get("engineers").map { it.get("employeeId").asText() }).containsExactly(a.toString(), b.toString())
        assertThat(v1.get("engineers").get(0).get("seq").asInt()).isEqualTo(1)
        assertThat(v1.get("engineers").get(0).get("employeeName").asText()).isEqualTo("합성기술자")
        put(url, body, sales, "SALES", 0).andExpect(status().isPreconditionFailed())

        val twoResp = map("engineers", listOf(row(a, "RESPONSIBLE", "SPECIAL", "0.5"), row(b, "RESPONSIBLE", "ADVANCED", "0.5")))
        put(url, twoResp, sales, "SALES", 1).andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("SAL-422-001"))
        val dup = map("engineers", listOf(row(a, "PARTICIPANT", "SPECIAL", "0.5"), row(a, "PARTICIPANT", "SPECIAL", "0.5")))
        put(url, dup, sales, "SALES", 1).andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("SAL-422-001"))
        put(url, map("engineers", listOf(row(a, "PARTICIPANT", "SPECIAL", "2.0"))), sales, "SALES", 1)
            .andExpect(status().isUnprocessableEntity())
        put(url, map("engineers", listOf(row(UUID.randomUUID(), "PARTICIPANT", "SPECIAL", "0.5"))), sales, "SALES", 1)
            .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("SAL-422-001"))
        put(url, map("engineers", listOf(row(a, "PARTICIPANT", "SPECIAL", "0.5", FROM, null))), sales, "SALES", 1)
            .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("SAL-422-001"))

        // PM 도 쓴다(사용자 지정 SALES · PM) — 명단 비우기
        val v2 = ok(put(url, map("engineers", listOf<Any>()), pm, "PM", 1))
        assertThat(v2.get("version").asLong()).isEqualTo(2)
        assertThat(v2.get("engineers")).isEmpty()
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core.audit_log WHERE module = 'SAL' AND target_type = 'staffing_plan' " +
            "AND target_id = ?", Int::class.java, opp)).isEqualTo(2)
    }

    @Test
    @DisplayName("묶음 O 실제 HRQ: 퇴사 예정 기술자 지명 → 미리보기 HARD · 서명 409 SAL-409-003(violations R-RESIGNED, 전부 롤백) → 기술자 기간을 퇴사일까지로 바꾸면 서명 200 + 경고 R-GRADE → CONTRACTED 뒤 명단 409 SAL-409-021")
    fun realHrqBlocksResignedThenSigns() {
        // 등급별 여력(R-CAPACITY)이 시험 DB 의 다른 직원 수 · 투입에 흔들리지 않게 이 시험 전용 MASTER 4명(투입 없음)을 둔다 —
        // 견적 인건비 수요(아래 확인)보다 여력이 넉넉해야 이 시험이 "지명 기술자 검사"만 본다. 합성 값.
        repeat(4) { engineer("MASTER") }
        val resp = engineer("MASTER")
        val leaving = engineer("INTER", resignPlanned = LEAVE_ON)
        val (opp, est) = wonWithAcceptedEstimate().let { it[0] to it[1] }
        val manDays = jdbc.queryForObject("SELECT sum(man_days) FROM sal.estimate_line WHERE estimate_id = ? AND line_type = 'LABOR'",
            BigDecimal::class.java, est)!!
        assertThat(manDays.toDouble() / weekdays()).`as`("견적 인건비 수요(FTE) < 이 시험이 둔 여력 4.0").isLessThan(4.0)

        val url = "/api/v1/sal/opportunities/$opp/planned-engineers"
        ok(put(url, map("engineers", listOf(row(resp, "RESPONSIBLE", "SPECIAL", "0.50"), row(leaving, "PARTICIPANT", "INTERMEDIATE", "1.00"))),
            sales, "SALES", 0))
        val (cid, version) = pendingContract(opp, est)

        feasibility.useReal(true)
        val preview = get("$url/feasibility?from=$FROM&to=$TO", pm, "PM")
        assertThat(preview.get("blocking").asBoolean()).isTrue()
        assertThat(preview.get("blockCode").asText()).isEqualTo("SAL-409-003")
        assertThat(preview.get("estimateId").asText()).isEqualTo(est.toString())
        assertThat(preview.get("conflicts").map { it.get("code").asText() }).containsExactly("R-RESIGNED")

        post("/api/v1/sal/contracts/$cid:sign", map("signedOn", "2026-10-20"), sales, "SALES", version)
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SAL-409-003"))
            .andExpect(jsonPath("$.violations[0].code").value("R-RESIGNED"))
            .andExpect(jsonPath("$.violations[0].severity").value("HARD"))
            .andExpect(jsonPath("$.violations[0].employeeId").value(leaving.toString()))
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core.project WHERE contract_id = ?", Int::class.java, cid)).isZero()
        assertThat(get("/api/v1/sal/contracts/$cid", sales, "SALES").get("status").asText()).isEqualTo("PENDING")
        // 포트에 제안 기술자 2명 · 계약 기간이 넘어갔다
        val req = feasibility.requests().last { it.contractId == cid }
        assertThat(req.plannedEngineers.map { it.employeeId }).containsExactly(resp, leaving)
        assertThat(req.from).isEqualTo(FROM)
        assertThat(req.estimateId).isEqualTo(est)

        // 퇴사 예정일까지만 투입 · 제안 등급을 고급(ADVANCED=SENIOR)으로 적음 → HARD 없음, HRQ 등급 INTER 라 SOFT R-GRADE
        ok(put(url, map("engineers", listOf(row(resp, "RESPONSIBLE", "SPECIAL", "0.50"),
            row(leaving, "PARTICIPANT", "ADVANCED", "1.00", FROM, LEAVE_ON))), sales, "SALES", 1))
        val signed = ok(post("/api/v1/sal/contracts/$cid:sign", map("signedOn", "2026-10-20"), sales, "SALES", version))
        assertThat(signed.get("status").asText()).isEqualTo("APPROVED")
        assertThat(signed.get("feasibilityWarnings").map { it.get("code").asText() to it.get("employeeId").asText() })
            .containsExactly("R-GRADE" to leaving.toString())

        // 기회 CONTRACTED → 명단 잠금 · 기회 계약 목록
        put(url, map("engineers", listOf<Any>()), sales, "SALES", 2)
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SAL-409-021"))
        assertThat(get(url, sales, "SALES").get("locked").asBoolean()).isTrue()
        val list = mvc.perform(`as`(MockMvcRequestBuilders.get("/api/v1/sal/opportunities/$opp/contracts"), sales, "SALES"))
            .andExpect(status().isOk()).andReturn()
        assertThat(json(list).map { it.get("id").asText() }).containsExactly(cid.toString())
        // 지명 후보: 퇴사 예정자는 기준일(퇴사 예정일 다음 날)에는 빠진다
        val cands = mvc.perform(`as`(MockMvcRequestBuilders.get("/api/v1/sal/planned-engineers/candidates?on=$FROM"), sales, "SALES"))
            .andExpect(status().isOk()).andReturn()
        val byId = json(cands).associateBy { it.get("employeeId").asText() }
        assertThat(byId[resp.toString()]!!.get("grade").asText()).isEqualTo("SPECIAL")
        assertThat(byId[leaving.toString()]!!.get("hrqGrade").asText()).isEqualTo("INTER")
        val after = json(mvc.perform(`as`(MockMvcRequestBuilders.get("/api/v1/sal/planned-engineers/candidates?on=" +
            LEAVE_ON.plusDays(1)), sales, "SALES")).andExpect(status().isOk()).andReturn())
        assertThat(after.map { it.get("employeeId").asText() }).doesNotContain(leaving.toString())
    }

    @Test
    @DisplayName("묶음 O: HARD 없이 등급별 여력 부족(R-CAPACITY) → 서명 409 SAL-409-020(violations = 부족, warnings = 나머지 SOFT) · 프로젝트 · sal.contract.signed 0건 · PENDING 유지, 미리보기 PM 조회 · ENG 403")
    fun capacityShortageBlocksSign() {
        val (opp, est) = wonWithAcceptedEstimate().let { it[0] to it[1] }
        val (cid, version) = pendingContract(opp, est)
        feasibility.markShortage(cid)
        post("/api/v1/sal/contracts/$cid:sign", null, sales, "SALES", version)
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SAL-409-020"))
            .andExpect(jsonPath("$.violations[0].code").value(AssignmentFeasibilityPort.CAPACITY))
            .andExpect(jsonPath("$.violations[0].grade").value("MASTER"))
            .andExpect(jsonPath("$.warnings[0].code").value("R-LOAD-100"))
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core.project WHERE contract_id = ?", Int::class.java, cid)).isZero()
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core.outbox_event WHERE event_type = 'sal.contract.signed' " +
            "AND aggregate_id = ?", Int::class.java, cid)).isZero()
        assertThat(get("/api/v1/sal/contracts/$cid", sales, "SALES").get("status").asText()).isEqualTo("PENDING")

        val preview = get("/api/v1/sal/opportunities/$opp/planned-engineers/feasibility?from=$FROM&to=$TO", pm, "PM")
        assertThat(preview.get("blockOnShortage").asBoolean()).isTrue()
        assertThat(preview.get("plannedCount").asInt()).isZero()
        mvc.perform(`as`(MockMvcRequestBuilders.get("/api/v1/sal/opportunities/$opp/planned-engineers"), UUID.randomUUID(), "ENG"))
            .andExpect(status().isForbidden())
        mvc.perform(`as`(MockMvcRequestBuilders.get("/api/v1/sal/opportunities/$opp/planned-engineers/feasibility?from=$TO&to=$FROM"),
            pm, "PM")).andExpect(status().isUnprocessableEntity())
    }

    private fun weekdays(): Int {
        var n = 0
        var d = FROM
        while (!d.isAfter(TO)) {
            if (d.dayOfWeek != DayOfWeek.SATURDAY && d.dayOfWeek != DayOfWeek.SUNDAY) n++
            d = d.plusDays(1)
        }
        return n
    }

    companion object {
        val FROM: LocalDate = LocalDate.of(2026, 11, 2)
        val TO: LocalDate = LocalDate.of(2027, 2, 26)
        val LEAVE_ON: LocalDate = LocalDate.of(2026, 12, 31)
    }
}
