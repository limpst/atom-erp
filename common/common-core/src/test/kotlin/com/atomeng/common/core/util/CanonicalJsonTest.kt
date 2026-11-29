package com.atomeng.common.core.util

import java.nio.charset.StandardCharsets
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

class CanonicalJsonTest {

    @Test
    @DisplayName("Step5 함정·팁: 키 순서·공백이 달라도 같은 정규형 → 같은 요청 해시")
    fun keyOrderIndependent() {
        val a = c("{\"name\":\"합성고객\",\"clientType\":\"PRIVATE\",\"tags\":[{\"b\":1,\"a\":2}]}")
        val b = c("{ \"tags\":[{\"a\":2,\"b\":1}], \"clientType\":\"PRIVATE\", \"name\":\"합성고객\" }")
        assertThat(a).isEqualTo(b)
        assertThat(Hashing.sha256Hex(a)).isEqualTo(Hashing.sha256Hex(b)).hasSize(64)
    }

    @Test
    @DisplayName("배열 순서·값이 다르면 다른 정규형")
    fun valuesMatter() {
        assertThat(c("{\"a\":[1,2]}")).isNotEqualTo(c("{\"a\":[2,1]}"))
    }

    @Test
    fun emptyAndNonJson() {
        assertThat(CanonicalJson.canonicalize(ByteArray(0))).isEmpty()
        assertThat(c("not json")).isEqualTo("not json")
    }

    private companion object {
        fun c(s: String): String = CanonicalJson.canonicalize(s.toByteArray(StandardCharsets.UTF_8))
    }
}
