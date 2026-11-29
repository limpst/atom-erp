package com.atomeng.common.core

import java.security.SecureRandom
import java.time.Clock
import java.time.Instant
import java.util.UUID
import java.util.concurrent.locks.ReentrantLock

/**
 * RFC 9562 UUID version 7 생성기 (설계 7.2: "UUID v7 (애플리케이션 생성)").
 *
 * 구조: 48비트 Unix epoch 밀리초 | ver(4)=0111 | rand_a 12비트 | var(2)=10 | rand_b 62비트.
 * 같은 밀리초 안에서는 rand_a를 카운터로 사용해 프로세스 내 **단조 증가**를 보장한다
 * (RFC 9562 §6.2 Method 1). DB 쪽 동일 규칙 함수는 `core.uuid_generate_v7()`.
 */
object UuidV7 {

    private val RANDOM = SecureRandom()
    private val LOCK = ReentrantLock()
    private var lastMillis = -1L
    private var counter = 0 // 12비트 rand_a 영역

    @Volatile
    private var clock: Clock = Clock.systemUTC()

    /** 새 UUID v7. 스레드 안전, 프로세스 내 단조 증가. */
    @JvmStatic
    fun next(): UUID {
        var millis: Long
        val seq: Int
        LOCK.lock()
        try {
            millis = clock.millis()
            if (millis <= lastMillis) {
                // 같은 ms 또는 시계 역행: 직전 ms를 유지하고 카운터 증가
                millis = lastMillis
                counter++
                if (counter > 0xFFF) { // 카운터 소진 → 논리 시각을 1ms 전진
                    millis = ++lastMillis
                    counter = RANDOM.nextInt(0x400)
                }
            } else {
                lastMillis = millis
                counter = RANDOM.nextInt(0x400) // 상위 여유를 남긴 작은 랜덤 시작값
            }
            seq = counter
        } finally {
            LOCK.unlock()
        }
        val msb = ((millis and 0xFFFF_FFFF_FFFFL) shl 16) or 0x7000L or (seq.toLong() and 0xFFFL)
        val lsb = (RANDOM.nextLong() and 0x3FFF_FFFF_FFFF_FFFFL) or Long.MIN_VALUE // | 0x8000_0000_0000_0000L
        return UUID(msb, lsb)
    }

    @JvmStatic
    fun isV7(u: UUID?): Boolean = u != null && u.version() == 7 && u.variant() == 2

    /** UUID v7에 담긴 생성 시각(ms 정밀도). */
    @JvmStatic
    fun timestampOf(u: UUID?): Instant {
        if (u == null || !isV7(u)) {
            throw IllegalArgumentException("UUID v7 required: $u")
        }
        return Instant.ofEpochMilli(u.mostSignificantBits ushr 16)
    }

    /** 테스트용 시계 교체(모듈 전용). */
    internal fun useClock(c: Clock) {
        clock = c
    }
}
