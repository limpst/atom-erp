package com.atomeng.erp.cst.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.cst.application.port.DouzoneVoucherPort
import com.atomeng.erp.cst.domain.shared.PeriodYm
import com.fasterxml.jackson.databind.ObjectMapper
import java.math.BigDecimal
import java.sql.Date
import java.util.UUID
import org.slf4j.LoggerFactory
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

/**
 * 외화환산손익 더존 전표 (V0082, 묶음 V 2026-12-04). 평가 1건 → 전표 1건(SYNCED 하나).
 *
 * - 자동: 평가가 원장을 움직이면(delta ≠ 0) [FxRevaluationService] 가 같은 트랜잭션에서 부른다. 매핑이 없으면 평가 · 원장은 그대로 두고
 *   FAILED 기록(error_code CST-422-081)만 남긴다 — 월 마감을 전표 매핑 때문에 막지 않는다.
 * - 수동: `POST /fx-revaluations/{id}:voucher`(cst:fx-reval:run). 매핑이 없으면 422 CST-422-081 로 바로 알린다. 이미 SYNCED 면 그 기록.
 */
@Service
class FxRevaluationVoucherService(
    private val jdbc: JdbcTemplate,
    private val douzone: DouzoneVoucherPort,
    private val mappings: FxAccountMappingService,
    private val audit: AuditLog,
    private val actor: CurrentActor,
    private val objectMapper: ObjectMapper,
) {

    /** 평가 트랜잭션 안에서 — 실패해도 예외를 던지지 않고 FAILED 기록을 돌려준다 */
    @Transactional(propagation = Propagation.MANDATORY)
    fun generateAfterRevaluation(revaluationId: UUID): Map<String, Any?> {
        val req = request(revaluationId)
        return try {
            record(req, douzone.syncFxRevaluationVoucher(req), null)
        } catch (e: DomainException) {
            log.warn("환산손익 전표 생성 실패 revaluation={}: [{}] {}", revaluationId, e.code(), e.message)
            record(req, null, e)
        }
    }

    /** 수동(재)생성 — created=false 면 이미 있던 SYNCED 기록 */
    @Transactional
    fun generate(revaluationId: UUID): Pair<Boolean, Map<String, Any?>> {
        jdbc.queryForList("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "cst-fx-reval-voucher:$revaluationId")
        synced(revaluationId)?.let { return false to view(it) }
        val req = request(revaluationId)
        if (req.reversedDifferenceKrw == null && req.differenceKrw == null) {
            throw DomainException(CstErrors.INVALID, "이 평가는 원장을 움직이지 않았습니다(변화 0) — 만들 전표가 없습니다")
        }
        return true to record(req, douzone.syncFxRevaluationVoucher(req), null)
    }

    @Transactional(readOnly = true)
    fun list(revaluationId: UUID): List<Map<String, Any?>> =
        jdbc.queryForList("SELECT * FROM cst.fx_reval_voucher WHERE revaluation_id = ? ORDER BY created_at DESC",
            revaluationId).map { view(it) }

    private fun request(revaluationId: UUID): DouzoneVoucherPort.FxRevaluationVoucherRequest {
        val r = jdbc.queryForList("""
                SELECT f.*, p.project_no, prev.difference_krw AS prev_difference_krw
                  FROM cst.fx_revaluation f JOIN core.project p ON p.id = f.project_id
                  LEFT JOIN cst.fx_revaluation prev ON prev.id = f.previous_id
                 WHERE f.id = ?""".trimIndent(), revaluationId).firstOrNull()
            ?: throw DomainException(CstErrors.NOT_FOUND, "환산손익 평가 기록 없음: $revaluationId")
        val date = (r["valuation_date"] as Date).toLocalDate()
        val delta = r["delta_krw"] as BigDecimal
        // 원장과 같게: 직전 행을 역분개했으면 그 누계, 새 행을 기록했으면 이번 누계. 변화 0 이면 전표 없음
        val reversed = if (delta.signum() != 0 && r["reversed_entry_id"] != null) r["prev_difference_krw"] as BigDecimal? else null
        val posted = if (delta.signum() != 0 && r["entry_id"] != null) r["difference_krw"] as BigDecimal? else null
        val ym = (r["entry_period_ym"] as String?) ?: PeriodYm.of(date).value()
        return DouzoneVoucherPort.FxRevaluationVoucherRequest(revaluationId, mappings.companyCode(), r["project_no"] as String?,
            (r["currency"] as String).trim(), date, ym, reversed, posted)
    }

    private fun record(req: DouzoneVoucherPort.FxRevaluationVoucherRequest, v: DouzoneVoucherPort.FxRevaluationVoucher?,
                       error: DomainException?): Map<String, Any?> {
        val id = UuidV7.next()
        val lines = v?.lines?.map { l ->
            linkedMapOf("side" to l.side, "accountCode" to l.accountCode, "accountName" to l.accountName,
                "amountKrw" to l.amountKrw, "memo" to l.memo)
        } ?: java.util.List.of()
        jdbc.update("""
                INSERT INTO cst.fx_reval_voucher(id, revaluation_id, period_ym, company_code, status, douzone_doc_no, lines,
                       error_code, error, created_by)
                VALUES (?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?)""".trimIndent(), id, req.revaluationId, req.periodYm, req.companyCode,
            if (v != null) STATUS_SYNCED else STATUS_FAILED, v?.docNo, objectMapper.writeValueAsString(lines), error?.code(),
            error?.message, actor.actorIdOrSystem())
        if (v != null) {
            audit.append("CST", AuditLog.Action.CREATE, "fx_reval_voucher", id, null,
                java.util.Map.of("revaluationId", req.revaluationId.toString(), "docNo", v.docNo, "lines", lines.size))
        }
        return view(jdbc.queryForMap("SELECT * FROM cst.fx_reval_voucher WHERE id = ?", id))
    }

    private fun synced(revaluationId: UUID): Map<String, Any?>? =
        jdbc.queryForList("SELECT * FROM cst.fx_reval_voucher WHERE revaluation_id = ? AND status = 'SYNCED'", revaluationId)
            .firstOrNull()

    private fun view(r: Map<String, Any?>): Map<String, Any?> {
        val v = LinkedHashMap<String, Any?>()
        v["id"] = r["id"]
        v["revaluationId"] = r["revaluation_id"]
        v["periodYm"] = r["period_ym"]
        v["companyCode"] = r["company_code"]
        v["status"] = r["status"]
        v["docNo"] = r["douzone_doc_no"]
        v["lines"] = r["lines"]?.let { objectMapper.readTree(it.toString()) }
        v["errorCode"] = r["error_code"]
        v["error"] = r["error"]
        v["createdBy"] = r["created_by"]
        v["createdAt"] = r["created_at"]
        return v
    }

    companion object {
        const val STATUS_SYNCED: String = "SYNCED"
        const val STATUS_FAILED: String = "FAILED"
        private val log = LoggerFactory.getLogger(FxRevaluationVoucherService::class.java)
    }
}
