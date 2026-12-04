package com.atomeng.erp

import com.atomeng.erp.eqp.adapter.out.hrq.HrqPilotQualificationAdapter
import com.atomeng.erp.eqp.application.port.PilotQualificationPort
import com.atomeng.erp.hrq.api.AssignmentFeasibilityQuery
import com.atomeng.erp.hrq.api.AssignmentFeasibilityQuery.GradeDemand
import com.atomeng.erp.hrq.api.AssignmentFeasibilityQuery.PlannedEngineer
import com.atomeng.erp.hrq.api.AssignmentFeasibilityQuery.Request
import com.atomeng.erp.hrq.api.PilotQualificationQuery
import com.atomeng.erp.sal.adapter.out.hrq.HrqAssignmentFeasibilityAdapter
import com.atomeng.erp.sal.application.port.AssignmentFeasibilityPort
import com.atomeng.erp.support.IntegrationTestBase
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired

/**
 * HRQ 실제 어댑터 2개(2026-12-03, 운영 기동 차단 EQP-03 · SAL-08 해소) — 실제 DB 규칙 · 자격 · 투입으로 판정한다.
 * 통합 시험의 다른 흐름은 TestBeans 의 @Primary 대역을 계속 쓰고, 여기서는 실제 빈을 이름으로 꺼내 부른다. 합성 직원 · 2031년 기간만 쓴다.
 */
class HrqPortsIntegrationTest : IntegrationTestBase() {

    @Autowired
    lateinit var pilots: PilotQualificationQuery

    @Autowired
    lateinit var feasibility: AssignmentFeasibilityQuery

    @Autowired
    lateinit var eqpAdapter: HrqPilotQualificationAdapter

    @Autowired
    lateinit var salAdapter: HrqAssignmentFeasibilityAdapter

    private val day = LocalDate.of(2031, 3, 3)

    private fun employee(prefix: String, grade: String? = null, resignPlanned: LocalDate? = null): UUID {
        val id = UUID.randomUUID()
        val no = prefix + "-" + id.toString().substring(0, 8)
        jdbc.update("INSERT INTO core.employee(id, emp_no, name, hire_date, created_by, updated_by) VALUES (?, ?, '합성 직원', DATE '2020-01-01', ?, ?)",
            id, no, id, id)
        jdbc.update(
            """
            INSERT INTO hrq.employee(id, emp_no, name, field, employment_type, status, hired_on, resign_planned_on, created_by, updated_by)
            VALUES (?, ?, '합성 직원', 'ARCH', 'FULLTIME', ?, DATE '2020-01-01', ?, ?, ?)
            """.trimIndent(), id, no, if (resignPlanned == null) "ACTIVE" else "RESIGN_PLANNED", resignPlanned, id, id,
        )
        if (grade != null) {
            jdbc.update("INSERT INTO hrq.grade_history(id, employee_id, grade, valid_from, created_by) VALUES (?, ?, ?, DATE '2020-01-01', ?)",
                UUID.randomUUID(), id, grade, id)
        }
        return id
    }

    private fun credential(emp: UUID, type: String, status: String, expires: LocalDate? = null) {
        jdbc.update(
            """
            INSERT INTO hrq.credential(id, employee_id, type_code, acquired_on, expires_on, status, created_by, updated_by)
            VALUES (?, ?, ?, DATE '2025-01-01', ?, ?, ?, ?)
            """.trimIndent(), UUID.randomUUID(), emp, type, expires, status, emp, emp,
        )
    }

    private fun project(): UUID {
        val client = UUID.randomUUID()
        val project = UUID.randomUUID()
        val sfx = project.toString().substring(0, 8)
        jdbc.update("INSERT INTO core.client(id, client_no, name, client_type, created_by, updated_by) VALUES (?, ?, '합성발주처', 'PRIVATE', ?, ?)",
            client, "CL-HP-$sfx", client, client)
        jdbc.update("INSERT INTO core.project(id, project_no, name, service_type, client_id, created_by, updated_by) VALUES (?, ?, '합성 과업', 'PRECISE_DIAG', ?, ?, ?)",
            project, "PRJ-HP-$sfx", client, client, client)
        return project
    }

    private fun member(project: UUID, emp: UUID, role: String, from: LocalDate, to: LocalDate) {
        jdbc.update("INSERT INTO core.project_member(project_id, employee_id, role_in_project, from_date, to_date) VALUES (?, ?, ?, ?, ?)",
            project, emp, role, from, to)
    }

    @Test
    @DisplayName("TC-EQP-011 실연동: 3종 보유자는 5kg VALID · 10kg INVALID, 1종은 10kg VALID, PENDING · 만료 · 비직원 INVALID, 250g 이하 증명 불필요, EQP 어댑터가 그대로 옮김")
    fun pilotQualification() {
        val p3 = employee("PQ3")
        credential(p3, "DRONE_PILOT_3", "VALID")
        assertThat(pilots.check(p3, BigDecimal("5"), day).valid).isTrue()
        val heavy = pilots.check(p3, BigDecimal("10"), day)
        assertThat(heavy.valid).isFalse()
        assertThat(heavy.reason).isEqualTo("NO_CREDENTIAL")
        assertThat(heavy.requiredType).isEqualTo("DRONE_PILOT_2")
        assertThat(heavy.ruleVerified).isTrue()

        val p1 = employee("PQ1")
        credential(p1, "DRONE_PILOT_1", "VALID")
        assertThat(pilots.check(p1, BigDecimal("10"), day).valid).isTrue()

        val pending = employee("PQP")
        credential(pending, "DRONE_PILOT_1", "PENDING")
        assertThat(pilots.check(pending, BigDecimal("1"), day).valid).isFalse()
        val expired = employee("PQE")
        credential(expired, "DRONE_PILOT_1", "VALID", day.minusDays(1))
        assertThat(pilots.check(expired, BigDecimal("1"), day).valid).isFalse()
        assertThat(pilots.check(UUID.randomUUID(), BigDecimal("1"), day).reason).isEqualTo("NOT_EMPLOYEE")
        assertThat(pilots.check(pending, BigDecimal("0.25"), day).reason).isEqualTo("NOT_REQUIRED")

        val ok = eqpAdapter.check(p3, BigDecimal("5"), day)
        assertThat(ok.status).isEqualTo(PilotQualificationPort.Status.VALID)
        val no = eqpAdapter.check(p3, BigDecimal("10"), day)
        assertThat(no.status).isEqualTo(PilotQualificationPort.Status.INVALID)
        assertThat(no.detail).startsWith("NO_CREDENTIAL")
    }

    @Test
    @DisplayName("BR-SAL-011 실연동: 책임 3건 겹친 기술자를 책임으로 지명 → HARD R-CONC-03 · 퇴사 예정 → HARD, 겹침 없는 기술자 → ok, 등급 수요 부족은 경고만, SAL 어댑터는 견적 없으면 ok")
    fun assignmentFeasibility() {
        val from = LocalDate.of(2031, 4, 1)
        val to = LocalDate.of(2031, 6, 30)
        val busy = employee("AF-B", "MASTER")
        repeat(3) { member(project(), busy, "RESP", from.minusDays(10), to.plusDays(10)) }
        val free = employee("AF-F", "SENIOR")
        val leaving = employee("AF-L", "INTER", resignPlanned = LocalDate.of(2031, 5, 15))

        val busyReq = Request(from, to, listOf(PlannedEngineer(busy, "RESPONSIBLE", BigDecimal("0.2"))), listOf(), null)
        val r = feasibility.check(busyReq)
        assertThat(r.ok).isFalse()
        assertThat(r.conflicts.map { it.code }).contains("R-CONC-03")
        assertThat(r.conflicts.first { it.code == "R-CONC-03" }.employeeId).isEqualTo(busy)
        // 기존 투입률 3.0 (project_member 1.0 × 3) + 0.2 → 150% 초과도 HARD
        assertThat(r.conflicts.map { it.code }).contains("R-LOAD-150")

        val leave = feasibility.check(Request(from, to, listOf(PlannedEngineer(leaving, "PARTICIPANT", BigDecimal("0.5"))), listOf(), null))
        assertThat(leave.conflicts.map { it.code }).containsExactly("R-RESIGNED")

        val good = feasibility.check(Request(from, to, listOf(PlannedEngineer(free, "RESPONSIBLE", BigDecimal("0.5"))),
            listOf(GradeDemand("MASTER", BigDecimal("1000000"))), null))
        assertThat(good.ok).isTrue()
        assertThat(good.warnings.map { it.code }).contains("R-CAPACITY")

        assertThat(feasibility.check(Request(to, from, listOf(), listOf(), null)).conflicts.map { it.code }).containsExactly("R-INPUT")
        assertThat(salAdapter.check(AssignmentFeasibilityPort.Request(UUID.randomUUID(), null, from, to, listOf())).ok).isTrue()
    }

    @Test
    @DisplayName("묶음 O: SAL 어댑터가 제안 기술자를 넘긴다 — 퇴사 예정 → HARD R-RESIGNED, 제안 특급(SPECIAL) · HRQ SENIOR → SOFT R-GRADE, 기술자 기간이 퇴사 전이면 통과 · 지명 후보는 기준일 재직 · 등급 있는 사람만")
    fun salAdapterPassesPlannedEngineers() {
        val from = LocalDate.of(2031, 4, 1)
        val to = LocalDate.of(2031, 6, 30)
        val free = employee("PE-F", "SENIOR")
        val leaving = employee("PE-L", "INTER", resignPlanned = LocalDate.of(2031, 5, 15))
        val noGrade = employee("PE-N")
        fun planned(emp: UUID, grade: String, pFrom: LocalDate? = null, pTo: LocalDate? = null) =
            AssignmentFeasibilityPort.PlannedEngineer(emp, "PARTICIPANT", grade, BigDecimal("0.5"), pFrom, pTo)

        val r = salAdapter.check(AssignmentFeasibilityPort.Request(null, null, from, to,
            listOf(planned(leaving, "INTERMEDIATE"), planned(free, "SPECIAL"))))
        assertThat(r.ok).isFalse()
        assertThat(r.conflicts.map { it.code to it.employeeId }).containsExactly("R-RESIGNED" to leaving)
        assertThat(r.warnings.map { it.code to it.employeeId }).containsExactly("R-GRADE" to free)

        // 퇴사 예정일 전까지만 투입하는 제안이면 통과
        val early = salAdapter.check(AssignmentFeasibilityPort.Request(null, null, from, to,
            listOf(planned(leaving, "INTERMEDIATE", from, LocalDate.of(2031, 5, 15)))))
        assertThat(early.ok).isTrue()
        assertThat(early.warnings).isEmpty()

        val on = LocalDate.of(2031, 6, 1)
        val ids = feasibility.candidates(on).map { it.employeeId }
        assertThat(ids).contains(free).doesNotContain(leaving, noGrade)
        assertThat(feasibility.candidates(on).first { it.employeeId == free }.grade).isEqualTo("SENIOR")
        assertThat(feasibility.candidates(LocalDate.of(2031, 5, 1)).map { it.employeeId }).contains(leaving)
    }
}
