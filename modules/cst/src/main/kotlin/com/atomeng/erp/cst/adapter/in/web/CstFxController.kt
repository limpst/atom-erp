package com.atomeng.erp.cst.adapter.`in`.web

import com.atomeng.common.identity.AtomAuthentication
import com.atomeng.common.identity.authz.PermissionRegistry
import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.common.web.http.IfMatch
import com.atomeng.erp.cst.adapter.out.persistence.CstJdbc
import com.atomeng.erp.cst.adapter.out.persistence.FxJdbc
import com.atomeng.erp.cst.application.BudgetService
import com.atomeng.erp.cst.application.FxRevaluationService
import com.atomeng.erp.cst.application.FxService
import com.atomeng.erp.cst.application.MultiCurrencyService
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import java.math.BigDecimal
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
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

/**
 * /api/v1/cst 다통화 (Notion 설계 아이디어 H "해외 · 다국어 지원", 2026-12-03, V0067).
 * - 통화 목록 · 환율 조회(cst:fx:read) · 환율 수동 입력(cst:fx:write, 재무 · 경영지원) — 외부 환율 API 호출 없음
 * - 실행예산 계약 통화 지정(cst:budget:update, PM 은 PROJECT) · 외화 원가 전기(cst:ledger:post-foreign)
 * - 수익성 · EVM 의 KRW · 원통화 두 벌(cst:evm:read, PM 은 PROJECT) — 실단가 권한이 없으면 표준단가 기준(기존 규칙)
 * - 외화환산손익(미실현) 평가 실행(cst:fx-reval:run, 재무 · 경영지원) · 기록 조회(cst:fx-reval:read 전체, 프로젝트별은 cst:ledger:read) — V0073
 * 기존 CstController 는 바꾸지 않고 따로 둔다.
 */
@RestController
@RequestMapping("/api/v1/cst")
internal class CstFxController(
    private val fx: FxService,
    private val multi: MultiCurrencyService,
    private val budgets: BudgetService,
    private val jdbc: CstJdbc,
    private val fxJdbc: FxJdbc,
    private val registry: PermissionRegistry,
    private val clock: Clock,
    private val revaluations: FxRevaluationService,
) {

    @JvmRecord
    internal data class FxRateRequest(
        @field:NotBlank @field:Pattern(regexp = "[A-Za-z]{3}") val currency: String?,
        @field:NotNull val rateDate: LocalDate?,
        @field:NotNull val krwPerUnit: BigDecimal?,
        @field:NotBlank @field:Size(max = 200) val source: String?,
        @field:Size(max = 2000) val note: String?,
        val supersedes: UUID?,
    )

    @JvmRecord
    internal data class ContractCurrencyRequest(
        @field:NotBlank @field:Pattern(regexp = "[A-Za-z]{3}") val currency: String?,
        @field:NotNull val amount: BigDecimal?,
        val fxDate: LocalDate?,
    )

    @JvmRecord
    internal data class ForeignCostRequest(
        @field:NotNull val sourceId: UUID?,
        @field:Size(max = 40) val wbsCode: String?,
        @field:NotBlank val costElement: String?,
        @field:NotNull val postingDate: LocalDate?,
        @field:NotBlank @field:Pattern(regexp = "[A-Za-z]{3}") val currency: String?,
        @field:NotNull val origAmount: BigDecimal?,
        val fxDate: LocalDate?,
        @field:Size(max = 100) val memo: String?,
    )

    @JvmRecord
    internal data class FxRevaluationRunRequest(
        @field:NotNull val valuationDate: LocalDate?,
        val projectId: UUID?,
        @field:Pattern(regexp = "[A-Za-z]{3}") val currency: String?,
        @field:Size(max = 500) val note: String?,
    )

    private fun today(): LocalDate = LocalDate.now(clock.withZone(SEOUL))

    private fun realCostVisible(): Boolean =
        AtomAuthentication.currentPrincipal().map { p -> registry.scopeFor(p.roles, COST_REAL).isPresent }.orElse(false)

    // ------------------------------------------------------------------ 통화 · 환율

    @GetMapping("/currencies")
    @RequirePermission("cst:fx:read")
    fun currencies(): List<Map<String, Any?>> = fx.currencies()

    @GetMapping("/fx-rates")
    @RequirePermission("cst:fx:read")
    fun fxRates(@RequestParam(required = false) currency: String?,
                @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) from: LocalDate?,
                @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) to: LocalDate?):
        List<Map<String, Any?>> = fx.list(currency, from, to)

    @GetMapping("/fx-rates/effective")
    @RequirePermission("cst:fx:read")
    fun effective(@RequestParam currency: String,
                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) date: LocalDate?):
        Map<String, Any?> = FxService.rateView(fx.effective(currency, date ?: today()))

    @PostMapping("/fx-rates")
    @RequirePermission("cst:fx:write")
    fun registerFx(@Valid @RequestBody r: FxRateRequest): ResponseEntity<Map<String, Any?>> =
        ResponseEntity.status(HttpStatus.CREATED).body(fx.register(r.currency, r.rateDate, r.krwPerUnit, r.source, r.note,
            r.supersedes))

    // ------------------------------------------------------------------ 계약 통화 · 외화 원가 · 두 벌 보기

    /** 실행예산 초안의 계약 통화 · 원통화 금액(If-Match) — 외화면 fxDate 이전 마지막 환율로 KRW 계약금액을 다시 계산 */
    @PutMapping("/projects/{projectId}/budget-revisions/{revisionId}/contract-currency")
    @RequirePermission(value = "cst:budget:update", projectIdParam = "projectId")
    fun contractCurrency(@PathVariable projectId: UUID, @PathVariable revisionId: UUID,
                         @RequestHeader(value = "If-Match", required = false) ifMatch: String?,
                         @Valid @RequestBody r: ContractCurrencyRequest): ResponseEntity<Map<String, Any?>> {
        val v = budgets.setContractCurrency(projectId, revisionId, IfMatch.require(ifMatch), r.currency, r.amount, r.fxDate,
            today())
        return ResponseEntity.ok().eTag(IfMatch.etagOf((v["version"] as Number).toLong())).body(v)
    }

    /** 외화 원가 수동 전기 — sourceId 가 멱등 키(같은 sourceId 재전송은 posted=false) */
    @PostMapping("/projects/{projectId}/ledger/foreign-costs")
    @RequirePermission(value = "cst:ledger:post-foreign", projectIdParam = "projectId")
    fun foreignCost(@PathVariable projectId: UUID, @Valid @RequestBody r: ForeignCostRequest): ResponseEntity<Map<String, Any?>> {
        val v = multi.postForeignCost(projectId, r.sourceId, r.wbsCode, r.costElement, r.postingDate!!, r.currency,
            r.origAmount, r.fxDate, r.memo)
        return ResponseEntity.status(if (v["posted"] == true) HttpStatus.CREATED else HttpStatus.OK).body(v)
    }

    /** 원장 행의 원통화 · 환율 근거(외화 행만 fx) — 기존 /ledger 응답은 바꾸지 않는다. LABOR 원통화 금액은 실단가 권한이 없으면 가림 */
    @GetMapping("/projects/{projectId}/ledger/currency")
    @RequirePermission(value = "cst:ledger:read", projectIdParam = "projectId")
    fun ledgerCurrency(@PathVariable projectId: UUID): List<Map<String, Any?>> {
        val real = realCostVisible()
        val fxOf = fxJdbc.ledgerFxOfProject(projectId)
        return jdbc.projectLedger(projectId, null, null).map { r ->
            val m = LinkedHashMap<String, Any?>()
            m["id"] = r.id
            m["periodYm"] = r.periodYm
            m["postingDate"] = r.postingDate
            m["sourceType"] = r.sourceType
            m["costElement"] = r.costElement
            m["origCurrency"] = r.origCurrency
            val masked = !real && (r.costElement == "LABOR" || r.origCurrency == "KRW")
            m["origAmount"] = if (masked) null else r.origAmount
            m["origAmountMasked"] = masked
            m["fxRate"] = r.fxRate
            m["amountStdKrw"] = r.amountStdKrw
            m["amountKrw"] = if (real) r.amountKrw else null
            m["fx"] = fxOf[r.id]?.let { x ->
                linkedMapOf("fxRateId" to x.fxRateId, "rateDate" to x.rateDate, "krwPerUnit" to x.krwPerUnit,
                    "source" to x.source)
            }
            m["flags"] = r.flags
            m
        }
    }

    @GetMapping("/projects/{projectId}/currency-view")
    @RequirePermission(value = "cst:evm:read", projectIdParam = "projectId")
    fun currencyView(@PathVariable projectId: UUID,
                     @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) asOf: LocalDate?):
        Map<String, Any?> = multi.currencyView(projectId, asOf ?: today(), realCostVisible())

    // ------------------------------------------------------------------ 외화환산손익(V0073)

    /** 평가 실행 — 평가일 이전 마지막 환율로 계약 원통화 재환산 → 누계 차이를 원장에(직전 평가 역분개 + 재기록). 같은 평가일은 멱등 */
    @PostMapping("/fx-revaluations:run")
    @RequirePermission("cst:fx-reval:run")
    fun runRevaluation(@Valid @RequestBody r: FxRevaluationRunRequest): Map<String, Any?> =
        revaluations.run(r.valuationDate, r.projectId, r.currency, r.note)

    @GetMapping("/fx-revaluations")
    @RequirePermission("cst:fx-reval:read")
    fun revaluations(@RequestParam(required = false) projectId: UUID?,
                     @RequestParam(required = false) currency: String?,
                     @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) from: LocalDate?,
                     @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) to: LocalDate?):
        List<Map<String, Any?>> = revaluations.list(projectId, currency, from, to)

    /** 프로젝트의 평가 기록 — PM 은 투입 프로젝트만 읽기(cst:ledger:read PROJECT) */
    @GetMapping("/projects/{projectId}/fx-revaluations")
    @RequirePermission(value = "cst:ledger:read", projectIdParam = "projectId")
    fun projectRevaluations(@PathVariable projectId: UUID): List<Map<String, Any?>> =
        revaluations.list(projectId, null, null, null)

    companion object {
        private val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")
        private const val COST_REAL: String = "cst:cost-real:read"
    }
}
