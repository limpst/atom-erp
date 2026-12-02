package com.atomeng.erp.sal.adapter.`in`.batch

import com.atomeng.erp.sal.application.DueAutoLeadService
import org.slf4j.LoggerFactory
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component

/**
 * 점검 도래 자동 등록 정기 실행 — 매일 02:30 KST(FAC 도래 스캔 02:00 다음). 업무 on/off 는 DB 설정(sal.due_auto_lead_setting)이고,
 * 이 빈 자체는 `atom.sal.due-auto-lead.scheduler-enabled=false` 로 끌 수 있다. 다중 Pod 중복은 advisory lock + 멱등 키로 막는다.
 */
@Component
@ConditionalOnProperty(prefix = "atom.sal.due-auto-lead", name = ["scheduler-enabled"], havingValue = "true",
    matchIfMissing = true)
internal class DueAutoLeadScheduler(private val service: DueAutoLeadService) {

    @Scheduled(cron = "\${atom.sal.due-auto-lead.cron:0 30 2 * * *}", zone = "Asia/Seoul")
    fun run() {
        val r = service.run("SCHEDULE", false)
        log.info("sal 점검 도래 자동 등록 enabled={} {}~{} 후보 {} 등록 {} 보강 {} 진행중 {} 수주 {} 중복 {}", r["enabled"],
            r["windowFrom"], r["windowTo"], r["candidates"], r["created"], r["enriched"], r["skippedOpen"],
            r["skippedContracted"], r["skippedDuplicate"])
    }

    private companion object {
        val log = LoggerFactory.getLogger(DueAutoLeadScheduler::class.java)
    }
}
