package com.atomeng.erp.fac.api

import java.time.LocalDate
import java.util.UUID

/**
 * FAC 점검 도래 전망 조회 (Notion 설계 차별화 C — 점검 주기 기반 자동 영업, 2026-12-03).
 * SAL 이 "N개월 안에 점검이 도래하는 시설물"을 영업기회로 자동 등록할 때 근거를 함께 받는다.
 * 도래일은 FAC 점검주기 엔진(CycleRecomputeService · InspectionCycleEngine)이 이미 계산한 `fac.inspection_due` 값만 돌려준다.
 * SAL 은 다시 계산하지 않는다. 주기 규칙은 V0075 에서 법령 원문과 대조했다(ruleVerified · ruleSourceUrl, 최종 확인은 사람).
 * 의존 방향: sal → fac::api (FAC 는 SAL 을 모른다).
 */
interface FacDueOutlookApi {

    /**
     * 진행 중 점검 도래 1건 + 근거.
     *  - dueStatus: SCHEDULED · APPROACHING_180/90/30 · OVERDUE · CONTRACTED
     *  - baseDate: 주기 계산 기준일(마지막 수행일, 갈음 점검 포함). 최초 점검이면 null(사용승인일 기준)
     *  - basisFrom: 기준일을 준 점검 종류(상위 점검이 갈음하면 그 종류), dueBasis: LAST_PERFORMED · APPROVAL_DATE
     *  - cycleMonths · ruleCode · lawCode · facilityClass · legalReference: 적용된 주기 규칙
     *  - latestGrade · gradePerformedOn: 최신 안전등급(정정 포함, 수행일 역순 첫 행)
     *  - lastPerformedOn · lastPerformedType: 종류와 상관없는 마지막 점검
     *  - atomPerformedCount · lastAtomPerformedOn: 자사(ATOM) 수행 실적(등급 이력 performer = ATOM)
     *  - ruleVerified · ruleSourceUrl: 적용 규칙이 법령 원문과 대조된 행인가 · 원문 URL(false 면 "⚠️ 확인 필요")
     */
    @JvmRecord
    data class DueOutlook(
        val dueId: UUID?,
        val buildingId: UUID?,
        val buildingName: String?,
        val dongName: String?,
        val roadAddress: String?,
        val ownerClientId: UUID?,
        val inspectionType: String?,
        val dueDate: LocalDate?,
        val dueStatus: String?,
        val baseDate: LocalDate?,
        val basisFrom: String?,
        val dueBasis: String?,
        val lawCode: String?,
        val facilityClass: String?,
        val ruleCode: String?,
        val cycleMonths: Int?,
        val legalReference: String?,
        val latestGrade: String?,
        val gradePerformedOn: LocalDate?,
        val lastPerformedOn: LocalDate?,
        val lastPerformedType: String?,
        val atomPerformedCount: Int,
        val lastAtomPerformedOn: LocalDate?,
        val ruleVerified: Boolean = false,
        val ruleSourceUrl: String? = null,
    )

    /**
     * 도래일이 [from, to] 안인 진행 중 도래(DONE · LOST · CANCELLED 제외). 병합 · 해체 · 비활성 · 삭제 시설물은 뺀다.
     * 도래일 · 시설물 · 종류 순.
     */
    fun duesBetween(from: LocalDate?, to: LocalDate?): List<DueOutlook>

    /** 시설물 1건의 진행 중 도래 + 근거(근거 다시 보기 · 보강용) */
    fun dueOutlookOf(buildingId: UUID?): List<DueOutlook>
}
