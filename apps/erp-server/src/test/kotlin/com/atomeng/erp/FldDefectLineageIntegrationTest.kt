package com.atomeng.erp

import com.atomeng.common.events.OutboxRelay
import com.atomeng.erp.support.IntegrationTestBase
import com.atomeng.erp.support.RptFlow
import com.fasterxml.jackson.databind.JsonNode
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post

/**
 * 결함 계보(같은 균열을 회차마다 잇기) 통합 시험 — 회차 3개(730일 · 365일 전 · 오늘)에 같은 기둥 균열 + 방해 결함을 push 하고
 * 후보 제안 → 연결(이벤트 누적) → 승계 상태 정정 · 멱등 → 진행 속도(mm/년) · 진행성 → 오류 규칙 → 해제 → 재구축 · 시설물 목록.
 * 데이터는 전부 합성.
 */
class FldDefectLineageIntegrationTest : IntegrationTestBase() {

    @Autowired
    lateinit var relay: OutboxRelay

    lateinit var flow: RptFlow

    @BeforeEach
    fun setUp() {
        clock.reset()
        flow = RptFlow(mvc, jdbc, objectMapper, relay)
    }

    private fun call(b: MockHttpServletRequestBuilder, actor: UUID, role: String, expect: Int): JsonNode =
        flow.call(b, actor, role, expect)

    private fun json(b: MockHttpServletRequestBuilder, body: String): MockHttpServletRequestBuilder =
        b.contentType(MediaType.APPLICATION_JSON).content(body)

    private fun today(): LocalDate = LocalDate.now(clock.withZone(SEOUL))

    private fun building(): UUID {
        val site = UUID.randomUUID()
        val b = UUID.randomUUID()
        val by = UUID.randomUUID()
        jdbc.update("INSERT INTO fac.site(id, name, created_by, updated_by) VALUES (?, '합성 계보 단지', ?, ?)", site, by, by)
        jdbc.update("INSERT INTO fac.building(id, site_id, name, status, data_source, created_by, updated_by) " +
            "VALUES (?, ?, '합성 계보 본관', 'ACTIVE', 'MANUAL', ?, ?)", b, site, by, by)
        return b
    }

    private fun node(building: UUID, parent: UUID?, type: String, memberType: String?, code: String): UUID {
        val id = UUID.randomUUID()
        val by = UUID.randomUUID()
        val path = if (parent == null) "l" + SEQ.incrementAndGet() else
            jdbc.queryForObject("SELECT path::text FROM fac.location_node WHERE id = ?", String::class.java, parent) +
                ".l" + SEQ.incrementAndGet()
        jdbc.update("""
            INSERT INTO fac.location_node(id, building_id, parent_id, node_type, member_type, code, name, path, created_by, updated_by)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?::public.ltree, ?, ?)""".trimIndent(),
            id, building, parent, type, memberType, code, "합성 $code", path, by, by)
        return id
    }

    private data class Fx(val pm: UUID, val eng: UUID, val project: UUID, val building: UUID, val col1: UUID, val col2: UUID)

    private fun fixture(): Fx {
        val pm = flow.employee("LIN-PM")
        val eng = flow.employee("LIN-ENG")
        val project = flow.project(pm)
        flow.member(project, eng, "PART")
        val b = building()
        val floor = node(b, null, "FLOOR", null, "1F")
        return Fx(pm, eng, project, b, node(b, floor, "MEMBER", "COL", "1F-C1"), node(b, floor, "MEMBER", "COL", "1F-C2"))
    }

    /** 회차(시작일) + 구역(ENG 배정) → (회차, 구역) */
    private fun round(f: Fx, no: Int, startedOn: LocalDate): Pair<UUID, UUID> {
        val r = call(json(post("/api/v1/fld/rounds"), """{"projectId":"${f.project}","buildingId":"${f.building}",
            "roundNo":$no,"surveyType":"PRECISE_INSPECTION","startedOn":"$startedOn"}"""), f.pm, "PM", 201)
        val round = UUID.fromString(r.get("id").asText())
        val z = call(json(post("/api/v1/fld/rounds/$round/zones"), """{"zoneName":"1F","assigneeId":"${f.eng}"}"""),
            f.pm, "PM", 201)
        return Pair(round, UUID.fromString(z.get("id").asText()))
    }

    /** 결함 1건(유형 · 부재 · 좌표 · 폭 · 길이, 측정일 = on) */
    private fun defect(f: Fx, rz: Pair<UUID, UUID>, type: String, node: UUID, u: Double, w: String, l: String, on: LocalDate): UUID {
        val d = UUID.randomUUID()
        val at = on.atTime(10, 0).atZone(SEOUL).toOffsetDateTime().toString()
        val ms = clock.instant().toEpochMilli()
        val c = SEQ.incrementAndGet() % 9000
        fun hlc(i: Int) = "%016d:%04d:lin".format(ms, c + i)
        val item2 = if (type == "CRK") "length_m" else "area_m2"
        val body = """
            {"deviceId":"${UUID.randomUUID()}","roundId":"${rz.first}","clientLastPulledSeq":0,"ops":[
             {"opId":"${UUID.randomUUID()}","defectId":"$d","eventType":"DefectCreated","hlc":"${hlc(0)}",
              "payload":{"zoneId":"${rz.second}","typeCode":"$type","locationNodeId":"$node",
                         "geomNorm":{"type":"LineString","coords":[[$u,0.30],[${u + 0.02},0.31]]}}},
             {"opId":"${UUID.randomUUID()}","defectId":"$d","eventType":"DefectMeasured","hlc":"${hlc(1)}",
              "payload":{"item":"width_mm","value":$w,"unit":"mm","method":"VISUAL","measuredAt":"$at"}},
             {"opId":"${UUID.randomUUID()}","defectId":"$d","eventType":"DefectMeasured","hlc":"${hlc(2)}",
              "payload":{"item":"$item2","value":$l,"unit":"m","method":"VISUAL","measuredAt":"$at"}}]}"""
        val r = call(json(post("/api/v1/fld/sync/push"), body), f.eng, "ENG", 200)
        assertThat(r.findValuesAsText("status")).containsOnly("ACCEPTED")
        return d
    }

    private fun link(f: Fx, next: UUID, prev: UUID, succession: String, expect: Int): JsonNode =
        call(json(post("/api/v1/fld/defects/$next/lineage"), """{"prevDefectId":"$prev","succession":"$succession"}"""),
            f.eng, "ENG", expect)

    @Test
    @DisplayName("계보: 후보(같은 기둥 STRONG · 추천 PROGRESSED) → 연결 · 정정 · 멱등 → 0.075mm/년 PROGRESSING → 규칙 위반 422/409 → 해제 · 재구축 · 목록")
    fun lineageLifecycle() {
        val f = fixture()
        val t = today()
        val r1 = round(f, 1, t.minusDays(730))
        val r2 = round(f, 2, t.minusDays(365))
        val r3 = round(f, 3, t)
        val d1 = defect(f, r1, "CRK", f.col1, 0.40, "0.20", "1.10", t.minusDays(730))
        val d2 = defect(f, r2, "CRK", f.col1, 0.41, "0.25", "1.30", t.minusDays(365))
        val d2b = defect(f, r2, "CRK", f.col2, 0.80, "0.10", "0.50", t.minusDays(365))   // 다른 기둥(방해)
        val leak = defect(f, r2, "LEK", f.col1, 0.41, "0.10", "0.30", t.minusDays(365))   // 다른 유형
        val d3 = defect(f, r3, "CRK", f.col1, 0.41, "0.35", "1.50", t)

        // 후보: 같은 기둥 d2 가 1위(STRONG, 폭 +0.10 → PROGRESSED), 다른 기둥 d2b 는 낮은 점수, 다른 유형 · 같은 회차는 제외
        val cand = call(get("/api/v1/fld/defects/$d3/lineage/candidates"), f.eng, "ENG", 200)
        val ids = cand.get("candidates").map { it.get("defectId").asText() }
        assertThat(ids.first()).isEqualTo(d2.toString())
        assertThat(ids).doesNotContain(leak.toString(), d3.toString())
        assertThat(cand.at("/candidates/0/level").asText()).isEqualTo("STRONG")
        assertThat(cand.at("/candidates/0/suggestedSuccession").asText()).isEqualTo("PROGRESSED")
        assertThat(cand.at("/candidates/0/memberCode").asText()).isEqualTo("1F-C1")
        if (ids.contains(d2b.toString())) {
            val i = ids.indexOf(d2b.toString())
            assertThat(cand.get("candidates").get(i).get("score").decimalValue())
                .isLessThan(cand.at("/candidates/0/score").decimalValue())
        }

        // 연결 d2 → d3, d1 → d2(처음 UNCHANGED → PROGRESSED 정정 = 새 이벤트), 같은 요청 반복은 replayed
        link(f, d3, d2, "PROGRESSED", 200)
        link(f, d2, d1, "UNCHANGED", 200)
        link(f, d2, d1, "PROGRESSED", 200)
        val again = link(f, d2, d1, "PROGRESSED", 200)
        assertThat(again.get("replayed").asBoolean()).isTrue()
        assertThat(jdbc.queryForObject("SELECT count(*) FROM fld.defect_lineage_event WHERE building_id = ?",
            Int::class.java, f.building)).isEqualTo(3)

        // 사슬: 어느 결함에서 봐도 d1 → d2 → d3, 폭 0.20 → 0.35mm / 730일 = 0.075mm/년, 길이 400mm → 200.137mm/년
        val tl = call(get("/api/v1/fld/defects/$d1/lineage"), f.eng, "ENG", 200)
        assertThat(tl.get("points").map { it.get("defectId").asText() })
            .containsExactly(d1.toString(), d2.toString(), d3.toString())
        assertThat(tl.at("/summary/rates/widthMmPerYear").decimalValue()).isEqualByComparingTo("0.075")
        assertThat(tl.at("/summary/rates/lengthMmPerYear").decimalValue()).isEqualByComparingTo("200.137")
        assertThat(tl.at("/summary/rates/days").asInt()).isEqualTo(730)
        assertThat(tl.at("/summary/assessment").asText()).isEqualTo("PROGRESSING")
        assertThat(tl.at("/points/1/succession").asText()).isEqualTo("PROGRESSED")
        assertThat(tl.at("/points/2/sincePrevious/widthMmPerYear").decimalValue()).isEqualByComparingTo("0.100")
        assertThat(tl.at("/points/0/observedOn").asText()).isEqualTo(t.minusDays(730).toString())
        assertThat(tl.get("events")).hasSize(3)

        // 규칙: 나중 결함을 이전으로 422 · 다른 유형 422 · 이미 다른 이전 결함과 연결 409 · 이미 이어진 이전 결함 409 ·
        //       잘못된 승계 상태 422 · 사유 없는 해제 422 · 범위 밖 기술자 403
        link(f, d1, d3, "PROGRESSED", 422)
        link(f, d3, leak, "PROGRESSED", 422)
        assertThat(link(f, d3, d2b, "PROGRESSED", 409).get("code").asText()).isEqualTo("FLD-409-001")
        link(f, d2b, d1, "PROGRESSED", 409)   // d1 은 이미 d2 로 이어짐(앞 · 뒤 1:1)
        link(f, d3, d2, "SAME", 422)
        call(json(post("/api/v1/fld/defects/$d3/lineage:unlink"), "{\"reason\":\"짧음\"}"), f.eng, "ENG", 422)
        val outsider = flow.employee("LIN-OUT")
        call(get("/api/v1/fld/defects/$d3/lineage"), outsider, "ENG", 403)
        call(json(post("/api/v1/fld/defects/$d3/lineage"), """{"prevDefectId":"$d2","succession":"PROGRESSED"}"""),
            outsider, "ENG", 403)

        // 이벤트는 고칠 수 없다(append-only)
        assertThatThrownBy { jdbc.update("UPDATE fld.defect_lineage_event SET succession = 'UNCHANGED' WHERE building_id = ?", f.building) }
            .hasMessageContaining("append-only")

        // 해제: d3 은 혼자, 이벤트는 남는다(LINKED 3 + UNLINKED 1)
        val un = call(json(post("/api/v1/fld/defects/$d3/lineage:unlink"), "{\"reason\":\"(합성) 다른 균열로 재판정\"}"),
            f.eng, "ENG", 200)
        assertThat(un.get("points")).hasSize(1)
        assertThat(un.at("/summary/assessment").asText()).isEqualTo("INSUFFICIENT")
        assertThat(jdbc.queryForObject("SELECT count(*) FROM fld.defect_lineage_event WHERE building_id = ?",
            Int::class.java, f.building)).isEqualTo(4)

        // 재구축: 이벤트 → 표가 같은 결과(연결 1: d1 → d2)
        val snap = jdbc.queryForList("SELECT next_defect_id, prev_defect_id, succession, linked_seq FROM fld.defect_lineage " +
            "WHERE building_id = ? ORDER BY next_defect_id", f.building)
        val rb = call(post("/api/v1/fld/buildings/${f.building}/lineages:rebuild"), UUID.randomUUID(), "SYSADMIN", 200)
        assertThat(rb.get("after").asInt()).isEqualTo(1)
        assertThat(jdbc.queryForList("SELECT next_defect_id, prev_defect_id, succession, linked_seq FROM fld.defect_lineage " +
            "WHERE building_id = ? ORDER BY next_defect_id", f.building)).isEqualTo(snap)
        call(post("/api/v1/fld/buildings/${f.building}/lineages:rebuild"), f.pm, "PM", 403)

        // 시설물 계보 목록: 사슬 1개(d1 → d2), 365일 · 폭 0.05mm/년 → PROGRESSING(기준 0.050 이상)
        val list = call(get("/api/v1/fld/buildings/${f.building}/lineages"), f.pm, "PM", 200)
        assertThat(list).hasSize(1)
        assertThat(list.at("/0/rootDefectId").asText()).isEqualTo(d1.toString())
        assertThat(list.at("/0/points").asInt()).isEqualTo(2)
        assertThat(list.at("/0/latest/defectId").asText()).isEqualTo(d2.toString())
        assertThat(call(get("/api/v1/fld/buildings/${f.building}/lineages"), outsider, "ENG", 200)).isEmpty()
        call(get("/api/v1/fld/buildings/${UUID.randomUUID()}/lineages"), f.pm, "PM", 404)
    }

    private fun carry(f: Fx, round: UUID, prev: UUID, status: String, reason: String?, expect: Int, actor: UUID = f.eng): JsonNode {
        val r = if (reason == null) "" else ",\"reason\":\"$reason\""
        return call(json(post("/api/v1/fld/rounds/$round/lineage/carry"), """{"prevDefectId":"$prev","status":"$status"$r}"""),
            actor, "ENG", expect)
    }

    @Test
    @DisplayName("승계 상태 5종(V0077): carry 지정 · 정정 · 멱등 · 사유 · RECURRED 거부 · 연결과 carry 충돌 409 두 가지 · 지우기 · 매칭 응답 · 재구축")
    fun carryStatusFive() {
        val f = fixture()
        val t = today()
        val r1 = round(f, 1, t.minusDays(730))
        val r2 = round(f, 2, t.minusDays(365))
        val r3 = round(f, 3, t)
        val d1 = defect(f, r1, "CRK", f.col1, 0.40, "0.20", "1.10", t.minusDays(730))
        val x1 = defect(f, r1, "CRK", f.col2, 0.80, "0.10", "0.50", t.minusDays(730))   // 이번에 못 찾은 이전 결함
        val d2 = defect(f, r2, "CRK", f.col1, 0.41, "0.25", "1.30", t.minusDays(365))
        val y2 = defect(f, r2, "CRK", f.col2, 0.10, "0.10", "0.50", t.minusDays(365))
        val d3 = defect(f, r3, "CRK", f.col1, 0.41, "0.35", "1.50", t)
        link(f, d2, d1, "PROGRESSED", 200)

        // 연결에는 연결용 3종만: RECURRED(옛 값) · DISAPPEARED(다음 결함 없음) → 422
        link(f, y2, x1, "RECURRED", 422)
        link(f, y2, x1, "DISAPPEARED", 422)

        // 매칭 응답: 못 찾은 이전 결함에 carryStatus(아직 null) · carryPending · 5종 목록
        val m0 = call(get("/api/v1/fld/rounds/${r2.first}/lineage/matches?prevRoundId=${r1.first}"), f.eng, "ENG", 200)
        assertThat(m0.get("successions").get("all").map { it.asText() })
            .containsExactly("PROGRESSED", "UNCHANGED", "REPAIRED", "DISAPPEARED", "INACCESSIBLE")
        assertThat(m0.get("thresholds").get("note").asText()).contains("05 FSD B7.4")

        // 거부: 사유 없는 접근 불가 · 짧은 사유 · 옛 값 · 연결용 상태 · 같은 회차 결함 · 회차보다 나중 결함 · 범위 밖 기술자
        carry(f, r2.first, x1, "INACCESSIBLE", null, 422)
        carry(f, r2.first, x1, "INACCESSIBLE", "짧음", 422)
        carry(f, r2.first, x1, "RECURRED", null, 422)
        carry(f, r2.first, x1, "PROGRESSED", null, 422)
        carry(f, r2.first, y2, "DISAPPEARED", null, 422)
        carry(f, r2.first, d3, "DISAPPEARED", null, 422)
        carry(f, r2.first, x1, "DISAPPEARED", null, 403, flow.employee("LIN-OUT2"))

        // 지정 → 같은 요청 멱등 → 정정(접근 불가 + 사유) = 이벤트 2개
        val c1 = carry(f, r2.first, x1, "DISAPPEARED", null, 200)
        assertThat(c1.get("status").asText()).isEqualTo("DISAPPEARED")
        assertThat(carry(f, r2.first, x1, "DISAPPEARED", null, 200).get("replayed").asBoolean()).isTrue()
        val c2 = carry(f, r2.first, x1, "INACCESSIBLE", "(합성) 천장 마감재 미철거", 200)
        assertThat(c2.get("status").asText()).isEqualTo("INACCESSIBLE")
        assertThat(c2.get("events")).hasSize(2)

        // 매칭: x1 은 매칭에서 빠지고 확인 대상에 상태와 함께, 지정 대기 0
        val m1 = call(get("/api/v1/fld/rounds/${r2.first}/lineage/matches?prevRoundId=${r1.first}"), f.eng, "ENG", 200)
        val ux = m1.get("unmatchedPrev").first { it.get("defectId").asText() == x1.toString() }
        assertThat(ux.get("carryStatus").asText()).isEqualTo("INACCESSIBLE")
        assertThat(m1.get("carryPending").asInt()).isEqualTo(0)
        assertThat(m1.get("proposals").map { it.at("/prev/defectId").asText() }).doesNotContain(x1.toString())

        // 충돌 409: carry 가 있는 이전 결함을 이 회차 결함에 연결 · 이 회차에서 이미 이어진 이전 결함(d1 → d2)에 carry
        assertThat(link(f, y2, x1, "UNCHANGED", 409).get("code").asText()).isEqualTo("FLD-409-001")
        carry(f, r2.first, d1, "REPAIRED", null, 409)

        // 이벤트는 고칠 수 없다(append-only) · DB 도 새 RECURRED 연결 이벤트를 막는다(NOT VALID CHECK)
        assertThatThrownBy { jdbc.update("UPDATE fld.defect_carry_event SET status = 'REPAIRED' WHERE building_id = ?", f.building) }
            .hasMessageContaining("append-only")
        assertThatThrownBy {
            jdbc.update("INSERT INTO fld.defect_lineage_event(event_id, event_type, building_id, prev_defect_id, next_defect_id, " +
                "succession, actor_id, at) VALUES (?, 'LINKED', ?, ?, ?, 'RECURRED', ?, now())",
                UUID.randomUUID(), f.building, x1, y2, f.eng)
        }.hasMessageContaining("ck_lineage_succession_link3")

        // 재구축: carry 프로젝션이 같은 결과
        val snap = jdbc.queryForList("SELECT round_id, prev_defect_id, status, reason, set_seq FROM fld.defect_carry " +
            "WHERE building_id = ? ORDER BY prev_defect_id", f.building)
        val rb = call(post("/api/v1/fld/buildings/${f.building}/lineages:rebuild"), UUID.randomUUID(), "SYSADMIN", 200)
        assertThat(rb.get("carryAfter").asInt()).isEqualTo(1)
        assertThat(rb.get("carryEvents").asInt()).isEqualTo(2)
        assertThat(jdbc.queryForList("SELECT round_id, prev_defect_id, status, reason, set_seq FROM fld.defect_carry " +
            "WHERE building_id = ? ORDER BY prev_defect_id", f.building)).isEqualTo(snap)

        // 지우기: 짧은 사유 422 → 사유와 함께 지우기 → 연결 가능 → 다시 지우기 404
        call(json(post("/api/v1/fld/rounds/${r2.first}/lineage/carry:clear"), """{"prevDefectId":"$x1","reason":"짧음"}"""),
            f.eng, "ENG", 422)
        val cl = call(json(post("/api/v1/fld/rounds/${r2.first}/lineage/carry:clear"),
            """{"prevDefectId":"$x1","reason":"(합성) 재조사로 위치 확인"}"""), f.eng, "ENG", 200)
        assertThat(cl.get("status").isNull).isTrue()
        assertThat(cl.get("events")).hasSize(3)
        link(f, y2, x1, "UNCHANGED", 200)
        call(json(post("/api/v1/fld/rounds/${r2.first}/lineage/carry:clear"),
            """{"prevDefectId":"$x1","reason":"(합성) 다시 지우기"}"""), f.eng, "ENG", 404)
    }

    /** ENG 기기에서 op 몇 개를 그대로 push(결과 상태 목록) */
    private fun pushOps(f: Fx, round: UUID, vararg ops: String): List<String> {
        val body = """{"deviceId":"${UUID.randomUUID()}","roundId":"$round","clientLastPulledSeq":0,"ops":[${ops.joinToString(",")}]}"""
        return call(json(post("/api/v1/fld/sync/push"), body), f.eng, "ENG", 200).findValuesAsText("status")
    }

    private fun op(defect: UUID, type: String, payload: String): String {
        val hlc = "%016d:%04d:lck".format(clock.instant().toEpochMilli(), SEQ.incrementAndGet() % 9000)
        return """{"opId":"${UUID.randomUUID()}","defectId":"$defect","eventType":"$type","hlc":"$hlc","payload":$payload}"""
    }

    @Test
    @DisplayName("구역 잠금 TC-FLD-011 \"미지정 승계 0\": 회차 마지막 구역만 검사 → 섞이면 422-002 · 승계만 남으면 422-005(목록 · 직전 회차) → 연결 · carry 지정 뒤 잠금 · 회차 완료")
    fun lockRequiresCarry() {
        val f = fixture()
        val t = today()
        val r1 = round(f, 1, t.minusDays(365))
        val a = defect(f, r1, "CRK", f.col1, 0.40, "0.20", "1.10", t.minusDays(365))
        val b = defect(f, r1, "CRK", f.col2, 0.80, "0.10", "0.50", t.minusDays(365))
        val c = defect(f, r1, "CRK", f.col2, 0.10, "0.10", "0.40", t.minusDays(365))
        // 첫 회차는 직전 회차가 없어 승계 검사 없음
        call(get("/api/v1/fld/zones/${r1.second}/lock-check"), f.pm, "PM", 200).let {
            assertThat(it.get("ready").asBoolean()).isTrue()
        }
        call(post("/api/v1/fld/zones/${r1.second}/lock"), f.pm, "PM", 200)

        val r2 = round(f, 2, t)
        val z2 = UUID.fromString(call(json(post("/api/v1/fld/rounds/${r2.first}/zones"), """{"zoneName":"2F","assigneeId":"${f.eng}"}"""),
            f.pm, "PM", 201).get("id").asText())
        val n = defect(f, r2, "CRK", f.col1, 0.41, "0.30", "1.30", t)
        val draft = UUID.randomUUID()
        assertThat(pushOps(f, r2.first, op(draft, "DefectCreated", """{"zoneId":"$z2","typeCode":"SPA","locationNodeId":"${f.col2}",
            "geomNorm":{"type":"LineString","coords":[[0.5,0.5],[0.52,0.5]]}}"""))).containsOnly("ACCEPTED")

        // 다른 구역(z2)이 아직 열려 있으면 첫 구역은 승계와 상관없이 잠근다
        assertThat(call(get("/api/v1/fld/zones/${r2.second}/lock-check"), f.pm, "PM", 200).get("ready").asBoolean()).isTrue()
        call(post("/api/v1/fld/zones/${r2.second}/lock"), f.pm, "PM", 200)

        // 마지막 구역: 필수값 누락 + 승계 미지정 3건 → 기존 코드로 한 번에, 승계 항목 · 직전 회차를 함께
        val mixed = call(post("/api/v1/fld/zones/$z2/lock"), f.pm, "PM", 422)
        assertThat(mixed.get("code").asText()).isEqualTo("FLD-422-002")
        assertThat(mixed.get("issues").map { it.get("kind").asText() })
            .containsExactlyInAnyOrder("REQUIRED_MISSING", "LINEAGE_CARRY_PENDING", "LINEAGE_CARRY_PENDING", "LINEAGE_CARRY_PENDING")
        assertThat(mixed.get("carryPending").asInt()).isEqualTo(3)
        assertThat(mixed.get("previousRoundId").asText()).isEqualTo(r1.first.toString())

        assertThat(pushOps(f, r2.first, op(draft, "DefectRemoved", """{"reason":"중복 기록 정리"}"""))).containsOnly("ACCEPTED")
        val only = call(post("/api/v1/fld/zones/$z2/lock"), f.pm, "PM", 422)
        assertThat(only.get("code").asText()).isEqualTo("FLD-422-005")
        assertThat(only.get("reason").asText()).isEqualTo("FLD_LINEAGE_CARRY_PENDING")
        assertThat(only.get("roundId").asText()).isEqualTo(r2.first.toString())
        assertThat(only.get("issues").map { it.get("defectId").asText() })
            .containsExactlyInAnyOrder(a.toString(), b.toString(), c.toString())
        assertThat(only.at("/issues/0/previousRoundId").asText()).isEqualTo(r1.first.toString())
        assertThat(only.at("/issues/0/defectCode").asText()).startsWith("CRK-")

        // 매칭 응답: 직전 회차 · 잠금 기준 미지정 수(제안 짝도 확정 전이라 센다)
        val m0 = call(get("/api/v1/fld/rounds/${r2.first}/lineage/matches"), f.eng, "ENG", 200)
        assertThat(m0.get("previousRoundId").asText()).isEqualTo(r1.first.toString())
        val m1 = call(get("/api/v1/fld/rounds/${r2.first}/lineage/matches?prevRoundId=${r1.first}"), f.eng, "ENG", 200)
        assertThat(m1.get("lockPending").asInt()).isEqualTo(3)
        assertThat(m1.get("proposals").map { it.at("/prev/defectId").asText() }).contains(a.toString())

        // 연결 1 · carry 1 → 1건 남음(lock-check 로 미리 본다)
        link(f, n, a, "PROGRESSED", 200)
        carry(f, r2.first, b, "DISAPPEARED", null, 200)
        val chk = call(get("/api/v1/fld/zones/$z2/lock-check"), f.pm, "PM", 200)
        assertThat(chk.get("ready").asBoolean()).isFalse()
        assertThat(chk.get("issues").map { it.get("defectId").asText() }).containsExactly(c.toString())
        assertThat(call(get("/api/v1/fld/rounds/${r2.first}/lineage/matches?prevRoundId=${r1.first}"), f.eng, "ENG", 200)
            .get("lockPending").asInt()).isEqualTo(1)
        call(post("/api/v1/fld/zones/$z2/lock"), f.pm, "PM", 422)

        carry(f, r2.first, c, "INACCESSIBLE", "가설 비계로 접근 불가", 200)
        assertThat(call(post("/api/v1/fld/zones/$z2/lock"), f.pm, "PM", 200).get("status").asText()).isEqualTo("LOCKED")
        assertThat(jdbc.queryForObject("SELECT status FROM fld.survey_round WHERE id = ?", String::class.java, r2.first))
            .isEqualTo("COMPLETED")
    }

    @Test
    @DisplayName("오래된 미해결(사용자 결정 2026-12-04): 2회차 전 접근 불가로 남은 결함은 이번 회차 잠금 422-005(stale) → 매칭 '오래된 미해결' 절 → 다시 지정 뒤 잠금 · 해소된 결함은 묻지 않음")
    fun lockAsksStaleInaccessible() {
        val f = fixture()
        val t = today()
        val r1 = round(f, 1, t.minusDays(730))
        val k = defect(f, r1, "CRK", f.col1, 0.40, "0.20", "1.10", t.minusDays(730))
        val s = defect(f, r1, "CRK", f.col2, 0.80, "0.10", "0.50", t.minusDays(730))    // 2회차에 접근 불가 → 3회차에 다시 묻는다
        val g = defect(f, r1, "CRK", f.col2, 0.10, "0.10", "0.40", t.minusDays(730))    // 2회차에 미발견(해소) → 묻지 않는다
        call(post("/api/v1/fld/zones/${r1.second}/lock"), f.pm, "PM", 200)

        // 2회차: k → d2 연결 · s 접근 불가 · g 미발견 → 잠금 통과(직전 회차 결함 모두 지정)
        val r2 = round(f, 2, t.minusDays(365))
        val d2 = defect(f, r2, "CRK", f.col1, 0.41, "0.25", "1.30", t.minusDays(365))
        link(f, d2, k, "PROGRESSED", 200)
        carry(f, r2.first, s, "INACCESSIBLE", "(합성) 가설 비계 미설치", 200)
        carry(f, r2.first, g, "DISAPPEARED", null, 200)
        call(post("/api/v1/fld/zones/${r2.second}/lock"), f.pm, "PM", 200)

        // 3회차: 직전 회차(2회차) 결함 d2 는 연결 → 직전 검사는 통과, 1회차 s 는 오래된 미해결로 422-005
        val r3 = round(f, 3, t)
        val d3 = defect(f, r3, "CRK", f.col1, 0.41, "0.35", "1.50", t)
        link(f, d3, d2, "PROGRESSED", 200)
        val chk = call(get("/api/v1/fld/zones/${r3.second}/lock-check"), f.pm, "PM", 200)
        assertThat(chk.get("ready").asBoolean()).isFalse()
        assertThat(chk.get("warnings")).isEmpty()   // 설정 켜짐(기본): 경고가 아니라 사유
        val blocked = call(post("/api/v1/fld/zones/${r3.second}/lock"), f.pm, "PM", 422)
        assertThat(blocked.get("code").asText()).isEqualTo("FLD-422-005")
        assertThat(blocked.get("previousRoundId").asText()).isEqualTo(r2.first.toString())
        assertThat(blocked.get("carryPending").asInt()).isEqualTo(1)
        assertThat(blocked.get("staleOpen").asInt()).isEqualTo(1)
        assertThat(blocked.at("/issues/0/defectId").asText()).isEqualTo(s.toString())
        assertThat(blocked.at("/issues/0/stale").asBoolean()).isTrue()
        assertThat(blocked.at("/issues/0/lastCarryRoundId").asText()).isEqualTo(r2.first.toString())
        assertThat(blocked.at("/issues/0/lastCarryStatus").asText()).isEqualTo("INACCESSIBLE")

        // 매칭 응답: 오래된 미해결 절(s 만, 이번 회차 상태 null) · 잠금 기준 미지정에 포함
        val m0 = call(get("/api/v1/fld/rounds/${r3.first}/lineage/matches?prevRoundId=${r2.first}"), f.eng, "ENG", 200)
        assertThat(m0.get("staleOpen").map { it.get("defectId").asText() }).containsExactly(s.toString())
        assertThat(m0.at("/staleOpen/0/carryStatus").isNull).isTrue()
        assertThat(m0.at("/staleOpen/0/lastCarryRoundNo").asInt()).isEqualTo(2)
        assertThat(m0.at("/staleOpen/0/lastCarryReason").asText()).isEqualTo("(합성) 가설 비계 미설치")
        assertThat(m0.get("stalePending").asInt()).isEqualTo(1)
        assertThat(m0.get("lockPending").asInt()).isEqualTo(1)
        assertThat(m0.get("lockPendingDefectIds").map { it.asText() }).containsExactly(s.toString())

        // 이번 회차에서 다시 접근 불가로 지정 → 절에 상태와 함께 남고 대기 0 → 잠금 · 회차 완료
        carry(f, r3.first, s, "INACCESSIBLE", "(합성) 비계 여전히 미설치", 200)
        val m1 = call(get("/api/v1/fld/rounds/${r3.first}/lineage/matches?prevRoundId=${r2.first}"), f.eng, "ENG", 200)
        assertThat(m1.at("/staleOpen/0/carryStatus").asText()).isEqualTo("INACCESSIBLE")
        assertThat(m1.get("stalePending").asInt()).isEqualTo(0)
        assertThat(m1.get("lockPending").asInt()).isEqualTo(0)
        val locked = call(post("/api/v1/fld/zones/${r3.second}/lock"), f.pm, "PM", 200)
        assertThat(locked.get("status").asText()).isEqualTo("LOCKED")
        assertThat(locked.get("warnings")).isEmpty()
        assertThat(jdbc.queryForObject("SELECT status FROM fld.survey_round WHERE id = ?", String::class.java, r3.first))
            .isEqualTo("COMPLETED")
    }

    private companion object {
        val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")
        val SEQ = AtomicInteger()
    }
}
