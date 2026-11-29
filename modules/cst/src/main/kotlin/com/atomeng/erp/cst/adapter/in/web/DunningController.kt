package com.atomeng.erp.cst.adapter.`in`.web

import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.erp.cst.application.DunningService
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import java.time.LocalDate
import java.util.UUID
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

/** /api/v1/cst/dunning — 독촉 초안 생성(기준일) · 목록 · L2 결재 · 발송 기록 · 보류. 자동 발송은 없다(설계 §9-1). */
@RestController
@RequestMapping("/api/v1/cst")
internal class DunningController(private val dunning: DunningService) {

    @JvmRecord
    internal data class RunRequest(@field:NotNull val asOf: LocalDate?)

    @JvmRecord
    internal data class ReasonRequest(@field:NotBlank @field:Size(max = 300) val reason: String?)

    @JvmRecord
    internal data class SentRequest(@field:NotBlank @field:Size(max = 20) val channel: String?)

    @PostMapping("/dunning:run")
    @RequirePermission("cst:dunning:write")
    fun run(@Valid @RequestBody r: RunRequest): DunningService.RunResult = dunning.run(r.asOf!!)

    @GetMapping("/dunning/notices")
    @RequirePermission("cst:dunning:read")
    fun notices(@RequestParam(required = false) status: String?): List<Map<String, Any?>> = dunning.notices(status)

    @PostMapping("/dunning/notices/{id}:approve")
    @RequirePermission("cst:dunning:approve")
    fun approve(@PathVariable id: UUID): Map<String, String> {
        dunning.approve(id)
        return java.util.Map.of("status", "APPROVED")
    }

    @PostMapping("/dunning/notices/{id}:sent")
    @RequirePermission("cst:dunning:write")
    fun sent(@PathVariable id: UUID, @Valid @RequestBody r: SentRequest): Map<String, String> {
        dunning.markSent(id, r.channel)
        return java.util.Map.of("status", "SENT")
    }

    @PostMapping("/dunning/invoices/{invoiceId}:hold")
    @RequirePermission("cst:dunning:write")
    fun hold(@PathVariable invoiceId: UUID, @Valid @RequestBody r: ReasonRequest): Map<String, String> {
        dunning.hold(invoiceId, r.reason)
        return java.util.Map.of("status", "ON_HOLD")
    }

    @PostMapping("/dunning/invoices/{invoiceId}:release")
    @RequirePermission("cst:dunning:write")
    fun release(@PathVariable invoiceId: UUID, @Valid @RequestBody r: ReasonRequest): Map<String, String> {
        dunning.release(invoiceId, r.reason)
        return java.util.Map.of("status", "RELEASED")
    }
}
