package com.atomeng.erp.cst.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.CoreErrors
import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.cst.domain.budget.BudgetApproval
import com.atomeng.erp.cst.domain.fx.CurrencyRules
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.UUID
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowCallbackHandler
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 실행예산 조회 · 결재 · 수익성 (FR-CST-001 · 012 일부). 전체 업무 흐름 시험에서 드러난 연결 누락:
 * - 계약 서명 → Rev.0 DRAFT 는 생기지만 결재 API 가 없어 Baseline(APPROVED)이 생기지 않음 → EVM 404 · 수익성 읽기 모델 제외
 * - 수익성 읽기 모델(mv_project_profitability)은 갱신 배치가 없어 HTTP 로 볼 수 없음 → 원장 기준 실시간 조회 제공
 *
 * 결재 화면 · 다단계 결재(SUBMITTED → REVIEWED) · cst.budget.approved 이벤트는 후속(08-IMPL Step 2 · 5).
 */
@Service
class BudgetService(
    private val jdbc: JdbcTemplate,
    private val audit: AuditLog,
    private val actor: CurrentActor,
    private val fx: FxService,
) {

    @Transactional(readOnly = true)
    fun revisions(projectId: UUID?): List<Map<String, Any?>> =
        jdbc.queryForList("SELECT id FROM cst.budget_revision WHERE project_id = ? AND deleted_at IS NULL " +
            "ORDER BY rev_no, created_at", UUID::class.java, projectId).stream().map { view(it) }.toList()

    private fun view(revisionId: UUID?): Map<String, Any?> {
        val r = jdbc.queryForMap("""
                SELECT id, project_id, rev_no, status, bac_krw, contract_amount_krw, expected_margin_pct, approved_by,
                       approved_at, created_by, submitted_by, submitted_at, version, contract_currency,
                       contract_amount_orig, contract_fx_rate_id, contract_fx_rate, contract_fx_date
                  FROM cst.budget_revision WHERE id = ?""".trimIndent(), revisionId)
        val m = LinkedHashMap<String, Any?>()
        m["id"] = r["id"]
        m["projectId"] = r["project_id"]
        m["revNo"] = r["rev_no"]
        m["status"] = r["status"]
        m["bacKrw"] = r["bac_krw"]
        m["contractAmountKrw"] = r["contract_amount_krw"]
        m["expectedMarginPct"] = r["expected_margin_pct"]
        m["approvedBy"] = r["approved_by"]
        m["approvedAt"] = r["approved_at"]
        m["createdBy"] = r["created_by"]
        m["submittedBy"] = r["submitted_by"]
        m["submittedAt"] = r["submitted_at"]
        m["version"] = r["version"]
        // 다통화(V0067): 계약 통화 · 원통화 금액 · 적용 환율(KRW 계약은 orig · 환율 null)
        m["contractCurrency"] = r["contract_currency"]
        m["contractAmountOrig"] = r["contract_amount_orig"]
        m["contractFxRateId"] = r["contract_fx_rate_id"]
        m["contractFxRate"] = r["contract_fx_rate"]
        m["contractFxDate"] = (r["contract_fx_date"] as java.sql.Date?)?.toLocalDate()
        m["wbs"] = jdbc.queryForList("""
                SELECT w.id, w.code, w.name, w.weight_pct AS "weightPct", w.milestone_event AS "milestoneEvent",
                       coalesce(sum(l.amount_krw), 0) AS "budgetKrw"
                  FROM cst.wbs_node w LEFT JOIN cst.budget_line l ON l.wbs_id = w.id AND l.revision_id = ?
                 WHERE w.project_id = ? GROUP BY w.id ORDER BY w.sort_order, w.code""".trimIndent(), revisionId,
            r["project_id"])
        return m
    }

    /**
     * 실행예산 상신(If-Match) — DRAFT → SUBMITTED, 상신자 기록(CST-01). cst:budget:update(PM 은 투입 프로젝트, ADMIN · FIN 전체).
     * 라인 · BAC 가 비어 있으면 422. 상신자는 같은 판을 결재할 수 없다.
     */
    @Transactional
    fun submit(projectId: UUID, revisionId: UUID?, expectedVersion: Long): Map<String, Any?> {
        val r = lockRevision(projectId, revisionId, expectedVersion)
        if ("DRAFT" != r["status"]) {
            throw DomainException(BUDGET_STATE, "초안(DRAFT)만 상신할 수 있습니다: " + r["status"])
        }
        val lines: Int? = jdbc.queryForObject("SELECT count(*) FROM cst.budget_line WHERE revision_id = ?",
            Int::class.javaObjectType, revisionId)
        val rej = BudgetApproval.check("SUBMITTED", lines ?: 0, r["bac_krw"] as BigDecimal?)
        if (rej != null) {
            throw DomainException(CstErrors.INVALID, "실행예산 라인 · BAC 가 비어 있어 상신할 수 없습니다($rej)")
        }
        val by = actor.actorIdOrSystem()
        jdbc.update("""
                UPDATE cst.budget_revision SET status = 'SUBMITTED', submitted_by = ?, submitted_at = now(),
                       updated_at = now(), updated_by = ?, version = version + 1 WHERE id = ?""".trimIndent(), by, by,
            revisionId)
        audit.append("CST", AuditLog.Action.UPDATE, "budget_revision", revisionId, java.util.Map.of("status", "DRAFT"),
            java.util.Map.of("status", "SUBMITTED", "projectId", projectId.toString()))
        return view(revisionId)
    }

    /**
     * 계약 통화 지정(다통화 V0067, 2026-12-03) — 초안(DRAFT)만, If-Match. 외화면 fxDate(없으면 오늘) 이전 마지막 환율로
     * contract_amount_krw = 원통화 금액 × 환율(원 단위 HALF_UP 1회)을 다시 계산하고 원통화 · 환율 행 · 값 · 일자를 남긴다.
     * KRW 면 원통화 칸을 비우고 contract_amount_krw = 금액. 승인된 Baseline 은 바꾸지 않는다(새 판으로).
     */
    @Transactional
    fun setContractCurrency(projectId: UUID, revisionId: UUID?, expectedVersion: Long, currency: String?,
                            amount: java.math.BigDecimal?, fxDate: java.time.LocalDate?,
                            today: java.time.LocalDate): Map<String, Any?> {
        val r = lockRevision(projectId, revisionId, expectedVersion)
        if ("DRAFT" != r["status"]) {
            throw DomainException(BUDGET_STATE, "계약 통화는 초안(DRAFT)에서만 바꿀 수 있습니다: " + r["status"])
        }
        val cur = FxService.currency(currency)
        val orig = FxService.guard { CurrencyRules.normalizeAmount(cur, amount) }
        if (orig.signum() < 0) {
            throw DomainException(FxService.FX_INVALID, "계약 금액은 0 이상")
        }
        val by = actor.actorIdOrSystem()
        val before = jdbc.queryForMap("SELECT contract_currency, contract_amount_krw, contract_amount_orig FROM " +
            "cst.budget_revision WHERE id = ?", revisionId)
        if (cur == CurrencyRules.KRW) {
            jdbc.update("""
                    UPDATE cst.budget_revision SET contract_currency = 'KRW', contract_amount_orig = NULL,
                           contract_fx_rate_id = NULL, contract_fx_rate = NULL, contract_fx_date = NULL,
                           contract_amount_krw = ?, updated_at = now(), updated_by = ?, version = version + 1
                     WHERE id = ?""".trimIndent(), orig, by, revisionId)
        } else {
            val rate = fx.effective(cur, fxDate ?: today)
            jdbc.update("""
                    UPDATE cst.budget_revision SET contract_currency = ?, contract_amount_orig = ?, contract_fx_rate_id = ?,
                           contract_fx_rate = ?, contract_fx_date = ?, contract_amount_krw = ?, updated_at = now(),
                           updated_by = ?, version = version + 1
                     WHERE id = ?""".trimIndent(), cur, orig, rate.id, rate.krwPerUnit, java.sql.Date.valueOf(rate.rateDate!!),
                CurrencyRules.toKrw(orig, rate.krwPerUnit), by, revisionId)
        }
        val after = jdbc.queryForMap("SELECT contract_currency, contract_amount_krw, contract_amount_orig, contract_fx_rate " +
            "FROM cst.budget_revision WHERE id = ?", revisionId)
        audit.append("CST", AuditLog.Action.UPDATE, "budget_revision", revisionId,
            before.mapValues { it.value?.toString() }, after.mapValues { it.value?.toString() })
        return view(revisionId)
    }

    private fun lockRevision(projectId: UUID, revisionId: UUID?, expectedVersion: Long): Map<String, Any?> {
        val rows: List<Map<String, Any?>> = jdbc.queryForList("""
                SELECT project_id, status, version, bac_krw, created_by, updated_by, submitted_by FROM cst.budget_revision
                 WHERE id = ? AND deleted_at IS NULL FOR UPDATE""".trimIndent(), revisionId)
        if (rows.isEmpty() || projectId != rows[0]["project_id"]) {
            throw DomainException(CstErrors.NOT_FOUND, "프로젝트의 실행예산 판이 아닙니다: $revisionId")
        }
        val r = rows[0]
        if ((r["version"] as Number).toLong() != expectedVersion) {
            throw DomainException(CoreErrors.VERSION_MISMATCH, "실행예산이 그새 바뀌었습니다(If-Match 불일치)")
        }
        return r
    }

    /**
     * 실행예산 결재(EXEC · ADMIN · FIN, If-Match) → APPROVED(Baseline 1개, 이전 APPROVED 는 SUPERSEDED) + 감사.
     * CST-01: SUBMITTED 만(DRAFT → 409 CST-409-005), 결재자 ≠ 작성 · 마지막 수정 · 상신자(403 CST-403-002).
     */
    @Transactional
    fun approve(projectId: UUID, revisionId: UUID?, expectedVersion: Long): Map<String, Any?> {
        val r = lockRevision(projectId, revisionId, expectedVersion)
        val lines: Int? = jdbc.queryForObject("SELECT count(*) FROM cst.budget_line WHERE revision_id = ?",
            Int::class.javaObjectType, revisionId)
        val rej = BudgetApproval.check(r["status"] as String?, lines ?: 0, r["bac_krw"] as BigDecimal?)
        if (rej == BudgetApproval.Rejection.NOT_APPROVABLE_STATUS) {
            throw DomainException(BUDGET_STATE, "결재할 수 없는 상태입니다: " + r["status"])
        }
        if (rej != null) {
            throw DomainException(CstErrors.INVALID, "실행예산 라인 · BAC 가 비어 있어 결재할 수 없습니다($rej)")
        }
        val by: UUID = actor.actorIdOrSystem()
        for (col in java.util.List.of("created_by", "updated_by", "submitted_by")) {
            if (by == r[col]) {
                throw DomainException(CstErrors.BUDGET_SAME_APPROVER,
                    "실행예산을 작성 · 수정 · 상신한 사람은 같은 판을 결재할 수 없습니다(maker-checker)")
                    .with("reason", "CST_BUDGET_SOD").with("field", col)
            }
        }
        jdbc.update("""
                UPDATE cst.budget_revision SET status = 'SUPERSEDED', updated_at = now(), updated_by = ?, version = version + 1
                 WHERE project_id = ? AND status = 'APPROVED' AND id <> ?""".trimIndent(), by, projectId, revisionId)
        jdbc.update("""
                UPDATE cst.budget_revision SET status = 'APPROVED', approved_by = ?, approved_at = now(), updated_at = now(),
                       updated_by = ?, version = version + 1 WHERE id = ?""".trimIndent(), by, by, revisionId)
        audit.append("CST", AuditLog.Action.APPROVE, "budget_revision", revisionId, java.util.Map.of("status", r["status"]),
            java.util.Map.of("status", "APPROVED", "projectId", projectId.toString(), "bacKrw", r["bac_krw"]!!.toString()))
        return view(revisionId)
    }

    /**
     * 프로젝트 수익성(원장 기준 실시간) — 계약금액 · BAC(Baseline) · 실적원가(AC) · 원가요소별 · 원천별 · 인·일 · 이익.
     * realCost=false(PM 등 실단가 열람 권한 없음)면 표준단가 기준 금액으로 계산한다(TC-CST-11 마스킹 원칙).
     */
    @Transactional(readOnly = true)
    fun profitability(projectId: UUID?, realCost: Boolean): Map<String, Any?> {
        val p: Map<String, Any?> = jdbc.queryForList("""
                SELECT p.id, p.project_no, br.contract_amount_krw, br.bac_krw, br.rev_no
                  FROM core.project p
                  LEFT JOIN LATERAL (SELECT r.contract_amount_krw, r.bac_krw, r.rev_no FROM cst.budget_revision r
                                      WHERE r.project_id = p.id AND r.status IN ('APPROVED','CLOSED') AND r.deleted_at IS NULL
                                      ORDER BY r.rev_no DESC LIMIT 1) br ON true
                 WHERE p.id = ? AND p.deleted_at IS NULL""".trimIndent(), projectId).stream().findFirst()
            .orElseThrow { DomainException(CstErrors.NOT_FOUND, "프로젝트 없음: $projectId") }
        val col = if (realCost) "amount_krw" else "amount_std_krw"
        val byElement = LinkedHashMap<String, Any?>()
        // 외화환산손익(FX_REVAL, V0073)은 원가가 아니라 AC · 원가요소별 · 원천별 · 마진에서 빼고 fxRevaluationKrw 로 따로 보인다
        jdbc.query("SELECT cost_element::text AS k, sum(" + col + ") AS v FROM cst.cost_ledger_entry WHERE project_id = ? " +
            "AND cost_element::text <> 'FX_REVAL' GROUP BY 1 ORDER BY 1", RowCallbackHandler { rs ->
            byElement[rs.getString("k")] = rs.getBigDecimal("v")
        }, projectId)
        val bySource = LinkedHashMap<String, Any?>()
        jdbc.query("SELECT source_type AS k, sum(" + col + ") AS v FROM cst.cost_ledger_entry WHERE project_id = ? " +
            "AND cost_element::text <> 'FX_REVAL' GROUP BY 1 ORDER BY 1", RowCallbackHandler { rs ->
            bySource[rs.getString("k")] = rs.getBigDecimal("v")
        }, projectId)
        val tot = jdbc.queryForMap("""
                SELECT coalesce(sum(%s), 0) AS ac, coalesce(sum(qty) FILTER (WHERE cost_element = 'LABOR'), 0) AS mandays
                  FROM cst.cost_ledger_entry WHERE project_id = ? AND cost_element::text <> 'FX_REVAL'""".trimIndent().format(col),
            projectId)
        val fxReval: BigDecimal = jdbc.queryForObject("""
                SELECT coalesce(-sum(amount_krw), 0) FROM cst.cost_ledger_entry
                 WHERE project_id = ? AND cost_element::text = 'FX_REVAL'""".trimIndent(), BigDecimal::class.java, projectId)!!
        val contract = p["contract_amount_krw"] as BigDecimal?
        val ac = tot["ac"] as BigDecimal?
        val out = LinkedHashMap<String, Any?>()
        out["projectId"] = projectId
        out["projectNo"] = p["project_no"]
        out["basis"] = if (realCost) "REAL" else "STANDARD"
        out["budgetRevNo"] = p["rev_no"]
        out["contractAmountKrw"] = contract
        out["bacKrw"] = p["bac_krw"]
        out["acKrw"] = ac
        out["byElement"] = byElement
        out["bySource"] = bySource
        out["mandays"] = tot["mandays"]
        out["marginKrw"] = contract?.subtract(ac)
        out["marginPct"] = if (contract == null || contract.signum() == 0) null
        else contract.subtract(ac).multiply(BigDecimal.valueOf(100)).divide(contract, 2, RoundingMode.HALF_UP)
        // V0073 외화환산손익(미실현) 누계 — 이익(+) · 손실(−). 기존 칸은 그대로 두고 칸만 더한다
        out["fxRevaluationKrw"] = fxReval
        out["marginAfterFxKrw"] = contract?.subtract(ac)?.add(fxReval)
        return out
    }

    companion object {
        const val BUDGET_STATE: String = "CST-409-005"
    }
}
