package com.atomeng.erp.cst.domain.shared

/**
 * Java `String.trim()` · `String.isBlank()` 와 문자 단위로 같은 판정(Kotlin 전환 2026-11-29).
 * Kotlin `trim()` · `isBlank()` 는 유니코드 공백(NBSP 등)까지 다루어 Java 와 결과가 다르다.
 */
internal fun String.jtrim(): String = trim { it <= ' ' }

internal fun String.jIsBlank(): Boolean = all { Character.isWhitespace(it) }
