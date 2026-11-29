@file:JvmName("JavaStrings")

package com.atomeng.erp.fac.domain

/*
 * Java String 의미 그대로의 trim · isBlank (Kotlin 전환 2026-11-29).
 * Kotlin stdlib 의 trim()/isBlank() 는 Char.isWhitespace(= Character.isWhitespace || isSpaceChar) 기준이라
 * NBSP(U+00A0) 등에서 Java 와 결과가 다르다. 원본 동작을 유지하려고 Java 규칙을 그대로 옮긴다.
 */

/** java.lang.String.trim(): 앞뒤의 code ≤ U+0020 문자를 지운다 */
internal fun String.jTrim(): String {
    var st = 0
    var len = length
    while (st < len && this[st] <= ' ') st++
    while (st < len && this[len - 1] <= ' ') len--
    return if (st > 0 || len < length) substring(st, len) else this
}

/** java.lang.String.isBlank(): 비었거나 Character.isWhitespace 문자만 */
internal fun String.jIsBlank(): Boolean = codePoints().allMatch { Character.isWhitespace(it) }
