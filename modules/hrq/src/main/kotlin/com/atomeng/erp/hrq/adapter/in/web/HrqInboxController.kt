package com.atomeng.erp.hrq.adapter.`in`.web

import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.erp.hrq.application.TimesheetInboxService
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/**
 * 웹 "내 할 일" 수신함(읽기 전용) — HRQ 몫. 쓰기 · 마이그레이션 · 권한 시드 변경 없음(기존 승인 권한 그대로).
 * 범위: 서비스가 "내가 RESP 인 프로젝트 · 본인 제외" 로 거른다(scopeCheckedInService).
 */
@RestController
@RequestMapping("/api/v1/hrq/inbox")
internal class HrqInboxController(private val inbox: TimesheetInboxService) {

    @GetMapping("/timesheet-approvals")
    @RequirePermission(value = "hrq:timesheet:approve", scopeCheckedInService = true)
    fun timesheetApprovals(): List<Map<String, Any?>> = inbox.pendingApprovals()
}
