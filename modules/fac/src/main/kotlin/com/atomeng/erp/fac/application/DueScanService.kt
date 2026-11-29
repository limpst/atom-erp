package com.atomeng.erp.fac.application

import com.atomeng.common.events.OutboxPublisher
import com.atomeng.erp.fac.adapter.out.persistence.FacJdbc
import com.atomeng.erp.fac.api.FacEvents
import com.atomeng.erp.fac.domain.model.FacTypes.DueStatus
import java.time.Clock
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 도래 스캔 (02-IMPL Step 11, FR-FAC-012, BR-FAC-008, TC-FAC-006).
 * 남은 일수 ≤ threshold 인 가장 작은 threshold 하나만 발행 — 스캔이 하루 빠져도 다음 날 보충 발행.
 * 멱등키 {buildingId}:{type}:{dueDate}:{threshold} INSERT 성공 시에만 이벤트 → 같은 날 2회 실행해도 1건.
 */
@Service
class DueScanService(
    private val jdbc: FacJdbc,
    private val outbox: OutboxPublisher,
    private val clock: Clock,
    @Value("\${atom.fac.due-scan.thresholds:180,90,30}") thresholds: List<Int>,
) {

    @JvmRecord
    data class ScanResult(val approaching: Int, val overdue: Int)

    private val thresholds: List<Int> = thresholds.sorted() // 30, 90, 180

    @Transactional
    fun scan(): ScanResult {
        val today = LocalDate.now(clock.withZone(CycleRecomputeService.SEOUL))
        var approaching = 0
        var overdue = 0
        for (d in jdbc.allActiveDues()) {
            val daysLeft = ChronoUnit.DAYS.between(today, d.dueDate)
            val current = DueStatus.valueOf(d.status!!)
            if (daysLeft < 0) {
                val key = key(d, 0)
                if (jdbc.insertNotificationIfAbsent(key, d.id, 0)) {
                    jdbc.advanceDue(d.id, DueStatus.OVERDUE, 0)
                    outbox.publish(FacEvents.InspectionOverdue(d.buildingId, d.inspectionType, d.dueDate))
                    overdue++
                }
                continue
            }
            val threshold: Int = thresholds.firstOrNull { t -> daysLeft <= t } ?: continue
            val next = DueStatus.approaching(threshold)
            if (current.rank() >= next.rank()) {
                continue // 퇴행 방지
            }
            val key = key(d, threshold)
            if (jdbc.insertNotificationIfAbsent(key, d.id, threshold)) {
                jdbc.advanceDue(d.id, next, threshold)
                outbox.publish(FacEvents.InspectionDueApproaching(d.buildingId, d.inspectionType,
                    d.dueDate, threshold, key))
                approaching++
            }
        }
        return ScanResult(approaching, overdue)
    }

    companion object {
        @JvmStatic
        fun key(d: FacJdbc.DueRow, threshold: Int): String =
            "%s:%s:%s:%d".format(d.buildingId, d.inspectionType, d.dueDate, threshold)
    }
}
