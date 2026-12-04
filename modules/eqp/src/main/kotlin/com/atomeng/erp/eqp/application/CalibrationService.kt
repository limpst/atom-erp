package com.atomeng.erp.eqp.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.erp.eqp.adapter.out.persistence.EqpJdbc
import com.atomeng.erp.eqp.api.EqpEvents
import com.atomeng.erp.eqp.domain.EqpRules
import com.atomeng.erp.eqp.domain.EquipmentStatus
import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.databind.ObjectMapper
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 검교정 등록 · Override (FR-EQP-003, BR-EQP-003, 04-IMPL Step 6).
 * 차기일 누락 → 규칙 주기(calibration_rule, 교정일 기준 유효 규칙)로 추정 + next_due_estimated (A8-3).
 * 상태: PASS/LIMITED 이고 오늘을 포함하면 AVAILABLE 로(전이표 경로), FAIL 이면 BROKEN 으로(반출 중이면 유지 — 반출 · 측정은 판정이 차단).
 */
@Service
class CalibrationService(
    private val eqp: EqpJdbc,
    private val outbox: OutboxPublisher,
    private val audit: AuditLog,
    private val actor: CurrentActor,
    private val equipment: EquipmentService,
    private val om: ObjectMapper,
    private val access: EqpAccess,
) {

    @JvmRecord
    data class Record(
        val calibratedOn: LocalDate?,
        val nextDueOn: LocalDate?,
        val result: String?,
        val certNo: String?,
        val labName: String?,
        val labAccreditationNo: String?,
        val uncertainty: Map<String, Any?>?,
        val certAttachmentId: UUID?,
        val certSha256: String?,
        val cost: BigDecimal?,
    )

    @Transactional
    fun record(equipmentId: UUID?, r: Record): Map<String, Any?> {
        val by = actor.actorIdOrSystem()
        val e = eqp.lock(equipmentId)
        if (e.status == EquipmentStatus.DISPOSED) {
            throw DomainException(EqpErrors.STATE, "폐기 장비: " + e.code)
        }
        if (!listOf("PASS", "FAIL", "LIMITED").contains(r.result)) {
            throw DomainException(EqpErrors.INVALID, "result: PASS | FAIL | LIMITED")
        }
        // calibratedOn 은 요청 검증(@NotNull)으로 보장된다. 원본 Java 도 null 이면 NPE 였다.
        val calibratedOn: LocalDate = r.calibratedOn!!
        var next = r.nextDueOn
        var estimated = false
        if (next == null) {
            val interval: List<Int> = eqp.jdbc().queryForList(
                """
                SELECT interval_months FROM eqp.calibration_rule
                 WHERE type_id = ? AND effective_from <= ? AND (effective_to IS NULL OR ? < effective_to)
                """.trimIndent(),
                Int::class.javaObjectType, e.typeId, EqpJdbc.d(calibratedOn), EqpJdbc.d(calibratedOn))
            if (interval.isEmpty()) {
                throw DomainException(EqpErrors.INVALID, "차기 교정일이 없고 적용할 규칙도 없습니다: " + e.typeCode)
            }
            next = EqpRules.estimateNextDue(calibratedOn, interval[0])
            estimated = true
        }
        if (!next.isAfter(calibratedOn)) {
            throw DomainException(EqpErrors.INVALID, "차기 교정일은 교정일 이후여야 합니다")
        }
        val id = UuidV7.next()
        eqp.jdbc().update(
            """
            INSERT INTO eqp.calibration(id, equipment_id, calibrated_on, next_due_on, next_due_estimated, result, cert_no,
                                        lab_name, lab_accreditation_no, uncertainty, cert_attachment_id, cert_sha256,
                                        cost, created_by)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?, ?)
            """.trimIndent(),
            id, equipmentId, EqpJdbc.d(calibratedOn), EqpJdbc.d(next), estimated, r.result, r.certNo,
            r.labName, r.labAccreditationNo, json(r.uncertainty), r.certAttachmentId, r.certSha256,
            r.cost, by)

        val today = equipment.today()
        val coversToday = !calibratedOn.isAfter(today) && !next.isBefore(today)
        if (r.result != "FAIL" && coversToday) {
            val path = when (e.status) {
                EquipmentStatus.REGISTERED, EquipmentStatus.IN_CALIBRATION -> listOf(EquipmentStatus.AVAILABLE)
                EquipmentStatus.CAL_DUE -> listOf(EquipmentStatus.IN_CALIBRATION, EquipmentStatus.AVAILABLE)
                else -> listOf()
            }
            eqp.transitionPath(e, path, "CAL_PASS", id, by)
        } else if (r.result == "FAIL") {
            val path = when (e.status) {
                EquipmentStatus.REGISTERED, EquipmentStatus.CAL_DUE ->
                    listOf(EquipmentStatus.IN_CALIBRATION, EquipmentStatus.BROKEN)
                EquipmentStatus.IN_CALIBRATION -> listOf(EquipmentStatus.BROKEN)
                EquipmentStatus.AVAILABLE, EquipmentStatus.RESERVED ->
                    listOf(EquipmentStatus.CAL_DUE, EquipmentStatus.IN_CALIBRATION, EquipmentStatus.BROKEN)
                else -> listOf()
            }
            eqp.transitionPath(e, path, "CAL_FAIL", id, by)
        }
        outbox.publish(EqpEvents.CalibrationRecorded(equipmentId, id, r.result, calibratedOn, next, estimated))
        val view = view(id)
        audit.append("EQP", AuditLog.Action.CREATE, "calibration", id, null, view)
        return view
    }

    fun view(calibrationId: UUID?): MutableMap<String, Any?> =
        LinkedHashMap(eqp.jdbc().queryForMap(
            """
            SELECT id, equipment_id, calibrated_on, next_due_on AS valid_until, next_due_estimated, result, cert_no,
                   lab_name, lab_accreditation_no, cert_sha256, cost FROM eqp.calibration WHERE id = ?
            """.trimIndent(),
            calibrationId))

    fun list(equipmentId: UUID?): List<Map<String, Any?>> {
        eqp.get(equipmentId)
        return eqp.jdbc().queryForList(
            """
            SELECT id, calibrated_on, next_due_on AS valid_until, next_due_estimated, result, cert_no, lab_name,
                   lab_accreditation_no, cert_sha256 FROM eqp.calibration
             WHERE equipment_id = ? ORDER BY calibrated_on DESC, created_at DESC
            """.trimIndent(), equipmentId)
    }

    /**
     * BR-EQP-003: QA 만, 사유 필수, 최대 7일(양 끝 포함, TC-EQP-008 → 400), 감사 로그 APPROVE.
     * EQP-04: projectId 필수(전역 예외 금지) · 시작일 ≥ 오늘(소급 금지) · 장비 + 프로젝트별 끝나지 않은 예외 1건만(연쇄 금지) ·
     * 4-eyes — 요청자(requestedBy, 그 프로젝트 투입 인원) ≠ 승인자(호출한 QA).
     */
    @Transactional
    fun override(equipmentId: UUID?, projectId: UUID?, requestedBy: UUID?, reason: String?,
                 from: LocalDate?, to: LocalDate?): Map<String, Any?> {
        val by = actor.actorIdOrSystem()
        eqp.lock(equipmentId)   // 같은 장비 예외 등록 직렬화(활성 1건 검사)
        if (projectId == null) {
            throw DomainException(EqpErrors.INVALID, "검교정 예외는 프로젝트(projectId)를 지정해야 합니다(EQP-04)")
        }
        if (requestedBy == null) {
            throw DomainException(EqpErrors.INVALID, "검교정 예외 요청자(requestedBy)가 필요합니다(EQP-04 4-eyes)")
        }
        if (requestedBy == by) {
            throw DomainException(EqpErrors.OVERRIDE_SELF_APPROVAL,
                "검교정 예외는 요청자와 승인자가 달라야 합니다(4-eyes)")
        }
        if (from == null || to == null || !EqpRules.overridePeriodOk(from, to)) {
            throw DomainException(EqpErrors.OVERRIDE_TOO_LONG,
                "예외 승인 유효기간은 최대 %d일입니다".format(EqpRules.OVERRIDE_MAX_DAYS))
        }
        val today = equipment.today()
        if (from.isBefore(today)) {
            throw DomainException(EqpErrors.OVERRIDE_RETROACTIVE, "검교정 예외는 오늘($today) 이후로만 시작합니다")
        }
        if (reason == null || reason.trim { Character.isWhitespace(it) }.length < 5) {
            throw DomainException(EqpErrors.INVALID, "예외 승인 사유(5자 이상) 필수")
        }
        if (access.principal().isPresent && !access.member(requestedBy, projectId)) {
            throw DomainException(EqpErrors.INVALID, "요청자는 해당 프로젝트 투입 인원이어야 합니다: $requestedBy")
        }
        val active: List<UUID> = eqp.jdbc().queryForList(
            """
            SELECT id FROM eqp.calibration_override WHERE equipment_id = ? AND project_id = ? AND valid_to >= ?
            """.trimIndent(),
            UUID::class.java, equipmentId, projectId, EqpJdbc.d(today))
        if (active.isNotEmpty()) {
            throw DomainException(EqpErrors.OVERRIDE_ACTIVE_EXISTS,
                "같은 장비 · 프로젝트에 끝나지 않은 검교정 예외가 있습니다(연쇄 금지)").with("overrideId", active[0])
        }
        val id = UuidV7.next()
        eqp.jdbc().update(
            """
            INSERT INTO eqp.calibration_override(id, equipment_id, project_id, reason, valid_from, valid_to, approved_by,
                                                 requested_by)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent(), id, equipmentId, projectId, reason.trim { Character.isWhitespace(it) }, EqpJdbc.d(from),
            EqpJdbc.d(to), by, requestedBy)
        val view: MutableMap<String, Any?> = LinkedHashMap(eqp.jdbc().queryForMap(
            """
            SELECT id, equipment_id, project_id, reason, valid_from, valid_to, approved_by, requested_by
              FROM eqp.calibration_override WHERE id = ?
            """.trimIndent(), id))
        audit.append("EQP", AuditLog.Action.APPROVE, "calibration-override", id, null, view)
        return view
    }

    private fun json(m: Map<String, Any?>?): String? {
        if (m == null) {
            return null
        }
        try {
            return om.writeValueAsString(m)
        } catch (e: JsonProcessingException) {
            throw DomainException(EqpErrors.INVALID, "uncertainty JSON 오류")
        }
    }
}
