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

        @JvmStatic
        fun period(ym: String?): PeriodYm =
            try {
                PeriodYm.parse(ym)
            } catch (e: IllegalArgumentException) {
                throw DomainException(INVALID, e.message)
            }
    }
}
