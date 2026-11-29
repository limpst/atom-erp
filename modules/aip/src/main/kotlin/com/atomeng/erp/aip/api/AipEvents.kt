package com.atomeng.erp.aip.api

import com.atomeng.common.events.DomainEvent
import java.util.UUID

/**
 * AIP 발행 이벤트 (설계 11 v0.3 B6 이벤트 표 정본 이름). payload = 레코드 컴포넌트.
 * aip.job.queued / started / failed(모니터링) · aip.inference.completed(FLD · RPT · QAR · DEM) · aip.suggestion.decided(FLD 결함 확정)
 * · aip.dataset.committed(trainer 스케줄) · aip.model.promoted(감사 · 알림).
 * ※ 설계의 aip.model.rolled-back 은 공통 이벤트 이름 규칙(EventNames: 과거형 구동사 out|in|up|off|over|down)에 맞지 않아
 *   롤백 API 와 함께 후속(이름 규칙 확장 또는 rolledback 표기 결정 필요).
 */
class AipEvents private constructor() {

    @JvmRecord
    data class JobQueued(val jobId: UUID?, val serviceCode: String?, val priority: Int) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "AipJob"
        override fun aggregateId(): UUID? = jobId

        companion object {
            const val TYPE = "aip.job.queued"
        }
    }

    @JvmRecord
    data class JobStarted(val jobId: UUID?, val serviceCode: String?, val priority: Int) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "AipJob"
        override fun aggregateId(): UUID? = jobId

        companion object {
            const val TYPE = "aip.job.started"
        }
    }

    /** status = FAILED(재시도 예정) · DEAD(재시도 소진 · 마감 초과), reason = 오류 코드 */
    @JvmRecord
    data class JobFailed(val jobId: UUID?, val serviceCode: String?, val priority: Int, val status: String?, val reason: String?) :
        DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "AipJob"
        override fun aggregateId(): UUID? = jobId

        companion object {
            const val TYPE = "aip.job.failed"
        }
    }

    /**
     * resultRef = 결과 위치(이번 단계: "db:aip.job/{jobId}#result_ref" — MinIO 이관 전), suggestionIds = 생성된 제안.
     * Java 판 compact 생성자의 List.copyOf 는 @JvmRecord 에서 재할당할 수 없어 발행자(JobService)가 불변 사본을 넘긴다.
     */
    @JvmRecord
    data class InferenceCompleted(val jobId: UUID?, val serviceCode: String?, val resultRef: String?, val suggestionIds: List<UUID>) :
        DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "AipJob"
        override fun aggregateId(): UUID? = jobId

        companion object {
            const val TYPE = "aip.inference.completed"
        }
    }

    @JvmRecord
    data class SuggestionDecided(val suggestionId: UUID?, val decision: String?, val reasonCode: String?) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "AipSuggestion"
        override fun aggregateId(): UUID? = suggestionId

        companion object {
            const val TYPE = "aip.suggestion.decided"
        }
    }

    @JvmRecord
    data class DatasetCommitted(val datasetVersionId: UUID?, val name: String?, val tag: String?, val counts: Int) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "AipDataset"
        override fun aggregateId(): UUID? = datasetVersionId

        companion object {
            const val TYPE = "aip.dataset.committed"
        }
    }

    @JvmRecord
    data class ModelPromoted(val modelVersionId: UUID?, val modelVersion: String?, val alias: String?, val trafficPct: Int) :
        DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "AipModel"
        override fun aggregateId(): UUID? = modelVersionId

        companion object {
            const val TYPE = "aip.model.promoted"
        }
    }
}
