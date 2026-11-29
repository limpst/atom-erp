package com.atomeng.erp.aip.application

import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.aip.adapter.out.persistence.AipJdbc
import com.atomeng.erp.aip.api.AipJobApi
import com.atomeng.erp.aip.api.AipJobApi.AipDisabledException
import com.atomeng.erp.aip.api.AipJobApi.AipTimeoutException
import com.atomeng.erp.aip.api.AipJobApi.AipUnavailableException
import com.atomeng.erp.aip.api.AipJobApi.SyncRequest
import com.atomeng.erp.aip.api.AipJobApi.SyncResult
import com.atomeng.erp.aip.domain.JobStatus
import java.time.Duration
import java.util.UUID
import org.springframework.stereotype.Service

/**
 * aip::api 동기 Job 구현 (설계 v0.3 B6 — RPT 초안 · QAR 검토). Job 행(mode SYNC) 생성 → RUNNING → 워커 호출(트랜잭션 밖,
 * 요청자 마감) → SUCCEEDED(감사 · aip.inference.completed) 또는 FAILED/DEAD(aip.job.failed). 재시도는 요청자가 같은 멱등 키로.
 */
@Service
class SyncJobRunner(
    private val jobs: JobService,
    private val executor: JobExecutor,
    private val registry: ModelRegistryService,
    private val props: AipProperties,
) : AipJobApi {

    override fun enabled(): Boolean = executor.enabled()

    override fun runSync(request: SyncRequest): SyncResult {
        if (!executor.enabled()) {
            throw AipDisabledException("DISABLED: atom.aip.worker.base-url 미설정")
        }
        val code = request.serviceCode
        if (code == null || !code.supported()) {
            throw AipUnavailableException("UNSUPPORTED: 이번 단계 미지원 서비스 $code", null)
        }
        val timeout: Duration = request.timeout ?: props.worker().defaultTimeout()
        // 보안 검토 AIP-03: 이미지 서비스는 payload.attachmentId 를 입력 첨부로 등록해 생성 때 프로젝트 소속을 확인하고,
        // 실행 때 서버가 그 원본을 읽는다
        val payload = request.payload
        val input: UUID? = if (payload != null && payload.hasNonNull("attachmentId"))
            UUID.fromString(payload.get("attachmentId").asText()) else null
        val inputs: List<JobService.InputRef> = if (input == null) listOf()
        else listOf(JobService.InputRef(input, payload!!.path("sha256").asText(null)))
        val created: JobService.Created = try {
            jobs.create(JobService.CreateCommand(code, null, request.projectId, inputs, payload,
                request.idempotencyKey, timeout.plusSeconds(30), null, request.requesterModule, "SYNC"), false)
        } catch (e: DomainException) {
            throw AipUnavailableException("AIP Job 생성 거부 " + e.code() + ": " + e.message, e)
        }
        val job = created.job
        val id = AipJdbc.uuid(job, "id")
        val status = AipJdbc.str(job, "status")
        if (created.replayed && JobStatus.SUCCEEDED.name == status) {
            return result(job, 0L, true)
        }
        if (JobStatus.RUNNING.name == status) {
            throw AipUnavailableException("같은 멱등 키의 Job 이 이미 실행 중: $id", null)
        }
        if (JobStatus.valueOf(status!!).terminal()) {
            throw AipUnavailableException("재시도 불가 상태($status): $id", null)
        }
        val worker = SYNC_WORKER + ":" + id!!.toString().substring(0, 8)
        jobs.startSync(id, worker, timeout.toSeconds() + 30)
        // 생성 때와 같은 subject(프로젝트)로 해석 → 같은 별칭 · 모델(해시 버킷 고정)
        val route = registry.resolve(code.name, request.projectId)
        val exec: JobExecutor.Execution = try {
            executor.execute(code, id, payload, route, timeout, input)
        } catch (e: AipTimeoutException) {
            jobs.fail(id, worker, "TIMEOUT", e.message, false)
            throw e
        } catch (e: AipUnavailableException) {
            jobs.fail(id, worker, "WORKER_UNAVAILABLE", e.message, false)
            throw e
        } catch (e: RuntimeException) {
            jobs.fail(id, worker, "WORKER_ERROR", e.toString(), false)
            throw AipUnavailableException("AIP 실행 오류: " + e.message, e)
        }
        if (!jobs.complete(id, worker, exec)) {
            throw AipUnavailableException("AIP Job 결과 저장 실패(lease 만료): $id", null)
        }
        return result(jobs.get(id), exec.latencyMs, false)
    }

    private fun result(job: Map<String, Any?>, latencyMs: Long, replayed: Boolean): SyncResult {
        val mv: Map<String, Any?> = if (job["model_version_id"] == null) mapOf()
        else jobs.modelRow(AipJdbc.uuid(job, "model_version_id"))
        return SyncResult(AipJdbc.uuid(job, "id"), AipJdbc.str(job, "status"), AipJdbc.str(mv, "name"),
            AipJdbc.str(mv, "version"), AipJdbc.tree(job["result_ref"]), latencyMs, replayed)
    }

    companion object {
        internal const val SYNC_WORKER = "erp-sync"
    }
}
