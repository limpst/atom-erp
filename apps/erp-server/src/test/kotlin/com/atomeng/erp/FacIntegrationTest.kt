package com.atomeng.erp

import com.atomeng.common.events.EventEnvelope
import com.atomeng.common.events.OutboxRelay
import com.atomeng.erp.fac.adapter.`in`.event.ReportPublishedListener
import com.atomeng.erp.fac.application.CycleRecomputeService
import com.atomeng.erp.fac.application.DueScanService
import com.atomeng.erp.support.IntegrationTestBase
import com.atomeng.erp.support.RptFlow
import java.time.Duration
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.ApplicationEventPublisher
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.header
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate

/** 02 FAC 통합 테스트 — 등록·중복(TC-FAC-001), 등급(TC-FAC-003·005, 실제 RPT 발행 흐름으로 rpt.report.published), 도래 스캔(TC-FAC-006), 이벤트 */
class FacIntegrationTest : IntegrationTestBase() {

    @Autowired
    lateinit var relay: OutboxRelay

    @Autowired
    lateinit var dueScan: DueScanService

    @Autowired
    lateinit var cycle: CycleRecomputeService

    @Autowired
    lateinit var events: ApplicationEventPublisher

    @Autowired
    lateinit var txManager: PlatformTransactionManager

    lateinit var pm: UUID
    lateinit var rptFlow: RptFlow

    @BeforeEach
    fun setUp() {
        jdbc.execute("TRUNCATE core.outbox_event, core.outbox_dead")
        pm = actor()
        clock.reset()
        rptFlow = RptFlow(mvc, jdbc, objectMapper, relay)
    }

    @AfterEach
    fun reset() {
        clock.reset()
    }

    /** V0075 정밀점검 도래일: 비고 8 시행(2026-08-28) 뒤 수행이면 수행한 달 말일 기준 */
    private val BIGO8: LocalDate = LocalDate.of(2026, 8, 28)

    private fun detDue(performed: LocalDate, months: Long): LocalDate =
        if (performed.isBefore(BIGO8)) performed.plusMonths(months)
        else java.time.YearMonth.from(performed).plusMonths(months).atEndOfMonth()

    private fun today(): LocalDate {
        return LocalDate.now(clock.withZone(ZoneId.of("Asia/Seoul")))
    }

    private fun register(pnu: String, name: String, dong: String): UUID {
        val r = mvc.perform(`as`(postJson("/api/v1/fac/buildings", """
                        {"name":"%s","dongName":"%s","pnu":"%s","roadAddress":"서울 합성구 합성로 %s",
                         "structureNm":"철근콘크리트구조","floorsAbove":12,"floorsBelow":2,
                         "approvalDate":"1995-06-30","dataSource":"MANUAL"}"""
                        .trimIndent().format(name, dong, pnu, pnu.substring(14))), pm, "PM")
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isCreated())
                .andExpect(header().string("ETag", "\"v0\""))
                .andExpect(jsonPath("$.status").value("DRAFT"))       // 대장 조회 없이 수기 등록
                .andExpect(jsonPath("$.dataSource").value("MANUAL"))
                .andReturn()
        return UUID.fromString(json(r).get("id").asText())
    }

    private fun classify(id: UUID, cls: String) {
        mvc.perform(`as`(put("/api/v1/fac/buildings/" + id + "/classification"), pm, "PM")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sitbeopClass\":\"" + cls + "\",\"bmaTarget\":false,"
                                + "\"evidence\":{\"grossFloorArea\":31000,\"note\":\"합성 근거\"}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLASSIFIED"))
    }

    /**
     * 보고서 발행 → 등급 기록: <b>실제 RPT 발행 흐름</b>(보고서 생성 → 스냅샷 동결 → compose → 등급 확정 → 렌더 → 검토 요청 →
     * qar.review.approved → 발행)으로 rpt.report.published 를 outbox 에 남긴다. Relay 전달은 각 테스트가 한다.
     * @return rpt.report.published 이벤트 id
     */
    private fun publishReport(buildingId: UUID, grade: String, inspectionType: String, performedOn: LocalDate): UUID {
        return rptFlow.publishGrade(buildingId, grade, inspectionType, performedOn).eventId
    }

    private fun outboxCount(type: String, aggregateId: UUID): Int {
        return jdbc.queryForObject("SELECT count(*) FROM core.outbox_event WHERE event_type = ? AND aggregate_id = ?",
                Int::class.java, type, aggregateId)!!
    }

    @Test
    @DisplayName("TC-FAC-001: 같은 PNU·동명 두 번 등록 → 두 번째 409 FAC-409-001 + 후보 1건(PNU_DONG)")
    fun tcFac001_duplicateCandidate() {
        val pnu = FacIntegrationTest.pnu()
        val first = register(pnu, "합성 사옥 본관", "본관")
        assertThat(outboxCount("fac.building.registered", first)).isEqualTo(1)

        mvc.perform(`as`(postJson("/api/v1/fac/buildings", """
                        {"name":"합성 사옥 본관","dongName":"본관","pnu":"%s"}""".trimIndent().format(pnu)), pm, "PM"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FAC-409-001"))
                .andExpect(jsonPath("$.candidates.length()").value(1))
                .andExpect(jsonPath("$.candidates[0].id").value(first.toString()))
                .andExpect(jsonPath("$.candidates[0].matchedBy").value("PNU_DONG"))
        // force 로도 PNU+동 일치는 우회 불가(BR-FAC-002)
        mvc.perform(`as`(postJson("/api/v1/fac/buildings", """
                        {"name":"합성 사옥 본관","dongName":"본관","pnu":"%s","force":true,"forceReason":"테스트"}"""
                        .trimIndent().format(pnu)), pm, "PM"))
                .andExpect(status().isConflict())
        // 같은 PNU 의 다른 동은 신규
        register(pnu, "합성 사옥 별관", "별관")
    }

    @Test
    @DisplayName("설계 9장: POST 멱등(Idempotent-Replayed) · ETag/If-Match 수정 412 · 논리삭제 · 감사 로그")
    fun crudWithIdempotencyAndEtag() {
        val key = UUID.randomUUID().toString()
        val body = "{\"name\":\"합성 물류센터\",\"pnu\":\"" + pnu() + "\"}"
        val first = mvc.perform(`as`(postJson("/api/v1/fac/buildings", body), pm, "SALES").header("Idempotency-Key", key))
                .andExpect(status().isCreated()).andReturn()
        val id = json(first).get("id").asText()
        mvc.perform(`as`(postJson("/api/v1/fac/buildings", body), pm, "SALES").header("Idempotency-Key", key))
                .andExpect(status().isCreated())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andExpect(jsonPath("$.id").value(id))

        mvc.perform(`as`(patch("/api/v1/fac/buildings/" + id), pm, "PM").header("If-Match", "\"v0\"")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"floorsAbove\":5}"))
                .andExpect(status().isOk()).andExpect(header().string("ETag", "\"v1\""))
        mvc.perform(`as`(patch("/api/v1/fac/buildings/" + id), actor(), "ADMIN").header("If-Match", "\"v0\"")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"floorsAbove\":6}"))
                .andExpect(status().isPreconditionFailed()).andExpect(jsonPath("$.code").value("CORE-412-001"))

        // 삭제는 SYSADMIN 만 (A2)
        mvc.perform(`as`(delete("/api/v1/fac/buildings/" + id), pm, "PM").header("If-Match", "\"v1\""))
                .andExpect(status().isForbidden())
        mvc.perform(`as`(delete("/api/v1/fac/buildings/" + id), actor(), "SYSADMIN").header("If-Match", "\"v1\""))
                .andExpect(status().isNoContent())
        mvc.perform(`as`(get("/api/v1/fac/buildings/" + id), pm, "PM"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("FAC-404-001"))
        assertThat(jdbc.queryForList("SELECT action FROM core.audit_log WHERE module = 'FAC' AND target_id = ?::uuid "
                + "ORDER BY id", String::class.java, id)).containsExactly("CREATE", "UPDATE", "DELETE")
        // 목록 검색
        mvc.perform(`as`(get("/api/v1/fac/buildings").param("q", "물류"), pm, "EXEC")).andExpect(status().isOk())
    }

    @Test
    @DisplayName("TC-FAC-003: B 등급 → D 등급 보고서 → 등급 이력 append, 단축 주기로 도래일 재계산, critical 이벤트, 사용제한 플래그")
    fun tcFac003_downgradeToD() {
        val b = register(pnu(), "합성 노후 상가", "")
        classify(b, "CLASS1")
        val p1 = today().minusDays(400)
        val p2 = today().minusDays(10)
        publishReport(b, "B", "DETAILED", p1)
        assertThat(relay.pollOnce().published).isGreaterThanOrEqualTo(1)
        mvc.perform(`as`(get("/api/v1/fac/buildings/" + b + "/dues"), pm, "PM"))
                .andExpect(jsonPath("$[?(@.inspectionType == 'DETAILED')].dueDate").value(detDue(p1, 36).toString()))

        publishReport(b, "D", "DETAILED", p2)
        relay.pollOnce()

        mvc.perform(`as`(get("/api/v1/fac/buildings/" + b + "/grades"), pm, "PM"))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].grade").value("D"))
                .andExpect(jsonPath("$[1].grade").value("B"))
        mvc.perform(`as`(get("/api/v1/fac/buildings/" + b + "/dues"), pm, "PM"))
                // V0075: 2026-08-28 부터 정밀점검 주기는 완료한 달의 마지막 날 기준(별표 3 비고 8)
                .andExpect(jsonPath("$[?(@.inspectionType == 'DETAILED')].dueDate").value(detDue(p2, 24).toString()))
                .andExpect(jsonPath("$[?(@.inspectionType == 'DETAILED')].calcTrace.ruleCode")
                        .value(if (p2.isBefore(BIGO8)) "SITBEOP-CLASS1-DET-D-L2018" else "SITBEOP-CLASS1-DET-D-L2026"))
                // 정밀점검이 정기점검을 갈음 → 정기점검 기준일 = 정밀점검 수행일, D 등급 1년에 3회 → 4개월(엔진 근사)
                .andExpect(jsonPath("$[?(@.inspectionType == 'REGULAR')].dueDate").value(p2.plusMonths(4).toString()))
        assertThat(jdbc.queryForObject("SELECT count(*) FROM fac.inspection_due WHERE building_id = ? "
                + "AND inspection_type = 'DETAILED' AND status = 'DONE'", Int::class.java, b))
                .`as`("최초(사용승인 기준)·B 회차 도래가 수행 완료로 종료").isEqualTo(2)
        assertThat(outboxCount("fac.grade.critical-detected", b)).isEqualTo(1)
        assertThat(outboxCount("fac.grade.recorded", b)).isEqualTo(2)
        assertThat(jdbc.queryForObject("SELECT payload->>'previousGrade' FROM core.outbox_event WHERE event_type = "
                + "'fac.grade.recorded' AND aggregate_id = ? AND payload->>'grade' = 'D'", String::class.java, b)).isEqualTo("B")
        mvc.perform(`as`(get("/api/v1/fac/buildings/" + b), pm, "PM"))
                .andExpect(jsonPath("$.useRestrictionFlag").value(true))
    }

    @Test
    @DisplayName("TC-FAC-005: 같은 rpt.report.published 이벤트 2회 수신 → 등급 이력 1건 (processed_event 멱등)")
    fun tcFac005_duplicateDelivery() {
        val b = register(pnu(), "합성 아파트 101동", "101동")
        classify(b, "CLASS2")
        val eventId = publishReport(b, "C", "REGULAR", today().minusDays(30))
        relay.pollOnce()
        // 재전달(at-least-once) — 같은 envelope 을 다시 받는다
        val payload = objectMapper.readTree(jdbc.queryForObject(
                "SELECT payload::text FROM core.outbox_event WHERE id = ?", String::class.java, eventId))
        val env = EventEnvelope(eventId, "rpt.report.published", 1, OffsetDateTime.now(ZoneOffset.UTC), "Report",
                UUID.randomUUID(), null, null, payload)
        TransactionTemplate(txManager).executeWithoutResult { _ -> events.publishEvent(env) }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM fac.grade_history WHERE building_id = ?", Int::class.java, b))
                .isEqualTo(1)
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core.processed_event WHERE consumer = ? AND event_id = ?",
                Int::class.java, ReportPublishedListener.CONSUMER, eventId)).isEqualTo(1)
    }

    @Test
    @DisplayName("TC-FAC-006: D-90 스캔을 같은 날 2회 → due-approaching 1건, 이후 D-30·OVERDUE 각 1건(멱등키)")
    fun tcFac006_dueScanIdempotent() {
        val b = register(pnu(), "합성 공공청사", "")
        classify(b, "CLASS2")
        // 정기점검(⚠️ 예시: A~C 6개월) — 도래일이 오늘+60일이 되도록 수행일 설정
        val performed = today().plusDays(60).minusMonths(6)
        publishReport(b, "B", "REGULAR", performed)
        relay.pollOnce()
        val dueDate = performed.plusMonths(6)

        dueScan.scan()
        dueScan.scan()
        assertThat(outboxCount("fac.inspection.due-approaching", b)).isEqualTo(1)
        val ev = jdbc.queryForMap("SELECT payload->>'threshold' AS t, payload->>'idempotencyKey' AS k, "
                + "payload->>'dueDate' AS d FROM core.outbox_event WHERE event_type = 'fac.inspection.due-approaching' "
                + "AND aggregate_id = ?", b)
        assertThat(ev["t"]).isEqualTo("90")
        assertThat(ev["d"]).isEqualTo(dueDate.toString())
        assertThat(ev["k"]).isEqualTo(b.toString() + ":REGULAR:" + dueDate + ":90")
        assertThat(jdbc.queryForObject("SELECT status FROM fac.inspection_due WHERE building_id = ? "
                + "AND inspection_type = 'REGULAR' AND status NOT IN ('DONE','CANCELLED')", String::class.java, b))
                .isEqualTo("APPROACHING_90")

        clock.advance(Duration.ofDays(35)) // 남은 25일 → D-30
        dueScan.scan()
        dueScan.scan()
        assertThat(outboxCount("fac.inspection.due-approaching", b)).isEqualTo(2)

        clock.advance(Duration.ofDays(30)) // 도래일 경과
        dueScan.scan()
        dueScan.scan()
        assertThat(outboxCount("fac.inspection.overdue", b)).isEqualTo(1)
        assertThat(jdbc.queryForList("SELECT threshold_days FROM fac.due_notification n JOIN fac.inspection_due d "
                + "ON d.id = n.due_id WHERE d.building_id = ? ORDER BY threshold_days DESC", Int::class.java, b))
                .containsExactly(90, 30, 0)
    }

    @Test
    @DisplayName("TC-FAC-007(통합): 애플리케이션 계정으로도 grade_history UPDATE 불가")
    fun tcFac007_viaApplication() {
        val b = register(pnu(), "합성 체육관", "")
        publishReport(b, "C", "DETAILED", today().minusDays(3))
        relay.pollOnce()
        org.assertj.core.api.Assertions.assertThatThrownBy {
                        jdbc.update("UPDATE fac.grade_history SET grade = 'A' WHERE building_id = ?", b) }
                .hasMessageContaining("append-only")
        assertThat(jdbc.queryForObject("SELECT grade FROM fac.grade_history WHERE building_id = ?", String::class.java, b))
                .isEqualTo("C")
    }

    @Test
    @DisplayName("FAC 권한(A2): CUSTOMER·EMPLOYEE 는 시설물 등록 불가, ENG 는 조회만")
    fun permissions() {
        for (role in java.util.List.of("CUSTOMER", "EMPLOYEE", "ENG")) {
            mvc.perform(`as`(postJson("/api/v1/fac/buildings", "{\"name\":\"x\"}"), actor(), role))
                    .andExpect(status().isForbidden())
        }
        mvc.perform(`as`(get("/api/v1/fac/buildings"), actor(), "ENG")).andExpect(status().isOk())
        assertThat(java.util.Map.of<Any, Any>()).isEmpty()
    }

    @Test
    @DisplayName("V0075: 폐기된 규칙을 가리키는 도래는 recomputeRetiredRules 가 원문 대조 규칙으로 다시 계산(최초 정밀점검 사용승인 + 48개월), 두 번째는 0건")
    fun recomputeDuesOnRetiredRules() {
        val b = register(pnu(), "합성 규칙 교체 청사", "")
        classify(b, "CLASS2")
        val active = jdbc.queryForMap("SELECT d.id, d.due_date, r.rule_code, r.verified FROM fac.inspection_due d " +
            "JOIN fac.inspection_cycle_rule r ON r.id = d.rule_id WHERE d.building_id = ? AND d.inspection_type = 'DETAILED' " +
            "AND d.status NOT IN ('DONE','LOST','CANCELLED')", b)
        assertThat(active["rule_code"]).isEqualTo("SITBEOP-CLASS2-DET-NG-L2026")   // 이력 없음 → 오늘 시점 규칙
        assertThat(active["verified"]).isEqualTo(true)
        assertThat(active["due_date"].toString()).isEqualTo("1999-06-30")          // 1995-06-30 + 48개월(별표 3 비고 5)
        // 옛 예시 규칙(V0006, 폐기)으로 계산된 것처럼 되돌린다
        jdbc.update("UPDATE fac.inspection_due SET rule_id = (SELECT id FROM fac.inspection_cycle_rule " +
            "WHERE rule_code = 'SITBEOP-CLASS2-DET-NG-v2018'), due_date = DATE '1998-06-30' WHERE id = ?", active["id"])
        assertThat(cycle.recomputeRetiredRules(500)).isGreaterThanOrEqualTo(1)
        assertThat(jdbc.queryForObject("SELECT d.due_date::text || '/' || r.rule_code FROM fac.inspection_due d " +
            "JOIN fac.inspection_cycle_rule r ON r.id = d.rule_id WHERE d.building_id = ? AND d.inspection_type = 'DETAILED' " +
            "AND d.status NOT IN ('DONE','LOST','CANCELLED')", String::class.java, b))
            .isEqualTo("1999-06-30/SITBEOP-CLASS2-DET-NG-L2026")
        assertThat(jdbc.queryForObject("SELECT status FROM fac.inspection_due WHERE id = ?", String::class.java,
            active["id"])).isEqualTo("CANCELLED")
        assertThat(cycle.recomputeRetiredRules(500)).isEqualTo(0)
    }

    companion object {
        private val PNU_SEQ = AtomicLong(System.nanoTime() % 1_000_000_000L)

        private fun pnu(): String {
            return "11%017d".format(PNU_SEQ.incrementAndGet())
        }
    }
}
