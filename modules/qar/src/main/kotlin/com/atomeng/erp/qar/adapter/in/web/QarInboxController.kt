package com.atomeng.erp.qar.adapter.`in`.web

import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.erp.qar.application.ReviewInboxService
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/** 웹 "내 할 일" 수신함(읽기 전용) — QAR 몫: 나에게 배정된 열린 검토 단계 · 결정할 AI 지적. 범위는 서비스가 행마다 검사한다. */
@RestController
@RequestMapping("/api/v1/qar/inbox")
internal class QarInboxController(private val inbox: ReviewInboxService) {

    @GetMapping("/assignments")
    @RequirePermission(value = "qar:review:read", scopeCheckedInService = true)
    fun assignments(): List<Map<String, Any?>> = inbox.myAssignments()

    /** 내가 결정할 AI 지적(라운드별 미결정 수) — QA(2026-12-04 묶음 W, Flutter "내 할 일" 출처) */
    @GetMapping("/ai-decisions")
    @RequirePermission(value = "qar:suggestion:decide", scopeCheckedInService = true)
    fun aiDecisions(): List<Map<String, Any?>> = inbox.myAiDecisions()
}
