package com.atomeng.erp

import com.atomeng.common.events.OutboxRelay
import com.atomeng.erp.qar.application.AiReviewService
import com.atomeng.erp.qar.application.CommentService
import com.atomeng.erp.qar.application.port.AtomAiCorePort
import com.atomeng.erp.qar.domain.ai.CitationGuard
import com.atomeng.erp.support.IntegrationTestBase
import com.atomeng.erp.support.RptFlow
import com.atomeng.erp.support.TestBeans.FakeAtomAiCore
import com.atomeng.erp.support.TestBeans.FakeQarEvidence
import com.fasterxml.jackson.databind.JsonNode
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.util.LinkedHashMap
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MvcResult
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

/**
 * 07 QAR 통합 테스트 — 내장 PostgreSQL + 전체 컨텍스트. 보고서는 실제 RPT 흐름(RptFlow: 생성 → 동결 → compose → 확정 → 렌더 →
 * 검토 요청)으로 만들고, QAR 은 rpt::api 조회 · 이벤트로만 연결된다. AI 는 대역(FakeAtomAiCore — vLLM 미호출), 데이터는 합성값.
 * TC-QAR-001 · 002 · 003 · 005 · 006 · 009 · 011 · 012 · 014 · 015 (+ E2E: RPT 발행은 QAR 승인이 있어야 가능, 정정본 재검토).
 */
class QarIntegrationTest : IntegrationTestBase() {

    @Autowired
    lateinit var relay: OutboxRelay

    @Autowired
    lateinit var aiService: AiReviewService

    @Autowired
    lateinit var commentService: CommentService

    @Autowired
    lateinit var aiCore: FakeAtomAiCore

    @Autowired
    lateinit var qarEvidence: FakeQarEvidence

    lateinit var flow: RptFlow
    lateinit var pm: UUID
    lateinit var qa1: UUID
    lateinit var qa2: UUID

    @JvmRecord
    data class Prepared(val project: UUID, val report: UUID, val rev: UUID)

    @BeforeEach
    fun setUp() {
        flow = RptFlow(mvc, jdbc, objectMapper, relay)
        aiCore.reset()
        qarEvidence.clear()
        clock.reset()
        pm = flow.employee("QAR-PM")
        qa1 = flow.employee("QAR-QA")
        qa2 = flow.employee("QAR-QA")
        jdbc.update("UPDATE qar.reviewer_profile SET active = false")
        jdbc.update("INSERT INTO qar.reviewer_profile(employee_id) VALUES (?), (?)", qa1, qa2)
    }

    // ------------------------------------------------------------------ helpers

    private fun today(): LocalDate {
        return LocalDate.now(clock.withZone(SEOUL))
    }

    private fun call(b: MockHttpServletRequestBuilder, actor: UUID, role: String, expect: Int): JsonNode {
        return flow.call(b, actor, role, expect)
    }

    /** RPT: 보고서 → 동결 → compose → 확정 → (종합 의견 수정) → 렌더 → 검토 요청(IN_REVIEW) */
    private fun prepare(opinion: String?, renderAndRequest: Boolean): Prepared {
        val project = flow.project(pm)
        val building = flow.facBuilding(pm, "합성 QAR 동", project)
        val report = flow.createReport(pm, project, building, "RT_PRC", today().minusDays(3))
        val reportId = UUID.fromString(report.get("id").asText())
        val rev = UUID.fromString(report.get("currentRevisionId").asText())
        flow.freeze(pm, reportId, RptFlow.snapshotBody(building, "C", null))
        val g = flow.compose(pm, rev)
        flow.decide(pm, rev, g.get("computedGrade").asText(), null, null, 200)
        if (opinion != null) {
            editOpinion(rev, opinion)
        }
        if (renderAndRequest) {
            flow.render(pm, rev)
            flow.reviewRequest(pm, rev)
        }
        return Prepared(project, reportId, rev)
    }

    private fun opinionSection(rev: UUID): JsonNode {
        val sections = call(get("/api/v1/rpt/revisions/" + rev + "/sections"), pm, "PM", 200)
        for (s in sections) {
            if (s.get("sectionKey").asText() == "ch7.opinion") {
                return s
            }
        }
        throw IllegalStateException("ch7.opinion 없음")
    }

    private fun editOpinion(rev: UUID, text: String) {
        val s = opinionSection(rev)
        val blockId = s.get("blocks").get(0).get("blockId").asText()
        call(
            json(
                put("/api/v1/rpt/revisions/" + rev + "/sections/ch7.opinion").header(
                    "If-Match",
                    "\"v" + s.get("version").asLong() + "\"",
                ),
                objectMapper.writeValueAsString(
                    java.util.Map.of(
                        "blocks",
                        java.util.List.of(java.util.Map.of("blockId", blockId, "kind", "PARAGRAPH", "text", text)),
                    ),
                ),
            ),
            pm, "PM", 200,
        )
    }

    /** 최종 승인자 — 작성 · 편집 · 제출 · 등급 결정에 참여하지 않은 두 번째 PM(투입 PART). QAR-01 3자 분리 */
    private fun approver(project: UUID): UUID {
        val a = flow.employee("QAR-PM2")
        flow.member(project, a, "PART")
        return a
    }

    private fun createReview(rev: UUID): JsonNode {
        return call(json(post("/api/v1/qar/reviews"), "{\"revisionId\":\"" + rev + "\"}"), pm, "PM", 201)
    }

    private fun review(id: UUID): JsonNode {
        return call(get("/api/v1/qar/reviews/" + id), pm, "PM", 200)
    }

    private fun etag(id: UUID): String? {
        return mvc.perform(`as`(get("/api/v1/qar/reviews/" + id), pm, "PM")).andExpect(status().isOk()).andReturn()
            .response.getHeader("ETag")
    }

    private fun autocheck(id: UUID): JsonNode {
        return call(post("/api/v1/qar/reviews/" + id + "/autocheck-runs"), pm, "PM", 201)
    }

    /** 체크리스트 미응답 문항을 PASS 로 채움 */
    private fun answerMissing(roundId: UUID, stage: String, actor: UUID, role: String) {
        val cl = call(get("/api/v1/qar/rounds/" + roundId + "/checklist"), actor, role, 200)
        val missing: MutableList<String> = ArrayList()
        cl.get(if ("SELF" == stage) "missingSelf" else "missingQa").forEach { n -> missing.add(n.asText()) }
        for (item in cl.get("items")) {
            if (missing.contains(item.get("itemNo").asText())) {
                call(
                    json(
                        put("/api/v1/qar/rounds/" + roundId + "/checklist/" + item.get("itemId").asText()),
                        "{\"stage\":\"" + stage + "\",\"answer\":\"PASS\",\"note\":\"합성 확인\"}",
                    ),
                    actor, role, 200,
                )
            }
        }
    }

    private fun submit(id: UUID, expect: Int): JsonNode {
        return call(post("/api/v1/qar/reviews/" + id + "/submit").header("If-Match", etag(id)), pm, "PM", expect)
    }

    /** 생성 → 자동검사 → 자체 체크리스트 → 제출 → AI 작업 처리 → QA_REVIEWING */
    private fun toQaReviewing(rev: UUID): JsonNode {
        val id = UUID.fromString(createReview(rev).get("id").asText())
        autocheck(id)
        answerMissing(roundId(review(id)), "SELF", pm, "PM")
        submit(id, 200)
        aiService.runPending(10)
        val r = review(id)
        assertThat(r.get("status").asText()).isEqualTo("QA_REVIEWING")
        return r
    }

    private fun rptStatus(rev: UUID): String {
        return call(get("/api/v1/rpt/revisions/" + rev), pm, "PM", 200).get("status").asText()
    }

    private fun lastEvent(type: String, aggregate: UUID): UUID {
        return jdbc.queryForObject(
            "SELECT id FROM core.outbox_event WHERE event_type = ? AND aggregate_id = ? " +
                "ORDER BY occurred_at DESC, id DESC LIMIT 1",
            UUID::class.java, type, aggregate,
        )!!
    }

    // ------------------------------------------------------------------ E2E

    @Test
    @DisplayName(
        "E2E-QAR-01: RPT 발행은 QAR 승인 전 409 → 자체검토 · 제출 · AI(인용 검증) · QA(코멘트 · 채택 · 해결) · 승인 → " +
            "qar.review.approved → RPT APPROVED → 발행 200, 정정본 → REOPEN_FOR_CORRECTION(APPROVED → SELF_CHECK)",
    )
    fun e2eApprovalGatesPublish() {
        val p = prepare(null, true)
        // RPT 발행은 QAR 승인 없이는 불가(IN_REVIEW)
        val denied = call(post("/api/v1/rpt/revisions/" + p.rev + "/publish"), pm, "PM", 409)
        assertThat(denied.get("code").asText()).isEqualTo("RPT-409-001")

        val created = createReview(p.rev)
        val id = UUID.fromString(created.get("id").asText())
        assertThat(created.get("status").asText()).isEqualTo("SELF_CHECK")
        assertThat(created.get("workflow").asText()).isEqualTo("WF_PSD_STANDARD v1")
        val round1 = roundId(created)
        call(json(post("/api/v1/qar/reviews"), "{\"revisionId\":\"" + p.rev + "\"}"), pm, "PM", 409)
        // 보고서로 검토 찾기(웹 화면) — 작성 PM · QA(ALL) 조회, 투입 밖 ENG 는 403
        val found = call(get("/api/v1/qar/reviews").param("reportId", p.report.toString()), pm, "PM", 200)
        assertThat(found).hasSize(1)
        assertThat(found.get(0).get("id").asText()).isEqualTo(id.toString())
        assertThat(call(get("/api/v1/qar/reviews").param("reportId", p.report.toString()), qa1, "QA", 200))
            .hasSize(1)
        call(get("/api/v1/qar/reviews").param("reportId", p.report.toString()), UUID.randomUUID(), "ENG", 403)
        assertThat(call(get("/api/v1/qar/reviews").param("reportId", UUID.randomUUID().toString()), pm, "PM", 200))
            .isEmpty()

        // 앵커 프록시: ETag = revisionId:pdfSha256, If-None-Match → 304
        val a: MvcResult = mvc.perform(`as`(get("/api/v1/qar/rounds/" + round1 + "/anchors"), pm, "PM"))
            .andExpect(status().isOk()).andReturn()
        val anchorEtag = a.response.getHeader("ETag")
        val anchors = objectMapper.readTree(a.response.contentAsByteArray)
        assertThat(anchors.get("source").asText()).isEqualTo("ESTIMATED")
        assertThat(anchorEtag).isEqualTo("\"" + p.rev + ":" + anchors.get("pdfSha256").asText() + "\"")
        mvc.perform(`as`(get("/api/v1/qar/rounds/" + round1 + "/anchors"), pm, "PM").header("If-None-Match", anchorEtag))
            .andExpect(status().isNotModified())

        val run = autocheck(id)
        assertThat(run.get("blocking").asInt()).isZero()
        assertThat(run.get("warning").asInt()).isZero()
        assertThat(run.get("ruleVersion").asText()).isEqualTo("2026.1")
        // 자체 체크리스트 미완료 → 409 사유 목록
        val incomplete = submit(id, 409)
        assertThat(incomplete.get("code").asText()).isEqualTo("QAR-409-002")
        assertThat(violationCodes(incomplete)).containsExactly("QAR_CHECKLIST_INCOMPLETE")
        assertThat(incomplete.get("violations").get(0).get("refs").get(0).asText()).isEqualTo("4.2")
        answerMissing(round1, "SELF", pm, "PM")

        // 제출 → AI_START(AUTO) 자동 → AI_REVIEWING, 라운드 고정
        aiCore.respond { req ->
            val b: AtomAiCorePort.BlockIn = opinionBlock(req)
            AtomAiCorePort.Response(
                "gemma-synthetic",
                java.util.List.of(
                    CitationGuard.Draft(
                        "NUM_MISMATCH", "MAJOR", "본문 총수와 1F 기둥 물량을 함께 확인 필요",
                        java.util.List.of(
                            CitationGuard.Citation("report", b.id, "결함 4건을 조사", null, null),
                            CitationGuard.Citation("data", null, null, "quantityTable[0].count", 2),
                        ),
                    ),
                    CitationGuard.Draft(
                        "NUM_MISMATCH", "MAJOR", "환각 인용",
                        java.util.List.of(
                            CitationGuard.Citation("report", b.id, "결함 9건", null, null),
                            CitationGuard.Citation("data", null, null, "quantityTable[0].count", 2),
                        ),
                    ),
                    CitationGuard.Draft(
                        "LOGIC_GAP", "MINOR", "없는 블록",
                        java.util.List.of(CitationGuard.Citation("report", UUID.randomUUID(), "결함", null, null)),
                    ),
                ),
            )
        }
        val submitted = submit(id, 200)
        assertThat(submitted.get("status").asText()).isEqualTo("AI_REVIEWING")
        assertThat(submitted.get("round").get("ruleVersions").get("AUTOCHECK").asText()).isEqualTo("2026.1")
        assertThat(submitted.get("round").get("pdfSha256").asText()).isEqualTo(anchors.get("pdfSha256").asText())
        assertThat(lastEvent("qar.review.submitted", id)).isNotNull()

        assertThat(aiService.runPending(10).done).isEqualTo(1)
        val inQa = review(id)
        assertThat(inQa.get("status").asText()).isEqualTo("QA_REVIEWING")
        assertThat(inQa.get("round").get("aiStatus").asText()).isEqualTo("DONE")
        val qa = assignee(inQa)!!
        assertThat(qa).isIn(qa1, qa2) // PM 은 compose 실행자(섹션 편집 이력) → SoD 로 제외
        // TC-QAR-005: 인용 검증 실패분은 저장만(guard_passed=false), QA 에게는 1건만 노출
        assertThat(
            jdbc.queryForList(
                "SELECT guard_reason FROM qar.ai_finding WHERE round_id = ? AND NOT guard_passed " +
                    "ORDER BY guard_reason",
                String::class.java, round1,
            ),
        ).containsExactly("QUOTE_NOT_FOUND", "UNKNOWN_BLOCK")
        val findings = call(get("/api/v1/qar/rounds/" + round1 + "/ai-findings"), qa, "QA", 200)
        assertThat(findings).hasSize(1)
        // V0083(묶음 W): 투입 PM 은 AI 지적 조회 가능(결정은 QA 만), 투입 안 된 ENG 는 범위 밖 403
        assertThat(call(get("/api/v1/qar/rounds/" + round1 + "/ai-findings"), pm, "PM", 200)).hasSize(1)
        call(get("/api/v1/qar/rounds/" + round1 + "/ai-findings"), flow.employee("QAR-OUT"), "ENG", 403)

        // TC-QAR-014: anchors.json 블록 원문 기준 TEXT_RANGE 코멘트
        val opinion = opinionSection(p.rev).get("blocks").get(0)
        val text = opinion.get("text").asText()
        val start = text.indexOf(DEFAULT_OPINION_PHRASE)
        val anchor: MutableMap<String, Any> = LinkedHashMap()
        anchor.put("type", "TEXT_RANGE")
        anchor.put("revisionId", p.rev.toString())
        anchor.put("blockId", opinion.get("blockId").asText())
        anchor.put("start", start)
        anchor.put("end", start + DEFAULT_OPINION_PHRASE.length)
        anchor.put("quote", DEFAULT_OPINION_PHRASE)
        val minor = call(
            json(
                post("/api/v1/qar/rounds/" + round1 + "/comments"),
                objectMapper.writeValueAsString(
                    java.util.Map.of("severity", "MINOR", "issueCode", "QI-STYLE", "anchor", anchor, "body", "표 번호를 명시하세요"),
                ),
            ),
            qa, "QA", 201,
        )
        assertThat(minor.get("anchor").get("start").asInt()).isEqualTo(start)
        assertThat(minor.get("anchor").get("quote").asText()).isEqualTo(DEFAULT_OPINION_PHRASE)
        assertThat(minor.get("anchor").get("pdf").get("page").asInt()).isPositive()
        anchor.put("start", start + 1)
        val badAnchor = call(
            json(
                post("/api/v1/qar/rounds/" + round1 + "/comments"),
                objectMapper.writeValueAsString(
                    java.util.Map.of("severity", "MINOR", "issueCode", "QI-STYLE", "anchor", anchor, "body", "어긋난 앵커"),
                ),
            ),
            qa, "QA", 422,
        )
        assertThat(badAnchor.get("code").asText()).isEqualTo("QAR-422-003")

        // AI 제안 채택 → MAJOR 코멘트, 기각 사유 없는 기각은 422
        val findingId = UUID.fromString(findings.get(0).get("id").asText())
        val adopted = call(
            json(post("/api/v1/qar/ai-findings/" + findingId + "/decision"), "{\"decision\":\"ADOPTED\"}"),
            qa, "QA", 200,
        )
        val major = UUID.fromString(adopted.get("adoptedCommentId").asText())
        call(json(post("/api/v1/qar/ai-findings/" + findingId + "/decision"), "{\"decision\":\"DISMISSED\"}"), qa, "QA", 409)
        assertThat(lastEvent("qar.ai-finding.decided", findingId)).isNotNull()

        answerMissing(round1, "QA", qa, "QA")
        val blocked = call(
            json(
                post("/api/v1/qar/rounds/" + round1 + "/decision").header("If-Match", etag(id)),
                "{\"decision\":\"PASS\"}",
            ),
            qa, "QA", 409,
        )
        assertThat(violationCodes(blocked)).containsExactly("QAR_OPEN_SEVERE_COMMENTS")

        // BR-QAR-004: 답변 · 해결 요청은 작성 측, 해결 확인은 코멘트 작성자(QA)만
        call(
            json(post("/api/v1/qar/comments/" + major + "/replies"), "{\"action\":\"ANSWER\",\"body\":\"확인했습니다\"}"),
            pm, "PM", 201,
        )
        call(
            json(post("/api/v1/qar/comments/" + major + "/replies"), "{\"action\":\"REQUEST_RESOLUTION\",\"body\":\"반영\"}"),
            pm, "PM", 201,
        )
        val selfClose = call(
            json(post("/api/v1/qar/comments/" + major + "/replies"), "{\"action\":\"CONFIRM\"}"),
            pm, "PM", 403,
        )
        assertThat(selfClose.get("code").asText()).isEqualTo("QAR-403-002")
        val resolved = call(
            json(post("/api/v1/qar/comments/" + major + "/replies"), "{\"action\":\"CONFIRM\"}"),
            qa, "QA", 201,
        )
        assertThat(resolved.get("status").asText()).isEqualTo("RESOLVED")
        assertThat(resolved.get("replies")).hasSize(3)

        val passed = call(
            json(
                post("/api/v1/qar/rounds/" + round1 + "/decision").header("If-Match", etag(id)),
                "{\"decision\":\"PASS\"}",
            ),
            qa, "QA", 200,
        )
        assertThat(passed.get("status").asText()).isEqualTo("PENDING_APPROVAL")

        // 최종 승인: QA 는 권한 없음, TC-QAR-011 자격 무효 → 가드 실패, 그다음 승인(QAR-01: 작성 PM 이 아닌 두 번째 PM)
        call(post("/api/v1/qar/reviews/" + id + "/approve").header("If-Match", etag(id)), qa, "QA", 403)
        val pm2 = approver(p.project)
        qarEvidence.markInvalid(pm2)
        val invalid = call(post("/api/v1/qar/reviews/" + id + "/approve").header("If-Match", etag(id)), pm2, "PM", 409)
        assertThat(violationCodes(invalid)).containsExactly("QAR_QUALIFICATION_INVALID")
        qarEvidence.clear()
        val approved = call(post("/api/v1/qar/reviews/" + id + "/approve").header("If-Match", etag(id)), pm2, "PM", 200)
        assertThat(approved.get("status").asText()).isEqualTo("APPROVED")
        assertThat(approved.get("rounds").get(0).get("outcome").asText()).isEqualTo("APPROVED")

        // 이벤트 전달 전에는 여전히 발행 불가 → Relay → RPT APPROVED → 발행
        call(post("/api/v1/rpt/revisions/" + p.rev + "/publish"), pm, "PM", 409)
        val approvedEvent = lastEvent("qar.review.approved", id)
        val payload = objectMapper.readTree(
            jdbc.queryForObject(
                "SELECT payload::text FROM core.outbox_event WHERE id = ?",
                String::class.java, approvedEvent,
            ),
        )
        assertThat(payload.get("revisionId").asText()).isEqualTo(p.rev.toString())
        assertThat(payload.get("reviewId").asText()).isEqualTo(id.toString())
        flow.drainUntilPublished(approvedEvent)
        assertThat(rptStatus(p.rev)).isEqualTo("APPROVED")
        assertThat(jdbc.queryForObject("SELECT review_id FROM rpt.report_revision WHERE id = ?", UUID::class.java, p.rev))
            .isEqualTo(id)
        assertThat(flow.publish(pm, p.rev).get("status").asText()).isEqualTo("PUBLISHED")

        // BR-QAR-010 REOPEN_FOR_CORRECTION: 정정본 없으면 가드 실패, 정정본(Rev.2) 생성 후 새 라운드
        val noCorrection = call(
            post("/api/v1/qar/reviews/" + id + "/reopen-for-correction").header("If-Match", etag(id)),
            pm, "PM", 409,
        )
        assertThat(violationCodes(noCorrection)).containsExactly("QAR_NO_CORRECTION_REVISION")
        val rev2 = call(
            json(
                post("/api/v1/rpt/reports/" + p.report + "/revisions"),
                "{\"changeNote\":\"합성 정정: 오탈자 수정\",\"reuseSnapshot\":true}",
            ),
            pm, "PM", 201,
        )
        val reopened = call(
            post("/api/v1/qar/reviews/" + id + "/reopen-for-correction").header("If-Match", etag(id)),
            pm, "PM", 200,
        )
        assertThat(reopened.get("status").asText()).isEqualTo("SELF_CHECK")
        assertThat(reopened.get("currentRound").asInt()).isEqualTo(2)
        assertThat(reopened.get("round").get("revisionId").asText()).isEqualTo(rev2.get("id").asText())
        assertThat(reopened.get("round").get("revNo").asInt()).isEqualTo(2)
        assertThat(reopened.get("round").get("openedBy").asText()).isEqualTo("REOPEN_FOR_CORRECTION")
        assertThat(reopened.get("rounds").get(0).get("outcome").asText()).isEqualTo("APPROVED")
    }

    // ------------------------------------------------------------------ TC

    @Test
    @DisplayName(
        "TC-QAR-001 · 003 · 009: 본문 \"1F 기둥 균열이 3개소\"(물량표 2) → AC-NUM-001 BLOCKING(앵커 · 원천), 제출 409 사유 목록, " +
            "BLOCKING waiver 422 · WARNING waiver PM+QA 2인 GRANTED",
    )
    fun tcQar001_003_009() {
        val opinion = "점검 결과 1F 기둥 균열이 3개소 확인되었다. 구조는 완전히 안전하다."
        val p = prepare(opinion, true)
        val id = UUID.fromString(createReview(p.rev).get("id").asText())
        val run = autocheck(id)
        assertThat(run.get("blocking").asInt()).isEqualTo(1)
        var blocking: JsonNode? = null
        var warning: JsonNode? = null
        for (r in run.get("results")) {
            if (r.get("severity").asText() == "BLOCKING") {
                blocking = r
            } else if (r.get("severity").asText() == "WARNING") {
                warning = r
            }
        }
        assertThat(blocking!!.get("ruleId").asText()).isEqualTo("AC-NUM-001")
        val blockId = opinionSection(p.rev).get("blocks").get(0).get("blockId").asText()
        assertThat(blocking.get("reportAnchor").get("blockId").asText()).isEqualTo(blockId)
        val s = blocking.get("reportAnchor").get("start").asInt()
        assertThat(opinion.substring(s, blocking.get("reportAnchor").get("end").asInt())).isEqualTo("3개소")
        assertThat(blocking.get("sourceRef").get("key").asText()).isEqualTo("B01/1F/COLUMN/CRACK")
        assertThat(blocking.get("expected").asText()).isEqualTo("2개소")
        assertThat(warning!!.get("ruleId").asText()).isEqualTo("AC-TXT-002")

        // TC-QAR-001: BLOCKING + 체크리스트 미완료 → 409, 가드 사유를 한 번에 모두
        val denied = submit(id, 409)
        assertThat(violationCodes(denied)).containsExactlyInAnyOrder("QAR_BLOCKING_EXISTS", "QAR_CHECKLIST_INCOMPLETE")
        assertThat(review(id).get("status").asText()).isEqualTo("SELF_CHECK")
        // 체크리스트 자동판정: 1.1(AC-NUM-001 연계) 은 자동 FAIL
        val cl = call(get("/api/v1/qar/rounds/" + roundId(review(id)) + "/checklist"), pm, "PM", 200)
        assertThat(cl.get("items").get(0).get("self").get("label").asText()).isEqualTo("자동 FAIL(사람 확인 권장)")

        // TC-QAR-009: BLOCKING waiver 422, WARNING 은 PM · QA 사유 2인(QAR-04b: PM 측 ≠ 작성자, QA 측 = 현재 라운드 QA 담당자 —
        // 자체검토 단계는 QA 담당자가 없어 QA 측 서명 불가. GRANTED 까지는 qar04b 시험이 QA_REVIEWING 에서 확인)
        val pm2 = approver(p.project)
        val w1 = call(
            json(post("/api/v1/qar/autocheck-results/" + blocking.get("id").asText() + "/waiver"), "{\"reason\":\"합성 사유\"}"),
            pm2, "PM", 422,
        )
        assertThat(w1.get("code").asText()).isEqualTo("QAR-422-002")
        val wid = warning.get("id").asText()
        call(json(post("/api/v1/qar/autocheck-results/" + wid + "/waiver"), "{\"reason\":\"작성자 본인\"}"), pm, "PM", 403)
        assertThat(
            call(
                json(post("/api/v1/qar/autocheck-results/" + wid + "/waiver"), "{\"reason\":\"관용 표현 — 의미상 안전 보장 아님\"}"),
                pm2, "PM", 200,
            ).get("status").asText(),
        ).isEqualTo("PENDING")
        call(json(post("/api/v1/qar/autocheck-results/" + wid + "/waiver"), "{\"reason\":\"중복\"}"), pm2, "PM", 409)
        assertThat(
            call(
                json(post("/api/v1/qar/autocheck-results/" + wid + "/waiver"), "{\"reason\":\"QA 동의\"}"),
                qa1, "QA", 403,
            ).get("code").asText(),
        ).isEqualTo("QAR-403-003")
    }

    @Test
    @DisplayName(
        "TC-QAR-002 · 012 + 반려 · 재제출: 작성자 QA 수동 배정 403 + 감사 로그, 같은 version PASS/REJECT 동시 → 1건만 성공(409), " +
            "qar.review.rejected → RPT COMPOSING, 수정 없으면 재제출 불가, 수정 후 라운드 2 · 미해결 코멘트 이월",
    )
    fun tcQar002_012_rejectResubmit() {
        val p = prepare(null, true)
        val r = toQaReviewing(p.rev)
        val id = UUID.fromString(r.get("id").asText())
        val round1 = roundId(r)

        // TC-QAR-002: 작성자(compose 실행자 = 섹션 편집 이력) 를 QA 로 배정 → 403 + 감사(롤백돼도 남음)
        val sod = call(
            json(
                post("/api/v1/qar/rounds/" + round1 + "/assignments"),
                "{\"stepCode\":\"QA_REVIEW\",\"assigneeId\":\"" + pm + "\"}",
            ),
            qa1, "QA", 403,
        )
        assertThat(sod.get("code").asText()).isEqualTo("QAR-403-001")
        assertThat(sod.get("reason").asText()).isEqualTo("QAR_SOD_VIOLATION")
        assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM core.audit_log WHERE module = 'QAR' AND target_id = ? " +
                    "AND after_json ->> 'violation' = 'QAR_SOD_VIOLATION'",
                Int::class.java, round1,
            ),
        ).isEqualTo(1)
        // 다른 QA 로 수동 재배정은 허용(QAR-03b: 배정자 ≠ 새 담당자 — QA 팀장 역할 대역)
        val other = if (assignee(r)!! == qa1) qa2 else qa1
        call(
            json(
                post("/api/v1/qar/rounds/" + round1 + "/assignments"),
                "{\"stepCode\":\"QA_REVIEW\",\"assigneeId\":\"" + other + "\"}",
            ),
            UUID.randomUUID(), "QA", 201,
        )
        assertThat(assignee(review(id))).isEqualTo(other)
        val qa = other

        answerMissing(round1, "QA", qa, "QA")
        val opinion = opinionSection(p.rev).get("blocks").get(0)
        val start = opinion.get("text").asText().indexOf(DEFAULT_OPINION_PHRASE)
        call(
            json(
                post("/api/v1/qar/rounds/" + round1 + "/comments"),
                objectMapper.writeValueAsString(
                    java.util.Map.of(
                        "severity", "MINOR", "issueCode", "QI-STYLE", "body", "표 번호 명시", "anchor",
                        java.util.Map.of(
                            "type", "TEXT_RANGE",
                            "blockId", opinion.get("blockId").asText(), "start", start,
                            "end", start + DEFAULT_OPINION_PHRASE.length, "quote", DEFAULT_OPINION_PHRASE,
                        ),
                    ),
                ),
            ),
            qa, "QA", 201,
        )

        // TC-QAR-012: 같은 version 으로 PASS · REJECT 동시 → 1건 성공, 1건 409
        val tag = etag(id)
        val pool: ExecutorService = Executors.newFixedThreadPool(2)
        val go = CountDownLatch(1)
        val fs: MutableList<Future<Int>> = ArrayList()
        for (body in java.util.List.of("{\"decision\":\"PASS\"}", "{\"decision\":\"REJECT\",\"rejectSummary\":\"합성 반려\"}")) {
            fs.add(
                pool.submit(
                    Callable {
                        go.await()
                        mvc.perform(
                            `as`(
                                json(post("/api/v1/qar/rounds/" + round1 + "/decision").header("If-Match", tag), body),
                                qa, "QA",
                            ),
                        ).andReturn().response.status
                    },
                ),
            )
        }
        go.countDown()
        val codes: MutableList<Int> = ArrayList()
        for (f in fs) {
            codes.add(f.get(60, TimeUnit.SECONDS))
        }
        pool.shutdownNow()
        assertThat(codes).containsExactlyInAnyOrder(200, 409)
        if (review(id).get("status").asText() == "PENDING_APPROVAL") {
            // PASS 가 이겼으면 책임기술자가 승인 단계에서 반려
            call(
                json(
                    post("/api/v1/qar/rounds/" + round1 + "/decision").header("If-Match", etag(id)),
                    "{\"decision\":\"REJECT\",\"rejectSummary\":\"합성 반려(승인 단계)\"}",
                ),
                pm, "PM", 200,
            )
        }
        val rejected = review(id)
        assertThat(rejected.get("status").asText()).isEqualTo("REJECTED")
        assertThat(rejected.get("round").get("outcome").asText()).isEqualTo("REJECTED")
        flow.drainUntilPublished(lastEvent("qar.review.rejected", id))
        assertThat(rptStatus(p.rev)).isEqualTo("COMPOSING")

        // 수정 없이 재제출 준비 → 가드 실패, 수정 · 재렌더 · 검토 요청 후 라운드 2 + 미해결 MINOR 이월
        val same = call(post("/api/v1/qar/reviews/" + id + "/resubmit").header("If-Match", etag(id)), pm, "PM", 409)
        assertThat(violationCodes(same)).containsExactly("QAR_REVISION_NOT_CHANGED")
        editOpinion(p.rev, "결함 4건을 조사하였으며 " + DEFAULT_OPINION_PHRASE + "(표 6-1). 보수 우선순위는 낮다.")
        flow.render(pm, p.rev)
        flow.reviewRequest(pm, p.rev)
        val round2 = call(post("/api/v1/qar/reviews/" + id + "/resubmit").header("If-Match", etag(id)), pm, "PM", 200)
        assertThat(round2.get("status").asText()).isEqualTo("SELF_CHECK")
        assertThat(round2.get("currentRound").asInt()).isEqualTo(2)
        val carried = call(get("/api/v1/qar/rounds/" + roundId(round2) + "/comments"), pm, "PM", 200)
        assertThat(carried).hasSize(1)
        assertThat(carried.get(0).get("originRoundNo").asInt()).isEqualTo(1)
        assertThat(carried.get(0).get("anchorStatus").asText()).isIn("OK", "REMAPPED")
        assertThat(carried.get(0).get("anchor").get("quote").asText()).isEqualTo(DEFAULT_OPINION_PHRASE)
    }

    @Test
    @DisplayName("TC-QAR-006: AI 응답 시간 초과 → 작업 TIMEOUT, AI_TIMEOUT 으로 QA_REVIEWING + \"AI 검토 미수행\" 배지, QA 배정 정상")
    fun tcQar006() {
        aiCore.respond { _ ->
            throw AtomAiCorePort.AiTimeoutException("합성 지연 11분", null)
        }
        val p = prepare(null, true)
        val r = toQaReviewing(p.rev)
        assertThat(r.get("round").get("aiStatus").asText()).isEqualTo("SKIPPED")
        assertThat(r.get("round").get("aiSkipReason").asText()).isEqualTo("TIMEOUT")
        assertThat(r.get("round").get("aiBadge").asText()).isEqualTo("AI 검토 미수행")
        assertThat(assignee(r)).isIn(qa1, qa2)
        assertThat(jdbc.queryForObject("SELECT status FROM qar.ai_review_job WHERE round_id = ?", String::class.java, roundId(r)))
            .isEqualTo("TIMEOUT")
    }

    @Test
    @DisplayName("TC-QAR-015: AI 작업 deadline_at 경과(워커 정지) → 스케줄러가 TIMEOUT + AI_TIMEOUT 명령으로 QA_REVIEWING, 늦은 워커는 무시")
    fun tcQar015() {
        val p = prepare(null, true)
        val id = UUID.fromString(createReview(p.rev).get("id").asText())
        autocheck(id)
        answerMissing(roundId(review(id)), "SELF", pm, "PM")
        submit(id, 200)
        assertThat(review(id).get("status").asText()).isEqualTo("AI_REVIEWING")
        val round = roundId(review(id))
        assertThat(aiService.scanTimeouts()).isZero() // 아직 마감 전
        clock.advance(Duration.ofMinutes(11))
        assertThat(aiService.scanTimeouts()).isEqualTo(1)
        val job: Map<String, Any?> = jdbc.queryForMap("SELECT status, error FROM qar.ai_review_job WHERE round_id = ?", round)
        assertThat(job).containsEntry("status", "TIMEOUT").containsEntry("error", "DEADLINE_EXCEEDED")
        val r = review(id)
        assertThat(r.get("status").asText()).isEqualTo("QA_REVIEWING")
        assertThat(r.get("round").get("aiSkipReason").asText()).isEqualTo("TIMEOUT")
        assertThat(aiService.runPending(10).processed).isZero()
        assertThat(aiCore.calls()).isZero()
    }

    @Test
    @DisplayName("TC-QAR-014(폴백): anchors.json 없는 리비전(렌더 전) — 앵커 API 는 SECTION 목록, TEXT_RANGE 코멘트 앵커는 SECTION 으로 폴백")
    fun tcQar014Fallback() {
        val p = prepare(null, false)
        val created = createReview(p.rev)
        val round = roundId(created)
        val anchors = call(get("/api/v1/qar/rounds/" + round + "/anchors"), pm, "PM", 200)
        assertThat(anchors.get("source").asText()).isEqualTo("SECTION_FALLBACK")
        assertThat(anchors.get("anchors")).isNotEmpty()
        assertThat(anchors.get("anchors").get(0).get("type").asText()).isEqualTo("SECTION")
        val opinion = opinionSection(p.rev).get("blocks").get(0)
        val resolved: Map<String, Any?> = commentService.resolveAnchor(
            p.rev,
            java.util.Map.of<String, Any>(
                "type", "TEXT_RANGE",
                "blockId", opinion.get("blockId").asText(), "quote", DEFAULT_OPINION_PHRASE,
            ),
        )
        assertThat(resolved).containsEntry("type", "SECTION").containsEntry("sectionKey", "ch7.opinion")
            .containsEntry("fallback", "NO_ANCHORS_JSON")
        // 렌더 전 제출 → RPT 잠금 · 렌더 가드
        autocheck(UUID.fromString(created.get("id").asText()))
        val denied = submit(UUID.fromString(created.get("id").asText()), 409)
        assertThat(violationCodes(denied)).contains("QAR_REVISION_NOT_LOCKED")
    }

    // ------------------------------------------------------------------ 보안 검토 2026-10-19 회귀

    @Test
    @DisplayName("SEC-QAR-01~04: 프로필 없는 직원 수동 배정 422 · 재배정된 전 QA 의 최종 승인 SoD 409 · 승인 후 waiver 409 · 승인 후 코멘트 답변 409")
    fun securityReviewRegressions() {
        val p = prepare(null, true)
        val r = toQaReviewing(p.rev)
        val id = UUID.fromString(r.get("id").asText())
        val round1 = roundId(r)

        // SEC-QAR-02: 활성 검토자 프로필이 없는 직원은 QA 로 수동 배정할 수 없다
        val outsider = flow.employee("QAR-NOPROFILE")
        val np = call(
            json(
                post("/api/v1/qar/rounds/" + round1 + "/assignments"),
                "{\"stepCode\":\"QA_REVIEW\",\"assigneeId\":\"" + outsider + "\"}",
            ),
            qa1, "QA", 422,
        )
        assertThat(np.get("reason").asText()).isEqualTo("NOT_A_REVIEWER")

        // QA 겸 PM 인 X 를 QA 로 배정했다가 다른 QA 로 재배정
        val x = flow.employee("QAR-QAPM")
        jdbc.update("INSERT INTO qar.reviewer_profile(employee_id) VALUES (?)", x)
        flow.member(p.project, x, "PART")
        call(
            json(
                post("/api/v1/qar/rounds/" + round1 + "/assignments"),
                "{\"stepCode\":\"QA_REVIEW\",\"assigneeId\":\"" + x + "\"}",
            ),
            qa1, "QA", 201,
        )
        call(
            json(
                post("/api/v1/qar/rounds/" + round1 + "/assignments"),
                "{\"stepCode\":\"QA_REVIEW\",\"assigneeId\":\"" + qa1 + "\"}",
            ),
            qa2, "QA", 201,
        ) // QAR-03b 자기 배정 금지
        assertThat(assignee(review(id))).isEqualTo(qa1)

        val opinion = opinionSection(p.rev).get("blocks").get(0)
        val start = opinion.get("text").asText().indexOf(DEFAULT_OPINION_PHRASE)
        val minor = call(
            json(
                post("/api/v1/qar/rounds/" + round1 + "/comments"),
                objectMapper.writeValueAsString(
                    java.util.Map.of(
                        "severity", "MINOR", "issueCode", "QI-STYLE", "body", "표 번호 명시", "anchor",
                        java.util.Map.of(
                            "type", "TEXT_RANGE",
                            "blockId", opinion.get("blockId").asText(), "start", start,
                            "end", start + DEFAULT_OPINION_PHRASE.length, "quote", DEFAULT_OPINION_PHRASE,
                        ),
                    ),
                ),
            ),
            qa1, "QA", 201,
        )
        answerMissing(round1, "QA", qa1, "QA")
        assertThat(
            call(
                json(
                    post("/api/v1/qar/rounds/" + round1 + "/decision").header("If-Match", etag(id)),
                    "{\"decision\":\"PASS\"}",
                ),
                qa1, "QA", 200,
            ).get("status").asText(),
        ).isEqualTo("PENDING_APPROVAL")

        // SEC-QAR-01: 재배정으로 빠진 전 QA 검토자(X)는 최종 승인자가 될 수 없다
        val sod = call(post("/api/v1/qar/reviews/" + id + "/approve").header("If-Match", etag(id)), x, "PM", 409)
        assertThat(violationCodes(sod)).contains("QAR_SOD_VIOLATION")
        assertThat(
            call(
                post("/api/v1/qar/reviews/" + id + "/approve").header("If-Match", etag(id)), approver(p.project),
                "PM", 200,
            ).get("status").asText(),
        ).isEqualTo("APPROVED")

        // SEC-QAR-03: 승인 완료 뒤에는 WARNING 결과라도 예외 승인(waiver)을 붙일 수 없다
        val run = jdbc.queryForObject("SELECT id FROM qar.autocheck_run WHERE round_id = ? LIMIT 1", UUID::class.java, round1)
        val warn = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO qar.autocheck_result(id, round_id, run_id, rule_id, severity, message) " +
                "VALUES (?, ?, ?, 'AC-TXT-002', 'WARNING', '합성 경고')",
            warn, round1, run,
        )
        val late = call(
            json(post("/api/v1/qar/autocheck-results/" + warn + "/waiver"), "{\"reason\":\"늦은 사유\"}"),
            pm, "PM", 409,
        )
        assertThat(late.get("code").asText()).isEqualTo("QAR-409-001")

        // SEC-QAR-04: 승인 완료 검토의 코멘트는 답변 · 상태 변경 불가
        val closed = call(
            json(
                post("/api/v1/qar/comments/" + minor.get("id").asText() + "/replies"),
                "{\"action\":\"ANSWER\",\"body\":\"늦은 답변\"}",
            ),
            pm, "PM", 409,
        )
        assertThat(closed.get("code").asText()).isEqualTo("QAR-409-006")
    }

    // ------------------------------------------------------------------ 보안 검토 2026-10-19 정책 결정 QAR-01 · 03b · 04b

    /** QA_REVIEWING → 담당 QA 체크리스트 · PASS → PENDING_APPROVAL */
    private fun toPendingApproval(id: UUID, round: UUID) {
        val qa = assignee(review(id))!!
        answerMissing(round, "QA", qa, "QA")
        assertThat(
            call(
                json(
                    post("/api/v1/qar/rounds/" + round + "/decision").header("If-Match", etag(id)),
                    "{\"decision\":\"PASS\"}",
                ),
                qa, "QA", 200,
            ).get("status").asText(),
        ).isEqualTo("PENDING_APPROVAL")
    }

    @Test
    @DisplayName("QAR-01: 최종 승인자 3자 분리 — 작성 · 제출 · 등급 결정 PM, 섹션 편집 PM 의 승인은 409 QAR_SOD_VIOLATION, 참여하지 않은 PM 은 승인")
    fun qar01_finalApproverSeparation() {
        val project = flow.project(pm)
        val building = flow.facBuilding(pm, "합성 QAR-01 동", project)
        val report = flow.createReport(pm, project, building, "RT_PRC", today().minusDays(3))
        val reportId = UUID.fromString(report.get("id").asText())
        val rev = UUID.fromString(report.get("currentRevisionId").asText())
        flow.freeze(pm, reportId, RptFlow.snapshotBody(building, "C", null))
        val g = flow.compose(pm, rev)
        flow.decide(pm, rev, g.get("computedGrade").asText(), null, null, 200)
        // 두 번째 PM 이 종합 의견 섹션을 편집 → 섹션 편집 이력자
        val editor = approver(project)
        val s = opinionSection(rev)
        call(
            json(
                put("/api/v1/rpt/revisions/" + rev + "/sections/ch7.opinion").header(
                    "If-Match",
                    "\"v" + s.get("version").asLong() + "\"",
                ),
                objectMapper.writeValueAsString(
                    java.util.Map.of(
                        "blocks",
                        java.util.List.of(
                            java.util.Map.of(
                                "blockId", s.get("blocks").get(0).get("blockId").asText(), "kind", "PARAGRAPH",
                                "text", "결함 4건을 조사하였으며 " + DEFAULT_OPINION_PHRASE + ".",
                            ),
                        ),
                    ),
                ),
            ),
            editor, "PM", 200,
        )
        flow.render(pm, rev)
        flow.reviewRequest(pm, rev)
        val r = toQaReviewing(rev)
        val id = UUID.fromString(r.get("id").asText())
        toPendingApproval(id, roundId(r))

        val byAuthor = call(post("/api/v1/qar/reviews/" + id + "/approve").header("If-Match", etag(id)), pm, "PM", 409)
        assertThat(violationCodes(byAuthor)).containsExactly("QAR_SOD_VIOLATION")
        val byEditor = call(
            post("/api/v1/qar/reviews/" + id + "/approve").header("If-Match", etag(id)), editor, "PM",
            409,
        )
        assertThat(violationCodes(byEditor)).containsExactly("QAR_SOD_VIOLATION")
        assertThat(byEditor.get("violations").get(0).get("message").asText()).contains("SECTION_EDITOR")
        assertThat(review(id).get("status").asText()).isEqualTo("PENDING_APPROVAL")
        val independent = approver(project)
        assertThat(
            call(post("/api/v1/qar/reviews/" + id + "/approve").header("If-Match", etag(id)), independent, "PM", 200)
                .get("status").asText(),
        ).isEqualTo("APPROVED")
    }

    @Test
    @DisplayName("QAR-03b: QA_LEAD 역할이 없어 자기 배정을 금지 — 자기 자신 수동 배정 · 재배정 403 QAR-403-005 + 감사, 다른 QA 가 배정하면 허용")
    fun qar03b_noSelfAssignment() {
        val p = prepare(null, true)
        val r = toQaReviewing(p.rev)
        val id = UUID.fromString(r.get("id").asText())
        val round1 = roundId(r)
        val current = assignee(r)!!
        val other = if (current == qa1) qa2 else qa1
        val self = call(
            json(
                post("/api/v1/qar/rounds/" + round1 + "/assignments"),
                "{\"stepCode\":\"QA_REVIEW\",\"assigneeId\":\"" + other + "\"}",
            ),
            other, "QA", 403,
        )
        assertThat(self.get("code").asText()).isEqualTo("QAR-403-005")
        assertThat(self.get("reason").asText()).isEqualTo("QAR_SELF_ASSIGNMENT")
        assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM core.audit_log WHERE module = 'QAR' AND target_id = ? " +
                    "AND after_json ->> 'violation' = 'QAR_SELF_ASSIGNMENT'",
                Int::class.java, round1,
            ),
        ).isEqualTo(1)
        assertThat(assignee(review(id))).isEqualTo(current)
        call(
            json(
                post("/api/v1/qar/rounds/" + round1 + "/assignments"),
                "{\"stepCode\":\"QA_REVIEW\",\"assigneeId\":\"" + other + "\"}",
            ),
            current, "QA", 201,
        )
        assertThat(assignee(review(id))).isEqualTo(other)
    }

    @Test
    @DisplayName(
        "QAR-04b: waiver QA 측 서명은 현재 라운드 QA 담당자만(아니면 403 QAR-403-003), PM 측 서명자 ≠ 작성자(403 QAR-403-001), " +
            "두 번째 PM + 담당 QA → GRANTED",
    )
    fun qar04b_waiverSigners() {
        val p = prepare(null, true)
        val r = toQaReviewing(p.rev)
        val round1 = roundId(r)
        val qa = assignee(r)!!
        val notAssignee = if (qa == qa1) qa2 else qa1
        val run = jdbc.queryForObject("SELECT id FROM qar.autocheck_run WHERE round_id = ? LIMIT 1", UUID::class.java, round1)
        val warn = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO qar.autocheck_result(id, round_id, run_id, rule_id, severity, message) " +
                "VALUES (?, ?, ?, 'AC-TXT-002', 'WARNING', '합성 경고')",
            warn, round1, run,
        )
        val url = "/api/v1/qar/autocheck-results/" + warn + "/waiver"
        val byAuthor = call(json(post(url), "{\"reason\":\"작성자 본인 사유\"}"), pm, "PM", 403)
        assertThat(byAuthor.get("code").asText()).isEqualTo("QAR-403-001")
        assertThat(byAuthor.get("sodRule").asText()).isIn("AUTHOR", "SUBMITTER", "SECTION_EDITOR")
        val byOtherQa = call(json(post(url), "{\"reason\":\"담당 아님\"}"), notAssignee, "QA", 403)
        assertThat(byOtherQa.get("code").asText()).isEqualTo("QAR-403-003")
        val pm2 = approver(p.project)
        assertThat(
            call(json(post(url), "{\"reason\":\"관용 표현 — 의미상 안전 보장 아님\"}"), pm2, "PM", 200)
                .get("status").asText(),
        ).isEqualTo("PENDING")
        val granted = call(json(post(url), "{\"reason\":\"QA 동의\"}"), qa, "QA", 200)
        assertThat(granted.get("status").asText()).isEqualTo("GRANTED")
        assertThat(granted.get("pmId").asText()).isEqualTo(pm2.toString())
        assertThat(granted.get("qaId").asText()).isEqualTo(qa.toString())
    }

    companion object {
        private val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")
        private const val DEFAULT_OPINION_PHRASE = "상태평가 결과는 위 표와 같다"

        private fun json(b: MockHttpServletRequestBuilder, body: String): MockHttpServletRequestBuilder {
            return b.contentType(MediaType.APPLICATION_JSON).content(body)
        }

        private fun roundId(review: JsonNode): UUID {
            return UUID.fromString(review.get("round").get("id").asText())
        }

        private fun assignee(review: JsonNode): UUID? {
            for (a in review.get("round").get("assignments")) {
                if (a.get("step").asText() == "QA_REVIEW" && a.get("completedAt").isNull) {
                    return UUID.fromString(a.get("assigneeId").asText())
                }
            }
            return null
        }

        private fun violationCodes(problem: JsonNode): List<String> {
            val out: MutableList<String> = ArrayList()
            problem.get("violations").forEach { v -> out.add(v.get("code").asText()) }
            return out
        }

        private fun opinionBlock(r: AtomAiCorePort.Request): AtomAiCorePort.BlockIn {
            return r.sections.stream().filter { s -> s.key == "ch7.opinion" }.findFirst().orElseThrow()
                .blocks[0]
        }
    }
}
