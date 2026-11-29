package com.atomeng.erp.hrq.adapter.`in`.web

import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.CoreErrors
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.identity.AtomAuthentication
import com.atomeng.common.identity.Role
import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.erp.hrq.adapter.out.persistence.HrqJdbc
import com.atomeng.erp.hrq.application.ComplianceService
import com.atomeng.erp.hrq.application.CredentialService
import com.atomeng.erp.hrq.application.EmployeeService
import com.atomeng.erp.hrq.application.TimesheetService
import jakarta.validation.Valid
import jakarta.validation.constraints.DecimalMax
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotEmpty
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.IsoFields
import java.util.UUID
import org.springframework.format.annotation.DateTimeFormat
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

/**
 * /api/v1/hrq (설계 03 B4) — 기술자·등급·자격·등록요건·타임시트·월 마감
 *
 * 요청 DTO 는 Bean Validation 이 422 를 내도록 nullable + `@field:` 제약(Java record 컴포넌트 제약과 같은 필드 검증).
 * 서비스로 넘길 때의 `!!` 는 `@Valid` 통과 뒤라 null 이 아니다.
 */
@RestController
@RequestMapping("/api/v1/hrq")
internal class HrqController(
    private val employees: EmployeeService,
    private val credentials: CredentialService,
    private val compliance: ComplianceService,
    private val timesheets: TimesheetService,
    private val jdbc: HrqJdbc,
    private val actor: CurrentActor,
) {

    @JvmRecord
    data class RegisterEmployee(
        @field:NotNull val id: UUID?,
        @field:NotBlank @field:Size(max = 20) val empNo: String?,
        @field:NotBlank @field:Size(max = 50) val name: String?,
        @field:NotNull @field:Pattern(regexp = "ARCH|CIVIL|SAFETY|STRUCT|OTHER") val field: String?,
        @field:NotNull @field:Pattern(regexp = "FULLTIME|PARTTIME|CONCURRENT|CONTRACT") val employmentType: String?,
        val registeredField: Boolean = false,
        @field:NotNull val hiredOn: LocalDate?,
        val initialGrade: String?,
        val gradeFrom: LocalDate?,
    )

    @JvmRecord
    data class GradeChange(
        @field:NotNull @field:Pattern(regexp = "JUNIOR|INTER|SENIOR|MASTER") val grade: String?,
        @field:NotNull val validFrom: LocalDate?,
        val evidenceAttachmentId: UUID?,
    )

    @JvmRecord
    data class Termination(
        @field:NotNull val resignedOn: LocalDate?,
        @field:Pattern(regexp = "DOUZONE_SYNC|MANUAL") val source: String?,
    )

    @JvmRecord
    data class ResignPlan(@field:NotNull val resignPlannedOn: LocalDate?)

    @JvmRecord
    data class CredentialRequest(
        @field:NotBlank @field:Size(max = 30) val typeCode: String?,
        @field:Size(max = 50) val certNo: String?,
        @field:NotNull val acquiredOn: LocalDate?,
        val expiresOn: LocalDate?,
    )

    @JvmRecord
    data class RejectRequest(@field:NotBlank val reason: String?)

    @JvmRecord
    data class EntryRequest(
        @field:NotNull val projectId: UUID?,
        @field:NotNull val workDate: LocalDate?,
        @field:NotBlank val workType: String?,
        @field:NotNull @field:DecimalMin(value = "0", inclusive = false) @field:DecimalMax("24") val hours: BigDecimal?,
    )

    /** 원본 `List<@Valid EntryRequest>` — 컨테이너 필드의 @Valid 도 원소마다 검증한다 */
    @JvmRecord
    data class WeekRequest(@field:NotNull @field:Valid val entries: List<EntryRequest>?, val submit: Boolean = false)

    /** delegationReason: 프로젝트 RESP 가 아닌 EXEC · ADMIN 의 대리 승인 사유(5자 이상, HRQ-01) */
    @JvmRecord
    data class ApprovalRequest(
        @field:NotEmpty val entryIds: List<UUID>?,
        @field:Size(max = 500) val delegationReason: String?,
    )

    @JvmRecord
    data class CorrectRequest(
        @field:NotNull @field:DecimalMin(value = "0", inclusive = false) @field:DecimalMax("24") val hours: BigDecimal?,
        val workType: String?,
        @field:NotBlank @field:Size(max = 500) val reason: String?,
        val adjustment: Boolean = false,
    )

    @JvmRecord
    data class ReopenRequest(@field:NotBlank @field:Size(max = 500) val reason: String?)

    /** ENG·LABELER 등 SELF 범위 역할은 본인 데이터만 (A2 "본인") */
    private fun requireSelfOr(empId: UUID, vararg broader: Role) {
        val p = AtomAuthentication.currentPrincipal().orElseThrow()
        for (r in broader) {
            if (p.has(r)) {
                return
            }
        }
        if (empId != actor.actorIdOrSystem()) {
            throw DomainException(CoreErrors.OUT_OF_PROJECT_SCOPE, "본인 데이터만 접근할 수 있습니다")
        }
    }

    // ------------------------------------------------------------ 기술자·등급
    @PostMapping("/employees")
    @ResponseStatus(HttpStatus.CREATED)
    @RequirePermission("hrq:employee:write")
    fun register(@Valid @RequestBody r: RegisterEmployee): HrqJdbc.EmployeeRow =
        employees.register(
            EmployeeService.Register(
                r.id!!, r.empNo!!, r.name!!, r.field!!,
                r.employmentType!!, r.registeredField, r.hiredOn!!, r.initialGrade, r.gradeFrom,
            ),
        )

    @GetMapping("/employees")
    @RequirePermission(value = "hrq:employee:read", scopeCheckedInService = true)
    fun list(@RequestParam(required = false) field: String?): List<HrqJdbc.EmployeeRow> {
        val rows = jdbc.employees(field)
        if (hasAny(*EMPLOYEE_READ_ALL)) {
            return rows
        }
        // SEC-HRQ-002: SELF 범위(ENG · LABELER)는 본인 행만 — 전 직원 명부 · 퇴사 예정일 노출 방지
        val me = actor.actorIdOrSystem()
        return rows.filter { e -> me == e.id }
    }

    @GetMapping("/employees/{id}")
    @RequirePermission(value = "hrq:employee:read", scopeCheckedInService = true)
    fun detail(
        @PathVariable id: UUID,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) gradeAt: LocalDate?,
    ): Map<String, Any> {
        requireSelfOr(id, Role.EXEC, Role.PM, Role.QA, Role.ADMIN, Role.SYSADMIN, Role.AUDITOR)
        val e = employees.get(id)
        return java.util.Map.of(
            "employee", e, "grades", jdbc.grades(id), "credentials", jdbc.credentials(id),
            "gradeAt", jdbc.gradeAt(id, gradeAt ?: LocalDate.now()).orElse("NONE"),
        )
    }

    @PostMapping("/employees/{id}/grades")
    @ResponseStatus(HttpStatus.CREATED)
    @RequirePermission("hrq:grade:write")
    fun changeGrade(@PathVariable id: UUID, @Valid @RequestBody r: GradeChange): List<HrqJdbc.GradeRow> {
        employees.changeGrade(id, r.grade!!, r.validFrom!!, r.evidenceAttachmentId)
        return jdbc.grades(id)
    }

    @PostMapping("/employees/{id}:plan-resign")
    @RequirePermission("hrq:employee:write")
    fun planResign(@PathVariable id: UUID, @Valid @RequestBody r: ResignPlan): HrqJdbc.EmployeeRow =
        employees.planResign(id, r.resignPlannedOn!!)

    @PostMapping("/employees/{id}:terminate")
    @RequirePermission("hrq:employee:write")
    fun terminate(@PathVariable id: UUID, @Valid @RequestBody r: Termination): Map<String, Any> {
        val published = employees.terminate(id, r.resignedOn!!, r.source ?: "MANUAL")
        return java.util.Map.of("employee", employees.get(id), "eventPublished", published)
    }

    // ------------------------------------------------------------ 자격
    @PostMapping("/employees/{id}/credentials")
    @ResponseStatus(HttpStatus.CREATED)
    @RequirePermission(value = "hrq:credential:create", scopeCheckedInService = true)
    fun addCredential(@PathVariable id: UUID, @Valid @RequestBody r: CredentialRequest): Map<String, UUID> {
        requireSelfOr(id, Role.ADMIN)
        return java.util.Map.of("id", credentials.register(id, r.typeCode!!, r.certNo, r.acquiredOn!!, r.expiresOn))
    }

    /**
     * 자격 목록(웹 승인 큐 · 만료 칩) — 읽기 전용. hrq:employee:read 가 ALL 인 역할은 전체, SELF 범위(ENG · LABELER)는
     * 본인 자격만(SEC-HRQ-002 와 같은 규칙).
     */
    @GetMapping("/credentials")
    @RequirePermission(value = "hrq:employee:read", scopeCheckedInService = true)
    fun credentialList(@RequestParam(required = false) status: String?): List<Map<String, Any?>> {
        if (status != null && !CREDENTIAL_STATUS.matches(status)) {
            throw DomainException("HRQ-422-001", "status: PENDING|VALID|EXPIRING|EXPIRED|REJECTED|SUPERSEDED|REVOKED")
        }
        val only: UUID? = if (hasAny(*EMPLOYEE_READ_ALL)) null else actor.actorIdOrSystem()
        return jdbc.credentialList(status, only)
    }

    @PostMapping("/credentials/{id}:approve")
    @RequirePermission("hrq:credential:approve")
    fun approve(@PathVariable id: UUID): HrqJdbc.CredentialRow = credentials.approve(id)

    @PostMapping("/credentials/{id}:reject")
    @RequirePermission("hrq:credential:approve")
    fun reject(@PathVariable id: UUID, @Valid @RequestBody r: RejectRequest): Map<String, String> {
        credentials.reject(id, r.reason)
        return java.util.Map.of("status", "REJECTED")
    }

    // ------------------------------------------------------------ 등록요건
    @GetMapping("/compliance")
    @RequirePermission("hrq:compliance:read")
    fun compliance(
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) date: LocalDate?,
    ): ComplianceService.Evaluation = compliance.evaluate(date)

    @GetMapping("/compliance:forecast")
    @RequirePermission("hrq:compliance:read")
    fun forecast(
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) from: LocalDate?,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) to: LocalDate?,
    ): ComplianceService.Forecast = compliance.forecast(from, to)

    // ------------------------------------------------------------ 타임시트
    @PutMapping("/timesheets/{empId}/weeks/{isoWeek}")
    @RequirePermission(value = "hrq:timesheet:write", scopeCheckedInService = true)
    fun saveWeek(
        @PathVariable empId: UUID,
        @PathVariable isoWeek: String,
        @Valid @RequestBody r: WeekRequest,
    ): List<HrqJdbc.TimesheetRow> {
        requireSelfOr(empId)
        return timesheets.saveWeek(
            empId, isoWeek,
            r.entries!!.map { e -> TimesheetService.EntryInput(e.projectId!!, e.workDate!!, e.workType!!, e.hours!!) },
            r.submit,
        )
    }

    @PostMapping("/timesheets/approvals")
    @RequirePermission("hrq:timesheet:approve")
    fun approve(@Valid @RequestBody r: ApprovalRequest): TimesheetService.ApprovalResult =
        timesheets.approve(r.entryIds!!, r.delegationReason)

    /** (v0.3) 확정 타임시트 정정 — Idempotency-Key 필수(설계 B4). 같은 키 재요청은 공통 필터가 재반환(TC-HRQ-013) */
    @PostMapping("/timesheets/{id}:correct")
    @ResponseStatus(HttpStatus.CREATED)
    @RequirePermission(value = "hrq:timesheet:correct", scopeCheckedInService = true)
    fun correct(
        @PathVariable id: UUID,
        @RequestHeader(value = "Idempotency-Key", required = false) key: String?,
        @Valid @RequestBody r: CorrectRequest,
    ): HrqJdbc.TimesheetRow {
        if (key == null || key.isBlank()) {
            throw DomainException(CoreErrors.IDEMPOTENCY_KEY_REQUIRED, "정정 요청에는 Idempotency-Key 가 필수입니다")
        }
        val cur = jdbc.lockTimesheet(id)
            .orElseThrow { DomainException("HRQ-404-001", "타임시트 없음: $id") }
        requireSelfOr(cur.employeeId, Role.PM, Role.ADMIN)
        return timesheets.correct(id, TimesheetService.Correction(r.hours!!, r.workType, r.reason, r.adjustment))
    }

    @GetMapping("/timesheets/{empId}/weeks/{isoWeek}")
    @RequirePermission(value = "hrq:timesheet:read", scopeCheckedInService = true)
    fun week(@PathVariable empId: UUID, @PathVariable isoWeek: String): List<HrqJdbc.TimesheetRow> {
        requireSelfOr(empId, Role.EXEC, Role.PM, Role.ADMIN)
        val mon = weekMonday(isoWeek)
        return jdbc.entries(empId, mon, mon.plusDays(6))
    }

    @GetMapping("/timesheets/keys/{timesheetKey}/revisions")
    @RequirePermission(value = "hrq:timesheet:read", scopeCheckedInService = true)
    fun revisions(@PathVariable timesheetKey: UUID): List<HrqJdbc.TimesheetRow> {
        val rows = jdbc.revisions(timesheetKey)
        // SEC-HRQ-001: SELF 범위(ENG · LABELER)는 본인 타임시트 이력만 (week 조회와 같은 규칙)
        if (rows.isNotEmpty()) {
            requireSelfOr(rows[0].employeeId, Role.EXEC, Role.PM, Role.ADMIN)
        }
        return rows
    }

    // ------------------------------------------------------------ 월 마감
    /**
     * 월 마감 이력(웹) — 읽기 전용. 회사 전체 상태라 hrq:month-close:read(EXEC · PM · ADMIN · SYSADMIN, 모두 ALL, V0039)만 —
     * 재오픈하는 SYSADMIN 도 목록에서 고른다(HRQ-07).
     */
    @GetMapping("/month-close")
    @RequirePermission("hrq:month-close:read")
    fun monthCloses(): List<Map<String, Any?>> = jdbc.monthCloses()

    @PostMapping("/month-close/{yyyyMM}")
    @RequirePermission("hrq:month-close:write")
    fun close(@PathVariable yyyyMM: String): TimesheetService.CloseResult = timesheets.closeMonth(yyyyMM)

    /** 재오픈은 마감(ADMIN)과 분리 — hrq:month-close:reopen(SYSADMIN), CST 회계기간과 같은 구조(HRQ-07) */
    @PostMapping("/month-close/{yyyyMM}:reopen")
    @RequirePermission("hrq:month-close:reopen")
    fun reopen(@PathVariable yyyyMM: String, @Valid @RequestBody r: ReopenRequest): Map<String, Any?> {
        timesheets.reopenMonth(yyyyMM, r.reason)
        return jdbc.monthClose(yyyyMM)
    }

    private companion object {
        /** hrq:employee:read 가 ALL 범위인 역할 (V0010 시드) */
        private val EMPLOYEE_READ_ALL = arrayOf(Role.EXEC, Role.PM, Role.QA, Role.ADMIN, Role.SYSADMIN, Role.AUDITOR)

        private val CREDENTIAL_STATUS = Regex("PENDING|VALID|EXPIRING|EXPIRED|REJECTED|SUPERSEDED|REVOKED")
        private val ISO_WEEK = Regex("^\\d{4}-W\\d{2}$")

        private fun hasAny(vararg roles: Role): Boolean {
            val p = AtomAuthentication.currentPrincipal().orElseThrow()
            for (r in roles) {
                if (p.has(r)) {
                    return true
                }
            }
            return false
        }

        private fun weekMonday(isoWeek: String?): LocalDate {
            if (isoWeek == null || !ISO_WEEK.matches(isoWeek)) {
                throw DomainException("HRQ-422-001", "ISO 주차 형식 YYYY-Www")
            }
            return LocalDate.of(isoWeek.substring(0, 4).toInt(), 1, 4)
                .with(IsoFields.WEEK_OF_WEEK_BASED_YEAR, isoWeek.substring(6).toLong())
                .with(DayOfWeek.MONDAY)
        }
    }
}
