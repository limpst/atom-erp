package com.atomeng.erp.eqp.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.common.identity.Role
import com.atomeng.erp.eqp.adapter.out.persistence.EqpJdbc
import com.atomeng.erp.eqp.api.EqpEvents
import com.atomeng.erp.eqp.application.port.PilotQualificationPort
import com.atomeng.erp.eqp.domain.Geo
import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.core.type.TypeReference
import com.fasterxml.jackson.databind.ObjectMapper
import java.math.BigDecimal
import java.sql.Timestamp
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import org.springframework.dao.DuplicateKeyException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 드론 기체 · 비행승인 · 비행로그 (FR-EQP-016·017·018, BR-EQP-007, 04-IMPL Step 11).
 * 비행로그 등록 조건: ① 보험 유효(비행일 KST) ② 조종자 자격 유효(포트, 장애 시 Fail-closed) — 위반은 422.
 * 승인 기간 밖 → 경고 플래그, 경로가 승인 구역 밖 → out_of_area=true (TC-EQP-010). 등록 후 `eqp.flight.logged`.
 */
@Service
class DroneService(
    private val eqp: EqpJdbc,
    private val pilots: PilotQualificationPort,
    private val outbox: OutboxPublisher,
    private val audit: AuditLog,
    private val actor: CurrentActor,
    private val om: ObjectMapper,
    private val access: EqpAccess,
) {

    @JvmRecord
    data class Profile(
        val registrationNo: String?,
        val mtowKg: BigDecimal?,
        val insurancePolicyNo: String?,
        val insuranceExpiresOn: LocalDate?,
        val batteryCycles: Map<String, Any?>?,
    )

    @JvmRecord
    data class Approval(
        val projectId: UUID?,
        val approvalNo: String?,
        val area: List<DoubleArray>?,
        val maxAltM: Int?,
        val validFrom: Instant?,
        val validTo: Instant?,
        val photoPermitNo: String?,
    )

    @JvmRecord
    data class Flight(
        val projectId: UUID?,
        val approvalId: UUID?,
        val pilotId: UUID?,
        val startedAt: Instant?,
        val endedAt: Instant?,
        val track: List<DoubleArray>?,
        val maxAltM: BigDecimal?,
        val rawLogAttachmentId: UUID?,
    )

    @Transactional
    fun upsertProfile(equipmentId: UUID?, p: Profile): Map<String, Any?> {
        val by = actor.actorIdOrSystem()
        val e = eqp.get(equipmentId)
        if ("UAV" != e.typeCode) {
            throw DomainException(EqpErrors.INVALID, "드론(UAV) 유형 장비만 기체 프로필을 가질 수 있습니다: " + e.code)
        }
        try {
            eqp.jdbc().update(
                """
                INSERT INTO eqp.drone_profile(equipment_id, registration_no, mtow_kg, insurance_policy_no,
                                              insurance_expires_on, battery_cycles, updated_by)
                VALUES (?, ?, ?, ?, ?, ?::jsonb, ?)
                ON CONFLICT (equipment_id) DO UPDATE SET registration_no = EXCLUDED.registration_no,
                    mtow_kg = EXCLUDED.mtow_kg, insurance_policy_no = EXCLUDED.insurance_policy_no,
                    insurance_expires_on = EXCLUDED.insurance_expires_on, battery_cycles = EXCLUDED.battery_cycles,
                    updated_at = now(), updated_by = EXCLUDED.updated_by
                """.trimIndent(),
                equipmentId, p.registrationNo, p.mtowKg, p.insurancePolicyNo,
                EqpJdbc.d(p.insuranceExpiresOn), if (p.batteryCycles == null) null else json(p.batteryCycles), by)
        } catch (ex: DuplicateKeyException) {
            throw DomainException(EqpErrors.INVALID, "이미 다른 기체에 등록된 신고번호: " + p.registrationNo)
        }
        val view = profile(equipmentId)
        audit.append("EQP", AuditLog.Action.UPDATE, "drone-profile", equipmentId, null, view)
        return view
    }

    fun profile(equipmentId: UUID?): Map<String, Any?> {
        val rows = eqp.jdbc().queryForList(
            """
            SELECT equipment_id, registration_no, mtow_kg, insurance_policy_no, insurance_expires_on
              FROM eqp.drone_profile WHERE equipment_id = ?
            """.trimIndent(), equipmentId)
        if (rows.isEmpty()) {
            throw DomainException(EqpErrors.NOT_FOUND, "드론 프로필 없음: $equipmentId")
        }
        return LinkedHashMap(rows[0])
    }

    @Transactional
    fun addApproval(equipmentId: UUID?, a: Approval): Map<String, Any?> {
        val by = actor.actorIdOrSystem()
        profile(equipmentId)
        if (a.area == null || a.area.size < 3 || a.area.stream().anyMatch { p -> p.size < 2 }) {
            throw DomainException(EqpErrors.INVALID, "승인 구역은 [lng, lat] 꼭짓점 3개 이상")
        }
        if (a.validFrom == null || a.validTo == null || !a.validTo.isAfter(a.validFrom)) {
            throw DomainException(EqpErrors.INVALID, "승인 기간 오류")
        }
        val id = UuidV7.next()
        eqp.jdbc().update(
            """
            INSERT INTO eqp.flight_approval(id, equipment_id, project_id, approval_no, area, max_alt_m, valid_from,
                                            valid_to, photo_permit_no, created_by)
            VALUES (?, ?, ?, ?, ?::jsonb, ?, ?, ?, ?, ?)
            """.trimIndent(), id, equipmentId, a.projectId, a.approvalNo,
            json(a.area), a.maxAltM, Timestamp.from(a.validFrom), Timestamp.from(a.validTo),
            a.photoPermitNo, by)
        val view: MutableMap<String, Any?> = LinkedHashMap(eqp.jdbc().queryForMap(
            """
            SELECT id, equipment_id, project_id, approval_no, max_alt_m, valid_from, valid_to, photo_permit_no
              FROM eqp.flight_approval WHERE id = ?
            """.trimIndent(), id))
        audit.append("EQP", AuditLog.Action.CREATE, "flight-approval", id, null, view)
        return view
    }

    @Transactional
    fun logFlight(equipmentId: UUID?, flight: Flight): Map<String, Any?> {
        val by = actor.actorIdOrSystem()
        // EQP-03: 조종자 = 요청자 본인. 다른 조종자 대리 등록은 ADMIN 만(웹 요청이 아닌 시스템 실행은 지정값 그대로)
        val pilotId = flight.pilotId ?: by
        if (access.principal().isPresent && pilotId != by && !access.hasRole(Role.ADMIN)) {
            throw DomainException(EqpErrors.PILOT_NOT_REQUESTER,
                "비행기록 조종자(pilotId)는 요청자 본인이어야 합니다(대리 등록은 ADMIN)")
        }
        val f = Flight(flight.projectId, flight.approvalId, pilotId, flight.startedAt, flight.endedAt, flight.track,
            flight.maxAltM, flight.rawLogAttachmentId)
        val profile = profile(equipmentId)
        if (f.startedAt == null || f.endedAt == null || !f.endedAt.isAfter(f.startedAt)) {
            throw DomainException(EqpErrors.INVALID, "비행 시각 오류(종료 > 시작)")
        }
        if (f.track == null || f.track.isEmpty() || f.track.stream().anyMatch { p -> p.size < 2 }) {
            throw DomainException(EqpErrors.INVALID, "비행 경로는 [lng, lat, alt] 점 1개 이상")
        }
        val day = LocalDate.ofInstant(f.startedAt, EquipmentService.SEOUL)
        val ins = profile["insurance_expires_on"] as java.sql.Date?
        if (ins == null || ins.toLocalDate().isBefore(day)) {
            throw DomainException(EqpErrors.DRONE_INSURANCE_EXPIRED,
                "기체 보험 만료(" + (ins?.toLocalDate() ?: "미등록") + ") — 비행 등록 차단")
        }
        val q: PilotQualificationPort.Result?
        try {
            q = pilots.check(f.pilotId, profile["mtow_kg"] as BigDecimal?, day)
        } catch (ex: RuntimeException) {
            throw DomainException(EqpErrors.PILOT_CHECK_UNAVAILABLE, "조종자 자격 확인 불가 — 비행 등록 보류(Fail-closed)")
        }
        if (q == null || q.status != PilotQualificationPort.Status.VALID) {
            throw DomainException(EqpErrors.PILOT_LICENSE_INVALID, "조종자 자격 무효" +
                (if (q == null || q.detail == null) "" else ": " + q.detail))
                .with("reason", "HRQ_LICENSE_INVALID")
        }
        var outsidePeriod = false
        var outOfArea = false
        val warnings = ArrayList<String>()
        if (f.approvalId != null) {
            val rows = eqp.jdbc().queryForList(
                """
                SELECT area::text AS area, valid_from, valid_to FROM eqp.flight_approval
                 WHERE id = ? AND equipment_id = ?
                """.trimIndent(), f.approvalId, equipmentId)
            if (rows.isEmpty()) {
                throw DomainException(EqpErrors.INVALID, "이 기체의 비행승인이 아닙니다: " + f.approvalId)
            }
            val from = (rows[0]["valid_from"] as Timestamp).toInstant()
            val to = (rows[0]["valid_to"] as Timestamp).toInstant()
            outsidePeriod = f.startedAt.isBefore(from) || f.endedAt.isAfter(to)
            if (outsidePeriod) {
                warnings.add("EQP_FLIGHT_OUTSIDE_APPROVAL_PERIOD")
            }
            outOfArea = Geo.anyOutside(f.track, readPoints(rows[0]["area"] as String?))
            if (outOfArea) {
                warnings.add("EQP_FLIGHT_OUT_OF_AREA")
            }
        } else {
            warnings.add("EQP_FLIGHT_NO_APPROVAL")
        }
        val maxAlt: BigDecimal? = f.maxAltM
            ?: f.track.stream().filter { p -> p.size >= 3 }.map { p -> BigDecimal.valueOf(p[2]) }
                .max { a, b -> a.compareTo(b) }.orElse(null)
        val id = UuidV7.next()
        eqp.jdbc().update(
            """
            INSERT INTO eqp.flight_log(id, equipment_id, project_id, approval_id, pilot_id, started_at, ended_at, track,
                                       max_alt_m, raw_log_attachment_id, out_of_area, outside_approval_period,
                                       created_by)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?, ?, ?)
            """.trimIndent(), id, equipmentId, f.projectId, f.approvalId,
            f.pilotId, Timestamp.from(f.startedAt), Timestamp.from(f.endedAt), json(f.track), maxAlt,
            f.rawLogAttachmentId, outOfArea, outsidePeriod, by)
        outbox.publish(EqpEvents.FlightLogged(id, equipmentId, f.projectId, f.pilotId, outOfArea, outsidePeriod))
        val m = LinkedHashMap<String, Any?>()
        m["flightLogId"] = id
        m["equipmentId"] = equipmentId
        m["projectId"] = f.projectId
        m["pilotId"] = f.pilotId
        m["maxAltM"] = maxAlt
        m["outOfArea"] = outOfArea
        m["outsideApprovalPeriod"] = outsidePeriod
        m["warnings"] = warnings
        return m
    }

    fun flights(equipmentId: UUID?): List<Map<String, Any?>> =
        eqp.jdbc().queryForList(
            """
            SELECT id, project_id, approval_id, pilot_id, started_at, ended_at, max_alt_m, out_of_area,
                   outside_approval_period FROM eqp.flight_log WHERE equipment_id = ? ORDER BY started_at DESC
            """.trimIndent(),
            equipmentId)

    private fun readPoints(json: String?): List<DoubleArray> {
        try {
            return om.readValue(json, POINTS)
        } catch (e: JsonProcessingException) {
            throw IllegalStateException("flight_approval.area JSON 오류", e)
        }
    }

    private fun json(o: Any?): String {
        try {
            return om.writeValueAsString(o)
        } catch (e: JsonProcessingException) {
            throw DomainException(EqpErrors.INVALID, "JSON 직렬화 오류")
        }
    }

    private companion object {
        val POINTS: TypeReference<List<DoubleArray>> = object : TypeReference<List<DoubleArray>>() {}
    }
}
