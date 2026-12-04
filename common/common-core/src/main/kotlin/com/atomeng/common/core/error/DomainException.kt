package com.atomeng.common.core.error

import java.util.Collections
import java.util.LinkedHashMap
import java.util.Locale

/** 업무 규칙 위반. code 의 HTTP 부분이 응답 상태가 된다(FLD-422-003 → 422). */
open class DomainException(
    code: String?,
    message: String?,
    fieldErrors: List<Map<String, Any?>>,
    vararg args: Any?,
) : RuntimeException(message) {

    init {
        ErrorCode.parse(code) // 형식 검증
    }

    private val code: String = code!!

    @Transient
    private val args: Array<out Any?> = args

    @Transient
    private val fieldErrors: List<Map<String, Any?>> = java.util.List.copyOf(fieldErrors)

    @Transient
    private val properties: MutableMap<String, Any?> = LinkedHashMap()

    constructor(code: String?, message: String?, vararg args: Any?) : this(code, message, java.util.List.of(), *args)

    fun code(): String = code

    fun args(): Array<Any?> = arrayOf(*args)

    fun httpStatus(): Int = ErrorCode.httpStatusOf(code)

    fun fieldErrors(): List<Map<String, Any?>> = fieldErrors

    /** problem+json 추가 속성 (예: 중복 후보 candidates) */
    fun with(name: String, value: Any?): DomainException {
        properties[name] = value
        return this
    }

    fun properties(): Map<String, Any?> = Collections.unmodifiableMap(properties)

    /** problem type URI 접미사. 예: CORE-422-009 → core-422-009 */
    fun slug(): String = code.lowercase(Locale.ROOT)

    private companion object {
        private const val serialVersionUID = 1L
    }
}
