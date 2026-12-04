package com.atomeng.common.core

import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.stream.IntStream
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

class UuidV7Test {

    @AfterEach
    fun resetClock() {
        UuidV7.useClock(Clock.systemUTC())
    }

    @Test
    @DisplayName("Step3: RFC 9562 version 7 / variant 10")
    fun versionAndVariant() {
        val u = UuidV7.next()
        assertThat(u.version()).isEqualTo(7)
        assertThat(u.variant()).isEqualTo(2)
        assertThat(UuidV7.isV7(u)).isTrue()
        assertThat(UuidV7.isV7(UUID.randomUUID())).isFalse()
    }

    @Test
    @DisplayName("Step3: 타임스탬프 추출 = 생성 시각(ms)")
    fun timestampRoundTrip() {
        val fixed = Instant.parse("2999-01-01T00:00:00.123Z") // 직전 테스트의 논리 시각보다 미래
        UuidV7.useClock(Clock.fixed(fixed, ZoneOffset.UTC))
        assertThat(UuidV7.timestampOf(UuidV7.next())).isEqualTo(fixed)
        assertThatThrownBy { UuidV7.timestampOf(UUID.randomUUID()) }.isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    @DisplayName("Step3: 같은 ms·시계 역행에서도 단조 증가(정렬 = 생성 순서)")
    fun monotonicWithinSameMillisAndClockRollback() {
        UuidV7.useClock(Clock.fixed(Instant.parse("2026-10-19T00:00:01Z"), ZoneOffset.UTC))
        val ids = ArrayList<UUID>()
        for (i in 0 until 10_000) { // 같은 ms 에서 카운터(12비트) 소진 → 논리 시각 전진
            ids.add(UuidV7.next())
        }
        UuidV7.useClock(Clock.fixed(Instant.parse("2026-10-19T00:00:00Z"), ZoneOffset.UTC)) // 역행
        ids.add(UuidV7.next())
        for (i in 1 until ids.size) {
            assertThat(compareUnsigned(ids[i - 1], ids[i])).`as`("index %d", i).isNegative()
        }
    }

    @Test
    @DisplayName("Step3: 다중 스레드 10만 건 중복 없음")
    fun uniqueAcrossThreads() {
        val q = ConcurrentLinkedQueue<UUID>()
        IntStream.range(0, 8).parallel().forEach {
            for (i in 0 until 12_500) {
                q.add(UuidV7.next())
            }
        }
        assertThat(HashSet(q)).hasSize(100_000)
    }

    private companion object {
        fun compareUnsigned(a: UUID, b: UUID): Int {
            val c = java.lang.Long.compareUnsigned(a.mostSignificantBits, b.mostSignificantBits)
            return if (c != 0) c else java.lang.Long.compareUnsigned(a.leastSignificantBits, b.leastSignificantBits)
        }
    }
}
