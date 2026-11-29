package com.atomeng.erp.fcd.domain.casework

import java.util.Optional

/**
 * 케이스(소명) 상태 머신 (설계 A6.2, Python `casework.CASE_MACHINE` 이식).
 * 원칙(F12): 시스템은 판정하지 않는다 · 판정 전 "부정" 표현 금지 · 재채점으로 자동 종결 금지.
 */
object CaseMachine {

    @JvmField
    val LABELS: Set<String> = java.util.Set.of("LEGIT", "FALSE_POSITIVE", "MINOR_VIOLATION", "MISUSE")

    /** 상태 → (이벤트 → 다음 상태) */
    @JvmField
    val TRANSITIONS: Map<String, Map<String, String>> = java.util.Map.of(
        "OPEN", java.util.Map.of("request", "EXPLANATION_REQUESTED"),
        "EXPLANATION_REQUESTED", java.util.Map.of("submit", "SUBMITTED", "overdue", "OVERDUE"),
        "OVERDUE", java.util.Map.of("submit", "SUBMITTED"),
        "SUBMITTED", java.util.Map.of("request_supplement", "SUPPLEMENT_REQUESTED", "resolve_legit", "RESOLVED_LEGIT",
            "resolve_misuse", "RESOLVED_MISUSE", "escalate", "ESCALATED"),
        "SUPPLEMENT_REQUESTED", java.util.Map.of("submit", "SUBMITTED"),
        "ESCALATED", java.util.Map.of("resolve_legit", "RESOLVED_LEGIT", "resolve_misuse", "RESOLVED_MISUSE"),
        "RESOLVED_MISUSE", java.util.Map.of("start_recovery", "RECOVERY"),
        "RECOVERY", java.util.Map.of("close", "CLOSED"),
        "RESOLVED_LEGIT", java.util.Map.of("close", "CLOSED"),
    )

    /** 소명 대기(정산 상신 차단 — BR-FCD-011) */
    @JvmField
    val AWAITING_EXPLANATION: Set<String> = java.util.Set.of("EXPLANATION_REQUESTED", "OVERDUE", "SUPPLEMENT_REQUESTED")

    /** 미판정(전표 생성 차단 — BR-FCD-016) */
    @JvmField
    val UNRESOLVED: Set<String> = java.util.Set.of("OPEN", "EXPLANATION_REQUESTED", "OVERDUE", "SUBMITTED",
        "SUPPLEMENT_REQUESTED", "ESCALATED")

    @JvmStatic
    fun next(status: String, event: String): Optional<String> =
        Optional.ofNullable(TRANSITIONS.getOrDefault(status, java.util.Map.of())[event])

    /** 판정 라벨 → 전이 이벤트 */
    @JvmStatic
    fun resolveEvent(label: String): String =
        if (label == "MISUSE" || label == "MINOR_VIOLATION") "resolve_misuse" else "resolve_legit"
}
