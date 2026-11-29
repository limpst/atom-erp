package com.atomeng.common.events

import org.aspectj.lang.ProceedingJoinPoint
import org.aspectj.lang.annotation.Around
import org.aspectj.lang.annotation.Aspect

/** [IdempotentListener] 처리: processed_event INSERT … ON CONFLICT DO NOTHING → 0행이면 스킵. */
@Aspect
open class IdempotentListenerAspect(private val processed: ProcessedEvents) {

    @Around("@annotation(il)")
    @Throws(Throwable::class)
    open fun around(pjp: ProceedingJoinPoint, il: IdempotentListener): Any? {
        val args = pjp.args
        val env = args.firstOrNull() as? EventEnvelope
            ?: throw IllegalStateException("@IdempotentListener 메서드의 첫 인자는 EventEnvelope 여야 합니다")
        if (!processed.markProcessed(il.consumer, env.eventId)) {
            return null // 이미 처리됨
        }
        return pjp.proceed()
    }
}
