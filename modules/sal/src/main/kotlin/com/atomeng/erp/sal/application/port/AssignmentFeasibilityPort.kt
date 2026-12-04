package com.atomeng.erp.sal.application.port

import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

/**
 * BR-SAL-011 계약 서명 때 HRQ 기술자 투입 가능성 사전 검사 포트(설계 B5.2 `checkAssignmentFeasibility(plannedEngineers, period)`).
 * 실제 어댑터는 hrq::api([com.atomeng.erp.hrq.api.AssignmentFeasibilityQuery])를 부른다(2026-12-03 사용자 승인: sal → hrq::api 의존).
 *
 * 2026-12-03 묶음 O: 제안 기술자([PlannedEngineer], sal.planned_engineer V0078)를 함께 넘겨 지명 기술자 검사(퇴사 · 동시 수행 한도 ·
 * 투입률 100/150 %)가 실제로 돌게 했다. 결과는 위반을 HARD([Result.conflicts]) · SOFT([Result.warnings])로 나눠 돌려준다.
 */
interface AssignmentFeasibilityPort {

    /**
     * 제안 기술자 1명. role = RESPONSIBLE · PARTICIPANT, grade = SAL 대가 등급(SPECIAL · ADVANCED · INTERMEDIATE · BEGINNER),
     * ratio = 투입률(0 초과 1.5 이하), from · to = 이 기술자 투입 기간(둘 다 null 이면 검사 기간).
     */
    @JvmRecord
    data class PlannedEngineer(val employeeId: UUID?, val role: String?, val grade: String?, val ratio: BigDecimal?,
                               val from: LocalDate?, val to: LocalDate?)

    /** 검사 요청. contractId 는 로그용(미리보기는 null), estimateId 의 인건비 행이 등급별 수요가 된다 */
    @JvmRecord
    data class Request(val contractId: UUID?, val estimateId: UUID?, val from: LocalDate?, val to: LocalDate?,
                       val plannedEngineers: List<PlannedEngineer>)

    /**
     * 위반 1건. code = HRQ 규칙 코드(R-RESIGNED · R-CONC-xx · R-LOAD-150 · R-LOAD-100 · R-CAPACITY · R-GRADE · R-INPUT),
     * severity = HARD · SOFT, grade = HRQ 등급(등급별 수요 위반이면 부족한 등급).
     */
    @JvmRecord
    data class Violation(val code: String, val severity: String, val employeeId: UUID?, val grade: String?, val reason: String)

    /** ok = HARD 0건. conflicts = HARD, warnings = SOFT */
    @JvmRecord
    data class Result(val ok: Boolean, val conflicts: List<Violation>, val warnings: List<Violation>) {

        /** 등급별 여력 부족(R-CAPACITY) 경고 */
        fun shortages(): List<Violation> = warnings.filter { it.code == CAPACITY }

        companion object {
            @JvmStatic
            fun okResult(): Result = Result(true, java.util.List.of(), java.util.List.of())
        }
    }

    fun check(request: Request): Result

    companion object {
        /** HRQ 등급별 여력 부족 코드(계약 서명 차단 대상, `atom.sal.feasibility.block-on-shortage`) */
        const val CAPACITY = "R-CAPACITY"
    }
}
