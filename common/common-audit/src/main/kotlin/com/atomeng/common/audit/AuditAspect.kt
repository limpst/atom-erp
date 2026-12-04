package com.atomeng.common.audit

import java.util.UUID
import org.aspectj.lang.JoinPoint
import org.aspectj.lang.annotation.AfterReturning
import org.aspectj.lang.annotation.Aspect
import org.aspectj.lang.reflect.MethodSignature
import org.slf4j.LoggerFactory
import org.springframework.core.annotation.Order
import org.springframework.expression.spel.standard.SpelExpressionParser
import org.springframework.expression.spel.support.StandardEvaluationContext
import org.springframework.http.ResponseEntity

/**
 * [Audited] 처리. 권한 검사(@Order 10)보다 바깥에서 정상 반환 시에만 기록한다.
 * VIEW_PII 처럼 법적 의미가 있는 조회는 **동기 기록 · 실패 시 응답 실패**(fail-closed) — 조회됐는데 기록 없음 방지.
 * 애플리케이션 로그에는 대상 유형·ID 만 남기고 데이터 본문은 남기지 않는다(TC-CORE-010 "로그에 원문 없음").
 */
@Aspect
@Order(20)
class AuditAspect(private val auditLog: AuditLog) {

    @AfterReturning(pointcut = "@annotation(audited)", returning = "result")
    fun after(jp: JoinPoint, audited: Audited, result: Any?) {
        val body = if (result is ResponseEntity<*>) result.body else result
        val targetId = evalTargetId(jp, audited.targetIdExpr, body)
        val id = auditLog.append(audited.module, audited.action, audited.targetType, targetId, null,
            if (audited.recordResult) body else null)
        log.info("audit {} {} {} target={} auditId={}", audited.module, audited.action, audited.targetType, targetId, id)
    }

    private companion object {
        val log = LoggerFactory.getLogger(AuditAspect::class.java)
        val SPEL = SpelExpressionParser()

        fun evalTargetId(jp: JoinPoint, expr: String?, body: Any?): UUID? {
            if (expr.isNullOrBlank()) return null
            val ctx = StandardEvaluationContext()
            val sig = jp.signature as MethodSignature
            val names = sig.parameterNames
            val args = jp.args
            for (i in names.indices) ctx.setVariable(names[i], args[i])
            ctx.setVariable("result", body)
            val v = SPEL.parseExpression(expr).getValue(ctx) ?: return null
            return v as? UUID ?: UUID.fromString(v.toString())
        }
    }
}
