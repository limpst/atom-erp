package com.atomeng.erp.qar.application

import com.atomeng.common.core.error.DomainException
import com.atomeng.common.identity.AtomAuthentication
import java.util.UUID
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Service

/**
 * 웹 "내 할 일" — 나에게 배정된 열린 QAR 검토 단계(QA 검토 · 동료 검토 · 최종 승인), 읽기 전용.
 * 실패하는 쪽으로 닫힘: 배정 대상 = 호출자(직원 ID 없으면 빈 목록) · 끝나지 않은 배정 · 진행 중 검토만, 그리고 행마다
 * 단건 조회와 같은 범위 검사(qar:review:read — PROJECT 범위면 투입 프로젝트)를 통과한 것만 준다.
 */
@Service
class ReviewInboxService(private val jdbc: JdbcTemplate, private val access: QarAccess) {

    fun myAssignments(): List<Map<String, Any?>> {
        val me: UUID = AtomAuthentication.currentPrincipal().map { it.employeeId }.orElse(null) ?: return listOf()
        val out = mutableListOf<Map<String, Any?>>()
        for (r in jdbc.queryForList("""
                SELECT a.id AS "assignmentId", a.step_code AS "stepCode", a.due_at AS "dueAt", a.created_at AS "assignedAt",
                       r.id AS "reviewId", r.report_id AS "reportId", r.project_id AS "projectId",
                       r.report_type AS "reportType", r.status, rr.round_no AS "roundNo", rr.rev_no AS "revNo"
                  FROM qar.review_assignment a
                  JOIN qar.review_round rr ON rr.id = a.round_id
                  JOIN qar.review r ON r.id = rr.review_id
                 WHERE a.assignee_id = ? AND a.completed_at IS NULL AND rr.closed_at IS NULL
                   AND r.deleted_at IS NULL AND r.status NOT IN ('APPROVED', 'REJECTED')
                 ORDER BY a.due_at NULLS LAST, a.created_at""".trimIndent(), me)) {
            try {
                access.requireProject("qar:review:read", r["projectId"] as UUID?)
                out.add(r)
            } catch (e: DomainException) {
                // 범위 밖 — 보여 주지 않는다
            }
        }
        return out
    }

    /**
     * 내가 결정할 AI 지적(2026-12-04 묶음 W) — 현재 라운드 QA 담당(QA_REVIEW 활성 배정)이고 검토가 QA_REVIEWING 인 라운드마다
     * 미결정(decision 없음) · 가드 통과 지적 수. [AiReviewService.decide] 가 받는 조건과 같다(그 밖은 결정 불가라 보이지 않는다).
     * 행마다 qar:suggestion:decide 범위 검사.
     */
    fun myAiDecisions(): List<Map<String, Any?>> {
        val me: UUID = AtomAuthentication.currentPrincipal().map { it.employeeId }.orElse(null) ?: return listOf()
        val out = mutableListOf<Map<String, Any?>>()
        for (r in jdbc.queryForList("""
                SELECT rr.id AS "roundId", r.id AS "reviewId", r.report_id AS "reportId", r.project_id AS "projectId",
                       r.report_type AS "reportType", rr.round_no AS "roundNo", rr.rev_no AS "revNo", a.due_at AS "dueAt",
                       count(f.id) AS "open", min(f.created_at) AS "since"
                  FROM qar.review_assignment a
                  JOIN qar.review_round rr ON rr.id = a.round_id
                  JOIN qar.review r ON r.id = rr.review_id AND r.current_round = rr.round_no
                  JOIN qar.ai_finding f ON f.round_id = rr.id AND f.guard_passed AND f.decision IS NULL
                 WHERE a.assignee_id = ? AND a.step_code = 'QA_REVIEW' AND a.completed_at IS NULL
                   AND r.deleted_at IS NULL AND r.status = 'QA_REVIEWING'
                 GROUP BY rr.id, r.id, a.due_at
                 ORDER BY min(f.created_at), rr.id""".trimIndent(), me)) {
            try {
                access.requireProject("qar:suggestion:decide", r["projectId"] as UUID?)
                out.add(r)
            } catch (e: DomainException) {
                // 범위 밖 — 보여 주지 않는다
            }
        }
        return out
    }
}
