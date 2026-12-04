package com.atomeng.erp.qar.adapter.`in`.web

import com.atomeng.common.core.error.DomainException
import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.common.web.http.IfMatch
import com.atomeng.erp.qar.application.AiReviewService
import com.atomeng.erp.qar.application.AnchorService
import com.atomeng.erp.qar.application.AssignmentService
import com.atomeng.erp.qar.application.AutoCheckService
import com.atomeng.erp.qar.application.ChecklistService
import com.atomeng.erp.qar.application.CommentService
import com.atomeng.erp.qar.application.ReviewService
import com.atomeng.erp.qar.application.WaiverService
import com.atomeng.erp.qar.application.WorkflowEngine
import com.atomeng.erp.qar.domain.Command
import com.atomeng.erp.qar.domain.CommentStatus.ReplyAction
import com.atomeng.erp.qar.domain.QarCodes
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import java.net.URI
import java.util.UUID
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

/**
 * /api/v1/qar (설계 07 B4). 권한: 8.2 표 qar:review:read + 세부 권한(V0024) author · answer · thread · remark ·
 * decision · approval · waiver · assignment · suggestion · ai-job. 프로젝트 범위(◐)는 서비스가 검토 → 프로젝트로 확인.
 * 상태 전이 명령은 검토 ETag "v{n}" 를 If-Match 로 받는다(불일치 409 QAR_VERSION, TC-QAR-012).
 * Kotlin 전환: 요청 record 의 검증 제약은 Java record 처럼 필드에 붙도록 `@field:` 로 둔다(Bean Validation 이 필드를 본다).
 */
@RestController
@RequestMapping("/api/v1/qar")
internal class QarController(
    private val reviews: ReviewService,
    private val engine: WorkflowEngine,
    private val autochecks: AutoCheckService,
    private val checklist: ChecklistService,
    private val assignments: AssignmentService,
    private val comments: CommentService,
    private val anchors: AnchorService,
    private val ai: AiReviewService,
    private val waivers: WaiverService,
) {

    @JvmRecord
    data class CreateReviewRequest(@field:NotNull val revisionId: UUID?)

    @JvmRecord
    data class DecisionRequest(@field:NotBlank val decision: String?, @field:Size(max = 4000) val rejectSummary: String?)

    @JvmRecord
    data class AnswerRequest(
        @field:NotBlank val stage: String?,
        @field:NotBlank val answer: String?,
        @field:Size(max = 2000) val note: String?,
    )

    @JvmRecord
    data class AssignRequest(@field:NotBlank val stepCode: String?, @field:NotNull val assigneeId: UUID?)

    @JvmRecord
    data class CommentRequest(
        @field:NotBlank val severity: String?,
        @field:NotBlank val issueCode: String?,
        @field:NotNull val anchor: Map<String, Any?>?,
        @field:NotBlank @field:Size(max = 4000) val body: String?,
    )

    @JvmRecord
    data class ReplyRequest(@field:NotBlank val action: String?, @field:Size(max = 4000) val body: String?)

    @JvmRecord
    data class AiDecisionRequest(@field:NotBlank val decision: String?, val reason: String?, val severity: String?)

    @JvmRecord
    data class WaiverRequest(@field:NotBlank @field:Size(max = 2000) val reason: String?)

    // ------------------------------------------------------------------ 검토 · 전이

    @PostMapping("/reviews")
    @RequirePermission(value = "qar:author:create", scopeCheckedInService = true)
    fun create(@Valid @RequestBody r: CreateReviewRequest): ResponseEntity<Map<String, Any?>> {
        val v = reviews.create(r.revisionId)
        return ResponseEntity.created(URI.create("/api/v1/qar/reviews/" + v["id"]))
            .eTag(IfMatch.etagOf((v["version"] as Number).toLong())).body(v)
    }

    /** 보고서로 검토 찾기(보고서당 1건) — 범위는 서비스(get 과 같은 검사) */
    @GetMapping("/reviews")
    @RequirePermission(value = "qar:review:read", scopeCheckedInService = true)
    fun byReport(@RequestParam reportId: UUID): List<Map<String, Any?>> = reviews.findByReport(reportId)

    @GetMapping("/reviews/{id}")
    @RequirePermission(value = "qar:review:read", scopeCheckedInService = true)
    fun get(@PathVariable id: UUID): ResponseEntity<Map<String, Any?>> = withEtag(reviews.get(id))

    @PostMapping("/reviews/{id}/autocheck-runs")
    @RequirePermission(value = "qar:author:update", scopeCheckedInService = true)
    fun autocheck(@PathVariable id: UUID): ResponseEntity<Map<String, Any?>> =
        ResponseEntity.status(HttpStatus.CREATED).body(autochecks.run(id))

    @PostMapping("/reviews/{id}/submit")
    @RequirePermission(value = "qar:author:update", scopeCheckedInService = true)
    fun submit(@PathVariable id: UUID,
               @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) ifMatch: String?): ResponseEntity<Map<String, Any?>> =
        withEtag(engine.handle(id, Command.SUBMIT, IfMatch.require(ifMatch), WorkflowEngine.Input.NONE))

    /** BR-QAR-010 AI_START — 제출 후 AI 검토 수동 실행 */
    @PostMapping("/reviews/{id}/ai-start")
    @RequirePermission("qar:ai-job:run")
    fun aiStart(@PathVariable id: UUID,
                @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) ifMatch: String?): ResponseEntity<Map<String, Any?>> =
        withEtag(engine.handle(id, Command.AI_START, IfMatch.require(ifMatch),
            WorkflowEngine.Input(null, "MANUAL", null)))

    @PostMapping("/reviews/{id}/approve")
    @RequirePermission(value = "qar:approval:approve", scopeCheckedInService = true)
    fun approve(@PathVariable id: UUID,
                @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) ifMatch: String?): ResponseEntity<Map<String, Any?>> =
        withEtag(engine.handle(id, Command.APPROVE, IfMatch.require(ifMatch), WorkflowEngine.Input.NONE))

    /** RESUBMIT_PREP — 반려 후 수정본으로 새 라운드(미해결 코멘트 이월) */
    @PostMapping("/reviews/{id}/resubmit")
    @RequirePermission(value = "qar:author:update", scopeCheckedInService = true)
    fun resubmit(@PathVariable id: UUID,
                 @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) ifMatch: String?): ResponseEntity<Map<String, Any?>> =
        withEtag(engine.handle(id, Command.RESUBMIT_PREP, IfMatch.require(ifMatch), WorkflowEngine.Input.NONE))

    /** BR-QAR-010 REOPEN_FOR_CORRECTION — 정정본(RPT Rev.N) 재검토: APPROVED → SELF_CHECK */
    @PostMapping("/reviews/{id}/reopen-for-correction")
    @RequirePermission(value = "qar:author:update", scopeCheckedInService = true)
    fun reopen(@PathVariable id: UUID,
               @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) ifMatch: String?): ResponseEntity<Map<String, Any?>> =
        withEtag(engine.handle(id, Command.REOPEN_FOR_CORRECTION, IfMatch.require(ifMatch),
            WorkflowEngine.Input.NONE))

    /** 단계 결정 PASS / REJECT — QA 단계는 QA 담당자, 승인 단계 REJECT 는 책임기술자 */
    @PostMapping("/rounds/{roundId}/decision")
    @RequirePermission(value = "qar:decision:update", scopeCheckedInService = true)
    fun decision(@PathVariable roundId: UUID, @Valid @RequestBody r: DecisionRequest,
                 @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) ifMatch: String?): ResponseEntity<Map<String, Any?>> {
        val cmd = when (r.decision) {
            "PASS" -> Command.PASS
            "REJECT" -> Command.REJECT
            else -> throw DomainException(QarCodes.INVALID, "decision 은 PASS · REJECT")
        }
        val reviewId = reviews.reviewIdOfRound(roundId)
        return withEtag(engine.handle(reviewId!!, cmd, IfMatch.require(ifMatch),
            WorkflowEngine.Input(r.rejectSummary, null, null)))
    }

    // ------------------------------------------------------------------ 자동검사 · 체크리스트 · 배정 · waiver

    @GetMapping("/rounds/{roundId}/autocheck-results")
    @RequirePermission(value = "qar:review:read", scopeCheckedInService = true)
    fun autocheckResults(@PathVariable roundId: UUID): Map<String, Any?> = autochecks.latestResults(roundId)

    @GetMapping("/rounds/{roundId}/checklist")
    @RequirePermission(value = "qar:review:read", scopeCheckedInService = true)
    fun checklist(@PathVariable roundId: UUID): Map<String, Any?> = checklist.view(roundId)

    @PutMapping("/rounds/{roundId}/checklist/{itemId}")
    @RequirePermission(value = "qar:answer:update", scopeCheckedInService = true)
    fun answer(@PathVariable roundId: UUID, @PathVariable itemId: UUID,
               @Valid @RequestBody r: AnswerRequest): Map<String, Any?> {
        val stage: ChecklistService.Stage = try {
            ChecklistService.Stage.valueOf(r.stage!!)
        } catch (e: IllegalArgumentException) {
            throw DomainException(QarCodes.INVALID, "stage 는 SELF · QA")
        }
        return checklist.answer(roundId, itemId, stage, r.answer, r.note)
    }

    @PostMapping("/rounds/{roundId}/assignments")
    @RequirePermission("qar:assignment:update")
    fun assign(@PathVariable roundId: UUID, @Valid @RequestBody r: AssignRequest): ResponseEntity<Map<String, Any?>> =
        ResponseEntity.status(HttpStatus.CREATED).body(assignments.manual(roundId, r.stepCode, r.assigneeId))

    @PostMapping("/autocheck-results/{id}/waiver")
    @RequirePermission(value = "qar:waiver:create", scopeCheckedInService = true)
    fun waiver(@PathVariable id: UUID, @Valid @RequestBody r: WaiverRequest): Map<String, Any?> =
        waivers.addReason(id, r.reason)

    // ------------------------------------------------------------------ 코멘트 · 앵커

    @PostMapping("/rounds/{roundId}/comments")
    @RequirePermission(value = "qar:remark:create", scopeCheckedInService = true)
    fun comment(@PathVariable roundId: UUID, @Valid @RequestBody r: CommentRequest): ResponseEntity<Map<String, Any?>> =
        ResponseEntity.status(HttpStatus.CREATED).body(comments.create(roundId,
            CommentService.NewComment(r.severity, r.issueCode, r.anchor, r.body)))

    @GetMapping("/rounds/{roundId}/comments")
    @RequirePermission(value = "qar:review:read", scopeCheckedInService = true)
    fun comments(@PathVariable roundId: UUID): List<Map<String, Any?>> = comments.list(roundId)

    @PostMapping("/comments/{id}/replies")
    @RequirePermission(value = "qar:thread:create", scopeCheckedInService = true)
    fun reply(@PathVariable id: UUID, @Valid @RequestBody r: ReplyRequest): ResponseEntity<Map<String, Any?>> {
        val a: ReplyAction = try {
            ReplyAction.valueOf(r.action!!)
        } catch (e: IllegalArgumentException) {
            throw DomainException(QarCodes.INVALID, "action 은 ANSWER · REQUEST_RESOLUTION · REOPEN · CONFIRM · WITHDRAW")
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(comments.reply(id, a, r.body))
    }

    @GetMapping("/rounds/{roundId}/anchors")
    @RequirePermission(value = "qar:review:read", scopeCheckedInService = true)
    fun anchors(@PathVariable roundId: UUID,
                @RequestHeader(value = HttpHeaders.IF_NONE_MATCH, required = false) ifNoneMatch: String?):
        ResponseEntity<Map<String, Any?>> {
        val r = anchors.anchors(roundId, ifNoneMatch)
        if (r.notModified) {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED).eTag(r.etag).build()
        }
        return ResponseEntity.ok().eTag(r.etag).body(r.body)
    }

    // ------------------------------------------------------------------ AI 검토

    @GetMapping("/rounds/{roundId}/ai-findings")
    @RequirePermission(value = "qar:suggestion:read", scopeCheckedInService = true)   // V0083 PM · ENG PROJECT → 서비스 범위 검사
    fun aiFindings(@PathVariable roundId: UUID): List<Map<String, Any?>> = ai.visibleFindings(roundId)

    @PostMapping("/ai-findings/{id}/decision")
    @RequirePermission("qar:suggestion:decide")
    fun aiDecision(@PathVariable id: UUID, @Valid @RequestBody r: AiDecisionRequest): Map<String, Any?> =
        ai.decide(id, r.decision, r.reason, r.severity)

    /** 운영 수동 실행: 대기 AI 작업 처리 · deadline 지난 작업 TIMEOUT */
    @PostMapping("/ai-jobs:run")
    @RequirePermission("qar:ai-job:run")
    fun runJobs(): Map<String, Any?> {
        val s = ai.runPending(10)
        return mapOf("processed" to s.processed, "done" to s.done, "skipped" to s.skipped,
            "timedOut" to ai.scanTimeouts())
    }

    private companion object {
        fun withEtag(v: Map<String, Any?>): ResponseEntity<Map<String, Any?>> =
            ResponseEntity.ok().eTag(IfMatch.etagOf((v["version"] as Number).toLong())).body(v)
    }
}
