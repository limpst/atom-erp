package com.atomeng.erp.fcd.application

/** FCD 오류 코드 (설계 12 · 12-IMPL) — HTTP 상태는 코드 가운데 숫자 */
class FcdErrors private constructor() {
    companion object {
        const val NOT_FOUND: String = "FCD-404-001"
        const val APPEND_ONLY: String = "FCD-409-001"
        /** BR-FCD-004 동일 파일(SHA-256) 재업로드 차단 (TC-FCD-013) */
        const val DUPLICATE_FILE: String = "FCD-409-002"
        const val STATE: String = "FCD-409-003"
        const val ASSIGNMENT_OVERLAP: String = "FCD-409-004"
        /** BR-FCD-011 미소명 · 기한초과 케이스가 있으면 정산 상신 불가 (TC-FCD-026) */
        const val EXPLANATION_PENDING: String = "FCD-409-005"
        /** BR-FCD-016 미판정 케이스 거래는 전표 생성 불가 */
        const val CASE_UNRESOLVED: String = "FCD-409-006"
        /** BR-FCD-018 이해충돌 (TC-FCD-025) */
        const val CONFLICT_OF_INTEREST: String = "FCD-403-001"
        /** BR-FCD-009 4-eyes (TC-FCD-024) */
        const val FOUR_EYES: String = "FCD-403-002"
        const val NOT_OWNER: String = "FCD-403-003"
        const val INVALID: String = "FCD-422-001"
        const val INVALID_PAN: String = "FCD-422-002"
        const val NEEDS_MAPPING: String = "FCD-422-003"
        const val RULESET_INVALID: String = "FCD-422-004"
        const val FILE_TOO_LARGE: String = "FCD-413-001"

        // ---- 보안 검토 2026-10-19 §2 정책 결정(권장안)
        /** FCD-11 중복 확인 큐: 결정자 = 두 거래 중 하나의 카드 소지자 · 사용자(직무 분리) */
        const val DEDUP_SELF: String = "FCD-403-004"
        /** FCD-10 정산 라인 프로젝트에 (거래일 기준) 투입되지 않은 사람 */
        const val PROJECT_NOT_ASSIGNED: String = "FCD-403-005"
        /** FCD-13 검토 실행 파라미터 재정의는 AUDITOR 만(사유 필수) */
        const val REVIEW_OVERRIDE_FORBIDDEN: String = "FCD-403-006"
        /** FCD-17 그 정산서 거래의 케이스를 판정한 사람은 정산서를 결재할 수 없다 */
        const val ADJUDICATOR_APPROVAL: String = "FCD-403-007"
        /** FCD-11 미결 케이스 · 정산 라인이 있는 거래는 병합 불가 */
        const val MERGE_BLOCKED: String = "FCD-409-007"
        /** FCD-12 롤백 요청 상태 오류(대기 요청 없음 · 이미 대기 중) */
        const val ROLLBACK_REQUEST_STATE: String = "FCD-409-008"
        /** FCD-14 ACTIVE 가 아닌 카드는 대여 불가 */
        const val CARD_NOT_ACTIVE: String = "FCD-409-009"
        /** FCD-10 WBS 는 프로젝트와 함께만 지정 */
        const val WBS_WITHOUT_PROJECT: String = "FCD-422-005"
        /** FCD-13 검토 실행 파라미터 범위 · policy enum 위반 */
        const val REVIEW_PARAM_RANGE: String = "FCD-422-006"
        /** FCD-14 SELF 공용카드 대여는 오늘 이후 시작만 — 소급은 FIN 등록(승인) */
        const val BACKDATED_ASSIGNMENT: String = "FCD-422-007"
    }
}
