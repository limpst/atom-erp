package com.atomeng.erp.support

import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

/** 테스트용 조작 가능한 시계 — 백오프·24시간 보관 검증에 사용. */
open class MutableClock : Clock() {

    @Volatile
    private var offsetBase: Instant? = null

    @Volatile
    private var offset: Duration = Duration.ZERO

    override fun getZone(): ZoneId = ZoneOffset.UTC

    override fun withZone(zone: ZoneId): Clock = Clock.fixed(instant(), zone)

    override fun instant(): Instant {
        val base = offsetBase ?: Instant.now()
        return base.plus(offset)
    }

    open fun advance(d: Duration) {
        offset = offset.plus(d)
    }

    open fun reset() {
        offsetBase = null
        offset = Duration.ZERO
    }
}
