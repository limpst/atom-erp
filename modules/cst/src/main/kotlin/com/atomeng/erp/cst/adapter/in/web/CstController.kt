package com.atomeng.erp.cst.adapter.`in`.web

import com.atomeng.common.identity.AtomAuthentication
import com.atomeng.common.identity.Role
import com.atomeng.common.identity.authz.PermissionRegistry
import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.common.web.http.IfMatch
import com.atomeng.erp.cst.adapter.out.persistence.CstJdbc
import com.atomeng.erp.cst.adapter.out.persistence.CstJdbc.LedgerRow
import com.atomeng.erp.cst.application.BudgetService
import com.atomeng.erp.cst.application.CstErrors
import com.atomeng.erp.cst.application.EvmService
import com.atomeng.erp.cst.application.PeriodService
import com.atomeng.erp.cst.application.RateService
import jakarta.validation.Valid
import jakarta.validation.constraints.DecimalMax
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID
import org.springframework.format.annotation.DateTimeFormat
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

/**
 * /api/v1/cst (설계 08 B4 일부) — 요율, 원장 조회(실단가 열 마스킹), EVM, 진척 수동 보정, 회계기간 마감·재오픈·대사 조회.
 * 실행예산 편성·결재(Step 2·5)·경비·청구 API 는 후속 단계.
 */
@RestController
@RequestMapping("/api/v1/cst")
internal class CstController(
    private val rates: RateService,
    private val evm: EvmService,
    private val periods: PeriodService,
    private val jdbc: CstJdbc,
    private val registry: PermissionRegistry,
    private val clock: Clock,
    private val budgets: BudgetService,
) {

    @JvmRecord
    internal data class RateRequest(
        @field:NotBlank val rateKind: String?,
        @field:NotBlank @field:Size(max = 50) val keyCode: String?,
        @field:NotNull @field:DecimalMin("0") val value: BigDecimal?,
        @field:NotNull val validFrom: LocalDate?,
        val validTo: LocalDate?,
        @field:NotBlank @field:Size(max = 500) val sourceRef: String?,
    )

    @JvmRecord
    internal data class RateEditRequest(
        @field:DecimalMin("0") val value: BigDecimal?,
        val validFrom: LocalDate?,
        val validTo: LocalDate?,
        @field:Size(max = 500) val sourceRef: String?,
    )

    @JvmRecord
    internal data class RateRejectRequest(@field:NotBlank @field:Size(max = 500) val reason: String?)

    @JvmRecord
    internal data class RateRetireRequest(@field:NotNull val validTo: LocalDate?)

    @JvmRecord
    internal data class ProgressRequest(
        @field:NotNull val wbsId: UUID?,
        @field:NotNull @field:DecimalMin("0") @field:DecimalMax("100") val pctComplete: BigDecimal?,
        val asOf: LocalDate?,
        @field:NotBlank val reason: String?,
    )

    @JvmRecord
    internal data class ReopenRequest(@field:NotBlank val reason: String?)

    /** 실단가(개인 급여 역산 가능) 열람 권한 — ADMIN·EXEC (설계 A2 🔒, TC-CST-11) */
    private fun realCostVisible(): Boolean =
        AtomAuthentication.currentPrincipal().map { p -> registry.scopeFor(p.roles, COST_REAL).isPresent }.orElse(false)

    // ------------------------------------------------------------------ 요율

    @GetMapping("/rates")
    @RequirePermission("cst:rate:read")
    fun rates(@RequestParam(required = false) kind: String?): List<CstJdbc.RateRow> = jdbc.rates(kind)

    /** ADMIN 초안 등록(DRAFT) — EXEC 승인 전에는 원장 · 예산에 쓰이지 않는다(V0038) */
    @PostMapping("/rates")
    @ResponseStatus(HttpStatus.CREATED)
    @RequirePermission("cst:rate:write")
    fun registerRate(@Valid @RequestBody r: RateRequest): ResponseEntity<CstJdbc.RateRow> =
        withEtag(rates.register(RateService.Register(r.rateKind, r.keyCode, r.value, r.validFrom,
            r.validTo, r.sourceRef)), HttpStatus.CREATED)

    @GetMapping("/rates/{id}")
    @RequirePermission("cst:rate:read")
    fun rate(@PathVariable id: UUID): ResponseEntity<CstJdbc.RateRow> = withEtag(rates.get(id), HttpStatus.OK)

    /** 초안 수정(ADMIN, If-Match) */
    @PatchMapping("/rates/{id}")
    @RequirePermission("cst:rate:write")
    fun editRate(@PathVariable id: UUID, @Valid @RequestBody r: RateEditRequest,
                 @RequestHeader(value = "If-Match", required = false) ifMatch: String?): ResponseEntity<CstJdbc.RateRow> =
        withEtag(rates.edit(id, IfMatch.require(ifMatch), RateService.Edit(r.value, r.validFrom,
            r.validTo, r.sourceRef)), HttpStatus.OK)

    /** EXEC 승인(If-Match, 등록 · 수정자 ≠ 승인자) */
    @PostMapping("/rates/{id}:approve")
    @RequirePermission("cst:rate:approve")
    fun approveRate(@PathVariable id: UUID,
                    @RequestHeader(value = "If-Match", required = false) ifMatch: String?): ResponseEntity<CstJdbc.RateRow> =
        withEtag(rates.approve(id, IfMatch.require(ifMatch)), HttpStatus.OK)

    /** EXEC 반려(If-Match, 사유) */
    @PostMapping("/rates/{id}:reject")
    @RequirePermission("cst:rate:approve")
    fun rejectRate(@PathVariable id: UUID, @Valid @RequestBody r: RateRejectRequest,
                   @RequestHeader(value = "If-Match", required = false) ifMatch: String?): ResponseEntity<CstJdbc.RateRow> =
        withEtag(rates.reject(id, IfMatch.require(ifMatch), r.reason), HttpStatus.OK)

    /** ADMIN 적용 종료(If-Match) — 오늘 이후 종료일만 */
    @PostMapping("/rates/{id}:retire")
    @RequirePermission("cst:rate:write")
    fun retireRate(@PathVariable id: UUID, @Valid @RequestBody r: RateRetireRequest,
                   @RequestHeader(value = "If-Match", required = false) ifMatch: String?): ResponseEntity<CstJdbc.RateRow> =
        withEtag(rates.retire(id, IfMatch.require(ifMatch), r.validTo), HttpStatus.OK)

    // ------------------------------------------------------------------ 원장

    @GetMapping("/projects/{projectId}/ledger")
    @RequirePermission(value = "cst:ledger:read", projectIdParam = "projectId")
    fun ledger(@PathVariable projectId: UUID,
               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) from: LocalDate?,
               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) to: LocalDate?):
        List<Map<String, Any?>> {
        val real = realCostVisible()
        return jdbc.projectLedger(projectId, from, to).stream().map { r -> view(r, real) }.toList()
    }

    @GetMapping("/projects/{projectId}/ledger/summary")
    @RequirePermission(value = "cst:ledger:read", projectIdParam = "projectId")
    fun ledgerSummary(@PathVariable projectId: UUID): List<Map<String, Any?>> {
        val real = realCostVisible()
        return jdbc.periodTotals(projectId).stream().map { m ->
            val out = LinkedHashMap<String, Any?>(m)
            if (!real) {
                out["amount_krw"] = null
            }
            out
        }.toList()
    }

    // ------------------------------------------------------------------ 실행예산 · 수익성

    @GetMapping("/projects/{projectId}/budget-revisions")
    @RequirePermission(value = "cst:budget:read", projectIdParam = "projectId")
    fun budgetRevisions(@PathVariable projectId: UUID): List<Map<String, Any?>> = budgets.revisions(projectId)

    /** 실행예산 상신(PM · ADMIN · FIN) — DRAFT → SUBMITTED. If-Match 필수 (CST-01) */
    @PostMapping("/projects/{projectId}/budget-revisions/{revisionId}:submit")
    @RequirePermission(value = "cst:budget:update", projectIdParam = "projectId")
    fun submitBudget(@PathVariable projectId: UUID, @PathVariable revisionId: UUID,
                     @RequestHeader(value = "If-Match", required = false) ifMatch: String?): Map<String, Any?> =
        budgets.submit(projectId, revisionId, IfMatch.require(ifMatch))

    /** 실행예산 결재(EXEC) — SUBMITTED → APPROVED(Baseline), 작성 · 상신자 ≠ 결재자. If-Match 필수 */
    @PostMapping("/projects/{projectId}/budget-revisions/{revisionId}:approve")
    @RequirePermission(value = "cst:budget:approve", projectIdParam = "projectId")
    fun approveBudget(@PathVariable projectId: UUID, @PathVariable revisionId: UUID,
                      @RequestHeader(value = "If-Match", required = false) ifMatch: String?): Map<String, Any?> =
        budgets.approve(projectId, revisionId, IfMatch.require(ifMatch))

    /** 수익성(원장 기준 실시간) — 실단가 권한이 없으면 표준단가 기준 */
    @GetMapping("/projects/{projectId}/profitability")
    @RequirePermission(value = "cst:evm:read", projectIdParam = "projectId")
    fun profitability(@PathVariable projectId: UUID): Map<String, Any?> =
        budgets.profitability(projectId, realCostVisible())

    // ------------------------------------------------------------------ EVM · 진척

    @GetMapping("/projects/{projectId}/evm")
    @RequirePermission(value = "cst:evm:read", projectIdParam = "projectId")
    fun evm(@PathVariable projectId: UUID,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) asOf: LocalDate?):
        EvmService.EvmView =
        evm.evaluate(projectId, asOf ?: LocalDate.now(clock.withZone(SEOUL)), realCostVisible())

    /**
     * EVM 추이(웹 차트) — 저장된 스냅샷(GET /evm 이 asOf 별로 기록) 읽기 전용. 실단가 권한이 없으면 실원가 파생 값
     * (AC · CV · CPI · EAC · ETC · VAC · TCPI)을 가리고 표준단가 AC 로 계산한 CPI(cpiStd)만 준다.
     */
    @GetMapping("/projects/{projectId}/evm/snapshots")
    @RequirePermission(value = "cst:evm:read", projectIdParam = "projectId")
    fun evmSnapshots(@PathVariable projectId: UUID,
                     @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) from: LocalDate?,
                     @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) to: LocalDate?):
        List<Map<String, Any?>> {
        val real = realCostVisible()
        return jdbc.evmSnapshots(projectId, from, to).stream().map { r ->
            val m = LinkedHashMap<String, Any?>()
            m["asOf"] = r["as_of"]
            m["bac"] = r["bac"]
            m["pv"] = r["pv"]
            m["ev"] = r["ev"]
            m["acStd"] = r["ac_std"]
            m["sv"] = r["sv"]
            m["spi"] = r["spi"]
            val ev = r["ev"] as BigDecimal?
            val acStd = r["ac_std"] as BigDecimal?
            m["cpiStd"] = if (ev == null || acStd == null || acStd.signum() == 0) null
            else ev.divide(acStd, 3, RoundingMode.HALF_UP)
            for (k in java.util.List.of("ac", "cv", "cpi", "eac", "etc", "vac", "tcpi")) {
                m[k] = if (real) r[k] else null
            }
            m["acBasis"] = if (real) "REAL" else "STANDARD"
            m["alertLevel"] = r["alert_level"]
            m
        }.toList()
    }

    @PostMapping("/projects/{projectId}/progress")
    @ResponseStatus(HttpStatus.CREATED)
    @RequirePermission(value = "cst:progress:write", projectIdParam = "projectId")
    fun progress(@PathVariable projectId: UUID, @Valid @RequestBody r: ProgressRequest): Map<String, Any?> {
        val exec = AtomAuthentication.currentPrincipal().map { p -> p.has(Role.EXEC) }.orElse(false)
        val asOf = r.asOf ?: LocalDate.now(clock.withZone(SEOUL))
        val id = evm.recordManualProgress(projectId, r.wbsId, asOf, r.pctComplete, r.reason, exec)
        return java.util.Map.of<String, Any?>("id", id, "wbsId", r.wbsId, "pctComplete", r.pctComplete, "asOf", asOf)
    }

    // ------------------------------------------------------------------ 회계기간

    @GetMapping("/periods/{ym}")
    @RequirePermission("cst:period:read")
    fun period(@PathVariable ym: String): Map<String, Any?> {
        val p = CstErrors.period(ym).value()
        val out = LinkedHashMap<String, Any?>()
        out["periodYm"] = p
        jdbc.period(p).ifPresent { r ->
            out["status"] = r.status
            out["closedAt"] = r.closedAt
            out["hrqClosedAt"] = r.hrqClosedAt
            out["reopenReason"] = r.reopenReason
        }
        out["reconciliation"] = jdbc.latestReconciliation(p).orElse(null)
        return out
    }

    /**
     * 회계기간 목록(웹) — 마지막 인·일 대사 결과 포함, 읽기 전용. 파티션 선생성으로 미래 월 행도 있으므로
     * 기본은 다음 달(Asia/Seoul)까지만, 최근 월부터.
     */
    @GetMapping("/periods")
    @RequirePermission("cst:period:read")
    fun periods(@RequestParam(required = false) to: String?,
                @RequestParam(defaultValue = "24") limit: Int): List<Map<String, Any?>> {
        val upTo = if (to != null) CstErrors.period(to).value()
        else YearMonth.now(clock.withZone(SEOUL)).plusMonths(1).format(DateTimeFormatter.ofPattern("yyyyMM"))
        return jdbc.periods(upTo, Math.max(1, Math.min(limit, 120)))
    }

    /** 한 회계월의 HRQ↔CST 인·일 대사 실행 이력(웹) — 읽기 전용 */
    @GetMapping("/periods/{ym}/reconciliations")
    @RequirePermission("cst:period:read")
    fun reconciliations(@PathVariable ym: String): List<Map<String, Any?>> =
        jdbc.reconciliations(CstErrors.period(ym).value())

    @PostMapping("/periods/{ym}:close")
    @RequirePermission("cst:period:close")
    fun close(@PathVariable ym: String): PeriodService.CloseResult = periods.close(ym)

    @PostMapping("/periods/{ym}:reopen")
    @RequirePermission("cst:period:reopen")
    fun reopen(@PathVariable ym: String, @Valid @RequestBody r: ReopenRequest): Map<String, Any?> {
        periods.reopen(ym, r.reason)
        return java.util.Map.of<String, Any?>("periodYm", ym, "status", "REOPENED")
    }

    companion object {
        private val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")
        internal const val COST_REAL: String = "cst:cost-real:read"

        private fun withEtag(r: CstJdbc.RateRow, status: HttpStatus): ResponseEntity<CstJdbc.RateRow> =
            ResponseEntity.status(status).eTag(IfMatch.etagOf(r.version)).body(r)

        private fun view(r: LedgerRow, real: Boolean): Map<String, Any?> {
            val m = LinkedHashMap<String, Any?>()
            m["id"] = r.id
            m["periodYm"] = r.periodYm
            m["postingDate"] = r.postingDate
            m["sourceType"] = r.sourceType
            m["sourceId"] = r.sourceId
            m["costElement"] = r.costElement
            m["employeeId"] = r.employeeId
            m["gradeCode"] = r.gradeCode
            m["workType"] = r.workType
            m["hours"] = r.hours
            m["qty"] = r.qty
            m["amountStdKrw"] = r.amountStdKrw
            m["amountKrw"] = if (real) r.amountKrw else null   // 실단가 열 마스킹
            m["amountKrwMasked"] = !real
            m["reversalOf"] = r.reversalOf
            m["sourceRef"] = r.sourceRef
            m["flags"] = r.flags
            return m
        }
    }
}
