package com.atomeng.erp.sal

import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.hrq.api.AssignmentFeasibilityQuery
import com.atomeng.erp.sal.adapter.out.hrq.HrqAssignmentFeasibilityAdapter
import com.atomeng.erp.sal.application.FeasibilityGate
import com.atomeng.erp.sal.application.port.AssignmentFeasibilityPort.PlannedEngineer
import com.atomeng.erp.sal.application.port.AssignmentFeasibilityPort.Request
import com.atomeng.erp.sal.application.port.AssignmentFeasibilityPort.Result
import com.atomeng.erp.sal.application.port.AssignmentFeasibilityPort.Violation
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.jdbc.core.JdbcTemplate

/** BR-SAL-011 계약 서명 판정 · HRQ 어댑터 입력 변환(묶음 O) — 합성 값만, DB 없음 */
class FeasibilityGateTest {

    private val emp = UUID.nameUUIDFromBytes("합성 기술자".toByteArray())
    private val hard = Violation("R-RESIGNED", "HARD", emp, "SENIOR", "합성: 퇴사 예정")
    private val shortage = Violation("R-CAPACITY", "SOFT", null, "MASTER", "합성: MASTER 여력 부족")
    private val load = Violation("R-LOAD-100", "SOFT", emp, "SENIOR", "합성: 투입률 120%")

    @Test
    @DisplayName("HARD 위반 → 409 SAL-409-003, problem 속성 violations · conflicts = HARD, warnings = SOFT 전부")
    fun hardBlocks() {
        val f = Result(false, listOf(hard), listOf(shortage, load))
        assertThatThrownBy { FeasibilityGate.enforce(f, true) }.isInstanceOfSatisfying(DomainException::class.java) { e ->
            assertThat(e.code()).isEqualTo("SAL-409-003")
            assertThat(e.httpStatus()).isEqualTo(409)
            assertThat(e.properties()["violations"]).isEqualTo(listOf(hard))
            assertThat(e.properties()["conflicts"]).isEqualTo(listOf(hard))
            assertThat(e.properties()["warnings"]).isEqualTo(listOf(shortage, load))
        }
        // 설정을 꺼도 HARD 는 막는다
        assertThatThrownBy { FeasibilityGate.enforce(f, false) }.hasMessageContaining("R-RESIGNED")
    }

    @Test
    @DisplayName("등급 여력 부족만 → block-on-shortage=true 면 409 SAL-409-020(violations = 부족 목록), false 면 경고로 통과")
    fun shortageBlocksByDefault() {
        val f = Result(true, listOf(), listOf(shortage, load))
        assertThatThrownBy { FeasibilityGate.enforce(f, true) }.isInstanceOfSatisfying(DomainException::class.java) { e ->
            assertThat(e.code()).isEqualTo("SAL-409-020")
            assertThat(e.properties()["violations"]).isEqualTo(listOf(shortage))
            assertThat(e.properties()["warnings"]).isEqualTo(listOf(load))
        }
        assertThat(FeasibilityGate.enforce(f, false)).containsExactly(shortage, load)
    }

    @Test
    @DisplayName("SOFT(R-LOAD-100 · R-GRADE)만 → 통과, 경고 목록을 그대로 돌려준다")
    fun softOnlyPasses() {
        val grade = Violation("R-GRADE", "SOFT", emp, "INTER", "합성: 제안 등급 > HRQ 등급")
        assertThat(FeasibilityGate.enforce(Result(true, listOf(), listOf(load, grade)), true)).containsExactly(load, grade)
        assertThat(FeasibilityGate.enforce(Result.okResult(), true)).isEmpty()
    }

    @Test
    @DisplayName("HRQ 어댑터: 제안 기술자의 SAL 등급을 HRQ 등급으로 바꾸고 역할 · 투입률 · 기간을 그대로 넘긴다, HRQ 위반은 HARD/SOFT 그대로")
    fun adapterPassesPlannedEngineers() {
        var seen: AssignmentFeasibilityQuery.Request? = null
        val hrq = object : AssignmentFeasibilityQuery {
            override fun check(request: AssignmentFeasibilityQuery.Request): AssignmentFeasibilityQuery.Feasibility {
                seen = request
                return AssignmentFeasibilityQuery.Feasibility(false,
                    listOf(AssignmentFeasibilityQuery.Conflict("R-CONC-03", "HARD", emp, "MASTER", "합성: 책임 동시 수행")),
                    listOf(AssignmentFeasibilityQuery.Conflict("R-GRADE", "SOFT", emp, "SENIOR", "합성: 등급")))
            }
        }
        val adapter = HrqAssignmentFeasibilityAdapter(hrq, JdbcTemplate())   // 견적 없음 → DB 조회 안 함
        val from = LocalDate.of(2031, 4, 1)
        val to = LocalDate.of(2031, 6, 30)
        val r = adapter.check(Request(null, null, from, to, listOf(
            PlannedEngineer(emp, "RESPONSIBLE", "SPECIAL", BigDecimal("0.50"), null, null),
            PlannedEngineer(emp, "PARTICIPANT", "BEGINNER", BigDecimal("1.20"), from, from.plusDays(9)),
        )))
        val req = seen!!
        assertThat(req.from).isEqualTo(from)
        assertThat(req.to).isEqualTo(to)
        assertThat(req.gradeDemands).isEmpty()
        assertThat(req.plannedEngineers.map { it.grade }).containsExactly("MASTER", "JUNIOR")
        assertThat(req.plannedEngineers.map { it.role }).containsExactly("RESPONSIBLE", "PARTICIPANT")
        assertThat(req.plannedEngineers[1].ratio).isEqualByComparingTo("1.20")
        assertThat(req.plannedEngineers[1].to).isEqualTo(from.plusDays(9))
        assertThat(r.ok).isFalse()
        assertThat(r.conflicts.map { it.code }).containsExactly("R-CONC-03")
        assertThat(r.warnings.single().severity).isEqualTo("SOFT")
    }
}
