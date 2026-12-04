package com.atomeng.erp.cst.adapter.`in`.web

import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.erp.cst.adapter.out.persistence.BillingJdbc
import com.atomeng.erp.cst.application.BillingService
import com.atomeng.erp.cst.domain.billing.BankLineClassifier
import jakarta.validation.Valid
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import java.io.IOException
import java.io.UncheckedIOException
import java.math.BigDecimal
import java.time.LocalDate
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
import org.springframework.web.bind.annotation.RequestPart
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.multipart.MultipartFile

/**
 * /api/v1/cst 청구 · 수금 · 통장 대사 (설계 08 Step 12·13, docs/CST_BILLING_COLLECTION_DESIGN.md).
 * 기준일(asOf)은 언제나 요청이 준다 — 서버의 "오늘"을 쓰지 않아 같은 기준일이면 같은 숫자가 나온다.
 */
@RestController
@RequestMapping("/api/v1/cst")
internal class BillingController(private val billing: BillingService) {

    @JvmRecord
    internal data class IssueRequest(
        @field:NotNull val projectId: UUID?,
        @field:NotNull val clientId: UUID?,
        @field:NotNull val issueDate: LocalDate?,
        val dueDate: LocalDate?,
        @field:NotNull @field:DecimalMin(value = "0", inclusive = false) val supplyKrw: BigDecimal?,
        @field:NotNull @field:DecimalMin("0") val vatKrw: BigDecimal?,
        @field:Size(max = 40) val taxInvoiceRef: String?,
        @field:Size(max = 300) val memo: String?,
    )

    @JvmRecord
    internal data class VoidRequest(@field:NotBlank @field:Size(max = 300) val reason: String?)

    @JvmRecord
    internal data class ReceiptRequest(
        @field:NotBlank @field:Size(max = 40) val bankAccount: String?,
        @field:NotNull val valueDate: LocalDate?,
        @field:NotNull @field:DecimalMin(value = "0", inclusive = false) val amountKrw: BigDecimal?,
        @field:NotBlank @field:Size(max = 200) val payerText: String?,
        @field:NotBlank @field:Size(max = 80) val statementKey: String?,
    )

    @JvmRecord
    internal data class ProposeRequest(
        @field:NotNull val invoiceId: UUID?,
        @field:NotNull val receiptId: UUID?,
        @field:NotNull @field:DecimalMin(value = "0", inclusive = false) val amountKrw: BigDecimal?,
    )

    @JvmRecord
    internal data class ReasonRequest(@field:NotBlank @field:Size(max = 300) val reason: String?)

    @JvmRecord
    data class ClassifyRequest(
        @field:NotBlank @field:Size(max = 40) val acct: String?,
        val force: Boolean,
        @field:Size(max = 300) val reason: String?,
    )

    // ------------------------------------------------------------------ 청구

    @PostMapping("/invoices")
    @ResponseStatus(HttpStatus.CREATED)
    @RequirePermission("cst:invoice:write")
    fun issue(@Valid @RequestBody r: IssueRequest): BillingJdbc.InvoiceRow =
        billing.issue(BillingService.Issue(r.projectId, r.clientId, r.issueDate, r.dueDate,
            r.supplyKrw, r.vatKrw, r.taxInvoiceRef, r.memo))

    @PostMapping("/invoices/{id}:void")
    @RequirePermission("cst:invoice:write")
    fun voidInvoice(@PathVariable id: UUID, @Valid @RequestBody r: VoidRequest): BillingJdbc.InvoiceRow =
        billing.voidInvoice(id, r.reason)

    /** 프로젝트의 청구 목록 — PM 은 자기 프로젝트만(projectIdParam) */
    @GetMapping("/projects/{projectId}/invoices")
    @RequirePermission(value = "cst:invoice:read", projectIdParam = "projectId")
    fun invoices(@PathVariable projectId: UUID): List<BillingJdbc.InvoiceRow> = billing.invoicesOfProject(projectId)

    // ------------------------------------------------------------------ 입금

    /** 통장 입금 한 줄. 같은 (계좌 별칭, 명세서 줄)을 다시 보내면 200 과 처음 등록분을 돌려준다 */
    @PostMapping("/receipts")
    @RequirePermission("cst:receipt:write")
    fun registerReceipt(@Valid @RequestBody r: ReceiptRequest): ResponseEntity<BillingJdbc.ReceiptRow> {
        val res = billing.registerReceipt(BillingService.RegisterReceipt(r.bankAccount, r.valueDate,
            r.amountKrw, r.payerText, r.statementKey))
        return ResponseEntity.status(if (res.replayed) HttpStatus.OK else HttpStatus.CREATED).body(res.receipt)
    }

    /** 통장 명세 파일(CSV · XLSX, 50 MB 이하) 업로드 — 입금 줄만 저장, 같은 파일 재업로드는 전부 replayed */
    @PostMapping(value = ["/receipts:upload"], consumes = ["multipart/form-data"])
    @RequirePermission("cst:receipt:write")
    fun upload(@RequestPart("file") file: MultipartFile,
               @RequestParam @NotBlank @Size(max = 40) bankAccount: String?): BillingService.UploadResult {
        try {
            return billing.uploadStatement(bankAccount, file.bytes)
        } catch (e: IOException) {
            throw UncheckedIOException(e)
        }
    }

    // ------------------------------------------------------------------ 통장 줄 원장 · 계정 분류 (V0057)

    @GetMapping("/bank-lines")
    @RequirePermission("cst:bankline:read")
    fun bankLines(@RequestParam from: LocalDate, @RequestParam to: LocalDate,
                  @RequestParam(defaultValue = "false") unclassifiedOnly: Boolean,
                  @RequestParam(required = false) direction: String?): List<BillingJdbc.BankLineRow> =
        billing.bankLines(from, to, unclassifiedOnly, direction)

    @GetMapping("/bank-lines/summary")
    @RequirePermission("cst:bankline:read")
    fun bankLineSummary(@RequestParam from: LocalDate, @RequestParam to: LocalDate): List<BillingJdbc.AcctSum> =
        billing.bankLineSummary(from, to)

    @GetMapping("/bank-lines/accounts")
    @RequirePermission("cst:bankline:read")
    fun bankLineAccounts(): List<String> = BankLineClassifier.ACCOUNTS

    @PostMapping("/bank-lines/{id}:classify")
    @RequirePermission("cst:bankline:write")
    fun classify(@PathVariable id: UUID, @Valid @RequestBody r: ClassifyRequest): BillingJdbc.BankLineRow =
        billing.classifyLine(id, r.acct, r.force, r.reason)

    // ------------------------------------------------------------------ 미수 · aging (전사 조회)

    @GetMapping("/receivables/open-items")
    @RequirePermission("cst:receivable:read")
    fun openItems(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) asOf: LocalDate): List<BillingJdbc.OpenItem> =
        billing.openItems(asOf, null)

    @GetMapping("/receivables/aging")
    @RequirePermission("cst:receivable:read")
    fun aging(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) asOf: LocalDate): List<BillingJdbc.AgingRow> =
        billing.aging(asOf)

    // ------------------------------------------------------------------ 대사

    /** 짝 후보(점수 = 금액 50 + 이름 30 + 날짜 20). 보여 주기만 하고 확정하지 않는다 */
    @GetMapping("/allocations/candidates")
    @RequirePermission("cst:allocation:propose")
    fun candidates(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) asOf: LocalDate,
                   @RequestParam(defaultValue = "60") @Min(0) @Max(100) minScore: Int): List<BillingService.Candidate> =
        billing.candidates(asOf, minScore)

    @PostMapping("/allocations:propose")
    @ResponseStatus(HttpStatus.CREATED)
    @RequirePermission("cst:allocation:propose")
    fun propose(@Valid @RequestBody r: ProposeRequest): BillingJdbc.ProposalRow =
        billing.propose(r.invoiceId, r.receiptId, r.amountKrw)

    /** 확정 — 경영지원 · 임원, 제안자 ≠ 확정자 */
    @PostMapping("/allocation-proposals/{id}:confirm")
    @RequirePermission("cst:allocation:confirm")
    fun confirm(@PathVariable id: UUID): BillingJdbc.AllocationRow = billing.confirm(id)

    @PostMapping("/allocation-proposals/{id}:reject")
    @RequirePermission("cst:allocation:confirm")
    fun reject(@PathVariable id: UUID, @Valid @RequestBody r: ReasonRequest): BillingJdbc.ProposalRow =
        billing.reject(id, r.reason)

    @PostMapping("/allocations/{id}:reverse")
    @RequirePermission("cst:allocation:confirm")
    fun reverse(@PathVariable id: UUID, @Valid @RequestBody r: ReasonRequest): BillingJdbc.AllocationRow =
        billing.reverse(id, r.reason)
}
