package com.atomeng.erp.fcd.api

import com.atomeng.common.events.DomainEvent
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

/**
 * FCD 발행 이벤트 (설계 12 B6). payload = 레코드 컴포넌트.
 * `fcd.expense.posted`/`reversed` 의 필드는 08 CST 구독 계약(cst::api CstSubscriptionContracts)과
 * 같아야 한다 — 계약 테스트(apps FcdCstContractTest)가 JSON 왕복으로 확인한다.
 */
class FcdEvents private constructor() {

    /** fcd.expense.posted — 정산 라인 1건 = 이벤트 1건(CST 멱등키 lineId). amountKrw = 원가(공제 시 공급가, 불공제 시 합계) */
    @JvmRecord
    data class ExpensePosted(
        val expenseReportId: UUID?, val lineId: UUID?, val projectId: UUID?, val wbsCode: String?, val costElement: String?,
        val amountKrw: BigDecimal?, val vatKrw: BigDecimal?, val txnDate: LocalDate?, val cardTxnKey: String?,
        val employeeId: UUID?,
    ) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "ExpenseReport"
        override fun aggregateId(): UUID? = expenseReportId

        companion object {
            const val TYPE: String = "fcd.expense.posted"
        }
    }

    /** fcd.expense.reversed — 전기된 라인 역분개(부당 판정 · 오류, BR-FCD-016) */
    @JvmRecord
    data class ExpenseReversed(val expenseReportId: UUID?, val lineId: UUID?, val reason: String?, val reversedOn: LocalDate?) :
        DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "ExpenseReport"
        override fun aggregateId(): UUID? = expenseReportId

        companion object {
            const val TYPE: String = "fcd.expense.reversed"
        }
    }

    /** fcd.import.committed — 배치 확정(건수) */
    @JvmRecord
    data class ImportCommitted(val batchId: UUID?, val channel: String?, val counts: Map<String, Int>?, val txnTouched: Int) :
        DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "ImportBatch"
        override fun aggregateId(): UUID? = batchId

        companion object {
            const val TYPE: String = "fcd.import.committed"
        }
    }

    /** fcd.import.rollback-completed — 배치 롤백(설계 이름 fcd.import.rolled-back 은 이벤트 이름 규칙상 과거형 끝단어가 'back' 이라 변경) */
    @JvmRecord
    data class ImportRolledBack(
        val batchId: UUID?, val removedTxnIds: List<UUID>?, val keptTxnIds: List<UUID>?, val reason: String?,
    ) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "ImportBatch"
        override fun aggregateId(): UUID? = batchId

        companion object {
            const val TYPE: String = "fcd.import.rollback-completed"
        }
    }

    /** fcd.risk.scored — 등급이 바뀐 경우에만 외부 공개(설계 B6) */
    @JvmRecord
    data class RiskScored(
        val txnId: UUID?, val score: Int, val grade: String?, val prevGrade: String?, val topReasons: List<String>?,
        val rulesetVersion: String?,
    ) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Transaction"
        override fun aggregateId(): UUID? = txnId

        companion object {
            const val TYPE: String = "fcd.risk.scored"
        }
    }

    /** fcd.case.opened — 판정 전 표현은 "확인이 필요한 사용"(F12) */
    @JvmRecord
    data class CaseOpened(
        val caseId: UUID?, val caseNo: String?, val txnIds: List<UUID>?, val grade: String?, val score: Int,
        val subjectEmployeeId: UUID?, val auditSample: Boolean,
    ) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Case"
        override fun aggregateId(): UUID? = caseId

        companion object {
            const val TYPE: String = "fcd.case.opened"
        }
    }

    /** fcd.case.resolved — 판정(사람) 결과 · 피드백 라벨 */
    @JvmRecord
    data class CaseResolved(val caseId: UUID?, val caseNo: String?, val label: String?, val txnIds: List<UUID>?) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Case"
        override fun aggregateId(): UUID? = caseId

        companion object {
            const val TYPE: String = "fcd.case.resolved"
        }
    }

    /** fcd.card.deactivation-flagged — 퇴사 등으로 정지 검토 표시(자동 정지 없음, BR-FCD-014) */
    @JvmRecord
    data class CardDeactivationFlagged(
        val cardId: UUID?, val holderEmployeeId: UUID?, val resignedOn: LocalDate?, val reason: String?,
    ) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Card"
        override fun aggregateId(): UUID? = cardId

        companion object {
            const val TYPE: String = "fcd.card.deactivation-flagged"
        }
    }
}
