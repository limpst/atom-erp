package com.atomeng.erp.cst.application.port

import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

/** 더존 전표 동기화 포트 (FR-CST-013, Step 9). 실제 Adapter(중계 테이블 dz_if.*)는 미구현 — 현재 스텁 */
interface DouzoneVoucherPort {

    /** @return 더존 전표번호. 실패 시 예외 */
    fun syncExpenseVoucher(expenseReportId: UUID?, lineIds: List<UUID>, periodYm: String?, amountKrw: BigDecimal?,
                           reversal: Boolean): String

    /**
     * 외화환산손익 전표(묶음 V, V0081 계정 매핑). 원장과 같게 "직전 평가 역분개 + 새 누계" 를 전표 행으로 만든다.
     * 계정 코드는 평가일에 유효한 승인 매핑(cst.fx_account_mapping — 이익 · 손실 · 상대 계정 COUNTER_ASSET)에서 읽는다.
     * @throws com.atomeng.common.core.error.DomainException 매핑이 없으면 CST-422-081
     */
    fun syncFxRevaluationVoucher(request: FxRevaluationVoucherRequest): FxRevaluationVoucher

    /**
     * 환산손익 전표 요청. 금액은 누계 환산 차이(KRW, 이익 + · 손실 −).
     * reversedDifferenceKrw = 이번 평가가 역분개한 직전 누계(없으면 null), differenceKrw = 새로 기록한 누계(0 이면 null).
     */
    @JvmRecord
    data class FxRevaluationVoucherRequest(
        val revaluationId: UUID,
        val companyCode: String,
        val projectNo: String?,
        val currency: String,
        val valuationDate: LocalDate,
        val periodYm: String,
        val reversedDifferenceKrw: BigDecimal?,
        val differenceKrw: BigDecimal?,
    )

    /** 전표 행 — side DEBIT · CREDIT. 묶음 AA(V0088) 부터 스텁은 상대 계정 코드도 채운다. null 은 옛 기록(묶음 V) 호환용 */
    @JvmRecord
    data class VoucherLine(val side: String, val accountCode: String?, val accountName: String, val amountKrw: BigDecimal,
                           val memo: String)

    @JvmRecord
    data class FxRevaluationVoucher(val docNo: String, val lines: List<VoucherLine>)
}
