package com.atomeng.erp.sal.adapter.out.hrq

import com.atomeng.erp.hrq.api.AssignmentFeasibilityQuery
import com.atomeng.erp.sal.application.port.AssignmentFeasibilityPort
import com.atomeng.erp.sal.application.port.AssignmentFeasibilityPort.Conflict
import com.atomeng.erp.sal.application.port.AssignmentFeasibilityPort.Result
import java.time.LocalDate
import java.util.UUID
import org.slf4j.LoggerFactory
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Component

/**
 * BR-SAL-011 투입 가능성 실제 어댑터 (01 prompt bible P4-9 "hrq::api 어댑터", 2026-12-03). 판정은 HRQ([AssignmentFeasibilityQuery]).
 *
 * 입력: 계약 기간 + 견적 산출내역 인건비 행(sal.estimate_line LABOR 의 등급 · 인·일)을 HRQ 등급으로 바꾼 등급별 수요.
 * 설계 B5.2 의 `plannedEngineers`(제안서 기재 기술자)는 SAL 에 저장 표가 아직 없어 빈 목록으로 보낸다 → 지명 기술자 검사(동시 수행 · 투입률 ·
 * 퇴사)는 SAL 이 기술자를 기록하면 바로 동작한다. 등급별 여력 부족은 HRQ 가 경고(SOFT)로만 돌려준다(계약 단계는 사전 경고 — 01-IMPL).
 * 등급 대응(SPECIAL→MASTER 등)은 CST BudgetDraftService.GRADE 와 같다(⚠️ 코드표 확정 전 가정).
 *
 * 기본으로 켜진다(`atom.hrq.ports=hrq`, 생략 시). `atom.hrq.ports=stub` 이면 [StubAssignmentFeasibilityAdapter](운영 금지).
 */
@Component
@ConditionalOnProperty(prefix = "atom.hrq", name = ["ports"], havingValue = "hrq", matchIfMissing = true)
class HrqAssignmentFeasibilityAdapter(
    private val hrq: AssignmentFeasibilityQuery,
    private val jdbc: JdbcTemplate,
) : AssignmentFeasibilityPort {

    override fun check(contractId: UUID?, estimateId: UUID?, from: LocalDate?, to: LocalDate?): Result {
        val demands = if (estimateId == null) listOf() else jdbc.query(
            """
            SELECT grade, sum(man_days) AS md FROM sal.estimate_line
             WHERE estimate_id = ? AND line_type = 'LABOR' AND grade IS NOT NULL AND man_days IS NOT NULL
             GROUP BY grade ORDER BY grade
            """.trimIndent(),
            RowMapper { rs, _ -> AssignmentFeasibilityQuery.GradeDemand(GRADE[rs.getString("grade")], rs.getBigDecimal("md")) },
            estimateId,
        ).filter { it.grade != null }
        val f = hrq.check(AssignmentFeasibilityQuery.Request(from, to, listOf(), demands, null))
        for (w in f.warnings) {
            log.warn("BR-SAL-011 HRQ 투입 경고 contract={} {} {}: {}", contractId, w.code, w.grade, w.reason)
        }
        return Result(f.ok, f.conflicts.map { c -> Conflict(c.employeeId, c.code + ": " + c.reason) })
    }

    private companion object {
        val log = LoggerFactory.getLogger(HrqAssignmentFeasibilityAdapter::class.java)

        /** SAL 대가 등급 → HRQ 기술자 등급 */
        val GRADE: Map<String?, String> = mapOf("SPECIAL" to "MASTER", "ADVANCED" to "SENIOR", "INTERMEDIATE" to "INTER", "BEGINNER" to "JUNIOR")
    }
}
