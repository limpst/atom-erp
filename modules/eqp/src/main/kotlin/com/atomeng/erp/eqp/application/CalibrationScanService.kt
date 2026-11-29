package com.atomeng.erp.eqp.application

import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.erp.eqp.adapter.out.persistence.EqpJdbc
import com.atomeng.erp.eqp.api.EqpEvents
import com.atomeng.erp.eqp.domain.EqpRules
import com.atomeng.erp.eqp.domain.EquipmentStatus
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 일일 검교정 스캔 (FR-EQP-004, 설계 B6 v0.2, 04-IMPL Step 6 CalibrationDueJob).
 * - `eqp.calibration.due-soon`: 현재 유효 교정의 남은 일수 ≤ 기준(60·30·7·0) — 남은 일수 이하인 가장 작은 기준 1회.
 *   멱등키 CAL_DUE_SOON:{equipmentId}:{nextDueOn}:{threshold} (배치 재실행 · 다중 Pod 에도 1회)
 * - `eqp.calibration.expired`: 자기 교정(전역 Override 포함)이 무효가 된 장비 — expiredOn = 마지막 유효 next_due_on + 1.
 *   멱등키 CAL_EXPIRED:{equipmentId}:{expiredOn}. 같은 트랜잭션에서 AVAILABLE · RESERVED → CAL_DUE 전이(이벤트와 별개로 매번 보정)
 *
 * notification_log INSERT … ON CONFLICT DO NOTHING 이 성공한 경우에만 발행한다 → 두 스캔이 겹쳐도 이벤트 1건.
 */
@Service
class CalibrationScanService(
    private val eqp: EqpJdbc,
    private val validity: CalibrationValidityService,
    private val outbox: OutboxPublisher,
    private val actor: CurrentActor,
    @Value("\${atom.eqp.calibration-scan.thresholds:60,30,7,0}") thresholds: List<Int>,
) {

    @JvmRecord
    data class ScanResult(val date: LocalDate?, val dueSoonPublished: Int, val expiredPublished: Int,
                          val movedToCalDue: Int)

    private val thresholds: List<Int> = java.util.Collections.unmodifiableList(ArrayList(thresholds))

    @Transactional
    fun scan(today: LocalDate): ScanResult {
        val by = actor.actorIdOrSystem()
        val maxT = thresholds.stream().max { a, b -> Integer.compare(a, b) }.orElse(0)
        var dueSoon = 0
        var expired = 0
        var moved = 0
        // 교정 대상 · 사용 중(폐기 · 분실 제외) · 교정 이력 1건 이상인 장비
        val ids: List<UUID> = eqp.jdbc().queryForList(
            """
            SELECT e.id FROM eqp.equipment e JOIN eqp.equipment_type t ON t.id = e.type_id
             WHERE t.calibration_required AND e.status NOT IN ('DISPOSED','LOST')
               AND EXISTS (SELECT 1 FROM eqp.calibration c WHERE c.equipment_id = e.id AND c.result <> 'FAIL')
             ORDER BY e.code
            """.trimIndent(), UUID::class.java)
        for (id in ids) {
            val e = eqp.lock(id)
            val v = validity.own(e, today, null, true)
            if (v.valid) {
                if ("CALIBRATION" != v.basis) {
                    continue   // 전역 Override 로 유효 — 만료 알림은 Override 종료 뒤
                }
                val daysLeft = ChronoUnit.DAYS.between(today, v.validUntil)
                if (daysLeft > maxT) {
                    continue
                }
                val t = EqpRules.threshold(daysLeft, thresholds)
                if (t.isPresent && claim("CAL_DUE_SOON:%s:%s:%d".format(id, v.validUntil, t.get()), "CAL_DUE_SOON",
                        id, v.validUntil, t.get())) {
                    val ev = outbox.publish(EqpEvents.CalibrationDueSoon(id, e.code, v.validUntil,
                        daysLeft.toInt(), t.get()))
                    stamp("CAL_DUE_SOON:%s:%s:%d".format(id, v.validUntil, t.get()), ev)
                    dueSoon++
                }
                continue
            }
            if ("EQP_CAL_EXPIRED" != v.reason) {
                continue   // FAIL 이후 등 — 만료가 아닌 무효는 calibration.recorded(FAIL) 경로가 처리
            }
            val lastDue = validity.lastValidDue(id, today)
            if (lastDue.isEmpty) {
                continue   // 아직 유효 기간 시작 전(미래 교정만 있음)
            }
            if (e.status == EquipmentStatus.AVAILABLE || e.status == EquipmentStatus.RESERVED) {
                eqp.transition(e, EquipmentStatus.CAL_DUE, "CAL_EXPIRED", null, by)
                moved++
            }
            val expiredOn = lastDue.get().plusDays(1)
            val key = "CAL_EXPIRED:%s:%s".format(id, expiredOn)
            if (claim(key, "CAL_EXPIRED", id, expiredOn, null)) {
                val checkouts: List<UUID> = eqp.jdbc().queryForList(
                    """
                    SELECT id FROM eqp.checkout WHERE equipment_id = ? AND in_at IS NULL AND NOT sync_conflict
                     ORDER BY out_at
                    """.trimIndent(), UUID::class.java, id)
                val reservations: List<UUID> = eqp.jdbc().queryForList(
                    """
                    SELECT id FROM eqp.reservation WHERE equipment_id = ?
                       AND status IN ('REQUESTED','CONFIRMED','IN_USE','OVERDUE') AND upper(period) > ?
                     ORDER BY lower(period)
                    """.trimIndent(), UUID::class.java, id, EqpJdbc.d(today))
                val ev = outbox.publish(EqpEvents.CalibrationExpired(id, e.code, expiredOn, checkouts,
                    reservations))
                stamp(key, ev)
                expired++
            }
        }
        return ScanResult(today, dueSoon, expired, moved)
    }

    private fun claim(key: String, kind: String, equipmentId: UUID?, refDate: LocalDate?, threshold: Int?): Boolean =
        eqp.jdbc().update(
            """
            INSERT INTO eqp.notification_log(idempotency_key, kind, equipment_id, ref_date, threshold_days)
            VALUES (?, ?, ?, ?, ?) ON CONFLICT (idempotency_key) DO NOTHING
            """.trimIndent(),
            key, kind, equipmentId, EqpJdbc.d(refDate), threshold) == 1

    private fun stamp(key: String, eventId: UUID?) {
        eqp.jdbc().update("UPDATE eqp.notification_log SET event_id = ? WHERE idempotency_key = ?", eventId, key)
    }
}
