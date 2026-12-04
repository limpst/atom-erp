package com.atomeng.erp

import com.atomeng.common.events.OutboxRelay
import com.atomeng.common.evidence.HashChain
import com.atomeng.erp.fld.domain.Hlc
import com.atomeng.erp.qar.adapter.out.fld.FldEvidenceAdapter
import com.atomeng.erp.qar.application.port.QarEvidencePort
import com.atomeng.erp.support.IntegrationTestBase
import com.atomeng.erp.support.RptFlow
import com.fasterxml.jackson.databind.JsonNode
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.ArrayList
import java.util.Arrays
import java.util.Base64
import java.util.HexFormat
import java.util.Random
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import javax.imageio.ImageIO
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.header
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

/**
 * 05 FLD 현장조사 서버 측 통합 테스트 — 앱(Flutter)이 쓸 동기화 프로토콜을 HTTP 로 그대로 재현한다.
 * TC-FLD-002(push 재전송 중복 0) · 003(두 기기 같은 결함 폭 충돌 → 해결 API) · 004(다른 필드 자동 병합 · LWW) ·
 * 005(사진 이어 올리기 60% 끊김 → HEAD offset 재개) · 006(1바이트 변조 → REJECTED → 재업로드 지시) · 011(구역 잠금 422 + 목록) ·
 * 013(프로젝션 재구축 해시 동일) · 014(교정 만료 장비 → 잠정 · 확정 차단) · 015(시계 드리프트 경고) +
 * 이벤트 fld.defect.recorded(FAC) · fld.survey.completed(RPT · CST, 1회) · fld.ai-suggestion.discrepancy(QAR) · RPT 스냅샷 fld::api 원천 ·
 * QAR AC-PHO 원천. 모든 데이터는 합성값.
 */
class FldIntegrationTest : IntegrationTestBase() {

    @Autowired
    lateinit var relay: OutboxRelay

    @Autowired
    lateinit var qarEvidence: FldEvidenceAdapter // 시험 컨텍스트의 @Primary 대역(FakeQarEvidence) 대신 실제 FLD 연결 어댑터

    @Autowired
    lateinit var aipWorker: com.atomeng.erp.support.TestBeans.FakeAipWorker

    lateinit var flow: RptFlow
    lateinit var admin: UUID

    @BeforeEach
    fun setUp() {
        clock.reset()
        admin = actor()
        flow = RptFlow(mvc, jdbc, objectMapper, relay)
    }

    @AfterEach
    fun reset() {
        clock.reset()
    }

    // ================================================================== 합성 기준 데이터

    @JvmRecord
    data class Fx(
        val project: UUID,
        val building: UUID,
        val pm: UUID,
        val eng: UUID,
        val floor: UUID,
        val column: UUID,
        val round: UUID,
        val zone: UUID,
    )

    private fun employee(): UUID {
        return flow.employee("FLD")
    }

    /** 프로젝트(PM · ENG 투입) + 건물 + 위치 노드(1F · 기둥 C1) + 조사 회차 + 구역(ENG 배정) */
    private fun fixture(): Fx {
        val pm = employee()
        val eng = employee()
        val project = flow.project(pm)
        flow.member(project, eng, "PART")
        val building = building("합성 FLD 본관")
        flow.ensureOwnedBuilding(building, flow.clientOf(project)) // RPT-02b: 스냅샷 동 = 발주처 소유 시설물
        val floor = node(building, null, "FLOOR", null, "1F")
        val column = node(building, floor, "MEMBER", "COL", "1F-C1")
        val round = call(
            post("/api/v1/fld/rounds"), pm, "PM",
            """
                {"projectId":"%s","buildingId":"%s","surveyType":"PRECISE_INSPECTION"}""".trimIndent().format(project, building),
        )
            .andExpect(status().isCreated()).andReturn().response.contentAsString.let { tree(it) }
        val roundId = UUID.fromString(round.get("id").asText())
        val zone = zone(roundId, pm, eng, "1F-A", floor)
        return Fx(project, building, pm, eng, floor, column, roundId, zone)
    }

    private fun zone(round: UUID, pm: UUID, assignee: UUID, name: String, floor: UUID?): UUID {
        val z = tree(
            call(
                post("/api/v1/fld/rounds/" + round + "/zones"), pm, "PM",
                """
                {"zoneName":"%s","floorNodeId":%s,"assigneeId":"%s"}""".trimIndent().format(
                    name,
                    if (floor == null) "null" else "\"" + floor + "\"", assignee,
                ),
            ).andExpect(status().isCreated())
                .andReturn().response.contentAsString,
        )
        return UUID.fromString(z.get("id").asText())
    }

    private fun building(name: String): UUID {
        val site = UUID.randomUUID()
        val b = UUID.randomUUID()
        val by = UUID.randomUUID()
        jdbc.update("INSERT INTO fac.site(id, name, created_by, updated_by) VALUES (?, '합성 FLD 단지', ?, ?)", site, by, by)
        jdbc.update(
            "INSERT INTO fac.building(id, site_id, name, status, data_source, created_by, updated_by) " +
                "VALUES (?, ?, ?, 'ACTIVE', 'MANUAL', ?, ?)",
            b, site, name, by, by,
        )
        return b
    }

    private fun node(building: UUID, parent: UUID?, type: String, memberType: String?, code: String): UUID {
        val id = UUID.randomUUID()
        val by = UUID.randomUUID()
        val path = if (parent == null) {
            "n" + SEQ.incrementAndGet()
        } else {
            jdbc.queryForObject("SELECT path::text FROM fac.location_node WHERE id = ?", String::class.java, parent) +
                ".n" + SEQ.incrementAndGet()
        }
        jdbc.update(
            """
                INSERT INTO fac.location_node(id, building_id, parent_id, node_type, member_type, code, name, path,
                                              created_by, updated_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?::public.ltree, ?, ?)""".trimIndent(),
            id, building, parent, type, memberType, code,
            "합성 " + code, path, by, by,
        )
        return id
    }

    /** 검교정 PASS 장비(만료일 = today + daysLeft, 음수면 이미 만료) */
    private fun equipment(daysLeft: Int): UUID {
        val eq = flow.call(
            RptFlow.postJson(
                "/api/v1/eqp/equipment",
                (
                    "{\"typeCode\":\"MSR-CRK\",\"serialNo\":\"FLD-%d\"," +
                        "\"model\":\"합성 균열폭 측정기\",\"homeLocation\":\"합성 장비실\"}"
                    ).format(SEQ.incrementAndGet()),
            ),
            admin, "ADMIN", 201,
        )
        val id = UUID.fromString(eq.get("id").asText())
        flow.call(
            RptFlow.postJson(
                "/api/v1/eqp/equipment/" + id + "/calibrations",
                (
                    "{\"calibratedOn\":\"%s\",\"nextDueOn\":\"%s\",\"result\":\"PASS\",\"certNo\":\"KC-FLD-%d\"," +
                        "\"labName\":\"합성교정기관\",\"labAccreditationNo\":\"KC-000\"}"
                    ).format(
                    today().minusDays(400),
                    today().plusDays(daysLeft.toLong()), SEQ.incrementAndGet(),
                ),
            ),
            admin, "ADMIN", 201,
        )
        return id
    }

    private fun today(): LocalDate {
        return LocalDate.now(clock.withZone(SEOUL))
    }

    private fun tree(s: String?): JsonNode {
        try {
            return objectMapper.readTree(s)
        } catch (e: Exception) {
            throw IllegalStateException(e)
        }
    }

    private fun call(
        b: org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder,
        who: UUID,
        role: String,
        body: String?,
    ): ResultActions {
        var builder = b
        if (body != null) {
            builder = builder.contentType("application/json").content(body)
        }
        return mvc.perform(`as`(builder, who, role))
    }

    private fun drain() {
        var i = 0
        while (i < 30 && relay.pollOnce().published > 0) {
            // 연쇄 이벤트까지 배달
            i++
        }
    }

    private fun outbox(type: String, aggregate: UUID): Int {
        return jdbc.queryForObject(
            "SELECT count(*) FROM core.outbox_event WHERE event_type = ? AND aggregate_id = ?",
            Int::class.java, type, aggregate,
        )!!
    }

    private fun lastOutbox(type: String, aggregate: UUID): JsonNode {
        return tree(
            jdbc.queryForObject(
                "SELECT payload::text FROM core.outbox_event WHERE event_type = ? " +
                    "AND aggregate_id = ? ORDER BY occurred_at DESC, id DESC LIMIT 1",
                String::class.java, type, aggregate,
            ),
        )
    }

    // ------------------------------------------------------------------ 동기화 프로토콜 도우미

    /** HLC = 지금 + offsetMs (기기 node) */
    private fun hlc(offsetMs: Long, counter: Int, node: String): String {
        return Hlc(clock.instant().toEpochMilli() + offsetMs, counter, node).pack()
    }

    private fun nowKst(): String {
        return OffsetDateTime.ofInstant(clock.instant(), SEOUL).toString()
    }

    private fun created(zone: UUID, type: String, node: UUID?): String {
        return """
                {"zoneId":"%s","typeCode":"%s","subtypeCode":"FLEXURE","sheetVersion":3,
                 "geomNorm":{"type":"LineString","coords":[[0.412,0.338],[0.455,0.341]]}%s}""".trimIndent().format(
            zone, type,
            if (node == null) "" else ",\"locationNodeId\":\"" + node + "\"",
        )
    }

    private fun measured(item: String, value: String, method: String, equipment: UUID?): String {
        return """{"item":"%s","value":%s,"unit":"%s","method":"%s"%s,"measuredAt":"%s"}""".format(
            item, value,
            if (item.endsWith("_mm")) "mm" else "m", method, if (equipment == null) "" else ",\"equipmentId\":\"" + equipment + "\"",
            nowKst(),
        )
    }

    private fun push(who: UUID, role: String, device: UUID, round: UUID, since: Long, vararg ops: String): JsonNode {
        val body = "{\"deviceId\":\"%s\",\"roundId\":\"%s\",\"clientLastPulledSeq\":%d,\"ops\":[%s]}"
            .format(device, round, since, ops.joinToString(","))
        return tree(
            call(post("/api/v1/fld/sync/push"), who, role, body).andExpect(status().isOk()).andReturn()
                .response.contentAsString,
        )
    }

    /** 가시성 지연 창(2초) 뒤 pull */
    private fun pull(who: UUID, role: String, round: UUID, device: UUID, tokenOrNull: String?, since: Long?): JsonNode {
        clock.advance(Duration.ofSeconds(3))
        val q = "/api/v1/fld/sync/pull?roundId=" + round + "&deviceId=" + device +
            (if (tokenOrNull != null) "&changeToken=" + tokenOrNull else "") + (if (since != null) "&sinceSeq=" + since else "")
        return tree(
            call(get(q), who, role, null).andExpect(status().isOk()).andReturn().response
                .contentAsString,
        )
    }

    private fun defect(who: UUID, role: String, id: UUID): JsonNode {
        return tree(
            call(get("/api/v1/fld/defects/" + id), who, role, null).andExpect(status().isOk()).andReturn()
                .response.contentAsString,
        )
    }

    /** 균열(CRK) 결함 생성 + 폭 · 길이(육안) → RECORDED */
    private fun recordedCrack(f: Fx, device: UUID, who: UUID, role: String, node: UUID?): UUID {
        val d = UUID.randomUUID()
        val r = push(
            who, role, device, f.round, 0,
            op(UUID.randomUUID(), d, "DefectCreated", hlc(0, 0, "dv"), created(f.zone, "CRK", node)),
            op(UUID.randomUUID(), d, "DefectMeasured", hlc(1, 0, "dv"), measured("width_mm", "0.30", "VISUAL", null)),
            op(UUID.randomUUID(), d, "DefectMeasured", hlc(2, 0, "dv"), measured("length_m", "2.45", "VISUAL", null)),
        )
        assertThat(r.findValuesAsText("status")).containsOnly("ACCEPTED")
        return d
    }

    // ================================================================== 보안 검토 2026-10-19 회귀

    @Test
    @DisplayName("SEC-2026-10-19: 남의 opId 재전송은 저장 결과 대신 OP_ID_IN_USE · 미래 HLC(24시간 초과) 거부 · lock-check 프로젝트 범위")
    fun secOpIdScopeFutureHlcAndLockCheckScope() {
        val f = fixture()
        val device = UUID.randomUUID()
        val d = UUID.randomUUID()
        val opId = UUID.randomUUID()
        val first = push(
            f.eng, "ENG", device, f.round, 0,
            op(opId, d, "DefectCreated", hlc(0, 0, "s1"), created(f.zone, "CRK", null)),
        )
        assertThat(first.at("/results/0/status").asText()).isEqualTo("ACCEPTED")
        val seq = first.at("/results/0/seq").asLong()
        // 같은 회차의 다른 투입 인원이 같은 opId 로 보냄 → 원래 결과(seq · code)를 돌려받지 못함
        val eng2 = employee()
        flow.member(f.project, eng2, "PART")
        val other = push(
            eng2, "ENG", UUID.randomUUID(), f.round, 0,
            op(opId, UUID.randomUUID(), "DefectCreated", hlc(0, 0, "s2"), created(f.zone, "CRK", null)),
        )
        assertThat(other.at("/results/0/status").asText()).isEqualTo("REJECTED")
        assertThat(other.at("/results/0/reason").asText()).isEqualTo("OP_ID_IN_USE")
        assertThat(other.at("/results/0/seq").isMissingNode()).isTrue()
        assertThat(other.toString()).doesNotContain("CRK-0001")
        // 본인 재전송은 여전히 DUPLICATE(같은 seq)
        val again = push(
            f.eng, "ENG", device, f.round, 0,
            op(opId, d, "DefectCreated", hlc(0, 0, "s1"), created(f.zone, "CRK", null)),
        )
        assertThat(again.at("/results/0/status").asText()).isEqualTo("DUPLICATE")
        assertThat(again.at("/results/0/seq").asLong()).isEqualTo(seq)

        // 미래 HLC: 25시간 앞 → HLC_IN_FUTURE(이벤트 저장 없음), 10분 앞은 기존처럼 경고만
        val d2 = UUID.randomUUID()
        val future = push(
            f.eng, "ENG", device, f.round, 0,
            op(
                UUID.randomUUID(), d2, "DefectCreated", hlc(Duration.ofHours(25).toMillis(), 0, "s1"),
                created(f.zone, "CRK", null),
            ),
            op(UUID.randomUUID(), d2, "DefectCreated", "9999999999999999:0000:s1", created(f.zone, "CRK", null)),
        )
        assertThat(future.findValuesAsText("reason")).containsExactly("HLC_IN_FUTURE", "HLC_IN_FUTURE")
        assertThat(jdbc.queryForObject("SELECT count(*) FROM fld.defect_event WHERE defect_id = ?", Int::class.java, d2))
            .isZero()

        // lock-check: 투입되지 않은 PM 은 403, 담당 PM 은 200
        call(get("/api/v1/fld/zones/" + f.zone + "/lock-check"), employee(), "PM", null)
            .andExpect(status().isForbidden())
        call(get("/api/v1/fld/zones/" + f.zone + "/lock-check"), f.pm, "PM", null).andExpect(status().isOk())
    }

    // ================================================================== TC-FLD-002 · 013 · FR-FLD-020 · FAC 구독

    @Test
    @DisplayName("TC-FLD-002: 같은 push 배치 3회 재전송 → 이벤트 중복 0, 2·3회차 DUPLICATE(같은 seq) · 배치 안 중복도 DUPLICATE")
    fun duplicatePushReplay() {
        val f = fixture()
        val device = UUID.randomUUID()
        val d = UUID.randomUUID()
        val equipment = equipment(200)
        val ops = arrayOf(
            op(UUID.randomUUID(), d, "DefectCreated", hlc(0, 0, "d7f3"), created(f.zone, "CRK", f.column)),
            op(
                UUID.randomUUID(), d, "DefectMeasured", hlc(10, 0, "d7f3"),
                measured("width_mm", "0.30", "INSTRUMENT", equipment),
            ),
            op(UUID.randomUUID(), d, "DefectMeasured", hlc(20, 0, "d7f3"), measured("length_m", "2.45", "VISUAL", null)),
        )
        val first = push(f.eng, "ENG", device, f.round, 0, *ops)
        assertThat(first.findValuesAsText("status")).containsExactly("ACCEPTED", "ACCEPTED", "ACCEPTED")
        assertThat(first.at("/results/0/code").asText()).isEqualTo("CRK-0001")
        assertThat(first.at("/results/2/defectStatus").asText()).isEqualTo("RECORDED")
        val seqs: List<Long> = first.findValues("seq").map { it.asLong() }
        repeat(2) { // 응답 직전 연결 끊김 → 같은 배치 재전송
            val again = push(f.eng, "ENG", device, f.round, 0, *ops)
            assertThat(again.findValuesAsText("status")).containsExactly("DUPLICATE", "DUPLICATE", "DUPLICATE")
            assertThat(again.findValues("seq").map { it.asLong() }).isEqualTo(seqs)
            assertThat(again.at("/results/0/replayed").asBoolean()).isTrue()
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM fld.defect_event WHERE defect_id = ?", Int::class.java, d))
            .isEqualTo(3)
        assertThat(jdbc.queryForObject("SELECT count(*) FROM fld.measurement WHERE defect_id = ?", Int::class.java, d))
            .isEqualTo(2)
        assertThat(jdbc.queryForObject("SELECT count(*) FROM fld.sync_batch WHERE round_id = ?", Int::class.java, f.round))
            .isEqualTo(3)
        assertThat(
            jdbc.queryForObject(
                "SELECT sum(duplicates) FROM fld.sync_batch WHERE round_id = ?", Int::class.java,
                f.round,
            ),
        ).isEqualTo(6)
        // 같은 배치 안 같은 opId 두 번 → 두 번째는 DUPLICATE
        val dupOp = UUID.randomUUID()
        val memo = op(dupOp, d, "DefectAttributesSet", hlc(30, 0, "d7f3"), "{\"fields\":{\"memo\":\"합성 메모\"}}")
        val inBatch = push(f.eng, "ENG", device, f.round, 0, memo, memo)
        assertThat(inBatch.findValuesAsText("status")).containsExactly("ACCEPTED", "DUPLICATE")
        // 측정 장비 추적(eqp::api MeasurementTracePort) — 확정 측정 1건 = 추적 1행
        assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM eqp.measurement_trace WHERE equipment_id = ?", Int::class.java,
                equipment,
            ),
        ).isEqualTo(1)

        // FAC: fld.defect.recorded(위치 노드) → fac.node_defect_ref 읽기 모델 (실제 이벤트 흐름)
        assertThat(outbox("fld.defect.recorded", d)).isEqualTo(1)
        assertThat(lastOutbox("fld.defect.recorded", d).get("locationNodeId").asText()).isEqualTo(f.column.toString())
        assertThat(outbox("fld.defect.changed", f.round)).isGreaterThanOrEqualTo(2)
        drain()
        assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM fac.node_defect_ref WHERE node_id = ? AND defect_id = ?",
                Int::class.java, f.column, d,
            ),
        ).isEqualTo(1)

        // TC-FLD-013: 프로젝션 삭제 → 이벤트에서 재구축 → 덤프 해시 동일
        val rebuilt = tree(
            call(
                post("/api/v1/fld/rounds/" + f.round + "/projection:rebuild"), admin, "SYSADMIN",
                null,
            ).andExpect(status().isOk()).andReturn().response.contentAsString,
        )
        assertThat(rebuilt.get("deleted").asInt()).isEqualTo(1)
        assertThat(rebuilt.get("hashAfter").asText()).isEqualTo(rebuilt.get("hashBefore").asText())
        call(post("/api/v1/fld/rounds/" + f.round + "/projection:rebuild"), f.pm, "PM", null)
            .andExpect(status().isForbidden())

        // FR-FLD-020: 이력 + 특정 시점 상태 재현(첫 배치 직후 = 메모 없음)
        val asOf = jdbc.queryForObject(
            "SELECT max(received_at) FROM fld.defect_event WHERE op_id IN (?, ?, ?)",
            java.sql.Timestamp::class.java, *opIds(ops),
        )!!.toInstant().toString()
        clock.advance(Duration.ofSeconds(5))
        push(
            f.eng, "ENG", device, f.round, 0,
            op(
                UUID.randomUUID(), d, "DefectAttributesSet", hlc(40, 0, "d7f3"),
                "{\"fields\":{\"memo\":\"나중 메모\"}}",
            ),
        )
        call(get("/api/v1/fld/defects/" + d + "/history?asOf=" + asOf), f.pm, "PM", null).andExpect(status().isOk())
            .andExpect(jsonPath("$.events.length()").value(3))
            .andExpect(jsonPath("$.state.status").value("RECORDED"))
            .andExpect(jsonPath("$.state.attrs.memo").doesNotExist())
        call(get("/api/v1/fld/defects/" + d + "/history"), f.pm, "PM", null)
            .andExpect(jsonPath("$.state.attrs.memo").value("나중 메모"))
    }

    // ================================================================== TC-FLD-003 · 충돌 해결 API

    @Test
    @DisplayName("TC-FLD-003: 기기 A·B 가 같은 균열 폭을 오프라인에서 0.25/0.30 → 후착 push CONFLICT(재전송도 같은 충돌) → 잠금 불가 → 해결 후 단일 값")
    fun twoDevicesConflict() {
        val f = fixture()
        val devA = UUID.randomUUID()
        val devB = UUID.randomUUID()
        val equipment = equipment(200)
        val d = recordedCrack(f, devA, f.eng, "ENG", f.column)
        // 두 기기 모두 pull 해서 같은 기준(seq S)을 가짐
        val s = pull(f.pm, "PM", f.round, devB, null, 0L).get("lastSeq").asLong()
        assertThat(s).isPositive()
        // 비행기 모드: A=0.25(먼저 동기화), B=0.30(나중 동기화, 기준 S)
        val opA = UUID.randomUUID()
        val opB = UUID.randomUUID()
        val a = push(
            f.eng, "ENG", devA, f.round, s,
            op(opA, d, "DefectMeasured", hlc(100, 0, "a"), measured("width_mm", "0.25", "INSTRUMENT", equipment)),
        )
        assertThat(a.at("/results/0/status").asText()).isEqualTo("ACCEPTED")
        val opBJson = op(opB, d, "DefectMeasured", hlc(200, 0, "b"), measured("width_mm", "0.30", "INSTRUMENT", equipment))
        val b = push(f.pm, "PM", devB, f.round, s, opBJson)
        val r = b.at("/results/0")
        assertThat(r.get("status").asText()).isEqualTo("CONFLICT")
        assertThat(r.get("field").asText()).isEqualTo("attrs.width_mm")
        assertThat(r.get("strategy").asText()).isEqualTo("MANUAL")
        assertThat(r.get("serverValue").decimalValue()).isEqualByComparingTo("0.25")
        assertThat(r.get("localValue").decimalValue()).isEqualByComparingTo("0.30")
        val conflictId = UUID.fromString(r.get("conflictId").asText())
        // 충돌 op 는 이벤트로 저장하지 않음(원 값은 sync_conflict.local_payload 에 보존), 재전송은 같은 충돌
        assertThat(jdbc.queryForObject("SELECT count(*) FROM fld.defect_event WHERE op_id = ?", Int::class.java, opB)).isZero()
        val replay = push(f.pm, "PM", devB, f.round, s, opBJson)
        assertThat(replay.at("/results/0/status").asText()).isEqualTo("CONFLICT")
        assertThat(replay.at("/results/0/conflictId").asText()).isEqualTo(conflictId.toString())
        assertThat(jdbc.queryForObject("SELECT count(*) FROM fld.sync_conflict WHERE defect_id = ?", Int::class.java, d))
            .isEqualTo(1)
        assertThat(defect(f.pm, "PM", d).at("/attrs/width_mm").decimalValue()).isEqualByComparingTo("0.25")
        // 충돌 UI 원천: pull 에 미해결 충돌 · 목록 API
        assertThat(pull(f.eng, "ENG", f.round, devA, null, s).get("conflicts").findValuesAsText("id"))
            .contains(conflictId.toString())
        call(get("/api/v1/fld/sync/conflicts?roundId=" + f.round), f.eng, "ENG", null).andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value(conflictId.toString()))
            .andExpect(jsonPath("$[0].localPayload.value").value(0.30))
        // FR-FLD-016: 미해결 충돌이 있으면 구역 잠금 불가
        call(post("/api/v1/fld/zones/" + f.zone + "/lock"), f.pm, "PM", null).andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.code").value("FLD-422-002"))
            .andExpect(jsonPath("$.issues[0].kind").value("OPEN_CONFLICT"))
        // ENG 는 본인 충돌만(충돌 작성자 = PM 기기 B) → 403
        call(
            post("/api/v1/fld/sync/conflicts/" + conflictId + "/resolve"), f.eng, "ENG",
            """{"resolution":"KEEP_SERVER"}""",
        ).andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("FLD-403-001"))
        // PM: 내 값(0.30) 유지 → 새 op 로 저장, HLC 는 서버 값보다 늦게 보정 → 단일 값 0.30
        val resolveOp = UUID.randomUUID()
        val resolveBody = """{"resolution":"KEEP_CLIENT","opId":"%s","deviceId":"%s","hlc":"%s"}""".format(
            resolveOp, devB,
            hlc(-60_000, 0, "b"),
        )
        call(post("/api/v1/fld/sync/conflicts/" + conflictId + "/resolve"), f.pm, "PM", resolveBody)
            .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("RESOLVED"))
            .andExpect(jsonPath("$.resolution").value("KEEP_CLIENT"))
        assertThat(defect(f.pm, "PM", d).at("/attrs/width_mm").decimalValue()).isEqualByComparingTo("0.30")
        call(post("/api/v1/fld/sync/conflicts/" + conflictId + "/resolve"), f.pm, "PM", resolveBody)
            .andExpect(status().isOk()).andExpect(jsonPath("$.replayed").value(true))
        call(
            post("/api/v1/fld/sync/conflicts/" + conflictId + "/resolve"), f.pm, "PM",
            """{"resolution":"KEEP_SERVER","opId":"%s"}""".format(UUID.randomUUID()),
        )
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("FLD-409-006"))
        // 해결 이벤트는 기기 A 의 pull 로 내려간다(A 화면도 단일 값)
        val pa = pull(f.eng, "ENG", f.round, devA, null, s)
        assertThat(pa.get("events").findValuesAsText("opId")).contains(resolveOp.toString())
        assertThat(
            jdbc.queryForObject(
                "SELECT payload->>'resolvesConflict' FROM fld.defect_event WHERE op_id = ?",
                String::class.java, resolveOp,
            ),
        ).isEqualTo(conflictId.toString())

        // MERGE: 길이 충돌 → 두 값 사이 재측정값(2.40)으로 병합
        val s2 = pa.get("lastSeq").asLong()
        push(
            f.eng, "ENG", devA, f.round, s2,
            op(
                UUID.randomUUID(), d, "DefectMeasured", hlc(300, 0, "a"),
                measured("length_m", "2.30", "VISUAL", null),
            ),
        )
        val lenConflict = push(
            f.pm, "PM", devB, f.round, s2,
            op(
                UUID.randomUUID(), d, "DefectMeasured",
                hlc(400, 0, "b"), measured("length_m", "2.50", "VISUAL", null),
            ),
        )
        val c2 = UUID.fromString(lenConflict.at("/results/0/conflictId").asText())
        call(
            post("/api/v1/fld/sync/conflicts/" + c2 + "/resolve"), f.pm, "PM",
            """{"resolution":"MERGE","opId":"%s","deviceId":"%s","merged":{"value":2.40}}""".format(
                UUID.randomUUID(),
                devB,
            ),
        ).andExpect(status().isOk()).andExpect(jsonPath("$.resolvedValue").value(2.40))
        assertThat(defect(f.pm, "PM", d).at("/attrs/length_m").decimalValue()).isEqualByComparingTo("2.40")

        // 기하 동시 변경(5분 이내) → GEOM_5MIN 충돌 → 서버 값 유지(KEEP_SERVER, 이벤트 없음)
        val s3 = pull(f.pm, "PM", f.round, devB, null, null).get("lastSeq").asLong()
        push(
            f.eng, "ENG", devA, f.round, s3,
            op(
                UUID.randomUUID(), d, "DefectGeometryChanged", hlc(500, 0, "a"),
                "{\"geomNorm\":{\"type\":\"LineString\",\"coords\":[[0.40,0.33],[0.46,0.35]]}}",
            ),
        )
        val geo = push(
            f.pm, "PM", devB, f.round, s3,
            op(
                UUID.randomUUID(), d, "DefectGeometryChanged",
                hlc(600, 0, "b"), "{\"geomNorm\":{\"type\":\"LineString\",\"coords\":[[0.41,0.30],[0.47,0.36]]}}",
            ),
        )
        assertThat(geo.at("/results/0/strategy").asText()).isEqualTo("GEOM_5MIN")
        val c3 = UUID.fromString(geo.at("/results/0/conflictId").asText())
        call(post("/api/v1/fld/sync/conflicts/" + c3 + "/resolve"), f.pm, "PM", "{\"resolution\":\"KEEP_SERVER\"}")
            .andExpect(status().isOk()).andExpect(jsonPath("$.resolutionSeq").doesNotExist())
        assertThat(defect(f.pm, "PM", d).at("/geomNorm/coords/0/0").asDouble()).isEqualTo(0.40)
        call(post("/api/v1/fld/zones/" + f.zone + "/lock"), f.pm, "PM", null).andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("LOCKED"))
    }

    // ================================================================== TC-FLD-004 · LWW

    @Test
    @DisplayName("TC-FLD-004: A 는 메모, B 는 방향을 동시 수정 → 자동 병합(충돌 0) · 같은 일반 필드는 HLC 늦은 값 승(도착 순서 무관)")
    fun autoMergeDifferentFields() {
        val f = fixture()
        val devA = UUID.randomUUID()
        val devB = UUID.randomUUID()
        val d = recordedCrack(f, devA, f.eng, "ENG", null)
        val s = pull(f.pm, "PM", f.round, devB, null, 0L).get("lastSeq").asLong()
        val a = push(
            f.eng, "ENG", devA, f.round, s,
            op(
                UUID.randomUUID(), d, "DefectAttributesSet",
                hlc(100, 0, "a"), "{\"fields\":{\"memo\":\"하부 백태 동반\"}}",
            ),
        )
        val b = push(
            f.pm, "PM", devB, f.round, s,
            op(
                UUID.randomUUID(), d, "DefectAttributesSet",
                hlc(90, 0, "b"), "{\"fields\":{\"direction\":\"VERTICAL\"}}",
            ),
        )
        assertThat(a.at("/results/0/status").asText()).isEqualTo("ACCEPTED")
        assertThat(b.at("/results/0/status").asText()).isEqualTo("ACCEPTED")
        val cur = defect(f.pm, "PM", d)
        assertThat(cur.at("/attrs/memo").asText()).isEqualTo("하부 백태 동반")
        assertThat(cur.at("/attrs/direction").asText()).isEqualTo("VERTICAL")
        assertThat(cur.get("versionVector").has(devA.toString())).isTrue()
        assertThat(cur.get("versionVector").has(devB.toString())).isTrue()
        // 같은 메모 필드: 늦은 HLC(A, +500) 가 먼저 도착, 이른 HLC(B, +200)가 나중 도착 → A 유지(충돌 아님, LWW)
        push(
            f.eng, "ENG", devA, f.round, s,
            op(
                UUID.randomUUID(), d, "DefectAttributesSet", hlc(500, 0, "a"),
                "{\"fields\":{\"memo\":\"A 최종 메모\"}}",
            ),
        )
        val late = push(
            f.pm, "PM", devB, f.round, s,
            op(
                UUID.randomUUID(), d, "DefectAttributesSet",
                hlc(200, 0, "b"), "{\"fields\":{\"memo\":\"B 옛 메모\"}}",
            ),
        )
        assertThat(late.at("/results/0/status").asText()).isEqualTo("ACCEPTED")
        assertThat(defect(f.pm, "PM", d).at("/attrs/memo").asText()).isEqualTo("A 최종 메모")
        assertThat(jdbc.queryForObject("SELECT count(*) FROM fld.sync_conflict WHERE defect_id = ?", Int::class.java, d))
            .isZero()
        // 측정 항목을 일반 속성으로 우회 기록 → 거부
        val bypass = push(
            f.pm, "PM", devB, f.round, s,
            op(
                UUID.randomUUID(), d, "DefectAttributesSet",
                hlc(600, 0, "b"), "{\"fields\":{\"width_mm\":9.9}}",
            ),
        )
        assertThat(bypass.at("/results/0/reason").asText()).isEqualTo("UNKNOWN_ATTRIBUTE")

        // pull change token: B 는 A 이벤트만 받고(자기 기기 제외), 토큰으로 이어 받으면 새 것만
        val p1 = pull(f.pm, "PM", f.round, devB, null, 0L)
        assertThat(p1.get("events").findValuesAsText("deviceId")).containsOnly(devA.toString())
        val token = p1.get("changeToken").asText()
        assertThat(pull(f.pm, "PM", f.round, devB, token, null).get("events")).isEmpty()
        push(
            f.eng, "ENG", devA, f.round, 0,
            op(
                UUID.randomUUID(), d, "DefectAttributesSet", hlc(700, 0, "a"),
                "{\"fields\":{\"active\":true}}",
            ),
        )
        val p2 = pull(f.pm, "PM", f.round, devB, token, null)
        assertThat(p2.get("events")).hasSize(1)
        assertThat(p2.at("/events/0/payload/fields/active").asBoolean()).isTrue()
        assertThat(
            jdbc.queryForObject(
                "SELECT last_pulled_seq FROM fld.device_cursor WHERE device_id = ? AND round_id = ?",
                Long::class.java, devB, f.round,
            ),
        ).isEqualTo(p2.get("lastSeq").asLong())
        // 다른 회차 토큰은 거부
        val other = fixture()
        call(get("/api/v1/fld/sync/pull?roundId=" + other.round + "&changeToken=" + token), other.pm, "PM", null)
            .andExpect(status().isUnprocessableEntity())
        // 가시성 지연 창: 방금 기록된 이벤트는 창이 지나기 전 pull 에 안 보인다(커밋 지연 대응)
        push(
            f.eng, "ENG", devA, f.round, 0,
            op(
                UUID.randomUUID(), d, "DefectAttributesSet", hlc(800, 0, "a"),
                "{\"fields\":{\"severity\":\"HIGH\"}}",
            ),
        )
        call(
            get(
                "/api/v1/fld/sync/pull?roundId=" + f.round + "&deviceId=" + devB + "&changeToken=" +
                    p2.get("changeToken").asText(),
            ),
            f.pm, "PM", null,
        )
            .andExpect(jsonPath("$.events.length()").value(0)).andExpect(jsonPath("$.pendingVisibility").value(true))
    }

    // ================================================================== TC-FLD-014 · FR-FLD-010

    @Test
    @DisplayName("TC-FLD-014: 교정 만료 장비 측정 → 서버 재검증 실패 · 잠정(provisional) 유지 · 확정 차단(DRAFT), 장비 미기재 · 미등록 장비 거부(배치는 계속)")
    fun calibrationInvalidBlocksMeasurement() {
        val f = fixture()
        val device = UUID.randomUUID()
        val expired = equipment(-10)
        val valid = equipment(100)
        val d = UUID.randomUUID()
        val r = push(
            f.eng, "ENG", device, f.round, 0,
            op(UUID.randomUUID(), d, "DefectCreated", hlc(0, 0, "e"), created(f.zone, "CRK", f.column)),
            op(UUID.randomUUID(), d, "DefectMeasured", hlc(1, 0, "e"), measured("length_m", "1.10", "VISUAL", null)),
            op(
                UUID.randomUUID(), d, "DefectMeasured", hlc(2, 0, "e"),
                measured("width_mm", "0.35", "INSTRUMENT", expired),
            ),
            op(UUID.randomUUID(), d, "DefectMeasured", hlc(3, 0, "e"), measured("width_mm", "0.35", "GAUGE", null)),
            op(
                UUID.randomUUID(), d, "DefectMeasured", hlc(4, 0, "e"),
                measured("width_mm", "0.35", "INSTRUMENT", UUID.randomUUID()),
            ),
            op(UUID.randomUUID(), d, "DefectAttributesSet", hlc(5, 0, "e"), "{\"fields\":{\"memo\":\"잠정 측정\"}}"),
        )
        assertThat(r.findValuesAsText("status")).containsExactly(
            "ACCEPTED", "ACCEPTED", "ACCEPTED", "REJECTED",
            "REJECTED", "ACCEPTED",
        )
        val prov = r.at("/results/2")
        assertThat(prov.get("provisional").asBoolean()).isTrue()
        assertThat(prov.get("blockedReason").asText()).isEqualTo("EQP_CAL_EXPIRED")
        assertThat(prov.get("calibration").asText()).isEqualTo("INVALID")
        assertThat(r.at("/results/3/reason").asText()).isEqualTo("EQUIPMENT_REQUIRED")
        assertThat(r.at("/results/4/reason").asText()).isEqualTo("UNKNOWN_EQUIPMENT")
        val cur = defect(f.eng, "ENG", d)
        assertThat(cur.get("status").asText()).isEqualTo("DRAFT") // 폭 미확정 → 필수값 누락
        assertThat(cur.at("/attrs/width_mm").isMissingNode()).isTrue()
        assertThat(cur.at("/provisionalMeasurements/0/reason").asText()).isEqualTo("EQP_CAL_EXPIRED")
        assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM eqp.measurement_trace WHERE equipment_id = ?", Int::class.java,
                expired,
            ),
        ).isZero()
        assertThat(outbox("fld.defect.recorded", d)).isZero()
        // 잠금 검증: 필수값 누락으로 거부(TC-FLD-011 형식)
        call(post("/api/v1/fld/zones/" + f.zone + "/lock"), f.pm, "PM", null)
            .andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.issues[0].kind").value("REQUIRED_MISSING"))
            .andExpect(jsonPath("$.issues[0].defectCode").value("CRK-0001"))
        // 유효 장비로 재측정 → VALID · 추적 행 · RECORDED · fld.defect.recorded
        val ok = push(
            f.eng, "ENG", device, f.round, 0,
            op(
                UUID.randomUUID(), d, "DefectMeasured",
                hlc(10, 0, "e"), measured("width_mm", "0.35", "INSTRUMENT", valid),
            ),
        )
        assertThat(ok.at("/results/0/calibration").asText()).isEqualTo("VALID")
        assertThat(ok.at("/results/0/defectStatus").asText()).isEqualTo("RECORDED")
        assertThat(
            jdbc.queryForObject(
                "SELECT basis FROM eqp.measurement_trace WHERE equipment_id = ?", String::class.java,
                valid,
            ),
        ).isEqualTo("CALIBRATION")
        assertThat(outbox("fld.defect.recorded", d)).isEqualTo(1)
    }

    // ================================================================== TC-FLD-005 · 006 사진

    private fun createUpload(
        f: Fx,
        who: UUID,
        photo: UUID,
        defect: UUID?,
        device: UUID,
        data: ByteArray,
        claimedSha: String,
        expect: Int,
    ): JsonNode {
        return tree(
            call(
                post("/api/v1/fld/uploads"), who, "ENG",
                """
                {"photoId":"%s","roundId":"%s","defectId":%s,"deviceId":"%s","sha256":"%s","sizeBytes":%d,
                 "kind":"NEAR","takenAt":"%s","exif":{"Model":"합성 태블릿"}}""".trimIndent().format(
                    photo, f.round,
                    if (defect == null) "null" else "\"" + defect + "\"", device, claimedSha, data.size,
                    clock.instant().toString(),
                ),
            ).andExpect(status().`is`(expect))
                .andExpect(header().string("Tus-Resumable", "1.0.0")).andReturn().response.contentAsString,
        )
    }

    private fun patchChunk(who: UUID, upload: UUID, offset: Long, chunk: ByteArray): ResultActions {
        return mvc.perform(
            `as`(
                patch("/api/v1/fld/uploads/" + upload).contentType("application/offset+octet-stream")
                    .header("Upload-Offset", offset).content(chunk),
                who, "ENG",
            ),
        )
    }

    private fun headOffset(who: UUID, upload: UUID): Long {
        return java.lang.Long.parseLong(
            mvc.perform(`as`(head("/api/v1/fld/uploads/" + upload), who, "ENG"))
                .andExpect(status().isOk()).andReturn().response.getHeader("Upload-Offset"),
        )
    }

    @Test
    @DisplayName("TC-FLD-005: 업로드 60% 지점 끊김 → 재시작 시 같은 세션 · HEAD offset 기준 재개 → 전송 바이트 합 = 파일 크기, 이미 받은 청크 재전송은 409")
    fun resumableUpload() {
        val f = fixture()
        val device = UUID.randomUUID()
        val d = recordedCrack(f, device, f.eng, "ENG", f.column)
        val data = jpeg(1)
        assertThat(data.size).isGreaterThan(50_000)
        val photo = UUID.randomUUID()
        // 오프라인 기록: PhotoAttached op (기기 해시) → 사진 PENDING
        push(
            f.eng, "ENG", device, f.round, 0,
            op(
                UUID.randomUUID(), d, "PhotoAttached", hlc(50, 0, "u"),
                "{\"photoId\":\"%s\",\"sha256\":\"%s\",\"kind\":\"NEAR\",\"sizeBytes\":%d}".format(
                    photo, sha(data),
                    data.size,
                ),
            ),
        )
        val created = createUpload(f, f.eng, photo, d, device, data, sha(data), 201)
        val upload = UUID.fromString(created.get("uploadId").asText())
        val chunk = 16 * 1024
        var sent: Long = 0
        var offset: Long = 0
        while (offset < data.size * 0.6) {
            val part = Arrays.copyOfRange(data, offset.toInt(), Math.min(data.size.toLong(), offset + chunk).toInt())
            patchChunk(f.eng, upload, offset, part).andExpect(status().isOk())
            sent += part.size
            offset += part.size
        }
        // 네트워크 끊김 → 앱 재시작: 같은 사진으로 생성 요청 → 열린 세션 그대로(200)
        val again = createUpload(f, f.eng, photo, d, device, data, sha(data), 200)
        assertThat(again.get("uploadId").asText()).isEqualTo(upload.toString())
        val resumeAt = headOffset(f.eng, upload)
        assertThat(resumeAt).isEqualTo(offset)
        // 잘못된(옛) offset 으로 보낸 청크는 409 + 현재 offset(중복 수신 0)
        patchChunk(f.eng, upload, resumeAt - chunk, Arrays.copyOfRange(data, resumeAt.toInt() - chunk, resumeAt.toInt()))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("FLD-409-002"))
            .andExpect(jsonPath("$.currentOffset").value(resumeAt))
        // 청크 체크섬(tus checksum 확장) 불일치 → 422, 수신 안 됨
        val next = Arrays.copyOfRange(data, resumeAt.toInt(), Math.min(data.size.toLong(), resumeAt + chunk).toInt())
        val badSum = "sha256 " + Base64.getEncoder().encodeToString(HexFormat.of().parseHex(sha(byteArrayOf(1))))
        mvc.perform(
            `as`(
                patch("/api/v1/fld/uploads/" + upload).contentType("application/offset+octet-stream")
                    .header("Upload-Offset", resumeAt).header("Upload-Checksum", badSum).content(next),
                f.eng, "ENG",
            ),
        )
            .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("FLD-422-003"))
        offset = resumeAt
        var last: JsonNode? = null
        while (offset < data.size) {
            val part = Arrays.copyOfRange(data, offset.toInt(), Math.min(data.size.toLong(), offset + chunk).toInt())
            val sum = "sha256 " + Base64.getEncoder().encodeToString(HexFormat.of().parseHex(sha(part)))
            last = tree(
                mvc.perform(
                    `as`(
                        patch("/api/v1/fld/uploads/" + upload).contentType("application/offset+octet-stream")
                            .header("Upload-Offset", offset).header("Upload-Checksum", sum).content(part),
                        f.eng, "ENG",
                    ),
                )
                    .andExpect(status().isOk()).andReturn().response.contentAsString,
            )
            sent += part.size
            offset += part.size
        }
        assertThat(sent).isEqualTo(data.size.toLong()) // 끊김 전후 합 = 파일 크기(재전송 0)
        assertThat(last!!.get("status").asText()).isEqualTo("COMPLETED")
        assertThat(last.get("photoState").asText()).isEqualTo("VERIFIED")
        assertThat(jdbc.queryForObject("SELECT sum(length) FROM fld.upload_chunk WHERE session_id = ?", Long::class.java, upload))
            .isEqualTo(data.size.toLong())
        // core 첨부(WORM) · 회차 해시 체인 · fld.photo.verified
        val p = jdbc.queryForMap("SELECT attachment_id, server_sha256, chain_hash FROM fld.photo WHERE id = ?", photo)
        assertThat((p["server_sha256"] as String).trim()).isEqualTo(sha(data))
        assertThat(
            jdbc.queryForObject(
                "SELECT chain_scope FROM core.attachment WHERE id = ?", UUID::class.java,
                p["attachment_id"],
            ),
        ).isEqualTo(f.round)
        assertThat(outbox("fld.photo.verified", photo)).isEqualTo(1)
        assertThat(lastOutbox("fld.photo.verified", photo).get("defectId").asText()).isEqualTo(d.toString())
        assertThat(defect(f.eng, "ENG", d).get("photos").findValuesAsText("")).isNotNull()
        assertThat(defect(f.eng, "ENG", d).get("photos").toString()).contains(photo.toString())
        // 검증된 사진 재업로드 요청 → 409(중복 업로드 불필요)
        call(
            post("/api/v1/fld/uploads"), f.eng, "ENG",
            """{"photoId":"%s","roundId":"%s","sha256":"%s","sizeBytes":%d}""".format(
                photo, f.round, sha(data),
                data.size,
            ),
        ).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("FLD-409-005"))
        // 완료된 세션에 PATCH → 409
        patchChunk(f.eng, upload, data.size.toLong(), byteArrayOf(1)).andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("FLD-409-003"))
    }

    @Test
    @DisplayName("TC-FLD-006: 업로드 원본 1바이트 변조(중간자) → REJECTED · pull 재업로드 지시 → 재업로드 VERIFIED, 이후 WORM 원본 변조는 verify MISMATCH")
    fun tamperedPhotoRejected() {
        val f = fixture()
        val device = UUID.randomUUID()
        val d = recordedCrack(f, device, f.eng, "ENG", f.column)
        val data = jpeg(2)
        val tampered = data.clone()
        tampered[tampered.size / 2] = (tampered[tampered.size / 2].toInt() xor 0x01).toByte()
        val photo = UUID.randomUUID()
        val upload = UUID.fromString(
            createUpload(f, f.eng, photo, d, device, data, sha(data), 201)
                .get("uploadId").asText(),
        )
        val half = tampered.size / 2 + 10
        patchChunk(f.eng, upload, 0, Arrays.copyOfRange(tampered, 0, half)).andExpect(status().isOk())
        patchChunk(f.eng, upload, half.toLong(), Arrays.copyOfRange(tampered, half, tampered.size))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("FLD-409-004"))
            .andExpect(jsonPath("$.reupload").value(true))
            .andExpect(jsonPath("$.expectedSha256").value(sha(data)))
        assertThat(jdbc.queryForObject("SELECT upload_state FROM fld.photo WHERE id = ?", String::class.java, photo))
            .isEqualTo("REJECTED")
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core.attachment WHERE owner_id = ?", Int::class.java, photo))
            .isZero()
        assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM fld.upload_chunk c JOIN fld.upload_session s " +
                    "ON s.id = c.session_id WHERE s.photo_id = ?",
                Int::class.java, photo,
            ),
        ).isEqualTo(2)
        val pulled = pull(f.eng, "ENG", f.round, device, null, 0L)
        assertThat(pulled.get("reuploadRequests").findValuesAsText("photoId")).containsExactly(photo.toString())
        assertThat(pulled.at("/reuploadRequests/0/reason").asText()).isEqualTo("HASH_MISMATCH")
        // 잠금 검증: 거부된 사진이 있으면 재업로드 전 잠금 불가
        call(post("/api/v1/fld/zones/" + f.zone + "/lock"), f.pm, "PM", null)
            .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.issues[0].kind").value("PHOTO_REJECTED"))
        // 재업로드(새 세션, 원본 그대로) → VERIFIED, 재업로드 지시 사라짐
        val upload2 = UUID.fromString(
            createUpload(f, f.eng, photo, d, device, data, sha(data), 201)
                .get("uploadId").asText(),
        )
        assertThat(upload2).isNotEqualTo(upload)
        patchChunk(f.eng, upload2, 0, data).andExpect(status().isOk())
            .andExpect(jsonPath("$.photoState").value("VERIFIED"))
        assertThat(pull(f.eng, "ENG", f.round, device, null, 0L).get("reuploadRequests")).isEmpty()
        assertThat(jdbc.queryForObject("SELECT reject_count FROM fld.photo WHERE id = ?", Int::class.java, photo)).isEqualTo(1)
        // 두 번째 사진도 같은 회차 체인에 연결 → 체인 검증 2고리 valid
        val data2 = jpeg(3)
        val photo2 = UUID.randomUUID()
        val up3 = UUID.fromString(
            createUpload(f, f.eng, photo2, d, device, data2, sha(data2), 201)
                .get("uploadId").asText(),
        )
        patchChunk(f.eng, up3, 0, data2).andExpect(status().isOk())
        call(get("/api/v1/fld/rounds/" + f.round + "/evidence/verify"), f.pm, "PM", null).andExpect(status().isOk())
            .andExpect(jsonPath("$.valid").value(true)).andExpect(jsonPath("$.length").value(2))
        // 업로드 후 WORM 원본 1바이트 변조(로컬 WORM 모사 우회) → verify MISMATCH
        call(get("/api/v1/fld/photos/" + photo + "/verify"), f.pm, "QA", null)
            .andExpect(jsonPath("$.result").value("MATCH"))
        val att = jdbc.queryForMap(
            "SELECT a.bucket, a.object_key FROM fld.photo p JOIN core.attachment a " +
                "ON a.id = p.attachment_id WHERE p.id = ?",
            photo,
        )
        val original: Path = EVIDENCE_ROOT.resolve(att["bucket"] as String).resolve(att["object_key"] as String)
        val bytes = Files.readAllBytes(original)
        bytes[bytes.size - 1] = (bytes[bytes.size - 1].toInt() xor 0x01).toByte()
        Files.write(original, bytes)
        call(get("/api/v1/fld/photos/" + photo + "/verify"), f.pm, "QA", null)
            .andExpect(jsonPath("$.result").value("MISMATCH"))
    }

    // ================================================================== TC-FLD-011 · BR-FLD-009 · fld.survey.completed

    @Test
    @DisplayName("TC-FLD-011 · BR-FLD-009 · fld.survey.completed: 잠금 검증 422 목록 → 잠금 · 잠긴 구역 수정(ENG 거부 · PM 사유) → 모든 구역 잠금 시 1회만 발행 → RPT · CST 구독, RPT 스냅샷 fld::api 원천, QAR 사진 원천")
    fun zoneLockAndSurveyCompleted() {
        val f = fixture()
        val device = UUID.randomUUID()
        val zone2 = zone(f.round, f.pm, f.eng, "1F-B", f.floor)
        val equipment = equipment(200)
        val d = UUID.randomUUID()
        val draft = UUID.randomUUID()
        push(
            f.eng, "ENG", device, f.round, 0,
            op(UUID.randomUUID(), d, "DefectCreated", hlc(0, 0, "z"), created(f.zone, "CRK", f.column)),
            op(
                UUID.randomUUID(), d, "DefectMeasured", hlc(1, 0, "z"),
                measured(
                    "width_mm", "0.30", "INSTRUMENT",
                    equipment,
                ),
            ),
            op(UUID.randomUUID(), d, "DefectMeasured", hlc(2, 0, "z"), measured("length_m", "2.45", "VISUAL", null)),
            op(UUID.randomUUID(), draft, "DefectCreated", hlc(3, 0, "z"), created(f.zone, "SPA", f.column)),
            op(UUID.randomUUID(), draft, "DefectCreated", hlc(4, 0, "z"), created(f.zone, "SPA", f.column)),
        )
        // TC-FLD-011: 필수값 누락 결함 → 422 + 목록, lock-check 로 미리 확인 가능
        call(get("/api/v1/fld/zones/" + f.zone + "/lock-check"), f.pm, "PM", null)
            .andExpect(jsonPath("$.ready").value(false)).andExpect(jsonPath("$.issues.length()").value(1))
        call(post("/api/v1/fld/zones/" + f.zone + "/lock"), f.pm, "PM", null)
            .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("FLD-422-002"))
            .andExpect(jsonPath("$.reason").value("FLD_ZONE_NOT_READY"))
            .andExpect(jsonPath("$.issues[0].kind").value("REQUIRED_MISSING"))
            .andExpect(jsonPath("$.issues[0].defectCode").value("SPA-0001"))
        call(post("/api/v1/fld/zones/" + f.zone + "/lock"), f.eng, "ENG", null).andExpect(status().isForbidden())
        // ENG 는 본인 작성 24h 이내 삭제 가능(Tombstone, 사유 필수)
        val rm = push(
            f.eng, "ENG", device, f.round, 0,
            op(UUID.randomUUID(), draft, "DefectRemoved", hlc(10, 0, "z"), "{\"reason\":\"\"}"),
            op(UUID.randomUUID(), draft, "DefectRemoved", hlc(11, 0, "z"), "{\"reason\":\"중복 기록\"}"),
        )
        assertThat(rm.findValuesAsText("status")).containsExactly("REJECTED", "ACCEPTED")
        assertThat(rm.at("/results/1/defectStatus").asText()).isEqualTo("REMOVED")
        call(post("/api/v1/fld/zones/" + f.zone + "/lock"), f.pm, "PM", null).andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("LOCKED"))
        assertThat(defect(f.pm, "PM", d).get("status").asText()).isEqualTo("VERIFIED")
        assertThat(outbox("fld.zone.locked", f.zone)).isEqualTo(1)
        assertThat(outbox("fld.survey.completed", f.round)).isZero() // 구역 2 미잠금
        // BR-FLD-009: 잠긴 구역 — ENG 수정 거부, PM 은 사유와 함께 after_lock
        val memo = "{\"fields\":{\"memo\":\"잠금 후 보완\"}}"
        assertThat(
            push(
                f.eng, "ENG", device, f.round, 0,
                op(
                    UUID.randomUUID(), d, "DefectAttributesSet",
                    hlc(20, 0, "z"), memo,
                ),
            ).at("/results/0/reason").asText(),
        ).isEqualTo("ZONE_LOCKED")
        val pmDevice = UUID.randomUUID()
        assertThat(
            push(
                f.pm, "PM", pmDevice, f.round, 0,
                op(
                    UUID.randomUUID(), d, "DefectAttributesSet",
                    hlc(21, 0, "p"), memo,
                ),
            ).at("/results/0/reason").asText(),
        ).isEqualTo("LOCK_REASON_REQUIRED")
        val afterOp = UUID.randomUUID()
        val after = push(
            f.pm, "PM", pmDevice, f.round, 0,
            op(
                afterOp, d, "DefectAttributesSet", hlc(22, 0, "p"),
                memo, null, "현장 재확인 결과 보완",
            ),
        )
        assertThat(after.at("/results/0/afterLock").asBoolean()).isTrue()
        assertThat(jdbc.queryForObject("SELECT after_lock FROM fld.defect_event WHERE op_id = ?", Boolean::class.java, afterOp))
            .isTrue()
        // 구역 2 (결함 없음) 잠금 → 회차 완료 · fld.survey.completed 1회
        call(post("/api/v1/fld/zones/" + zone2 + "/lock"), f.pm, "PM", null).andExpect(status().isOk())
        assertThat(outbox("fld.survey.completed", f.round)).isEqualTo(1)
        val completed = lastOutbox("fld.survey.completed", f.round)
        assertThat(completed.get("zoneCount").asInt()).isEqualTo(2)
        assertThat(completed.get("defectCount").asInt()).isEqualTo(1)
        // 해제(사유 필수) → 재잠금해도 다시 발행하지 않음
        call(post("/api/v1/fld/zones/" + zone2 + "/unlock"), f.pm, "PM", "{\"reason\":\"짧음\"}")
            .andExpect(status().isUnprocessableEntity())
        call(post("/api/v1/fld/zones/" + zone2 + "/unlock"), f.pm, "PM", "{\"reason\":\"추가 조사 필요(누수 흔적)\"}")
            .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("IN_PROGRESS"))
        call(post("/api/v1/fld/zones/" + zone2 + "/lock"), f.pm, "PM", null).andExpect(status().isOk())
        assertThat(outbox("fld.survey.completed", f.round)).isEqualTo(1)
        assertThat(jdbc.queryForObject("SELECT count(*) FROM fld.zone_lock_audit WHERE zone_id = ?", Int::class.java, zone2))
            .isEqualTo(3)

        // CST 마일스톤 WBS(현장조사) + RPT · CST 구독(실제 이벤트 흐름)
        val wbs = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO cst.wbs_node(id, project_id, code, name, weight_pct, milestone_event, sort_order) " +
                "VALUES (?, ?, 'W-FLD', '현장조사', 30, 'fld.survey.completed', 1)",
            wbs, f.project,
        )
        drain()
        assertThat(
            jdbc.queryForObject(
                "SELECT defect_count FROM rpt.field_survey_completion WHERE round_id = ?",
                Int::class.java, f.round,
            ),
        ).isEqualTo(1)
        assertThat(
            jdbc.queryForObject(
                "SELECT pct_complete FROM cst.progress_record WHERE wbs_id = ?",
                java.math.BigDecimal::class.java, wbs,
            ),
        ).isEqualByComparingTo("100")

        // RPT 스냅샷: 결함은 fld::api 원천(요청 본문 defects 없음) — 확정 측정 · 장비 · 부재 매핑
        val report = flow.createReport(f.pm, f.project, f.building, "RT_PRC", today())
        val reportId = UUID.fromString(report.get("id").asText())
        val frozen = flow.freeze(
            f.pm, reportId,
            """
                {"facilityName":"합성 FLD 본관","fldRoundId":"%s",
                 "buildings":[{"code":"B01","name":"본관","buildingId":"%s","grossAreaM2":3200}],
                 "memberGroups":[{"buildingCode":"B01","floorCode":"1F","memberType":"COLUMN","memberCount":12}]}""".trimIndent()
                .format(f.round, f.building),
        )
        assertThat(frozen.get("defectCount").asInt()).isEqualTo(1)
        assertThat(frozen.at("/sourceWatermarks/fld").asText()).isEqualTo("fld::api")
        assertThat(frozen.at("/sourceWatermarks/roundStatus").asText()).isEqualTo("COMPLETED")
        assertThat(frozen.get("issues").findValuesAsText("severity")).doesNotContain("BLOCKING")
        val doc = tree(
            jdbc.queryForObject(
                "SELECT document::text FROM rpt.snapshot WHERE id = ?::uuid", String::class.java,
                frozen.get("snapshotId").asText(),
            ),
        )
        assertThat(doc.at("/defects/0/id").asText()).isEqualTo("CRK-0001")
        assertThat(doc.at("/defects/0/memberType").asText()).isEqualTo("COLUMN")
        assertThat(doc.at("/defects/0/floorCode").asText()).isEqualTo("1F")
        assertThat(doc.at("/defects/0/widthMm").decimalValue()).isEqualByComparingTo("0.30")
        assertThat(doc.at("/defects/0/equipmentId").asText()).isEqualTo(equipment.toString())
        flow.call(
            RptFlow.postJson(
                "/api/v1/rpt/reports/" + reportId + "/snapshots",
                """
                {"fldRoundId":"%s","buildings":[{"code":"B01","grossAreaM2":1}],"memberGroups":[],
                 "defects":[{"id":"X","buildingCode":"B01","floorCode":"1F","defectType":"CRACK"}]}""".trimIndent().format(f.round),
            ),
            f.pm, "PM", 422,
        )

        // QAR AC-PHO 원천(fld::api): 검증 사진 없음 → 빈 목록(연동됨), 회차 없는 프로젝트 → null(미연동)
        val ev = qarEvidence.evidence(QarEvidencePort.Query(f.project, null, f.building, java.util.List.of(), today()))
        assertThat(ev.photos).isEmpty()
        assertThat(
            qarEvidence.evidence(
                QarEvidencePort.Query(
                    flow.project(employee()), null, null, java.util.List.of(),
                    today(),
                ),
            ).photos,
        ).isNull()
    }

    // ================================================================== AI 제안 · discrepancy · 음성 메모

    @Test
    @DisplayName("FR-FLD-012 · A8-8: AI 제안(사람 0.30 ↔ AI 0.90 = 3배) → fld.ai-suggestion.discrepancy 1회 → QAR 구독, 미결 제안은 잠금 차단 → 결정 op → 해제 · 음성 메모 · AIP 워커 꺼짐 = DISABLED")
    fun aiSuggestionDiscrepancyAndVoice() {
        val f = fixture()
        val device = UUID.randomUUID()
        val d = recordedCrack(f, device, f.eng, "ENG", f.column)
        val data = jpeg(4)
        val photo = UUID.randomUUID()
        val up = UUID.fromString(createUpload(f, f.eng, photo, d, device, data, sha(data), 201).get("uploadId").asText())
        patchChunk(f.eng, up, 0, data).andExpect(status().isOk())
        // AIP 워커 꺼짐 → DISABLED(제안 없음), 켜짐 → 동기 Job(CRACK_MEASURE) 결과 폭 0.3 → 제안 1(사람 값과 같음 → 불일치 아님)
        aipWorker.setEnabled(false)
        try {
            call(post("/api/v1/fld/photos/" + photo + "/ai:analyze"), f.eng, "ENG", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISABLED"))
        } finally {
            aipWorker.reset()
        }
        val a1 = tree(
            call(post("/api/v1/fld/photos/" + photo + "/ai:analyze"), f.eng, "ENG", null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("SUGGESTED")).andReturn().response
                .contentAsString,
        )
        val sug1 = UUID.fromString(a1.get("suggestionId").asText())
        assertThat(a1.get("discrepancyRatio").isNull()).isTrue()
        assertThat(
            jdbc.queryForObject(
                "SELECT width_mm FROM fld.ai_suggestion WHERE id = ?", java.math.BigDecimal::class.java,
                sug1,
            ),
        ).isEqualByComparingTo("0.3")
        val s = tree(
            call(
                post("/api/v1/fld/internal/ai-suggestions"), admin, "ADMIN",
                """
                {"defectId":"%s","photoId":"%s","modelVersion":"crack-seg-synthetic-1","widthMm":0.90,"confidence":0.91,
                 "result":{"polygons":[]}}""".trimIndent().format(d, photo),
            ).andExpect(status().isCreated()).andReturn().response
                .contentAsString,
        )
        val sug = UUID.fromString(s.get("suggestionId").asText())
        assertThat(s.get("defectStatus").asText()).isEqualTo("AI_SUGGESTED")
        assertThat(s.get("discrepancyRatio").decimalValue()).isEqualByComparingTo("3.000")
        assertThat(defect(f.eng, "ENG", d).at("/attrs/width_mm").decimalValue()).isEqualByComparingTo("0.30") // BR-FLD-004
        assertThat(outbox("fld.ai-suggestion.discrepancy", d)).isEqualTo(1)
        call(
            post("/api/v1/fld/internal/ai-suggestions"), f.eng, "ENG",
            "{\"defectId\":\"%s\",\"modelVersion\":\"x\"}"
                .format(d),
        ).andExpect(status().isForbidden())
        call(post("/api/v1/fld/zones/" + f.zone + "/lock"), f.pm, "PM", null)
            .andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.issues[0].kind").value("AI_SUGGESTION_PENDING"))
        val dec = push(
            f.eng, "ENG", device, f.round, 0,
            op(
                UUID.randomUUID(), d, "AiSuggestionDecided", hlc(100, 0, "v"),
                "{\"suggestionId\":\"%s\",\"decision\":\"REJECTED\"}".format(sug),
            ),
            op(
                UUID.randomUUID(), d, "AiSuggestionDecided", hlc(101, 0, "v"),
                "{\"suggestionId\":\"%s\",\"decision\":\"ACCEPTED\"}".format(sug),
            ),
            op(
                UUID.randomUUID(), d, "AiSuggestionDecided", hlc(102, 0, "v"),
                "{\"suggestionId\":\"%s\",\"decision\":\"ACCEPTED\"}".format(sug1),
            ),
        )
        assertThat(dec.findValuesAsText("status")).containsExactly("ACCEPTED", "REJECTED", "ACCEPTED")
        assertThat(dec.at("/results/0/defectStatus").asText()).isEqualTo("AI_SUGGESTED") // 제안 1 아직 미결
        assertThat(dec.at("/results/2/defectStatus").asText()).isEqualTo("RECORDED")
        assertThat(dec.at("/results/1/reason").asText()).isEqualTo("SUGGESTION_DECIDED")
        assertThat(jdbc.queryForObject("SELECT decision FROM fld.ai_suggestion WHERE id = ?", String::class.java, sug))
            .isEqualTo("REJECTED")
        assertThat(outbox("fld.ai-suggestion.decided", sug)).isEqualTo(1)
        assertThat(outbox("fld.ai-suggestion.discrepancy", d)).isEqualTo(1) // 결정 때 다시 안 냄
        drain()
        assertThat(
            jdbc.queryForObject(
                "SELECT ratio FROM qar.fld_ai_discrepancy WHERE suggestion_id = ?",
                java.math.BigDecimal::class.java, sug,
            ),
        ).isEqualByComparingTo("3.000")

        // 음성 메모: 원본 음성 = core 첨부(여기서는 검증된 첨부 재사용), 없는 첨부는 거부
        val att = jdbc.queryForObject("SELECT attachment_id FROM fld.photo WHERE id = ?", UUID::class.java, photo)
        val memo = UUID.randomUUID()
        val v = push(
            f.eng, "ENG", device, f.round, 0,
            op(
                UUID.randomUUID(), d, "VoiceMemoAttached", hlc(200, 0, "v"),
                """
                        {"voiceMemoId":"%s","attachmentId":"%s","transcript":"하부 백태 동반 누수 흔적","sttModel":"whisper-small-ko",
                         "durationMs":8200}""".trimIndent().format(memo, att),
            ),
            op(
                UUID.randomUUID(), d, "VoiceMemoAttached", hlc(201, 0, "v"),
                "{\"voiceMemoId\":\"%s\",\"attachmentId\":\"%s\"}".format(UUID.randomUUID(), UUID.randomUUID()),
            ),
        )
        assertThat(v.findValuesAsText("status")).containsExactly("ACCEPTED", "REJECTED")
        assertThat(jdbc.queryForObject("SELECT transcript FROM fld.voice_memo WHERE id = ?", String::class.java, memo))
            .isEqualTo("하부 백태 동반 누수 흔적")
        assertThat(defect(f.eng, "ENG", d).at("/voiceMemos/0/voiceMemoId").asText()).isEqualTo(memo.toString())

        // QAR AC-PHO 원천: 검증 사진 1장(결함 번호 CRK-0001)
        call(post("/api/v1/fld/zones/" + f.zone + "/lock"), f.pm, "PM", null).andExpect(status().isOk())
        val photos = qarEvidence.evidence(QarEvidencePort.Query(f.project, null, f.building, java.util.List.of(), today()))
            .photos
        assertThat(photos).hasSize(1)
        assertThat(photos!![0].defectId).isEqualTo("CRK-0001")
        assertThat(photos[0].sha256).isEqualTo(sha(data))
    }

    // ================================================================== 권한 · 검증 · TC-FLD-015

    @Test
    @DisplayName("A2 권한 · 검증 · TC-FLD-015: 비투입 ENG 403 · 미배정 구역 ENG 거부 · 다른 건물 위치 노드 거부 · 시스템 이벤트 거부 · 시계 +10분 드리프트 경고")
    fun permissionsAndValidation() {
        val f = fixture()
        val device = UUID.randomUUID()
        val outsider = employee()
        call(
            post("/api/v1/fld/sync/push"), outsider, "ENG",
            """{"deviceId":"%s","roundId":"%s","ops":[%s]}""".format(
                device, f.round,
                op(UUID.randomUUID(), UUID.randomUUID(), "DefectCreated", hlc(0, 0, "x"), created(f.zone, "CRK", null)),
            ),
        )
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CORE-403-002"))
        call(get("/api/v1/fld/sync/pull?roundId=" + f.round), outsider, "ENG", null).andExpect(status().isForbidden())
        // 투입됐지만 구역 배정 아님 → REJECTED NOT_ASSIGNED
        val eng2 = employee()
        flow.member(f.project, eng2, "PART")
        val otherBuildingNode = node(building("합성 다른 동"), null, "FLOOR", null, "9F")
        val d = UUID.randomUUID()
        val r = push(
            eng2, "ENG", device, f.round, 0,
            op(UUID.randomUUID(), d, "DefectCreated", hlc(0, 0, "x"), created(f.zone, "CRK", null)),
        )
        assertThat(r.at("/results/0/reason").asText()).isEqualTo("NOT_ASSIGNED")
        val v = push(
            f.eng, "ENG", device, f.round, 0,
            op(UUID.randomUUID(), d, "DefectCreated", hlc(600_000, 0, "x"), created(f.zone, "CRK", otherBuildingNode)),
            op(UUID.randomUUID(), d, "DefectCreated", hlc(600_001, 0, "x"), created(f.zone, "XYZ", null)),
            op(
                UUID.randomUUID(), d, "DefectCreated", hlc(600_002, 0, "x"),
                "{\"zoneId\":\"%s\",\"typeCode\":\"CRK\",\"geomNorm\":{\"type\":\"LineString\",\"coords\":[[1.4,0.2]]}}"
                    .format(f.zone),
            ),
            op(UUID.randomUUID(), d, "DefectVerified", hlc(600_003, 0, "x"), "{}"),
            op(
                UUID.randomUUID(), UUID.randomUUID(), "DefectMeasured", hlc(600_004, 0, "x"),
                measured("width_mm", "0.2", "VISUAL", null),
            ),
            op(UUID.randomUUID(), d, "DefectCreated", "1728950400123:3:bad", created(f.zone, "CRK", null)),
        )
        assertThat(v.findValuesAsText("reason")).containsExactly(
            "UNKNOWN_LOCATION_NODE", "UNKNOWN_TYPE_CODE",
            "INVALID_GEOMETRY", "UNKNOWN_EVENT_TYPE", "UNKNOWN_DEFECT", "INVALID_HLC",
        )
        // TC-FLD-015: 기기 시계 +10분 → 드리프트 경고(기록은 서버 수신 시각 received_at 기준)
        assertThat(v.get("warnings").findValuesAsText("")).isNotNull()
        assertThat(v.get("warnings").toString()).contains("CLOCK_DRIFT")
        assertThat(v.get("clockDriftMs").asLong()).isGreaterThan(5L * 60_000)
        // 500건 상한 초과 → 422
        val many: MutableList<String> = ArrayList()
        for (i in 0 until 501) {
            many.add(op(UUID.randomUUID(), UUID.randomUUID(), "DefectRemoved", hlc(i.toLong(), 0, "x"), "{\"reason\":\"합성\"}"))
        }
        call(
            post("/api/v1/fld/sync/push"), f.eng, "ENG",
            "{\"deviceId\":\"%s\",\"roundId\":\"%s\",\"ops\":[%s]}"
                .format(device, f.round, many.joinToString(",")),
        ).andExpect(status().isUnprocessableEntity())
        // ENG 는 남이 만든 결함을 삭제할 수 없다(A2: 본인 작성 24h 이내만)
        val pmDefect = recordedCrack(f, UUID.randomUUID(), f.pm, "PM", null)
        assertThat(
            push(
                f.eng, "ENG", device, f.round, 0,
                op(
                    UUID.randomUUID(), pmDefect, "DefectRemoved",
                    hlc(700, 0, "x"), "{\"reason\":\"중복\"}",
                ),
            ).at("/results/0/reason").asText(),
        ).isEqualTo("REMOVE_NOT_ALLOWED")
        // 같은 프로젝트에 같은 회차 번호 → 409
        call(
            post("/api/v1/fld/rounds"), f.pm, "PM",
            """{"projectId":"%s","buildingId":"%s","roundNo":1,"surveyType":"REGULAR"}""".format(
                f.project,
                f.building,
            ),
        ).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("FLD-409-007"))
        call(get("/api/v1/fld/rounds/" + f.round), f.eng, "ENG", null).andExpect(status().isOk())
            .andExpect(jsonPath("$.zones[0].status").value("IN_PROGRESS"))
    }

    // ================================================================== 보안 검토 FLD-02 업로드 한도

    @Autowired
    lateinit var photoUploads: com.atomeng.erp.fld.application.PhotoUploadService

    @Autowired
    lateinit var storage: com.atomeng.common.evidence.ObjectStorage

    private fun rawUpload(f: Fx, photo: UUID, sha: String, size: Long, mime: String?): ResultActions {
        return call(
            post("/api/v1/fld/uploads"), f.eng, "ENG",
            """{"photoId":"%s","roundId":"%s","sha256":"%s","sizeBytes":%d%s}""".format(
                photo, f.round, sha, size,
                if (mime == null) "" else ",\"mimeType\":\"" + mime + "\"",
            ),
        )
    }

    @Test
    @DisplayName("보안 검토 FLD-02 · 05: 다른 회차 defectId 422 · 신고 크기 상한 413 · 사진 외 MIME 422 · 사용자당 열린 세션 20개 상한 429 · 청크 본문 상한 413")
    fun uploadLimits() {
        val f = fixture()
        rawUpload(f, UUID.randomUUID(), "1".repeat(64), 60L * 1024 * 1024, null)
            .andExpect(status().isPayloadTooLarge()).andExpect(jsonPath("$.code").value("FLD-413-002"))
        // FLD-05: 이 회차의 결함이 아닌 defectId → 422
        call(
            post("/api/v1/fld/uploads"), f.eng, "ENG",
            """{"photoId":"%s","roundId":"%s","defectId":"%s","sha256":"%s","sizeBytes":100}""".format(
                UUID.randomUUID(),
                f.round, UUID.randomUUID(), "4".repeat(64),
            ),
        ).andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.code").value("FLD-422-001"))
        rawUpload(f, UUID.randomUUID(), "2".repeat(64), 100, "text/html")
            .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("FLD-422-004"))
        var first: UUID? = null
        for (i in 0 until 20) {
            val c = tree(
                rawUpload(f, UUID.randomUUID(), "%064x".format(1000 + i), 100, "image/jpeg")
                    .andExpect(status().isCreated()).andReturn().response.contentAsString,
            )
            first = if (first == null) UUID.fromString(c.get("uploadId").asText()) else first
        }
        rawUpload(f, UUID.randomUUID(), "3".repeat(64), 100, "image/jpeg")
            .andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("FLD-429-001"))
        // 청크 상한(5MB)을 넘는 본문은 읽기 전에 413
        patchChunk(f.eng, first!!, 0, ByteArray(5 * 1024 * 1024 + 1))
            .andExpect(status().isPayloadTooLarge()).andExpect(jsonPath("$.code").value("FLD-413-001"))
        // 만료 정리 후에는 다시 열 수 있다
        clock.advance(java.time.Duration.ofDays(8))
        assertThat(photoUploads.expireSessions()).isGreaterThanOrEqualTo(20)
        rawUpload(f, UUID.randomUUID(), "3".repeat(64), 100, "image/jpeg").andExpect(status().isCreated())
    }

    @Test
    @DisplayName("보안 검토 FLD-02: 만료 세션 PATCH → 410 FLD-410-001, 정리 작업이 EXPIRED · 임시 청크 삭제 / 신고 MIME ≠ 실제 형식 → 422 · REJECTED")
    fun uploadExpiryCleanupAndSniffing() {
        val f = fixture()
        val data = jpeg(9)
        val photo = UUID.randomUUID()
        val upload = UUID.fromString(
            tree(
                rawUpload(f, photo, sha(data), data.size.toLong(), "image/jpeg")
                    .andExpect(status().isCreated()).andReturn().response.contentAsString,
            ).get("uploadId").asText(),
        )
        patchChunk(f.eng, upload, 0, Arrays.copyOfRange(data, 0, 1000)).andExpect(status().isOk())
        val chunkKey = jdbc.queryForObject(
            "SELECT object_key FROM fld.upload_chunk WHERE session_id = ?", String::class.java,
            upload,
        )!!
        clock.advance(java.time.Duration.ofDays(8))
        patchChunk(f.eng, upload, 1000, Arrays.copyOfRange(data, 1000, 2000))
            .andExpect(status().isGone()).andExpect(jsonPath("$.code").value("FLD-410-001"))
        assertThat(photoUploads.expireSessions()).isGreaterThanOrEqualTo(1)
        assertThat(jdbc.queryForObject("SELECT status FROM fld.upload_session WHERE id = ?", String::class.java, upload))
            .isEqualTo("EXPIRED")
        assertThat(jdbc.queryForObject("SELECT count(*) FROM fld.upload_chunk WHERE session_id = ?", Int::class.java, upload))
            .isZero()
        assertThat(storage.exists(com.atomeng.common.evidence.Buckets.TEMP_UPLOAD, chunkKey)).isFalse()
        clock.reset()

        // PNG 원본을 JPEG 로 신고 → 조립 후 매직 바이트 불일치 → 422, 사진 REJECTED, core 첨부 미생성
        val out = ByteArrayOutputStream()
        ImageIO.write(BufferedImage(40, 40, BufferedImage.TYPE_INT_RGB), "png", out)
        val png = out.toByteArray()
        val photo2 = UUID.randomUUID()
        val up2 = UUID.fromString(
            tree(
                rawUpload(f, photo2, sha(png), png.size.toLong(), "image/jpeg")
                    .andExpect(status().isCreated()).andReturn().response.contentAsString,
            ).get("uploadId").asText(),
        )
        patchChunk(f.eng, up2, 0, png).andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.code").value("FLD-422-004"))
        assertThat(jdbc.queryForObject("SELECT upload_state FROM fld.photo WHERE id = ?", String::class.java, photo2))
            .isEqualTo("REJECTED")
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core.attachment WHERE owner_id = ?", Int::class.java, photo2))
            .isZero()
    }

    companion object {
        private val SEQ = AtomicInteger((System.nanoTime() % 100_000).toInt())
        private val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")

        private fun op(opId: UUID, defect: UUID, type: String, hlc: String, payload: String): String {
            return op(opId, defect, type, hlc, payload, null, null)
        }

        private fun op(
            opId: UUID,
            defect: UUID,
            type: String,
            hlc: String,
            payload: String,
            baseSeq: Long?,
            lockReason: String?,
        ): String {
            return "{\"opId\":\"%s\",\"defectId\":\"%s\",\"eventType\":\"%s\",\"hlc\":\"%s\",\"payload\":%s%s%s}"
                .format(
                    opId, defect, type, hlc, payload, if (baseSeq == null) "" else ",\"baseSeq\":" + baseSeq,
                    if (lockReason == null) "" else ",\"lockOverrideReason\":\"" + lockReason + "\"",
                )
        }

        private fun opIds(ops: Array<String>): Array<Any> {
            return Array<Any>(ops.size) { i -> UUID.fromString(ops[i].substring(9, 45)) }
        }

        private fun jpeg(seed: Int): ByteArray {
            val img = BufferedImage(360, 360, BufferedImage.TYPE_INT_RGB)
            val rnd = Random(seed.toLong())
            for (y in 0 until 360) {
                for (x in 0 until 360) {
                    img.setRGB(x, y, Color(rnd.nextInt(256), rnd.nextInt(256), rnd.nextInt(256)).rgb)
                }
            }
            val out = ByteArrayOutputStream()
            ImageIO.write(img, "jpg", out)
            return out.toByteArray()
        }

        private fun sha(b: ByteArray): String {
            return HashChain.sha256(ByteArrayInputStream(b))
        }
    }
}
