@file:JvmName("JavaText")

package com.atomeng.common.core.text

import java.util.regex.Pattern

/*
 * Java `java.lang.String` 메서드와 문자 단위로 같은 결과를 내는 도우미(Kotlin 전환 규칙 11, 2026-12-03 통합).
 * 예전에는 모듈마다 같은 함수를 따로 두었다(aip · cst · dem · fac · fld · ptl · qar · rpt · sal). 이제 이 파일 하나만 쓴다.
 *
 * Kotlin 기본 함수와 다른 점:
 * - Kotlin `isBlank()` · `trim()` 은 `Char.isWhitespace`(= Character.isWhitespace || Character.isSpaceChar)를 쓴다.
 *   그래서 NBSP(U+00A0) · U+2007 · U+202F 도 공백으로 본다. Java `isBlank()` · `strip()` 은 이 셋을 공백으로 보지 않는다.
 * - Java `trim()` 은 코드값 U+0020 이하 문자만 자른다(유니코드 공백은 남긴다). `strip()` 과 다르다.
 * - Kotlin `split(Regex)` 는 끝의 빈 조각을 남긴다. Java `split(regex)` 는 버린다.
 *
 * 문자(char) 단위 판정과 Java 의 code point 단위 판정은 결과가 같다 — Character.isWhitespace 가 true 인 문자는 모두 BMP 안에 있고,
 * surrogate 는 어느 쪽에서도 공백이 아니다.
 */

/** = Java `String.isBlank()` — 비었거나 모든 문자가 `Character.isWhitespace` */
fun String.isBlankJava(): Boolean = all { Character.isWhitespace(it) }

/** = Java `String.trim()` — 앞뒤의 코드값 U+0020 이하 문자 제거 */
fun String.trimJava(): String = trim { it <= ' ' }

/** = Java `String.strip()` — 앞뒤의 `Character.isWhitespace` 문자 제거 */
fun String.stripJava(): String = trim { Character.isWhitespace(it) }

/** = Java `String.stripLeading()` — 앞의 `Character.isWhitespace` 문자 제거 */
fun String.stripLeadingJava(): String = trimStart { Character.isWhitespace(it) }

/** = Java `String.split(regex)` — 끝의 빈 조각은 버린다(limit 0) */
fun String.splitJava(regex: String): Array<String> = Pattern.compile(regex).split(this)
