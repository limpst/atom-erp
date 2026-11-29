package com.atomeng.common.core.error

import java.util.regex.Pattern

/** 오류 코드 체계 {MOD}-{HTTP}-{nnn} (설계 9.3). 예: CORE-422-009. */
@JvmRecord
data class ErrorCode(val module: String, val httpStatus: Int, val seq: Int) {

    override fun toString(): String = "%s-%d-%03d".format(module, httpStatus, seq)

    companion object {
        private val FORMAT: Pattern = Pattern.compile("^([A-Z]{2,4})-([1-5]\\d\\d)-(\\d{3})$")

        @JvmStatic
        fun parse(code: String?): ErrorCode {
            val m = FORMAT.matcher(code ?: "")
            if (!m.matches()) {
                throw IllegalArgumentException("잘못된 오류 코드 형식: $code (기대: MOD-HTTP-nnn)")
            }
            return ErrorCode(m.group(1), m.group(2).toInt(), m.group(3).toInt())
        }

        @JvmStatic
        fun httpStatusOf(code: String?): Int = parse(code).httpStatus
    }
}
