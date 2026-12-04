package com.atomeng.erp.eqp.application

import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.eqp.adapter.out.persistence.EqpJdbc
import com.atomeng.erp.eqp.adapter.out.persistence.EqpJdbc.EquipmentRow
import com.atomeng.erp.eqp.api.CalibrationValidityPort
import com.atomeng.erp.eqp.api.CalibrationValidityPort.ValidityResult
import java.time.LocalDate
import java.util.Optional
import java.util.UUID
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 검교정 유효성 판정 단일 진입점 (설계 B7.1, 04-IMPL Step 6) — 예약 · 반출 · (후속) 측정 확정이 모두 이 판정을 쓴다.
 * 1. 폐기 · 분실 · 고장 · 수리 중 → EQP_NOT_USABLE
 * 2. 키트: 자식(폐기 제외) 중 하나라도 무효 → EQP_KIT_CHILD_INVALID (TC-EQP-006), 순환 → EQP_KIT_CYCLE
 * 3. 교정 비대상 유형 → NOT_REQUIRED
 * 4. 측정일을 포함하는(calibrated_on ≤ on ≤ next_due_on) 최신 PASS/LIMITED 교정 — 그 뒤 on 까지 FAIL 이 있으면 EQP_CAL_FAILED_AFTER
 * 5. QA Override(프로젝트 한정 또는 전역) → OVERRIDE
 * 6. 그 외 EQP_CAL_EXPIRED (TC-EQP-001)
 *
 * 경계값: on = calibrated_on 유효, on = next_due_on 유효, next_due_on + 1 무효.
 */
@Service
@Transactional(readOnly = true)
class CalibrationValidityService(private val eqp: EqpJdbc) : CalibrationValidityPort {

    private val jdbc: JdbcTemplate = eqp.jdbc()

    override fun validate(equipmentId: UUID?, on: LocalDate?, projectId: UUID?): ValidityResult =
        validate(equipmentId, on, projectId, HashSet())

    private fun validate(id: UUID?, on: LocalDate?, projectId: UUID?, visited: MutableSet<UUID?>): ValidityResult {
        if (!visited.add(id)) {
            return ValidityResult.invalid("EQP_KIT_CYCLE", "키트 구성 순환: $id")
        }
        val eq = eqp.get(id)
        if (eq.status.isUnusable()) {
            return ValidityResult.invalid("EQP_NOT_USABLE", eq.code + " 상태 " + eq.status)
        }
        for (child in eqp.children(id)) {
            val v = validate(child.id, on, projectId, visited)
            if (!v.valid) {
                return ValidityResult.invalid("EQP_KIT_CHILD_INVALID", child.code + ": " + v.reason +
                    (if (v.detail == null) "" else " (" + v.detail + ")"))
            }
        }
        if (!eq.calibrationRequired) {
            return ValidityResult.notRequired()
        }
        return own(eq, on, projectId, false)
    }

    /**
     * 장비 자신의 교정 · Override 만 본 판정(상태 · 키트 제외). 일일 스캔의 만료 판정에 쓴다.
     * @param globalOverrideOnly true 면 프로젝트 한정 Override 는 무시(전역 만료 판정)
     */
    fun own(eq: EquipmentRow, on: LocalDate?, projectId: UUID?, globalOverrideOnly: Boolean): ValidityResult {
        val covering = jdbc.queryForList(
            """
            SELECT id, cert_no, calibrated_on, next_due_on FROM eqp.calibration
             WHERE equipment_id = ? AND result <> 'FAIL' AND calibrated_on <= ? AND ? <= next_due_on
             ORDER BY calibrated_on DESC, created_at DESC LIMIT 1
            """.trimIndent(), eq.id, EqpJdbc.d(on), EqpJdbc.d(on))
        if (covering.isNotEmpty()) {
            val c = covering[0]
            val calibratedOn = (c["calibrated_on"] as java.sql.Date).toLocalDate()
            val fails: Int? = jdbc.queryForObject(
                """
                SELECT count(*) FROM eqp.calibration WHERE equipment_id = ? AND result = 'FAIL'
                   AND calibrated_on > ? AND calibrated_on <= ?
                """.trimIndent(), Int::class.javaObjectType,
                eq.id, EqpJdbc.d(calibratedOn), EqpJdbc.d(on))
            if (fails != null && fails > 0) {
                return ValidityResult.invalid("EQP_CAL_FAILED_AFTER", "교정($calibratedOn) 이후 불합격 이력")
            }
            return ValidityResult(true, "CALIBRATION", null, c["id"] as UUID?, null, c["cert_no"] as String?,
                calibratedOn, (c["next_due_on"] as java.sql.Date).toLocalDate(), null)
        }
        val override = jdbc.queryForList(
            """
            SELECT id, valid_to FROM eqp.calibration_override
             WHERE equipment_id = ? AND ? BETWEEN valid_from AND valid_to
               AND (project_id IS NULL OR (NOT ? AND project_id = ?))
             ORDER BY valid_to DESC LIMIT 1
            """.trimIndent(), eq.id, EqpJdbc.d(on), globalOverrideOnly, projectId)
        if (override.isNotEmpty()) {
            return ValidityResult(true, "OVERRIDE", null, null, override[0]["id"] as UUID?, null, null,
                (override[0]["valid_to"] as java.sql.Date).toLocalDate(), "QA 예외 승인(보고서 각주)")
        }
        val lastDue = lastValidDue(eq.id, on).orElse(null)
        return ValidityResult.invalid("EQP_CAL_EXPIRED", if (lastDue == null) "유효 교정 없음" else "검교정 만료($lastDue)")
    }

    /** on 이전에 끝난 마지막 PASS/LIMITED 교정의 next_due_on */
    fun lastValidDue(equipmentId: UUID?, on: LocalDate?): Optional<LocalDate> {
        val r: List<java.sql.Date?> = jdbc.queryForList(
            """
            SELECT max(next_due_on) FROM eqp.calibration
             WHERE equipment_id = ? AND result <> 'FAIL' AND next_due_on < ?
            """.trimIndent(), java.sql.Date::class.java,
            equipmentId, EqpJdbc.d(on))
        return if (r.isEmpty() || r[0] == null) Optional.empty() else Optional.of(r[0]!!.toLocalDate())
    }

    companion object {
        /** 무효면 사유별 오류 코드로 예외(409). problem+json 에 reason · equipmentId · overrideAllowed · alternatives */
        @JvmStatic
        fun blocked(equipmentId: UUID?, v: ValidityResult, alternatives: List<Map<String, Any?>>?): DomainException {
            val code = v.reason?.let { EqpErrors.BY_REASON[it] } ?: EqpErrors.CAL_EXPIRED
            return DomainException(code, v.detail ?: v.reason)
                .with("reason", v.reason)
                .with("equipmentId", equipmentId)
                .with("overrideAllowed", "EQP_CAL_EXPIRED" == v.reason)
                .with("alternatives", alternatives)
        }
    }
}
