package com.atomeng.erp.sal.application

import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.sal.application.port.AssignmentFeasibilityPort.Result
import com.atomeng.erp.sal.application.port.AssignmentFeasibilityPort.Violation
import com.atomeng.erp.sal.domain.SalCodes

/**
 * BR-SAL-011 계약 서명 판정(묶음 O, 2026-12-03 사용자 결정 "등급 여력 부족이면 차단"). 순수 함수 — 시험은 `FeasibilityGateTest`.
 *
 * 1. HARD 위반이 있으면 409 SAL-409-003(기존 TC-SAL-030 코드 유지).
 * 2. HARD 가 없고 등급별 여력 부족(R-CAPACITY)이 있으며 blockOnShortage(`atom.sal.feasibility.block-on-shortage`, 기본 true)면
 *    409 SAL-409-020.
 * 3. 그 밖의 SOFT(R-LOAD-100 · R-GRADE · SOFT 동시 수행 규칙, blockOnShortage=false 면 R-CAPACITY 도)는 경고로 돌려준다.
 *
 * problem+json 속성: `violations`(차단 사유 전체), `warnings`(차단하지 않는 SOFT), `conflicts`(HARD — 예전 응답과 같은 키).
 */
object FeasibilityGate {

    /** 차단이면 DomainException, 통과면 경고 목록 */
    @JvmStatic
    fun enforce(f: Result, blockOnShortage: Boolean): List<Violation> {
        if (!f.ok) {
            throw DomainException(SalCodes.ASSIGNMENT_CONFLICT, "기술자 투입 불가(BR-SAL-011) — HARD 위반 %d건: %s"
                .format(f.conflicts.size, summary(f.conflicts)))
                .with("violations", f.conflicts).with("warnings", f.warnings).with("conflicts", f.conflicts)
        }
        val shortages = f.shortages()
        if (blockOnShortage && shortages.isNotEmpty()) {
            throw DomainException(SalCodes.CAPACITY_SHORTAGE, "계약 기간 등급별 투입 여력 부족(BR-SAL-011) — %d건: %s"
                .format(shortages.size, summary(shortages)))
                .with("violations", shortages).with("warnings", f.warnings.filter { it !in shortages })
                .with("conflicts", java.util.List.of<Violation>())
        }
        return f.warnings
    }

    private fun summary(vs: List<Violation>): String = vs.joinToString("; ") { v -> v.code + " " + v.reason }
}
