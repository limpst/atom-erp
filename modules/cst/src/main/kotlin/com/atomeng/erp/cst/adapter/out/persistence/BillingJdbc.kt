package com.atomeng.erp.cst.adapter.out.persistence

import java.math.BigDecimal
import java.sql.Date
import java.sql.ResultSet
import java.time.LocalDate
import java.util.Optional
import java.util.UUID
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Repository

/**
 * cst 청구 · 수금 · 대사 JDBC 접근 (V0052). bank_receipt · receipt_allocation 은 INSERT 만 한다(UPDATE·DELETE 는 DB 트리거가 거부).
 * 쓰기 진입점은 application.BillingService 하나.
 */
@Repository
class BillingJdbc(private val jdbc: JdbcTemplate) {

    @JvmRecord
    data class InvoiceRow(val id: UUID?, val invoiceNo: String?, val projectId: UUID?, val clientId: UUID?,
                          val issueDate: LocalDate?, val dueDate: LocalDate?, val supplyKrw: BigDecimal?,
                          val vatKrw: BigDecimal?, val totalKrw: BigDecimal?, val status: String?,
                          val taxInvoiceRef: String?, val memo: String?, val version: Long)

    @JvmRecord
    data class ReceiptRow(val id: UUID?, val bankAccount: String?, val valueDate: LocalDate?, val amountKrw: BigDecimal?,
                          val payerText: String?, val statementKey: String?)

    @JvmRecord
    data class ProposalRow(val id: UUID?, val invoiceId: UUID?, val receiptId: UUID?, val amountKrw: BigDecimal?,
                           val matchScore: Int, val status: String?, val proposedBy: UUID?, val decidedBy: UUID?,
                           val rejectReason: String?, val allocationId: UUID?)

    @JvmRecord
    data class AllocationRow(val id: UUID?, val invoiceId: UUID?, val receiptId: UUID?, val amountKrw: BigDecimal?,
                             val reversalOf: UUID?, val matchScore: Int?, val proposedBy: UUID?, val confirmedBy: UUID?,
                             val reason: String?)

    @JvmRecord
    data class OpenItem(val invoiceId: UUID?, val invoiceNo: String?, val projectId: UUID?, val clientId: UUID?,
                        val clientName: String?, val issueDate: LocalDate?, val supplyKrw: BigDecimal?,
                        val totalKrw: BigDecimal?, val allocatedKrw: BigDecimal?, val openKrw: BigDecimal?,
                        val ageDays: Int, val bucket: String?)

    @JvmRecord
    data class AgingRow(val bucket: String?, val invoiceCount: Long, val openKrw: BigDecimal?)

    /** 아직 다 배분되지 않은 입금 */
    @JvmRecord
    data class FreeReceipt(val id: UUID?, val bankAccount: String?, val valueDate: LocalDate?, val amountKrw: BigDecimal?,
                           val payerText: String?, val remainingKrw: BigDecimal?)

    // ================================================================ 청구

    fun nextInvoiceNo(year: Int): String {
        val n: Long? = jdbc.queryForObject("SELECT nextval('cst.invoice_no_seq')", Long::class.javaObjectType)
        return "INV-%d-%06d".format(year, n)
    }

    fun insertInvoice(r: InvoiceRow, by: UUID?) {
        jdbc.update("INSERT INTO cst.invoice(id, invoice_no, project_id, client_id, issue_date, due_date, supply_krw, " +
            "vat_krw, tax_invoice_ref, memo, created_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
            r.id, r.invoiceNo, r.projectId, r.clientId, d(r.issueDate), d(r.dueDate), r.supplyKrw,
            r.vatKrw, r.taxInvoiceRef, r.memo, by)
    }

    fun invoice(id: UUID?): Optional<InvoiceRow> =
        jdbc.query("SELECT * FROM cst.invoice WHERE id = ?", INVOICE, id).stream().findFirst()

    fun invoicesOfProject(projectId: UUID?): List<InvoiceRow> =
        jdbc.query("SELECT * FROM cst.invoice WHERE project_id = ? ORDER BY issue_date, invoice_no", INVOICE, projectId)

    fun netAllocatedToInvoice(invoiceId: UUID?): BigDecimal? =
        jdbc.queryForObject("SELECT coalesce(sum(amount_krw), 0) FROM cst.receipt_allocation WHERE invoice_id = ?",
            BigDecimal::class.java, invoiceId)

    fun voidInvoice(id: UUID?, memo: String?, by: UUID?): Int =
        jdbc.update("UPDATE cst.invoice SET status = 'VOID', memo = ?, updated_at = now(), updated_by = ?, " +
            "version = version + 1 WHERE id = ? AND status = 'ISSUED'", memo, by, id)

    // ================================================================ 입금

    fun receiptByLine(bankAccount: String?, statementKey: String?): Optional<ReceiptRow> =
        jdbc.query("SELECT * FROM cst.bank_receipt WHERE bank_account = ? AND statement_key = ?",
            RECEIPT, bankAccount, statementKey).stream().findFirst()

    fun receipt(id: UUID?): Optional<ReceiptRow> =
        jdbc.query("SELECT * FROM cst.bank_receipt WHERE id = ?", RECEIPT, id).stream().findFirst()

    fun insertReceipt(r: ReceiptRow, by: UUID?) {
        jdbc.update("INSERT INTO cst.bank_receipt(id, bank_account, value_date, amount_krw, payer_text, statement_key, " +
            "created_by) VALUES (?, ?, ?, ?, ?, ?, ?)",
            r.id, r.bankAccount, d(r.valueDate), r.amountKrw, r.payerText, r.statementKey, by)
    }

    fun netAllocatedFromReceipt(receiptId: UUID?): BigDecimal? =
        jdbc.queryForObject("SELECT coalesce(sum(amount_krw), 0) FROM cst.receipt_allocation WHERE receipt_id = ?",
            BigDecimal::class.java, receiptId)

    fun freeReceipts(asOf: LocalDate?): List<FreeReceipt> =
        jdbc.query("""
                SELECT r.id, r.bank_account, r.value_date, r.amount_krw, r.payer_text,
                       r.amount_krw - coalesce((SELECT sum(a.amount_krw) FROM cst.receipt_allocation a
                                                 WHERE a.receipt_id = r.id), 0) AS remaining
                  FROM cst.bank_receipt r
                 WHERE r.value_date <= ?
                   AND r.amount_krw - coalesce((SELECT sum(a.amount_krw) FROM cst.receipt_allocation a
                                                 WHERE a.receipt_id = r.id), 0) > 0
                 ORDER BY r.value_date, r.id""".trimIndent(),
            RowMapper { rs, _ ->
                FreeReceipt(rs.getObject("id", UUID::class.java), rs.getString("bank_account"),
                    ld(rs, "value_date"), rs.getBigDecimal("amount_krw"), rs.getString("payer_text"),
                    rs.getBigDecimal("remaining"))
            }, d(asOf))

    // ================================================================ 미수 · aging

    fun openItems(asOf: LocalDate?, projectIdOrNull: UUID?): List<OpenItem> =
        jdbc.query("""
                SELECT o.invoice_id, o.invoice_no, o.project_id, o.client_id, c.name AS client_name, o.issue_date,
                       i.supply_krw, o.total_krw, o.allocated_krw, o.open_krw, o.age_days, o.bucket
                  FROM cst.invoice_open_items(?) o
                  JOIN cst.invoice i ON i.id = o.invoice_id
                  JOIN core.client c ON c.id = o.client_id
                 WHERE (?::uuid IS NULL OR o.project_id = ?::uuid)
                 ORDER BY o.age_days DESC, o.open_krw DESC, o.invoice_no""".trimIndent(),
            RowMapper { rs, _ ->
                OpenItem(rs.getObject("invoice_id", UUID::class.java), rs.getString("invoice_no"),
                    rs.getObject("project_id", UUID::class.java), rs.getObject("client_id", UUID::class.java),
                    rs.getString("client_name"), ld(rs, "issue_date"), rs.getBigDecimal("supply_krw"),
                    rs.getBigDecimal("total_krw"), rs.getBigDecimal("allocated_krw"), rs.getBigDecimal("open_krw"),
                    rs.getInt("age_days"), rs.getString("bucket"))
            },
            d(asOf), projectIdOrNull?.toString(), projectIdOrNull?.toString())

    fun aging(asOf: LocalDate?): List<AgingRow> =
        jdbc.query("SELECT bucket, invoice_count, open_krw FROM cst.receivable_aging(?)",
            RowMapper { rs, _ -> AgingRow(rs.getString("bucket"), rs.getLong("invoice_count"), rs.getBigDecimal("open_krw")) },
            d(asOf))

    // ================================================================ 제안 · 배분

    fun pendingProposalExists(invoiceId: UUID?, receiptId: UUID?): Boolean {
        val n: Int? = jdbc.queryForObject("SELECT count(*) FROM cst.allocation_proposal WHERE invoice_id = ? " +
            "AND receipt_id = ? AND status = 'PENDING'", Int::class.javaObjectType, invoiceId, receiptId)
        return n != null && n > 0
    }

    fun insertProposal(p: ProposalRow) {
        jdbc.update("INSERT INTO cst.allocation_proposal(id, invoice_id, receipt_id, amount_krw, match_score, proposed_by) " +
            "VALUES (?, ?, ?, ?, ?, ?)", p.id, p.invoiceId, p.receiptId, p.amountKrw, p.matchScore, p.proposedBy)
    }

    fun proposal(id: UUID?): Optional<ProposalRow> =
        jdbc.query("SELECT * FROM cst.allocation_proposal WHERE id = ?",
            RowMapper { rs, _ ->
                ProposalRow(rs.getObject("id", UUID::class.java), rs.getObject("invoice_id", UUID::class.java),
                    rs.getObject("receipt_id", UUID::class.java), rs.getBigDecimal("amount_krw"), rs.getInt("match_score"),
                    rs.getString("status"), rs.getObject("proposed_by", UUID::class.java),
                    rs.getObject("decided_by", UUID::class.java), rs.getString("reject_reason"),
                    rs.getObject("allocation_id", UUID::class.java))
            }, id).stream().findFirst()

    fun decideProposal(id: UUID?, status: String?, by: UUID?, rejectReason: String?, allocationId: UUID?): Int =
        jdbc.update("UPDATE cst.allocation_proposal SET status = ?, decided_by = ?, decided_at = now(), " +
            "reject_reason = ?, allocation_id = ? WHERE id = ? AND status = 'PENDING'",
            status, by, rejectReason, allocationId, id)

    fun insertAllocation(a: AllocationRow) {
        jdbc.update("INSERT INTO cst.receipt_allocation(id, invoice_id, receipt_id, amount_krw, reversal_of, match_score, " +
            "proposed_by, confirmed_by, reason) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
            a.id, a.invoiceId, a.receiptId, a.amountKrw, a.reversalOf, a.matchScore, a.proposedBy,
            a.confirmedBy, a.reason)
    }

    fun allocation(id: UUID?): Optional<AllocationRow> =
        jdbc.query("SELECT * FROM cst.receipt_allocation WHERE id = ?",
            RowMapper { rs, _ ->
                AllocationRow(rs.getObject("id", UUID::class.java), rs.getObject("invoice_id", UUID::class.java),
                    rs.getObject("receipt_id", UUID::class.java), rs.getBigDecimal("amount_krw"),
                    rs.getObject("reversal_of", UUID::class.java), rs.getObject("match_score", Int::class.javaObjectType),
                    rs.getObject("proposed_by", UUID::class.java), rs.getObject("confirmed_by", UUID::class.java),
                    rs.getString("reason"))
            }, id).stream().findFirst()

    fun reversed(allocationId: UUID?): Boolean {
        val n: Int? = jdbc.queryForObject("SELECT count(*) FROM cst.receipt_allocation WHERE reversal_of = ?",
            Int::class.javaObjectType, allocationId)
        return n != null && n > 0
    }

    // ================================================================ 통장 줄 원장 (V0057)

    @JvmRecord
    data class BankLineRow(val id: UUID?, val bankAccount: String?, val valueDate: LocalDate?, val direction: String?,
                           val amountKrw: BigDecimal?, val memoText: String?, val statementKey: String?,
                           val receiptId: UUID?, val suggestedAcct: String?, val ruleCode: String?,
                           val confirmedAcct: String?, val confirmedBy: UUID?)

    @JvmRecord
    data class AcctSum(val acct: String?, val direction: String?, val lineCount: Long, val amountKrw: BigDecimal?)

    fun bankLineExists(bankAccount: String?, statementKey: String?): Boolean =
        true == jdbc.queryForObject(
            "SELECT exists(SELECT 1 FROM cst.bank_line WHERE bank_account = ? AND statement_key = ?)",
            Boolean::class.javaObjectType, bankAccount, statementKey)

    fun insertBankLine(r: BankLineRow, by: UUID?) {
        jdbc.update("INSERT INTO cst.bank_line(id, bank_account, value_date, direction, amount_krw, memo_text, statement_key, receipt_id, " +
            "suggested_acct, rule_code, confirmed_acct, confirmed_by, confirmed_at, created_by) " +
            "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CASE WHEN ?::text IS NULL THEN NULL ELSE now() END, ?)",
            r.id, r.bankAccount, d(r.valueDate), r.direction, r.amountKrw, r.memoText, r.statementKey, r.receiptId,
            r.suggestedAcct, r.ruleCode, r.confirmedAcct, r.confirmedBy, r.confirmedAcct, by)
    }

    fun bankLine(id: UUID?): Optional<BankLineRow> =
        jdbc.query("SELECT * FROM cst.bank_line WHERE id = ?", BANK_LINE, id).stream().findFirst()

    /** 기간 안의 줄. unclassifiedOnly = 확정 계정이 없는 줄만. 최대 1,000줄(날짜 · 줄 순) */
    fun bankLines(from: LocalDate?, to: LocalDate?, unclassifiedOnly: Boolean, directionOrNull: String?): List<BankLineRow> =
        jdbc.query("SELECT * FROM cst.bank_line WHERE value_date BETWEEN ? AND ? " +
            "AND (? = false OR confirmed_acct IS NULL) AND (?::text IS NULL OR direction = ?::text) " +
            "ORDER BY value_date, statement_key LIMIT 1000",
            BANK_LINE, d(from), d(to), unclassifiedOnly, directionOrNull, directionOrNull)

    fun confirmBankLine(id: UUID?, acct: String?, by: UUID?): Int =
        jdbc.update("UPDATE cst.bank_line SET confirmed_acct = ?, confirmed_by = ?, confirmed_at = now() WHERE id = ?",
            acct, by, id)

    fun bankLineSummary(from: LocalDate?, to: LocalDate?): List<AcctSum> =
        jdbc.query("SELECT coalesce(confirmed_acct, '미분류') AS acct, direction, count(*) AS n, sum(amount_krw) AS amt " +
            "FROM cst.bank_line WHERE value_date BETWEEN ? AND ? GROUP BY 1, 2 ORDER BY 2, amt DESC",
            RowMapper { rs, _ ->
                AcctSum(rs.getString("acct"), rs.getString("direction"), rs.getLong("n"), rs.getBigDecimal("amt"))
            }, d(from), d(to))

    private companion object {
        fun d(v: LocalDate?): Date? = if (v == null) null else Date.valueOf(v)

        fun ld(rs: ResultSet, col: String): LocalDate? = rs.getDate(col)?.toLocalDate()

        val INVOICE: RowMapper<InvoiceRow> = RowMapper { rs, _ ->
            InvoiceRow(rs.getObject("id", UUID::class.java), rs.getString("invoice_no"),
                rs.getObject("project_id", UUID::class.java), rs.getObject("client_id", UUID::class.java),
                ld(rs, "issue_date"), ld(rs, "due_date"), rs.getBigDecimal("supply_krw"), rs.getBigDecimal("vat_krw"),
                rs.getBigDecimal("total_krw"), rs.getString("status"), rs.getString("tax_invoice_ref"),
                rs.getString("memo"), rs.getLong("version"))
        }

        val RECEIPT: RowMapper<ReceiptRow> = RowMapper { rs, _ ->
            ReceiptRow(rs.getObject("id", UUID::class.java), rs.getString("bank_account"), ld(rs, "value_date"),
                rs.getBigDecimal("amount_krw"), rs.getString("payer_text"), rs.getString("statement_key"))
        }

        val BANK_LINE: RowMapper<BankLineRow> = RowMapper { rs, _ ->
            BankLineRow(rs.getObject("id", UUID::class.java), rs.getString("bank_account"), ld(rs, "value_date"),
                rs.getString("direction"), rs.getBigDecimal("amount_krw"), rs.getString("memo_text"),
                rs.getString("statement_key"), rs.getObject("receipt_id", UUID::class.java),
                rs.getString("suggested_acct"), rs.getString("rule_code"), rs.getString("confirmed_acct"),
                rs.getObject("confirmed_by", UUID::class.java))
        }
    }
}
