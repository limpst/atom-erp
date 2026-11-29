package com.atomeng.erp.qar.domain

// Kotlin 전환(2026-11-29): Java String 의 공백 판정과 문자 단위로 같게 하려는 도우미.
// Kotlin trim() · isBlank() 는 Char.isWhitespace(NBSP 등 포함)를 써서 Java strip() · isBlank() · trim() 과 결과가 다를 수 있다.

/** Java `String.strip()` 과 같음(Character.isWhitespace 기준) */
internal fun String.jstrip(): String = trim { Character.isWhitespace(it) }

/** Java `String.isBlank()` 과 같음(Character.isWhitespace 기준) */
internal fun String.jblank(): Boolean = all { Character.isWhitespace(it) }

/** Java `String.trim()` 과 같음(U+0020 이하 제거) */
internal fun String.jtrim(): String = trim { it <= ' ' }
