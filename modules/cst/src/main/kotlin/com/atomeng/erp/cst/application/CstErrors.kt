package com.atomeng.erp.cst.application

import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.cst.domain.shared.PeriodYm

/** CST 오류 코드 (설계 08 · 08-IMPL) */
class CstErrors private constructor() {
    companion object {
        const val NOT_FOUND: String = "CST-404-001"

        /** 원장 append-only (DB 트리거 메시지와 동일 코드) */
        const val APPEND_ONLY: String = "CST-409-001"
        const val PERIOD_CLOSED: String = "CST-409-002"

        /** 원 원장 행 미도착(순서 역전) - 예외로 트랜잭션을 롤백해 outbox 재시도(지수 백오프)에 맡긴다 (BR-CST-015 ⑤, TC-CST-14) */
        const val ORIGINAL_NOT_POSTED: String = "CST-409-003"
        const val PERIOD_STATE: String = "CST-409-004"

        /** 요율 승인 4-eyes — 등록 · 수정자 ≠ 승인자 */
        const val RATE_SAME_APPROVER: String = "CST-403-001"

        /** CST-01 예산 maker-checker — 작성 · 수정 · 상신자 ≠ 결재자 */
        const val BUDGET_SAME_APPROVER: String = "CST-403-002"

        /** CST-02 요율 적용 기간이 마감된 회계기간에 걸침(소급 금지) */
        const val RATE_PERIOD_CLOSED: String = "CST-409-008"

        /** 요율 상태(DRAFT 만 수정 · 승인 · 반려, APPROVED 만 종료) */
        const val RATE_STATE: String = "CST-409-005"
        const val RATE_DRAFT_EXISTS: String = "CST-409-006"

        /** 승인된 요율과 적용 기간 겹침 */
        const val RATE_OVERLAP: String = "CST-409-007"
        const val INVALID: String = "CST-422-001"
        const val RATE_NOT_FOUND: String = "CST-422-004"
        const val PROGRESS_LIMIT: String = "CST-422-013"

        /** 월 마감: 외화 계약 프로젝트 통화에 평가일(그 달 말일) 유효 환율이 없음 — 빠진 통화 · 프로젝트를 problem+json 에 담는다(묶음 V) */
        const val FX_CLOSE_RATE_MISSING: String = "CST-409-041"

        /** 외화환산손익 → 더존 계정 매핑(V0081) 결정 상태 · 중복 */
        const val FX_ACCOUNT_STATE: String = "CST-409-081"

        /** 외화환산손익 계정 매핑 4-eyes — 등록자 ≠ 승인자 */
        const val FX_ACCOUNT_SAME_APPROVER: String = "CST-403-081"

        /** 전표 생성: 평가일에 유효한 승인된 계정 매핑이 없음 */
        const val FX_ACCOUNT_MAPPING_MISSING: String = "CST-422-081"

        @JvmStatic
        fun period(ym: String?): PeriodYm =
            try {
                PeriodYm.parse(ym)
            } catch (e: IllegalArgumentException) {
                throw DomainException(INVALID, e.message)
            }
    }
}
