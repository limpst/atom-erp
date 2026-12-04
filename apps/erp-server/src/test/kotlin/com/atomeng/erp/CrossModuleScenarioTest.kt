package com.atomeng.erp

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.events.OutboxRelay
import com.atomeng.common.evidence.HashChain
import com.atomeng.erp.aip.application.AsyncJobProcessor
import com.atomeng.erp.aip.application.port.AipWorkerPort
import com.atomeng.erp.fld.domain.Hlc
import com.atomeng.erp.qar.application.port.AtomAiCorePort
import com.atomeng.erp.qar.domain.ai.CitationGuard
import com.atomeng.erp.rpt.domain.hwpx.HwpxPackage
import com.atomeng.erp.rpt.domain.hwpx.HwpxValidator
import com.atomeng.erp.support.DroneFrameSamples
import com.atomeng.erp.support.IntegrationTestBase
import com.atomeng.erp.support.RptFlow
import com.atomeng.erp.support.TestBeans.FakeAipWorker
import com.atomeng.erp.support.TestBeans.FakeAssignmentFeasibility
import com.atomeng.erp.support.TestBeans.FakeAtomAiCore
import com.fasterxml.jackson.databind.JsonNode
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.math.RoundingMode
import java.nio.charset.StandardCharsets
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.IsoFields
import java.util.Arrays
import java.util.Base64
import java.util.HexFormat
import java.util.LinkedHashMap
import java.util.Random
import java.util.UUID
import javax.imageio.ImageIO
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.mock.web.MockMultipartFile
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put

/**
 * 교차 모듈 시나리오 시험(묶음 U, 2026-12-03) — [GoldenPathScenarioTest] 다음에 붙은 기능(제안 기술자 · 도면 핀 · AI 균열 제안 ·
 * 결함 계보 · 보고서 언어 · QAR AI 검토 · 외화 · 환산손익 · 청구 · 드론)이 모듈을 건너 이어지는지 본다.
 * 공개 HTTP API + 실제 Outbox Relay 로만 진행하고, 단계마다 ① 다음 모듈에 도착한 결과(이벤트 · 읽기 모델) ② 권한(403 · 404 · 409)을 단언한다.
 *
 * <ol>
 *   <li>SAL 영업기회 → 제안 기술자(HRQ 직원) → 견적 → 계약 결재 · 서명(SAL → HRQ 투입 가능 판정 port) ⇒ 프로젝트 + CST 예산 초안</li>
 *   <li>프로젝트 인력 배정(책임 · 참여) · HRQ 타임시트 승인 ⇒ CST 인건비 원장</li>
 *   <li>FAC 시설물 · 위치 노드 · 도면 시트(PNG) ⇒ fac.drawing.version-published</li>
 *   <li>FLD 지난 회차(365일 전) 균열 → 이번 회차 도면 구역 · 도면 핀 결함 · 사진 tus 업로드(청크 3개) ⇒ fld.photo.verified</li>
 *   <li>FLD → AIP 동기 Job(CRACK_MEASURE, 워커 대역) AI 균열 제안 → 수락 op ⇒ fld.ai-suggestion.decided</li>
 *   <li>결함 계보: 지난 회차 균열과 연결 → 진행 속도 0.100 mm/년 → 구역 잠금 ⇒ fld.survey.completed</li>
 *   <li>RPT 스냅샷(fld::api) → en 미리보기 · 리비전 언어 en ↔ ko(다시 compose) → 등급 결정(HRQ 자격 403 → 200) → HWPX → 검토 요청</li>
 *   <li>QAR AI 검토(대역 AtomAiCore) → 지적 기각 ⇒ qar.ai-finding.decided → QA 통과 → 승인(SoD) ⇒ RPT 발행 ⇒ FAC 등급</li>
 *   <li>CST 계약 통화 SGD · 외화 원가 · 환산손익(FX_REVAL) · 청구 → 입금 → 배분 확정 ⇒ cst.invoice.settled</li>
 *   <li>PTL 고객 열람 · 알림(견적 · 납품 · 등급), 다른 고객 404</li>
 *   <li>드론 1판: EQP 비행계획 → 승인(4-eyes) → 비행 기록 ⇒ eqp.flight-plan.completed → AIP 영상 → 프레임 3장 · 위치 보간 → 균열 Job</li>
 *   <li>최종: outbox 전량 전달 · DLQ 0 · 이벤트를 낸 모듈 수 · 감사 해시 체인</li>
 * </ol>
 * 모든 데이터는 합성값. 외화 환율은 다른 시험과 겹치지 않게 SGD · 2033년 날짜만 쓴다(환율 표는 시험 JVM 안에서 공유).
 */
class CrossModuleScenarioTest : IntegrationTestBase() {

    @Autowired
    lateinit var relay: OutboxRelay

    @Autowired
    lateinit var auditLog: AuditLog

    @Autowired
    lateinit var feasibility: FakeAssignmentFeasibility

    @Autowired
    lateinit var worker: FakeAipWorker

    @Autowired
    lateinit var aiCore: FakeAtomAiCore

    @Autowired
    lateinit var processor: AsyncJobProcessor

    lateinit var flow: RptFlow

    // 사람(합성)
    lateinit var admin: UUID
    lateinit var exec: UUID
    lateinit var fin: UUID
    lateinit var customer: UUID
    lateinit var sales: UUID
    lateinit var pm: UUID
    lateinit var eng: UUID
    lateinit var qa: UUID
    lateinit var approver: UUID
    lateinit var outsider: UUID

    @BeforeEach
    fun setUp() {
        clock.reset()
        feasibility.reset()
        worker.reset()
        aiCore.reset()
        flow = RptFlow(mvc, jdbc, objectMapper, relay)
        // 다른 시험이 남긴 이벤트 · 대기 Job 과 섞이지 않게(GoldenPathScenarioTest · DronePipelineIntegrationTest 와 같은 정리)
        jdbc.execute("TRUNCATE core.outbox_event, core.outbox_dead")
        jdbc.update("UPDATE aip.job SET status = 'CANCELLED' WHERE status IN ('QUEUED','RUNNING','FAILED','PREEMPTED')")
        admin = actor()
        exec = actor()
        fin = actor()
        customer = actor()
    }

    @AfterEach
    fun tearDown() {
        feasibility.reset()
        worker.reset()
        aiCore.reset()
        clock.reset()
    }

    @Test
    @DisplayName("교차 모듈: SAL 제안 기술자 · 계약 → HRQ 배정 · 원가 → FAC 도면 → FLD 핀 · tus · AI 제안 · 계보 → RPT 언어 → QAR AI 검토 · 승인 → CST 외화 · 환산손익 · 청구 → PTL, 드론 EQP → AIP 프레임")
    fun crossModuleScenario() {
        val today = today()

        // ------------------------------------------------------------ 0. HRQ 직원(직원 대장)
        sales = hrqEmployee("영업", "OTHER", null)
        pm = hrqEmployee("책임기술자", "ARCH", "SENIOR")
        eng = hrqEmployee("참여기술자", "ARCH", "INTER")
        qa = hrqEmployee("품질검토자", "ARCH", "SENIOR")
        approver = hrqEmployee("최종승인자", "ARCH", "SENIOR")
        outsider = hrqEmployee("범위밖기술자", "ARCH", "INTER")
        call(postJson("/api/v1/qar/reviewer-profiles", json(map("employeeId", qa, "qualifications",
            listOf("(합성) 건축구조 검토 자격")))), admin, "ADMIN", 201)

        // ------------------------------------------------------------ 1. SAL 기회 · 제안 기술자 · 견적 · 계약
        val clientName = "합성발주처-cross-" + UUID.randomUUID().toString().take(8)
        val client = createClient(sales, clientName)
        val opp = call(postJson("/api/v1/sal/opportunities", json(map("source", "INQUIRY", "clientId", client,
            "serviceType", "PRECISE_DIAG", "title", "합성 교차 모듈 정밀점검 문의", "ownerId", sales))), sales, "SALES", 201)
        val oppId = id(opp)
        var v = opp.get("version").asLong()
        for (stage in listOf("QUALIFYING", "PROPOSING")) {
            v = call(ifMatch(postJson("/api/v1/sal/opportunities/$oppId:move", json(map("toStage", stage))), v),
                sales, "SALES", 200).get("version").asLong()
        }
        // 제안 기술자: HRQ 직원만 지명(SAL → hrq::api) · ENG 는 쓰기 권한 없음
        val planUrl = "/api/v1/sal/opportunities/$oppId/planned-engineers"
        val plan = map("engineers", listOf(
            map("employeeId", pm, "role", "RESPONSIBLE", "grade", "ADVANCED", "ratio", BigDecimal("0.50"), "note", "합성"),
            map("employeeId", eng, "role", "PARTICIPANT", "grade", "INTERMEDIATE", "ratio", BigDecimal("1.00"), "note", "합성"),
        ))
        call(ifMatch(put(planUrl).contentType(MediaType.APPLICATION_JSON).content(json(plan)), 0), eng, "ENG", 403)
        val planned = call(ifMatch(put(planUrl).contentType(MediaType.APPLICATION_JSON).content(json(plan)), 0), sales, "SALES", 200)
        assertThat(planned.get("version").asLong()).isEqualTo(1)
        assertThat(planned.get("engineers").map { it.get("employeeId").asText() }).containsExactly(pm.toString(), eng.toString())

        val est = call(postJson("/api/v1/sal/opportunities/$oppId/estimates", json(feeRequest(today))), sales, "SALES", 201)
        val estId = id(est)
        for (action in listOf("issue", "send", "accept")) {
            call(postJson("/api/v1/sal/estimates/$estId:$action", "{}"), sales, "SALES", 200)
        }
        val offer = est.get("offerAmount").decimalValue()
        val contract = call(postJson("/api/v1/sal/contracts", json(map("opportunityId", oppId, "estimateId", estId,
            "title", "합성 교차 모듈 정밀안전점검 용역", "contractMethod", "PRIVATE_SECTOR", "amount", offer,
            "signDate", today.toString(), "startDate", today.toString(), "endDate", today.plusDays(120).toString()))),
            sales, "SALES", 201)
        val contractId = id(contract)
        val pending = call(ifMatch(postJson("/api/v1/sal/contracts/$contractId:approve",
            json(map("signers", listOf("합성 발주처 대표")))), contract.get("version").asLong()), exec, "EXEC", 200)
        assertThat(outboxCount("sal.contract.ready-to-sign", contractId)).isEqualTo(1)
        val signed = call(ifMatch(postJson("/api/v1/sal/contracts/$contractId:sign", json(map("signedOn", today.toString()))),
            pending.get("version").asLong()), sales, "SALES", 200)
        assertThat(signed.get("status").asText()).isEqualTo("APPROVED")
        val project = UUID.fromString(signed.get("projectId").asText())
        // 서명 때 HRQ 투입 가능 판정 port 에 제안 기술자 2명 · 견적이 넘어갔다
        val feasibilityReq = feasibility.requests().last { it.contractId == contractId }
        assertThat(feasibilityReq.plannedEngineers.map { it.employeeId }).containsExactly(pm, eng)
        assertThat(feasibilityReq.estimateId).isEqualTo(estId)
        assertThat(outboxCount("sal.contract.signed", contractId)).isEqualTo(1)
        assertThat(call(get(planUrl), sales, "SALES", 200).get("locked").asBoolean()).isTrue()   // CONTRACTED 뒤 잠금
        drain()
        // SAL → CST: 실행예산 초안(계약금액 = 견적 제시액)
        val draft = call(get("/api/v1/cst/projects/$project/budget-revisions"), exec, "EXEC", 200).get(0)
        assertThat(draft.get("status").asText()).isEqualTo("DRAFT")
        assertThat(draft.get("contractAmountKrw").decimalValue()).isEqualByComparingTo(offer)

        // ------------------------------------------------------------ 2. 인력 배정(core 투입) · HRQ 타임시트 ⇒ CST 인건비
        val member = { employee: UUID, role: String, actorId: UUID, actorRole: String, expect: Int ->
            call(postJson("/api/v1/core/projects/$project/members", json(map("employeeId", employee, "roleInProject", role,
                "fromDate", today.minusDays(30).toString(), "toDate", today.plusDays(150).toString()))), actorId, actorRole, expect)
        }
        member(pm, "RESP", exec, "EXEC", 201)
        member(eng, "PART", outsider, "PM", 403)   // 투입되지 않은 PM 은 배정 불가
        member(eng, "PART", pm, "PM", 201)
        member(approver, "PART", exec, "EXEC", 201)
        assertThat(call(get("/api/v1/core/projects/$project/members"), pm, "PM", 200)).hasSize(3)
        ensureStdRates()
        val workMon = today.minusWeeks(1).with(DayOfWeek.MONDAY)
        val interDaily = stdRates(workMon)["INTER"]!!
        val isoWeek = "%d-W%02d".format(workMon.get(IsoFields.WEEK_BASED_YEAR), workMon.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR))
        val week = call(put("/api/v1/hrq/timesheets/$eng/weeks/$isoWeek").contentType(MediaType.APPLICATION_JSON).content(
            json(map("submit", true, "entries", listOf(
                map("projectId", project, "workDate", workMon.toString(), "workType", "FIELD", "hours", 8))))), eng, "ENG", 200)
        call(postJson("/api/v1/hrq/timesheets/approvals", json(map("entryIds", listOf(week.get(0).get("id").asText())))),
            outsider, "PM", 403)   // 범위 밖 PM 은 승인 불가
        call(postJson("/api/v1/hrq/timesheets/approvals", json(map("entryIds", listOf(week.get(0).get("id").asText())))),
            pm, "PM", 200)
        drain()
        val expectedLabor = labor(interDaily, 8)
        val laborRow = ledgerRows(project, "TIMESHEET").single()
        assertThat(laborRow.get("amountKrw").decimalValue()).isEqualByComparingTo(expectedLabor)

        // ------------------------------------------------------------ 3. FAC 시설물 · 위치 노드 · 도면 시트
        val building = flow.facBuilding(pm, "합성 교차 모듈 사옥", project)
        call(postJson("/api/v1/fac/buildings/$building/nodes:generate",
            "{\"floorFrom\":1,\"floorTo\":1,\"xGrid\":[\"X1\",\"X2\"],\"yGrid\":[\"Y1\",\"Y2\"],\"memberTypes\":[\"COL\"]}"),
            pm, "PM", 201)
        val tree = call(get("/api/v1/fac/buildings/$building/nodes"), pm, "PM", 200)
        val floor1 = nodeId(tree, "1F")
        val col1 = nodeId(tree, "1F-C-X1Y1")
        val png = png(800, 566, 7)
        val sheetRes = mvc.perform(`as`(multipart("/api/v1/fac/buildings/$building/drawings")
            .file(MockMultipartFile("file", "1F.png", "image/png", png)).param("title", "1층 평면도(합성)")
            .param("drawingKind", "PLAN"), pm, "PM")).andReturn()
        assertThat(sheetRes.response.status).isEqualTo(201)
        val sheet = UUID.fromString(json(sheetRes).get("sheetId").asText())
        assertThat(outboxCount("fac.drawing.version-published", sheet)).isEqualTo(1)

        // ------------------------------------------------------------ 4. FLD 지난 회차 · 이번 회차 도면 핀 · 사진 tus
        val round1 = id(call(postJson("/api/v1/fld/rounds", json(map("projectId", project, "buildingId", building,
            "roundNo", 1, "surveyType", "PRECISE_INSPECTION", "startedOn", today.minusDays(365).toString()))), pm, "PM", 201))
        val zone1 = id(call(postJson("/api/v1/fld/rounds/$round1/zones", json(map("zoneName", "1F-지난회차",
            "floorNodeId", floor1, "assigneeId", eng))), pm, "PM", 201))
        val prevDefect = UUID.randomUUID()
        val device = UUID.randomUUID()
        push(device, round1,
            op(prevDefect, "DefectCreated", 0, created(zone1, col1, null)),
            op(prevDefect, "DefectMeasured", 1, measured("width_mm", "0.20", today.minusDays(365))),
            op(prevDefect, "DefectMeasured", 2, measured("length_m", "1.10", today.minusDays(365))))

        val round2 = id(call(postJson("/api/v1/fld/rounds", json(map("projectId", project, "buildingId", building,
            "roundNo", 2, "surveyType", "PRECISE_INSPECTION", "startedOn", today.toString()))), pm, "PM", 201))
        val zone = call(postJson("/api/v1/fld/rounds/$round2/zones", json(map("zoneName", "1F-도면",
            "floorNodeId", floor1, "sheetId", sheet, "assigneeId", eng))), pm, "PM", 201)
        val zone2 = id(zone)
        // FAC 도면 → FLD 구역: 시트 크기 · 그림 경로가 구역에 붙는다(fac::api)
        assertThat(zone.at("/sheet/widthPx").asInt()).isEqualTo(800)
        assertThat(zone.at("/sheet/imagePath").asText()).isEqualTo("/api/v1/fac/drawings/$sheet/image")
        val defect = UUID.randomUUID()
        val pin = push(device, round2,
            op(defect, "DefectCreated", 10, created(zone2, col1, sheet)),
            op(defect, "DefectMeasured", 11, measured("width_mm", "0.30", today)),
            op(defect, "DefectMeasured", 12, measured("length_m", "1.30", today)))
        assertThat(pin.findValuesAsText("status")).containsOnly("ACCEPTED")
        val pinned = call(get("/api/v1/fld/defects/$defect"), eng, "ENG", 200)
        assertThat(pinned.toString()).contains("0.42").contains("0.31")   // 도면 핀 좌표(정규화)

        val photo = jpeg(42)
        val photoSha = sha(photo)
        val photoId = UUID.randomUUID()
        push(device, round2, op(defect, "PhotoAttached", 13,
            "{\"photoId\":\"%s\",\"sha256\":\"%s\",\"kind\":\"NEAR\",\"sizeBytes\":%d}".format(photoId, photoSha, photo.size)))
        val upload = call(postJson("/api/v1/fld/uploads", json(map("photoId", photoId, "roundId", round2, "defectId", defect,
            "deviceId", device, "sha256", photoSha, "sizeBytes", photo.size, "kind", "NEAR",
            "takenAt", clock.instant().toString()))), eng, "ENG", 201)
        val uploadId = UUID.fromString(upload.get("uploadId").asText())
        val chunk = (photo.size + 2) / 3
        var last: JsonNode = objectMapper.createObjectNode()
        var off = 0
        while (off < photo.size) {
            val part = Arrays.copyOfRange(photo, off, minOf(photo.size, off + chunk))
            last = call(patch("/api/v1/fld/uploads/$uploadId").contentType("application/offset+octet-stream")
                .header("Upload-Offset", off)
                .header("Upload-Checksum", "sha256 " + Base64.getEncoder().encodeToString(HexFormat.of().parseHex(sha(part))))
                .content(part), eng, "ENG", 200)
            off += chunk
        }
        assertThat(last.get("status").asText()).isEqualTo("COMPLETED")
        assertThat(last.get("photoState").asText()).isEqualTo("VERIFIED")
        assertThat(outboxCount("fld.photo.verified", photoId)).isEqualTo(1)

        // ------------------------------------------------------------ 5. FLD → AIP AI 균열 제안(워커 대역 CRACK_MEASURE 0.3mm)
        call(post("/api/v1/fld/photos/$photoId/ai:analyze"), outsider, "ENG", 403)
        val ai = call(post("/api/v1/fld/photos/$photoId/ai:analyze"), eng, "ENG", 200)
        assertThat(ai.get("status").asText()).isEqualTo("SUGGESTED")
        assertThat(ai.get("discrepancyRatio").isNull).isTrue()   // 사람 0.30 = AI 0.3 → 불일치 아님
        val suggestion = UUID.fromString(ai.get("suggestionId").asText())
        assertThat(jdbc.queryForObject("SELECT count(*) FROM aip.job WHERE project_id = ? AND requester_module = 'FLD'",
            Int::class.java, project)).isEqualTo(1)   // aip::api 동기 Job 1건(프로젝트 범위)
        assertThat(worker.calls(AipWorkerPort.CRACK_MEASURE)).isEqualTo(1)
        val decided = push(device, round2, op(defect, "AiSuggestionDecided", 14,
            "{\"suggestionId\":\"$suggestion\",\"decision\":\"ACCEPTED\"}"))
        assertThat(decided.at("/results/0/defectStatus").asText()).isEqualTo("RECORDED")
        assertThat(outboxCount("fld.ai-suggestion.decided", suggestion)).isEqualTo(1)

        // ------------------------------------------------------------ 6. 결함 계보(지난 회차 균열과 연결) · 구역 잠금
        val cand = call(get("/api/v1/fld/defects/$defect/lineage/candidates"), eng, "ENG", 200)
        assertThat(cand.at("/candidates/0/defectId").asText()).isEqualTo(prevDefect.toString())
        assertThat(cand.at("/candidates/0/suggestedSuccession").asText()).isEqualTo("PROGRESSED")
        call(postJson("/api/v1/fld/defects/$defect/lineage", "{\"prevDefectId\":\"$prevDefect\",\"succession\":\"PROGRESSED\"}"),
            outsider, "ENG", 403)
        call(postJson("/api/v1/fld/defects/$defect/lineage", "{\"prevDefectId\":\"$prevDefect\",\"succession\":\"PROGRESSED\"}"),
            eng, "ENG", 200)
        val lineage = call(get("/api/v1/fld/defects/$defect/lineage"), pm, "PM", 200)
        assertThat(lineage.get("points").map { it.get("defectId").asText() }).containsExactly(prevDefect.toString(), defect.toString())
        assertThat(lineage.at("/summary/rates/widthMmPerYear").decimalValue()).isEqualByComparingTo("0.100")   // 0.20 → 0.30 / 365일
        assertThat(call(post("/api/v1/fld/zones/$zone2/lock"), pm, "PM", 200).get("status").asText()).isEqualTo("LOCKED")
        assertThat(outboxCount("fld.survey.completed", round2)).isEqualTo(1)
        drain()

        // ------------------------------------------------------------ 7. RPT 스냅샷 · 언어 en · HWPX · 검토 요청
        val report = call(postJson("/api/v1/rpt/reports", json(map("projectId", project, "facilityId", building,
            "reportType", "RT_PRC", "title", "합성 교차 모듈 정밀안전점검 보고서", "inspectionDate", today.toString()))), pm, "PM", 201)
        val reportId = id(report)
        val rev = UUID.fromString(report.get("currentRevisionId").asText())
        val frozen = call(postJson("/api/v1/rpt/reports/$reportId/snapshots", json(map("facilityName", "합성 교차 모듈 사옥",
            "fldRoundId", round2,
            "buildings", listOf(map("code", "B01", "name", "본관", "buildingId", building, "grossAreaM2", 12000.5)),
            "memberGroups", listOf(map("buildingCode", "B01", "floorCode", "1F", "memberType", "COLUMN", "memberCount", 2))))),
            pm, "PM", 201)
        assertThat(frozen.get("defectCount").asInt()).isEqualTo(1)   // 이번 회차 결함만(fld::api)
        assertThat(frozen.at("/sourceWatermarks/fld").asText()).isEqualTo("fld::api")
        val grade = call(post("/api/v1/rpt/revisions/$rev/compose"), pm, "PM", 200).get("computedGrade").asText()
        // 언어: en 미리보기(저장 안 함) → 리비전 언어 en(다시 compose) → en 리비전 그대로 QAR 로 간다.
        // 2026-12-03 발견(en 리비전 AC-NUM-002 BLOCKING 2건 — 물량표 행 "B01/1F/Column/Crack" ↔ 스냅샷 키 "B01/1F/COLUMN/CRACK")은
        // 2026-12-04 묶음 W 에서 고쳤다: rpt 가 번역 물량표 행마다 코드(data.rowCodes → rpt::api Block.rowCodes)를 싣고 QAR 이 그 코드로 비교한다.
        val preview = call(get("/api/v1/rpt/revisions/$rev/preview").param("language", "en"), pm, "PM", 200)
        assertThat(preview.get("source").asText()).isEqualTo("PREVIEW_COMPOSE")
        assertThat(preview.at("/hwpx/valid").asBoolean()).isTrue()
        assertThat(preview.get("lines").map { it.asText() }).contains("1. Overview")
        val setLanguage = { language: String ->
            call(put("/api/v1/rpt/revisions/$rev/language").header("If-Match", etag("/api/v1/rpt/revisions/$rev", pm, "PM"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"language\":\"$language\"}"), pm, "PM", 200)
        }
        assertThat(setLanguage("en").get("recomposed").asBoolean()).isTrue()
        val sections = call(get("/api/v1/rpt/revisions/$rev/sections"), pm, "PM", 200)
        assertThat(sections.get(0).get("title").asText()).isEqualTo("1. Overview")
        val qtable = sections.first { it.get("sectionKey").asText() == "ch4.quantities" }.get("blocks").get(0).get("data")
        assertThat(qtable.at("/rows/0/2").asText()).isEqualTo("Column")        // 보이는 칸 = en 용어
        assertThat(qtable.at("/rowCodes/0/2").asText()).isEqualTo("COLUMN")    // QAR 비교용 코드
        // 등급 결정은 책임기술자 자격이 HRQ 에 유효해야 한다(RPT → hrq::api, RPT-07): 자격 전 403 → 등록 · 승인 뒤 200
        val decide = { expect: Int ->
            call(put("/api/v1/rpt/revisions/$rev/grade/decision").header("If-Match", etag("/api/v1/rpt/revisions/$rev", pm, "PM"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(map("finalGrade", grade, "reason", "", "evidenceDefectIds", listOf<Any>()))), pm, "PM", expect)
        }
        assertThat(decide(403).get("code").asText()).isEqualTo("RPT-403-002")
        val cred = call(postJson("/api/v1/hrq/employees/$pm/credentials",
            "{\"typeCode\":\"ARCH_ENG\",\"certNo\":\"SYN-CROSS-1\",\"acquiredOn\":\"2015-01-01\"}"), pm, "ENG", 201).get("id").asText()
        call(postJson("/api/v1/hrq/credentials/$cred:approve", "{}"), admin, "ADMIN", 200)
        decide(200)
        call(post("/api/v1/rpt/revisions/$rev/render"), pm, "PM", 200)
        val hwpx = mvc.perform(`as`(get("/api/v1/rpt/revisions/$rev/files/report.hwpx"), pm, "PM")).andReturn()
            .response.contentAsByteArray
        assertThat(HwpxValidator.validate(hwpx).errors).isEmpty()
        assertThat(HwpxPackage.read(hwpx).text(HwpxPackage.CONTENT_HPF)).contains("<opf:language>en</opf:language>")
        call(post("/api/v1/rpt/revisions/$rev/review-request"), pm, "PM", 200)
        assertThat(call(post("/api/v1/rpt/revisions/$rev/publish"), pm, "PM", 409).get("code").asText()).isEqualTo("RPT-409-001")

        // ------------------------------------------------------------ 8. QAR AI 검토 · 승인 ⇒ RPT 발행 ⇒ FAC 등급
        val review = call(postJson("/api/v1/qar/reviews", "{\"revisionId\":\"$rev\"}"), pm, "PM", 201)
        val reviewId = id(review)
        // 묶음 AD(2026-12-04): en 본문 수치 불일치를 일부러 넣으면 AC-NUM-001 BLOCKING — 예전에는 한국어 정규식("결함 N건")만 있어
        // en 보고서는 검사 없이 통과했다. (1) 잠금 개요의 결함 수 글자만 바꿈 → rpt 구조화 값(boundValues)과 다름
        // (2) 종합 의견(사람이 고치는 문장)의 총수 → en 낱말("N defect(s)")로 읽어 스냅샷 결함 수와 비교. DB 를 직접 고친 뒤 되돌린다.
        val blockOf = { key: String ->
            jdbc.queryForMap("SELECT b.id, b.text FROM rpt.block b WHERE b.revision_id = ? AND b.section_key = ? " +
                "ORDER BY b.order_no LIMIT 1", rev, key)
        }
        val overviewBlock = blockOf("ch1.overview")
        val opinionBlock = blockOf("ch7.opinion")
        val overviewText = overviewBlock["text"] as String
        val opinionText = opinionBlock["text"] as String
        assertThat(overviewText).contains("1 defect(s)")
        assertThat(opinionText).startsWith("1 defect(s) were surveyed")
        jdbc.update("UPDATE rpt.block SET text = ? WHERE id = ?", overviewText.replace("1 defect(s)", "3 defect(s)"),
            overviewBlock["id"])
        jdbc.update("UPDATE rpt.block SET text = ? WHERE id = ?", opinionText.replace("1 defect(s)", "2 defect(s)"),
            opinionBlock["id"])
        val tampered = call(post("/api/v1/qar/reviews/$reviewId/autocheck-runs"), pm, "PM", 201)
        val numBlocking = tampered.get("results").filter {
            it.get("ruleId").asText() == "AC-NUM-001" && it.get("severity").asText() == "BLOCKING"
        }
        assertThat(numBlocking.map { it.at("/reportAnchor/blockId").asText() + " " + it.at("/reportAnchor/quote").asText() })
            .`as`(tampered.toString())
            .containsExactlyInAnyOrder("${overviewBlock["id"]} 3", "${opinionBlock["id"]} 2 defect(s)")
        jdbc.update("UPDATE rpt.block SET text = ? WHERE id = ?", overviewText, overviewBlock["id"])
        jdbc.update("UPDATE rpt.block SET text = ? WHERE id = ?", opinionText, opinionBlock["id"])
        val autocheck = call(post("/api/v1/qar/reviews/$reviewId/autocheck-runs"), pm, "PM", 201)
        assertThat(autocheck.get("blocking").asInt()).`as`(autocheck.toString()).isZero()   // en 리비전 그대로 통과(묶음 W)
        val roundQ = UUID.fromString(review.get("round").get("id").asText())
        answerChecklist(roundQ, "SELF", pm, "PM")
        // AI 검토 대역: 종합 의견(ch7) 첫 블록의 실제 문장을 인용하는 지적 1건(CitationGuard 통과)
        aiCore.respond { req ->
            val block = req.sections.first { it.key == "ch7.opinion" }.blocks[0]
            val quote = block.text!!.trim().take(12)
            AtomAiCorePort.Response("gemma-synthetic", listOf(CitationGuard.Draft("MISSING_EVIDENCE", "MINOR",
                "(합성) 종합 의견에 결함 번호가 없음", listOf(CitationGuard.Citation("report", block.id, quote, null, null)))))
        }
        call(post("/api/v1/qar/reviews/$reviewId/submit").header("If-Match", etag("/api/v1/qar/reviews/$reviewId", pm, "PM")),
            pm, "PM", 200)
        call(post("/api/v1/qar/ai-jobs:run"), qa, "QA", 200)
        assertThat(aiCore.calls()).isEqualTo(1)
        call(postJson("/api/v1/qar/rounds/$roundQ/assignments", json(map("stepCode", "QA_REVIEW", "assigneeId", qa))),
            actor(), "QA", 201)
        val board = call(get("/api/v1/qar/rounds/$roundQ/ai-review"), qa, "QA", 200)
        assertThat(board.at("/summary/total").asInt()).isEqualTo(1)
        // V0083(묶음 W): AI 검토 결과 조회 qar:suggestion:read — PM · ENG 는 투입 프로젝트(PROJECT), 범위 밖은 403. 결정은 QA 만
        assertThat(call(get("/api/v1/qar/rounds/$roundQ/ai-review"), pm, "PM", 200).get("canDecide").asBoolean()).isFalse()
        call(get("/api/v1/qar/rounds/$roundQ/ai-review"), outsider, "ENG", 403)
        val finding = board.get("findings").get(0).get("id").asText()
        call(postJson("/api/v1/qar/ai-findings/$finding/decision", "{\"decision\":\"DISMISSED\",\"reason\":\"NOT_IMPORTANT\"}"),
            qa, "QA", 200)
        assertThat(outboxCount("qar.ai-finding.decided", null)).isEqualTo(1)
        answerChecklist(roundQ, "QA", qa, "QA")
        assertThat(call(postJson("/api/v1/qar/rounds/$roundQ/decision", "{\"decision\":\"PASS\"}")
            .header("If-Match", etag("/api/v1/qar/reviews/$reviewId", pm, "PM")), qa, "QA", 200).get("status").asText())
            .isEqualTo("PENDING_APPROVAL")
        assertThat(call(post("/api/v1/qar/reviews/$reviewId/approve")
            .header("If-Match", etag("/api/v1/qar/reviews/$reviewId", pm, "PM")), pm, "PM", 409)
            .get("violations").get(0).get("code").asText()).isEqualTo("QAR_SOD_VIOLATION")   // 작성자 본인 승인 금지
        assertThat(call(post("/api/v1/qar/reviews/$reviewId/approve")
            .header("If-Match", etag("/api/v1/qar/reviews/$reviewId", pm, "PM")), approver, "PM", 200).get("status").asText())
            .isEqualTo("APPROVED")
        drain()
        val published = call(post("/api/v1/rpt/revisions/$rev/publish"), pm, "PM", 200)
        assertThat(published.get("status").asText()).isEqualTo("PUBLISHED")
        assertThat(published.get("language").asText()).isEqualTo("en")
        drain()
        val grades = call(get("/api/v1/fac/buildings/$building/grades"), pm, "PM", 200)   // RPT → FAC(rpt.report.published)
        assertThat(grades).hasSize(1)
        assertThat(grades.get(0).get("grade").asText()).isEqualTo(grade)
        assertThat(outboxCount("fac.grade.recorded", null)).isEqualTo(1)
        call(postJson("/api/v1/rpt/revisions/$rev/delivery-confirmation", "{\"recipientName\":\"합성 고객 담당자\"}"), pm, "PM", 201)
        drain()

        // ------------------------------------------------------------ 9. CST 계약 통화 · 외화 원가 · 환산손익 · 청구
        fx("2033-01-05", "1000.50")
        val budgetUrl = "/api/v1/cst/projects/$project/budget-revisions/" + draft.get("id").asText()
        val sgd = call(ifMatch(put("$budgetUrl/contract-currency").contentType(MediaType.APPLICATION_JSON)
            .content("{\"currency\":\"SGD\",\"amount\":100000.00,\"fxDate\":\"2033-01-05\"}"), draft.get("version").asLong()),
            pm, "PM", 200)
        assertThat(sgd.get("contractAmountKrw").decimalValue()).isEqualByComparingTo("100050000")   // 100,000.00 × 1,000.50
        val submitted = call(ifMatch(postJson("$budgetUrl:submit", "{}"), sgd.get("version").asLong()), admin, "ADMIN", 200)
        val approvedBudget = call(ifMatch(postJson("$budgetUrl:approve", "{}"), submitted.get("version").asLong()), exec, "EXEC", 200)
        val fieldWbs = approvedBudget.get("wbs").first { it.get("code").asText().endsWith("-FIELD") }.get("code").asText()
        val foreign = """{"sourceId":"${UUID.randomUUID()}","wbsCode":"$fieldWbs","costElement":"SUBCONTRACT",
            "postingDate":"2033-01-10","currency":"SGD","origAmount":2000.00,"memo":"합성 현지 외주"}"""
        call(postJson("/api/v1/cst/projects/$project/ledger/foreign-costs", foreign), pm, "PM", 403)
        val cost = call(postJson("/api/v1/cst/projects/$project/ledger/foreign-costs", foreign), fin, "FIN", 201)
        assertThat(cost.get("amountKrw").decimalValue()).isEqualByComparingTo("2001000")   // 2,000.00 × 1,000.50
        fx("2033-01-30", "1010.50")
        val reval = """{"valuationDate":"2033-01-31","projectId":"$project","note":"합성 평가"}"""
        call(postJson("/api/v1/cst/fx-revaluations:run", reval), pm, "PM", 403)
        val revalued = call(postJson("/api/v1/cst/fx-revaluations:run", reval), fin, "FIN", 200)
            .get("results").first { it.get("projectId").asText() == project.toString() }
        assertThat(revalued.get("status").asText()).isEqualTo("POSTED")
        // 100,000.00 × 1,010.50 − 100,050,000 = +1,000,000(이익 = 음수 원가 행)
        assertThat(revalued.at("/revaluation/differenceKrw").decimalValue()).isEqualByComparingTo("1000000")
        val prof = call(get("/api/v1/cst/projects/$project/profitability"), exec, "EXEC", 200)
        assertThat(prof.get("contractAmountKrw").decimalValue()).isEqualByComparingTo("100050000")
        assertThat(prof.get("acKrw").decimalValue()).isEqualByComparingTo(expectedLabor.add(BigDecimal("2001000")))
        assertThat(prof.get("fxRevaluationKrw").decimalValue()).isEqualByComparingTo("1000000")
        assertThat(prof.get("byElement").has("FX_REVAL")).isFalse()   // 환산손익은 AC 밖

        val issue = json(map("projectId", project, "clientId", client, "issueDate", today.toString(),
            "supplyKrw", 10_000_000, "vatKrw", 1_000_000, "memo", "합성 1차 기성"))
        call(postJson("/api/v1/cst/invoices", issue), eng, "ENG", 403)
        val invoice = call(postJson("/api/v1/cst/invoices", issue), fin, "FIN", 201)
        assertThat(invoice.get("status").asText()).isEqualTo("ISSUED")
        val invoiceId = invoice.get("id").asText()
        assertThat(outboxCount("cst.invoice.issued", UUID.fromString(invoiceId))).isEqualTo(1)
        val receipt = call(postJson("/api/v1/cst/receipts", json(map("bankAccount", "SYN-운영", "valueDate", today.toString(),
            "amountKrw", 11_000_000, "payerText", clientName, "statementKey", "syn-cross:" + UUID.randomUUID()))), fin, "FIN", 201)
        val proposal = call(postJson("/api/v1/cst/allocations:propose", json(map("invoiceId", invoiceId,
            "receiptId", receipt.get("id").asText(), "amountKrw", 11_000_000))), fin, "FIN", 201)
        call(postJson("/api/v1/cst/allocation-proposals/" + proposal.get("id").asText() + ":confirm", "{}"), fin, "FIN", 403)
        call(postJson("/api/v1/cst/allocation-proposals/" + proposal.get("id").asText() + ":confirm", "{}"), admin, "ADMIN", 200)
        assertThat(outboxCount("cst.invoice.settled", UUID.fromString(invoiceId))).isEqualTo(1)
        assertThat(call(get("/api/v1/cst/receivables/open-items").param("asOf", today.toString()), fin, "FIN", 200)
            .map { it.get("invoiceId").asText() }).doesNotContain(invoiceId)

        // ------------------------------------------------------------ 10. PTL 고객 열람
        val reports = call(asCustomer(get("/api/v1/ptl/reports"), client), null, null, 200)
        assertThat(reports).hasSize(1)
        val pub = id(reports.get(0))
        assertThat(reports.get(0).get("safetyGrade").asText()).isEqualTo(grade)
        assertThat(call(asCustomer(get("/api/v1/ptl/buildings"), client), null, null, 200).get(0).get("currentGrade").asText())
            .isEqualTo(grade)
        assertThat(call(asCustomer(get("/api/v1/ptl/notifications"), client), null, null, 200).findValuesAsText("kind"))
            .contains("ESTIMATE_ISSUED", "REPORT_DELIVERED", "GRADE_RECORDED")
        val otherClient = createClient(sales, "합성타고객-cross-" + UUID.randomUUID())
        assertThat(call(asCustomer(get("/api/v1/ptl/reports"), otherClient), null, null, 200)).isEmpty()
        assertThat(call(asCustomer(get("/api/v1/ptl/reports/$pub"), otherClient), null, null, 404).get("code").asText())
            .isEqualTo("PTL-404-001")

        // ------------------------------------------------------------ 11. 드론 1판: EQP 비행계획 → AIP 영상 → 프레임
        droneFlight(project)

        // ------------------------------------------------------------ 12. 최종: outbox · DLQ · 모듈 수 · 감사 체인
        drain()
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core.outbox_event WHERE published_at IS NULL", Int::class.java)).isZero()
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core.outbox_dead", Int::class.java)).isZero()
        val modules = jdbc.queryForList("SELECT DISTINCT split_part(event_type, '.', 1) FROM core.outbox_event", String::class.java)
        assertThat(modules).`as`("이벤트를 낸 모듈").contains("sal", "fac", "fld", "rpt", "qar", "cst", "eqp", "aip")
        assertThat(auditLog.verifyChain()).`as`("audit_log 해시 체인 첫 위조 행").isEmpty()
    }

    /** 드론 비행계획(EQP) → 4-eyes 승인 → 비행 기록 ⇒ eqp.flight-plan.completed → AIP 영상 · 프레임 추출 → 위치 보간 → 균열 Job */
    private fun droneFlight(project: UUID) {
        val drone = id(call(postJson("/api/v1/eqp/equipment", json(map("typeCode", "UAV",
            "serialNo", "SYN-CROSS-" + UUID.randomUUID(), "model", "합성 드론", "homeLocation", "합성 장비실"))), admin, "ADMIN", 201))
        call(put("/api/v1/eqp/drones/$drone/profile").contentType(MediaType.APPLICATION_JSON).content(json(map(
            "registrationNo", "SYN-UAV-" + UUID.randomUUID().toString().take(8), "mtowKg", 6.5,
            "insurancePolicyNo", "SYN-INS", "insuranceExpiresOn", today().plusDays(100).toString()))), admin, "ADMIN", 200)
        val res = id(call(postJson("/api/v1/eqp/reservations", json(map("equipmentId", drone, "projectId", project,
            "from", today().plusDays(1).toString(), "to", today().plusDays(2).toString()))), eng, "ENG", 201))
        call(postJson("/api/v1/eqp/reservations/$res:approve", "{}"), pm, "PM", 200)
        val from = today().plusDays(1).atTime(10, 0).atZone(SEOUL).toInstant()
        val plan = id(call(postJson("/api/v1/eqp/flight-plans", json(map("equipmentId", drone, "projectId", project,
            "siteName", "합성 현장", "facilityName", "합성 교차 모듈 사옥", "plannedFrom", from.toString(),
            "plannedTo", from.plusSeconds(40 * 60).toString(), "maxAltM", 60, "reservationId", res,
            "area", listOf(listOf(127.000, 37.500), listOf(127.010, 37.500), listOf(127.010, 37.510), listOf(127.000, 37.510))))),
            eng, "ENG", 201))
        call(postJson("/api/v1/eqp/flight-plans/$plan/authority-approval", json(map("authorityName", "합성 지방항공청",
            "approvalNo", "SYN-DOS-" + UUID.randomUUID().toString().take(6),
            "validFrom", today().atStartOfDay(SEOUL).toInstant().toString(),
            "validTo", today().plusDays(3).atStartOfDay(SEOUL).toInstant().toString()))), eng, "ENG", 200)
        call(post("/api/v1/eqp/flight-plans/$plan:submit"), eng, "ENG", 200)
        assertThat(call(post("/api/v1/eqp/flight-plans/$plan:approve"), eng, "PM", 403).get("code").asText())
            .isEqualTo("EQP-403-006")   // 작성자 · 조종자 본인 승인 금지
        call(post("/api/v1/eqp/flight-plans/$plan:approve"), approver, "PM", 200)
        val log = "%PDF-1.4\n% synthetic cross-module flight log\n".toByteArray()
        val logAtt = call(put("/api/v1/eqp/flight-plans/$plan/log-file").param("fileName", "log.pdf").contentType("application/pdf")
            .header("X-Content-Sha256", sha(log)).content(log), eng, "ENG", 200).get("attachmentId").asText()
        val start = from.plusSeconds(120)
        val done = call(postJson("/api/v1/eqp/flight-plans/$plan/flight-record", json(map("startedAt", start.toString(),
            "endedAt", start.plusSeconds(25 * 60).toString(), "rawLogAttachmentId", logAtt,
            "track", listOf(listOf(127.002, 37.502, 30), listOf(127.005, 37.505, 60), listOf(127.008, 37.508, 45))))),
            eng, "ENG", 200)
        assertThat(done.get("status").asText()).isEqualTo("COMPLETED")
        assertThat(outboxCount("eqp.flight-plan.completed", plan)).isEqualTo(1)

        worker.on(AipWorkerPort.FRAME_EXTRACT) { req -> DroneFrameSamples.reply(req) }
        val mp4 = DroneFrameSamples.syntheticMp4(4096)
        val video = call(postJson("/api/v1/aip/drone-videos", json(map("projectId", project, "flightPlanId", plan,
            "fileName", "DJI_CROSS.MP4", "mimeType", "video/mp4", "sizeBytes", mp4.size, "sha256", sha(mp4),
            "recordedAt", done.at("/flightLog/startedAt").asText()))), eng, "ENG", 201).get("id").asText()
        assertThat(call(put("/api/v1/aip/drone-videos/$video/content").contentType("video/mp4").content(mp4), eng, "ENG", 200)
            .get("status").asText()).isEqualTo("STORED")
        call(get("/api/v1/aip/drone-videos/$video"), outsider, "ENG", 403)   // 범위 밖 기술자
        val job = call(postJson("/api/v1/aip/drone-videos/$video:extract", "{\"everyMs\":4000,\"maxFrames\":3}"), eng, "ENG", 200)
            .get("extractJobId").asText()
        assertThat(processor.runNext()).contains(UUID.fromString(job))
        drain()   // EQP → AIP 비행 경로 읽기 모델 · 추출 완료 → 프레임마다 CRACK_DETECT
        val frames = call(get("/api/v1/aip/drone-videos/$video/frames"), eng, "ENG", 200)
        assertThat(frames.map { it.get("tMs").asLong() }).containsExactly(0L, 4000L, 8000L)
        assertThat(frames.map { it.get("geoSource").asText() }).containsOnly("TRACK_INTERPOLATED")
        assertThat(frames.map { it.get("crackJobId").isNull }).containsOnly(false)
        repeat(3) { assertThat(processor.runNext()).isPresent() }
        val frameAtt = frames.get(1).get("attachmentId").asText()
        val sugg = call(get("/api/v1/aip/photos/$frameAtt/suggestions"), eng, "ENG", 200)
        assertThat(sugg.size()).isGreaterThanOrEqualTo(1)
        call(postJson("/api/v1/aip/suggestions/" + sugg.get(0).get("id").asText() + "/decision", "{\"decision\":\"ACCEPTED\"}"),
            eng, "ENG", 200)
        assertThat(outboxCount("aip.suggestion.decided", UUID.fromString(sugg.get(0).get("id").asText()))).isEqualTo(1)
    }

    // ================================================================== 도우미

    private fun today(): LocalDate = LocalDate.now(clock.withZone(SEOUL))

    private fun json(o: Any): String = objectMapper.writeValueAsString(o)

    private fun asCustomer(b: MockHttpServletRequestBuilder, clientId: UUID): MockHttpServletRequestBuilder =
        b.header("X-Actor-Id", customer.toString()).header("X-Roles", "CUSTOMER").header("X-Client-Org-Id", clientId.toString())

    /** 요청 → 기대 상태 확인 → 본문(JSON). actor 가 null 이면 이미 헤더가 붙은 요청 */
    private fun call(b: MockHttpServletRequestBuilder, actor: UUID?, role: String?, expect: Int): JsonNode {
        val r = mvc.perform(if (actor == null) b else `as`(b, actor, role!!)).andReturn()
        val body = r.response.getContentAsString(StandardCharsets.UTF_8)
        assertThat(r.response.status).`as`("%s %s → %s", r.request.method, r.request.requestURI, body).isEqualTo(expect)
        return if (body.isEmpty()) objectMapper.createObjectNode() else objectMapper.readTree(body)
    }

    private fun etag(url: String, actor: UUID, role: String): String =
        mvc.perform(`as`(get(url), actor, role)).andReturn().response.getHeader("ETag")!!

    /** Relay 를 미전달 이벤트가 없어질 때까지(연쇄 이벤트 포함) */
    private fun drain() {
        repeat(200) {
            val r = relay.pollOnce()
            if (r.published == 0 && r.failed == 0) {
                return
            }
            assertThat(r.failed).`as`("Relay 전달 실패(재시도 대기)").isZero()
        }
    }

    private fun outboxCount(type: String, aggregate: UUID?): Int =
        if (aggregate == null) {
            jdbc.queryForObject("SELECT count(*) FROM core.outbox_event WHERE event_type = ?", Int::class.java, type)!!
        } else {
            jdbc.queryForObject("SELECT count(*) FROM core.outbox_event WHERE event_type = ? AND aggregate_id = ?",
                Int::class.java, type, aggregate)!!
        }

    /** HRQ 수동 등록(직원 대장) — core 직원 행도 함께 생긴다 */
    private fun hrqEmployee(name: String, field: String, grade: String?): UUID {
        val id = UUID.randomUUID()
        val body = map("id", id, "empNo", "X-" + id.toString().take(8), "name", "합성" + name, "field", field,
            "employmentType", "FULLTIME", "registeredField", false, "hiredOn", "2020-01-01")
        if (grade != null) {
            body["initialGrade"] = grade
            body["gradeFrom"] = "2020-01-01"
        }
        call(postJson("/api/v1/hrq/employees", json(body)), admin, "ADMIN", 201)
        return id
    }

    /** CST 표준 노임 단가 — 등급별로 없을 때만 ADMIN 등록 · EXEC 승인(GoldenPathScenarioTest 와 같은 합성 값) */
    private fun ensureStdRates() {
        val rates = call(get("/api/v1/cst/rates?kind=STD_LABOR"), admin, "ADMIN", 200)
        for ((key, value) in STD) {
            if (!rates.findValuesAsText("keyCode").contains(key)) {
                val draft = call(postJson("/api/v1/cst/rates", json(map("rateKind", "STD_LABOR", "keyCode", key, "value", value,
                    "validFrom", "2000-01-01", "sourceRef", "합성 테스트 단가"))), admin, "ADMIN", 201)
                call(postJson("/api/v1/cst/rates/" + draft.get("id").asText() + ":approve", "{}")
                    .header("If-Match", "\"v" + draft.get("version").asLong() + "\""), exec, "EXEC", 200)
            }
        }
    }

    /** 근무일에 유효한 등급별 표준 일 단가(API 조회, 승인된 행만) */
    private fun stdRates(on: LocalDate): Map<String, BigDecimal> {
        val out = LinkedHashMap<String, BigDecimal>()
        for (r in call(get("/api/v1/cst/rates?kind=STD_LABOR"), admin, "ADMIN", 200)) {
            if (r.get("status").asText() != "APPROVED") continue
            val from = LocalDate.parse(r.get("validFrom").asText())
            val to = if (r.get("validTo").isNull) null else LocalDate.parse(r.get("validTo").asText())
            if (!on.isBefore(from) && (to == null || on.isBefore(to))) {
                out[r.get("keyCode").asText()] = r.get("value").decimalValue()
            }
        }
        return out
    }

    private fun ledgerRows(project: UUID, sourceType: String): List<JsonNode> =
        call(get("/api/v1/cst/projects/$project/ledger"), exec, "EXEC", 200).filter { it.get("sourceType").asText() == sourceType }

    /** CST 환율 수동 입력(재무) — SGD 만(다른 시험과 겹치지 않게) */
    private fun fx(date: String, rate: String) {
        call(postJson("/api/v1/cst/fx-rates", """{"currency":"SGD","rateDate":"$date","krwPerUnit":$rate,
            "source":"합성 · 수동 고시표 $date"}"""), fin, "FIN", 201)
    }

    // ------------------------------------------------------------------ FLD 동기화 프로토콜

    /** 결함 생성 op — sheet 가 있으면 도면 핀(Point, 정규화 좌표), 없으면 위치 노드의 선(LineString) */
    private fun created(zone: UUID, node: UUID, sheet: UUID?): String =
        if (sheet == null) {
            """{"zoneId":"$zone","typeCode":"CRK","subtypeCode":"FLEXURE","locationNodeId":"$node",
                "geomNorm":{"type":"LineString","coords":[[0.410,0.300],[0.430,0.310]]}}"""
        } else {
            """{"zoneId":"$zone","typeCode":"CRK","subtypeCode":"FLEXURE","locationNodeId":"$node","sheetVersion":1,
                "geomNorm":{"type":"Point","coords":[0.42,0.31]}}"""
        }

    private fun measured(item: String, value: String, on: LocalDate): String =
        """{"item":"%s","value":%s,"unit":"%s","method":"VISUAL","measuredAt":"%s"}""".format(item, value,
            if (item.endsWith("_mm")) "mm" else "m", on.atTime(10, 0).atZone(SEOUL).toOffsetDateTime())

    private fun op(defect: UUID, type: String, seq: Int, payload: String): String {
        val hlc = Hlc(clock.instant().toEpochMilli() + seq, 0, "cross").pack()
        return "{\"opId\":\"%s\",\"defectId\":\"%s\",\"eventType\":\"%s\",\"hlc\":\"%s\",\"payload\":%s}"
            .format(UUID.randomUUID(), defect, type, hlc, payload)
    }

    private fun push(device: UUID, round: UUID, vararg ops: String): JsonNode {
        val r = call(postJson("/api/v1/fld/sync/push", "{\"deviceId\":\"%s\",\"roundId\":\"%s\",\"clientLastPulledSeq\":0,\"ops\":[%s]}"
            .format(device, round, ops.joinToString(","))), eng, "ENG", 200)
        assertThat(r.findValuesAsText("status")).`as`(r.toString()).containsOnly("ACCEPTED")
        return r
    }

    private fun answerChecklist(roundId: UUID, stage: String, actor: UUID, role: String) {
        val cl = call(get("/api/v1/qar/rounds/$roundId/checklist"), actor, role, 200)
        val missing = cl.get(if (stage == "SELF") "missingSelf" else "missingQa").map { it.asText() }
        for (item in cl.get("items")) {
            if (missing.contains(item.get("itemNo").asText())) {
                call(put("/api/v1/qar/rounds/$roundId/checklist/" + item.get("itemId").asText())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"stage\":\"$stage\",\"answer\":\"PASS\",\"note\":\"합성 확인\"}"), actor, role, 200)
            }
        }
    }

    companion object {
        private val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")

        /** CST 표준 노임 일 단가가 아직 없을 때만 등록(CstIntegrationTest 와 같은 합성 값 ⚠️ 실제 노임단가 아님) */
        private val STD: Map<String, Long> = mapOf("JUNIOR" to 200_000L, "INTER" to 250_000L, "SENIOR" to 300_000L,
            "MASTER" to 380_000L)

        private fun map(vararg kv: Any?): MutableMap<String, Any?> {
            val m = LinkedHashMap<String, Any?>()
            var i = 0
            while (i < kv.size) {
                m[kv[i] as String] = kv[i + 1]
                i += 2
            }
            return m
        }

        private fun id(n: JsonNode): UUID = UUID.fromString(n.get("id").asText())

        private fun ifMatch(b: MockHttpServletRequestBuilder, version: Long): MockHttpServletRequestBuilder =
            b.header("If-Match", "\"v$version\"")

        private fun feeRequest(asOf: LocalDate): Map<String, Any?> = map(
            "asOfDate", asOf.toString(), "serviceType", "PRECISE_DIAG", "discountRate", BigDecimal("0.03"),
            "facility", map("facilityClass", "BUILDING", "grossAreaM2", 12000.5, "structure", "RC",
                "basementFloors", 1, "floors", 5, "completionYear", 2001, "inUse", true),
            "expenses", listOf(map("item", "TRAVEL", "quantity", 4, "unitPrice", 150000)),
        )

        private fun nodeId(nodes: JsonNode, code: String): UUID {
            for (n in nodes) {
                if (code == n.get("code").asText()) {
                    return UUID.fromString(n.get("id").asText())
                }
                if (n.has("children")) {
                    val found = runCatching { nodeId(n.get("children"), code) }.getOrNull()
                    if (found != null) return found
                }
            }
            throw IllegalStateException("위치 노드 없음: $code")
        }

        /** CST 인건비 = 단가 × 시간 ÷ 8, 원 단위 HALF_UP (LaborCost 와 독립 계산) */
        private fun labor(daily: BigDecimal, hours: Int): BigDecimal =
            daily.multiply(BigDecimal.valueOf(hours.toLong())).divide(BigDecimal("8"), 0, RoundingMode.HALF_UP)

        private fun image(w: Int, h: Int, format: String, seed: Int): ByteArray {
            val img = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
            val rnd = Random(seed.toLong())
            for (y in 0 until h step 8) {
                for (x in 0 until w step 8) {
                    val c = Color(rnd.nextInt(256), rnd.nextInt(256), rnd.nextInt(256)).rgb
                    for (dy in 0 until minOf(8, h - y)) for (dx in 0 until minOf(8, w - x)) img.setRGB(x + dx, y + dy, c)
                }
            }
            val out = ByteArrayOutputStream()
            ImageIO.write(img, format, out)
            return out.toByteArray()
        }

        private fun png(w: Int, h: Int, seed: Int): ByteArray = image(w, h, "png", seed)

        private fun jpeg(seed: Int): ByteArray = image(240, 240, "jpg", seed)

        private fun sha(b: ByteArray): String = HashChain.sha256(ByteArrayInputStream(b))
    }
}
