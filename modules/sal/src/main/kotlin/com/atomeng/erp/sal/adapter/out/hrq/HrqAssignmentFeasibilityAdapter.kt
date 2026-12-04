package com.atomeng.erp.sal.adapter.out.hrq

import com.atomeng.erp.hrq.api.AssignmentFeasibilityQuery
import com.atomeng.erp.sal.application.port.AssignmentFeasibilityPort
import com.atomeng.erp.sal.application.port.AssignmentFeasibilityPort.Request
import com.atomeng.erp.sal.application.port.AssignmentFeasibilityPort.Result
import com.atomeng.erp.sal.application.port.AssignmentFeasibilityPort.Violation
import org.slf4j.LoggerFactory
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Component

/**
 * BR-SAL-011 투입 가능성 실제 어댑터 (01 prompt bible P4-9 "hrq::api 어댑터", 2026-12-03). 판정은 HRQ([AssignmentFeasibilityQuery]).
 *
 * 입력:
 * - 기간: 계약 기간(미리보기는 요청 기간).
 * - 지명 기술자: SAL 제안 기술자(sal.planned_engineer, V0078 — 묶음 O)의 직원 · 역할 · 제안 등급 · 투입률 · 기간 → HRQ 가 퇴사 · 동시 수행 한도 ·
 *   투입률 100/150 % · 등급(R-GRADE) 을 검사한다.
 * - 등급별 수요: 견적 산출내역 인건비 행(sal.estimate_line LABOR 의 등급 · 인·일)을 HRQ 등급으로 바꾼 합 → HRQ R-CAPACITY(SOFT).
 *   계약 서명 차단 여부는 SAL 이 정한다(ContractService · `atom.sal.feasibility.block-on-shortage`).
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

    override fun check(request: Request): Result {
        val demands = if (request.estimateId == null) listOf() else jdbc.query(
            """
            SELECT grade, sum(man_days) AS md FROM sal.estimate_line
             WHERE estimate_id = ? AND line_type = 'LABOR' AND grade IS NOT NULL AND man_days IS NOT NULL
             GROUP BY grade ORDER BY grade
            """.trimIndent(),
            RowMapper { rs, _ -> AssignmentFeasibilityQuery.GradeDemand(GRADE[rs.getString("grade")], rs.getBigDecimal("md")) },
            request.estimateId,
        ).filter { it.grade != null }
        val planned = request.plannedEngineers.map { p ->
            // 대응 없는 SAL 등급은 원문 그대로 넘겨 HRQ 가 R-INPUT 으로 돌려주게 한다(조용히 빼지 않음)
            AssignmentFeasibilityQuery.PlannedEngineer(p.employeeId, p.role, p.ratio, if (p.grade == null) null else GRADE[p.grade] ?: p.grade,
                p.from, p.to)
        }
        val f = hrq.check(AssignmentFeasibilityQuery.Request(request.from, request.to, planned, demands, null))
        for (w in f.warnings) {
            log.warn("BR-SAL-011 HRQ 투입 경고 contract={} {} {} {}: {}", request.contractId, w.code, w.employeeId, w.grade, w.reason)
        }
        return Result(f.ok, f.conflicts.map(::violation), f.warnings.map(::violation))
    }

    private fun violation(c: AssignmentFeasibilityQuery.Conflict): Violation =
        Violation(c.code, c.severity, c.employeeId, c.grade, c.reason)

    companion object {
        private val log = LoggerFactory.getLogger(HrqAssignmentFeasibilityAdapter::class.java)

        /** SAL 대가 등급 → HRQ 기술자 등급 */
        @JvmField
        val GRADE: Map<String?, String> = mapOf("SPECIAL" to "MASTER", "ADVANCED" to "SENIOR", "INTERMEDIATE" to "INTER", "BEGINNER" to "JUNIOR")
    }
}
