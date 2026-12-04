package com.atomeng.erp

import com.atomeng.common.events.OutboxRelay
import com.atomeng.erp.qar.application.AiReviewService
import com.atomeng.erp.qar.application.port.AtomAiCorePort
import com.atomeng.erp.qar.domain.ai.CitationGuard
import com.atomeng.erp.support.IntegrationTestBase
import com.atomeng.erp.support.RptFlow
import com.atomeng.erp.support.TestBeans.FakeAtomAiCore
import com.atomeng.erp.support.TestBeans.FakeQarEvidence
import com.fasterxml.jackson.databind.JsonNode
import java.time.LocalDate
import java.time.ZoneId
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
 * 보고서 AI 검토 화면 API (V0063, Notion 설계 차별화 F) — 한 화면 조회(인용 강조 · data 인용 실제값 · 가드 거부 건수 · 작업 이력),
 * 조치 메모(append-only), 다시 검토 요청(QA 검토 중, 워크플로우 상태 유지). RPT 는 실제 흐름, AI 는 대역(FakeAtomAiCore), 합성 데이터.
 */
class QarAiReviewBoardIntegrationTest : IntegrationTestBase() {

    @Autowired
    lateinit var relay: OutboxRelay

    @Autowired
    lateinit var aiService: AiReviewService

    @Autowired
    lateinit var aiCore: FakeAtomAiCore

    @Autowired
    lateinit var qarEvidence: FakeQarEvidence

    lateinit var flow: RptFlow
    lateinit var pm: UUID
    lateinit var qa1: UUID
    lateinit var qa2: UUID

    @BeforeEach
    fun setUp() {
        flow = RptFlow(mvc, jdbc, objectMapper, relay)
        aiCore.reset()
        qarEvidence.clear()
        clock.reset()
        pm = flow.employee("QARB-PM")
        qa1 = flow.employee("QARB-QA")
        qa2 = flow.employee("QARB-QA")
        jdbc.update("UPDATE qar.reviewer_profile SET active = false")
        jdbc.update("INSERT INTO qar.reviewer_profile(employee_id) VALUES (?), (?)", qa1, qa2)
    }

    private fun call(b: MockHttpServletRequestBuilder, actor: UUID, role: String, expect: Int): JsonNode =
        flow.call(b, actor, role, expect)

    private fun json(b: MockHttpServletRequestBuilder, body: String): MockHttpServletRequestBuilder =
        b.contentType(MediaType.APPLICATION_JSON).content(body)

    private fun etag(id: UUID): String? =
        mvc.perform(`as`(get("/api/v1/qar/reviews/$id"), pm, "PM")).andReturn().response.getHeader("ETag")

    /** RPT 보고서(동결 · compose · 확정 · 렌더 · 검토 요청) → QAR 검토 → 자동검사 · 자체 체크리스트 → 제출 → AI → QA_REVIEWING */
    private fun toQaReviewing(): JsonNode {
        val project = flow.project(pm)
        val building = flow.facBuilding(pm, "합성 QAR 화면 동", project)
        val report = flow.createReport(pm, project, building, "RT_PRC",
            LocalDate.now(clock.withZone(ZoneId.of("Asia/Seoul"))).minusDays(3))
        val reportId = UUID.fromString(report.get("id").asText())
        val rev = UUID.fromString(report.get("currentRevisionId").asText())
        flow.freeze(pm, reportId, RptFlow.snapshotBody(building, "C", null))
        val g = flow.compose(pm, rev)
        flow.decide(pm, rev, g.get("computedGrade").asText(), null, null, 200)
        flow.render(pm, rev)
        flow.reviewRequest(pm, rev)
        val created = call(json(post("/api/v1/qar/reviews"), "{\"revisionId\":\"$rev\"}"), pm, "PM", 201)
        val id = UUID.fromString(created.get("id").asText())
        val roundId = created.get("round").get("id").asText()
        call(post("/api/v1/qar/reviews/$id/autocheck-runs"), pm, "PM", 201)
        val cl = call(get("/api/v1/qar/rounds/$roundId/checklist"), pm, "PM", 200)
        val missing = cl.get("missingSelf").map { it.asText() }
        for (item in cl.get("items")) {
            if (missing.contains(item.get("itemNo").asText())) {
                call(json(put("/api/v1/qar/rounds/$roundId/checklist/" + item.get("itemId").asText()),
                    "{\"stage\":\"SELF\",\"answer\":\"PASS\",\"note\":\"합성 확인\"}"), pm, "PM", 200)
            }
        }
        aiCore.respond { req ->
            val b = opinionBlock(req)
            AtomAiCorePort.Response("gemma-synthetic", listOf(
                CitationGuard.Draft("NUM_MISMATCH", "MAJOR", "본문 총수와 1F 기둥 물량을 함께 확인 필요", listOf(
                    CitationGuard.Citation("report", b.id, "결함 4건을 조사", null, null),
                    CitationGuard.Citation("data", null, null, "quantityTable[0].count", 2))),
                CitationGuard.Draft("NUM_MISMATCH", "MAJOR", "환각 인용", listOf(
                    CitationGuard.Citation("report", b.id, "결함 9건", null, null),
                    CitationGuard.Citation("data", null, null, "quantityTable[0].count", 2))),
            ))
        }
        call(post("/api/v1/qar/reviews/$id/submit").header("If-Match", etag(id)), pm, "PM", 200)
        assertThat(aiService.runPending(10).done).isEqualTo(1)
        val r = call(get("/api/v1/qar/reviews/$id"), pm, "PM", 200)
        assertThat(r.get("status").asText()).isEqualTo("QA_REVIEWING")
        return r
    }

    private fun assignee(review: JsonNode): UUID =
        UUID.fromString(review.get("round").get("assignments")
            .first { it.get("step").asText() == "QA_REVIEW" && it.get("completedAt").isNull }.get("assigneeId").asText())

    @Test
    @DisplayName("AI 검토 화면: 보이는 지적 + 인용 위치(블록 원문 · 시작/끝) + data 인용 실제값 + 가드 거부 건수 · 권한(QA 만)")
    fun boardShowsFindingsWithCitationHighlight() {
        val review = toQaReviewing()
        val roundId = review.get("round").get("id").asText()
        val qa = assignee(review)
        val other = if (qa == qa1) qa2 else qa1

        val b = call(get("/api/v1/qar/rounds/$roundId/ai-review"), qa, "QA", 200)
        assertThat(b.get("reviewStatus").asText()).isEqualTo("QA_REVIEWING")
        assertThat(b.get("currentRound").asBoolean()).isTrue()
        assertThat(b.get("canDecide").asBoolean()).isTrue()
        assertThat(b.get("canRerun").asBoolean()).isTrue()
        assertThat(b.get("activeJob").asBoolean()).isFalse()
        assertThat(b.get("summary").get("total").asInt()).isEqualTo(1)
        assertThat(b.get("summary").get("open").asInt()).isEqualTo(1)
        assertThat(b.get("summary").get("bySeverity").get("MAJOR").asInt()).isEqualTo(1)
        assertThat(b.get("summary").get("hiddenByGuard").get("QUOTE_NOT_FOUND").asInt()).isEqualTo(1)
        assertThat(b.get("jobs")).hasSize(1)
        assertThat(b.get("jobs").get(0).get("status").asText()).isEqualTo("DONE")
        val f = b.get("findings").get(0)
        assertThat(f.get("status").asText()).isEqualTo("OPEN")
        assertThat(f.get("category").asText()).isEqualTo("NUM_MISMATCH")
        val report = f.get("citations").get(0)
        assertThat(report.get("kind").asText()).isEqualTo("report")
        assertThat(report.get("sectionKey").asText()).isEqualTo("ch7.opinion")
        val text = report.get("blockText").asText()
        val start = report.get("matchStart").asInt()
        assertThat(text.substring(start, report.get("matchEnd").asInt())).isEqualTo("결함 4건을 조사")
        val data = f.get("citations").get(1)
        assertThat(data.get("ref").asText()).isEqualTo("quantityTable[0].count")
        assertThat(data.get("claimed").asText()).isEqualTo("2")
        assertThat(java.math.BigDecimal(data.get("actual").asText())).isEqualByComparingTo("2")
        assertThat(data.get("matches").asBoolean()).isTrue()

        // 다른 QA 는 볼 수 있지만 결정 불가. V0083(묶음 W): 투입 PM · ENG(PROJECT) · SYSADMIN(ALL) 도 조회만, 범위 밖은 403
        assertThat(call(get("/api/v1/qar/rounds/$roundId/ai-review"), other, "QA", 200).get("canDecide").asBoolean())
            .isFalse()
        assertThat(call(get("/api/v1/qar/rounds/$roundId/ai-review"), pm, "PM", 200).get("canDecide").asBoolean())
            .isFalse()
        assertThat(call(get("/api/v1/qar/rounds/$roundId/ai-findings"), pm, "PM", 200)).hasSize(1)
        val sysadmin = flow.employee("QARB-SYS")
        assertThat(call(get("/api/v1/qar/rounds/$roundId/ai-review"), sysadmin, "SYSADMIN", 200).get("summary")
            .get("total").asInt()).isEqualTo(1)
        val outsider = flow.employee("QARB-OUT")
        assertThat(call(get("/api/v1/qar/rounds/$roundId/ai-review"), outsider, "PM", 403).get("code").asText())
            .isEqualTo("CORE-403-002")
        call(get("/api/v1/qar/rounds/$roundId/ai-review"), outsider, "ENG", 403)
        call(get("/api/v1/qar/rounds/$roundId/ai-findings"), outsider, "ENG", 403)
        call(get("/api/v1/qar/rounds/$roundId/ai-review"), outsider, "ADMIN", 403)   // 권한 없는 역할
        call(json(post("/api/v1/qar/ai-findings/${b.get("findings").get(0).get("id").asText()}/decision"),
            "{\"decision\":\"DISMISSED\",\"reason\":\"NOT_IMPORTANT\"}"), pm, "PM", 403)   // 결정은 QA 만

        // 조치 메모(append-only) — 빈 메모 422(검증), PM 403
        val fid = f.get("id").asText()
        val note = call(json(post("/api/v1/qar/ai-findings/$fid/notes"), "{\"body\":\"물량표 1F 기둥 수를 다시 셌음\"}"),
            qa, "QA", 201)
        assertThat(note.get("findingId").asText()).isEqualTo(fid)
        call(json(post("/api/v1/qar/ai-findings/$fid/notes"), "{\"body\":\" \"}"), qa, "QA", 422)
        call(json(post("/api/v1/qar/ai-findings/$fid/notes"), "{\"body\":\"작성자 메모\"}"), pm, "PM", 403)
        val hidden = jdbc.queryForObject("SELECT id FROM qar.ai_finding WHERE round_id = ?::uuid AND NOT guard_passed",
            UUID::class.java, roundId)
        call(json(post("/api/v1/qar/ai-findings/$hidden/notes"), "{\"body\":\"비노출 지적\"}"), qa, "QA", 404)
        assertThat(runCatching { jdbc.update("DELETE FROM qar.ai_finding_note WHERE finding_id = ?::uuid", fid) }
            .exceptionOrNull()).hasMessageContaining("QAR_APPEND_ONLY")

        // 수락(기존 decision API) → 화면 상태 ADOPTED · 메모 1건
        call(json(post("/api/v1/qar/ai-findings/$fid/decision"), "{\"decision\":\"ADOPTED\",\"severity\":\"MINOR\"}"),
            qa, "QA", 200)
        val after = call(get("/api/v1/qar/rounds/$roundId/ai-review"), qa, "QA", 200)
        val f2 = after.get("findings").get(0)
        assertThat(f2.get("status").asText()).isEqualTo("ADOPTED")
        assertThat(f2.get("adoptedCommentId").isNull).isFalse()
        assertThat(f2.get("notes")).hasSize(1)
        assertThat(f2.get("notes").get(0).get("body").asText()).isEqualTo("물량표 1F 기둥 수를 다시 셌음")
        assertThat(after.get("summary").get("adopted").asInt()).isEqualTo(1)
    }

    @Test
    @DisplayName("내 할 일 — 결정할 AI 지적(/qar/inbox/ai-decisions): 현재 라운드 QA 담당에게만 · 미결정 수 · 결정하면 사라짐 · QA 외 403")
    fun inboxAiDecisions() {
        val review = toQaReviewing()
        val roundId = review.get("round").get("id").asText()
        val qa = assignee(review)
        val other = if (qa == qa1) qa2 else qa1

        val mine = call(get("/api/v1/qar/inbox/ai-decisions"), qa, "QA", 200)
        assertThat(mine).hasSize(1)
        assertThat(mine.get(0).get("roundId").asText()).isEqualTo(roundId)
        assertThat(mine.get(0).get("reviewId").asText()).isEqualTo(review.get("id").asText())
        assertThat(mine.get(0).get("open").asInt()).isEqualTo(1)   // 가드 거부 1건은 세지 않는다
        assertThat(mine.get(0).get("reportType").asText()).isEqualTo("RT_PRC")
        assertThat(call(get("/api/v1/qar/inbox/ai-decisions"), other, "QA", 200)).isEmpty()   // 담당 아님
        call(get("/api/v1/qar/inbox/ai-decisions"), pm, "PM", 403)

        val fid = call(get("/api/v1/qar/rounds/$roundId/ai-review"), qa, "QA", 200).get("findings").get(0).get("id").asText()
        call(json(post("/api/v1/qar/ai-findings/$fid/decision"), "{\"decision\":\"DISMISSED\",\"reason\":\"NOT_IMPORTANT\"}"),
            qa, "QA", 200)
        assertThat(call(get("/api/v1/qar/inbox/ai-decisions"), qa, "QA", 200)).isEmpty()
    }

    @Test
    @DisplayName("다시 검토 요청: QA 검토 중 같은 라운드에 작업 추가(사유 저장) · 중복 요청 409 · 처리 뒤에도 검토 상태 QA_REVIEWING · 지적 누적")
    fun rerunKeepsWorkflowState() {
        val review = toQaReviewing()
        val id = review.get("id").asText()
        val roundId = review.get("round").get("id").asText()
        val qa = assignee(review)

        call(json(post("/api/v1/qar/rounds/$roundId/ai-rerun"), "{\"reason\":\"\"}"), qa, "QA", 422)
        call(json(post("/api/v1/qar/rounds/$roundId/ai-rerun"), "{\"reason\":\"합성 재검토\"}"), pm, "PM", 403)
        val job = call(json(post("/api/v1/qar/rounds/$roundId/ai-rerun"), "{\"reason\":\"종합 의견 수치 보완 후 재확인\"}"),
            qa, "QA", 202)
        assertThat(job.get("status").asText()).isEqualTo("QUEUED")
        assertThat(job.get("requestedBy").asText()).isEqualTo("MANUAL")
        assertThat(job.get("rerunReason").asText()).isEqualTo("종합 의견 수치 보완 후 재확인")
        val dup = call(json(post("/api/v1/qar/rounds/$roundId/ai-rerun"), "{\"reason\":\"다시\"}"), qa, "QA", 409)
        assertThat(dup.get("code").asText()).isEqualTo("QAR-409-001")
        val queued = call(get("/api/v1/qar/rounds/$roundId/ai-review"), qa, "QA", 200)
        assertThat(queued.get("activeJob").asBoolean()).isTrue()
        assertThat(queued.get("canRerun").asBoolean()).isFalse()

        aiCore.respond { req ->
            val b = opinionBlock(req)
            AtomAiCorePort.Response("gemma-synthetic", listOf(
                CitationGuard.Draft("MISSING_EVIDENCE", "MINOR", "등급 근거 문장에 결함 번호가 없음", listOf(
                    CitationGuard.Citation("report", b.id, "결함 4건을 조사", null, null)))))
        }
        assertThat(aiService.runPending(10).done).isEqualTo(1)
        val r = call(get("/api/v1/qar/reviews/$id"), pm, "PM", 200)
        assertThat(r.get("status").asText()).isEqualTo("QA_REVIEWING")
        val b = call(get("/api/v1/qar/rounds/$roundId/ai-review"), qa, "QA", 200)
        assertThat(b.get("jobs")).hasSize(2)
        assertThat(b.get("jobs").get(0).get("rerunReason").asText()).isEqualTo("종합 의견 수치 보완 후 재확인")
        assertThat(b.get("jobs").get(0).get("status").asText()).isEqualTo("DONE")
        assertThat(b.get("findings").map { it.get("category").asText() })
            .containsExactly("NUM_MISMATCH", "MISSING_EVIDENCE")
        assertThat(b.get("canRerun").asBoolean()).isTrue()
    }

    private companion object {
        fun opinionBlock(r: AtomAiCorePort.Request): AtomAiCorePort.BlockIn =
            r.sections.first { it.key == "ch7.opinion" }.blocks[0]
    }
}
