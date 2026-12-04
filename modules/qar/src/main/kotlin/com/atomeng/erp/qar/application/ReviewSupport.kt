package com.atomeng.erp.qar.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.qar.adapter.out.persistence.QarJdbc
import com.atomeng.erp.qar.domain.QarCodes
import com.atomeng.erp.rpt.api.RptRevisionQuery
import com.atomeng.erp.rpt.api.RptRevisionQuery.AnchorSet
import com.atomeng.erp.rpt.api.RptRevisionQuery.RevisionContent
import com.atomeng.erp.rpt.api.RptRevisionQuery.RevisionInfo
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Optional
import java.util.UUID
import org.springframework.stereotype.Component
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.TransactionDefinition
import org.springframework.transaction.support.TransactionTemplate

/** QAR 공통 — 검토 · 라운드 조회/잠금, RPT 공개 조회, 실행자 · 시계, 독립 트랜잭션 감사(거부 기록) */
@Component
class ReviewSupport(
    private val qar: QarJdbc,
    private val rpt: RptRevisionQuery,
    private val actor: CurrentActor,
    private val clock: Clock,
    private val access: QarAccess,
    private val audit: AuditLog,
    tm: PlatformTransactionManager,
) {

    private val requiresNew: TransactionTemplate = TransactionTemplate(tm).apply {
        propagationBehavior = TransactionDefinition.PROPAGATION_REQUIRES_NEW
    }

    fun jdbc(): QarJdbc = qar

    fun rpt(): RptRevisionQuery = rpt

    fun access(): QarAccess = access

    fun audit(): AuditLog = audit

    fun actorId(): UUID = actor.actorIdOrSystem()

    fun now(): Instant = clock.instant().truncatedTo(ChronoUnit.MICROS)

    fun today(): LocalDate = LocalDate.now(clock.withZone(SEOUL))

    fun clock(): Clock = clock

    fun review(reviewId: UUID?, forUpdate: Boolean): Map<String, Any?> =
        if (forUpdate) qar.lock("review", reviewId) else qar.get("review", reviewId)

    /** 검토 + 프로젝트 범위 확인 */
    fun reviewFor(reviewId: UUID?, permission: String, forUpdate: Boolean): Map<String, Any?> {
        val r = review(reviewId, forUpdate)
        access.requireProject(permission, QarJdbc.uuid(r, "project_id"))
        return r
    }

    fun round(roundId: UUID?): Map<String, Any?> = qar.get("review_round", roundId)

    fun currentRound(review: Map<String, Any?>): Map<String, Any?> =
        qar.jdbc().queryForList("SELECT * FROM qar.review_round WHERE review_id = ? AND round_no = ?",
            review["id"], review["current_round"]).stream().findFirst()
            .orElseThrow { QarJdbc.notFound("review_round", review["id"]) }

    /** 라운드 → 검토(프로젝트 범위 확인) */
    fun reviewOfRound(round: Map<String, Any?>, permission: String): Map<String, Any?> =
        reviewFor(QarJdbc.uuid(round, "review_id"), permission, false)

    // rpt API(Kotlin)는 id 를 non-null 로 받는다. Java 판은 null id 를 그대로 넘겼고 rpt 는 SQL "= NULL" → 행 없음
    // (Optional.empty · 빈 목록)이었다. 아래 도우미가 그 결과를 그대로 재현한다.

    fun revision(revisionId: UUID?): RevisionInfo =
        (if (revisionId == null) Optional.empty() else rpt.revision(revisionId)).orElseThrow {
            DomainException(QarCodes.NOT_FOUND, "RPT 리비전 없음: $revisionId")
        }

    fun content(revisionId: UUID?): RevisionContent =
        (if (revisionId == null) Optional.empty() else rpt.content(revisionId)).orElseThrow {
            DomainException(QarCodes.NOT_FOUND, "RPT 리비전 없음: $revisionId")
        }

    fun anchors(revisionId: UUID?): Optional<AnchorSet> =
        if (revisionId == null) Optional.empty() else rpt.anchors(revisionId)

    fun currentRevision(reportId: UUID?): Optional<RevisionInfo> =
        if (reportId == null) Optional.empty() else rpt.currentRevision(reportId)

    /**
     * 이 라운드 대상 리비전의 섹션 편집 이력자(자동 생성 실행자 포함) — BR-QAR-002 SoD.
     * rpt Editor.editorId 가 nullable 이라 원소도 nullable(Java 판 List<UUID> 도 null 원소를 그대로 담았다).
     */
    fun sectionEditors(revisionId: UUID?): List<UUID?> =
        (if (revisionId == null) listOf() else rpt.sectionEditors(revisionId)).stream()
            .flatMap { s -> s.editors.stream() }.map { it.editorId }.distinct().toList()

    /**
     * actor 가 이 보고서 작성에 참여한 역할(없으면 null) — 보안 검토 2026-10-19 QAR-01 · QAR-04b.
     * AUTHOR(검토 생성자 · RPT 보고서 · 리비전 생성자) · SUBMITTER(어느 라운드든 제출자) · SECTION_EDITOR(라운드 리비전 편집 이력,
     * 자동 생성 실행자 포함) · GRADE_DECIDER(등급 확정자, includeGradeDecider 일 때만).
     */
    fun authorRole(review: Map<String, Any?>, round: Map<String, Any?>, actor: UUID, includeGradeDecider: Boolean): String? {
        if (actor == QarJdbc.uuid(review, "created_by")) {
            return "AUTHOR"
        }
        for (s in qar.jdbc().queryForList("SELECT submitted_by FROM qar.review_round WHERE review_id = ? " +
            "AND submitted_by IS NOT NULL", UUID::class.java, review["id"])) {
            if (actor == s) {
                return "SUBMITTER"
            }
        }
        val revisionId = QarJdbc.uuid(round, "revision_id")
        if (sectionEditors(revisionId).contains(actor)) {
            return "SECTION_EDITOR"
        }
        val who: RptRevisionQuery.Authorship? =
            (if (revisionId == null) Optional.empty() else rpt.authorship(revisionId)).orElse(null)
        if (who != null) {
            if (actor == who.reportCreatedBy || actor == who.revisionCreatedBy) {
                return "AUTHOR"
            }
            if (includeGradeDecider && actor == who.gradeDecidedBy) {
                return "GRADE_DECIDER"
            }
        }
        return null
    }

    /** 요청이 실패(롤백)해도 남겨야 하는 감사 기록 — 별도 트랜잭션(TC-QAR-002 SoD 위반 기록) */
    fun auditIndependently(action: AuditLog.Action, targetType: String, targetId: UUID?, before: Any?, after: Any?) {
        requiresNew.executeWithoutResult { _ -> audit.append("QAR", action, targetType, targetId, before, after) }
    }

    companion object {
        @JvmField
        val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")
    }
}
