package com.atomeng.common.core.text

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/** 공통 도우미가 java.lang.String 의 같은 이름 메서드와 결과가 같은지 — Java 메서드는 리플렉션으로 직접 부른다 */
class JavaTextTest {

    private val samples = listOf(
        "", " ", "a", " a ", "\t a\n", " a ", " x ", "　가　", "\u0085b\u0085",
        "\u001Fc\u0001", "\u000B\u000C d \u001C", "😀 e 😀", "   ", "  ", "x y",
    )

    private fun java(name: String, s: String): Any? = String::class.java.getMethod(name).invoke(s)

    @Test
    @DisplayName("isBlankJava · trimJava · stripJava · stripLeadingJava = java.lang.String 의 isBlank · trim · strip · stripLeading")
    fun sameAsJavaLangString() {
        for (s in samples) {
            assertThat(s.isBlankJava()).describedAs("isBlank [%s]", s).isEqualTo(java("isBlank", s))
            assertThat(s.trimJava()).describedAs("trim [%s]", s).isEqualTo(java("trim", s))
            assertThat(s.stripJava()).describedAs("strip [%s]", s).isEqualTo(java("strip", s))
            assertThat(s.stripLeadingJava()).describedAs("stripLeading [%s]", s).isEqualTo(java("stripLeading", s))
        }
    }

    @Test
    @DisplayName("Kotlin 기본 함수와 다른 자리 — NBSP 는 Java 기준 공백이 아니다")
    fun differsFromKotlinDefaults() {
        assertThat(" ".isBlankJava()).isFalse()
        assertThat(" ".isBlank()).isTrue()
        assertThat(" a".trimJava()).isEqualTo(" a")
        assertThat("　a".trimJava()).isEqualTo("　a")
        assertThat("　a".stripJava()).isEqualTo("a")
    }

    @Test
    @DisplayName("splitJava = java.lang.String.split(regex) — 끝의 빈 조각은 버린다")
    fun splitDropsTrailingEmpty() {
        val m = String::class.java.getMethod("split", String::class.java)
        for ((s, re) in listOf("a,b,," to ",", ",a,,b" to ",", "" to ",", "a b  c " to "\\s+", ",,," to ",")) {
            @Suppress("UNCHECKED_CAST") // 리플렉션 결과 = String[]
            val expected = m.invoke(s, re) as Array<String>
            assertThat(s.splitJava(re)).describedAs("split [%s] by [%s]", s, re).containsExactly(*expected)
        }
        assertThat("a,b,,".splitJava(",")).containsExactly("a", "b")
    }
}
