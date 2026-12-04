package com.atomeng.erp.eqp.application

import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.erp.eqp.api.CalibrationValidityPort
import com.atomeng.erp.eqp.api.MeasurementTracePort
import com.atomeng.erp.eqp.api.MeasurementTracePort.Trace
import com.atomeng.erp.eqp.api.MeasurementTracePort.TraceCommand
import com.atomeng.erp.eqp.api.MeasurementTracePort.TraceRejectedException
import java.sql.Date
import java.sql.Timestamp
import java.time.Clock
import java.util.UUID
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

/** [MeasurementTracePort] 구현 — eqp.measurement_trace INSERT ONLY (V0014) */
@Service
class MeasurementTraceService(
    private val jdbc: JdbcTemplate,
    private val validity: CalibrationValidityPort,
    private val actor: CurrentActor,
    private val clock: Clock,
) : MeasurementTracePort {

    @Transactional(propagation = Propagation.MANDATORY, noRollbackFor = [TraceRejectedException::class])
    override fun recordTrace(cmd: TraceCommand): Trace {
        val c = cmd
        val existing = jdbc.queryForList(
            """
            SELECT id, basis, calibration_id, override_id, cert_no, valid_until FROM eqp.measurement_trace
             WHERE source_module = ? AND source_id = ?
            """.trimIndent(), c.sourceModule, c.sourceId)
        if (existing.isNotEmpty()) {
            val r = existing[0]
            val vu = r["valid_until"] as Date?
            return Trace(r["id"] as UUID?, r["basis"] as String?, r["calibration_id"] as UUID?,
                r["override_id"] as UUID?, r["cert_no"] as String?, vu?.toLocalDate(), true)
        }
        val v = validity.validate(c.equipmentId, c.measuredOn, c.projectId)
        if (!v.valid) {
            throw TraceRejectedException(v.reason, "측정일 기준 장비 무효: " + v.reason +
                (if (v.detail == null) "" else " (" + v.detail + ")"))
        }
        val id = UuidV7.next()
        jdbc.update(
            """
            INSERT INTO eqp.measurement_trace(id, equipment_id, project_id, measured_on, source_module, source_type,
                                              source_id, item, value, unit, basis, calibration_id, override_id,
                                              cert_no, valid_until, recorded_at, recorded_by)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent(), id, c.equipmentId, c.projectId,
            Date.valueOf(c.measuredOn), c.sourceModule, c.sourceType, c.sourceId, c.item, c.value,
            c.unit, v.basis, v.calibrationId, v.overrideId, v.certNo,
            if (v.validUntil == null) null else Date.valueOf(v.validUntil), Timestamp.from(clock.instant()),
            actor.actorIdOrSystem())
        return Trace(id, v.basis, v.calibrationId, v.overrideId, v.certNo, v.validUntil, false)
    }
}
