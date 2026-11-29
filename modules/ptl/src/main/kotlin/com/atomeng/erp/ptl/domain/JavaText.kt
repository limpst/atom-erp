package com.atomeng.erp.ptl.domain

// Kotlin 전환(2026-11-29): Java String.strip() · isBlank() 와 같은 의미의 도우미.
// Kotlin trim() · isBlank() 는 Character.isSpaceChar(NBSP U+00A0 · U+2007 · U+202F)도 공백으로 보므로 결과가 다를 수 있다.

/** java.lang.String.strip() — 앞뒤 Character.isWhitespace 문자 제거 */
internal fun String.jstrip(): String = trim { Character.isWhitespace(it) }

/** java.lang.String.isBlank() — 모든 문자가 Character.isWhitespace(빈 문자열 포함) */
internal fun String.jblank(): Boolean = all { Character.isWhitespace(it) }
