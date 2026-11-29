package com.atomeng.erp.hrq.api

import com.atomeng.common.events.DomainEvent
import java.math.BigDecimal
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.util.UUID

/** HRQ 발행 이벤트 (설계 03 B6 정본 이름). payload = 레코드 컴포넌트. */
class HrqEvents private constructor() {

    @JvmRecord
    data class TimesheetLine(
        val entryId: UUID,
        val timesheetKey: UUID,
        val revision: Int,
        val projectId: UUID,
        val wbsCode: String?,
        val workType: String,
        val hours: BigDecimal,
    )

    /**
     * hrq.timesheet.confirmed — PM 승인된 일 단위 타임시트. CST 인건비 원가 전기의 **유일한 원천**(BR-HRQ-013).
     */
    @JvmRecord
    data class TimesheetConfirmed(
        val employeeId: UUID,
        val date: LocalDate,
        val postingPeriod: String?,
        val lines: List<TimesheetLine>,
    ) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Employee"
        override fun aggregateId(): UUID = employeeId

        companion object {
            const val TYPE = "hrq.timesheet.confirmed"
        }
    }

    /**
     * hrq.timesheet.corrected — 확정 타임시트 정정(새 리비전). CST 는 idempotencyKey = timesheetKey:newRevision 으로
     * 역분개(previousHours) + 재전기(newHours) (BR-HRQ-014).
     */
    @JvmRecord
    data class TimesheetCorrected(
        val timesheetKey: UUID,
        val previousEntryId: UUID,
        val newEntryId: UUID,
        val previousRevision: Int,
        val newRevision: Int,
        val employeeId: UUID,
        val workDate: LocalDate,
        val postingPeriod: String?,
        val projectId: UUID,
        val wbsCode: String?,
        val workType: String,
        val previousHours: BigDecimal,
        val newHours: BigDecimal,
        val deltaHours: BigDecimal,
        val reason: String?,
        val correctedBy: UUID?,
        val adjustment: Boolean,
        val idempotencyKey: String,
    ) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Timesheet"
        override fun aggregateId(): UUID = timesheetKey

        companion object {
            const val TYPE = "hrq.timesheet.corrected"
        }
    }

    @JvmRecord
    data class MandayRow(
        val projectId: UUID,
        val employeeId: UUID,
        val grade: String,
        val workType: String,
        val mandays: BigDecimal,
    )

    /** hrq.manday.closed — 월 마감. CST 는 잠금·대사 전용, 원가 재전기 금지(BR-HRQ-013) */
    @JvmRecord
    data class MandayClosed(val yearMonth: String, val totalMandays: BigDecimal, val rows: List<MandayRow>) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "MonthClose"
        override fun aggregateId(): UUID =
            UUID.nameUUIDFromBytes(("hrq-month:$yearMonth").toByteArray(StandardCharsets.UTF_8))

        companion object {
            const val TYPE = "hrq.manday.closed"
        }
    }

    /** hrq.credential.expired — 소비: QAR(서명 권한 회수), DEM, 알림 */
    @JvmRecord
    data class CredentialExpired(
        val employeeId: UUID,
        val credentialId: UUID,
        val credentialType: String,
        val expiredOn: LocalDate,
    ) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Employee"
        override fun aggregateId(): UUID = employeeId

        companion object {
            const val TYPE = "hrq.credential.expired"
        }
    }

    /** hrq.employee.terminated (v0.4) — 퇴사 확정 시 1회(employeeId+resignedOn). 소비: QAR, DEM, FCD, FLD */
    @JvmRecord
    data class EmployeeTerminated(
        val employeeId: UUID,
        val empNo: String,
        val resignedOn: LocalDate,
        val activeAllocationIds: List<UUID>,
        val source: String,
    ) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Employee"
        override fun aggregateId(): UUID = employeeId

        companion object {
            const val TYPE = "hrq.employee.terminated"
        }
    }

    /** hrq.grade.changed (v0.2) — 소비: CST(등급별 단가 분할) */
    @JvmRecord
    data class GradeChanged(
        val employeeId: UUID,
        val newGrade: String,
        val previousGrade: String?,
        val effectiveDate: LocalDate,
    ) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Employee"
        override fun aggregateId(): UUID = employeeId

        companion object {
            const val TYPE = "hrq.grade.changed"
        }
    }
}
