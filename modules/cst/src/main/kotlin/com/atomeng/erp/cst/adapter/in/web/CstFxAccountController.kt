package com.atomeng.erp.cst.adapter.`in`.web

import com.atomeng.common.core.error.DomainException
import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.erp.cst.application.CstErrors
import com.atomeng.erp.cst.application.FxAccountMappingService
import com.atomeng.erp.cst.application.FxRevaluationVoucherService
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import org.springframework.format.annotation.DateTimeFormat
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

/**
 * /api/v1/cst 외화환산손익 → 더존 계정 매핑 · 환산손익 전표 (묶음 V 2026-12-04, V0081 · V0082).
 * - 매핑 조회(cst:fx-account:read) · 등록(cst:fx-account:write, 재무 · 경영지원) · 승인 · 반려(cst:fx-account:approve, EXEC, 4-eyes)
 *   계정 역할 `accountRole` = GAIN · LOSS · COUNTER_ASSET(상대 계정, 묶음 AA V0088). 옛 요청 칸 `gainLoss` 도 받는다(같은 값 집합).
 * - 평가 1건의 더존 전표 만들기(cst:fx-reval:run) · 전표 기록 조회(cst:fx-reval:read)
 * 기존 CstFxController 는 바꾸지 않고 따로 둔다.
 */
@RestController
@RequestMapping("/api/v1/cst")
internal class CstFxAccountController(
    private val mappings: FxAccountMappingService,
    private val vouchers: FxRevaluationVoucherService,
    private val clock: Clock,
) {

    @JvmRecord
    internal data class MappingRequest(
        @field:Pattern(regexp = "[A-Za-z0-9_-]{1,20}") val companyCode: String?,
        @field:NotNull val effectiveFrom: LocalDate?,
        /** 계정 역할(GAIN · LOSS · COUNTER_ASSET). 비우면 [gainLoss] 를 쓴다 */
        @field:Pattern(regexp = "GAIN|LOSS|COUNTER_ASSET") val accountRole: String?,
        /** 옛 칸(묶음 V) — [accountRole] 과 같은 뜻. 둘 다 주면 같아야 한다 */
        @field:Pattern(regexp = "GAIN|LOSS|COUNTER_ASSET") val gainLoss: String?,
        @field:NotBlank @field:Pattern(regexp = "[0-9A-Za-z-]{1,20}") val accountCode: String?,
        @field:NotBlank @field:Size(max = 100) val accountName: String?,
        @field:Size(max = 200) val source: String?,
        @field:Size(max = 2000) val note: String?,
    )

    @JvmRecord
    internal data class RejectRequest(@field:NotBlank @field:Size(max = 1000) val reason: String?)

    @GetMapping("/fx-account-mappings")
    @RequirePermission("cst:fx-account:read")
    fun list(@RequestParam(required = false) companyCode: String?,
             @RequestParam(required = false) status: String?): List<Map<String, Any?>> = mappings.list(companyCode, status)

    /** 기준일(없으면 오늘) 적용 매핑 — 이익 · 손실 · 상대 계정(counterAsset) 세 칸. 승인된 행만 */
    @GetMapping("/fx-account-mappings/effective")
    @RequirePermission("cst:fx-account:read")
    fun effective(@RequestParam(required = false) companyCode: String?,
                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) date: LocalDate?):
        Map<String, Any?> = mappings.effective(companyCode, date ?: LocalDate.now(clock.withZone(SEOUL)))

    @PostMapping("/fx-account-mappings")
    @RequirePermission("cst:fx-account:write")
    fun register(@Valid @RequestBody r: MappingRequest): ResponseEntity<Map<String, Any?>> {
        if (r.accountRole != null && r.gainLoss != null && r.accountRole != r.gainLoss) {
            throw DomainException(CstErrors.INVALID, "accountRole(${r.accountRole}) 와 gainLoss(${r.gainLoss}) 가 다릅니다 — accountRole 하나만 보내세요")
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(mappings.register(r.companyCode, r.effectiveFrom,
            r.accountRole ?: r.gainLoss, r.accountCode, r.accountName, r.source, r.note))
    }

    @PostMapping("/fx-account-mappings/{id}:approve")
    @RequirePermission("cst:fx-account:approve")
    fun approve(@PathVariable id: UUID): Map<String, Any?> = mappings.approve(id)

    @PostMapping("/fx-account-mappings/{id}:reject")
    @RequirePermission("cst:fx-account:approve")
    fun reject(@PathVariable id: UUID, @Valid @RequestBody r: RejectRequest): Map<String, Any?> = mappings.reject(id, r.reason)

    /** 평가 1건의 더존 전표 — 새로 만들면 201, 이미 SYNCED 면 200. 매핑이 없으면 422 CST-422-081 */
    @PostMapping("/fx-revaluations/{id}:voucher")
    @RequirePermission("cst:fx-reval:run")
    fun voucher(@PathVariable id: UUID): ResponseEntity<Map<String, Any?>> {
        val (created, v) = vouchers.generate(id)
        return ResponseEntity.status(if (created) HttpStatus.CREATED else HttpStatus.OK).body(v)
    }

    @GetMapping("/fx-revaluations/{id}/vouchers")
    @RequirePermission("cst:fx-reval:read")
    fun voucherRecords(@PathVariable id: UUID): List<Map<String, Any?>> = vouchers.list(id)

    companion object {
        private val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")
    }
}
