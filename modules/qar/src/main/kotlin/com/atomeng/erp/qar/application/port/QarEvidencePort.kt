package com.atomeng.erp.qar.application.port

import com.atomeng.erp.qar.domain.autocheck.ReviewContext.ExternalEvidence
import java.time.LocalDate
import java.util.UUID

/**
 * QAR 가 다른 모듈(HRQ 자격 · FLD 사진/재료시험 · FAC 등급 이력)에서 받아야 하는 원천 데이터 포트.
 * QAR 은 core::api · rpt::api 에만 의존하므로(모듈 경계) 해당 모듈 공개 API 가 생기기 전까지 기본 구현은
 * `UnconnectedEvidenceAdapter`(모두 미연동 → 규칙은 INFO "수동 확인", 승인 자격은 UNKNOWN).
 */
interface QarEvidencePort {

    @JvmRecord
    data class Query(
        val projectId: UUID?,
        val revisionId: UUID?,
        val facilityId: UUID?,
        val participants: List<UUID?>?,   // rpt Editor.editorId 가 nullable(ReviewSupport.sectionEditors)
        val asOf: LocalDate?,
    )

    fun evidence(q: Query): ExternalEvidence?

    enum class Qualification { VALID, INVALID, UNKNOWN }

    /** 최종 승인자(책임기술자) 자격 as-of 재검증 (FR-QAR-013, TC-QAR-011) */
    fun approverQualification(approverId: UUID, projectId: UUID?, on: LocalDate): Qualification
}
