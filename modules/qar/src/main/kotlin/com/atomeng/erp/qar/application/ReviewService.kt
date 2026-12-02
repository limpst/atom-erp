package com.atomeng.erp.qar.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.qar.adapter.out.persistence.QarJdbc
import com.atomeng.erp.qar.domain.QarCodes
import com.atomeng.erp.rpt.api.RptRevisionQuery.RevisionInfo
import java.util.UUID
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 검토 생성 · 조회 (FR-QAR-001 · 002). 보고서당 검토 1건(UNIQUE report_id) — 반려 재제출 · 정정본은 같은 검토의 새 라운드.
 * 워크플로우 정의는 보고서 유형으로 선택(applies_to.reportTypes, 없으면 WF_PSD_STANDARD).
 */
@Service
class ReviewService(private val sup: ReviewSupport, private val assignments: AssignmentService) {

    private val qar: QarJdbc = sup.jdbc()

    @Transactional
    fun create(revisionId: UUID?): Map<String, Any?> {
        val info = sup.revision(revisionId)
        sup.access().requireProject("qar:author:create", info.projectId)
        val existing: List<UUID> = qar.jdbc().queryForList("SELECT id FROM qar.review WHERE report_id = ?", UUID::class.java,
            info.reportId)
        if (existing.isNotEmpty()) {
            throw DomainException(QarCodes.DUPLICATE_REVIEW, "이 보고서의 검토가 이미 있습니다 — 새 라운드로 진행하세요")
                .with("reviewId", existing[0])
        }
        val wf = workflowFor(info.reportType)
        val id = UuidV7.next()
        val by = sup.actorId()
        qar.jdbc().update("""
                INSERT INTO qar.review(id, report_id, project_id, report_type, workflow_def_id, status, current_round,
                                       created_by, updated_by)
                VALUES (?, ?, ?, ?, ?, 'SELF_CHECK', 1, ?, ?)""".trimIndent(), id, info.reportId, info.projectId,
            info.reportType, wf, by, by)
        insertRound(id, 1, info, "CREATE")
        sup.audit().append("QAR", AuditLog.Action.CREATE, "Review", id, null,
            mapOf("reportId" to info.reportId, "revisionId" to revisionId, "status" to "SELF_CHECK"))
        return view(id)
    }

    internal fun insertRound(reviewId: UUID?, roundNo: Int, info: RevisionInfo, openedBy: String) {
        qar.jdbc().update("""
                INSERT INTO qar.review_round(id, review_id, round_no, revision_id, rev_no, opened_by_cmd)
                VALUES (?, ?, ?, ?, ?, ?)""".trimIndent(), UuidV7.next(), reviewId, roundNo, info.revisionId, info.revNo,
            openedBy)
    }

    private fun workflowFor(reportType: String?): UUID? {
        val ids: List<UUID> = qar.jdbc().queryForList("""
                SELECT id FROM qar.workflow_def
                 WHERE status = 'DEPLOYED' AND (applies_to -> 'reportTypes') @> jsonb_build_array(?::text) AND effective_from <= ?
                   AND (effective_to IS NULL OR effective_to > ?) ORDER BY version DESC LIMIT 1""".trimIndent(), UUID::class.java,
            reportType, QarJdbc.d(sup.today()), QarJdbc.d(sup.today()))
        if (ids.isNotEmpty()) {
            return ids[0]
        }
        return qar.jdbc().queryForObject("SELECT id FROM qar.workflow_def WHERE code = 'WF_PSD_STANDARD' " +
            "AND status = 'DEPLOYED' ORDER BY version DESC LIMIT 1", UUID::class.java)
    }

    /** 단계 SLA(시간) — 워크플로우 정의 */
    internal fun slaHours(review: Map<String, Any?>, step: String): Int? =
        qar.jdbc().queryForList("SELECT sla_hours FROM qar.workflow_step_def WHERE workflow_def_id = ? " +
            "AND step_code = ?", Int::class.javaObjectType, review["workflow_def_id"], step).stream().findFirst().orElse(null)

    fun reviewIdOfRound(roundId: UUID?): UUID? = QarJdbc.uuid(sup.round(roundId), "review_id")

    /** 보고서의 검토(보고서당 1건) — 없으면 빈 목록. 범위 검사는 get 과 같다(reviewFor). 웹 보고서 화면용 */
    @Transactional(readOnly = true)
    fun findByReport(reportId: UUID?): List<Map<String, Any?>> {
        val ids: List<UUID> = qar.jdbc().queryForList("SELECT id FROM qar.review WHERE report_id = ?", UUID::class.java,
            reportId)
        return ids.map { get(it) }
    }

    @Transactional(readOnly = true)
    fun get(reviewId: UUID?): Map<String, Any?> {
        sup.reviewFor(reviewId, "qar:review:read", false)
        return view(reviewId)
    }

    internal fun view(reviewId: UUID?): Map<String, Any?> {
        val r = qar.get("review", reviewId)
        val v = mutableMapOf<String, Any?>()
        v["id"] = reviewId
        v["reportId"] = r["report_id"]
        v["projectId"] = r["project_id"]
        v["reportType"] = r["report_type"]
        v["workflow"] = qar.jdbc().queryForObject("SELECT code || ' v' || version FROM qar.workflow_def WHERE id = ?",
            String::class.java, r["workflow_def_id"])
        v["status"] = r["status"]
        v["currentRound"] = r["current_round"]
        v["approvedAt"] = QarJdbc.instant(r["approved_at"])
        v["approvedBy"] = r["approved_by"]
        v["version"] = QarJdbc.version(r)
        val rounds = mutableListOf<Map<String, Any?>>()
        for (x in qar.jdbc().queryForList("SELECT * FROM qar.review_round WHERE review_id = ? ORDER BY round_no", reviewId)) {
            val m = mutableMapOf<String, Any?>()
            m["id"] = x["id"]
            m["roundNo"] = x["round_no"]
            m["revisionId"] = x["revision_id"]
            m["revNo"] = x["rev_no"]
            m["openedBy"] = x["opened_by_cmd"]
            m["pdfSha256"] = QarJdbc.str(x, "pdf_sha256")
            m["contentHash"] = QarJdbc.str(x, "content_hash")
            m["ruleVersions"] = QarJdbc.tree(x["rule_versions"])
            m["submittedAt"] = QarJdbc.instant(x["submitted_at"])
            m["submittedBy"] = x["submitted_by"]
            m["aiStatus"] = x["ai_status"]
            m["aiSkipReason"] = x["ai_skip_reason"]
            m["aiBadge"] = if ("SKIPPED" == x["ai_status"]) "AI 검토 미수행" else null
            m["outcome"] = x["outcome"]
            m["rejectSummary"] = x["reject_summary"]
            m["closedAt"] = QarJdbc.instant(x["closed_at"])
            m["assignments"] = assignments.assignments(QarJdbc.uuid(x, "id"))
            rounds.add(m)
        }
        v["rounds"] = rounds
        v["round"] = if (rounds.isEmpty()) null else rounds[rounds.size - 1]
        return v
    }
}
