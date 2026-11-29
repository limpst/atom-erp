package com.atomeng.erp.cst.application

/** CST 청구 · 수금 · 대사 오류 코드 (docs/CST_BILLING_COLLECTION_DESIGN.md). DB 트리거 메시지와 같은 번호를 쓴다. */
class BillingErrors private constructor() {
    companion object {
        const val NOT_FOUND: String = "CST-404-020"

        /** 두 사람 규칙 — 제안자 = 확정 · 반려 · 역분개자 */
        const val SAME_PERSON: String = "CST-403-010"
        const val INVOICE_HAS_RECEIPTS: String = "CST-409-021"
        const val INVOICE_NOT_ISSUED: String = "CST-409-024"
        const val OVER_INVOICE: String = "CST-409-025"
        const val OVER_RECEIPT: String = "CST-409-026"

        /** 제안 상태(PENDING 만 확정 · 반려) */
        const val PROPOSAL_STATE: String = "CST-409-027"
        const val PROPOSAL_EXISTS: String = "CST-409-028"
        const val ALREADY_REVERSED: String = "CST-409-029"

        /** 통장 줄: 이미 확정된 계정을 다시 확정 — 바꾸려면 사유와 함께 재확정(force) */
        const val LINE_CONFIRMED: String = "CST-409-035"
        const val INVALID: String = "CST-422-021"
    }
}
