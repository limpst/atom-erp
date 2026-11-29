package com.atomeng.erp.eqp.api

import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

/**
 * 측정 추적성 (04-IMPL Step 9 "EquipmentQueryPort.recordTrace", 05 FLD BR-FLD-008). 측정값을 확정하는 모듈(FLD)이
 * 자기 트랜잭션 안에서 부른다(MANDATORY — 측정 저장과 추적 행이 함께 커밋 · 롤백).
 * 측정일 기준 [CalibrationValidityPort] 판정을 다시 하고, 무효면 기록하지 않고 [TraceRejectedException].
 */
interface MeasurementTracePort {

    @JvmRecord
    data class TraceCommand(
        val equipmentId: UUID?,
        val projectId: UUID?,
        val measuredOn: LocalDate?,
        val sourceModule: String?,
        val sourceType: String?,
        val sourceId: UUID?,
        val item: String?,
        val value: BigDecimal?,
        val unit: String?,
    )

    /** basis = CALIBRATION · OVERRIDE · NOT_REQUIRED, replayed = 같은 (sourceModule, sourceId) 기존 행 */
    @JvmRecord
    data class Trace(
        val traceId: UUID?,
        val basis: String?,
        val calibrationId: UUID?,
        val overrideId: UUID?,
        val certNo: String?,
        val validUntil: LocalDate?,
        val replayed: Boolean,
    )

    fun recordTrace(cmd: TraceCommand): Trace

    /** 측정일 기준 장비 무효(사유 코드 = CalibrationValidityPort.ValidityResult.reason) */
    open class TraceRejectedException(private val reason: String?, message: String?) : RuntimeException(message) {

        fun reason(): String? = reason

        private companion object {
            private const val serialVersionUID = 1L
        }
    }
}
