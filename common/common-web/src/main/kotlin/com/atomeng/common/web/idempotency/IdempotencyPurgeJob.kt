package com.atomeng.common.web.idempotency

import java.time.Clock
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled

/** 24시간 경과 멱등 키 삭제 배치 (설계 9.4 "24시간 후 배치 삭제"). */
open class IdempotencyPurgeJob(
    private val store: IdempotencyStore,
    private val props: IdempotencyProperties,
    private val clock: Clock,
) {

    @Scheduled(cron = "\${atom.idempotency.purge-cron:0 15 * * * *}", zone = "Asia/Seoul")
    open fun purge(): Int {
        val n = store.purgeOlderThan(clock.instant().minus(props.retention))
        if (n > 0) {
            log.info("idempotency keys purged: {}", n)
        }
        return n
    }

    private companion object {
        val log = LoggerFactory.getLogger(IdempotencyPurgeJob::class.java)
    }
}
