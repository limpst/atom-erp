package com.atomeng.erp.fld.api

import com.atomeng.common.events.DomainEvent
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

/**
 * FLD 발행 이벤트 (설계 05 v0.2 B6.2 정본 이름). payload = 레코드 컴포넌트.
 * 구독 계약: `fld.defect.recorded` → FAC(fac.node_defect_ref, defectId · locationNodeId),
 * `fld.survey.completed` → RPT · CST, `fld.ai-suggestion.discrepancy` → QAR. 계약 테스트(apps FldContractTest)가
 * 소비자 쪽 레코드와 JSON 왕복(알 수 없는 필드 = 실패)으로 확인한다.
 */
class FldEvents private constructor() {

    /** fld.defect.recorded — 결함이 필수값을 갖춰 RECORDED 가 되었거나(최초) 위치 노드가 바뀜. 소비: FAC(BR-FAC-010 삭제 검사) */
    @JvmRecord
    data class DefectRecorded(
        val defectId: UUID?, val roundId: UUID?, val projectId: UUID?, val buildingId: UUID?, val locationNodeId: UUID?,
        val code: String?, val typeCode: String?,
    ) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Defect"
        override fun aggregateId(): UUID? = defectId

        companion object {
            const val TYPE = "fld.defect.recorded"
        }
    }

    /** fld.defect.changed — push 배치 1회 = 1건(회차 단위 묶음). 소비: RPT(망도 · 물량표 캐시 무효화) */
    @JvmRecord
    data class DefectChanged(
        val roundId: UUID?, val projectId: UUID?, val defectIds: List<UUID>?, val fromSeq: Long, val toSeq: Long,
        val eventCount: Int,
    ) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "SurveyRound"
        override fun aggregateId(): UUID? = roundId

        companion object {
            const val TYPE = "fld.defect.changed"
        }
    }

    /** fld.photo.verified — 이어 올리기 완료 · 서버 SHA-256 = 기기 해시 · core 첨부(WORM · 체인) 확정. 소비: AIP(정밀 분석 큐) */
    @JvmRecord
    data class PhotoVerified(
        val photoId: UUID?, val roundId: UUID?, val projectId: UUID?, val defectId: UUID?, val attachmentId: UUID?,
        val sha256: String?, val chainHash: String?,
    ) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Photo"
        override fun aggregateId(): UUID? = photoId

        companion object {
            const val TYPE = "fld.photo.verified"
        }
    }

    /** fld.zone.locked — PM 검수 잠금. 소비: RPT · QAR · CST */
    @JvmRecord
    data class ZoneLocked(val zoneId: UUID?, val roundId: UUID?, val projectId: UUID?, val zoneName: String?, val defectCount: Int) :
        DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Zone"
        override fun aggregateId(): UUID? = zoneId

        companion object {
            const val TYPE = "fld.zone.locked"
        }
    }

    /**
     * fld.survey.completed (v0.2) — 회차의 모든 구역이 잠기면 1회만. 소비: RPT(보고서 작성 가능 신호 · 스냅샷 원천),
     * CST(진척 마일스톤 "현장조사 완료"). lastSeq = 완료 시점 이벤트 커서(스냅샷 워터마크).
     */
    @JvmRecord
    data class SurveyCompleted(
        val roundId: UUID?, val projectId: UUID?, val buildingId: UUID?, val roundNo: Int, val surveyType: String?,
        val zoneCount: Int, val defectCount: Int, val lastSeq: Long, val completedOn: LocalDate?,
    ) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "SurveyRound"
        override fun aggregateId(): UUID? = roundId

        companion object {
            const val TYPE = "fld.survey.completed"
        }
    }

    /** fld.ai-suggestion.discrepancy (v0.2) — AI 균열폭과 사람 측정값 차이 2배 이상(A8-8). 소비: QAR(검토 시 강조) */
    @JvmRecord
    data class AiSuggestionDiscrepancy(
        val suggestionId: UUID?, val defectId: UUID?, val roundId: UUID?, val projectId: UUID?,
        val defectCode: String?, val humanWidthMm: BigDecimal?, val aiWidthMm: BigDecimal?,
        val ratio: BigDecimal?,
    ) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Defect"
        override fun aggregateId(): UUID? = defectId

        companion object {
            const val TYPE = "fld.ai-suggestion.discrepancy"
        }
    }

    /** fld.ai-suggestion.decided — 수락 · 수정 · 거절(라벨 데이터, diff). 소비: AIP */
    @JvmRecord
    data class AiSuggestionDecided(
        val suggestionId: UUID?, val defectId: UUID?, val decision: String?, val aiWidthMm: BigDecimal?,
        val decidedWidthMm: BigDecimal?,
    ) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "AiSuggestion"
        override fun aggregateId(): UUID? = suggestionId

        companion object {
            const val TYPE = "fld.ai-suggestion.decided"
        }
    }
}
