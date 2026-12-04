package com.atomeng.erp.sal.domain

/**
 * SAL 오류 코드 (설계 01 · 01-IMPL) — HTTP 상태는 코드 가운데 숫자. 도메인 · 애플리케이션 공용(도메인은 application 에 의존 금지).
 */
class SalCodes private constructor() {
    companion object {
        /** SAL-03 →BID_APPROVED(입찰 품의 승인)은 sal:opportunity:approve 권한(EXEC)만 */
        const val BID_APPROVAL_REQUIRED = "SAL-403-001"
        /** SAL-06 견적 작성자 본인이 할인 승인 · 계약 결재를 할 수 없음 */
        const val SELF_APPROVAL = "SAL-403-002"
        const val NOT_FOUND = "SAL-404-001"
        /** A6.1 기회 단계 전이 불가 */
        const val STAGE_TRANSITION = "SAL-409-001"
        /** A6.2 견적 상태 전이 불가 */
        const val ESTIMATE_STATE = "SAL-409-002"
        /** BR-SAL-011 / TC-SAL-030 기술자 투입 중복 */
        const val ASSIGNMENT_CONFLICT = "SAL-409-003"
        /** BR-SAL-009 품의 승인 전 투찰금액 입력 불가 */
        const val BID_NOT_APPROVED = "SAL-409-004"
        /** 계약 상태 전이 불가 */
        const val CONTRACT_STATE = "SAL-409-005"
        /** 수집 작업이 이미 실행 중 */
        const val COLLECT_RUNNING = "SAL-409-006"
        /** NFR-SAL-05 / TC-SAL-014 발행 견적 불변(DB 트리거) */
        const val ESTIMATE_IMMUTABLE = "SAL-409-010"
        /** 영업 그룹 소속 중복(비활성이면 수정으로 다시 활성화) */
        const val GROUP_MEMBER_EXISTS = "SAL-409-011"
        /** SAL-03 WON 은 견적 수락 전이로만(수동 단계 이동 금지) */
        const val WON_BY_ACCEPTANCE_ONLY = "SAL-409-012"
        /** 점검 도래 자동 등록(V0062)이 꺼져 있어 수동 실행 불가 */
        const val DUE_LEAD_DISABLED = "SAL-409-013"
        /** BR-SAL-011 계약 서명 때 HRQ 등급별 투입 여력 부족(R-CAPACITY) — `atom.sal.feasibility.block-on-shortage=true`(기본) 면 차단(묶음 O) */
        const val CAPACITY_SHORTAGE = "SAL-409-020"
        /** 계약 완료(CONTRACTED) · 실주(LOST) · 중단(DROPPED) 영업기회의 제안 기술자는 바꿀 수 없음(V0078, 묶음 O) */
        const val PLANNED_ENGINEERS_LOCKED = "SAL-409-021"
        const val INVALID = "SAL-422-001"
        /** BR-SAL-004 / TC-SAL-011 요율 범위 밖 */
        const val RATE_OUT_OF_RANGE = "SAL-422-002"
        /** 기회 단계가 견적 작성 단계가 아님 */
        const val STAGE_NOT_ALLOWED = "SAL-422-003"
        /** A8-5 기준일 ACTIVE 규칙 없음 */
        const val RULE_NOT_FOUND = "SAL-422-004"
        /** A8-6 / TC-SAL-012 면적 구간 밖 → 수동 산정 필요 */
        const val MANUAL_ESTIMATION_REQUIRED = "SAL-422-005"
        /** BR-SAL-006 할인율 범위(0 ≤ r < 0.5) 또는 승인자 한도 초과 */
        const val DISCOUNT_RANGE = "SAL-422-006"
        /** FR-SAL-012 / TC-SAL-013 미승인(미발행) 견적 발송 차단 */
        const val NOT_ISSUED = "SAL-422-007"
        /** 규칙 본문 구조 · 의미 오류 */
        const val RULE_INVALID = "SAL-422-008"
        /** 시설물 프로필(연면적 · 준공연도 등) 누락 */
        const val FACILITY_PROFILE = "SAL-422-009"
        /** BR-SAL-010 Lost 사유 코드 필수 */
        const val LOST_REASON_REQUIRED = "SAL-422-010"
        /** FR-SAL-020 / TC-SAL-032 수의계약 사유 필수 */
        const val NEGOTIATED_REASON_REQUIRED = "SAL-422-011"
        /** A8-8 계약 금액 ≠ 최종 견적(1% 이상) 사유 필수 */
        const val AMOUNT_DIFF_REASON_REQUIRED = "SAL-422-012"
        /** SAL-03 영업 기회에 연결된 계약은 수락 견적(estimateId) 필수 */
        const val CONTRACT_ESTIMATE_REQUIRED = "SAL-422-013"
        /** 공고 수집 외부 API 장애 · 미설정 */
        const val G2B_UNAVAILABLE = "SAL-503-001"
        /** 지원하지 않는 가격점수 유형 */
        const val PRICE_FORMULA = "SAL-422-020"
    }
}
