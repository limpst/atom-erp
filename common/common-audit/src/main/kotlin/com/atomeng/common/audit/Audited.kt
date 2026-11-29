package com.atomeng.common.audit

/**
 * 메서드 정상 반환 후 감사 로그 기록 (00-IMPL Step 6). 예:
 * `@Audited(module = "CORE", action = AuditLog.Action.VIEW_PII, targetType = "Employee", targetIdExpr = "#id")`
 *
 * afterJson 은 반환값(ResponseEntity 면 body)을 @Pii 마스킹 직렬화한 값. 권한 거부·예외 시에는 기록하지 않는다.
 */
@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
@MustBeDocumented
annotation class Audited(
    val module: String,
    val action: AuditLog.Action,
    val targetType: String,
    /** SpEL — 메서드 파라미터(#이름)와 #result(본문) 사용 가능. UUID 또는 UUID 문자열로 평가돼야 한다. */
    val targetIdExpr: String = "#result.id",
    /** false 면 afterJson 을 남기지 않는다(대용량 응답 등) */
    val recordResult: Boolean = true,
)
