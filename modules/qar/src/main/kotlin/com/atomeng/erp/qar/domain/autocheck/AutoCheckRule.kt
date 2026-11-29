package com.atomeng.erp.qar.domain.autocheck

/**
 * AUTO-CHECK 규칙 SPI (설계 B1 · 07-IMPL Step 4). 새 규칙 = 클래스 추가 + 규칙 세트(qar.autocheck_rule_def) 등록.
 * [ReviewContext] 는 라운드 대상 리비전의 읽기 전용 컨텍스트라 규칙 실행은 부작용이 없고 병렬 실행할 수 있다.
 */
interface AutoCheckRule {

    /** "AC-NUM-001" */
    fun id(): String

    /** @param params 규칙 세트 버전에 고정된 파라미터(허용오차 · 사전 등) */
    fun evaluate(ctx: ReviewContext, params: RuleParams): List<Finding>
}
