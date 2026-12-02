package com.atomeng.erp.hrq.adapter.`in`.web

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.audit.Audited
import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.erp.hrq.application.StandardWorkplaceService
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

/**
 * 장애인 표준사업장 인증 유지 지표 (/api/v1/hrq/standard-workplace, 2026-12-03 — BR-HRQ-010).
 * 집계 지표 · 규칙: hrq:standard-workplace:read(EXEC · ADMIN · AUDITOR). 개인 식별 정보 없음.
 * 개인별 명단: hrq:disability:read(ADMIN · AUDITOR) — 이름 가림, 조회마다 감사 로그 VIEW_PII(동기 · 실패하면 응답도 실패).
 */
@RestController
@RequestMapping("/api/v1/hrq/standard-workplace")
internal class StandardWorkplaceController(private val svc: StandardWorkplaceService) {

    @GetMapping("/metrics")
    @RequirePermission("hrq:standard-workplace:read")
    fun metrics(@RequestParam(required = false) from: String?, @RequestParam(required = false) to: String?): Map<String, Any?> =
        svc.metrics(from, to)

    @GetMapping("/rules")
    @RequirePermission("hrq:standard-workplace:read")
    fun rules(): List<Map<String, Any?>> = svc.rules()

    @GetMapping("/roster")
    @RequirePermission("hrq:disability:read")
    @Audited(module = "HRQ", action = AuditLog.Action.VIEW_PII, targetType = "StandardWorkplaceRoster", targetIdExpr = "")
    fun roster(@RequestParam(required = false) ym: String?): StandardWorkplaceService.Roster = svc.roster(ym)
}
