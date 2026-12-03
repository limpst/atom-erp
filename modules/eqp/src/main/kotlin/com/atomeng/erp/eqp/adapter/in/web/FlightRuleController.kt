package com.atomeng.erp.eqp.adapter.`in`.web

import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.erp.eqp.application.EquipmentService
import com.atomeng.erp.eqp.application.FlightPlanService
import com.atomeng.erp.eqp.application.FlightRuleService
import java.time.Clock
import java.time.LocalDate
import org.springframework.format.annotation.DateTimeFormat
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

/**
 * /api/v1/eqp/flight-rules — 드론 비행 법령 기준값(V0076): 고도 · 관제권 · 비행금지구역 · 야간 · 육안 범위 등.
 * 비행계획 조회 권한(eqp:flight-plan:read, ALL)으로 읽는다. on 을 주면 그 날짜에 유효한 행, 없으면 오늘(Asia/Seoul).
 */
@RestController
@RequestMapping("/api/v1/eqp/flight-rules")
internal class FlightRuleController(private val rules: FlightRuleService, private val clock: Clock) {

    @GetMapping
    @RequirePermission(FlightPlanService.READ)
    fun list(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) on: LocalDate?):
        List<FlightRuleService.Rule> = rules.effective(on ?: LocalDate.now(clock.withZone(EquipmentService.SEOUL)))
}
