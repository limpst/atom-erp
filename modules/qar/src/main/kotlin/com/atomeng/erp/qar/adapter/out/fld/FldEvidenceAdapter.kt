package com.atomeng.erp.qar.adapter.out.fld

import com.atomeng.erp.fld.api.FldSurveyQuery
import com.atomeng.erp.qar.application.port.QarEvidencePort
import com.atomeng.erp.qar.application.port.QarEvidencePort.Qualification
import com.atomeng.erp.qar.application.port.QarEvidencePort.Query
import com.atomeng.erp.qar.domain.autocheck.ReviewContext.ExternalEvidence
import com.atomeng.erp.qar.domain.autocheck.ReviewContext.Photo
import java.time.LocalDate
import java.util.UUID
import org.springframework.stereotype.Component

/**
 * QAR 원천 데이터 포트 구현 — FLD 사진(AC-PHO-001 · 002)은 fld::api [FldSurveyQuery] 로 연결(05 FLD 서버 측 구현 후).
 * 프로젝트 · 시설물의 최근 조사 회차(완료 우선)의 검증(VERIFIED) 사진만 쓴다. 회차가 없으면 미연동(null → 규칙 INFO).
 * HRQ 자격 · FAC 등급 이력 · 재료시험은 아직 원천 API 가 없어 미연동(null), 승인자 자격은 UNKNOWN(가드 통과 + 응답에 표시).
 */
@Component
class FldEvidenceAdapter(private val fld: FldSurveyQuery) : QarEvidencePort {

    override fun evidence(q: Query): ExternalEvidence {
        val photos: List<Photo>? = if (q.projectId == null) null else fld.latestRound(q.projectId, q.facilityId)
            .map<List<Photo>> { r ->
                // Java 판은 roundId 가 null 이면 verifiedPhotos(null) → SQL 행 없음 → 빈 목록. 같은 결과로 분기
                val roundId = r.roundId
                (if (roundId == null) listOf() else fld.verifiedPhotos(roundId))
                    .filter { p -> p.defectCode != null }
                    .map { p -> Photo(p.photoId.toString(), p.defectCode, p.takenOn, p.sha256) }
            }
            .orElse(null)
        return ExternalEvidence(null, photos, null, null)
    }

    override fun approverQualification(approverId: UUID, projectId: UUID?, on: LocalDate): Qualification =
        Qualification.UNKNOWN
}
