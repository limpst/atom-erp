@file:JvmName("MockitoKotlin")

package com.atomeng.common.testing

import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers

/*
 * Kotlin 시험에서 Mockito 매처를 쓰는 도우미(Kotlin 전환 규칙 7, 2026-12-03 통합 — 예전에는 cst · hrq 시험 파일 안에 따로 있었다).
 * Mockito 매처(any · eq · capture)는 null 을 돌려준다. Kotlin 은 non-null 인자 자리에 null 검사를 넣으므로 그대로 쓰면 NPE 가 난다.
 * 그래서 매처를 먼저 등록하고, 같은 형의 아무 값(자리값)을 돌려준다. 매처가 등록되면 Mockito 는 넘긴 값 대신 매처로 비교한다.
 * org.mockito.kotlin 의존은 늘리지 않는다(규칙 7).
 */

/** = `ArgumentMatchers.any()` — null 을 포함해 어떤 값이든 맞다. [dummy] 는 비교에 쓰이지 않는 자리값 */
fun <T> anyK(dummy: T): T {
    ArgumentMatchers.any<T>()
    return dummy
}

/**
 * = `ArgumentMatchers.any(type)` — [type] 인스턴스만 맞다(null 은 맞지 않는다). [placeholder] 는 비교에 쓰이지 않는 자리값.
 * 형 검사가 있어 [anyK] (dummy) 와 의미가 다르다.
 */
fun <T> anyK(type: Class<T>, placeholder: T): T {
    ArgumentMatchers.any(type)
    return placeholder
}

/** = `ArgumentMatchers.eq(value)` */
fun <T> eqK(value: T): T {
    ArgumentMatchers.eq(value)
    return value
}

/** = `captor.capture()` — [placeholder] 는 비교에 쓰이지 않는 자리값 */
fun <T> captureK(captor: ArgumentCaptor<T>, placeholder: T): T {
    captor.capture()
    return placeholder
}
