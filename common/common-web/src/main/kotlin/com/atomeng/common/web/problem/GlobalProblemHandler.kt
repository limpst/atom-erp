package com.atomeng.common.web.problem

import com.atomeng.common.core.error.CoreErrors
import com.atomeng.common.core.error.DomainException
import jakarta.servlet.http.HttpServletRequest
import java.util.LinkedHashMap
import java.util.Locale
import org.slf4j.LoggerFactory
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatusCode
import org.springframework.http.MediaType
import org.springframework.http.ProblemDetail
import org.springframework.http.ResponseEntity
import org.springframework.orm.ObjectOptimisticLockingFailureException
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.context.request.ServletWebRequest
import org.springframework.web.context.request.WebRequest
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler

/**
 * 전역 예외 → RFC 7807 application/problem+json (설계 9.1·9.2, 00-IMPL Step 5).
 * 응답 100%가 code 필드를 가진다(프레임워크 오류는 CORE-{status}-000).
 */
@RestControllerAdvice
class GlobalProblemHandler(private val problems: ProblemFactory) : ResponseEntityExceptionHandler() {

    @ExceptionHandler(DomainException::class)
    fun domain(ex: DomainException, req: HttpServletRequest, locale: Locale?): ResponseEntity<ProblemDetail> {
        val pd = problems.create(ex.code(), ex.message, req.requestURI, locale, ex.fieldErrors())
        ex.properties().forEach { (name, value) -> pd.setProperty(name, value) }
        return respond(pd)
    }

    @ExceptionHandler(ObjectOptimisticLockingFailureException::class)
    fun optimistic(req: HttpServletRequest, locale: Locale?): ResponseEntity<ProblemDetail> {
        val pd = problems.create(
            CoreErrors.VERSION_MISMATCH,
            "다른 사용자가 먼저 수정했습니다. 새로고침 후 다시 시도하세요.", req.requestURI, locale,
        )
        return respond(pd)
    }

    @ExceptionHandler(DataIntegrityViolationException::class)
    fun integrity(ex: DataIntegrityViolationException, req: HttpServletRequest, locale: Locale?): ResponseEntity<ProblemDetail> {
        log.info("data integrity violation: {}", ex.mostSpecificCause.message)
        val pd = problems.create(CoreErrors.DATA_CONFLICT, "데이터 제약 조건 위반(중복 또는 참조 무결성)", req.requestURI, locale)
        return respond(pd)
    }

    @ExceptionHandler(Exception::class)
    fun unexpected(ex: Exception, req: HttpServletRequest, locale: Locale?): ResponseEntity<ProblemDetail> {
        log.error("unhandled exception", ex)
        val pd = problems.create(CoreErrors.INTERNAL_ERROR, "서버 내부 오류", req.requestURI, locale)
        return respond(pd)
    }

    override fun handleMethodArgumentNotValid(
        ex: MethodArgumentNotValidException,
        headers: HttpHeaders,
        status: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any>? {
        val errors: List<Map<String, Any?>> = ex.fieldErrors.map { fe ->
            val m: MutableMap<String, Any?> = LinkedHashMap()
            m["field"] = fe.field
            m["reason"] = fe.code
            m["message"] = fe.defaultMessage
            m
        }
        val pd = problems.create(CoreErrors.VALIDATION_FAILED, "입력값 검증 실패", path(request), request.locale, errors)
        return ResponseEntity.status(pd.status).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(pd)
    }

    /** 스프링 MVC 표준 예외(400/404/405/415 …)에도 code·traceId 를 채운다. */
    override fun handleExceptionInternal(
        ex: Exception,
        body: Any?,
        headers: HttpHeaders,
        statusCode: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any>? {
        val res: ResponseEntity<Any>? = super.handleExceptionInternal(ex, body, headers, statusCode, request)
        val pd = res?.body
        if (res != null && pd is ProblemDetail && pd.properties == null) {
            val code = "CORE-%d-000".format(statusCode.value())
            problems.decorate(pd, code, pd.detail, path(request), request.locale)
            val h = HttpHeaders()
            h.putAll(res.headers)
            h.contentType = MediaType.APPLICATION_PROBLEM_JSON
            return ResponseEntity(pd, h, res.statusCode)
        }
        return res
    }

    private companion object {
        val log = LoggerFactory.getLogger(GlobalProblemHandler::class.java)

        fun respond(pd: ProblemDetail): ResponseEntity<ProblemDetail> =
            ResponseEntity.status(pd.status).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(pd)

        fun path(request: WebRequest): String? =
            if (request is ServletWebRequest) request.request.requestURI else null
    }
}
