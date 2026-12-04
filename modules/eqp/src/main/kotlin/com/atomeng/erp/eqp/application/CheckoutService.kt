package com.atomeng.erp.eqp.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.erp.eqp.adapter.out.persistence.EqpJdbc
import com.atomeng.erp.eqp.adapter.out.persistence.EqpJdbc.EquipmentRow
import com.atomeng.erp.eqp.api.CalibrationValidityPort.ValidityResult
import com.atomeng.erp.eqp.api.EqpEvents
import com.atomeng.erp.eqp.domain.EqpRules
import com.atomeng.erp.eqp.domain.EquipmentStatus
import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import java.math.BigDecimal
import java.sql.Timestamp
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * QR 반출 · 반납 (FR-EQP-007·008, BR-EQP-004·006, 04-IMPL Step 8 · 설계 B5.1).
 * - QR 서명 검증 → 장비 행 잠금(FOR UPDATE) → clientOpId 재전송이면 같은 결과(TC-EQP-004)
 * - 반출일(outAt, KST) 기준 단일 판정기 → 무효면 409 + 대체 장비(TC-EQP-001), 앤빌값 → 422(TC-EQP-007)
 * - 이미 활성 반출이 있으면(오프라인 두 기기) sync_conflict=true 로 기록 + 202 + `eqp.checkout.conflicted`(TC-EQP-003)
 * - 활성 반출 유일성은 부분 유니크 인덱스 ux_active_checkout 이 최종 보장(NFR-EQP-05)
 * - 반납: 사용 일수(KST 양 끝 포함) → `eqp.equipment.returned` 1회(CST 멱등키 rentalId = checkoutId)
 * - EQP-01: 반출 · 반납은 PROJECT 범위 — 호출자가 그 프로젝트 투입 인원(ALL 범위 역할은 통과)
 * - EQP-02: 시각은 서버 시각이 기준. 오프라인 기록 시각(outAt · inAt)은 과거 72시간 이내만 받고, 미래는 거부
 *   (시계 오차 2분까지는 서버 시각으로 맞춤). 검교정 판정 · 사용 일수는 받아들인 시각으로 계산
 */
@Service
class CheckoutService(
    private val eqp: EqpJdbc,
    private val equipment: EquipmentService,
    private val validity: CalibrationValidityService,
    private val alternatives: AlternativeFinder,
    private val outbox: OutboxPublisher,
    private val audit: AuditLog,
    private val actor: CurrentActor,
    private val om: ObjectMapper,
    private val clock: Clock,
    private val access: EqpAccess,
) {

    @JvmRecord
    data class Checkout(
        val clientOpId: UUID?,
        val qrToken: String?,
        val projectId: UUID?,
        val reservationId: UUID?,
        val outAt: Instant?,
        val lat: BigDecimal?,
        val lng: BigDecimal?,
        val preCheck: Map<String, Any?>?,
    )

    @JvmRecord
    data class Return(val inAt: Instant?, val lat: BigDecimal?, val lng: BigDecimal?, val postCheck: Map<String, Any?>?)

    /** status: OK(200) · REPLAYED(200) · CONFLICT_RECORDED(202) */
    @JvmRecord
    data class Result(val status: String?, val body: Map<String, Any?>?)

    @Transactional
    fun checkout(c: Checkout): Result {
        access.requireProject("eqp:checkout:create", c.projectId)
        val by = actor.actorIdOrSystem()
        val scanned = equipment.verifyQr(c.qrToken)
        val e = eqp.lock(scanned.id)           // 같은 장비 반출 직렬화 → 먼저 도착한 건이 정상
        val existing = eqp.jdbc().queryForList("SELECT id, equipment_id FROM eqp.checkout WHERE client_op_id = ?",
            c.clientOpId)
        if (existing.isNotEmpty()) {
            val prevEq = existing[0]["equipment_id"] as UUID
            if (prevEq != e.id) {
                throw DomainException(EqpErrors.INVALID, "clientOpId 가 다른 장비 반출에 이미 쓰였습니다")
            }
            return Result("REPLAYED", body(existing[0]["id"] as UUID?, null))
        }
        val outAt = acceptClientTime(c.outAt, "outAt")
        val on = LocalDate.ofInstant(outAt, EquipmentService.SEOUL)
        val v = validity.validate(e.id, on, c.projectId)
        if (!v.valid) {
            throw CalibrationValidityService.blocked(e.id, v, alternatives.find(e.typeId, on, on, e.id,
                c.projectId, null))
        }
        if (e.status == EquipmentStatus.CAL_DUE && "OVERRIDE" != v.basis) {
            throw DomainException(EqpErrors.STATE, "교정대기(CAL_DUE) 장비는 QA 예외 승인으로만 반출: " + e.code)
        }
        checkAnvil(e, on, c.preCheck)

        val active: List<UUID> = eqp.jdbc().queryForList(
            """
            SELECT id FROM eqp.checkout WHERE equipment_id = ? AND in_at IS NULL AND NOT sync_conflict
            """.trimIndent(),
            UUID::class.java, e.id)
        val id = UuidV7.next()
        if (active.isNotEmpty()) {
            insert(id, e, c, by, outAt, null, v, true)
            outbox.publish(EqpEvents.CheckoutConflicted(id, e.id, c.projectId, active[0]))
            audit.append("EQP", AuditLog.Action.CREATE, "checkout-conflict", id, null,
                mapOf("equipmentId" to e.id, "activeCheckoutId" to active[0], "clientOpId" to c.clientOpId))
            return Result("CONFLICT_RECORDED", body(id, v))
        }
        val reservationId = matchReservation(e, c, on)
        insert(id, e, c, by, outAt, reservationId, v, false)
        if (reservationId != null) {
            eqp.jdbc().update("UPDATE eqp.reservation SET status = 'IN_USE', version = version + 1, updated_at = now() " +
                "WHERE id = ?", reservationId)
        }
        eqp.transition(e, EquipmentStatus.CHECKED_OUT, "CHECKOUT", id, by)
        outbox.publish(EqpEvents.EquipmentCheckedOut(id, e.id, c.projectId, by, outAt))
        return Result("OK", body(id, v))
    }

    private fun insert(id: UUID, e: EquipmentRow, c: Checkout, by: UUID?, outAt: Instant, reservationId: UUID?,
                       v: ValidityResult, conflict: Boolean) {
        eqp.jdbc().update(
            """
            INSERT INTO eqp.checkout(id, equipment_id, reservation_id, project_id, out_by, out_at, out_lat, out_lng,
                                     pre_check, calibration_id, override_id, client_op_id, sync_conflict)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?, ?)
            """.trimIndent(),
            id, e.id, reservationId, c.projectId, by, Timestamp.from(outAt), c.lat, c.lng,
            json(c.preCheck), v.calibrationId, v.overrideId, c.clientOpId, conflict)
    }

    /**
     * EQP-02: 클라이언트(오프라인) 시각 → 기록할 시각. 없으면 서버 시각. 미래(시계 오차 [CLOCK_SKEW] 초과) · 72시간보다
     * 과거면 422 EQP-422-006. 오차 안의 미래 시각은 서버 시각으로 맞춘다(기록 시각이 미래가 되지 않게).
     */
    internal fun acceptClientTime(client: Instant?, field: String): Instant {
        val now = clock.instant()
        if (client == null) {
            return now
        }
        if (client.isAfter(now.plus(CLOCK_SKEW))) {
            throw DomainException(EqpErrors.CLIENT_TIME_OUT_OF_RANGE, "$field 이 서버 시각보다 미래입니다: $client")
                .with("serverTime", now.toString())
        }
        if (client.isBefore(now.minus(MAX_OFFLINE_AGE))) {
            throw DomainException(EqpErrors.CLIENT_TIME_OUT_OF_RANGE,
                "$field 은 서버 시각 기준 72시간 이내여야 합니다(오프라인 허용 오차): $client")
                .with("serverTime", now.toString()).with("maxOfflineHours", MAX_OFFLINE_AGE.toHours())
        }
        return if (client.isAfter(now)) now else client
    }

    /** 예약 매칭: 지정 예약 → 검증, 미지정 → 같은 프로젝트의 그날 활성 예약. 다른 프로젝트 예약 기간이면 409 */
    private fun matchReservation(e: EquipmentRow, c: Checkout, on: LocalDate): UUID? {
        val rows = eqp.jdbc().queryForList(
            """
            SELECT id, project_id FROM eqp.reservation
             WHERE equipment_id = ? AND status IN ('REQUESTED','CONFIRMED') AND period @> ?::date
            """.trimIndent(), e.id,
            EqpJdbc.d(on))
        if (c.reservationId != null) {
            return rows.stream().filter { r -> r["id"]!! == c.reservationId && r["project_id"]!! == c.projectId }
                .map { r -> r["id"] as UUID }.findFirst()
                .orElseThrow {
                    DomainException(EqpErrors.INVALID,
                        "예약이 이 장비 · 프로젝트 · 반출일과 맞지 않습니다: " + c.reservationId)
                }
        }
        for (r in rows) {
            if (r["project_id"]!! != c.projectId) {
                throw DomainException(EqpErrors.RESERVED_BY_OTHER, "다른 프로젝트가 예약한 기간입니다")
                    .with("reservationId", r["id"])
            }
        }
        return if (rows.isEmpty()) null else rows[0]["id"] as UUID?
    }

    /** BR-EQP-006: 유형 규칙의 pre_use_check.anvil {target, tol} — 값 누락 422, 범위 이탈 422 + 교정 의뢰 권고 */
    private fun checkAnvil(e: EquipmentRow, on: LocalDate, preCheck: Map<String, Any?>?) {
        val rule: List<String> = eqp.jdbc().queryForList(
            """
            SELECT pre_use_check::text FROM eqp.calibration_rule
             WHERE type_id = ? AND effective_from <= ? AND (effective_to IS NULL OR ? < effective_to)
               AND pre_use_check -> 'anvil' IS NOT NULL
            """.trimIndent(), String::class.java, e.typeId, EqpJdbc.d(on), EqpJdbc.d(on))
        if (rule.isEmpty()) {
            return
        }
        val anvil: JsonNode
        try {
            anvil = om.readTree(rule[0]).get("anvil")
        } catch (ex: JsonProcessingException) {
            throw IllegalStateException("calibration_rule.pre_use_check JSON 오류", ex)
        }
        val target = anvil.get("target").asDouble()
        val tol = anvil.get("tol").asDouble()
        val raw = preCheck?.get("anvilValue")
        if (raw !is Number) {
            throw DomainException(EqpErrors.INVALID, "테스트 앤빌 값(preCheck.anvilValue) 필수 — 기준 %s±%s"
                .format(fmt(target), fmt(tol)))
        }
        if (!EqpRules.anvilWithin(raw.toDouble(), target, tol)) {
            throw DomainException(EqpErrors.ANVIL_OUT_OF_RANGE, "앤빌값 %s — 기준 %s±%s 이탈, 교정 의뢰 권고"
                .format(fmt(raw.toDouble()), fmt(target), fmt(tol)))
                .with("recommendation", "CALIBRATION_REQUEST").with("target", target).with("tolerance", tol)
        }
    }

    @Transactional
    fun returnEquipment(checkoutId: UUID?, r: Return): Map<String, Any?> {
        val by = actor.actorIdOrSystem()
        val rows: List<UUID> = eqp.jdbc().queryForList("SELECT equipment_id FROM eqp.checkout WHERE id = ?",
            UUID::class.java, checkoutId)
        if (rows.isEmpty()) {
            throw DomainException(EqpErrors.NOT_FOUND, "반출 없음: $checkoutId")
        }
        val e = eqp.lock(rows[0])
        val co = eqp.jdbc().queryForMap(
            """
            SELECT project_id, reservation_id, out_at, in_at, sync_conflict FROM eqp.checkout WHERE id = ? FOR UPDATE
            """.trimIndent(),
            checkoutId)
        access.requireProject("eqp:checkout:create", co["project_id"] as UUID?)
        if (co["in_at"] != null) {
            throw DomainException(EqpErrors.ALREADY_RETURNED, "이미 반납된 반출: $checkoutId")
        }
        if (co["sync_conflict"] as Boolean) {
            throw DomainException(EqpErrors.STATE, "충돌로 기록된 반출은 PM 해결 대상입니다(반납 불가)")
        }
        val outAt = (co["out_at"] as Timestamp).toInstant()
        val inAt = acceptClientTime(r.inAt, "inAt")
        if (inAt.isBefore(outAt)) {
            throw DomainException(EqpErrors.INVALID, "반납 시각이 반출 시각보다 빠릅니다")
        }
        val outOn = LocalDate.ofInstant(outAt, EquipmentService.SEOUL)
        val inOn = LocalDate.ofInstant(inAt, EquipmentService.SEOUL)
        val days = EqpRules.usageDays(outOn, inOn)
        val post: Map<String, Any?> = r.postCheck ?: mapOf()
        val abnormal = true == post["abnormal"]
        eqp.jdbc().update(
            """
            UPDATE eqp.checkout SET in_by = ?, in_at = ?, in_lat = ?, in_lng = ?, post_check = ?::jsonb, usage_days = ?
             WHERE id = ?
            """.trimIndent(), by, Timestamp.from(inAt), r.lat, r.lng, json(post), days, checkoutId)
        val projectId = co["project_id"] as UUID?
        val reservationId = co["reservation_id"] as UUID?
        if (reservationId != null) {
            eqp.jdbc().update("UPDATE eqp.reservation SET status = 'RETURNED', version = version + 1, updated_at = now() " +
                "WHERE id = ? AND status IN ('IN_USE','OVERDUE')", reservationId)
        }
        var faultId: UUID? = null
        if (abnormal) {   // 사후 점검 이상 → 고장 신고 연계(FR-EQP-008)
            faultId = UuidV7.next()
            val symptom: Any? = post.getOrDefault("symptom", "반납 점검 이상")
            eqp.jdbc().update(
                """
                INSERT INTO eqp.fault(id, equipment_id, checkout_id, symptom, reported_by) VALUES (?, ?, ?, ?, ?)
                """.trimIndent(),
                faultId, e.id, checkoutId, symptom.toString(), by)
            eqp.transition(e, EquipmentStatus.BROKEN, "RETURN_FAULT", checkoutId, by)
            outbox.publish(EqpEvents.FaultReported(faultId, e.id, checkoutId))
        } else {
            eqp.transition(e, EquipmentStatus.AVAILABLE, "RETURN", checkoutId, by)
        }
        outbox.publish(EqpEvents.EquipmentReturned(checkoutId, e.id, e.code, projectId, days, inOn))
        val m = LinkedHashMap<String, Any?>()
        m["checkoutId"] = checkoutId
        m["equipmentId"] = e.id
        m["equipmentStatus"] = eqp.get(e.id).status
        m["usageDays"] = days
        m["returnedOn"] = inOn
        m["faultId"] = faultId
        return m
    }

    private fun body(checkoutId: UUID?, v: ValidityResult?): Map<String, Any?> {
        val co = eqp.jdbc().queryForMap(
            """
            SELECT c.id, c.equipment_id, c.project_id, c.reservation_id, c.out_at, c.sync_conflict, c.calibration_id,
                   c.override_id, e.status FROM eqp.checkout c JOIN eqp.equipment e ON e.id = c.equipment_id
             WHERE c.id = ?
            """.trimIndent(), checkoutId)
        val m = LinkedHashMap<String, Any?>()
        m["checkoutId"] = co["id"]
        m["equipmentId"] = co["equipment_id"]
        m["projectId"] = co["project_id"]
        m["reservationId"] = co["reservation_id"]
        m["syncConflict"] = co["sync_conflict"]
        m["equipmentStatus"] = co["status"]
        if (v != null) {
            val cal = LinkedHashMap<String, Any?>()
            cal["basis"] = v.basis
            cal["validUntil"] = v.validUntil
            cal["daysLeft"] = if (v.validUntil == null) null
            else ChronoUnit.DAYS.between(equipment.today(), v.validUntil)
            cal["calibrationId"] = v.calibrationId
            cal["overrideId"] = v.overrideId
            m["calibration"] = cal
        }
        return m
    }

    private fun json(m: Map<String, Any?>?): String {
        try {
            return om.writeValueAsString(m ?: mapOf<String, Any?>())
        } catch (e: JsonProcessingException) {
            throw DomainException(EqpErrors.INVALID, "점검표 JSON 오류")
        }
    }

    companion object {
        /** EQP-02 오프라인 기록 시각 허용 범위: 과거 72시간까지 */
        @JvmField
        val MAX_OFFLINE_AGE: Duration = Duration.ofHours(72)

        /** EQP-02 기기 시계 오차 허용(이 안의 미래 시각은 서버 시각으로 맞춘다, 넘으면 거부) */
        @JvmField
        val CLOCK_SKEW: Duration = Duration.ofMinutes(2)

        private fun fmt(x: Double): String = if (x == Math.rint(x)) x.toLong().toString() else x.toString()
    }
}
