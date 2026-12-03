package com.atomeng.erp.hrq.api

import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

/**
 * 투입 가능성 사전 검사 (BR-SAL-011 "계약 시 HRQ 중복 투입 검사 통과 필수", 설계 01 B5.2 `checkAssignmentFeasibility(plannedEngineers, period)`
 * · 03-IMPL Step 9 ConcurrencyRule · LoadRule — 2026-12-03 HRQ 실제 구현). 읽기 전용, 락 없음(최종 배정 확정은 HRQ 배정 서비스 몫).
 *
 * - 지명 기술자([Request.plannedEngineers])마다: 기간 중 퇴사(예정) → HARD, 책임기술자 동시 수행 한도(concurrency_rule, 규칙 행의 HARD/SOFT),
 *   일자별 투입률 합(LoadRule: 1.0 초과 SOFT, 1.5 초과 HARD). 기존 투입 = hrq.allocation(CONFIRMED · ACTIVE · PENDING_OVERRIDE) + core.project_member.
 * - 등급별 수요([Request.gradeDemands], 견적 인·일): 기간의 평일 수로 나눈 필요 인원(FTE)을 그 등급 이상 재직자의 남은 투입 여력과 비교 → 모자라면 SOFT(경고).
 * - 지명 기술자의 HRQ 등급([Request.from] 기준)이 제안 등급([PlannedEngineer.grade])보다 낮으면 R-GRADE(SOFT, 2026-12-03 SAL 제안 기술자).
 *
 * [Feasibility.ok] = HARD 위반 0건. SOFT 는 [Feasibility.warnings] 로만 알린다.
 */
interface AssignmentFeasibilityQuery {

    fun check(request: Request): Feasibility

    /**
     * 지명 후보 — 기준일에 재직(입사 ≤ 기준일, 퇴사 · 퇴사 예정일 ≥ 기준일)하고 등급이 있는 기술자, 사번 순(SAL 제안 기술자 고르기, 2026-12-03).
     * 기본 구현은 빈 목록(시험 대역용). 실제 구현은 HRQ 가 한다.
     */
    fun candidates(on: LocalDate): List<Candidate> = listOf()

    /**
     * 지명 기술자. role = RESPONSIBLE · PARTICIPANT, ratio = 투입률(0 초과 1.5 이하, null 이면 1.0).
     * grade = 제안 등급(HRQ 등급 JUNIOR · INTER · SENIOR · MASTER, null 이면 등급 대조 안 함),
     * from · to = 이 기술자의 투입 기간(둘 다 null 이면 [Request] 기간, 2026-12-03).
     */
    @JvmRecord
    data class PlannedEngineer(
        val employeeId: UUID?,
        val role: String?,
        val ratio: BigDecimal?,
        val grade: String? = null,
        val from: LocalDate? = null,
        val to: LocalDate? = null,
    )

    /** 지명 후보 1명. grade = 기준일 HRQ 등급, lastDay = 퇴사(예정)일 중 이른 날(없으면 null) */
    @JvmRecord
    data class Candidate(val employeeId: UUID, val empNo: String, val name: String, val field: String, val grade: String,
                         val lastDay: LocalDate?)

    /** 등급별 수요. grade = HRQ 등급(JUNIOR · INTER · SENIOR · MASTER), manDays = 인·일 */
    @JvmRecord
    data class GradeDemand(val grade: String?, val manDays: BigDecimal?)

    /** 기간 [from, to](양 끝 포함). excludeProjectId 의 기존 투입은 세지 않는다(변경계약 재검사용) */
    @JvmRecord
    data class Request(
        val from: LocalDate?,
        val to: LocalDate?,
        val plannedEngineers: List<PlannedEngineer>,
        val gradeDemands: List<GradeDemand>,
        val excludeProjectId: UUID?,
    )

    /**
     * 위반 1건.
     * @param code R-RESIGNED · R-CONC-xx(규칙 코드) · R-LOAD-150 · R-LOAD-100 · R-CAPACITY · R-GRADE · R-INPUT
     * @param severity HARD · SOFT
     */
    @JvmRecord
    data class Conflict(val code: String, val severity: String, val employeeId: UUID?, val grade: String?, val reason: String)

    @JvmRecord
    data class Feasibility(val ok: Boolean, val conflicts: List<Conflict>, val warnings: List<Conflict>)
}
