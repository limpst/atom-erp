package com.atomeng.erp.sal.adapter.`in`.web

import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.common.web.http.IfMatch
import com.atomeng.erp.sal.application.DueAutoLeadService
import jakarta.validation.Valid
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.Size
import java.util.UUID
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

/**
 * 점검 주기 기반 자동 영업 (Notion 설계 차별화 C, V0062) — /api/v1/sal/due-auto-lead.
 * 권한(V0062, 모두 ALL): sal:due-lead:read(설정 · 실행 기록 · 미리보기) · sal:due-lead:run(지금 실행) ·
 * sal:due-lead:configure(on/off · 미리보기 기간 · 대상 점검 종류, If-Match). 근거 조회는 sal:opportunity:read.
 */
@RestController
@RequestMapping("/api/v1/sal")
internal class DueAutoLeadController(private val service: DueAutoLeadService) {

    @JvmRecord
    data class SettingsRequest(
        val enabled: Boolean?,
        @field:Min(1) @field:Max(24) val lookaheadMonths: Int?,
        @field:Size(min = 1, max = 4) val inspectionTypes: List<String>?,
    )

    @GetMapping("/due-auto-lead/settings")
    @RequirePermission("sal:due-lead:read")
    fun settings(): ResponseEntity<Map<String, Any?>> = withEtag(DueAutoLeadService.view(service.settings()))

    @PutMapping("/due-auto-lead/settings")
    @RequirePermission("sal:due-lead:configure")
    fun updateSettings(@RequestHeader(value = "If-Match", required = false) ifMatch: String?,
                       @Valid @RequestBody r: SettingsRequest): ResponseEntity<Map<String, Any?>> =
        withEtag(DueAutoLeadService.view(service.updateSettings(IfMatch.require(ifMatch), r.enabled, r.lookaheadMonths,
            r.inspectionTypes)))

    /** 미리보기 — 지금 실행하면 무엇이 등록 · 제외되는지(아무것도 쓰지 않음) */
    @PostMapping("/due-auto-lead:preview")
    @RequirePermission("sal:due-lead:read")
    fun preview(): Map<String, Any?> = service.run("MANUAL", true)

    /** 지금 실행(수동) — 꺼져 있으면 409 SAL-409-013 */
    @PostMapping("/due-auto-lead:run")
    @RequirePermission("sal:due-lead:run")
    fun runNow(): Map<String, Any?> = service.run("MANUAL", false)

    @GetMapping("/due-auto-lead/runs")
    @RequirePermission("sal:due-lead:read")
    fun runs(@RequestParam(defaultValue = "20") limit: Int): List<Map<String, Any?>> = service.runs(limit)

    /** 영업기회의 자동 등록 근거(마지막 점검일 · 등급 · 주기 · 도래일 · 자사 실적). 자동 등록이 아니면 404 */
    @GetMapping("/opportunities/{id}/due-evidence")
    @RequirePermission("sal:opportunity:read")
    fun evidence(@PathVariable id: UUID): Map<String, Any?> = service.evidenceOf(id)

    private companion object {
        fun withEtag(v: Map<String, Any?>): ResponseEntity<Map<String, Any?>> =
            ResponseEntity.ok().eTag(IfMatch.etagOf((v["version"] as Number).toLong())).body(v)
    }
}
