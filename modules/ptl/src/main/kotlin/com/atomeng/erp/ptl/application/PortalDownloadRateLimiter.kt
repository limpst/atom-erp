package com.atomeng.erp.ptl.application

import com.atomeng.common.core.error.DomainException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.ArrayDeque
import java.util.Deque
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component

/**
 * 보안 검토 PTL-03 — 고객사(cid)별 워터마크 다운로드 속도 제한(1분 슬라이딩 창).
 * 다운로드마다 동기 워터마크(CPU · 임시파일)를 만들므로 반복 호출 DoS 를 막는다. 한도 초과 → 429 `PTL-429-001`
 * (+ `retryAfterSeconds`). 한도는 `atom.ptl.download.max-per-minute`(기본 10, 0 이하면 끔).
 * 노드 메모리 안의 계수기다 — 서버가 여러 대면 노드마다 따로 센다(운영 다중 노드는 게이트웨이/Redis 제한을 함께 둔다).
 */
@Component
class PortalDownloadRateLimiter(
    @Value("\${atom.ptl.download.max-per-minute:10}") private val maxPerMinute: Int,
    private val clock: Clock,
) {

    private val windows: MutableMap<UUID, Deque<Instant>> = ConcurrentHashMap()

    fun maxPerMinute(): Int = maxPerMinute

    /** 한 번 쓴다(허용되면 기록). 초과면 DomainException(PTL-429-001) */
    fun acquire(customerId: UUID) {
        if (maxPerMinute <= 0) {
            return
        }
        val now = clock.instant()
        val q = windows.computeIfAbsent(customerId) { ArrayDeque() }
        synchronized(q) {
            while (!q.isEmpty() && !q.peekFirst().isAfter(now.minus(WINDOW))) {
                q.pollFirst()
            }
            if (q.size >= maxPerMinute) {
                val retry = Math.max(1L, Duration.between(now, q.peekFirst().plus(WINDOW)).toSeconds())
                throw DomainException(PtlErrors.DOWNLOAD_RATE_LIMITED,
                    "보고서 다운로드는 고객사당 1분에 %d건까지입니다 — %d초 뒤 다시 시도하세요".format(maxPerMinute, retry))
                    .with("retryAfterSeconds", retry).with("limitPerMinute", maxPerMinute)
            }
            q.addLast(now)
        }
    }

    companion object {
        @JvmField
        internal val WINDOW: Duration = Duration.ofMinutes(1)
    }
}
