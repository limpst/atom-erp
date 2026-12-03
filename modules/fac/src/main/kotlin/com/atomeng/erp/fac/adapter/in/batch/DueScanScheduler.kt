package com.atomeng.erp.fac.adapter.`in`.batch

import com.atomeng.erp.fac.application.CycleRecomputeService
import com.atomeng.erp.fac.application.DueScanService
import org.slf4j.LoggerFactory
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component

/**
 * 매일 02:00 KST 도래 스캔. 다중 Pod 중복은 due_notification 멱등키로 방어(ShedLock 은 후속).
 * 스캔 전에 폐기된 주기 규칙(V0075)을 가리키는 도래를 새 규칙으로 다시 계산한다(한 번에 500 시설물).
 */
@Component
@ConditionalOnProperty(prefix = "atom.fac.due-scan", name = ["enabled"], havingValue = "true", matchIfMissing = true)
internal class DueScanScheduler(private val service: DueScanService, private val cycle: CycleRecomputeService) {

    @Scheduled(cron = "\${atom.fac.due-scan.cron:0 0 2 * * *}", zone = "Asia/Seoul")
    fun run() {
        val re = cycle.recomputeRetiredRules(500)
        if (re > 0) {
            log.info("fac due recompute on retired rules: buildings={}", re)
        }
        val r = service.scan()
        log.info("fac due scan: approaching={} overdue={}", r.approaching, r.overdue)
    }

    private companion object {
        val log = LoggerFactory.getLogger(DueScanScheduler::class.java)
    }
}
