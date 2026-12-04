package com.atomeng.erp.qar.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.core.util.Hashing
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.erp.qar.adapter.out.persistence.QarJdbc
import com.atomeng.erp.qar.api.QarEvents
import com.atomeng.erp.qar.application.port.AtomAiCorePort
import com.atomeng.erp.qar.domain.Command
import com.atomeng.erp.qar.domain.QarCodes
import com.atomeng.erp.qar.domain.ReviewStatus
import com.atomeng.erp.qar.domain.ai.CitationGuard
import com.atomeng.erp.qar.domain.autocheck.ReviewContext
import com.atomeng.common.core.text.isBlankJava
import com.atomeng.erp.rpt.api.RptRevisionQuery.AnchorSet
import com.atomeng.erp.rpt.api.RptRevisionQuery.RevisionContent
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.node.ObjectNode
import java.nio.charset.StandardCharsets
import java.util.Optional
import java.util.UUID
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate

/**
 * AI 검토 (FR-QAR-010 · 011, BR-QAR-005, B7.4, 07-IMPL Step 9).
 * 1. AI_START 효과가 qar.ai_review_job(QUEUED, deadline_at = 요청 + 10분)을 만든다
 * 2. 워커([runPending]): 작업 RUNNING → 리비전 블록 · 근거 facts 로 Atom AI Core 호출(트랜잭션 밖) →
 *    지적마다 CitationGuard(인용 블록이 리비전 · anchors.json 에 있고 인용문 · 값이 실제와 같아야 통과) → ai_finding 저장
 *    (거부분도 guard_passed=false 로 저장, 비노출) → DONE + AI_DONE 명령
 * 3. 장애 · 비활성 → FAILED, 응답 시간 초과 → TIMEOUT, 그리고 AI_TIMEOUT 명령(AI 단계 스킵 · "AI 검토 미수행" 배지)
 * 4. 스케줄러([scanTimeouts]): deadline_at 지난 QUEUED · RUNNING 작업 → TIMEOUT + AI_TIMEOUT (TC-QAR-015)
 * 5. QA 채택 → 코멘트 생성(앵커 = report 인용), 기각 → 사유 필수, `qar.ai-finding.decided`
 */
@Service
class AiReviewService(
    private val sup: ReviewSupport,
    private val engine: WorkflowEngine,
    private val ai: AtomAiCorePort,
    private val comments: CommentService,
    private val checklist: ChecklistService,
    private val outbox: OutboxPublisher,
    tm: PlatformTransactionManager,
) {

    private val qar: QarJdbc = sup.jdbc()
    private val tx: TransactionTemplate = TransactionTemplate(tm)

    @JvmRecord
    data class RunSummary(val processed: Int, val done: Int, val skipped: Int)

    /** 대기 작업 처리(최대 limit 건) */
    fun runPending(limit: Int): RunSummary {
        var processed = 0
        var done = 0
        for (i in 0 until limit) {
            val job: Optional<Map<String, Any?>>? = tx.execute { _ ->
                qar.jdbc().queryForList("""
                    SELECT * FROM qar.ai_review_job WHERE status = 'QUEUED' ORDER BY created_at, id
                     LIMIT 1 FOR UPDATE SKIP LOCKED""".trimIndent()).stream().findFirst().map<Map<String, Any?>> { j ->
                    qar.jdbc().update("UPDATE qar.ai_review_job SET status = 'RUNNING', started_at = ? WHERE id = ?",
                        QarJdbc.ts(sup.now()), j["id"])
                    j
                }
            }
            if (job == null || job.isEmpty) {
                break
            }
            processed++
            if (process(job.get())) {
                done++
            }
        }
        return RunSummary(processed, done, processed - done)
    }

    private fun process(job: Map<String, Any?>): Boolean {
        val jobId = QarJdbc.uuid(job, "id")
        val round = sup.round(QarJdbc.uuid(job, "round_id"))
        val revisionId = QarJdbc.uuid(round, "revision_id")
        val content: RevisionContent
        val request: AtomAiCorePort.Request
        try {
            val c = sup.content(revisionId)
            request = request(round, c)
            content = c
        } catch (e: RuntimeException) {
            finishSkipped(jobId, "FAILED", "FAILED", e.message)
            return false
        }
        val resp: AtomAiCorePort.Response
        try {
            resp = ai.review(request)
        } catch (e: AtomAiCorePort.AiTimeoutException) {
            finishSkipped(jobId, "TIMEOUT", "TIMEOUT", e.message)
            return false
        } catch (e: AtomAiCorePort.AiUnavailableException) {
            val msg = e.message
            val reason = if (msg != null && msg.startsWith("DISABLED")) "DISABLED" else "FAILED"
            finishSkipped(jobId, "FAILED", reason, e.message)
            return false
        } catch (e: RuntimeException) {
            log.warn("AI 검토 실패 job={}: {}", jobId, e.toString())
            finishSkipped(jobId, "FAILED", "FAILED", e.toString())
            return false
        }
        val promptHash = Hashing.sha256Hex(QarJdbc.json(request)!!.toByteArray(StandardCharsets.UTF_8))
        val ok: Boolean? = tx.execute { _ ->
            val j = qar.lock("ai_review_job", jobId)
            if ("RUNNING" != QarJdbc.str(j, "status")) {
                log.info("AI 응답 무시 — 작업이 이미 {} job={}", j["status"], jobId)
                return@execute false
            }
            val gctx = guardContext(content, request)
            var passed = 0
            for (f in resp.findings ?: listOf()) {
                val v = CitationGuard.guard(f, gctx)
                passed += if (v.passed) 1 else 0
                qar.jdbc().update("""
                        INSERT INTO qar.ai_finding(id, round_id, job_id, category, severity_suggested, statement, citations,
                                                   guard_passed, guard_reason, model, prompt_hash)
                        VALUES (?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?, ?)""".trimIndent(), UuidV7.next(), round["id"], jobId,
                    f.category ?: "UNKNOWN", severity(f.severity),
                    f.statement ?: "", QarJdbc.json(f.citations), v.passed, v.reason,
                    resp.model ?: "unknown", promptHash)
            }
            qar.jdbc().update("""
                    UPDATE qar.ai_review_job SET status = 'DONE', finished_at = ?, chunk_count = ?, finding_count = ?
                     WHERE id = ?""".trimIndent(), QarJdbc.ts(sup.now()), request.sections.size,
                resp.findings?.size ?: 0, jobId)
            log.info("AI 검토 완료 job={} 지적 {}건 중 인용 검증 통과 {}건", jobId,
                resp.findings?.size ?: 0, passed)
            advance(round, Command.AI_DONE, null)
            true
        }
        return ok == true
    }

    private fun finishSkipped(jobId: UUID?, jobStatus: String, skipReason: String, error: String?) {
        tx.executeWithoutResult { _ ->
            val j = qar.lock("ai_review_job", jobId)
            if (!setOf("QUEUED", "RUNNING").contains(QarJdbc.str(j, "status"))) {
                return@executeWithoutResult
            }
            qar.jdbc().update("UPDATE qar.ai_review_job SET status = ?, finished_at = ?, error = ? WHERE id = ?",
                jobStatus, QarJdbc.ts(sup.now()), error, jobId)
            advance(sup.round(QarJdbc.uuid(j, "round_id")), Command.AI_TIMEOUT, skipReason)
        }
    }

    /** 검토가 아직 이 라운드의 AI_REVIEWING 이면 AI_DONE / AI_TIMEOUT 명령 */
    private fun advance(round: Map<String, Any?>, cmd: Command, skipReason: String?) {
        val review = sup.review(QarJdbc.uuid(round, "review_id"), false)
        if (QarJdbc.enumOf<ReviewStatus>(review, "status") != ReviewStatus.AI_REVIEWING ||
            QarJdbc.integer(review, "current_round") != QarJdbc.integer(round, "round_no")) {
            log.info("AI 결과 반영 생략 — 검토 상태 {} round {}", review["status"], round["round_no"])
            return
        }
        engine.handle(QarJdbc.uuid(review, "id")!!, cmd, null, WorkflowEngine.Input(null, null, skipReason))
    }

    /** deadline_at 지난 작업 → TIMEOUT + AI_TIMEOUT (워커 정지 대비, TC-QAR-015) */
    fun scanTimeouts(): Int {
        val expired: List<UUID> = qar.jdbc().queryForList("""
                SELECT id FROM qar.ai_review_job WHERE status IN ('QUEUED','RUNNING') AND deadline_at < ?
                 ORDER BY deadline_at""".trimIndent(), UUID::class.java, QarJdbc.ts(sup.now()))
        for (id in expired) {
            finishSkipped(id, "TIMEOUT", "TIMEOUT", "DEADLINE_EXCEEDED")
        }
        return expired.size
    }

    // ------------------------------------------------------------------ 요청 · 인용 검증 문맥

    internal fun request(round: Map<String, Any?>, content: RevisionContent): AtomAiCorePort.Request {
        val sections = mutableListOf<AtomAiCorePort.SectionIn>()
        for (s in content.sections) {
            val blocks = mutableListOf<AtomAiCorePort.BlockIn>()
            for (b in s.blocks) {
                val text = b.text   // 다른 모듈 property 라 smart cast 불가 → 지역 변수(같은 판정)
                if (text != null && !text.isBlankJava()) {
                    blocks.add(AtomAiCorePort.BlockIn(b.blockId, text))
                }
            }
            sections.add(AtomAiCorePort.SectionIn(s.sectionKey, blocks))
        }
        // Java 판 content.revision().reportType() — revision 이 null 이면 같은 NPE
        return AtomAiCorePort.Request(QarJdbc.uuid(round, "id"), content.revision!!.reportType, "ko", sections,
            facts(content), CHECKS)
    }

    private fun guardContext(content: RevisionContent, request: AtomAiCorePort.Request): CitationGuard.Context {
        // Java 판 HashMap · HashSet 은 null 키(blockId)를 그대로 담았다 → 키 형을 nullable 로 넓힘(CitationGuard.Context 도)
        val texts = hashMapOf<UUID?, String?>()
        content.sections.forEach { s -> s.blocks.forEach { b -> texts[b.blockId] = b.text } }
        // Java 판 content.revision().revisionId() — revision 이 null 이면 같은 NPE
        val anchors: Optional<AnchorSet> = sup.anchors(content.revision!!.revisionId)
        val anchorIds: Set<UUID?>? = anchors.map<Set<UUID?>> { a ->
            val ids = hashSetOf<UUID?>()
            a.anchors.forEach { x -> ids.add(x.blockId) }
            ids
        }.orElse(null)
        return CitationGuard.Context(texts, anchorIds, request.facts)
    }

    // ------------------------------------------------------------------ 조회 · 채택/기각

    @Transactional(readOnly = true)
    fun visibleFindings(roundId: UUID?): List<Map<String, Any?>> {
        val round = sup.round(roundId)
        sup.reviewOfRound(round, "qar:suggestion:read")
        val out = mutableListOf<Map<String, Any?>>()
        for (f in qar.jdbc().queryForList("""
                SELECT * FROM qar.ai_finding WHERE round_id = ? AND guard_passed ORDER BY created_at, id""".trimIndent(),
            roundId)) {
            out.add(view(f))
        }
        return out
    }

    internal fun view(f: Map<String, Any?>): Map<String, Any?> {
        val v = mutableMapOf<String, Any?>()
        v["id"] = f["id"]
        v["category"] = f["category"]
        v["severitySuggested"] = f["severity_suggested"]
        v["statement"] = f["statement"]
        v["citations"] = QarJdbc.tree(f["citations"])
        v["model"] = f["model"]
        v["status"] = "SUGGESTED"
        v["decision"] = f["decision"]
        v["dismissReason"] = f["dismiss_reason"]
        v["adoptedCommentId"] = f["adopted_comment_id"]
        return v
    }

    @Transactional
    fun decide(findingId: UUID?, decision: String?, reason: String?, severityOverride: String?): Map<String, Any?> {
        val f = qar.lock("ai_finding", findingId)
        if (f["guard_passed"] != true) {
            throw DomainException(QarCodes.NOT_FOUND, "AI 제안 없음: $findingId").with("reason", "QAR_AI_NOT_VISIBLE")
        }
        if (f["decision"] != null) {
            throw DomainException(QarCodes.AI_DECIDED, "이미 결정된 AI 제안입니다: " + f["decision"])
        }
        val round = sup.round(QarJdbc.uuid(f, "round_id"))
        val review = sup.reviewFor(QarJdbc.uuid(round, "review_id"), "qar:suggestion:decide", true)
        if (QarJdbc.enumOf<ReviewStatus>(review, "status") != ReviewStatus.QA_REVIEWING ||
            QarJdbc.integer(review, "current_round") != QarJdbc.integer(round, "round_no")) {
            throw DomainException(QarCodes.STATE, "AI 제안은 현재 라운드 QA 검토 중에만 결정합니다")
        }
        val actor = sup.actorId()
        if (actor != checklist.activeAssignee(QarJdbc.uuid(round, "id"), "QA_REVIEW")) {
            throw DomainException(QarCodes.NOT_ASSIGNEE, "이 라운드 QA 담당자만 AI 제안을 결정합니다")
        }
        var commentId: UUID? = null
        if ("ADOPTED" == decision) {
            val anchor = anchorFromCitations(QarJdbc.tree(f["citations"]), round)
            val sev = severityOverride ?: QarJdbc.str(f, "severity_suggested")
            // Java Map.getOrDefault 와 같음(값은 null 이 없다)
            val code = ISSUE_BY_CATEGORY[QarJdbc.str(f, "category")] ?: "QI-AI"
            val body = "[AI 제안 채택] " + f["statement"]
            val c: Map<String, Any?> = try {
                comments.insert(round, CommentService.NewComment(sev, code, anchor, body), actor, findingId)
            } catch (e: DomainException) {
                if (QarCodes.ANCHOR_INVALID != e.code()) {
                    throw e
                }
                // 인용문이 공백만 다른 경우(CitationGuard 는 정규화 비교) → 블록 앵커로 낮춘다
                val blockAnchor = LinkedHashMap(anchor)
                blockAnchor["type"] = "BLOCK"
                comments.insert(round, CommentService.NewComment(sev, code, blockAnchor, body), actor, findingId)
            }
            commentId = c["id"] as UUID?
            qar.jdbc().update("""
                    UPDATE qar.ai_finding SET decision = 'ADOPTED', adopted_comment_id = ?, decided_by = ?, decided_at = now()
                     WHERE id = ?""".trimIndent(), commentId, actor, findingId)
        } else if ("DISMISSED" == decision) {
            if (reason == null || !DISMISS_REASONS.contains(reason)) {
                throw DomainException(QarCodes.DISMISS_REASON_REQUIRED,
                    "기각 사유(FALSE_POSITIVE · NOT_IMPORTANT · ALREADY_FIXED)가 필요합니다")
                    .with("reason", "QAR_DISMISS_REASON_REQUIRED")
            }
            qar.jdbc().update("""
                    UPDATE qar.ai_finding SET decision = 'DISMISSED', dismiss_reason = ?, decided_by = ?, decided_at = now()
                     WHERE id = ?""".trimIndent(), reason, actor, findingId)
        } else {
            throw DomainException(QarCodes.INVALID, "decision 은 ADOPTED · DISMISSED")
        }
        outbox.publish(QarEvents.AiFindingDecided(findingId, QarJdbc.uuid(round, "id"), decision,
            if ("DISMISSED" == decision) reason else null, QarJdbc.str(f, "category"), QarJdbc.str(f, "model"),
            QarJdbc.str(f, "prompt_hash")))
        sup.audit().append("QAR", AuditLog.Action.UPDATE, "AiFinding", findingId, null,
            if (commentId == null) mapOf("decision" to decision, "reason" to reason)
            else mapOf("decision" to decision, "commentId" to commentId))
        return view(qar.get("ai_finding", findingId))
    }

    private fun anchorFromCitations(cites: JsonNode?, round: Map<String, Any?>): Map<String, Any?> {
        for (c in cites!!) {
            if ("report".equals(c.path("kind").asText(), ignoreCase = true) && c.hasNonNull("blockId")) {
                val a = mutableMapOf<String, Any?>()
                a["type"] = "TEXT_RANGE"
                a["revisionId"] = round["revision_id"]
                a["blockId"] = c.path("blockId").asText()
                a["quote"] = c.path("quote").asText()
                return a
            }
        }
        throw DomainException(QarCodes.ANCHOR_INVALID, "AI 제안에 보고서 인용이 없습니다")
    }

    companion object {
        private val log = LoggerFactory.getLogger(AiReviewService::class.java)
        private val ISSUE_BY_CATEGORY: Map<String, String> = mapOf("NUM_MISMATCH" to "QI-NUM", "MISSING_EVIDENCE" to
            "QI-EVIDENCE", "LOGIC_GAP" to "QI-LOGIC", "RISKY_PHRASE" to "QI-STYLE", "MISSING_SECTION" to "QI-SCOPE")
        private val DISMISS_REASONS: Set<String> = setOf("FALSE_POSITIVE", "NOT_IMPORTANT", "ALREADY_FIXED")
        internal val CHECKS: List<String> = listOf("NUM_MISMATCH", "MISSING_EVIDENCE", "LOGIC_GAP", "RISKY_PHRASE",
            "MISSING_SECTION")

        /** 근거 데이터(토큰 상한 고려해 물량표 · 등급 · 결함 요약만) */
        internal fun facts(content: RevisionContent): ObjectNode {
            val f = QarJdbc.MAPPER.createObjectNode()
            val q = f.putArray("quantityTable")
            val rc = ReviewContext(content, null, ReviewContext.ExternalEvidence.NONE)
            for (r in rc.quantityRows()) {
                val n = q.addObject()
                n.put("buildingCode", r.buildingCode)
                n.put("floorCode", r.floorCode)
                n.put("memberType", r.memberType)
                n.put("defectType", r.defectType)
                n.put("count", ReviewContext.num(r.count))
                n.put("lengthM", ReviewContext.num(r.lengthM))
                n.put("areaM2", ReviewContext.num(r.areaM2))
            }
            val g = f.putObject("grade")
            val grade = content.grade
            if (grade != null) {
                g.put("computed", grade.computedGrade)
                g.put("final", grade.finalGrade)
            }
            val d = f.putArray("defects")
            for (x in content.defects) {
                val n = d.addObject()
                n.put("id", x.id)
                n.put("floorCode", x.floorCode)
                n.put("memberType", x.memberType)
                n.put("defectType", x.defectType)
                n.put("widthMm", x.widthMm)
                n.put("lengthM", x.lengthM)
            }
            return f
        }

        private fun severity(s: String?): String =
            if (s != null && setOf("CRITICAL", "MAJOR", "MINOR", "INFO").contains(s)) s else "MINOR"
    }
}
