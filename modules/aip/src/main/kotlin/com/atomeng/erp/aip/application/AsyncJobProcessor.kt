package com.atomeng.erp.aip.application

import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.aip.adapter.out.persistence.AipJdbc
import com.atomeng.erp.aip.api.AipJobApi.AipTimeoutException
import com.atomeng.erp.aip.api.AipJobApi.AipUnavailableException
import com.atomeng.erp.aip.api.AipServiceCode
import java.lang.management.ManagementFactory
import java.time.Duration
import java.util.Arrays
import java.util.Optional
import java.util.UUID
import org.springframework.stereotype.Service

/**
 * 비동기 Job 1건 처리(11-IMPL Step 2 워커 루프의 ERP 측 구현): 디큐(트랜잭션) → 워커 호출(트랜잭션 밖) → 완료/실패(트랜잭션).
 * 워커가 비활성이면 아무것도 하지 않는다(Job 은 QUEUED 대기 — NFR-AIP-03). 협조적 취소: 완료 전에 cancel_requested 면 CANCELLED.
 * 가용 VRAM 은 vLLM 상주분을 뺀 비-vLLM 예산(16GB × (1 − 0.72) ≈ 4.5GB, 11-IMPL Step 2 함정)으로 본다.
 */
@Service
class AsyncJobProcessor(
    private val jobs: JobService,
    private val executor: JobExecutor,
    private val registry: ModelRegistryService,
    private val props: AipProperties,
) {

    private val workerId: String = "erp-async:" + ManagementFactory.getRuntimeMXBean().name

    fun workerId(): String = workerId

    /** @return 처리한 Job id(없으면 empty) */
    fun runNext(): Optional<UUID> = runNext(workerId)

    fun runNext(worker: String): Optional<UUID> {
        if (!executor.enabled()) {
            return Optional.empty()
        }
        val services: List<String> = Arrays.stream(AipServiceCode.values()).filter { it.supported() }
            .map { it.name }.toList()
        val timeout: Duration = props.worker().defaultTimeout()
        val lease = Math.max(props.scheduler().lease().toSeconds(), timeout.toSeconds() + 30)
        val next = jobs.dequeue(worker, services, NON_VLLM_BUDGET_MB, lease)
        if (next.isEmpty) {
            return Optional.empty()
        }
        val j = next.get()
        val id = AipJdbc.uuid(j, "id")
        val code = AipServiceCode.valueOf(AipJdbc.str(j, "service_code")!!)
        val params = AipJdbc.tree(j["params"])
        val input = AipJdbc.tree(j["input_refs"])
        val inputAttachment: UUID? = if (input.isArray && !input.isEmpty && input.get(0).hasNonNull("attachmentId"))
            UUID.fromString(input.get(0).get("attachmentId").asText()) else null
        val subject: UUID? = inputAttachment ?: AipJdbc.uuid(j, "project_id")
        try {
            val exec = executor.execute(code, id!!, params, registry.resolve(code.name, subject), timeout, inputAttachment)
            if (jobs.cancelIfRequested(id, worker)) {
                return Optional.of(id)
            }
            jobs.complete(id, worker, exec)
        } catch (e: AipTimeoutException) {
            jobs.fail(id, worker, "TIMEOUT", e.message, true)
        } catch (e: AipUnavailableException) {
            jobs.fail(id, worker, "WORKER_UNAVAILABLE", e.message, true)
        } catch (e: DomainException) {
            jobs.fail(id, worker, e.code(), e.message, false)
        } catch (e: RuntimeException) {
            jobs.fail(id, worker, "WORKER_ERROR", e.toString(), true)
        }
        return Optional.of(id!!)
    }

    companion object {
        internal const val NON_VLLM_BUDGET_MB = 4500
    }
}
