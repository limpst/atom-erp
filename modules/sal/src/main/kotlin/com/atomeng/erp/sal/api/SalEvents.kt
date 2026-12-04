package com.atomeng.erp.sal.api

import com.atomeng.common.events.DomainEvent
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

/**
 * SAL 발행 이벤트 (설계 01 B6 v0.3 정본 이름). payload = 레코드 컴포넌트.
 * `sal.contract.signed` 필드는 08 CST 구독 계약(cst::api CstSubscriptionContracts.SalContractSigned)과 같아야 한다 —
 * 계약 테스트(apps SalCstContractTest)가 JSON 왕복(알 수 없는 필드 = 실패)으로 확인한다.
 */
class SalEvents private constructor() {

    /** sal.bid-notice.collected — 신규 공고 수집(적합도 점수 · 알림 트리거). fitScore 는 Step 11 전까지 null */
    @JvmRecord
    data class BidNoticeCollected(val bidNoticeId: UUID?, val bidNo: String?, val bidSeq: String?, val fitScore: Int?,
                                  val isNew: Boolean) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "BidNotice"
        override fun aggregateId(): UUID? = bidNoticeId

        companion object {
            const val TYPE = "sal.bid-notice.collected"
        }
    }

    /** sal.opportunity.stage-changed — 단계 이동(CST 예측 · 대시보드) */
    @JvmRecord
    data class OpportunityStageChanged(val opportunityId: UUID?, val from: String?, val to: String?) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Opportunity"
        override fun aggregateId(): UUID? = opportunityId

        companion object {
            const val TYPE = "sal.opportunity.stage-changed"
        }
    }

    /** sal.estimate.issued — 견적 발행(PTL 고객 공유). documentId 는 RPT 렌더 포트 연동 전 null */
    @JvmRecord
    data class EstimateIssued(val estimateId: UUID?, val opportunityId: UUID?, val estimateNo: String?, val version: Int,
                              val offerAmount: BigDecimal?, val vat: BigDecimal?, val documentId: UUID?) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Estimate"
        override fun aggregateId(): UUID? = estimateId

        companion object {
            const val TYPE = "sal.estimate.issued"
        }
    }

    /**
     * sal.contract.ready-to-sign (v0.3) — 계약서 초안이 사내 결재(EXEC) 승인되어 고객 서명 대기로 전이될 때 1회(PTL 전자서명 요청).
     * contractDocId 는 계약서 문서(core.attachment) — 렌더 연동 전 scan_attachment_id 또는 null.
     */
    @JvmRecord
    data class ContractReadyToSign(val contractId: UUID?, val clientId: UUID?, val contractDocId: UUID?,
                                   val amountKrw: BigDecimal?, val signDeadline: LocalDate?,
                                   val signers: List<String>?) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Contract"
        override fun aggregateId(): UUID? = contractId

        companion object {
            const val TYPE = "sal.contract.ready-to-sign"
        }
    }

    /** 견적 산출내역 1줄(실행예산 초안 원천) — LABOR: workItem × grade 인·일 / EXPENSE: 경비 항목 */
    @JvmRecord
    data class EstimateLine(val lineType: String?, val workItem: String?, val grade: String?, val manDays: BigDecimal?,
                            val unitPrice: BigDecimal?, val quantity: BigDecimal?, val amount: BigDecimal?)

    /**
     * sal.contract.signed — 고객 서명 기록 → core.project 생성(같은 트랜잭션) 후 1회. 구독: CST(실행예산 초안 TC-CST-01) · HRQ · FAC · PTL.
     * amount = 자사 지분 원화 금액(amount_krw × joint_share/100). estimateLines = 견적 산출내역(없으면 빈 목록).
     */
    @JvmRecord
    data class ContractSigned(val contractId: UUID?, val projectId: UUID?, val projectNo: String?, val clientId: UUID?,
                              val facilityIds: List<UUID>?, val estimateId: UUID?, val amount: BigDecimal?,
                              val currency: String?, val jointShare: BigDecimal?, val signedDate: LocalDate?,
                              val startDate: LocalDate?, val endDate: LocalDate?,
                              val estimateLines: List<EstimateLine>?) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Contract"
        override fun aggregateId(): UUID? = contractId

        companion object {
            const val TYPE = "sal.contract.signed"
        }
    }
}
