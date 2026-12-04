package com.atomeng.erp.hrq.adapter.`in`.web

import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.erp.hrq.application.DisabilityExpiryService
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

/**
 * 장애 인정 만료 임박 집계 (/api/v1/hrq/disability-profiles/expiring-summary, 묶음 AA 2026-12-04 · V0087).
 *
 * 권한 hrq:disability:expiry-summary(ADMIN, ALL). 응답은 건수 · 기준일 · 창 끝뿐 — 개인 식별 · 장애 정도 없음.
 * 감사: 집계라 VIEW_PII 를 남기지 않는다(개인별 명단 `GET /disability-profiles` 는 그대로 VIEW_PII).
 * Flutter "내 할 일" 배지가 이 API 를 부른다 — 배지를 그릴 때마다 개인정보 조회 감사가 쌓이던 문제를 없앤다.
 */
@RestController
@RequestMapping("/api/v1/hrq/disability-profiles")
internal class DisabilityExpiryController(private val svc: DisabilityExpiryService) {

    @GetMapping("/expiring-summary")
    @RequirePermission("hrq:disability:expiry-summary")
    fun expiringSummary(@RequestParam(required = false) days: Int?): DisabilityExpiryService.ExpiringSummary = svc.summary(days)
}
