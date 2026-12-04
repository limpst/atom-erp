package com.atomeng.erp.cst.adapter.out.external

import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.cst.application.CstErrors
import com.atomeng.erp.cst.application.FxAccountMappingService
import com.atomeng.erp.cst.application.port.DouzoneVoucherPort
import com.atomeng.erp.cst.application.port.DouzoneVoucherPort.FxRevaluationVoucher
import com.atomeng.erp.cst.application.port.DouzoneVoucherPort.FxRevaluationVoucherRequest
import com.atomeng.erp.cst.application.port.DouzoneVoucherPort.VoucherLine
import java.math.BigDecimal
import java.nio.charset.StandardCharsets
import java.util.UUID
import org.springframework.stereotype.Component

/**
 * 더존 전표 스텁 — 외부 호출 없이 결정적(합성) 전표번호 `DZ-STUB-YYYYMM-xxxxxxxx` 를 돌려준다.
 * 더존 제품·중계 스펙 확정(08-IMPL Step 0·9) 후 실제 Adapter 로 교체한다.
 *
 * 외화환산손익 전표(묶음 V): V0081 계정 매핑(승인된 행)을 읽어 전표 행을 만든다. 번호는 `DZ-STUB-YYYYMM-FXxxxxxxxx`.
 * 상대 계정(외화 계약자산 · 채권)은 매핑 표가 아직 없어 계정 코드를 비워 둔다(⚠️ 확인 필요).
 */
@Component
class StubDouzoneVoucherAdapter(
    private val mappings: FxAccountMappingService,
) : DouzoneVoucherPort {

    override fun syncExpenseVoucher(expenseReportId: UUID?, lineIds: List<UUID>, periodYm: String?,
                                    amountKrw: BigDecimal?, reversal: Boolean): String {
        val seed = expenseReportId.toString() + ":" + lineIds + ":" + reversal
        val h = UUID.nameUUIDFromBytes(seed.toByteArray(StandardCharsets.UTF_8)).toString().substring(0, 8)
        return "DZ-STUB-" + periodYm + "-" + h + (if (reversal) "-R" else "")
    }

    override fun syncFxRevaluationVoucher(request: FxRevaluationVoucherRequest): FxRevaluationVoucher {
        val reversed = request.reversedDifferenceKrw?.takeIf { it.signum() != 0 }
        val posted = request.differenceKrw?.takeIf { it.signum() != 0 }
        val needed = listOfNotNull(reversed, posted).map { gainLossOf(it) }.distinct()
        val found = needed.associateWith { mappings.find(request.companyCode, it, request.valuationDate) }
        val missing = found.filterValues { it == null }.keys.toList()
        if (missing.isNotEmpty()) {
            throw DomainException(CstErrors.FX_ACCOUNT_MAPPING_MISSING,
                "평가일 ${request.valuationDate} 에 유효한 승인된 " + missing.joinToString(" · ") {
                    FxAccountMappingService.label(it) + "(" + it + ")"
                } + " 더존 계정 매핑이 없습니다 — 회사 ${request.companyCode}. 회계 담당이 등록하고 EXEC 가 승인한 뒤 전표를 다시 만드세요")
                .with("companyCode", request.companyCode).with("valuationDate", request.valuationDate.toString())
                .with("missingGainLoss", missing)
        }
        val ref = "${request.currency} ${request.valuationDate} ${request.projectNo ?: ""}".trimEnd()
        val lines = ArrayList<VoucherLine>()
        if (reversed != null) {
            val gl = gainLossOf(reversed)
            val m = found[gl]!!
            // 직전 누계를 거꾸로: 이익(대변)이었으면 차변, 손실(차변)이었으면 대변
            lines.add(VoucherLine(if (gl == FxAccountMappingService.GAIN) DEBIT else CREDIT, m.accountCode, m.accountName,
                reversed.abs(), "외화환산 직전 평가 역분개 $ref"))
        }
        if (posted != null) {
            val gl = gainLossOf(posted)
            val m = found[gl]!!
            lines.add(VoucherLine(if (gl == FxAccountMappingService.GAIN) CREDIT else DEBIT, m.accountCode, m.accountName,
                posted.abs(), "외화환산 ${FxAccountMappingService.label(gl)}(미실현) $ref"))
        }
        val net = lines.fold(BigDecimal.ZERO) { a, l -> if (l.side == DEBIT) a.add(l.amountKrw) else a.subtract(l.amountKrw) }
        if (net.signum() != 0) {
            lines.add(VoucherLine(if (net.signum() > 0) CREDIT else DEBIT, null, COUNTER_ACCOUNT_NAME, net.abs(),
                "외화환산 상대 계정 $ref"))
        }
        val h = UUID.nameUUIDFromBytes(("fx-reval:" + request.revaluationId).toByteArray(StandardCharsets.UTF_8))
            .toString().substring(0, 8)
        return FxRevaluationVoucher("DZ-STUB-" + request.periodYm + "-FX" + h, java.util.List.copyOf(lines))
    }

    companion object {
        const val DEBIT: String = "DEBIT"
        const val CREDIT: String = "CREDIT"

        /** 상대 계정 — 매핑 표가 없다. 실제 더존 연동 전 회계 담당이 정한다 */
        const val COUNTER_ACCOUNT_NAME: String = "외화 계약자산 · 채권(상대 계정 ⚠️ 매핑 없음 · 확인 필요)"

        private fun gainLossOf(diff: BigDecimal): String =
            if (diff.signum() > 0) FxAccountMappingService.GAIN else FxAccountMappingService.LOSS
    }
}
