package com.atomeng.erp.qar.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.common.identity.Role
import com.atomeng.erp.qar.adapter.out.persistence.QarJdbc
import com.atomeng.erp.qar.api.QarEvents
import com.atomeng.erp.qar.application.port.QarEvidencePort
import com.atomeng.erp.qar.domain.Command
import com.atomeng.erp.qar.domain.QarCodes
import com.atomeng.erp.qar.domain.ReviewStatus
import com.atomeng.erp.qar.domain.TransitionTable
import com.atomeng.erp.qar.domain.TransitionTable.Effect
import com.atomeng.erp.qar.domain.TransitionTable.Guard
import com.atomeng.erp.qar.domain.jblank
import com.atomeng.erp.qar.domain.jstrip
import com.atomeng.erp.rpt.api.RptRevisionQuery.RevisionInfo
import java.util.Optional
import java.util.TreeMap
import java.util.UUID
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 워크플로우 엔진 (설계 B7.1 · 07-IMPL Step 2). 모든 전이는 한 트랜잭션에서
 * 검토 행 잠금(FOR UPDATE) → 낙관적 잠금(If-Match version, 불일치 409 QAR_VERSION) → 전이 표 조회(없으면 409 QAR_STATE) →
 * 가드 전부 평가(첫 실패에서 멈추지 않고 사유 목록 409, TC-QAR-001) → 상태 변경 → 효과 → core.audit_log + core.outbox_event
 * (NFR-QAR-04). 효과 AUTO_START_AI 는 같은 트랜잭션에서 AI_START(AUTO)를 이어 실행한다.
 */
@Service
class WorkflowEngine(
    private val sup: ReviewSupport,
    private val reviews: ReviewService,
    private val autochecks: AutoCheckService,
    private val checklist: ChecklistService,
    private val comments: CommentService,
    private val assignments: AssignmentService,
    private val rules: QarRuleSetService,
    private val evidence: QarEvidencePort,
    private val outbox: OutboxPublisher,
    private val props: QarProperties,
) {

    /** 명령 입력 — rejectSummary(반려 요약, 비우면 미해결 코멘트로 자동 생성) · requestedBy(AI_START AUTO/MANUAL) · skipReason */
    @JvmRecord
    data class Input(val rejectSummary: String?, val requestedBy: String?, val skipReason: String?) {
        companion object {
            @JvmField
            val NONE: Input = Input(null, null, null)
        }
    }

    @JvmRecord
    data class Violation(val code: String, val message: String, val refs: List<Any?>)

    private val qar: QarJdbc = sup.jdbc()

    @Transactional
    fun handle(reviewId: UUID, cmd: Command, expectedVersion: Long?, `in`: Input?): Map<String, Any?> {
        val review = sup.review(reviewId, true)
        sup.access().requireProject(permission(cmd), QarJdbc.uuid(review, "project_id"))
        if (expectedVersion != null && expectedVersion != QarJdbc.version(review)) {
            throw DomainException(QarCodes.VERSION, "다른 사용자가 먼저 처리했습니다(요청 v%d, 현재 v%d)"
                .format(expectedVersion, QarJdbc.version(review))).with("reason", "QAR_VERSION")
                .with("currentVersion", QarJdbc.version(review))
        }
        apply(review, cmd, `in` ?: Input.NONE)
        return reviews.view(reviewId)
    }

    private fun apply(review: Map<String, Any?>, cmd: Command, input: Input) {
        val from = ReviewStatus.valueOf(QarJdbc.str(review, "status")!!)
        val t = TransitionTable.find(from, cmd).orElseThrow {
            DomainException(QarCodes.STATE, "현재 상태(%s)에서 할 수 없는 명령: %s".format(from, cmd)).with("reason", "QAR_STATE")
                .with("status", from.name).with("command", cmd.name)
        }
        if (from == ReviewStatus.PENDING_APPROVAL && sup.access().roles().isNotEmpty() && !sup.access().has(Role.PM)) {
            throw DomainException(QarCodes.NOT_ASSIGNEE, "최종 승인 단계 결정은 책임기술자(PM)만 합니다")
        }
        val ctx = Ctx(review, sup.currentRound(review), input, cmd)
        val violations = ArrayList<Violation>()
        for (g in t.guards) {
            check(g, ctx).ifPresent { violations.add(it) }
        }
        if (violations.isNotEmpty()) {
            val list = violations.map { v ->
                val m = LinkedHashMap<String, Any?>()
                m["code"] = v.code
                m["message"] = v.message
                m["refs"] = v.refs
                m
            }
            throw DomainException(QarCodes.GUARD_FAILED, "가드 실패 %d건: %s".format(violations.size,
                violations.map { it.code })).with("violations", list)
                .with("command", cmd.name)
        }
        val reviewId = QarJdbc.uuid(review, "id")
        qar.jdbc().update("UPDATE qar.review SET status = ?, version = version + 1, updated_at = now(), updated_by = ? " +
            "WHERE id = ?", t.to.name, sup.actorId(), reviewId)
        var chainAi = false
        for (e in t.effects) {
            // Java `chainAi |= effect(e, ctx)` — 모든 효과를 실행(단락 평가 없음)
            if (effect(e, ctx)) {
                chainAi = true
            }
        }
        val before = LinkedHashMap<String, Any?>()
        before["status"] = from.name
        before["cmd"] = cmd.name
        val after = LinkedHashMap<String, Any?>()
        after["status"] = t.to.name
        after["round"] = qar.get("review", reviewId)["current_round"]
        if (ctx.summary != null) {
            after["rejectSummary"] = ctx.summary
        }
        sup.audit().append("QAR", if (cmd == Command.APPROVE) AuditLog.Action.APPROVE else AuditLog.Action.UPDATE, "Review",
            reviewId, before, after)
        if (chainAi && props.ai.autoStart) {
            apply(qar.get("review", reviewId), Command.AI_START, Input(null, "AUTO", null))
        }
    }

    // ------------------------------------------------------------------ 가드

    /** 가드 평가 문맥(지연 조회) */
    private inner class Ctx(
        val review: Map<String, Any?>,
        val round: Map<String, Any?>,
        val input: Input,
        val cmd: Command,
    ) {
        private var infoCache: RevisionInfo? = null
        private var currentCache: RevisionInfo? = null
        var summary: String? = null

        fun roundId(): UUID? = QarJdbc.uuid(round, "id")

        fun info(): RevisionInfo {
            val cached = infoCache
            if (cached != null) {
                return cached
            }
            val loaded = sup.revision(QarJdbc.uuid(round, "revision_id"))
            infoCache = loaded
            return loaded
        }

        fun current(): RevisionInfo {
            val cached = currentCache
            if (cached != null) {
                return cached
            }
            // Java 와 같이 orElse 인자(info())는 먼저 평가된다
            val loaded: RevisionInfo = sup.currentRevision(QarJdbc.uuid(review, "report_id")).orElse(info())
            currentCache = loaded
            return loaded
        }

        fun reportType(): String? = QarJdbc.str(review, "report_type")
    }

    private fun check(g: Guard, c: Ctx): Optional<Violation> {
        val actor = sup.actorId()
        return when (g) {
            Guard.REVISION_LOCKED -> {
                val i = c.info()
                if ("IN_REVIEW" != i.status) {
                    v("QAR_REVISION_NOT_LOCKED", "RPT 리비전이 검토 요청(IN_REVIEW · 편집 잠금) 상태가 아닙니다: " +
                        i.status, i.revisionId)
                } else if (!i.renderFresh || i.renderedPdfSha256 == null) {
                    v("QAR_RENDER_STALE", "현재 본문으로 렌더된 PDF 가 없습니다", i.revisionId)
                } else {
                    Optional.empty()
                }
            }
            Guard.AUTOCHECK_FRESH -> {
                val run = autochecks.latestRun(c.roundId())
                if (run.isEmpty) {
                    v("QAR_AUTOCHECK_MISSING", "AUTO-CHECK 를 먼저 실행하세요", c.roundId())
                } else {
                    val expectVersion: String? = rules.ruleSetAsOf(sup.today()).version
                    // Java 와 같이 equals 호출(contentHash · version 이 null 이면 NPE)
                    if (!c.info().contentHash.equals(QarJdbc.str(run.get(), "content_hash")) ||
                        !expectVersion!!.equals(QarJdbc.str(run.get(), "rule_version"))) {
                        v("QAR_AUTOCHECK_STALE", "본문 또는 유효 규칙 세트(" + expectVersion +
                            ")가 마지막 AUTO-CHECK 이후 바뀌었습니다 — 다시 실행하세요", run.get()["id"])
                    } else {
                        Optional.empty()
                    }
                }
            }
            Guard.NO_BLOCKING -> {
                val blocking = autochecks.blockingOfLatest(c.roundId())
                if (blocking.isEmpty()) {
                    Optional.empty()
                } else {
                    Optional.of(Violation("QAR_BLOCKING_EXISTS", "BLOCKING 자동검사 결과 %d건(waiver 불가, BR-QAR-001)"
                        .format(blocking.size), blocking.toList()))
                }
            }
            Guard.CHECKLIST_SELF_COMPLETE, Guard.CHECKLIST_QA_COMPLETE -> {
                val s = if (g == Guard.CHECKLIST_SELF_COMPLETE) ChecklistService.Stage.SELF else ChecklistService.Stage.QA
                val missing = checklist.missing(c.roundId(), checklist.template(c.round, c.reportType()).id, s)
                if (missing.isEmpty()) {
                    Optional.empty()
                } else {
                    Optional.of(Violation("QAR_CHECKLIST_INCOMPLETE",
                        s.toString() + " 체크리스트 미응답 문항 %d건".format(missing.size), missing.toList()))
                }
            }
            Guard.NO_OPEN_SEVERE -> {
                val open = comments.open(c.roundId(), SEVERE)
                if (open.isEmpty()) {
                    Optional.empty()
                } else {
                    Optional.of(Violation("QAR_OPEN_SEVERE_COMMENTS", "미해결 CRITICAL · MAJOR 코멘트 %d건".format(open.size),
                        open.map { m -> m["id"] }))
                }
            }
            Guard.ACTOR_IS_QA_ASSIGNEE -> {
                val assignee = checklist.activeAssignee(c.roundId(), "QA_REVIEW")
                if (actor == assignee) {
                    Optional.empty()
                } else {
                    v("QAR_NOT_ASSIGNEE", "이 라운드 QA 담당자만 결정할 수 있습니다", assignee)
                }
            }
            Guard.SOD_APPROVER -> {
                if (assignments.qaAssignees(c.roundId()).contains(actor)) {
                    v("QAR_SOD_VIOLATION", "QA 검토자는 최종 승인자가 될 수 없습니다(BR-QAR-002)", actor)
                } else {
                    // 보안 검토 2026-10-19 QAR-01: 최종 승인자 ≠ 작성자 · 섹션 편집자 · 제출자 · 등급 결정자(3자 분리)
                    val role = if (c.cmd == Command.APPROVE) sup.authorRole(c.review, c.round, actor, true) else null
                    if (role == null) {
                        Optional.empty()
                    } else {
                        v("QAR_SOD_VIOLATION", "작성 · 편집 · 제출 · 등급 결정에 참여한 사람은 최종 승인자가 될 수 없습니다(" +
                            role + ")", actor)
                    }
                }
            }
            Guard.QUALIFICATION_VALID ->
                if (evidence.approverQualification(actor, QarJdbc.uuid(c.review, "project_id"), sup.today()) ==
                    QarEvidencePort.Qualification.INVALID) {
                    v("QAR_QUALIFICATION_INVALID", "책임기술자 자격이 유효하지 않습니다(" + sup.today() + " 기준)", actor)
                } else {
                    Optional.empty()
                }
            Guard.REVISION_UNCHANGED -> {
                val i = c.info()
                if ("IN_REVIEW" == i.status && i.contentHash.equals(QarJdbc.str(c.round, "content_hash"))) {
                    Optional.empty()
                } else {
                    v("QAR_REVISION_CHANGED", "제출 후 RPT 리비전 상태 · 본문이 바뀌었습니다: " + i.status, i.revisionId)
                }
            }
            Guard.HAS_REJECT_SUMMARY -> {
                c.summary = rejectSummary(c)
                if (c.summary == null) {
                    v("QAR_REJECT_SUMMARY_REQUIRED", "반려 사유(요약)가 필요합니다", c.roundId())
                } else {
                    Optional.empty()
                }
            }
            Guard.REVISION_CHANGED -> {
                val cur = c.current()
                // Java 판 cur.revisionId().equals(..) · cur.contentHash().equals(..) — null 이면 NPE. 같은 동작으로 !!
                val changed = !cur.revisionId!!.equals(QarJdbc.uuid(c.round, "revision_id")) ||
                    !cur.contentHash!!.equals(QarJdbc.str(c.round, "content_hash"))
                if (changed) {
                    Optional.empty()
                } else {
                    v("QAR_REVISION_NOT_CHANGED", "반려 후 RPT 본문이 수정되지 않았습니다", cur.revisionId)
                }
            }
            Guard.CORRECTION_REVISION_EXISTS ->
                if (c.current().revNo > QarJdbc.integer(c.round, "rev_no")) {
                    Optional.empty()
                } else {
                    v("QAR_NO_CORRECTION_REVISION", "정정본(새 Rev) 이 없습니다", QarJdbc.uuid(c.review, "report_id"))
                }
        }
    }

    /** 반려 요약: 입력값 또는 미해결 코멘트 심각도 · 유형별 묶음(FR-QAR-012) */
    private fun rejectSummary(c: Ctx): String? {
        val given = c.input.rejectSummary
        if (given != null && !given.jblank()) {
            return given.jstrip()
        }
        val open = comments.open(c.roundId(), null)
        if (open.isEmpty()) {
            return null
        }
        // Java TreeMap 과 같이 null 키는 NPE(심각도 · 유형은 DB NOT NULL)
        val bySev = TreeMap<String, MutableMap<String, Int>>()
        for (o in open) {
            bySev.computeIfAbsent(QarJdbc.str(o, "severity")!!) { TreeMap() }
                .merge(QarJdbc.str(o, "issue_code")!!, 1) { a, b -> a + b }
        }
        val sb = StringBuilder("미해결 코멘트 " + open.size + "건 — ")
        for (sev in listOf("CRITICAL", "MAJOR", "MINOR", "INFO")) {
            val codes = bySev[sev]
            if (codes != null) {
                sb.append(sev).append(' ').append(codes.values.sum())
                    .append("건").append(codes).append("; ")
            }
        }
        return sb.toString().jstrip()
    }

    // ------------------------------------------------------------------ 효과

    /** @return true 면 AI_START(AUTO) 를 이어서 실행 */
    private fun effect(e: Effect, c: Ctx): Boolean {
        val reviewId = QarJdbc.uuid(c.review, "id")
        val roundId = c.roundId()
        when (e) {
            Effect.FREEZE_ROUND -> {
                val i = c.info()
                val versions = rules.versionsFor(mapOf(), c.reportType(), sup.today())
                qar.jdbc().update("""
                        UPDATE qar.review_round SET rev_no = ?, snapshot_ver = ?, pdf_sha256 = ?, content_hash = ?,
                               rule_versions = ?::jsonb, submitted_at = ?, submitted_by = ? WHERE id = ?""".trimIndent(),
                    i.revNo, i.snapshotVer, i.renderedPdfSha256, i.contentHash, QarJdbc.json(versions),
                    QarJdbc.ts(sup.now()), sup.actorId(), roundId)
            }
            Effect.PUBLISH_SUBMITTED -> {
                val r = sup.round(roundId)
                val versions = LinkedHashMap<String, String>()
                QarJdbc.map(r["rule_versions"])!!.forEach { (k, v) -> versions[k] = v.toString() }
                outbox.publish(QarEvents.ReviewSubmitted(reviewId, QarJdbc.uuid(c.review, "report_id"),
                    QarJdbc.integer(r, "round_no"), QarJdbc.uuid(r, "revision_id"), QarJdbc.str(r, "pdf_sha256"),
                    versions))
            }
            Effect.AUTO_START_AI -> return true
            Effect.REQUEST_AI -> {
                val by = if ("AUTO" == c.input.requestedBy) "AUTO" else "MANUAL"
                qar.jdbc().update("""
                        INSERT INTO qar.ai_review_job(id, round_id, status, requested_by, deadline_at)
                        VALUES (?, ?, 'QUEUED', ?, ?)""".trimIndent(), UuidV7.next(), roundId, by,
                    QarJdbc.ts(sup.now().plus(props.ai.deadline)))
                qar.jdbc().update("UPDATE qar.review_round SET ai_status = 'RUNNING', ai_skip_reason = NULL WHERE id = ?",
                    roundId)
            }
            Effect.MARK_AI_DONE -> qar.jdbc().update("UPDATE qar.review_round SET ai_status = 'DONE' WHERE id = ?", roundId)
            Effect.MARK_AI_SKIPPED -> qar.jdbc().update(
                "UPDATE qar.review_round SET ai_status = 'SKIPPED', ai_skip_reason = ? WHERE id = ?",
                c.input.skipReason ?: "TIMEOUT", roundId)
            Effect.ASSIGN_QA -> assignments.autoAssign(c.review, sup.round(roundId), "QA_REVIEW",
                reviews.slaHours(c.review, "QA_REVIEW"))
            Effect.COMPLETE_QA_ASSIGNMENT -> qar.jdbc().update("""
                    UPDATE qar.review_assignment SET completed_at = now(), decision = ?
                     WHERE round_id = ? AND step_code = 'QA_REVIEW' AND completed_at IS NULL""".trimIndent(),
                if (c.cmd == Command.PASS) "PASS" else "REJECT", roundId)
            Effect.CLOSE_ROUND_REJECTED -> qar.jdbc().update("""
                    UPDATE qar.review_round SET closed_at = now(), outcome = 'REJECTED', reject_summary = ? WHERE id = ?""".trimIndent(),
                c.summary, roundId)
            Effect.PUBLISH_REJECTED -> {
                val openCounts = TreeMap<String, Int>()
                comments.open(roundId, null).forEach { o -> openCounts.merge(QarJdbc.str(o, "severity")!!, 1) { a, b -> a + b } }
                val step = if (ReviewStatus.valueOf(QarJdbc.str(c.review, "status")!!) == ReviewStatus.PENDING_APPROVAL) {
                    "FINAL_APPROVAL"
                } else {
                    "QA_REVIEW"
                }
                outbox.publish(QarEvents.ReviewRejected(reviewId, QarJdbc.uuid(c.round, "revision_id"), sup.actorId(),
                    c.summary, QarJdbc.integer(c.round, "round_no"), step, c.summary, openCounts))
            }
            Effect.CLOSE_ROUND_APPROVED -> {
                qar.jdbc().update("UPDATE qar.review_round SET closed_at = now(), outcome = 'APPROVED' WHERE id = ?",
                    roundId)
                qar.jdbc().update("UPDATE qar.review SET approved_at = ?, approved_by = ? WHERE id = ?",
                    QarJdbc.ts(sup.now()), sup.actorId(), reviewId)
            }
            Effect.PUBLISH_APPROVED -> {
                val waivers: List<UUID> = qar.jdbc().queryForList("""
                        SELECT w.id FROM qar.waiver w JOIN qar.autocheck_result r ON r.id = w.autocheck_result_id
                         WHERE r.round_id = ? AND w.status = 'GRANTED' ORDER BY w.created_at, w.id""".trimIndent(),
                    UUID::class.java, roundId)
                outbox.publish(QarEvents.ReviewApproved(reviewId, QarJdbc.uuid(c.round, "revision_id"), sup.actorId(),
                    "QAR 최종 승인(라운드 " + c.round["round_no"] + ")", QarJdbc.integer(c.round, "round_no"),
                    sup.actorId(), waivers, QarJdbc.str(c.round, "pdf_sha256")))
            }
            Effect.NEW_ROUND -> {
                val cur = c.current()
                val next = QarJdbc.integer(c.review, "current_round") + 1
                reviews.insertRound(reviewId, next, cur, c.cmd.name)
                qar.jdbc().update("UPDATE qar.review SET current_round = ? WHERE id = ?", next, reviewId)
            }
            Effect.CARRY_OVER_OPEN_COMMENTS -> {
                val newRound = sup.currentRound(qar.get("review", reviewId))
                val n = comments.carryOver(roundId, newRound)
                log.info("미해결 코멘트 {}건 이월 review={} round={}", n, reviewId, newRound["round_no"])
            }
            Effect.ESCALATE_IF_ROUND_LIMIT -> {
                val roundNo = QarJdbc.integer(qar.get("review", reviewId), "current_round")
                if (roundNo > ROUND_LIMIT) {
                    outbox.publish(QarEvents.ReviewEscalated(reviewId, "ROUND_LIMIT", roundNo))
                }
            }
            Effect.NOTIFY_AUTHOR -> log.info("작성자 알림(알림 서비스 미연동) review={} cmd={}", reviewId, c.cmd)
        }
        return false
    }

    companion object {
        private val log = LoggerFactory.getLogger(WorkflowEngine::class.java)
        private val SEVERE: Set<String> = setOf("CRITICAL", "MAJOR")
        const val ROUND_LIMIT = 3

        internal fun permission(cmd: Command): String = when (cmd) {
            Command.SUBMIT, Command.RESUBMIT_PREP, Command.REOPEN_FOR_CORRECTION -> "qar:author:update"
            Command.AI_START, Command.AI_DONE, Command.AI_TIMEOUT -> "qar:ai-job:run"
            Command.PASS, Command.REJECT -> "qar:decision:update"
            Command.APPROVE -> "qar:approval:approve"
        }

        private fun v(code: String, message: String, ref: Any?): Optional<Violation> {
            val refs = ArrayList<Any?>()
            if (ref != null) {
                refs.add(ref)
            }
            return Optional.of(Violation(code, message, refs))
        }
    }
}
