package com.atomeng.common.events

/**
 * 이벤트 리스너 멱등 가드 (00-IMPL Step 7). 첫 번째 인자가 [EventEnvelope] 인 메서드에 붙인다.
 * 이미 처리한 (consumer, eventId) 이면 메서드를 실행하지 않는다.
 */
@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class IdempotentListener(
    /** 소비자 이름 — 예: cst.budget-drafter */
    val consumer: String,
)
