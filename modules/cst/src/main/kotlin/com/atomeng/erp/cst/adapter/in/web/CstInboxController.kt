package com.atomeng.erp.cst.adapter.`in`.web

import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.erp.cst.application.AllocationInboxService
import com.atomeng.erp.cst.application.BudgetInboxService
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/** 웹 "내 할 일" 수신함(읽기 전용) — CST 몫: 결재 가능한 실행예산 판(작성 · 수정자 본인 제외). 기존 결재 권한 그대로. */
@RestController
@RequestMapping("/api/v1/cst/inbox")
internal class CstInboxController(
    private val inbox: BudgetInboxService,
    private val allocations: AllocationInboxService,
) {

    @GetMapping("/budget-approvals")
    @RequirePermission("cst:budget:approve")
    fun budgetApprovals(): List<Map<String, Any?>> = inbox.pendingApprovals()

    /** 확정 대기 배분 제안(제안자 본인 제외) — 경영지원 · 임원 */
    @GetMapping("/allocation-proposals")
    @RequirePermission("cst:allocation:confirm")
    fun allocationProposals(): List<Map<String, Any?>> = allocations.pendingProposals()
}
