package com.atomeng.erp.hrq.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.erp.core.api.EmployeeDirectoryApi
import com.atomeng.erp.hrq.adapter.out.persistence.HrqJdbc
import com.atomeng.erp.hrq.adapter.out.persistence.HrqJdbc.EmployeeRow
import com.atomeng.erp.hrq.api.HrqEvents
import java.time.LocalDate
import java.util.LinkedHashMap
import java.util.UUID
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/** 기술자 프로필·등급 이력·퇴사 (03-IMPL Step 2·3, FR-HRQ-002·003, 설계 B6 v0.4) */
@Service
class EmployeeService(
    private val jdbc: HrqJdbc,
    private val outbox: OutboxPublisher,
    private val audit: AuditLog,
    private val actor: CurrentActor,
    private val directory: EmployeeDirectoryApi,
) {

    @JvmRecord
    data class Register(
        val id: UUID,
        val empNo: String,
        val name: String,
        val field: String,
        val employmentType: String,
        val registeredField: Boolean,
        val hiredOn: LocalDate,
        val initialGrade: String?,
        val gradeFrom: LocalDate?,
    )

    /**
     * 기술자 등록(core.employee 와 1:1). 더존 동기화(Step 2) 전까지 수동 등록이 직원 대장 입력을 겸한다 —
     * core 직원 행이 없으면 core::api [EmployeeDirectoryApi] 로 같은 트랜잭션에서 만든다(없으면 FK 위반으로 등록 불가였음).
     */
    @Transactional
    fun register(r: Register): EmployeeRow {
        val by = actor.actorIdOrSystem()
        if (r.initialGrade != null) {
            requireNotSelf(r.id, by, "본인 등급(초기 등급 포함)은 직접 정할 수 없습니다")
        }
        directory.ensureEmployee(EmployeeDirectoryApi.EmployeeRecord(r.id, r.empNo, r.name, r.hiredOn))
        jdbc.insertEmployee(
            EmployeeRow(
                r.id, r.empNo, r.name, r.field, r.employmentType, "ACTIVE",
                r.registeredField, r.hiredOn, null, null, 0,
            ),
            by,
        )
        if (r.initialGrade != null) {
            requireGrade(r.initialGrade)
            jdbc.insertGrade(r.id, r.initialGrade, r.gradeFrom ?: r.hiredOn, null, by)
        }
        audit.append(
            "HRQ", AuditLog.Action.CREATE, "Employee", r.id, null,
            java.util.Map.of("empNo", r.empNo, "field", r.field, "employmentType", r.employmentType),
        )
        return get(r.id)
    }

    fun get(id: UUID): EmployeeRow =
        jdbc.employee(id).orElseThrow { DomainException(HrqErrors.NOT_FOUND, "기술자 없음: $id") }

    /** 등급 변경: 기존 열린 레코드 valid_to = from 으로 닫고 신규 (FR-HRQ-003) → hrq.grade.changed */
    @Transactional
    fun changeGrade(empId: UUID, grade: String, from: LocalDate, evidenceId: UUID?) {
        requireGrade(grade)
        jdbc.lockEmployee(empId).orElseThrow { DomainException(HrqErrors.NOT_FOUND, "기술자 없음: $empId") }
        val by = actor.actorIdOrSystem()
        requireNotSelf(empId, by, "본인 등급은 변경할 수 없습니다 — 다른 경영지원 담당자가 처리합니다")
        val open = jdbc.openGrade(empId)
        val prev: String? = if (open.isPresent) open.get().grade else null
        if (open.isPresent) {
            if (!from.isAfter(open.get().validFrom)) {
                throw DomainException(
                    HrqErrors.INVALID,
                    "새 등급 시작일은 현재 등급 시작일(%s) 이후여야 합니다".format(open.get().validFrom),
                )
            }
            jdbc.closeGrade(open.get().id, from)
        }
        jdbc.insertGrade(empId, grade, from, evidenceId, by)
        val after = LinkedHashMap<String, Any>()
        after["grade"] = grade
        after["from"] = from.toString()
        audit.append(
            "HRQ", AuditLog.Action.UPDATE, "EmployeeGrade", empId,
            if (prev == null) null else java.util.Map.of("grade", prev), after,
        )
        outbox.publish(HrqEvents.GradeChanged(empId, grade, prev, from))
    }

    /** 퇴사 예정 (BR-HRQ-007 what-if 트리거는 Step 8) */
    @Transactional
    fun planResign(empId: UUID, on: LocalDate): EmployeeRow {
        get(empId)
        jdbc.updateEmployeeStatus(empId, "RESIGN_PLANNED", on, null, actor.actorIdOrSystem())
        return get(empId)
    }

    /**
     * 퇴사 확정 → hrq.employee.terminated 1회 (멱등키 employeeId+resignedOn). 활성 배정은 자동 해제하지 않고
     * activeAllocationIds 로 알린다(설계 A8-6).
     */
    @Transactional
    fun terminate(empId: UUID, resignedOn: LocalDate, source: String): Boolean {
        val e = jdbc.lockEmployee(empId)
            .orElseThrow { DomainException(HrqErrors.NOT_FOUND, "기술자 없음: $empId") }
        val by = actor.actorIdOrSystem()
        jdbc.updateEmployeeStatus(empId, "RESIGNED", null, resignedOn, by)
        val allocations = jdbc.activeAllocations(empId)
        val eventId = outboxPublishOnce(e, resignedOn, source, allocations)
        if (eventId == null) {
            return false
        }
        audit.append(
            "HRQ", AuditLog.Action.UPDATE, "EmployeeTermination", empId, java.util.Map.of("status", e.status),
            java.util.Map.of("status", "RESIGNED", "resignedOn", resignedOn.toString(), "source", source),
        )
        return true
    }

    private fun outboxPublishOnce(e: EmployeeRow, resignedOn: LocalDate, source: String, allocations: List<UUID>): UUID? {
        // 멱등키 행을 먼저 선점(같은 트랜잭션) → 이미 있으면 이벤트 생략
        val placeholder = UuidV7.next()
        if (!jdbc.insertTermination(e.id, resignedOn, source, placeholder)) {
            return null
        }
        val eventId = outbox.publish(HrqEvents.EmployeeTerminated(e.id, e.empNo, resignedOn, allocations, source))
        jdbc.setTerminationEvent(e.id, resignedOn, eventId)
        return eventId
    }

    companion object {
        private val GRADES: Set<String> = java.util.Set.of("JUNIOR", "INTER", "SENIOR", "MASTER")

        /** HRQ-06: 요청자 = 대상 직원이면 거부(노임단가 · 등록요건에 영향을 주는 등급은 남이 처리) */
        @JvmStatic
        internal fun requireNotSelf(target: UUID, requester: UUID?, message: String) {
            if (target == requester) {
                throw DomainException(HrqErrors.SELF_APPROVAL, message)
            }
        }

        private fun requireGrade(g: String) {
            if (!GRADES.contains(g)) {
                throw DomainException(HrqErrors.INVALID, "등급: JUNIOR|INTER|SENIOR|MASTER")
            }
        }
    }
}
