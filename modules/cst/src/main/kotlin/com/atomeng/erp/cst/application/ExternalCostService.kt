package com.atomeng.erp.cst.application

import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.common.events.ProcessedEvents
import com.atomeng.erp.cst.adapter.out.persistence.CstJdbc
import com.atomeng.erp.cst.adapter.out.persistence.CstJdbc.LedgerRow
import com.atomeng.erp.cst.api.CstEvents
import com.atomeng.erp.cst.api.CstSubscriptionContracts.EqpEquipmentReturned
import com.atomeng.erp.cst.api.CstSubscriptionContracts.FcdExpensePosted
import com.atomeng.erp.cst.api.CstSubscriptionContracts.FcdExpenseReversed
import com.atomeng.erp.cst.application.CostLedgerService.CostPosting
import com.atomeng.erp.cst.application.port.DouzoneVoucherPort
import com.atomeng.erp.cst.domain.shared.PeriodYm
import java.math.BigDecimal
import java.nio.charset.StandardCharsets
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.util.Optional
import java.util.UUID
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

/**
 * 외부 모듈 원가 구독 스텁 처리 (설계 08 B6 v0.4):
 * - `fcd.expense.posted` → EXPENSE 원장 행(source_id = lineId), 멱등키 (lineId, eventType), 더존 전표(스텁) 후
 *   `cst.voucher.synced` 발행. 공급가(amountKrw)만 원가, 부가세(vatKrw)는 매입세액으로 원가 제외
 * - `fcd.expense.reversed` → 해당 EXPENSE 행 역분개(BR-CST-003). 원 행 미도착이면 재시도
 * - `eqp.equipment.returned` → EQUIP_USE 행 = 일수 × EQUIP_DAILY(장비코드, 반납일) (FR-CST-007, P2)
 */
@Service
class ExternalCostService(
    private val ledger: CostLedgerService,
    private val jdbc: CstJdbc,
    private val rates: RateService,
    private val douzone: DouzoneVoucherPort,
    private val processed: ProcessedEvents,
    private val outbox: OutboxPublisher,
    private val clock: Clock,
) {

    private fun firstTime(key: String): Boolean =
        processed.markProcessed(FCD_KEY_CONSUMER, UUID.nameUUIDFromBytes(key.toByteArray(StandardCharsets.UTF_8)))

    @Transactional(propagation = Propagation.MANDATORY)
    fun onExpensePosted(e: FcdExpensePosted): Optional<LedgerRow> {
        if (e.amountKrw == null || e.amountKrw.signum() <= 0) {
            throw DomainException(CstErrors.INVALID, "fcd.expense.posted amountKrw > 0 필요: line=" + e.lineId)
        }
        if (!firstTime(e.lineId.toString() + ":" + FcdExpensePosted.TYPE)) {
            return Optional.empty()
        }
        val row = ledger.postCost(CostPosting("EXPENSE", e.lineId, e.projectId, e.wbsCode,
            e.costElement, e.txnDate, PeriodYm.of(e.txnDate!!), e.amountKrw, null, e.employeeId,
            e.cardTxnKey, java.util.List.of()))
        row.ifPresent { r -> voucher(e.expenseReportId, e.lineId, r, false) }
        return row
    }

    @Transactional(propagation = Propagation.MANDATORY)
    fun onExpenseReversed(e: FcdExpenseReversed): Optional<LedgerRow> {
        val original = jdbc.findPosted("EXPENSE", e.lineId).orElseThrow {
            DomainException(CstErrors.ORIGINAL_NOT_POSTED,
                "[" + CstErrors.ORIGINAL_NOT_POSTED + "] 원 경비 원장 행 미도착 — 재시도 대기: lineId=" + e.lineId)
        }
        if (!firstTime(e.lineId.toString() + ":" + FcdExpenseReversed.TYPE)) {
            return Optional.empty()
        }
        val on: LocalDate = e.reversedOn ?: LocalDate.now(clock.withZone(SEOUL))
        val rev = ledger.reverse(original, PeriodYm.of(on), "fcd:" + e.lineId + ":reversed")
        rev.ifPresent { r -> voucher(e.expenseReportId, e.lineId, r, true) }
        return rev
    }

    private fun voucher(reportId: UUID?, lineId: UUID?, row: LedgerRow, reversal: Boolean) {
        var docNo: String? = null
        var status = "SYNCED"
        var error: String? = null
        try {
            docNo = douzone.syncExpenseVoucher(reportId, java.util.List.of(lineId!!), row.periodYm, row.amountKrw, reversal)
        } catch (ex: RuntimeException) {
            status = "FAILED"
            error = ex.message.toString()
            log.warn("더존 전표 동기화 실패 report={} line={}: {}", reportId, lineId, error)
        }
        val kind = if (reversal) "REVERSED" else "POSTED"
        jdbc.insertVoucherSync(UuidV7.next(), reportId, java.util.List.of(lineId!!), kind, row.periodYm, docNo, status, error)
        outbox.publish(CstEvents.VoucherSynced(reportId, java.util.List.of(lineId), docNo, row.periodYm, status, kind))
    }

    @Transactional(propagation = Propagation.MANDATORY)
    fun onEquipmentReturned(e: EqpEquipmentReturned): Optional<LedgerRow> {
        if (e.days <= 0) {
            throw DomainException(CstErrors.INVALID, "eqp.equipment.returned days > 0: rental=" + e.rentalId)
        }
        val daily = rates.resolve("EQUIP_DAILY", e.equipmentCode, e.returnedOn)
        val amount = daily.multiply(BigDecimal.valueOf(e.days.toLong()))
        return ledger.postCost(CostPosting("EQUIP", e.rentalId, e.projectId, null, "EQUIP_USE", e.returnedOn,
            PeriodYm.of(e.returnedOn!!), amount, BigDecimal.valueOf(e.days.toLong()), null,
            "eqp:" + e.equipmentCode, java.util.List.of()))
    }

    companion object {
        private val log = LoggerFactory.getLogger(ExternalCostService::class.java)
        private val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")
        const val FCD_KEY_CONSUMER: String = "cst.fcd-expense:key"
    }
}
