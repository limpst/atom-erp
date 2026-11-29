package com.atomeng.erp.cst.application

import com.atomeng.common.core.error.DomainException
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.common.events.ProcessedEvents
import com.atomeng.erp.cst.adapter.out.persistence.CstJdbc
import com.atomeng.erp.cst.adapter.out.persistence.CstJdbc.LedgerRow
import com.atomeng.erp.cst.api.CstEvents
import com.atomeng.erp.cst.application.CostLedgerService.LaborPosting
import com.atomeng.erp.cst.domain.shared.PeriodYm
import com.atomeng.erp.hrq.api.HrqEvents
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.util.UUID
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

/**
 * HRQ 타임시트 → 인건비 원장 (FR-CST-004, BR-CST-015, BR-HRQ-013·014).
 * - `hrq.timesheet.confirmed`: 인건비 원가 전기의 **유일한** 원천 — 라인(entryId)마다 TIMESHEET 1행
 * - `hrq.timesheet.corrected`: 직전 리비전 행 REVERSAL + 새 리비전 TIMESHEET 재전기, 한 트랜잭션,
 *   업무 멱등키 (timesheetKey, newRevision). 원 행이 아직 없으면 CST-409-003 예외 → 롤백 → outbox 재시도(보류 큐)
 *
 * 호출자(이벤트 리스너)의 트랜잭션 = outbox Relay 의 이벤트 1건 트랜잭션.
 */
@Service
class LaborPostingService(
    private val ledger: CostLedgerService,
    private val jdbc: CstJdbc,
    private val processed: ProcessedEvents,
    private val outbox: OutboxPublisher,
) {

    enum class CorrectionOutcome { APPLIED, DUPLICATE }

    /** @return 새로 기록한 행 수 */
    @Transactional(propagation = Propagation.MANDATORY)
    fun onConfirmed(e: HrqEvents.TimesheetConfirmed): Int {
        val req = requested(e.postingPeriod, e.date)
        var posted = 0
        for (line in e.lines) {
            val r = ledger.postLabor(LaborPosting(line.entryId, line.projectId, line.wbsCode,
                e.employeeId, e.date, line.workType, line.hours, req,
                line.timesheetKey.toString() + ":" + line.revision))
            posted += if (r.isPresent) 1 else 0
        }
        return posted
    }

    @Transactional(propagation = Propagation.MANDATORY)
    fun onCorrected(e: HrqEvents.TimesheetCorrected): CorrectionOutcome {
        val key = correctionKey(e)
        if (e.idempotencyKey != null && e.idempotencyKey != key) {
            log.warn("hrq.timesheet.corrected idempotencyKey 불일치(payload={}, 계산={}) — 계산값 사용", e.idempotencyKey, key)
        }
        val original = jdbc.findPosted("TIMESHEET", e.previousEntryId).orElseThrow {
            DomainException(CstErrors.ORIGINAL_NOT_POSTED,
                "[" + CstErrors.ORIGINAL_NOT_POSTED + "] 원 원장 행 미도착(순서 역전) — 재시도 대기: previousEntryId=" +
                    e.previousEntryId)
        }
        if (!processed.markProcessed(CORRECTION_KEY_CONSUMER,
                UUID.nameUUIDFromBytes(key.toByteArray(StandardCharsets.UTF_8)))) {
            return CorrectionOutcome.DUPLICATE
        }
        val originalHours = original.hours
        if (e.previousHours != null && originalHours != null && originalHours.compareTo(e.previousHours) != 0) {
            log.warn("정정 previousHours({}) 와 원장 시간({}) 불일치 — 원장 값으로 역분개 key={}", e.previousHours,
                originalHours, key)
        }
        val req = requested(e.postingPeriod, e.workDate)
        val rev = ledger.reverse(original, req, key)
        val repost = ledger.postLabor(LaborPosting(e.newEntryId, e.projectId, e.wbsCode,
            e.employeeId, e.workDate, e.workType, e.newHours, req, key))
        val period: String? = repost.map { it.periodYm }.or { rev.map { it.periodYm } }.orElse(req.value())
        outbox.publish(CstEvents.LedgerCorrected(e.projectId, e.timesheetKey, e.newRevision, period,
            rev.map { it.id }.orElse(null), repost.map { it.id }.orElse(null)))
        return CorrectionOutcome.APPLIED
    }

    companion object {
        private val log = LoggerFactory.getLogger(LaborPostingService::class.java)

        /** 업무 멱등키 가드(core.processed_event 재사용, event_id = UUID(nameUUIDFromBytes(key))) */
        const val CORRECTION_KEY_CONSUMER: String = "cst.timesheet-corrected:key"

        @JvmStatic
        internal fun requested(postingPeriod: String?, workDate: LocalDate?): PeriodYm =
            if (PeriodYm.isValid(postingPeriod)) PeriodYm.parse(postingPeriod) else PeriodYm.of(workDate!!)

        @JvmStatic
        fun correctionKey(e: HrqEvents.TimesheetCorrected): String = e.timesheetKey.toString() + ":" + e.newRevision
    }
}
