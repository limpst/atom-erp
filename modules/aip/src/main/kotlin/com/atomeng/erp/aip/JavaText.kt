package com.atomeng.erp.aip

/*
 * Java 판 String 메서드와 같은 의미를 지키는 보조 함수(Kotlin 전환 2026-11-29).
 * Kotlin 기본 isBlank()/trim() 은 NBSP 같은 유니코드 공백도 공백으로 보지만, Java 판은 아래처럼 판정했다.
 */

/** Java `String.isBlank()` 와 같음 — `Character.isWhitespace` 인 문자만 공백 */
internal fun String.isBlankJava(): Boolean = all { Character.isWhitespace(it) }

/** Java `String.trim()` 과 같음 — 앞뒤의 코드값 U+0020 이하 문자만 제거 */
internal fun String.trimJava(): String = trim { it <= ' ' }
