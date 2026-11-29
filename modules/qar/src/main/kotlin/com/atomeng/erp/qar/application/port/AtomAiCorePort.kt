package com.atomeng.erp.qar.application.port

import com.atomeng.erp.qar.domain.ai.CitationGuard
import com.fasterxml.jackson.databind.JsonNode
import java.util.UUID

/**
 * Atom AI Core(AIP) 검토 포트 (설계 B4 AIP /v1/review 계약, B8). 기본 구현은 AIP 모듈 동기 Job 어댑터
 * `AipAtomAiCoreAdapter`(aip::api REPORT_REVIEW — AIP 워커 미설정이면 DISABLED → AI 단계 스킵),
 * atom.qar.ai.base-url 이 있으면 로컬 vLLM 직접 어댑터 `VllmAtomAiCoreClient`(호환 경로).
 * 테스트는 대역(stub)만 쓴다 — 실제 vLLM 은 호출하지 않는다.
 */
interface AtomAiCorePort {

    fun review(request: Request): Response

    @JvmRecord
    data class BlockIn(val id: UUID?, val text: String?)

    @JvmRecord
    data class SectionIn(val key: String?, val blocks: List<BlockIn>)

    /** facts = 스냅샷에서 추린 근거 데이터(quantityTable · grade · defects) — CitationGuard 가 같은 facts 로 data 인용을 대조 */
    @JvmRecord
    data class Request(
        val roundId: UUID?,
        val reportType: String?,
        val locale: String?,
        val sections: List<SectionIn>,
        val facts: JsonNode?,
        val checks: List<String>?,
    )

    @JvmRecord
    data class Response(val model: String?, val findings: List<CitationGuard.Draft>?)

    /** AIP 장애 · 비활성 → FAILED, AI 단계 스킵(A8) */
    open class AiUnavailableException(message: String?, cause: Throwable?) : RuntimeException(message, cause) {
        companion object {
            private const val serialVersionUID = 1L
        }
    }

    /** AIP 응답 시간 초과 → TIMEOUT, AI 단계 스킵(TC-QAR-006) */
    open class AiTimeoutException(message: String?, cause: Throwable?) : RuntimeException(message, cause) {
        companion object {
            private const val serialVersionUID = 1L
        }
    }
}
