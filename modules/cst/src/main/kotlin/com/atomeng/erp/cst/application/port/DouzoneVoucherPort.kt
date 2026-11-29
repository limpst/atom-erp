package com.atomeng.erp.cst.application.port

import java.math.BigDecimal
import java.util.UUID

/** 더존 전표 동기화 포트 (FR-CST-013, Step 9). 실제 Adapter(중계 테이블 dz_if.*)는 미구현 — 현재 스텁 */
interface DouzoneVoucherPort {

    /** @return 더존 전표번호. 실패 시 예외 */
    fun syncExpenseVoucher(expenseReportId: UUID?, lineIds: List<UUID>, periodYm: String?, amountKrw: BigDecimal?,
                           reversal: Boolean): String
}
