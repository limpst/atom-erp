package com.atomeng.erp

import com.atomeng.common.events.OutboxRelay
import com.atomeng.erp.aip.application.AsyncJobProcessor
import com.atomeng.erp.support.IntegrationTestBase
import com.atomeng.erp.support.RptFlow
import com.atomeng.erp.support.TestBeans.FakeAipWorker
import com.fasterxml.jackson.databind.JsonNode
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.Base64
import java.util.UUID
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
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put

/**
 * AI 균열 검토 화면(Flutter "AI 균열 검토") 서버 흐름 — 사진 → CRACK_DETECT Job → 제안 오버레이 묶음(이미지 크기 · bbox) →
 * 수정 수락(diff · 라벨 큐) → FLD 결함 초안(앱 push, method=AI) → 제안에 결함 연결(1회, DB 규칙 V0060) · 사진 원본 보기 범위.
 * 워커는 대역(FakeAipWorker, 합성 응답). 데이터는 전부 합성.
 */
class AipCrackReviewIntegrationTest : IntegrationTestBase() {

    @Autowired
    lateinit var worker: FakeAipWorker

    @Autowired
    lateinit var processor: AsyncJobProcessor

    @Autowired
    lateinit var relay: OutboxRelay

    @Autowired
    lateinit var storage: com.atomeng.common.evidence.ObjectStorage

    lateinit var flow: RptFlow

    @BeforeEach
    fun setUp() {
        worker.reset()
        flow = RptFlow(mvc, jdbc, objectMapper, relay)
        jdbc.update("UPDATE aip.job SET status = 'CANCELLED' WHERE status IN ('QUEUED','RUNNING','FAILED','PREEMPTED')")
    }

    private fun call(b: MockHttpServletRequestBuilder, actor: UUID, role: String, expect: Int): JsonNode =
        flow.call(b, actor, role, expect)

    private fun json(b: MockHttpServletRequestBuilder, body: String): MockHttpServletRequestBuilder =
        b.contentType(MediaType.APPLICATION_JSON).content(body)

    /** 프로젝트 회차 · 구역(ENG 배정) + 회차 체인의 합성 PNG 첨부 */
    private data class Fx(val pm: UUID, val eng: UUID, val project: UUID, val round: UUID, val zone: UUID, val photo: UUID)

    private fun fixture(): Fx {
        val pm = flow.employee("CRV-PM")
        val eng = flow.employee("CRV-ENG")
        val project = flow.project(pm)
        flow.member(project, eng, "PART")
        val building = flow.facBuilding(pm, "합성 균열 검토 건물", project)
        val round = UUID.fromString(call(json(post("/api/v1/fld/rounds"),
            """{"projectId":"$project","buildingId":"$building","surveyType":"PRECISE_INSPECTION"}"""), pm, "PM", 201)
            .get("id").asText())
        val zone = UUID.fromString(call(json(post("/api/v1/fld/rounds/$round/zones"),
            """{"zoneName":"1F-균열검토","assigneeId":"$eng"}"""), pm, "PM", 201).get("id").asText())
        val id = UUID.randomUUID()
        val key = "aip-crv/$id.png"
        storage.put(com.atomeng.common.evidence.Buckets.FIELD_ORIGINAL, key,
            java.io.ByteArrayInputStream(Base64.getDecoder().decode(AipIntegrationTest.PNG_B64)), "image/png")
        jdbc.update("""
                INSERT INTO core.attachment(id, bucket, object_key, file_name, mime_type, size_bytes, sha256, chain_hash,
                       owner_module, owner_type, owner_id, chain_scope, created_by, captured_at)
                VALUES (?, ?, ?, 'synthetic.png', 'image/png', 68, ?, ?, 'FLD', 'PHOTO', ?, ?, ?, now())""".trimIndent(),
            id, com.atomeng.common.evidence.Buckets.FIELD_ORIGINAL, key, AipIntegrationTest.PNG_SHA, "e".repeat(64),
            UUID.randomUUID(), round, pm)
        return Fx(pm, eng, project, round, zone, id)
    }

    private fun detect(f: Fx): UUID {
        val job = call(json(post("/api/v1/aip/jobs"), """
                {"serviceCode":"CRACK_DETECT","priority":1,"projectId":"${f.project}",
                 "inputs":[{"attachmentId":"${f.photo}","sha256":"${AipIntegrationTest.PNG_SHA}"}],
                 "params":{"chain":["CRACK_MEASURE"],"minConfidence":0.35}}""".trimIndent()), f.eng, "ENG", 202)
        val id = UUID.fromString(job.get("id").asText())
        assertThat(processor.runNext()).contains(id)
        return id
    }

    /** 앱(Flutter 균열 검토 화면)이 보내는 결함 초안 push: DefectCreated + 폭 · 길이 DefectMeasured(method AI) */
    private fun pushDraft(f: Fx, width: String, length: String): UUID {
        val defect = UUID.randomUUID()
        val device = UUID.randomUUID()
        val now = OffsetDateTime.now(clock.withZone(ZoneId.of("Asia/Seoul"))).toString()
        val ms = clock.instant().toEpochMilli()
        fun hlc(i: Int) = "%016d:%04d:crv".format(ms, i)
        val body = """
            {"deviceId":"$device","roundId":"${f.round}","clientLastPulledSeq":0,"ops":[
              {"opId":"${UUID.randomUUID()}","defectId":"$defect","eventType":"DefectCreated","hlc":"${hlc(0)}",
               "payload":{"zoneId":"${f.zone}","typeCode":"CRK","geomNorm":{"type":"Point","coords":[0.5,0.5]}}},
              {"opId":"${UUID.randomUUID()}","defectId":"$defect","eventType":"DefectMeasured","hlc":"${hlc(1)}",
               "payload":{"item":"width_mm","value":$width,"unit":"mm","method":"AI","measuredAt":"$now"}},
              {"opId":"${UUID.randomUUID()}","defectId":"$defect","eventType":"DefectMeasured","hlc":"${hlc(2)}",
               "payload":{"item":"length_m","value":$length,"unit":"m","method":"AI","measuredAt":"$now"}}]}"""
        val r = call(json(post("/api/v1/fld/sync/push"), body), f.eng, "ENG", 200)
        assertThat(r.findValuesAsText("status")).containsOnly("ACCEPTED")
        return defect
    }

    @Test
    @DisplayName("균열 검토: Job → 검토 묶음(이미지 2500×1500 · bbox r0,c0,r1,c1) → 수정 수락(diff · 라벨 큐) → 결함 초안 연결 1회 · 재연결 409")
    fun reviewModifyAndLinkDraft() {
        val f = fixture()
        val sys = UUID.randomUUID()
        call(json(put("/api/v1/aip/projects/${f.project}/consent"), "{\"trainingConsent\":true}"), sys, "SYSADMIN", 200)
        call(json(put("/api/v1/aip/attachments/${f.photo}/privacy"), "{\"blurDone\":true}"), sys, "SYSADMIN", 200)
        val job = detect(f)

        // 사진별 Job: 방금 Job 이 보인다(재요청 대신 기존 결과 보기)
        val jobs = call(get("/api/v1/aip/photos/${f.photo}/jobs"), f.eng, "ENG", 200)
        assertThat(jobs.map { it.get("id").asText() }).contains(job.toString())
        assertThat(jobs.get(0).get("status").asText()).isEqualTo("SUCCEEDED")

        val sid = call(get("/api/v1/aip/photos/${f.photo}/suggestions"), f.eng, "ENG", 200).get(0).get("id").asText()
        val before = call(get("/api/v1/aip/suggestions/$sid/review"), f.eng, "ENG", 200)
        assertThat(before.at("/job/imageWidth").asInt()).isEqualTo(2500)
        assertThat(before.at("/job/imageHeight").asInt()).isEqualTo(1500)
        assertThat(before.at("/job/bboxOrder").asText()).isEqualTo("r0,c0,r1,c1")
        assertThat(before.at("/suggestion/geometry/px").toString()).isEqualTo("[747,1547,754,2447]")
        assertThat(before.at("/training/stage").asText()).isEqualTo("UNDECIDED")
        assertThat(before.at("/training/blockers")).isEmpty()

        // 결정 전에는 결함 초안에 연결할 수 없다(BR-AIP-001)
        val draft = pushDraft(f, "0.25", "0.04")
        assertThat(call(json(post("/api/v1/aip/suggestions/$sid/defect-link"), "{\"defectId\":\"$draft\"}"), f.eng, "ENG", 409)
            .get("code").asText()).isEqualTo("AIP-409-001")

        // 수정 수락: 폭 0.30 → 0.25, bbox 보정
        call(json(post("/api/v1/aip/suggestions/$sid/decision"),
            """{"decision":"MODIFIED","reasonCode":"WIDTH_OFF","modified":{"widthMaxMm":0.25,
                "geometry":{"type":"bbox","px":[745,1540,756,2450]}}}"""), f.eng, "ENG", 200)
        val after = call(get("/api/v1/aip/suggestions/$sid/review"), f.eng, "ENG", 200)
        assertThat(after.at("/feedback/decision").asText()).isEqualTo("MODIFIED")
        assertThat(after.at("/feedback/diff").toString()).contains("widthMaxMm").contains("geometry")
        assertThat(after.at("/training/stage").asText()).isEqualTo("LABEL_QUEUE")
        assertThat(after.at("/training/trainingEligible").asBoolean()).isFalse()   // BR-AIP-012 ① 커밋 전 false
        assertThat(after.at("/labelTask/status").asText()).isEqualTo("OPEN")

        // 결함 초안 연결(1회) · 같은 결함 재호출은 그대로 · 다른 결함 409 · DB 도 막는다
        val linked = call(json(post("/api/v1/aip/suggestions/$sid/defect-link"), "{\"defectId\":\"$draft\"}"), f.eng, "ENG", 200)
        assertThat(linked.at("/suggestion/confirmed_defect_id").asText()).isEqualTo(draft.toString())
        call(json(post("/api/v1/aip/suggestions/$sid/defect-link"), "{\"defectId\":\"$draft\"}"), f.eng, "ENG", 200)
        val other = UUID.randomUUID()
        call(json(post("/api/v1/aip/suggestions/$sid/defect-link"), "{\"defectId\":\"$other\"}"), f.eng, "ENG", 409)
        assertThatThrownBy { jdbc.update("UPDATE aip.suggestion SET confirmed_defect_id = ? WHERE id = ?::uuid", other, sid) }
            .hasMessageContaining("AIP_DEFECT_LINK_IMMUTABLE")
        call(json(post("/api/v1/aip/suggestions/$sid/defect-link"), "{}"), f.eng, "ENG", 422)

        // 결함 초안: FLD 에 AI 측정값(확정 · 잠정 아님)으로 들어갔다 — 기술자가 수락한 값만
        val d = call(get("/api/v1/fld/defects/$draft"), f.eng, "ENG", 200)
        assertThat(d.at("/attrs/width_mm").decimalValue()).isEqualByComparingTo("0.25")
        assertThat(d.at("/measureMeta/width_mm/method").asText()).isEqualTo("AI")

        // 범위 밖 기술자: 검토 · 연결 · Job 목록 403
        val outsider = flow.employee("CRV-OUT")
        call(get("/api/v1/aip/suggestions/$sid/review"), outsider, "ENG", 403)
        call(get("/api/v1/aip/photos/${f.photo}/jobs"), outsider, "ENG", 403)
        call(json(post("/api/v1/aip/suggestions/$sid/defect-link"), "{\"defectId\":\"$draft\"}"), outsider, "ENG", 403)
    }

    @Test
    @DisplayName("균열 검토: 거절 제안은 결함 초안 연결 409 · 동의 없는 프로젝트는 학습 경로 막힘(NO_PROJECT_CONSENT · BLUR_NOT_DONE)")
    fun rejectedCannotLinkAndTrainingBlockers() {
        val f = fixture()
        detect(f)
        val sid = call(get("/api/v1/aip/photos/${f.photo}/suggestions"), f.eng, "ENG", 200).get(0).get("id").asText()
        call(json(post("/api/v1/aip/suggestions/$sid/decision"), "{\"decision\":\"REJECTED\",\"reasonCode\":\"FALSE_POSITIVE\"}"),
            f.eng, "ENG", 200)
        val r = call(get("/api/v1/aip/suggestions/$sid/review"), f.eng, "ENG", 200)
        assertThat(r.at("/training/stage").asText()).isEqualTo("NOT_QUEUED")
        assertThat(r.at("/training/blockers").toString()).contains("NO_PROJECT_CONSENT").contains("BLUR_NOT_DONE")
        call(json(post("/api/v1/aip/suggestions/$sid/defect-link"), "{\"defectId\":\"${UUID.randomUUID()}\"}"), f.eng, "ENG", 409)
    }

    @Test
    @DisplayName("사진 원본 보기: 투입 인원은 저장 원본 PNG(nosniff · no-store), 범위 밖 403, 없는 첨부 404")
    fun photoImageScope() {
        val f = fixture()
        val r = mvc.perform(`as`(get("/api/v1/aip/photos/${f.photo}/image").accept("image/*, application/problem+json"), f.eng, "ENG")).andReturn()
        assertThat(r.response.status).isEqualTo(200)
        assertThat(r.response.contentType).isEqualTo("image/png")
        assertThat(r.response.getHeader("X-Content-Type-Options")).isEqualTo("nosniff")
        assertThat(r.response.getHeader("Cache-Control")).contains("no-store")
        assertThat(r.response.contentAsByteArray).isEqualTo(Base64.getDecoder().decode(AipIntegrationTest.PNG_B64))
        val outsider = flow.employee("CRV-IMG-OUT")
        assertThat(mvc.perform(`as`(get("/api/v1/aip/photos/${f.photo}/image").accept("image/*, application/problem+json"), outsider, "ENG"))
            .andReturn().response.status).isEqualTo(403)
        assertThat(mvc.perform(`as`(get("/api/v1/aip/photos/${UUID.randomUUID()}/image").accept("image/*, application/problem+json"), f.eng, "ENG"))
            .andReturn().response.status).isEqualTo(404)
    }
}
