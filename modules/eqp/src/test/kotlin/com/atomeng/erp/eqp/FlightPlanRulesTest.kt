package com.atomeng.erp.eqp

import com.atomeng.erp.eqp.domain.FlightPlanRules
import com.atomeng.erp.eqp.domain.FlightPlanRules.Action
import com.atomeng.erp.eqp.domain.FlightPlanRules.Level
import com.atomeng.erp.eqp.domain.FlightPlanRules.Status
import java.math.BigDecimal
import java.time.Instant
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/** 드론 비행계획 상태 기계 · 사전 검사 판정 (V0064) — 순수 도메인, 합성 값만 */
class FlightPlanRulesTest {

    private val from: Instant = Instant.parse("2026-12-10T01:00:00Z")
    private val to: Instant = Instant.parse("2026-12-10T02:00:00Z")

    private fun ok(): FlightPlanRules.Inputs = FlightPlanRules.Inputs(
        from, to, BigDecimal("60"), BigDecimal("150"), "VALID", "STUB", true, "보험 OK", true, "사용 가능",
        "SYN-DOS-1", from.minusSeconds(3600), to.plusSeconds(3600), false, false, null, false,
    )

    @Test
    @DisplayName("상태 기계: 허용 전이 11건만, 끝 상태(COMPLETED · CANCELLED)는 아무것도 못 함")
    fun transitions() {
        var allowed = 0
        for (s in Status.entries) {
            for (a in Action.entries) {
                if (FlightPlanRules.next(s, a) != null) {
                    allowed++
                }
            }
        }
        assertThat(allowed).isEqualTo(11)
        assertThat(FlightPlanRules.next(Status.DRAFT, Action.SUBMIT)).isEqualTo(Status.SUBMITTED)
        assertThat(FlightPlanRules.next(Status.SUBMITTED, Action.APPROVE)).isEqualTo(Status.APPROVED)
        assertThat(FlightPlanRules.next(Status.SUBMITTED, Action.REJECT)).isEqualTo(Status.REJECTED)
        assertThat(FlightPlanRules.next(Status.REJECTED, Action.SUBMIT)).isEqualTo(Status.SUBMITTED)
        assertThat(FlightPlanRules.next(Status.APPROVED, Action.RECORD_FLIGHT)).isEqualTo(Status.COMPLETED)
        assertThat(FlightPlanRules.next(Status.DRAFT, Action.APPROVE)).isNull()          // 제출 없이 승인 금지
        assertThat(FlightPlanRules.next(Status.DRAFT, Action.RECORD_FLIGHT)).isNull()    // 승인 없이 비행 기록 금지
        assertThat(FlightPlanRules.next(Status.APPROVED, Action.ENTER_AUTHORITY)).isNull() // 승인 뒤 관할 승인 변경 금지
        for (a in Action.entries) {
            assertThat(FlightPlanRules.next(Status.COMPLETED, a)).isNull()
            assertThat(FlightPlanRules.next(Status.CANCELLED, a)).isNull()
        }
    }

    @Test
    @DisplayName("사전 검사: 모두 유효면 통과, 예약 미연결 · 반출 전은 WARN(통과에 영향 없음)")
    fun allValid() {
        val c = FlightPlanRules.evaluate(ok())
        assertThat(c.map { it.code }).containsExactly("PILOT_QUALIFICATION", "DRONE_INSURANCE", "DRONE_CALIBRATION",
            "AUTHORITY_APPROVAL", "ALTITUDE_LIMIT", "RESERVATION", "CHECKOUT")
        assertThat(FlightPlanRules.passes(c)).isTrue()
        assertThat(c.filter { !it.ok }.map { it.level }).containsOnly(Level.WARN)
    }

    @Test
    @DisplayName("사전 검사: 자격 무효 · 조회 불가(Fail-closed) · 보험 미등록 · 검교정 무효 · 관할 승인 없음/기간 밖 · 고도 초과 · 예약 불일치 = BLOCK")
    fun blockers() {
        fun failed(i: FlightPlanRules.Inputs): List<String> =
            FlightPlanRules.evaluate(i).filter { it.level == Level.BLOCK && !it.ok }.map { it.code }
        assertThat(failed(ok().copy(pilotStatus = "INVALID", pilotDetail = "만료"))).containsExactly("PILOT_QUALIFICATION")
        val unavailable = FlightPlanRules.evaluate(ok().copy(pilotStatus = "UNAVAILABLE"))
        assertThat(unavailable[0].detail).contains("Fail-closed")
        assertThat(FlightPlanRules.passes(unavailable)).isFalse()
        assertThat(failed(ok().copy(insuranceCovers = null))).containsExactly("DRONE_INSURANCE")
        assertThat(failed(ok().copy(insuranceCovers = false))).containsExactly("DRONE_INSURANCE")
        assertThat(failed(ok().copy(calibrationValid = false))).containsExactly("DRONE_CALIBRATION")
        assertThat(failed(ok().copy(authorityNo = null))).containsExactly("AUTHORITY_APPROVAL")
        // 관할 승인 기간이 계획 끝을 덮지 못함
        assertThat(failed(ok().copy(authorityTo = to.minusSeconds(1)))).containsExactly("AUTHORITY_APPROVAL")
        // 경계: 승인 기간 = 계획 기간이면 통과
        assertThat(failed(ok().copy(authorityFrom = from, authorityTo = to))).isEmpty()
        assertThat(failed(ok().copy(maxAltM = BigDecimal("150.0")))).isEmpty()
        assertThat(failed(ok().copy(maxAltM = BigDecimal("150.1")))).containsExactly("ALTITUDE_LIMIT")
        assertThat(failed(ok().copy(reservationLinked = true, reservationOk = false, reservationDetail = "REQUESTED")))
            .containsExactly("RESERVATION")
        assertThat(failed(ok().copy(reservationLinked = true, reservationOk = true, reservationDetail = "CONFIRMED"))).isEmpty()
    }
}
