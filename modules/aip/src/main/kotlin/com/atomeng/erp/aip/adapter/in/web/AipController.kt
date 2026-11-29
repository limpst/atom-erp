package com.atomeng.erp.aip.adapter.`in`.web

import com.atomeng.common.core.error.DomainException
import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.erp.aip.adapter.out.persistence.AipJdbc
import com.atomeng.erp.aip.api.AipServiceCode
import com.atomeng.erp.aip.application.AipAccess
import com.atomeng.erp.aip.application.AipJobScopeResolver
import com.atomeng.erp.aip.application.AsyncJobProcessor
import com.atomeng.erp.aip.application.InferenceAuditService
import com.atomeng.erp.aip.application.JobService
import com.atomeng.erp.aip.application.ModelRegistryService
import com.atomeng.erp.aip.application.SuggestionService
import com.atomeng.erp.aip.domain.AipCodes
import com.fasterxml.jackson.databind.JsonNode
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import java.math.BigDecimal
import java.net.URI
import java.time.Duration
import java.time.Instant
import java.util.UUID
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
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
 * /api/v1/aip (설계 11 B4.1). 권한: 8.2 표 aip:inference-job · model · audit-log + 세부 권한(V0032) suggestion · adjudication ·
 * dataset · consent · promotion · job. 프로젝트 범위(◐)는 서비스(AipAccess)가 Job · 제안 → 프로젝트로 확인한다.
 * SSE(진행률 스트림)는 이번 단계에서 JSON 이벤트 목록으로 대신한다(LISTEN aip_job_progress 트리거는 준비됨).
 */
@RestController
@RequestMapping("/api/v1/aip")
internal class AipController(
    private val jobs: JobService,
    private val processor: AsyncJobProcessor,
    private val suggestions: SuggestionService,
    private val registry: ModelRegistryService,
    private val audit: InferenceAuditService,
    private val access: AipAccess,
) {

    @JvmRecord
    data class InputRequest(val attachmentId: UUID?, @field:Size(min = 64, max = 64) val sha256: String?)

    @JvmRecord
    data class CreateJobRequest(
        @field:NotBlank val serviceCode: String?, val priority: Int?, val projectId: UUID?,
        @field:Valid val inputs: List<InputRequest>?, val params: JsonNode?, val deadlineSeconds: Int?,
        val maxAttempts: Int?,
    )

    @JvmRecord
    data class DecisionRequest(@field:NotBlank val decision: String?, val reasonCode: String?, val modified: Map<String, Any?>?)

    @JvmRecord
    data class ConsentRequest(@field:NotNull val trainingConsent: Boolean?, val source: String?)

    @JvmRecord
    data class PrivacyRequest(@field:NotNull val blurDone: Boolean?, val facesBlurred: Int?, val platesBlurred: Int?)

    @JvmRecord
    data class AdjudicationRequest(
        @field:NotNull val approved: Boolean?, val finalResult: JsonNode?, val agreementIou: BigDecimal?,
        val feedbackCard: String?,
    )

    @JvmRecord
    data class CommitRequest(@field:NotBlank val tag: String?)

    @JvmRecord
    data class PromoteRequest(@field:NotBlank val targetStage: String?, val serviceCode: String?, val trafficPct: Int?)

    @JvmRecord
    data class ApprovalRequest(@field:NotBlank val role: String?)

    // ------------------------------------------------------------------ Job

    @PostMapping("/jobs")
    @RequirePermission(value = "aip:inference-job:create", scopeCheckedInService = true)
    fun create(@RequestHeader(value = "Idempotency-Key", required = false) key: String?,
               @Valid @RequestBody req: CreateJobRequest): ResponseEntity<Map<String, Any?>> {
        val code: AipServiceCode = try {
            AipServiceCode.valueOf(req.serviceCode!!)
        } catch (e: IllegalArgumentException) {
            throw DomainException(AipCodes.INVALID, "알 수 없는 serviceCode: " + req.serviceCode)
        }
        access.requireProject("aip:inference-job:create", req.projectId)
        // 보안 검토 AIP-03 · AIP-07: 이미지 본문 · 프롬프트 · 라벨 · 모델은 클라이언트가 정하지 않는다(서버가 첨부 원본 ·
        // 레지스트리 라우팅으로 정함). maskB64 는 측정 보조 입력이라 허용하되 15MB(base64) 상한
        if (req.params != null) {
            for (k in CLIENT_FORBIDDEN_PARAMS) {
                if (req.params.has(k)) {
                    throw DomainException(AipCodes.INVALID, "params.$k 는 지정할 수 없습니다(서버가 정함)")
                }
            }
            if (req.params.path("maskB64").asText("").length > MAX_B64_CHARS) {
                throw DomainException(AipCodes.INVALID, "params.maskB64 가 상한(15MB)을 넘습니다")
            }
        }
        val inputs = ArrayList<JobService.InputRef>()
        req.inputs?.forEach { i -> inputs.add(JobService.InputRef(i.attachmentId, i.sha256)) }
        val c = jobs.create(JobService.CreateCommand(code, req.priority, req.projectId, inputs,
            req.params, key, if (req.deadlineSeconds == null) null else Duration.ofSeconds(req.deadlineSeconds.toLong()),
            req.maxAttempts, null, "ASYNC"), true)
        val id = AipJdbc.uuid(c.job, "id")
        val body = LinkedHashMap<String, Any?>()
        body["id"] = id
        body["status"] = AipJdbc.str(c.job, "status")
        body["queuePosition"] = if ("QUEUED" == AipJdbc.str(c.job, "status")) jobs.queuePosition(id) else 0
        body["replayed"] = c.replayed
        return ResponseEntity.accepted().location(URI.create("/api/v1/aip/jobs/$id")).body(body)
    }

    /**
     * Job 목록(웹, 읽기 전용) — 단건 조회와 같은 범위: ALL 역할은 전체, PROJECT 역할은 투입 프로젝트의 Job 과
     * 프로젝트 없는 본인 요청 Job 만(AipAccess.allows 로 행마다 거름).
     */
    @GetMapping("/jobs")
    @RequirePermission(value = "aip:inference-job:read", scopeCheckedInService = true)
    fun jobs(@RequestParam(required = false) status: String?,
             @RequestParam(required = false) serviceCode: String?,
             @RequestParam(defaultValue = "100") limit: Int): List<Map<String, Any?>> {
        if (status != null && !status.matches(Regex("QUEUED|RUNNING|SUCCEEDED|FAILED|DEAD|PREEMPTED|CANCELLED"))) {
            throw DomainException(AipCodes.INVALID, "status: QUEUED|RUNNING|SUCCEEDED|FAILED|DEAD|PREEMPTED|CANCELLED")
        }
        return jobs.list(status, serviceCode, Math.max(1, Math.min(limit, 500)))
            .filter { j -> access.allows("aip:inference-job:read", AipJdbc.uuid(j, "project_id"), AipJdbc.uuid(j, "requested_by")) }
            .map { j ->
                val v = view(j)
                v["requestedBy"] = j["requested_by"]
                v["requesterModule"] = j["requester_module"]
                v
            }
    }

    @GetMapping("/jobs/{id}")
    @RequirePermission(value = "aip:inference-job:read", scopeResolver = AipJobScopeResolver::class, resourceParam = "id")
    fun job(@PathVariable id: UUID): Map<String, Any?> {
        val j = jobs.get(id)
        access.requireProject("aip:inference-job:read", AipJdbc.uuid(j, "project_id"), AipJdbc.uuid(j, "requested_by"))
        return view(j)
    }

    @GetMapping("/jobs/{id}/events")
    @RequirePermission(value = "aip:inference-job:read", scopeResolver = AipJobScopeResolver::class, resourceParam = "id")
    fun events(@PathVariable id: UUID): List<Map<String, Any?>> {
        val j = jobs.get(id)
        access.requireProject("aip:inference-job:read", AipJdbc.uuid(j, "project_id"), AipJdbc.uuid(j, "requested_by"))
        return AipJdbc.cleanAll(jobs.events(id))
    }

    @DeleteMapping("/jobs/{id}")
    @RequirePermission(value = "aip:inference-job:create", scopeResolver = AipJobScopeResolver::class, resourceParam = "id")
    fun cancel(@PathVariable id: UUID): Map<String, Any?> {
        val j = jobs.get(id)
        access.requireProject("aip:inference-job:create", AipJdbc.uuid(j, "project_id"), AipJdbc.uuid(j, "requested_by"))
        return view(jobs.cancel(id))
    }

    /** 운영 · 시험용 수동 처리(스케줄러 1틱과 같다) */
    @PostMapping("/jobs:run-next")
    @RequirePermission("aip:job:operate")
    fun runNext(): Map<String, Any?> {
        val out = LinkedHashMap<String, Any?>()
        out["processed"] = processor.runNext().orElse(null)
        return out
    }

    @PostMapping("/jobs:reap")
    @RequirePermission("aip:job:operate")
    fun reap(): JobService.ReapSummary = jobs.reap()

    // ------------------------------------------------------------------ 제안 · 피드백

    @GetMapping("/photos/{attachmentId}/suggestions")
    @RequirePermission(value = "aip:suggestion:read", scopeCheckedInService = true)
    fun suggestionsOf(@PathVariable attachmentId: UUID): List<Map<String, Any?>> {
        val rows = suggestions.byPhoto(attachmentId)
        rows.forEach { r ->
            access.requireProject("aip:suggestion:read", AipJdbc.uuid(r, "project_id"),
                AipJdbc.uuid(jobs.get(AipJdbc.uuid(r, "job_id")), "requested_by"))
        }
        return AipJdbc.cleanAll(rows)
    }

    /** 제안 목록(웹, 읽기 전용) — 사진별 조회와 같은 범위 규칙으로 행마다 거름. status = SUGGESTED(대기) · ACCEPTED · … */
    @GetMapping("/suggestions")
    @RequirePermission(value = "aip:suggestion:read", scopeCheckedInService = true)
    fun suggestionList(@RequestParam(required = false) status: String?,
                       @RequestParam(defaultValue = "200") limit: Int): List<Map<String, Any?>> {
        if (status != null && !status.matches(Regex("SUGGESTED|ACCEPTED|MODIFIED|REJECTED|EXPIRED"))) {
            throw DomainException(AipCodes.INVALID, "status: SUGGESTED|ACCEPTED|MODIFIED|REJECTED|EXPIRED")
        }
        return AipJdbc.cleanAll(suggestions.list(status, Math.max(1, Math.min(limit, 500)))
            .filter { r -> access.allows("aip:suggestion:read", AipJdbc.uuid(r, "project_id"), AipJdbc.uuid(r, "job_requested_by")) })
    }

    @PostMapping("/suggestions/{id}/decision")
    @RequirePermission(value = "aip:suggestion:update", scopeCheckedInService = true)
    fun decide(@PathVariable id: UUID, @Valid @RequestBody req: DecisionRequest): Map<String, Any?> {
        val s = suggestions.get(id)
        access.requireProject("aip:suggestion:update", AipJdbc.uuid(s, "project_id"),
            AipJdbc.uuid(jobs.get(AipJdbc.uuid(s, "job_id")), "requested_by"))
        return AipJdbc.clean(suggestions.decide(id, SuggestionService.Decision(req.decision, req.reasonCode, req.modified)))
    }

    @PutMapping("/projects/{projectId}/consent")
    @RequirePermission("aip:consent:update")
    fun consent(@PathVariable projectId: UUID, @Valid @RequestBody req: ConsentRequest): Map<String, Any?> =
        AipJdbc.clean(suggestions.setConsent(projectId, req.trainingConsent!!, req.source))

    @PutMapping("/attachments/{attachmentId}/privacy")
    @RequirePermission("aip:consent:update")
    fun privacy(@PathVariable attachmentId: UUID, @Valid @RequestBody req: PrivacyRequest): Map<String, Any?> =
        AipJdbc.clean(suggestions.setPrivacy(attachmentId, req.blurDone!!, req.facesBlurred ?: 0, req.platesBlurred ?: 0))

    @PostMapping("/label-tasks/{id}/adjudication")
    @RequirePermission("aip:adjudication:create")
    fun adjudicate(@PathVariable id: UUID, @Valid @RequestBody req: AdjudicationRequest): Map<String, Any?> =
        AipJdbc.clean(suggestions.adjudicate(id, req.approved!!, req.finalResult, req.agreementIou, req.feedbackCard))

    @PostMapping("/datasets/{name}/commits")
    @RequirePermission("aip:dataset:create")
    fun commit(@PathVariable name: String, @Valid @RequestBody req: CommitRequest): Map<String, Any?> =
        AipJdbc.clean(suggestions.commitDataset(name, req.tag))

    // ------------------------------------------------------------------ 레지스트리 · 감사

    /**
     * 모델 레지스트리 · 승격 요청 조회. 보안 검토(웹 3차): 예전에는 aip:inference-job:read 라 SYSADMIN(전이 담당)이 목록을 못 봤다 →
     * 전용 aip:model:read(ALL — 레지스트리는 프로젝트 자원이 아님, V0050: EXEC · PM · ENG · QA · SYSADMIN).
     */
    @GetMapping("/models")
    @RequirePermission("aip:model:read")
    fun models(): List<Map<String, Any?>> = AipJdbc.cleanAll(registry.models())

    @PostMapping("/models/{id}/approval")
    @RequirePermission("aip:promotion:approve")
    fun approve(@PathVariable id: UUID, @Valid @RequestBody req: ApprovalRequest): Map<String, Any?> =
        AipJdbc.clean(registry.approve(id, req.role!!))

    @PostMapping("/models/{id}/promote")
    @RequirePermission("aip:model:deploy")
    fun promote(@PathVariable id: UUID, @Valid @RequestBody req: PromoteRequest): Map<String, Any?> =
        AipJdbc.clean(registry.promote(id, req.targetStage, req.serviceCode, req.trafficPct))

    @GetMapping("/audit")
    @RequirePermission("aip:audit-log:read")
    fun audit(@RequestParam(required = false) jobId: UUID?, @RequestParam(required = false) projectId: UUID?,
              @RequestParam(required = false) from: Instant?, @RequestParam(required = false) to: Instant?): List<Map<String, Any?>> =
        AipJdbc.cleanAll(audit.query(jobId, projectId, from, to))

    companion object {
        internal val CLIENT_FORBIDDEN_PARAMS: List<String> = listOf("imageB64", "prompt", "labels", "model", "findingModel")
        internal const val MAX_B64_CHARS = 15 * 1024 * 1024

        @JvmStatic
        internal fun view(j: Map<String, Any?>): MutableMap<String, Any?> {
            val v = LinkedHashMap<String, Any?>()
            v["id"] = j["id"]
            v["serviceCode"] = j["service_code"]
            v["mode"] = j["mode"]
            v["priority"] = j["priority"]
            v["status"] = j["status"]
            v["projectId"] = j["project_id"]
            v["attempts"] = j["attempts"]
            v["maxAttempts"] = j["max_attempts"]
            v["progressPct"] = j["progress_pct"]
            v["routeAlias"] = j["route_alias"]
            v["modelVersionId"] = j["model_version_id"]
            v["inputSha256"] = j["input_sha256"]
            v["deadlineAt"] = j["deadline_at"]
            v["cancelRequested"] = j["cancel_requested"]
            v["result"] = if (j["result_ref"] == null) null else AipJdbc.tree(j["result_ref"])
            v["error"] = if (j["error"] == null) null else AipJdbc.tree(j["error"])
            v["queuedAt"] = j["queued_at"]
            v["startedAt"] = j["started_at"]
            v["finishedAt"] = j["finished_at"]
            return v
        }
    }
}
