package com.atomeng.erp.fld

import java.util.regex.Pattern

/*
 * Java 판 String 메서드와 같은 의미를 지키는 보조 함수(Kotlin 전환 2026-11-29).
 * Kotlin 기본 isBlank()/trim() 은 NBSP 같은 유니코드 공백도 공백으로 보고, split 은 끝의 빈 조각을 남긴다.
 */

/** Java `String.isBlank()` 와 같음 — `Character.isWhitespace` 인 문자만 공백 */
internal fun String.isBlankJava(): Boolean = all { Character.isWhitespace(it) }

/** Java `String.trim()` 과 같음 — 앞뒤의 코드값 U+0020 이하 문자만 제거 */
internal fun String.trimJava(): String = trim { it <= ' ' }

/** Java `String.split(regex)` 와 같음 — 끝의 빈 조각은 버린다 */
internal fun String.splitJava(regex: String): Array<String> = Pattern.compile(regex).split(this)
