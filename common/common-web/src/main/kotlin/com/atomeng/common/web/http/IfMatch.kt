package com.atomeng.common.web.http

import com.atomeng.common.core.error.CoreErrors
import com.atomeng.common.core.error.DomainException
import java.util.regex.Pattern

/**
 * 낙관적 동시성 (설계 9.1): 응답 ETag "v{version}", 수정 요청 If-Match 필수 → 불일치 시 412.
 */
object IfMatch {

    private val ETAG: Pattern = Pattern.compile("^(W/)?\"v(\\d+)\"$")

    @JvmStatic
    fun etagOf(version: Long): String = "\"v$version\""

    /** If-Match 헤더 → 기대 version. 없으면 428 CORE-428-002, 형식 오류면 400 CORE-400-001. */
    @JvmStatic
    fun require(header: String?): Long {
        if (header == null || header.isBlank()) {
            throw DomainException(CoreErrors.IF_MATCH_REQUIRED, "If-Match 헤더가 필요합니다(예: \"v3\")")
        }
        val m = ETAG.matcher(header.trim())
        if (!m.matches()) {
            throw DomainException(CoreErrors.MALFORMED_REQUEST, "If-Match 형식 오류: $header")
        }
        return m.group(2).toLong()
    }

    /** 기대 version 과 현재 version 비교 → 412 CORE-412-001 */
    @JvmStatic
    fun check(expected: Long, actual: Long) {
        if (expected != actual) {
            throw DomainException(
                CoreErrors.VERSION_MISMATCH,
                "다른 사용자가 먼저 수정했습니다(요청 v%d, 현재 v%d)".format(expected, actual),
            )
        }
    }
}
