package com.atomeng.erp

import com.atomeng.common.events.OutboxRelay
import com.atomeng.common.evidence.Buckets
import com.atomeng.common.evidence.ObjectStorage
import com.atomeng.erp.aip.api.AipSubscriptionContracts
import com.atomeng.erp.aip.application.AsyncJobProcessor
import com.atomeng.erp.aip.application.port.AipWorkerPort
import com.atomeng.erp.eqp.api.FlightPlanEvents
import com.atomeng.erp.support.DroneFrameSamples
import com.atomeng.erp.support.IntegrationTestBase
import com.atomeng.erp.support.RptFlow
import com.atomeng.erp.support.TestBeans.FakeAipWorker
import com.atomeng.erp.support.TestBeans.FakePilotQualification
import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.json.JsonMapper
import com.networknt.schema.JsonSchemaFactory
import com.networknt.schema.SpecVersion
import com.networknt.schema.ValidationMessage
import java.io.ByteArrayInputStream
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.time.LocalDate
import java.time.ZoneId
import java.util.HexFormat
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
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
 * 드론 점검 파이프라인(Notion 설계 아이디어 G · V0064 · V0065) 서버 흐름:
 * 비행계획(EQP) → 사전 검사(관할 승인 · 조종자 자격 · 예약) → 제출 → 승인(4-eyes) → 비행 기록(로그 파일 첨부) →
 * `eqp.flight-plan.completed` → AIP 비행 경로 읽기 모델 / 영상 업로드(WORM · 해시 재계산) → FRAME_EXTRACT Job(워커 대역) →
 * 프레임 core 첨부 · 위치(보간 · 텔레메트리) → 프레임마다 CRACK_DETECT Job → 제안 → 결함 메모.
 * 워커는 대역(FakeAipWorker + DroneFrameSamples 합성 JPEG), 데이터는 전부 합성.
 */
class DronePipelineIntegrationTest : IntegrationTestBase() {

    @Autowired
    lateinit var worker: FakeAipWorker

    @Autowired
    lateinit var pilots: FakePilotQualification

    @Autowired
    lateinit var processor: AsyncJobProcessor

    @Autowired
    lateinit var relay: OutboxRelay

    @Autowired
    lateinit var storage: ObjectStorage

    lateinit var flow: RptFlow

    private val seoul: ZoneId = ZoneId.of("Asia/Seoul")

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

    private fun today(): LocalDate = LocalDate.now(clock.withZone(seoul))

    private fun sha(b: ByteArray): String = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b))

    /** PM(RESP) · 승인 PM · 기술자(조종자) · UAV(보험 100일) · 확정 예약(내일~모레) */
    private data class Fx(val pm: UUID, val approver: UUID, val eng: UUID, val project: UUID, val drone: UUID,
                          val reservation: UUID)

    private fun fixture(): Fx {
        val admin = UUID.randomUUID()
        val pm = flow.employee("DRN-PM")
        val approver = flow.employee("DRN-PM2")
        val eng = flow.employee("DRN-ENG")
        val project = flow.project(pm)
        flow.member(project, eng, "PART")
        flow.member(project, approver, "PART")
        val drone = UUID.fromString(call(json(post("/api/v1/eqp/equipment"),
            """{"typeCode":"UAV","serialNo":"SYN-DRN-${UUID.randomUUID()}","model":"합성 드론","homeLocation":"합성 장비실"}"""),
            admin, "ADMIN", 201).get("id").asText())
        call(json(put("/api/v1/eqp/drones/$drone/profile"),
            """{"registrationNo":"SYN-UAV-${UUID.randomUUID().toString().take(8)}","mtowKg":6.5,
               "insurancePolicyNo":"SYN-INS","insuranceExpiresOn":"${today().plusDays(100)}"}"""), admin, "ADMIN", 200)
        val res = UUID.fromString(call(json(post("/api/v1/eqp/reservations"),
            """{"equipmentId":"$drone","projectId":"$project","from":"${today().plusDays(1)}","to":"${today().plusDays(2)}"}"""),
            eng, "ENG", 201).get("id").asText())
        call(json(post("/api/v1/eqp/reservations/$res:approve"), "{}"), pm, "PM", 200)
        return Fx(pm, approver, eng, project, drone, res)
    }

    private val area = "[[127.000,37.500],[127.010,37.500],[127.010,37.510],[127.000,37.510]]"
    private val track = "[[127.002,37.502,30],[127.005,37.505,60],[127.008,37.508,45]]"

    private fun plannedFrom(): String = today().plusDays(1).atTime(10, 0).atZone(seoul).toInstant().toString()

    private fun createPlan(f: Fx, pilot: UUID?, withReservation: Boolean): JsonNode = call(json(post("/api/v1/eqp/flight-plans"), """
        {"equipmentId":"${f.drone}","projectId":"${f.project}","siteName":"합성 현장","facilityName":"합성 교량",
         "plannedFrom":"${plannedFrom()}","plannedTo":"${today().plusDays(1).atTime(10, 40).atZone(seoul).toInstant()}",
         "maxAltM":60,"area":$area${if (pilot == null) "" else ",\"pilotId\":\"$pilot\""}
         ${if (withReservation) ",\"reservationId\":\"${f.reservation}\"" else ""}}""".trimIndent()), f.eng, "ENG", 201)

    private fun authority(f: Fx, plan: String) = call(json(post("/api/v1/eqp/flight-plans/$plan/authority-approval"), """
        {"authorityName":"합성 지방항공청","approvalNo":"SYN-DOS-${UUID.randomUUID().toString().take(6)}",
         "validFrom":"${today().atStartOfDay(seoul).toInstant()}","validTo":"${today().plusDays(3).atStartOfDay(seoul).toInstant()}"}"""
        .trimIndent()), f.eng, "ENG", 200)

    private fun check(plan: JsonNode, code: String): JsonNode = plan.get("checks").first { it.get("code").asText() == code }

    /** 계획 → 관할 승인 → 제출 → 승인 → 비행 기록(로그 PDF) 까지. 이벤트는 아직 Relay 하지 않는다 */
    private fun flown(f: Fx): JsonNode {
        val plan = createPlan(f, null, true).get("id").asText()
        authority(f, plan)
        call(post("/api/v1/eqp/flight-plans/$plan:submit"), f.eng, "ENG", 200)
        call(post("/api/v1/eqp/flight-plans/$plan:approve"), f.approver, "PM", 200)
        val log = "%PDF-1.4\n% synthetic flight log\n".toByteArray()
        val p = call(json(post("/api/v1/core/attachments:presign"), """
            {"fileName":"flight-log.pdf","mimeType":"application/pdf","sizeBytes":${log.size},"sha256":"${sha(log)}",
             "ownerModule":"EQP","ownerType":"FLIGHT_PLAN","ownerId":"$plan","chainScope":"$plan"}"""), f.eng, "ENG", 201)
        storage.put(Buckets.TEMP_UPLOAD, p.get("tempKey").asText(), ByteArrayInputStream(log), "application/pdf")
        val att = call(post("/api/v1/core/attachments/uploads/${p.get("uploadId").asText()}:complete"), f.eng, "ENG", 201)
            .get("attachmentId").asText()
        val start = today().plusDays(1).atTime(10, 2).atZone(seoul).toInstant()
        return call(json(post("/api/v1/eqp/flight-plans/$plan/flight-record"), """
            {"startedAt":"$start","endedAt":"${start.plusSeconds(25 * 60)}","track":$track,"rawLogAttachmentId":"$att"}"""),
            f.eng, "ENG", 200)
    }

    @Test
    @DisplayName("비행계획: 관할 승인 없이 제출 409(checks) → 승인 입력 · 제출 → 작성자 승인 403 · 다른 PM 승인 → 비행 기록(로그 PDF) → COMPLETED · 이벤트 계약 일치")
    fun planApproveAndRecord() {
        val f = fixture()
        val created = createPlan(f, null, true)
        val plan = created.get("id").asText()
        assertThat(created.get("status").asText()).isEqualTo("DRAFT")
        assertThat(created.get("pilotId").asText()).isEqualTo(f.eng.toString())   // 생략 = 요청자 본인
        assertThat(check(created, "AUTHORITY_APPROVAL").get("ok").asBoolean()).isFalse()
        assertThat(check(created, "RESERVATION").get("ok").asBoolean()).isTrue()
        assertThat(check(created, "PILOT_QUALIFICATION").get("ok").asBoolean()).isTrue()
        assertThat(check(created, "CHECKOUT").get("level").asText()).isEqualTo("WARN")
        val blocked = call(post("/api/v1/eqp/flight-plans/$plan:submit"), f.eng, "ENG", 409)
        assertThat(blocked.get("code").asText()).isEqualTo("EQP-409-013")
        assertThat(blocked.get("checks").toString()).contains("AUTHORITY_APPROVAL")

        val auth = authority(f, plan)
        assertThat(auth.get("flightApprovalId").isNull).isFalse()
        assertThat(check(auth, "AUTHORITY_APPROVAL").get("ok").asBoolean()).isTrue()
        assertThat(call(post("/api/v1/eqp/flight-plans/$plan:submit"), f.eng, "ENG", 200).get("status").asText())
            .isEqualTo("SUBMITTED")
        // 4-eyes: 작성자 · 조종자 본인은 PM 역할이어도 승인 불가, ENG 는 승인 권한 없음, 범위 밖 PM 403
        assertThat(call(post("/api/v1/eqp/flight-plans/$plan:approve"), f.eng, "PM", 403).get("code").asText())
            .isEqualTo("EQP-403-006")
        call(post("/api/v1/eqp/flight-plans/$plan:approve"), f.approver, "ENG", 403)
        call(post("/api/v1/eqp/flight-plans/$plan:approve"), flow.employee("DRN-OUT"), "PM", 403)
        val approved = call(post("/api/v1/eqp/flight-plans/$plan:approve"), f.approver, "PM", 200)
        assertThat(approved.get("status").asText()).isEqualTo("APPROVED")
        assertThat(approved.get("decidedBy").asText()).isEqualTo(f.approver.toString())

        // 조종자 아닌 사람의 비행 기록 403(EQP-03), 남의 로그 첨부 422
        val start = today().plusDays(1).atTime(10, 2).atZone(seoul).toInstant()
        val rec = """{"startedAt":"$start","endedAt":"${start.plusSeconds(1500)}","track":$track%s}"""
        call(json(post("/api/v1/eqp/flight-plans/$plan/flight-record"), rec.format("")), f.pm, "PM", 403)
        call(json(post("/api/v1/eqp/flight-plans/$plan/flight-record"), rec.format(",\"rawLogAttachmentId\":\"${UUID.randomUUID()}\"")),
            f.eng, "ENG", 422)
        // 로그 파일 서버 경유 적재(core 첨부 — 해시 재계산 · 형식 확인): 해시 틀림 422 · 맞으면 첨부 id
        val log = "%PDF-1.4\n% synthetic flight log (planApproveAndRecord)\n".toByteArray()
        call(put("/api/v1/eqp/flight-plans/$plan/log-file").param("fileName", "log.pdf").contentType("application/pdf")
            .header("X-Content-Sha256", "0".repeat(64)).content(log), f.eng, "ENG", 422)
        val logAtt = call(put("/api/v1/eqp/flight-plans/$plan/log-file").param("fileName", "log.pdf").contentType("application/pdf")
            .header("X-Content-Sha256", sha(log)).content(log), f.eng, "ENG", 200).get("attachmentId").asText()
        assertThat(jdbc.queryForObject("SELECT owner_module || '/' || owner_type || '/' || owner_id FROM core.attachment WHERE id = ?::uuid",
            String::class.java, logAtt)).isEqualTo("EQP/FLIGHT_PLAN/$plan")
        val done = call(json(post("/api/v1/eqp/flight-plans/$plan/flight-record"), rec.format(",\"rawLogAttachmentId\":\"$logAtt\"")),
            f.eng, "ENG", 200)
        assertThat(done.get("status").asText()).isEqualTo("COMPLETED")
        assertThat(done.at("/flightLog/rawLogAttachmentId").asText()).isEqualTo(logAtt)
        assertThat(done.at("/flightLog/actualMinutes").decimalValue()).isEqualByComparingTo("25.0")
        assertThat(done.at("/flightLog/outOfArea").asBoolean()).isFalse()
        assertThat(done.get("events").map { it.get("action").asText() })
            .containsExactly("CREATE", "AUTHORITY", "SUBMIT", "APPROVE", "RECORD_FLIGHT")
        call(json(post("/api/v1/eqp/flight-plans/$plan/flight-record"), rec.format("")), f.eng, "ENG", 409)   // 끝난 계획

        // 목록 · 단건 ETag
        val list = call(get("/api/v1/eqp/flight-plans").param("projectId", f.project.toString()), f.pm, "PM", 200)
        assertThat(list.map { it.get("id").asText() }).contains(plan)

        // 이벤트 계약: eqp.flight-plan.completed payload → aip 구독 계약(모르는 필드 = 실패) 왕복, 필드 이름 집합 동일
        val payload = jdbc.queryForObject(
            "SELECT payload::text FROM core.outbox_event WHERE event_type = 'eqp.flight-plan.completed' AND aggregate_id = ?::uuid",
            String::class.java, plan)
        val strict = JsonMapper.builder().findAndAddModules().enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build()
        val c = strict.readValue(payload, AipSubscriptionContracts.EqpFlightPlanCompleted::class.java)
        assertThat(c.planId.toString()).isEqualTo(plan)
        assertThat(c.track).hasSize(3)
        assertThat(FlightPlanEvents.FlightPlanCompleted::class.java.recordComponents.map { it.name })
            .isEqualTo(AipSubscriptionContracts.EqpFlightPlanCompleted::class.java.recordComponents.map { it.name })
    }

    @Test
    @DisplayName("비행계획: 조종자 자격 무효 · 조회 장애는 사전 검사 BLOCK(Fail-closed) → 제출 409, 투입 안 된 기술자 등록 403, 반려 → 다시 제출")
    fun pilotChecksAndReject() {
        val f = fixture()
        val invalid = flow.employee("DRN-BAD")
        flow.member(f.project, invalid, "PART")
        pilots.markInvalid(invalid)
        val p1 = createPlan(f, invalid, false)
        assertThat(check(p1, "PILOT_QUALIFICATION").get("ok").asBoolean()).isFalse()
        assertThat(check(p1, "RESERVATION").get("level").asText()).isEqualTo("WARN")
        authority(f, p1.get("id").asText())
        call(post("/api/v1/eqp/flight-plans/${p1.get("id").asText()}:submit"), f.eng, "ENG", 409)
        val failing = flow.employee("DRN-HRQ")
        pilots.markFailing(failing)
        val p2 = createPlan(f, failing, false)
        assertThat(check(p2, "PILOT_QUALIFICATION").get("detail").asText()).contains("Fail-closed")

        call(json(post("/api/v1/eqp/flight-plans"), """
            {"equipmentId":"${f.drone}","projectId":"${f.project}","siteName":"합성","plannedFrom":"${plannedFrom()}",
             "plannedTo":"${today().plusDays(1).atTime(11, 0).atZone(seoul).toInstant()}","maxAltM":60,"area":$area}"""),
            flow.employee("DRN-OUT-ENG"), "ENG", 403)

        val p3 = createPlan(f, null, true).get("id").asText()
        authority(f, p3)
        call(post("/api/v1/eqp/flight-plans/$p3:submit"), f.eng, "ENG", 200)
        call(json(post("/api/v1/eqp/flight-plans/$p3:reject"), "{\"reason\":\"x\"}"), f.approver, "PM", 422)
        val rejected = call(json(post("/api/v1/eqp/flight-plans/$p3:reject"), "{\"reason\":\"비행 구역 재확인\"}"), f.approver, "PM", 200)
        assertThat(rejected.get("status").asText()).isEqualTo("REJECTED")
        assertThat(rejected.get("allowedActions").map { it.asText() }).contains("SUBMIT", "CANCEL", "ENTER_AUTHORITY")
        assertThat(call(post("/api/v1/eqp/flight-plans/$p3:submit"), f.eng, "ENG", 200).get("status").asText())
            .isEqualTo("SUBMITTED")
        assertThat(call(json(post("/api/v1/eqp/flight-plans/$p3:cancel"), "{}"), f.eng, "ENG", 200).get("status").asText())
            .isEqualTo("CANCELLED")
        call(post("/api/v1/eqp/flight-plans/$p3:submit"), f.eng, "ENG", 409)
    }

    @Test
    @DisplayName("드론 영상: 업로드(해시 재계산 · WORM) → FRAME_EXTRACT(계약 스키마) → 프레임 첨부 · 위치(이벤트 늦게 와도 보간) → 프레임마다 CRACK_DETECT 1개 → 제안 · 메모")
    fun videoFramesToCrackSuggestions() {
        val f = fixture()
        val done = flown(f)
        val plan = done.get("id").asText()
        val startedAt = done.at("/flightLog/startedAt").asText()
        val spec = objectMapper.readTree(Files.readString(contractPath()))
        worker.on(AipWorkerPort.FRAME_EXTRACT) { req ->
            assertThat(validate(spec, "FrameExtractRequest", req)).isEmpty()
            val r = DroneFrameSamples.reply(req)
            assertThat(validate(spec, "FrameExtractResponse", r)).isEmpty()
            r
        }

        // 등록 → 본문 업로드(서버 재해시) → STORED · WORM 보관
        val mp4 = DroneFrameSamples.syntheticMp4(4096)
        val v = call(json(post("/api/v1/aip/drone-videos"), """
            {"projectId":"${f.project}","flightPlanId":"$plan","fileName":"DJI_0001.MP4","mimeType":"video/mp4",
             "sizeBytes":${mp4.size},"sha256":"${sha(mp4)}","recordedAt":"$startedAt"}"""), f.eng, "ENG", 201)
        val video = v.get("id").asText()
        assertThat(v.get("status").asText()).isEqualTo("UPLOADING")
        call(put("/api/v1/aip/drone-videos/$video/content").contentType("video/mp4").content(mp4), f.pm, "PM", 409)   // 등록자만
        val stored = call(put("/api/v1/aip/drone-videos/$video/content").contentType("video/mp4").content(mp4), f.eng, "ENG", 200)
        assertThat(stored.get("status").asText()).isEqualTo("STORED")
        assertThat(stored.get("sizeBytes").asLong()).isEqualTo(mp4.size.toLong())
        val key = jdbc.queryForObject("SELECT object_key FROM aip.drone_video WHERE id = ?::uuid", String::class.java, video)
        assertThat(storage.exists(Buckets.FIELD_ORIGINAL, key!!)).isTrue()
        call(put("/api/v1/aip/drone-videos/$video/content").contentType("video/mp4").content(mp4), f.eng, "ENG", 409)   // 1회만

        // 해시 불일치 · 영상 아닌 본문 → REJECTED(보관 안 함)
        val bad = call(json(post("/api/v1/aip/drone-videos"), """
            {"projectId":"${f.project}","fileName":"x.mp4","mimeType":"video/mp4","sizeBytes":${mp4.size},"sha256":"${"0".repeat(64)}"}"""),
            f.eng, "ENG", 201).get("id").asText()
        assertThat(call(put("/api/v1/aip/drone-videos/$bad/content").content(mp4), f.eng, "ENG", 422).get("reason").asText())
            .isEqualTo("SHA256_MISMATCH")
        val png = ByteArray(64) { 7 }
        val notVideo = call(json(post("/api/v1/aip/drone-videos"), """
            {"projectId":"${f.project}","fileName":"y.mp4","mimeType":"video/mp4","sizeBytes":64,"sha256":"${sha(png)}"}"""),
            f.eng, "ENG", 201).get("id").asText()
        assertThat(call(put("/api/v1/aip/drone-videos/$notVideo/content").content(png), f.eng, "ENG", 422).get("reason").asText())
            .isEqualTo("MEDIA_TYPE_MISMATCH")
        assertThat(call(get("/api/v1/aip/drone-videos/$notVideo"), f.eng, "ENG", 200).get("status").asText()).isEqualTo("REJECTED")
        call(json(post("/api/v1/aip/drone-videos"), """
            {"projectId":"${f.project}","fileName":"z.avi","mimeType":"video/x-msvideo","sizeBytes":10,"sha256":"${sha(png)}"}"""),
            f.eng, "ENG", 422)

        // 프레임 추출(4초 간격 · 최대 3장) — 비행 경로 이벤트는 아직 Relay 전(위치 NONE)
        val ex = call(json(post("/api/v1/aip/drone-videos/$video:extract"), "{\"everyMs\":4000,\"maxFrames\":3}"), f.eng, "ENG", 200)
        val job = ex.get("extractJobId").asText()
        assertThat(processor.runNext()).contains(UUID.fromString(job))
        assertThat(worker.calls(AipWorkerPort.FRAME_EXTRACT)).isEqualTo(1)
        val result = jdbc.queryForObject("SELECT result_ref::text FROM aip.job WHERE id = ?::uuid", String::class.java, job)
        assertThat(result).doesNotContain("imageB64").contains("attachmentId")   // 결과에 이미지 본문 없음
        var frames = call(get("/api/v1/aip/drone-videos/$video/frames"), f.eng, "ENG", 200)
        assertThat(frames.map { it.get("tMs").asLong() }).containsExactly(0L, 4000L, 8000L)
        assertThat(frames.map { it.get("geoSource").asText() }).containsOnly("NONE")
        val att = frames.get(1).get("attachmentId").asText()
        assertThat(jdbc.queryForObject("SELECT owner_module || '/' || owner_type FROM core.attachment WHERE id = ?::uuid",
            String::class.java, att)).isEqualTo("AIP/VIDEO_FRAME")
        // 같은 영상 다시 추출 요청 = 같은 Job(멱등)
        assertThat(call(json(post("/api/v1/aip/drone-videos/$video:extract"), "{}"), f.eng, "ENG", 200).get("extractJobId").asText())
            .isEqualTo(job)

        // Relay: 비행 경로 읽기 모델 → 프레임 위치 보간 / 추출 완료 → 프레임마다 CRACK_DETECT(두 번 돌려도 1개씩)
        flow.drain()
        flow.drain()
        frames = call(get("/api/v1/aip/drone-videos/$video/frames"), f.eng, "ENG", 200)
        assertThat(frames.map { it.get("geoSource").asText() }).containsOnly("TRACK_INTERPOLATED")
        assertThat(frames.get(0).get("lat").decimalValue()).isEqualByComparingTo("37.502000")
        assertThat(frames.get(0).get("altM").decimalValue()).isEqualByComparingTo("30.0")
        assertThat(frames.get(1).get("memo").asText()).startsWith("드론 프레임 #1 · 영상 00:04.0 · 촬영 ")
            .contains("GPS 37.502").contains("(비행 기록 보간)").contains("현장 합성 현장").contains("시설물 합성 교량")
        assertThat(jdbc.queryForObject("SELECT count(*) FROM aip.job WHERE idempotency_key LIKE 'drone-frame:%' AND project_id = ?",
            Long::class.java, f.project)).isEqualTo(3L)
        assertThat(frames.map { it.get("crackJobId").isNull }).containsOnly(false)

        // 균열 검출 3건 실행 → 프레임 사진별 제안(AI 균열 검토 화면이 쓰는 기존 API) · 원본 JPEG 보기
        repeat(3) { assertThat(processor.runNext()).isPresent() }
        val sugg = call(get("/api/v1/aip/photos/$att/suggestions"), f.eng, "ENG", 200)
        assertThat(sugg.size()).isGreaterThanOrEqualTo(1)
        val frame = call(get("/api/v1/aip/drone-frames/$att"), f.eng, "ENG", 200)
        assertThat(frame.get("frameIndex").asInt()).isEqualTo(1)
        assertThat(frame.get("crackStatus").asText()).isEqualTo("SUCCEEDED")
        assertThat(frame.get("memo").asText()).contains("GPS")
        frames = call(get("/api/v1/aip/drone-videos/$video/frames"), f.eng, "ENG", 200)
        assertThat(frames.get(1).get("pendingSuggestions").asInt()).isGreaterThanOrEqualTo(1)
        val img = mvc.perform(`as`(get("/api/v1/aip/photos/$att/image").accept("image/*, application/problem+json"), f.eng, "ENG"))
            .andReturn().response
        assertThat(img.status).isEqualTo(200)
        assertThat(img.contentType).isEqualTo("image/jpeg")

        // 범위 밖 기술자 403 · 목록에서 빠짐
        val outsider = flow.employee("DRN-VID-OUT")
        call(get("/api/v1/aip/drone-videos/$video"), outsider, "ENG", 403)
        call(get("/api/v1/aip/drone-videos/$video/frames"), outsider, "ENG", 403)
        call(get("/api/v1/aip/drone-frames/$att"), outsider, "ENG", 403)
        assertThat(call(get("/api/v1/aip/drone-videos"), outsider, "ENG", 200).map { it.get("id").asText() }).doesNotContain(video)
        assertThat(call(get("/api/v1/aip/drone-videos").param("flightPlanId", plan), f.pm, "PM", 200).map { it.get("id").asText() })
            .containsExactly(video)
    }

    @Test
    @DisplayName("드론 영상: 워커 텔레메트리(gps)가 있으면 그 위치(TELEMETRY), 비행계획 없는 영상도 추출 · 균열 Job 연결")
    fun telemetryWins() {
        val f = fixture()
        worker.on(AipWorkerPort.FRAME_EXTRACT) { req -> DroneFrameSamples.reply(req, true) }
        val mp4 = DroneFrameSamples.syntheticMp4(1024)
        val video = call(json(post("/api/v1/aip/drone-videos"), """
            {"projectId":"${f.project}","fileName":"tele.mp4","mimeType":"video/mp4","sizeBytes":${mp4.size},"sha256":"${sha(mp4)}"}"""),
            f.eng, "ENG", 201).get("id").asText()
        call(put("/api/v1/aip/drone-videos/$video/content").content(mp4), f.eng, "ENG", 200)
        val job = call(json(post("/api/v1/aip/drone-videos/$video:extract"), "{\"maxFrames\":2}"), f.eng, "ENG", 200)
            .get("extractJobId").asText()
        assertThat(processor.runNext()).contains(UUID.fromString(job))
        flow.drain()
        val frames = call(get("/api/v1/aip/drone-videos/$video/frames"), f.eng, "ENG", 200)
        assertThat(frames.map { it.get("geoSource").asText() }).containsExactly("TELEMETRY", "TELEMETRY")
        assertThat(frames.get(1).get("lat").decimalValue()).isEqualByComparingTo("37.500100")
        assertThat(frames.get(1).get("memo").asText()).contains("(영상 텔레메트리)").doesNotContain("촬영")
        assertThat(frames.map { it.get("crackJobId").isNull }).containsOnly(false)
    }

    private fun contractPath(): Path {
        val root = System.getProperty("atom.repo.root", Path.of("").toAbsolutePath().parent.parent.toString())
        return Path.of(root, "modules", "aip", "contract", "frame-extract.openapi.json")
    }

    private fun validate(spec: JsonNode, schema: String, body: JsonNode): Set<ValidationMessage> {
        val root = objectMapper.createObjectNode()
        root.put("\$schema", "https://json-schema.org/draft/2020-12/schema")
        root.set<JsonNode>("components", spec.path("components"))
        root.put("\$ref", "#/components/schemas/$schema")
        return JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012).getSchema(root).validate(body)
    }
}
