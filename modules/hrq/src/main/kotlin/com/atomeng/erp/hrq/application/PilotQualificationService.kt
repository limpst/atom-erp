package com.atomeng.erp.hrq.application

import com.atomeng.erp.hrq.api.PilotQualificationQuery
import com.atomeng.erp.hrq.api.PilotQualificationQuery.PilotCheck
import com.atomeng.erp.hrq.domain.pilot.PilotClassRules
import java.math.BigDecimal
import java.sql.Date
import java.time.Clock
import java.time.LocalDate
import java.util.UUID
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * [PilotQualificationQuery] 구현 — 규칙 표 hrq.pilot_class_rule(기준일 유효 행) + 직원 재직 + 자격 기록(hrq.credential)으로 판정한다.
 * DB 오류는 그대로 예외로 올린다 → EQP 가 Fail-closed(422 EQP 조종자 확인 불가)로 처리.
 */
@Service
internal class PilotQualificationService(private val jdbc: JdbcTemplate, private val clock: Clock) : PilotQualificationQuery {

    @Transactional(readOnly = true)
    override fun check(pilotId: UUID?, mtowKg: BigDecimal?, on: LocalDate?): PilotCheck {
        val day = on ?: HrqErrors.today(clock)
        if (pilotId == null) {
            return PilotCheck(false, "NOT_EMPLOYEE", null, null, false, "조종자 id 없음")
        }
        val emp = jdbc.queryForList(
            "SELECT hired_on, resigned_on, resign_planned_on FROM hrq.employee WHERE id = ? AND deleted_at IS NULL", pilotId,
        ).firstOrNull() ?: return PilotCheck(false, "NOT_EMPLOYEE", null, null, false, "HRQ 직원 대장에 없는 조종자")
        val resigned = listOfNotNull(date(emp["resigned_on"]), date(emp["resign_planned_on"])).minOrNull()
        if (resigned != null && resigned < day) {
            return PilotCheck(false, "RESIGNED", null, null, false, "퇴사(예정)일 $resigned 이후 비행일 $day")
        }
        val d = PilotClassRules.decide(rules(day), mtowKg, day, credentials(pilotId))
        return PilotCheck(d.valid, d.reason, d.requiredType, d.credentialId, d.ruleVerified, d.detail)
    }

    private fun rules(day: LocalDate): List<PilotClassRules.Rule> = jdbc.query(
        """
        SELECT credential_type, class_rank, mtow_over_kg, mtow_max_kg, verified, legal_reference FROM hrq.pilot_class_rule
         WHERE effective_from <= ? AND (effective_to IS NULL OR effective_to > ?) ORDER BY class_rank
        """.trimIndent(),
        RowMapper { rs, _ ->
            PilotClassRules.Rule(
                rs.getString("credential_type"), rs.getInt("class_rank"), rs.getBigDecimal("mtow_over_kg"),
                rs.getBigDecimal("mtow_max_kg"), rs.getBoolean("verified"), rs.getString("legal_reference"),
            )
        },
        Date.valueOf(day), Date.valueOf(day),
    )

    private fun credentials(employeeId: UUID): List<PilotClassRules.Credential> = jdbc.query(
        """
        SELECT c.id, c.type_code, c.status, c.acquired_on, c.expires_on FROM hrq.credential c
         WHERE c.employee_id = ? AND c.type_code IN (SELECT credential_type FROM hrq.pilot_class_rule)
        """.trimIndent(),
        RowMapper { rs, _ ->
            PilotClassRules.Credential(
                rs.getObject("id", UUID::class.java), rs.getString("type_code"), rs.getString("status"),
                rs.getDate("acquired_on").toLocalDate(), rs.getDate("expires_on")?.toLocalDate(),
            )
        },
        employeeId,
    )

    private fun date(v: Any?): LocalDate? = (v as Date?)?.toLocalDate()
}
