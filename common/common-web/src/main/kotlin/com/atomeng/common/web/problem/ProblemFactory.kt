package com.atomeng.common.web.problem

import com.atomeng.common.core.error.ErrorCode
import java.net.URI
import java.util.Locale
import org.slf4j.MDC
import org.springframework.context.MessageSource
import org.springframework.http.HttpStatusCode
import org.springframework.http.ProblemDetail

/**
 * RFC 7807 문제 응답 생성기 (설계 9.2). 모든 오류 응답은 code(CORE-xxx-nnn)·traceId 를 가진다.
 */
open class ProblemFactory(private val messages: MessageSource) {

    open fun create(code: String, detail: String?, instance: String?, locale: Locale?): ProblemDetail =
        create(code, detail, instance, locale, java.util.List.of())

    open fun create(
        code: String,
        detail: String?,
        instance: String?,
        locale: Locale?,
        errors: List<Map<String, Any?>>?,
    ): ProblemDetail {
        val status = ErrorCode.httpStatusOf(code)
        val pd = ProblemDetail.forStatus(HttpStatusCode.valueOf(status))
        decorate(pd, code, detail, instance, locale)
        if (errors != null && errors.isNotEmpty()) {
            pd.setProperty("errors", errors)
        }
        return pd
    }

    /** 이미 만들어진(프레임워크) ProblemDetail 에 공통 필드를 채운다. */
    open fun decorate(pd: ProblemDetail, code: String, detail: String?, instance: String?, locale: Locale?): ProblemDetail {
        val loc = locale ?: Locale.KOREAN
        pd.type = URI.create(TYPE_BASE + code.lowercase(Locale.ROOT))
        pd.title = messages.getMessage("$code.title", null, pd.title ?: code, loc)
        val resolvedDetail = detail ?: messages.getMessage(code, null, null, loc)
        if (resolvedDetail != null) {
            pd.detail = resolvedDetail
        }
        if (instance != null) {
            pd.instance = URI.create(instance)
        }
        pd.setProperty("code", code)
        pd.setProperty("traceId", MDC.get("traceId"))
        return pd
    }

    companion object {
        const val TYPE_BASE = "https://erp.atom-eng.co.kr/problems/"
    }
}
