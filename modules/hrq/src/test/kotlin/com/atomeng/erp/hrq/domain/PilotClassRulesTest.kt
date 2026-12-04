package com.atomeng.erp.hrq.domain

import com.atomeng.erp.hrq.domain.pilot.PilotClassRules
import com.atomeng.erp.hrq.domain.pilot.PilotClassRules.Credential
import com.atomeng.erp.hrq.domain.pilot.PilotClassRules.Rule
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.api.Test

/** 드론 조종자 증명 종별(항공안전법 시행규칙 제306조제4항 구간, V0071 과 같은 값) — 합성 자격 */
class PilotClassRulesTest {

    private val rules = listOf(
        Rule("DRONE_PILOT_1", 1, BigDecimal("25"), null, true, "제306조제4항제1호"),
        Rule("DRONE_PILOT_2", 2, BigDecimal("7"), BigDecimal("25"), true, "제306조제4항제2호"),
        Rule("DRONE_PILOT_3", 3, BigDecimal("2"), BigDecimal("7"), true, "제306조제4항제3호"),
        Rule("DRONE_PILOT_4", 4, BigDecimal("0.25"), BigDecimal("2"), true, "제306조제4항제4호"),
    )
    private val day = LocalDate.of(2026, 12, 3)

    private fun cred(type: String, status: String = "VALID", expires: LocalDate? = null) =
        Credential(UUID.randomUUID(), type, status, LocalDate.of(2024, 1, 1), expires)

    @ParameterizedTest(name = "MTOW {0}kg · 보유 {1} → {2}/{3}")
    @CsvSource(
        "0.25, NONE,          true,  NOT_REQUIRED",
        "0.26, DRONE_PILOT_4, true,  VALID_CREDENTIAL",
        "2,    DRONE_PILOT_4, true,  VALID_CREDENTIAL",
        "2.01, DRONE_PILOT_4, false, NO_CREDENTIAL",
        "7,    DRONE_PILOT_3, true,  VALID_CREDENTIAL",
        "7.5,  DRONE_PILOT_3, false, NO_CREDENTIAL",
        "25,   DRONE_PILOT_2, true,  VALID_CREDENTIAL",
        "25.1, DRONE_PILOT_2, false, NO_CREDENTIAL",
        "25.1, DRONE_PILOT_1, true,  VALID_CREDENTIAL",
        "3,    DRONE_PILOT_1, true,  VALID_CREDENTIAL",
    )
    @DisplayName("구간 경계(초과 · 이하) · 상위 종은 하위 종 기체 조종 가능(고시 제6조)")
    fun bands(mtow: String, held: String, valid: Boolean, reason: String) {
        val creds = if (held == "NONE") listOf() else listOf(cred(held))
        val d = PilotClassRules.decide(rules, BigDecimal(mtow), day, creds)
        assertThat(d.valid).isEqualTo(valid)
        assertThat(d.reason).isEqualTo(reason)
        assertThat(d.ruleVerified).isTrue()
    }

    @Test
    @DisplayName("만료 · PENDING · 규칙 없음 · MTOW 미등록(1종 요구) · 미확인 규칙 표시")
    fun edges() {
        val expired = PilotClassRules.decide(rules, BigDecimal("5"), day, listOf(cred("DRONE_PILOT_3", expires = day.minusDays(1))))
        assertThat(expired.reason).isEqualTo("NO_CREDENTIAL")
        val lastDay = PilotClassRules.decide(rules, BigDecimal("5"), day, listOf(cred("DRONE_PILOT_3", expires = day)))
        assertThat(lastDay.valid).isTrue()
        val pending = PilotClassRules.decide(rules, BigDecimal("5"), day, listOf(cred("DRONE_PILOT_3", status = "PENDING")))
        assertThat(pending.valid).isFalse()
        assertThat(pending.detail).contains("PENDING")
        assertThat(PilotClassRules.decide(listOf(), BigDecimal("5"), day, listOf()).reason).isEqualTo("NO_RULE")
        val unknownMtow = PilotClassRules.decide(rules, null, day, listOf(cred("DRONE_PILOT_2")))
        assertThat(unknownMtow.valid).isFalse()
        assertThat(unknownMtow.requiredType).isEqualTo("DRONE_PILOT_1")
        val unverified = rules.map { it.copy(verified = false) }
        val u = PilotClassRules.decide(unverified, BigDecimal("5"), day, listOf(cred("DRONE_PILOT_3")))
        assertThat(u.ruleVerified).isFalse()
        assertThat(u.detail).contains("⚠️")
    }
}
