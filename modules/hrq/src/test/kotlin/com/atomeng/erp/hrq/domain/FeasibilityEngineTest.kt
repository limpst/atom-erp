package com.atomeng.erp.hrq.domain

import com.atomeng.erp.hrq.domain.assignment.FeasibilityEngine
import com.atomeng.erp.hrq.domain.assignment.FeasibilityEngine.Concurrency
import com.atomeng.erp.hrq.domain.assignment.FeasibilityEngine.Demand
import com.atomeng.erp.hrq.domain.assignment.FeasibilityEngine.Load
import com.atomeng.erp.hrq.domain.assignment.FeasibilityEngine.Planned
import com.atomeng.erp.hrq.domain.assignment.FeasibilityEngine.Staff
import com.atomeng.erp.hrq.domain.compliance.ComplianceEngine.Grade
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/** 투입 가능성 사전 검사(BR-SAL-011) — 합성 직원 · 합성 기간 */
class FeasibilityEngineTest {

    private val from = LocalDate.of(2026, 3, 2)   // 월
    private val to = LocalDate.of(2026, 3, 13)    // 금 → 평일 10일
    private val a = UUID.nameUUIDFromBytes("a".toByteArray())
    private val b = UUID.nameUUIDFromBytes("b".toByteArray())
    private val staff = mapOf(
        a to Staff(a, Grade.MASTER, LocalDate.of(2020, 1, 1), null),
        b to Staff(b, Grade.INTER, LocalDate.of(2020, 1, 1), null),
    )
    private val conc = listOf(Concurrency("R-CONC-03", "RESPONSIBLE", 3, "HARD"))

    private fun resp(emp: UUID, s: Int, e: Int, ratio: String = "0.20") =
        Load(emp, "RESPONSIBLE", LocalDate.of(2026, 3, s), LocalDate.of(2026, 3, e), BigDecimal(ratio))

    @Test
    @DisplayName("동시 수행: 기존 책임 3건이 하루라도 겹치면 4건째 HARD(R-CONC-03), 겹치지 않으면 통과")
    fun concurrency() {
        val p = listOf(Planned(a, "RESPONSIBLE", BigDecimal("0.20")))
        val overlap = listOf(resp(a, 1, 5), resp(a, 4, 9), resp(a, 5, 20))   // 3/5 에 3건
        val r = FeasibilityEngine.evaluate(from, to, p, listOf(), staff, overlap, conc)
        assertThat(r.ok).isFalse()
        assertThat(r.hard.map { it.code }).containsExactly("R-CONC-03")
        val apart = listOf(resp(a, 1, 3), resp(a, 4, 6), resp(a, 7, 9))     // 하루 최대 1건
        assertThat(FeasibilityEngine.evaluate(from, to, p, listOf(), staff, apart, conc).ok).isTrue()
    }

    @Test
    @DisplayName("투입률: 기존 1.0 + 0.6 → 160% HARD(R-LOAD-150), 기존 0.6 + 0.6 → 120% SOFT(R-LOAD-100, ok=true)")
    fun load() {
        val p = listOf(Planned(b, "PARTICIPANT", BigDecimal("0.60")))
        val full = listOf(Load(b, "PARTICIPANT", from, to, BigDecimal.ONE))
        val r = FeasibilityEngine.evaluate(from, to, p, listOf(), staff, full, conc)
        assertThat(r.hard.map { it.code }).containsExactly("R-LOAD-150")
        val part = listOf(Load(b, "PARTICIPANT", from, to, BigDecimal("0.60")))
        val r2 = FeasibilityEngine.evaluate(from, to, p, listOf(), staff, part, conc)
        assertThat(r2.ok).isTrue()
        assertThat(r2.soft.map { it.code }).containsExactly("R-LOAD-100")
    }

    @Test
    @DisplayName("퇴사 예정일이 기간 끝보다 앞이면 HARD(R-RESIGNED), 끝날과 같으면 통과(당일까지 재직)")
    fun resigned() {
        val p = listOf(Planned(b, "PARTICIPANT", BigDecimal("0.5")))
        val leaving = mapOf(b to Staff(b, Grade.INTER, LocalDate.of(2020, 1, 1), LocalDate.of(2026, 3, 10)))
        assertThat(FeasibilityEngine.evaluate(from, to, p, listOf(), leaving, listOf(), conc).hard.map { it.code })
            .containsExactly("R-RESIGNED")
        val lastDay = mapOf(b to Staff(b, Grade.INTER, LocalDate.of(2020, 1, 1), to))
        assertThat(FeasibilityEngine.evaluate(from, to, p, listOf(), lastDay, listOf(), conc).ok).isTrue()
        val unknown = UUID.randomUUID()
        assertThat(FeasibilityEngine.evaluate(from, to, listOf(Planned(unknown, "PARTICIPANT", BigDecimal.ONE)), listOf(),
            staff, listOf(), conc).hard.map { it.code }).containsExactly("R-INPUT")
    }

    @Test
    @DisplayName("등급별 수요: 평일 10일 · MASTER 이상 15인·일 = 1.5명 > 여력 1.0 → SOFT R-CAPACITY, INTER 8인·일은 INTER 여력으로 충족")
    fun capacity() {
        assertThat(FeasibilityEngine.weekdays(from, to)).isEqualTo(10)
        val r = FeasibilityEngine.evaluate(from, to, listOf(),
            listOf(Demand(Grade.MASTER, BigDecimal("15")), Demand(Grade.INTER, BigDecimal("8"))), staff, listOf(), conc)
        assertThat(r.ok).isTrue()
        assertThat(r.soft).hasSize(1)
        assertThat(r.soft[0].code).isEqualTo("R-CAPACITY")
        assertThat(r.soft[0].grade).isEqualTo("MASTER")
        // 하위 등급 수요는 상위 등급 여력으로도 채운다(높은 수요부터 · 낮은 적격 등급부터)
        val up = FeasibilityEngine.evaluate(from, to, listOf(), listOf(Demand(Grade.JUNIOR, BigDecimal("20"))), staff, listOf(), conc)
        assertThat(up.soft).isEmpty()
    }

    @Test
    @DisplayName("SAL 제안 기술자(2026-12-03): 제안 등급 MASTER 인데 HRQ 등급 INTER → SOFT R-GRADE(ok=true), 같거나 높으면 통과")
    fun proposedGrade() {
        val low = FeasibilityEngine.evaluate(from, to, listOf(Planned(b, "PARTICIPANT", BigDecimal("0.5"), Grade.MASTER)), listOf(),
            staff, listOf(), conc)
        assertThat(low.ok).isTrue()
        assertThat(low.soft.map { it.code }).containsExactly("R-GRADE")
        assertThat(low.soft[0].employeeId).isEqualTo(b)
        val same = FeasibilityEngine.evaluate(from, to, listOf(Planned(a, "PARTICIPANT", BigDecimal("0.5"), Grade.SENIOR)), listOf(),
            staff, listOf(), conc)
        assertThat(same.soft).isEmpty()
        val noGrade = mapOf(b to Staff(b, null, LocalDate.of(2020, 1, 1), null))
        assertThat(FeasibilityEngine.evaluate(from, to, listOf(Planned(b, "PARTICIPANT", BigDecimal.ONE, Grade.JUNIOR)), listOf(),
            noGrade, listOf(), conc).soft.map { it.code }).containsExactly("R-GRADE")
    }

    @Test
    @DisplayName("SAL 제안 기술자: 기술자 기간이 따로 있으면 그 기간으로 검사 — 기간 밖 퇴사 · 투입은 영향 없음, 끝 < 시작은 HARD R-INPUT")
    fun perEngineerPeriod() {
        // 퇴사 예정 3/10, 요청 기간 3/2~3/13 이지만 기술자 기간 3/2~3/6 → 통과
        val leaving = mapOf(b to Staff(b, Grade.INTER, LocalDate.of(2020, 1, 1), LocalDate.of(2026, 3, 10)))
        val early = Planned(b, "PARTICIPANT", BigDecimal("0.5"), null, from, LocalDate.of(2026, 3, 6))
        assertThat(FeasibilityEngine.evaluate(from, to, listOf(early), listOf(), leaving, listOf(), conc).ok).isTrue()
        // 기존 투입 1.0 이 3/9~3/13 에만 있으면 기술자 기간 3/2~3/6 의 투입률 합은 0.5 → 통과
        val late = listOf(Load(b, "PARTICIPANT", LocalDate.of(2026, 3, 9), to, BigDecimal.ONE))
        val r = FeasibilityEngine.evaluate(from, to, listOf(early), listOf(), staff, late, conc)
        assertThat(r.hard).isEmpty()
        assertThat(r.soft).isEmpty()
        // 요청 기간 전체로 보면 1.5 → SOFT
        val whole = FeasibilityEngine.evaluate(from, to, listOf(Planned(b, "PARTICIPANT", BigDecimal("0.5"))), listOf(), staff, late, conc)
        assertThat(whole.soft.map { it.code }).containsExactly("R-LOAD-100")
        val bad = Planned(b, "PARTICIPANT", BigDecimal("0.5"), null, to, from)
        assertThat(FeasibilityEngine.evaluate(from, to, listOf(bad), listOf(), staff, listOf(), conc).hard.map { it.code })
            .containsExactly("R-INPUT")
    }
}
