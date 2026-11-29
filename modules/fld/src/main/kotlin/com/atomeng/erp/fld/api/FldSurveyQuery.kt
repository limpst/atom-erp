package com.atomeng.erp.fld.api

import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.util.Optional
import java.util.UUID

/**
 * FLD 조사 결과 공개 조회 (설계 05 B8 "RPT: defect_current 읽기 모델", 06-IMPL Step 3 스냅샷 원천, 07 QAR AC-PHO 원천).
 * 다른 모듈은 fld 테이블을 읽지 않고 이 인터페이스만 호출한다. 권한 검사는 호출 모듈의 웹 경계 책임.
 */
interface FldSurveyQuery {

    @JvmRecord
    data class RoundSummary(
        val roundId: UUID?, val projectId: UUID?, val buildingId: UUID?, val roundNo: Int, val surveyType: String?,
        val status: String?, val completedAt: Instant?, val lastSeq: Long,
    )

    /**
     * 보고서 반영 대상 결함(REMOVED 제외). 측정값은 확정(장비 검증 통과 또는 장비 비대상 방법)만 — 잠정 값 · AI 미수락 제안은 없다
     * (BR-FLD-004 · 008). floorCode · memberType · memberCode = FAC 위치 노드(fac::api) 기준, memberType 은 FAC 코드(COL · GIR …).
     * widthEquipmentId · widthMeasuredOn = 균열폭 측정 장비 · 측정일(KST) — RPT 검교정 재판정(BR-RPT-003) 입력.
     */
    @JvmRecord
    data class DefectExport(
        val defectId: UUID?, val code: String?, val buildingId: UUID?, val locationNodeId: UUID?, val floorCode: String?,
        val memberType: String?, val memberCode: String?, val typeCode: String?, val subtypeCode: String?, val status: String?,
        val widthMm: BigDecimal?, val widthMethod: String?, val widthEquipmentId: UUID?, val widthMeasuredOn: LocalDate?,
        val lengthM: BigDecimal?, val areaM2: BigDecimal?, val memo: String?,
    )

    /** asOfSeq = 내보낸 시점 이벤트 커서(스냅샷 워터마크) */
    @JvmRecord
    data class SurveyExport(val round: RoundSummary?, val defects: List<DefectExport>?, val asOfSeq: Long)

    /** 검증(VERIFIED) · 유효(무효 표시 아님) 사진 — defectCode = 결함 번호(보고서 사진대지 번호 대응) */
    @JvmRecord
    data class PhotoExport(val photoId: UUID?, val defectId: UUID?, val defectCode: String?, val takenOn: LocalDate?, val sha256: String?)

    fun round(roundId: UUID): Optional<RoundSummary>

    /** 프로젝트 · 건물의 가장 최근 회차(완료 우선, 없으면 진행 중) */
    fun latestRound(projectId: UUID, buildingId: UUID?): Optional<RoundSummary>

    fun export(roundId: UUID): SurveyExport

    fun verifiedPhotos(roundId: UUID): List<PhotoExport>
}
