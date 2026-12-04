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
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post

/**
 * 구역 잠금 승계 검사를 끈 설정(`atom.fld.lineage.lock-requires-carry=false`, 사용자 결정 2026-12-04) 통합 시험 —
 * 승계 미지정(직전 회차 · 오래된 미해결)이 있어도 잠금은 통과하고, 응답 warnings 에 목록 · core.audit_log 에 우회 기록이 남는다.
 * 설정이 다른 Spring 컨텍스트라 별도 클래스로 둔다. 켜진 경우는 FldDefectLineageIntegrationTest. 데이터는 전부 합성.
 */
@TestPropertySource(properties = ["atom.fld.lineage.lock-requires-carry=false"])
class FldLineageLockCarryOffIntegrationTest : IntegrationTestBase() {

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

    private data class Fx(val pm: UUID, val eng: UUID, val project: UUID, val building: UUID, val col1: UUID, val col2: UUID)

    private fun fixture(): Fx {
        val pm = flow.employee("LOF-PM")
        val eng = flow.employee("LOF-ENG")
        val project = flow.project(pm)
        flow.member(project, eng, "PART")
        val site = UUID.randomUUID()
        val b = UUID.randomUUID()
        val by = UUID.randomUUID()
        jdbc.update("INSERT INTO fac.site(id, name, created_by, updated_by) VALUES (?, '합성 잠금 단지', ?, ?)", site, by, by)
        jdbc.update("INSERT INTO fac.building(id, site_id, name, status, data_source, created_by, updated_by) " +
            "VALUES (?, ?, '합성 잠금 본관', 'ACTIVE', 'MANUAL', ?, ?)", b, site, by, by)
        val floor = node(b, null, "FLOOR", null, "1F")
        return Fx(pm, eng, project, b, node(b, floor, "MEMBER", "COL", "1F-C1"), node(b, floor, "MEMBER", "COL", "1F-C2"))
    }

    private fun node(building: UUID, parent: UUID?, type: String, memberType: String?, code: String): UUID {
        val id = UUID.randomUUID()
        val by = UUID.randomUUID()
        val path = if (parent == null) "o" + SEQ.incrementAndGet() else
            jdbc.queryForObject("SELECT path::text FROM fac.location_node WHERE id = ?", String::class.java, parent) +
                ".o" + SEQ.incrementAndGet()
        jdbc.update("""
            INSERT INTO fac.location_node(id, building_id, parent_id, node_type, member_type, code, name, path, created_by, updated_by)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?::public.ltree, ?, ?)""".trimIndent(),
            id, building, parent, type, memberType, code, "합성 $code", path, by, by)
        return id
    }

    private fun round(f: Fx, no: Int, startedOn: LocalDate): Pair<UUID, UUID> {
        val r = call(json(post("/api/v1/fld/rounds"), """{"projectId":"${f.project}","buildingId":"${f.building}",
            "roundNo":$no,"surveyType":"PRECISE_INSPECTION","startedOn":"$startedOn"}"""), f.pm, "PM", 201)
        val round = UUID.fromString(r.get("id").asText())
        val z = call(json(post("/api/v1/fld/rounds/$round/zones"), """{"zoneName":"1F","assigneeId":"${f.eng}"}"""),
            f.pm, "PM", 201)
        return Pair(round, UUID.fromString(z.get("id").asText()))
    }

    private fun defect(f: Fx, rz: Pair<UUID, UUID>, node: UUID, u: Double, on: LocalDate): UUID {
        val d = UUID.randomUUID()
        val at = on.atTime(10, 0).atZone(SEOUL).toOffsetDateTime().toString()
        val ms = clock.instant().toEpochMilli()
        val c = SEQ.incrementAndGet() % 9000
        fun hlc(i: Int) = "%016d:%04d:lof".format(ms, c + i)
        val body = """
            {"deviceId":"${UUID.randomUUID()}","roundId":"${rz.first}","clientLastPulledSeq":0,"ops":[
             {"opId":"${UUID.randomUUID()}","defectId":"$d","eventType":"DefectCreated","hlc":"${hlc(0)}",
              "payload":{"zoneId":"${rz.second}","typeCode":"CRK","locationNodeId":"$node",
                         "geomNorm":{"type":"LineString","coords":[[$u,0.30],[${u + 0.02},0.31]]}}},
             {"opId":"${UUID.randomUUID()}","defectId":"$d","eventType":"DefectMeasured","hlc":"${hlc(1)}",
              "payload":{"item":"width_mm","value":0.20,"unit":"mm","method":"VISUAL","measuredAt":"$at"}},
             {"opId":"${UUID.randomUUID()}","defectId":"$d","eventType":"DefectMeasured","hlc":"${hlc(2)}",
              "payload":{"item":"length_m","value":1.10,"unit":"m","method":"VISUAL","measuredAt":"$at"}}]}"""
        val r = call(json(post("/api/v1/fld/sync/push"), body), f.eng, "ENG", 200)
        assertThat(r.findValuesAsText("status")).containsOnly("ACCEPTED")
        return d
    }

    @Test
    @DisplayName("설정 off: 직전 회차 미지정 2건 + 오래된 미해결 1건이 있어도 잠금 200 · warnings 3건(stale 표시) · lock-check ready + warnings · 감사 로그 1행")
    fun lockPassesWithWarningsAndAudit() {
        val f = fixture()
        val t = LocalDate.now(clock.withZone(SEOUL))
        val r1 = round(f, 1, t.minusDays(730))
        val s = defect(f, r1, f.col2, 0.80, t.minusDays(730))
        call(post("/api/v1/fld/zones/${r1.second}/lock"), f.pm, "PM", 200)

        // 2회차: s 접근 불가 지정, 2회차 결함 a · b 는 3회차에서 아무것도 지정하지 않는다
        val r2 = round(f, 2, t.minusDays(365))
        val a = defect(f, r2, f.col1, 0.40, t.minusDays(365))
        val b = defect(f, r2, f.col2, 0.10, t.minusDays(365))
        call(json(post("/api/v1/fld/rounds/${r2.first}/lineage/carry"),
            """{"prevDefectId":"$s","status":"INACCESSIBLE","reason":"(합성) 가설 비계 미설치"}"""), f.eng, "ENG", 200)
        call(post("/api/v1/fld/zones/${r2.second}/lock"), f.pm, "PM", 200)

        val r3 = round(f, 3, t)
        val chk = call(get("/api/v1/fld/zones/${r3.second}/lock-check"), f.pm, "PM", 200)
        assertThat(chk.get("ready").asBoolean()).isTrue()
        assertThat(chk.get("warnings").map { it.get("defectId").asText() })
            .containsExactlyInAnyOrder(a.toString(), b.toString(), s.toString())

        val locked = call(post("/api/v1/fld/zones/${r3.second}/lock"), f.pm, "PM", 200)
        assertThat(locked.get("status").asText()).isEqualTo("LOCKED")
        val warnings = locked.get("warnings")
        assertThat(warnings.map { it.get("kind").asText() }).containsOnly("LINEAGE_CARRY_PENDING")
        assertThat(warnings.filter { it.get("stale").asBoolean() }.map { it.get("defectId").asText() }).containsExactly(s.toString())
        assertThat(warnings.filter { !it.get("stale").asBoolean() }.map { it.get("defectId").asText() })
            .containsExactlyInAnyOrder(a.toString(), b.toString())
        assertThat(jdbc.queryForObject("SELECT status FROM fld.survey_round WHERE id = ?", String::class.java, r3.first))
            .isEqualTo("COMPLETED")

        // 감사 로그: 우회한 잠금 1행(설정 · 미지정 수 · 결함 id) — 미지정이 없던 1 · 2회차 잠금은 남기지 않는다
        val rows = jdbc.queryForList("SELECT action, after_json::text AS after FROM core.audit_log " +
            "WHERE module = 'FLD' AND target_type = 'ZoneLockLineageCarryBypass' AND target_id = ?", r3.second)
        assertThat(rows).hasSize(1)
        assertThat(rows[0]["action"]).isEqualTo("UPDATE")
        assertThat(rows[0]["after"] as String).contains("lock-requires-carry=false", s.toString(), a.toString())
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core.audit_log WHERE target_type = 'ZoneLockLineageCarryBypass' " +
            "AND target_id IN (?, ?)", Int::class.java, r1.second, r2.second)).isEqualTo(0)
    }

    private companion object {
        val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")
        val SEQ = AtomicInteger()
    }
}
