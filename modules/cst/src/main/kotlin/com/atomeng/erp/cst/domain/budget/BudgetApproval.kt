package com.atomeng.erp.cst.domain.budget

import java.math.BigDecimal

/**
 * 실행예산 결재 판정(순수 도메인, BR-CST-001 일부). 결재 가능한 상태는 상신된 SUBMITTED 판뿐(보안 검토 CST-01 — DRAFT 직접 결재 금지),
 * 라인이 하나 이상이고 BAC 가 0 보다 커야 한다. 승인되면 같은 프로젝트의 이전 APPROVED 판은 SUPERSEDED(Baseline 1개).
 */
class BudgetApproval private constructor() {

    enum class Rejection { NOT_APPROVABLE_STATUS, NO_LINES, ZERO_BAC }

    companion object {
        @JvmField
        val APPROVABLE: Set<String> = java.util.Set.of("SUBMITTED")

        /** @return 거부 사유, 결재 가능하면 null */
        @JvmStatic
        fun check(status: String?, lineCount: Int, bacKrw: BigDecimal?): Rejection? {
            if (status == null || !APPROVABLE.contains(status)) {
                return Rejection.NOT_APPROVABLE_STATUS
            }
            if (lineCount <= 0) {
                return Rejection.NO_LINES
            }
            if (bacKrw == null || bacKrw.signum() <= 0) {
                return Rejection.ZERO_BAC
            }
            return null
        }
    }
}
