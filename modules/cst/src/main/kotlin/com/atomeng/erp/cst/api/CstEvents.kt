package com.atomeng.erp.cst.api

import com.atomeng.common.events.DomainEvent
import java.math.BigDecimal
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.util.UUID

/** CST 발행 이벤트 (설계 08 B6 정본 이름). payload = 레코드 컴포넌트. */
class CstEvents private constructor() {

    /**
     * cst.voucher.synced (v0.4) — FCD 경비가 CST 원장에 전기되고 더존 전표로 동기화된 결과. 소비: FCD(정산 상태 갱신).
     * status = SYNCED | FAILED, kind = POSTED | REVERSED
     */
    @JvmRecord
    data class VoucherSynced(val expenseReportId: UUID?, val lineIds: List<UUID>?, val douzoneDocNo: String?,
                             val periodYm: String?, val status: String?, val kind: String?) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "ExpenseReport"
        override fun aggregateId(): UUID? = expenseReportId

        companion object {
            const val TYPE: String = "cst.voucher.synced"
        }
    }

    /** cst.period.closed — 소비: HRQ(타임시트 잠금) */
    @JvmRecord
    data class PeriodClosed(val periodYm: String?) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "AccountingPeriod"
        override fun aggregateId(): UUID =
            UUID.nameUUIDFromBytes(("cst-period:" + periodYm).toByteArray(StandardCharsets.UTF_8))

        companion object {
            const val TYPE: String = "cst.period.closed"
        }
    }

    /** cst.ledger.corrected (설계 B5.4 선택) — 타임시트 정정 역분개+재전기 완료, EVM 재계산 트리거 */
    @JvmRecord
    data class LedgerCorrected(val projectId: UUID?, val timesheetKey: UUID?, val newRevision: Int, val periodYm: String?,
                               val reversalEntryId: UUID?, val repostEntryId: UUID?) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Project"
        override fun aggregateId(): UUID? = projectId

        companion object {
            const val TYPE: String = "cst.ledger.corrected"
        }
    }
    // ------------------------------------------------------------------ 청구 · 수금 (docs/CST_BILLING_COLLECTION_DESIGN.md §11)

    /** cst.invoice.issued — 청구 발행. 소비: PTL(고객 포털 청구 표시) · SAL(계약 기성 진행). 입금자 표기 · 계좌 별칭은 싣지 않는다 */
    @JvmRecord
    data class InvoiceIssued(val invoiceId: UUID?, val invoiceNo: String?, val projectId: UUID?, val clientId: UUID?,
                             val issueDate: LocalDate?, val supplyKrw: BigDecimal?, val vatKrw: BigDecimal?,
                             val totalKrw: BigDecimal?) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Invoice"
        override fun aggregateId(): UUID? = invoiceId

        companion object {
            const val TYPE: String = "cst.invoice.issued"
        }
    }

    /** cst.receipt.allocated — 배분 확정(양수) · 역분개(음수). 소비: 내 할 일(대기 건 닫기) · 감사 */
    @JvmRecord
    data class ReceiptAllocated(val allocationId: UUID?, val invoiceId: UUID?, val receiptId: UUID?,
                                val amountKrw: BigDecimal?, val reversalOf: UUID?, val confirmedBy: UUID?) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Invoice"
        override fun aggregateId(): UUID? = invoiceId

        companion object {
            const val TYPE: String = "cst.receipt.allocated"
        }
    }

    /** cst.invoice.settled — 순 배분 합이 청구 합계가 된 순간(배분 1건당 최대 1회). 소비: PTL · 수익성 MV */
    @JvmRecord
    data class InvoiceSettled(val invoiceId: UUID?, val invoiceNo: String?, val projectId: UUID?, val clientId: UUID?,
                              val totalKrw: BigDecimal?, val settledOn: LocalDate?, val allocationId: UUID?) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Invoice"
        override fun aggregateId(): UUID? = invoiceId

        companion object {
            const val TYPE: String = "cst.invoice.settled"
        }
    }

    /** cst.invoice.reopened — 전액 입금이던 청구가 역분개로 다시 미수가 됨. 소비: PTL · 독촉 배치 */
    @JvmRecord
    data class InvoiceReopened(val invoiceId: UUID?, val invoiceNo: String?, val openKrw: BigDecimal?,
                               val allocationId: UUID?) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Invoice"
        override fun aggregateId(): UUID? = invoiceId

        companion object {
            const val TYPE: String = "cst.invoice.reopened"
        }
    }

    /** cst.invoice.voided — 청구 취소. 소비: PTL · SAL */
    @JvmRecord
    data class InvoiceVoided(val invoiceId: UUID?, val invoiceNo: String?, val reason: String?) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Invoice"
        override fun aggregateId(): UUID? = invoiceId

        companion object {
            const val TYPE: String = "cst.invoice.voided"
        }
    }
}
