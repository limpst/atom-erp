package com.atomeng.erp.fcd.api

import java.util.UUID

/**
 * FCD 구독 계약 — cst::api 에 의존하지 않도록 payload 를 FCD 쪽에 고정(모듈 경계: core::api · hrq::api 만 허용).
 * CST 발행 레코드(CstEvents.VoucherSynced)와의 호환은 앱 계약 테스트가 확인한다.
 */
class FcdSubscriptionContracts private constructor() {

    /** cst.voucher.synced — status SYNCED | FAILED, kind POSTED | REVERSED */
    @JvmRecord
    data class CstVoucherSynced(
        val expenseReportId: UUID?, val lineIds: List<UUID>?, val douzoneDocNo: String?, val periodYm: String?,
        val status: String?, val kind: String?,
    ) {
        companion object {
            const val TYPE: String = "cst.voucher.synced"
        }
    }
}
