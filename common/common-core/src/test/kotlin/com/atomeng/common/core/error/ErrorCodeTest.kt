package com.atomeng.common.core.error

import java.lang.reflect.Modifier
import java.util.Arrays
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class ErrorCodeTest {

    @ParameterizedTest(name = "{0} → HTTP {1}")
    @CsvSource("CORE-428-001,428", "CORE-409-010,409", "CORE-422-009,422", "FLD-422-003,422", "SAL-409-001,409")
    @DisplayName("설계 9.3: {MOD}-{HTTP}-{nnn} 에서 HTTP 상태 추출")
    fun parsesHttpStatus(code: String, status: Int) {
        assertThat(ErrorCode.httpStatusOf(code)).isEqualTo(status)
        assertThat(ErrorCode.parse(code).toString()).isEqualTo(code)
    }

    @Test
    @DisplayName("잘못된 코드 형식은 거부")
    fun rejectsMalformed() {
        assertThatThrownBy { ErrorCode.parse("CORE-4280-01") }.isInstanceOf(IllegalArgumentException::class.java)
        assertThatThrownBy { DomainException("oops", "x") }.isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    @DisplayName("설계 9.4: 멱등 오류 코드 3종이 카탈로그에 존재하고 모두 형식이 유효")
    fun catalogIsValid() {
        assertThat(CoreErrors.IDEMPOTENCY_KEY_REQUIRED).isEqualTo("CORE-428-001")
        assertThat(CoreErrors.IDEMPOTENCY_IN_PROGRESS).isEqualTo("CORE-409-010")
        assertThat(CoreErrors.IDEMPOTENCY_KEY_REUSED).isEqualTo("CORE-422-009")
        Arrays.stream(CoreErrors::class.java.declaredFields)
            .filter { f -> Modifier.isStatic(f.modifiers) && f.type == String::class.java }
            .forEach { f ->
                try {
                    assertThat(ErrorCode.parse(f.get(null) as String).module).isEqualTo("CORE")
                } catch (e: IllegalAccessException) {
                    throw AssertionError(e)
                }
            }
    }

    @Test
    fun domainExceptionCarriesStatusAndSlug() {
        val ex = DomainException(CoreErrors.VERSION_MISMATCH, "conflict")
        assertThat(ex.httpStatus()).isEqualTo(412)
        assertThat(ex.slug()).isEqualTo("core-412-001")
    }
}
