package com.atomeng.erp.aip.api

import com.fasterxml.jackson.databind.JsonNode
import java.time.Duration
import java.util.UUID

/**
 * 동기 추론 Job (설계 11 v0.3 B6 — RPT AI 초안 · QAR AI 검토는 이벤트가 아니라 요청자가 타임아웃 · 재시도를 통제하는 동기 호출).
 * 호출마다 aip.job 행(mode SYNC)과 inference_audit 이 남고, 성공하면 `aip.inference.completed` 가 발행된다.
 * 워커 미설정(기본) → [AipDisabledException], 워커 장애 → [AipUnavailableException], 마감 초과 → [AipTimeoutException].
 * 같은 idempotencyKey 로 다시 부르면 이미 성공한 Job 의 결과를 그대로 돌려준다(중복 추론 없음, TC-AIP-001).
 */
interface AipJobApi {

    fun runSync(request: SyncRequest): SyncResult

    /** 워커 연결 설정 여부(비활성이면 호출 전에 스킵 판단 가능) */
    fun enabled(): Boolean

    /**
     * @param requesterModule 호출 모듈(RPT · QAR …) — 감사 · 통계용
     * @param projectId 프로젝트(없으면 null)
     * @param idempotencyKey 멱등 키(없으면 null — 매번 새 Job)
     * @param payload 워커 요청 본문(서비스별 계약: services/aip-worker/contract/openapi.json)
     * @param timeout 요청자 마감(이 시간 안에 워커 응답이 없으면 TIMEOUT)
     */
    @JvmRecord
    data class SyncRequest(
        val serviceCode: AipServiceCode?, val requesterModule: String?, val projectId: UUID?, val idempotencyKey: String?,
        val payload: JsonNode?, val timeout: Duration?,
    )

    /** output = 워커 응답 본문, model · modelVersion = 레지스트리 production 별칭 해석 결과, replayed = 멱등 재사용 */
    @JvmRecord
    data class SyncResult(
        val jobId: UUID?, val status: String?, val model: String?, val modelVersion: String?, val output: JsonNode?,
        val latencyMs: Long, val replayed: Boolean,
    )

    /** 워커 미설정 — 메시지는 "DISABLED" 로 시작(QAR 스킵 사유 DISABLED) */
    class AipDisabledException(message: String) :
        AipUnavailableException(if (message.startsWith("DISABLED")) message else "DISABLED: $message", null) {
        private companion object {
            private const val serialVersionUID = 1L
        }
    }

    /** 워커 장애 · 오류 응답 */
    open class AipUnavailableException(message: String?, cause: Throwable?) : RuntimeException(message, cause) {
        private companion object {
            private const val serialVersionUID = 1L
        }
    }

    /** 마감 초과 */
    class AipTimeoutException(message: String?, cause: Throwable?) : RuntimeException(message, cause) {
        private companion object {
            private const val serialVersionUID = 1L
        }
    }
}
