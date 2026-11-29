package com.atomeng.erp.dem.domain

/*
 * Java String 의미를 그대로 쓰기 위한 도우미(Kotlin 전환). Kotlin 기본 isBlank() · trim() 은 판정 문자가 다르다
 * (Kotlin 은 Char.isWhitespace — NBSP 등 포함, Java trim() 은 코드 ≤ U+0020 만 자른다).
 */

/** = Java `String.isBlank()` (모든 문자가 Character.isWhitespace) */
internal fun String.isBlankJava(): Boolean = all { Character.isWhitespace(it) }

/** = Java `String.trim()` (앞뒤의 코드 ≤ U+0020 문자 제거) */
internal fun String.trimJava(): String = trim { it <= ' ' }
