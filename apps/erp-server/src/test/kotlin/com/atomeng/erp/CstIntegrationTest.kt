package com.atomeng.erp

import com.atomeng.common.events.OutboxRelay
import com.atomeng.erp.support.IntegrationTestBase
import com.fasterxml.jackson.databind.JsonNode
import java.math.BigDecimal
import java.sql.Timestamp
import java.time.Duration
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

/**
 * 08 CST 통합 테스트 — HRQ 이벤트 → outbox Relay → CST 리스너 → 원가 원장 (계약 테스트의 E2E 판).
 * TC-CST-04·05·10·11(일부)·13·14, TC-HRQ-010·011·012(CST 측), BR-HRQ-013, FCD·EQP 구독 스텁, cst.voucher.synced.
 * 회계월은 다른 테스트(HRQ 2026년)와 겹치지 않게 2025년 월을 테스트별로 따로 쓴다. 단가·금액은 전부 합성값.
 */
class CstIntegrationTest : IntegrationTestBase() {

    @Autowired
    lateinit var relay: OutboxRelay

    lateinit var admin: UUID
    lateinit var pm: UUID

    @BeforeEach
    fun setUp() {
        admin = actor()
        pm = actor()
        clock.reset()
        jdbc.execute("TRUNCATE core.outbox_event, core.outbox_dead")
        STD.forEach { grade, v ->
            jdbc.update(
                """
                INSERT INTO cst.rate_table(id, rate_kind, key_code, value, valid_from, source_ref, created_by)
                SELECT gen_random_uuid(), 'STD_LABOR', ?, ?, DATE '2000-01-01', '합성 테스트 단가', gen_random_uuid()
                 WHERE NOT EXISTS (SELECT 1 FROM cst.rate_table WHERE rate_kind = 'STD_LABOR' AND key_code = ?)""".trimIndent(),
                grade, v, grade,
            )
        }
    }

    @AfterEach
    fun reset() {
        clock.reset()
    }

    // ------------------------------------------------------------------ helpers

    private fun approveRate(draft: JsonNode, exec: UUID): JsonNode {
        return json(
            mvc.perform(
                `as`(
                    postJson("/api/v1/cst/rates/" + draft.get("id").asText() + ":approve", "{}")
                        .header("If-Match", "\"v" + draft.get("version").asLong() + "\""),
                    exec, "EXEC",
                ),
            )
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("APPROVED")).andReturn(),
        )
    }

    private fun employee(grade: String): UUID {
        val id = UUID.randomUUID()
        val empNo = "C-" + SEQ.incrementAndGet()
        jdbc.update(
            "INSERT INTO core.employee(id, emp_no, name, hire_date, created_by, updated_by) " +
                "VALUES (?, ?, '합성기술자', DATE '2020-01-01', ?, ?)",
            id, empNo, id, id,
        )
        mvc.perform(
            `as`(
                postJson(
                    "/api/v1/hrq/employees",
                    """
                        {"id":"%s","empNo":"%s","name":"합성기술자","field":"ARCH","employmentType":"FULLTIME",
                         "registeredField":false,"hiredOn":"2020-01-01","initialGrade":"%s","gradeFrom":"2020-01-01"}""".trimIndent()
                        .format(id, empNo, grade),
                ),
                admin, "ADMIN",
            ),
        )
            .andExpect(status().isCreated())
        return id
    }

    private fun project(): UUID {
        val client = createClient(actor(), "합성발주처-cst-" + UUID.randomUUID())
        val r = mvc.perform(
            `as`(
                postJson(
                    "/api/v1/core/projects",
                    "{\"name\":\"합성 CST 프로젝트\",\"serviceType\":" +
                        "\"PRECISE_DIAG\",\"clientId\":\"" + client + "\"}",
                ),
                pm, "PM",
            ),
        ).andExpect(status().isCreated()).andReturn()
        val id = UUID.fromString(json(r).get("id").asText())
        member(id, pm, "RESP")   // HRQ-01: 승인 · 정정 PM 은 이 프로젝트의 책임기술자
        return id
    }

    /** core.employee 행 보장(합성) — 투입(project_member) FK 용 */
    private fun coreEmployee(id: UUID) {
        jdbc.update(
            "INSERT INTO core.employee(id, emp_no, name, hire_date, created_by, updated_by) " +
                "VALUES (?, ?, '합성직원', DATE '2020-01-01', ?, ?) ON CONFLICT (id) DO NOTHING",
            id,
            "P-" + id.toString().substring(0, 13), id, id,
        )
    }

    /** 투입 지정(합성, 넓은 기간) — HRQ-01 승인자 RESP · HRQ-03 입력자 투입 */
    private fun member(project: UUID, emp: UUID, role: String) {
        coreEmployee(emp)
        jdbc.update(
            "INSERT INTO core.project_member(project_id, employee_id, role_in_project, from_date, to_date) " +
                "VALUES (?, ?, ?, DATE '2020-01-01', DATE '2035-12-31') ON CONFLICT DO NOTHING",
            project, emp, role,
        )
    }

    private fun putJson(url: String, body: String): MockHttpServletRequestBuilder {
        return put(url).contentType(MediaType.APPLICATION_JSON).content(body)
    }

    private fun submit(emp: UUID, week: String, project: UUID, date: String, hours: Int): String {
        member(project, emp, "PART")   // HRQ-03: 투입된 프로젝트만 입력
        val r = mvc.perform(
            `as`(
                putJson(
                    "/api/v1/hrq/timesheets/$emp/weeks/$week",
                    "{\"entries\":[{\"projectId\":\"%s\",\"workDate\":\"%s\",\"workType\":\"FIELD\",\"hours\":%d}],\"submit\":true}"
                        .format(project, date, hours),
                ),
                emp, "ENG",
            ),
        ).andExpect(status().isOk()).andReturn()
        return json(r).get(0).get("id").asText()
    }

    private fun approve(id: String) {
        mvc.perform(`as`(postJson("/api/v1/hrq/timesheets/approvals", "{\"entryIds\":[\"$id\"]}"), pm, "PM"))
            .andExpect(status().isOk())
    }

    private fun correct(id: String, body: String, by: UUID, role: String) {
        mvc.perform(
            `as`(
                postJson("/api/v1/hrq/timesheets/$id:correct", body)
                    .header("Idempotency-Key", UUID.randomUUID().toString()),
                by, role,
            ),
        )
            .andExpect(status().isCreated())
    }

    private fun hrqClose(ym: String) {
        mvc.perform(`as`(postJson("/api/v1/hrq/month-close/$ym", "{}"), admin, "ADMIN")).andExpect(status().isOk())
    }

    private fun ledger(project: UUID): List<Map<String, Any?>> {
        return jdbc.queryForList(
            "SELECT * FROM cst.cost_ledger_entry WHERE project_id = ? ORDER BY created_at, id",
            project,
        )
    }

    private fun sum(project: UUID, col: String, ym: String?): BigDecimal {
        return jdbc.queryForObject(
            "SELECT coalesce(sum(" + col + "), 0) FROM cst.cost_ledger_entry WHERE project_id = ?" +
                (if (ym == null) "" else " AND period_ym = '$ym'"),
            BigDecimal::class.java, project,
        )!!
    }

    /** 같은 payload 를 새 eventId 로 다시 넣는다(at-least-once 재전달 모사) */
    private fun redeliver(type: String, aggregate: UUID) {
        val now = Timestamp.from(clock.instant())
        val n = jdbc.update(
            """
                INSERT INTO core.outbox_event(id, aggregate_type, aggregate_id, event_type, event_version, payload, headers,
                                              occurred_at, next_attempt_at)
                SELECT gen_random_uuid(), aggregate_type, aggregate_id, event_type, event_version, payload, headers, ?, ?
                  FROM core.outbox_event WHERE event_type = ? AND aggregate_id = ?
                 ORDER BY occurred_at DESC LIMIT 1""".trimIndent(),
            now, now, type, aggregate,
        )
        assertThat(n).isEqualTo(1)
    }

    private fun publishRaw(type: String, payload: String): UUID {
        val id = UUID.randomUUID()
        val now = Timestamp.from(clock.instant())
        jdbc.update(
            """
                INSERT INTO core.outbox_event(id, aggregate_type, aggregate_id, event_type, event_version, payload, headers,
                                              occurred_at, next_attempt_at)
                VALUES (?, 'Stub', ?, ?, 1, ?::jsonb, '{}'::jsonb, ?, ?)""".trimIndent(),
            id, UUID.randomUUID(), type, payload, now, now,
        )
        return id
    }

    private fun tsKey(entryId: String): String {
        return jdbc.queryForObject(
            "SELECT timesheet_key::text FROM hrq.timesheet_entry WHERE id = ?::uuid", String::class.java,
            entryId,
        )!!
    }

    // ------------------------------------------------------------------ tests

    @Test
    @DisplayName(
        "TC-CST-13·14(중복) + TC-HRQ-011: confirmed 8h 전기(표준·실단가) → 8h→6h 정정 → REVERSAL −8h + TIMESHEET 6h, " +
            "같은 이벤트 재전달 → 원장 불변 / TC-HRQ-010: HRQ 마감 인·일 = CST 100% 일치, manday.closed 는 원장 미기록",
    )
    fun tcCst13_14_correctionReversalAndRepost() {
        val emp = employee("SENIOR")
        val prj = project()
        jdbc.update(
            "INSERT INTO cst.employee_cost_rate(employee_id, period_ym, daily_cost_krw, created_by) " +
                "VALUES (?, '202506', 400000, ?)",
            emp, admin,
        )   // 합성 실단가
        val e1 = submit(emp, "2025-W24", prj, "2025-06-10", 8)
        approve(e1)
        relay.pollOnce()

        var rows = ledger(prj)
        assertThat(rows).hasSize(1)
        assertThat(rows[0]).containsEntry("source_type", "TIMESHEET").containsEntry("period_ym", "202506")
            .containsEntry("grade_code", "SENIOR").containsEntry("work_type", "FIELD")
        assertThat(rows[0]["amount_std_krw"] as BigDecimal).isEqualByComparingTo("300000")
        assertThat(rows[0]["amount_krw"] as BigDecimal).isEqualByComparingTo("400000")
        assertThat(rows[0]["qty"] as BigDecimal).isEqualByComparingTo("1")

        // 재전달(새 eventId, 같은 payload) → 행 수 불변
        redeliver("hrq.timesheet.confirmed", emp)
        relay.pollOnce()
        assertThat(ledger(prj)).hasSize(1)

        // TC-CST-13: 8h → 6h 정정
        correct(e1, "{\"hours\":6,\"reason\":\"현장 조기 종료(합성)\"}", pm, "PM")
        relay.pollOnce()
        rows = ledger(prj)
        assertThat(rows).hasSize(3)
        val rev = rows[1]
        val repost = rows[2]
        assertThat(rev).containsEntry("source_type", "REVERSAL").containsEntry("reversal_of", rows[0]["id"])
            .containsEntry("period_ym", "202506")
        assertThat(rev["hours"] as BigDecimal).isEqualByComparingTo("-8")
        assertThat(rev["amount_std_krw"] as BigDecimal).isEqualByComparingTo("-300000")
        assertThat(rev["amount_krw"] as BigDecimal).isEqualByComparingTo("-400000")
        assertThat(repost).containsEntry("source_type", "TIMESHEET").containsEntry("source_ref", tsKey(e1) + ":2")
        assertThat(repost["hours"] as BigDecimal).isEqualByComparingTo("6")
        assertThat(repost["amount_std_krw"] as BigDecimal).isEqualByComparingTo("225000")
        // 프로젝트 AC 순증감 = −2h 원가
        assertThat(sum(prj, "amount_std_krw", null)).isEqualByComparingTo("225000")
        assertThat(sum(prj, "amount_krw", null)).isEqualByComparingTo("300000")
        assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM core.outbox_event WHERE event_type = 'cst.ledger.corrected' " +
                    "AND aggregate_id = ?",
                Int::class.java, prj,
            ),
        ).isEqualTo(1)

        // TC-CST-14: 같은 corrected 이벤트 재전달 → 원장 3행 유지(역분개·재전기 각 1건)
        redeliver("hrq.timesheet.corrected", UUID.fromString(tsKey(e1)))
        relay.pollOnce()
        assertThat(ledger(prj)).hasSize(3)
        assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM core.outbox_event WHERE event_type = 'hrq.timesheet.corrected' " +
                    "AND published_at IS NULL",
                Int::class.java,
            ),
        ).isZero()

        // TC-HRQ-010: HRQ 월 마감 인·일 합계 vs CST 수신 합계 100% 일치, 대사는 원장에 쓰지 않는다(BR-HRQ-013)
        hrqClose("202506")
        relay.pollOnce()
        assertThat(ledger(prj)).hasSize(3)
        mvc.perform(`as`(get("/api/v1/cst/periods/202506"), admin, "ADMIN"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.reconciliation.status").value("MATCHED"))
            .andExpect(jsonPath("$.reconciliation.hrq_total_mandays").value(0.75))
            .andExpect(jsonPath("$.reconciliation.cst_total_mandays").value(0.75))
            .andExpect(jsonPath("$.hrqClosedAt").isNotEmpty())
        // 같은 manday.closed 재전달 → 대사 기록도 1건(멱등)
        redeliver(
            "hrq.manday.closed",
            UUID.nameUUIDFromBytes(
                "hrq-month:202506".toByteArray(
                    java.nio.charset.StandardCharsets.UTF_8,
                ),
            ),
        )
        relay.pollOnce()
        assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM cst.manday_reconciliation WHERE period_ym = '202506'",
                Int::class.java,
            ),
        ).isEqualTo(1)
        assertThat(ledger(prj)).hasSize(3)

        // CST 월 마감: 체크리스트 통과 → CLOSED + cst.period.closed
        mvc.perform(`as`(postJson("/api/v1/cst/periods/202506:close", "{}"), admin, "ADMIN"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.closed").value(true))
        assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM core.outbox_event WHERE event_type = 'cst.period.closed'",
                Int::class.java,
            ),
        ).isEqualTo(1)
    }

    @Test
    @DisplayName("TC-CST-14(순서 역전): corrected 가 원 confirmed 보다 먼저 도착 → CST-409-003 재시도 보류 → 원 행 전기 후 정상 처리")
    fun tcCst14_correctionBeforeOriginal() {
        val emp = employee("INTER")
        val prj = project()
        val e1 = submit(emp, "2025-W28", prj, "2025-07-08", 8)
        approve(e1)
        correct(e1, "{\"hours\":5,\"reason\":\"순서 역전 시험(합성)\"}", pm, "PM")
        // 정정 이벤트를 원 이벤트보다 앞으로 당겨 순서 역전 모사
        jdbc.update(
            "UPDATE core.outbox_event SET occurred_at = occurred_at - interval '1 hour' " +
                "WHERE event_type = 'hrq.timesheet.corrected' AND aggregate_id = ?::uuid",
            tsKey(e1),
        )

        val poll = relay.pollOnce()
        assertThat(poll.failed).isEqualTo(1)
        assertThat(
            jdbc.queryForObject(
                "SELECT last_error FROM core.outbox_event WHERE event_type = 'hrq.timesheet.corrected' " +
                    "AND aggregate_id = ?::uuid",
                String::class.java, tsKey(e1),
            ),
        ).contains("CST-409-003")
        var rows = ledger(prj)
        assertThat(rows).hasSize(1)   // 원 confirmed 만 전기, 정정은 보류(롤백)
        assertThat(rows[0]["amount_std_krw"] as BigDecimal).isEqualByComparingTo("250000")
        assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM core.processed_event WHERE consumer = 'cst.labor-corrector'" +
                    " AND event_id = (SELECT id FROM core.outbox_event WHERE event_type = 'hrq.timesheet.corrected'" +
                    " AND aggregate_id = ?::uuid)",
                Int::class.java, tsKey(e1),
            ),
        ).isZero()

        clock.advance(Duration.ofSeconds(11))   // 1차 백오프 10초 경과
        relay.pollOnce()
        rows = ledger(prj)
        assertThat(rows).hasSize(3)
        assertThat(rows[1]).containsEntry("source_type", "REVERSAL")
        assertThat(rows[2]["hours"] as BigDecimal).isEqualByComparingTo("5")
        assertThat(sum(prj, "amount_std_krw", null)).isEqualByComparingTo("156250")   // 5/8 × 250,000
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core.outbox_dead", Int::class.java)).isZero()
    }

    @Test
    @DisplayName(
        "TC-CST-05 + TC-HRQ-012: 마감된 9월 정정(ADMIN adjustment) → 10월 귀속 역분개+재기록, 9월 합계 불변, " +
            "9월 직접 INSERT 는 CST-409-002 / TC-HRQ-010(조정분): 10월 대사 일치, SYSADMIN 재오픈",
    )
    fun tcCst05_closedMonthCorrection() {
        val emp = employee("SENIOR")
        val prj = project()
        val e1 = submit(emp, "2025-W38", prj, "2025-09-16", 8)
        approve(e1)
        relay.pollOnce()
        val sept = sum(prj, "amount_std_krw", "202509")
        assertThat(sept).isEqualByComparingTo("300000")

        // 체크리스트 미충족 → 마감 차단
        mvc.perform(`as`(postJson("/api/v1/cst/periods/202509:close", "{}"), admin, "ADMIN"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.closed").value(false))
            .andExpect(jsonPath("$.blockers[0]").value("HRQ_MONTH_NOT_CLOSED"))
        hrqClose("202509")
        relay.pollOnce()
        mvc.perform(`as`(postJson("/api/v1/cst/periods/202509:close", "{}"), actor(), "PM"))
            .andExpect(status().isForbidden())
        mvc.perform(`as`(postJson("/api/v1/cst/periods/202509:close", "{}"), admin, "ADMIN"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.closed").value(true))

        // HRQ ADMIN 조정 정정(8h→6h) → posting_period 202510
        correct(e1, "{\"hours\":6,\"reason\":\"마감 후 조정(합성)\",\"adjustment\":true}", admin, "ADMIN")
        relay.pollOnce()
        val rows = ledger(prj)
        assertThat(rows).hasSize(3)
        assertThat(rows[1]).containsEntry("source_type", "REVERSAL").containsEntry("period_ym", "202510")
        assertThat(rows[2]).containsEntry("source_type", "TIMESHEET").containsEntry("period_ym", "202510")
        assertThat(rows[2]["posting_date"]!!.toString()).isEqualTo("2025-09-16")   // 원 근무일 보존
        assertThat(sum(prj, "amount_std_krw", "202509")).isEqualByComparingTo(sept)      // 9월 합계 불변
        assertThat(sum(prj, "amount_std_krw", "202510")).isEqualByComparingTo("-75000")  // −300,000 + 225,000

        // 마감 월 직접 INSERT → DB 거부 (NFR-CST-05)
        assertThatThrownBy {
            jdbc.update(
                """
                INSERT INTO cst.cost_ledger_entry(id, project_id, posting_date, period_ym, source_type, source_id,
                       cost_element, amount_krw, amount_std_krw, orig_amount, created_by)
                VALUES (gen_random_uuid(), ?, DATE '2025-09-30', '202509', 'ADJUST', gen_random_uuid(), 'OTHER', 1, 1, 1,
                        gen_random_uuid())""".trimIndent(),
                prj,
            )
        }.hasMessageContaining("CST-409-002")
        // TC-CST-04: 원장 UPDATE 시도 → DB 예외
        assertThatThrownBy { jdbc.update("UPDATE cst.cost_ledger_entry SET amount_krw = 0 WHERE project_id = ?", prj) }
            .hasMessageContaining("CST-409-001")

        // 10월 HRQ 마감 대사: HRQ 는 현재 리비전 6h, CST 는 다른 월 원본의 조정 역분개 제외 → 일치
        hrqClose("202510")
        relay.pollOnce()
        mvc.perform(`as`(get("/api/v1/cst/periods/202510"), admin, "ADMIN"))
            .andExpect(jsonPath("$.reconciliation.status").value("MATCHED"))
            .andExpect(jsonPath("$.reconciliation.cst_total_mandays").value(0.75))

        // 재오픈은 SYSADMIN + 사유
        mvc.perform(`as`(postJson("/api/v1/cst/periods/202509:reopen", "{\"reason\":\"합성 재오픈\"}"), admin, "ADMIN"))
            .andExpect(status().isForbidden())
        mvc.perform(`as`(postJson("/api/v1/cst/periods/202509:reopen", "{\"reason\":\"합성 재오픈\"}"), actor(), "SYSADMIN"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("REOPENED"))
        assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM core.audit_log WHERE module = 'CST' " +
                    "AND target_type = 'AccountingPeriod'",
                Int::class.java,
            ),
        ).isGreaterThanOrEqualTo(2)
    }

    @Test
    @DisplayName(
        "FCD 스텁: fcd.expense.posted → EXPENSE 행 + cst.voucher.synced(SYNCED), 재전달 멱등, reversed → 역분개 / " +
            "EQP 스텁: eqp.equipment.returned → 일수 × EQUIP_DAILY / 요율 API 권한·구간 검증",
    )
    fun fcdAndEqpStubs() {
        val prj = project()
        val report = UUID.randomUUID()
        val line = UUID.randomUUID()
        val posted = """
                {"expenseReportId":"%s","lineId":"%s","projectId":"%s","wbsCode":null,"costElement":"LODGING",
                 "amountKrw":70000,"vatKrw":7000,"txnDate":"2025-11-14","cardTxnKey":"SYN-CARD-0001"}""".trimIndent()
            .format(report, line, prj)
        // 원 행보다 먼저 온 취소 → 재시도 보류
        publishRaw(
            "fcd.expense.reversed",
            "{\"expenseReportId\":\"%s\",\"lineId\":\"%s\",\"reason\":\"합성\",\"reversedOn\":\"2025-11-20\"}"
                .format(report, line),
        )
        assertThat(relay.pollOnce().failed).isEqualTo(1)
        publishRaw("fcd.expense.posted", posted)
        relay.pollOnce()
        var rows = ledger(prj)
        assertThat(rows).hasSize(1)
        assertThat(rows[0]).containsEntry("source_type", "EXPENSE").containsEntry("cost_element", "LODGING")
            .containsEntry("period_ym", "202511")
        assertThat(rows[0]["amount_krw"] as BigDecimal).isEqualByComparingTo("70000")   // 부가세 제외
        val synced = objectMapper.readTree(
            jdbc.queryForObject(
                "SELECT payload::text FROM core.outbox_event " +
                    "WHERE event_type = 'cst.voucher.synced' AND aggregate_id = ?",
                String::class.java, report,
            ),
        )
        assertThat(synced.get("status").asText()).isEqualTo("SYNCED")
        assertThat(synced.get("kind").asText()).isEqualTo("POSTED")
        assertThat(synced.get("douzoneDocNo").asText()).startsWith("DZ-STUB-202511-")
        assertThat(synced.get("lineIds").get(0).asText()).isEqualTo(line.toString())

        publishRaw("fcd.expense.posted", posted)   // 재전달(새 eventId)
        relay.pollOnce()
        assertThat(ledger(prj)).hasSize(1)
        assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM core.outbox_event WHERE event_type = 'cst.voucher.synced' " +
                    "AND aggregate_id = ?",
                Int::class.java, report,
            ),
        ).isEqualTo(1)

        clock.advance(Duration.ofSeconds(11))
        relay.pollOnce()   // 보류된 취소 재시도
        rows = ledger(prj)
        assertThat(rows).hasSize(2)
        assertThat(rows[1]).containsEntry("source_type", "REVERSAL").containsEntry("reversal_of", rows[0]["id"])
        assertThat(sum(prj, "amount_krw", null)).isEqualByComparingTo("0")
        assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM cst.voucher_sync WHERE expense_report_id = ? AND kind = " +
                    "'REVERSED'",
                Int::class.java, report,
            ),
        ).isEqualTo(1)

        // 요율 API: PM 403, ADMIN 초안 등록 → EXEC 승인(V0038), 같은 키 이전 시작일 422, 이후 시작일이면 승인 때 직전 행 자동 마감
        val code = "EQ-SYN-" + SEQ.incrementAndGet()
        val body = "{\"rateKind\":\"EQUIP_DAILY\",\"keyCode\":\"%s\",\"value\":%s,\"validFrom\":\"%s\",\"sourceRef\":\"합성 손료\"}"
        val exec = actor()
        mvc.perform(`as`(postJson("/api/v1/cst/rates", body.format(code, 150000, "2025-01-01")), pm, "PM"))
            .andExpect(status().isForbidden())
        approveRate(
            json(
                mvc.perform(
                    `as`(
                        postJson("/api/v1/cst/rates", body.format(code, 150000, "2025-01-01")),
                        admin, "ADMIN",
                    ),
                ).andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("DRAFT"))
                    .andReturn(),
            ),
            exec,
        )
        mvc.perform(`as`(postJson("/api/v1/cst/rates", body.format(code, 160000, "2024-12-01")), admin, "ADMIN"))
            .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("CST-422-001"))
        approveRate(
            json(
                mvc.perform(
                    `as`(
                        postJson("/api/v1/cst/rates", body.format(code, 170000, "2025-12-01")),
                        admin, "ADMIN",
                    ),
                ).andExpect(status().isCreated()).andReturn(),
            ),
            exec,
        )
        mvc.perform(`as`(get("/api/v1/cst/rates?kind=EQUIP_DAILY"), admin, "ADMIN"))
            .andExpect(
                jsonPath("$[?(@.keyCode == '" + code + "' && @.validFrom == '2025-01-01')].validTo")
                    .value(org.hamcrest.Matchers.contains("2025-12-01")),
            )

        val rental = UUID.randomUUID()
        publishRaw(
            "eqp.equipment.returned",
            (
                "{\"rentalId\":\"%s\",\"equipmentId\":\"%s\",\"equipmentCode\":\"%s\"," +
                    "\"projectId\":\"%s\",\"days\":3,\"returnedOn\":\"2025-11-20\"}"
                ).format(
                rental, UUID.randomUUID(),
                code, prj,
            ),
        )
        relay.pollOnce()
        val eq: Map<String, Any?> = jdbc.queryForMap("SELECT * FROM cst.cost_ledger_entry WHERE source_id = ?", rental)
        assertThat(eq).containsEntry("source_type", "EQUIP").containsEntry("cost_element", "EQUIP_USE")
        assertThat(eq["amount_krw"] as BigDecimal).isEqualByComparingTo("450000")
    }

    @Test
    @DisplayName(
        "TC-CST-10(API): Baseline·진척·원장으로 EVM → CPI 0.971·SPI 0.987·YELLOW(WBS_OVERRUN), 스냅샷 저장 / " +
            "TC-CST-11(일부): PM 은 표준단가 기준·실단가 열 마스킹 / BR-CST-013 진척 ±15%p",
    )
    fun tcCst10_evmApiAndMasking() {
        val prj = project()
        val pmEmp = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO core.employee(id, emp_no, name, hire_date, created_by, updated_by) VALUES " +
                "(?, ?, '합성PM', DATE '2020-01-01', ?, ?)",
            pmEmp, "C-PM-" + SEQ.incrementAndGet(), pmEmp, pmEmp,
        )
        jdbc.update(
            "INSERT INTO core.project_member(project_id, employee_id, role_in_project, from_date, to_date) " +
                "VALUES (?, ?, 'RESP', DATE '2020-01-01', DATE '2099-12-31')",
            prj, pmEmp,
        )
        val rev = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO cst.budget_revision(id, project_id, rev_no, status, bac_krw, contract_amount_krw, created_by) " +
                "VALUES (?, ?, 0, 'APPROVED', 148000000, 185000000, ?)",
            rev, prj, admin,
        )
        val s = java.time.LocalDate.of(2025, 3, 1)
        val asOf = s.plusDays(50)
        val wbs: MutableMap<String, UUID> = java.util.LinkedHashMap()
        var order = 0
        for (code in java.util.List.of("10-FIELD", "20-MTEST", "30-ANALYSIS")) {
            val id = UUID.randomUUID()
            wbs[code] = id
            jdbc.update(
                "INSERT INTO cst.wbs_node(id, project_id, code, name, weight_pct, sort_order) VALUES " +
                    "(?, ?, ?, ?, 0, ?)",
                id, prj, code, code, ++order,
            )
        }
        val lineSql = "INSERT INTO cst.budget_line(id, revision_id, wbs_id, cost_element, qty, unit_cost_krw, " +
            "planned_start, planned_end) VALUES (gen_random_uuid(), ?, ?, 'LABOR', 1, ?, ?, ?)"
        jdbc.update(lineSql, rev, wbs["10-FIELD"], 100_000_000, s, s.plusDays(100))
        jdbc.update(lineSql, rev, wbs["20-MTEST"], 40_000_000, s, s.plusDays(100))
        jdbc.update(lineSql, rev, wbs["30-ANALYSIS"], 200_000, s, s.plusDays(100))
        jdbc.update(lineSql, rev, wbs["30-ANALYSIS"], 7_800_000, asOf.plusDays(1), asOf.plusDays(30))
        val led = "INSERT INTO cst.cost_ledger_entry(id, project_id, wbs_id, posting_date, period_ym, source_type, " +
            "source_id, cost_element, amount_krw, amount_std_krw, orig_amount, created_by) VALUES " +
            "(gen_random_uuid(), ?, ?, ?, '202504', 'ADJUST', gen_random_uuid(), 'LABOR', ?, ?, ?, gen_random_uuid())"
        jdbc.update(led, prj, wbs["10-FIELD"], asOf.minusDays(1), 52_000_000, 46_800_000, 52_000_000)
        jdbc.update(led, prj, wbs["20-MTEST"], asOf.minusDays(1), 9_860_000, 8_874_000, 9_860_000)
        jdbc.update(led, prj, wbs["30-ANALYSIS"], asOf.minusDays(1), 9_440_000, 8_496_000, 9_440_000)
        jdbc.update(led, prj, null, asOf.plusDays(5), 1_000_000, 900_000, 1_000_000)   // asOf 이후 → AC 제외

        val progress = "{\"wbsId\":\"%s\",\"pctComplete\":%s,\"asOf\":\"%s\",\"reason\":\"합성 진척\"}"
        val exec = actor()
        // BR-CST-013: PM 은 직전 대비 ±15%p 초과 보정 불가, EXEC 는 가능
        mvc.perform(
            `as`(
                postJson(
                    "/api/v1/cst/projects/$prj/progress",
                    progress.format(wbs["10-FIELD"], 50, asOf),
                ),
                pmEmp, "PM",
            ),
        )
            .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("CST-422-013"))
        for (p in java.util.List.of(java.util.Map.entry("10-FIELD", 50), java.util.Map.entry("20-MTEST", 40), java.util.Map.entry("30-ANALYSIS", 30))) {
            mvc.perform(
                `as`(
                    postJson(
                        "/api/v1/cst/projects/$prj/progress",
                        progress.format(wbs[p.key], p.value, asOf),
                    ),
                    exec, "EXEC",
                ),
            )
                .andExpect(status().isCreated())
        }
        mvc.perform(
            `as`(
                postJson(
                    "/api/v1/cst/projects/$prj/progress",
                    progress.format(wbs["30-ANALYSIS"], 40, asOf),
                ),
                pmEmp, "PM",
            ),
        )
            .andExpect(status().isCreated())   // +10%p 는 PM 가능

        mvc.perform(`as`(get("/api/v1/cst/projects/$prj/evm?asOf=$asOf"), exec, "EXEC"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.acBasis").value("REAL"))
            .andExpect(jsonPath("$.result.pv").value(70100000))
            .andExpect(jsonPath("$.result.ev").value(69200000))
            .andExpect(jsonPath("$.result.ac").value(71300000))
            .andExpect(jsonPath("$.result.cpi").value(0.971))
            .andExpect(jsonPath("$.result.spi").value(0.987))
            .andExpect(jsonPath("$.result.tcpi").value(1.027))
            .andExpect(jsonPath("$.assessment.level").value("YELLOW"))
            .andExpect(jsonPath("$.assessment.alerts[0].code").value("WBS_OVERRUN"))
            .andExpect(jsonPath("$.assessment.alerts[0].wbs").value("30-ANALYSIS"))
        val snap: Map<String, Any?> = jdbc.queryForMap("SELECT * FROM cst.evm_snapshot WHERE project_id = ? AND as_of = ?", prj, asOf)
        assertThat(snap["cpi"] as BigDecimal).isEqualByComparingTo("0.971")
        assertThat(snap).containsEntry("alert_level", "YELLOW")
        assertThat(snap["ac_std"] as BigDecimal).isEqualByComparingTo("64170000")

        // PM: 표준단가 AC 기준으로 재계산 응답, 원장 실단가 열 마스킹
        mvc.perform(`as`(get("/api/v1/cst/projects/$prj/evm?asOf=$asOf"), pmEmp, "PM"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.acBasis").value("STANDARD"))
            .andExpect(jsonPath("$.result.ac").value(64170000))
        mvc.perform(`as`(get("/api/v1/cst/projects/$prj/ledger"), pmEmp, "PM"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].amountKrw").value(org.hamcrest.Matchers.nullValue()))
            .andExpect(jsonPath("$[0].amountKrwMasked").value(true))
            .andExpect(jsonPath("$[0].amountStdKrw").isNumber())
        mvc.perform(`as`(get("/api/v1/cst/projects/$prj/ledger"), admin, "ADMIN"))
            .andExpect(jsonPath("$[0].amountKrw").isNumber())
        // 담당 외 PM·ENG 는 거부
        mvc.perform(`as`(get("/api/v1/cst/projects/$prj/evm"), actor(), "PM"))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CORE-403-002"))
        mvc.perform(`as`(get("/api/v1/cst/projects/$prj/ledger"), actor(), "ENG"))
            .andExpect(status().isForbidden())
    }

    companion object {
        private val SEQ = AtomicInteger((System.nanoTime() % 100_000).toInt())

        /** 합성 표준 노임 일 단가(⚠️ 실제 노임단가 아님) */
        private val STD: Map<String, Long> = java.util.Map.of(
            "JUNIOR", 200_000L, "INTER", 250_000L, "SENIOR", 300_000L,
            "MASTER", 380_000L, "UNGRADED", 150_000L,
        )
    }
}
