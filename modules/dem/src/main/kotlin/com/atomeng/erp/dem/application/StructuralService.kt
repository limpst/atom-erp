@file:Suppress("PLATFORM_CLASS_MAPPED_TO_KOTLIN") // java.util.Map.of/List.of — Java 와 같은 불변 · null 거부 의미 유지

package com.atomeng.erp.dem.application

import com.atomeng.common.core.text.isBlankJava
import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.erp.dem.adapter.out.persistence.DemJdbc
import com.atomeng.erp.dem.api.DemEvents
import com.atomeng.erp.dem.domain.DemStates.CommentStatus
import com.atomeng.erp.dem.domain.DemStates.RevisionStatus
import com.atomeng.erp.dem.domain.RevCode
import java.sql.Timestamp
import java.time.Clock
import java.time.LocalDate
import java.util.UUID
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 도서 · 리비전 · 해석모델 · Transmittal · 검토의견서 (FR-DEM-012·013·014, BR-DEM-008·009, A6.2 · A6.3,
 * 10-IMPL Step 11·12, TC-DEM-007·008·013).
 * - 리비전 채번: 내부 A → B … (생성 시), 발행 0 → 1 …(Transmittal 발행 시 issued_rev)
 * - 발행(ISSUED)된 리비전은 DB 트리거가 status → SUPERSEDED 외 모든 변경 · 삭제를 거부(BR-DEM-008) — 서비스도 409 선검사
 * - FOR_CONSTRUCTION 발행은 해당 도서들의 미결 의견(OPEN · RESPONDED · REJECTED) 0건일 때만(BR-DEM-009)
 * - 발행 트랜잭션: 이전 ISSUED → SUPERSEDED → 새 리비전 ISSUED → 참조 해석모델 freeze → `dem.revision.issued`
 * - QAR 워크플로우 대신 PM 내부 승인(10-IMPL 0.3 대안: "DEM 내부 단순 승인 플래그")
 * - 보안 검토 2026-10-19 DEM-02: 모든 쓰기 · 읽기는 도서 · 리비전 · 의견 → 업무 패키지 → 프로젝트 범위 검사(DemAccess)
 * - DEM-03(c): 승인자 ≠ 리비전 작성자 · 검토 요청자 · 파일 교체자(403 DEM-403-003)
 * - DEM-03(d): 의견 수용(ACCEPTED) · 종결(CLOSED)은 의견 작성자 또는 검토자(dem:revision:approve 보유)만,
 *   리비전 작성자 · 파일 교체자는 불가(403 DEM-403-004)
 */
@Service
class StructuralService(
    private val dem: DemJdbc,
    private val outbox: OutboxPublisher,
    private val audit: AuditLog,
    private val actor: CurrentActor,
    private val clock: Clock,
    private val access: DemAccess,
) {

    @JvmRecord
    data class NewRevision(val fileAttachmentId: UUID?, val changeSummary: String?, val modelVersionId: UUID?,
                           val dependsOn: List<UUID>?)

    @JvmRecord
    data class ModelVersion(val software: String?, val fileAttachmentId: UUID?, val loadCombinations: Map<String, Any?>?,
                            val designCode: String?, val changeSummary: String?)

    @JvmRecord
    data class Issue(val workPackageId: UUID?, val purpose: String?, val revisionIds: List<UUID>?,
                     val recipientClientId: UUID?, val recipientName: String?)

    @JvmRecord
    data class NewComment(val commentNo: String?, val source: String?, val severity: String?, val body: String?,
                          val markup: Map<String, Any?>?)

    // ------------------------------------------------------------------ 도서 · 리비전

    @Transactional
    fun createDocument(wpId: UUID, docNo: String?, title: String?, discipline: String?, input: Boolean):
        MutableMap<String, Any?> {
        dem.one("업무 패키지", "SELECT id FROM dem.work_package WHERE id = ? AND deleted_at IS NULL", wpId)
        access.requirePackage("dem:revision:write", wpId, false)
        val dup = dem.jdbc().queryForObject("SELECT count(*) FROM dem.document WHERE work_package_id = ? AND doc_no = ?",
            Int::class.javaObjectType, wpId, docNo)
        if (dup != null && dup > 0) {
            throw DomainException(DemErrors.INVALID, "같은 도서번호가 이미 있습니다: $docNo")
        }
        val id = UuidV7.next()
        dem.jdbc().update("""
                INSERT INTO dem.document(id, work_package_id, doc_no, title, discipline, is_input, created_by)
                VALUES (?, ?, ?, ?, ?, ?, ?)""".trimIndent(), id, wpId, docNo, title, discipline ?: "STR", input,
            actor.actorIdOrSystem())
        return document(id)
    }

    /** GET /documents/{id} — DEM-02 범위 검사 후 조회 */
    @Transactional(readOnly = true)
    fun readDocument(documentId: UUID): MutableMap<String, Any?> {
        access.requireDocument("dem:revision:read", documentId)
        return document(documentId)
    }

    fun document(documentId: UUID?): MutableMap<String, Any?> {
        val d = dem.one("도서", "SELECT id, work_package_id, doc_no, title, discipline, is_input FROM dem.document " +
            "WHERE id = ?", documentId)
        val m = mutableMapOf<String, Any?>()
        m["id"] = d["id"]
        m["workPackageId"] = d["work_package_id"]
        m["docNo"] = d["doc_no"]
        m["title"] = d["title"]
        m["discipline"] = d["discipline"]
        m["isInput"] = d["is_input"]
        m["revisions"] = dem.jdbc().queryForList("SELECT id FROM dem.document_revision WHERE document_id = ? " +
            "ORDER BY created_at, id", UUID::class.java, documentId).stream().map { id -> revision(id) }.toList()
        m["unresolvedComments"] = unresolvedCount(java.util.List.of(documentId))
        return m
    }

    @Transactional
    fun createRevision(documentId: UUID, r: NewRevision): MutableMap<String, Any?> {
        val doc = dem.one("도서", "SELECT id, work_package_id FROM dem.document WHERE id = ? FOR UPDATE", documentId)
        access.requirePackage("dem:revision:write", doc["work_package_id"] as UUID?, false)
        if (r.modelVersionId != null) {
            val ok = dem.jdbc().queryForObject("SELECT count(*) FROM dem.analysis_model_version WHERE id = ? " +
                "AND work_package_id = ?", Int::class.javaObjectType, r.modelVersionId, doc["work_package_id"])
            if (ok == null || ok == 0) {
                throw DomainException(DemErrors.INVALID, "같은 업무 패키지의 해석모델 버전이 아닙니다: ${r.modelVersionId}")
            }
        }
        val last = dem.jdbc().queryForList("SELECT rev_code FROM dem.document_revision WHERE document_id = ?",
            String::class.java, documentId).stream().max { a, b -> RevCode.compareInternal(a, b) }.orElse(null)
        val id = UuidV7.next()
        dem.jdbc().update("""
                INSERT INTO dem.document_revision(id, document_id, rev_code, file_attachment_id, model_version_id,
                                                  change_summary, depends_on, created_by)
                VALUES (?, ?, ?, ?, ?, ?, ?::uuid[], ?)""".trimIndent(), id, documentId, RevCode.nextInternal(last),
            r.fileAttachmentId, r.modelVersionId, r.changeSummary,
            if (r.dependsOn == null) null else DemJdbc.uuidArray(r.dependsOn), actor.actorIdOrSystem())
        return revision(id)
    }

    fun revision(revisionId: UUID?): MutableMap<String, Any?> {
        val r = dem.one("리비전", """
                SELECT r.id, r.document_id, d.doc_no, r.rev_code, r.issued_rev, r.status, r.file_attachment_id,
                       r.model_version_id, r.change_summary, r.needs_recheck, r.approved_by, r.transmittal_id, r.issued_at,
                       r.created_by, r.review_requested_by, r.file_replaced_by
                  FROM dem.document_revision r JOIN dem.document d ON d.id = r.document_id WHERE r.id = ?""".trimIndent(),
            revisionId)
        val m = mutableMapOf<String, Any?>()
        m["id"] = r["id"]
        m["documentId"] = r["document_id"]
        m["docNo"] = r["doc_no"]
        m["revCode"] = r["rev_code"]
        m["issuedRev"] = r["issued_rev"]
        m["status"] = r["status"]
        m["fileAttachmentId"] = r["file_attachment_id"]
        m["modelVersionId"] = r["model_version_id"]
        m["changeSummary"] = r["change_summary"]
        m["needsRecheck"] = r["needs_recheck"]
        m["approvedBy"] = r["approved_by"]
        m["createdBy"] = r["created_by"]
        m["reviewRequestedBy"] = r["review_requested_by"]
        m["fileReplacedBy"] = r["file_replaced_by"]
        m["transmittalId"] = r["transmittal_id"]
        m["issuedAt"] = DemJdbc.inst(r["issued_at"])
        return m
    }

    private fun lockRevision(revisionId: UUID?): MutableMap<String, Any?> =
        dem.one("리비전", "SELECT id, document_id, status, model_version_id, created_by, review_requested_by, " +
            "file_replaced_by FROM dem.document_revision WHERE id = ? FOR UPDATE", revisionId)

    /** WIP · 검토 중 · 승인 리비전의 파일 교체(승인본이면 다시 WIP). 발행본은 409 DEM_IMMUTABLE(TC-DEM-008) */
    @Transactional
    fun replaceFile(revisionId: UUID, fileAttachmentId: UUID?, changeSummary: String?): MutableMap<String, Any?> {
        access.requireRevision("dem:revision:write", revisionId)
        val r = lockRevision(revisionId)
        val st = RevisionStatus.valueOf(r["status"] as String)
        if (st.published()) {
            throw immutable(revisionId)
        }
        dem.jdbc().update("""
                UPDATE dem.document_revision SET file_attachment_id = ?, change_summary = coalesce(?, change_summary),
                       status = 'WIP', approved_by = NULL, approved_at = NULL, file_replaced_by = ? WHERE id = ?""".trimIndent(),
            fileAttachmentId, changeSummary, actor.actorIdOrSystem(), revisionId)
        return revision(revisionId)
    }

    /** A6.2 내부 흐름: request-review(WIP→INTERNAL_REVIEW) · approve(→APPROVED, PM) · reject(→WIP) */
    @Transactional
    fun move(revisionId: UUID, command: String): MutableMap<String, Any?> {
        access.requireRevision(if ("request-review" == command) "dem:revision:write" else "dem:revision:approve",
            revisionId)
        val r = lockRevision(revisionId)
        val from = RevisionStatus.valueOf(r["status"] as String)
        val to = when (command) {
            "request-review" -> RevisionStatus.INTERNAL_REVIEW
            "approve" -> RevisionStatus.APPROVED
            "reject" -> RevisionStatus.WIP
            else -> throw DomainException(DemErrors.INVALID, "알 수 없는 명령: $command")
        }
        if (from.published()) {
            throw immutable(revisionId)
        }
        from.assertCanMoveTo(to)
        val approve = to == RevisionStatus.APPROVED
        val by = actor.actorIdOrSystem()
        if (approve && revisionAuthors(r).contains(by)) {   // DEM-03(c)
            throw DomainException(DemErrors.SOD_VIOLATION,
                "리비전 작성자 · 검토 요청자 · 파일 교체자는 그 리비전을 승인할 수 없습니다")
                .with("reason", "DEM_SOD_VIOLATION")
        }
        dem.jdbc().update("UPDATE dem.document_revision SET status = ?, approved_by = ?, approved_at = ? WHERE id = ?",
            to.name, if (approve) by else null, if (approve) Timestamp.from(clock.instant()) else null, revisionId)
        if (to == RevisionStatus.INTERNAL_REVIEW) {
            dem.jdbc().update("UPDATE dem.document_revision SET review_requested_by = ?, review_requested_at = ? " +
                "WHERE id = ?", by, Timestamp.from(clock.instant()), revisionId)
        }
        audit.append("DEM", if (approve) AuditLog.Action.APPROVE else AuditLog.Action.UPDATE, "document-revision",
            revisionId, java.util.Map.of("status", from.name), java.util.Map.of("status", to.name))
        return revision(revisionId)
    }

    // ------------------------------------------------------------------ 해석모델 버전 (FR-DEM-012)

    @Transactional
    fun createModelVersion(wpId: UUID, v: ModelVersion): MutableMap<String, Any?> {
        dem.one("업무 패키지", "SELECT id FROM dem.work_package WHERE id = ? AND deleted_at IS NULL FOR UPDATE", wpId)
        access.requirePackage("dem:revision:write", wpId, false)
        val next = dem.jdbc().queryForObject("SELECT coalesce(max(version_no), 0) + 1 FROM dem.analysis_model_version " +
            "WHERE work_package_id = ?", Int::class.javaObjectType, wpId)
        val id = UuidV7.next()
        dem.jdbc().update("""
                INSERT INTO dem.analysis_model_version(id, work_package_id, version_no, software, file_attachment_id,
                                                       load_combinations, design_code, change_summary, created_by)
                VALUES (?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?)""".trimIndent(), id, wpId, next, v.software,
            v.fileAttachmentId, dem.json(v.loadCombinations), v.designCode, v.changeSummary, actor.actorIdOrSystem())
        val m = mutableMapOf<String, Any?>()
        m["id"] = id
        m["workPackageId"] = wpId
        m["versionNo"] = next
        m["software"] = v.software
        m["frozen"] = false
        return m
    }

    // ------------------------------------------------------------------ Transmittal (B5.3)

    @Transactional
    fun issue(c: Issue): MutableMap<String, Any?> {
        if (c.revisionIds == null || c.revisionIds.isEmpty()) {
            throw DomainException(DemErrors.INVALID, "발행할 리비전이 없습니다")
        }
        dem.one("업무 패키지", "SELECT id FROM dem.work_package WHERE id = ? AND deleted_at IS NULL", c.workPackageId)
        access.requirePackage("dem:transmittal:issue", c.workPackageId, false)
        val ids = c.revisionIds.stream().distinct().sorted().toList()
        val revs = dem.jdbc().queryForList("""
                SELECT r.id, r.document_id, r.rev_code, r.status, r.model_version_id, d.doc_no, d.work_package_id
                  FROM dem.document_revision r JOIN dem.document d ON d.id = r.document_id
                 WHERE r.id = ANY(?::uuid[]) ORDER BY r.id FOR UPDATE OF r""".trimIndent(), DemJdbc.uuidArray(ids))
        if (revs.size != ids.size) {
            throw DomainException(DemErrors.NOT_FOUND, "리비전 없음(요청 %d, 존재 %d)".format(ids.size, revs.size))
        }
        val docs = hashSetOf<UUID?>()
        for (r in revs) {
            if (c.workPackageId!! != r["work_package_id"]) {
                throw DomainException(DemErrors.INVALID, "다른 업무 패키지의 리비전: ${r["id"]}")
            }
            if (!docs.add(r["document_id"] as UUID?)) {
                throw DomainException(DemErrors.INVALID, "한 Transmittal 에 같은 도서의 리비전은 1개만: ${r["doc_no"]}")
            }
            val st = RevisionStatus.valueOf(r["status"] as String)
            if (st != RevisionStatus.APPROVED) {
                throw DomainException(DemErrors.INVALID_TRANSITION,
                    "PM 승인(APPROVED)된 리비전만 발행할 수 있습니다: %s Rev.%s (%s)".format(r["doc_no"],
                        r["rev_code"], st)).with("reason", "DEM_REVISION_NOT_APPROVED")
            }
        }
        if ("FOR_CONSTRUCTION" == c.purpose) {   // BR-DEM-009
            val open = unresolved(ArrayList<UUID?>(docs))
            if (!open.isEmpty()) {
                val byStatus = mutableMapOf<String, Long>()
                open.forEach { o -> byStatus.merge(o["status"] as String, 1L) { x, y -> x + y } }
                throw DomainException(DemErrors.OPEN_COMMENTS_EXIST,
                    "미결 검토의견 %d건(OPEN · RESPONDED · REJECTED)이 있어 최종 발행(FOR_CONSTRUCTION)할 수 없습니다"
                        .format(open.size))
                    .with("reason", "DEM_OPEN_COMMENTS_EXIST").with("openCount", open.size)
                    .with("byStatus", byStatus).with("commentIds", open.stream().map { o -> o["id"] }.toList())
            }
        }
        val by = actor.actorIdOrSystem()
        val now = clock.instant()
        val trId = UuidV7.next()
        val trNo = dem.nextCode("TR", LocalDate.ofInstant(now, DemProjectService.SEOUL).year)
        dem.jdbc().update("""
                INSERT INTO dem.transmittal(id, work_package_id, transmittal_no, purpose, recipient_client_id,
                                            recipient_name, issued_at, issued_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)""".trimIndent(), trId, c.workPackageId, trNo, c.purpose,
            c.recipientClientId, c.recipientName, Timestamp.from(now), by)
        val issued = mutableListOf<DemEvents.IssuedRevision>()
        for (r in revs) {
            val revId = r["id"] as UUID?
            val docId = r["document_id"] as UUID?
            // 이전 발행본 → SUPERSEDED (트리거: status 외 컬럼 변경 금지 — status 만 바꾼다)
            dem.jdbc().update("UPDATE dem.document_revision SET status = 'SUPERSEDED' WHERE document_id = ? " +
                "AND status = 'ISSUED'", docId)
            val lastIssued = dem.jdbc().queryForList("""
                    SELECT issued_rev FROM dem.document_revision WHERE document_id = ? AND issued_rev IS NOT NULL
                     ORDER BY issued_rev::int DESC LIMIT 1""".trimIndent(), String::class.java, docId).stream().findFirst()
            val issuedRev = RevCode.nextIssued(lastIssued)
            dem.jdbc().update("""
                    UPDATE dem.document_revision SET status = 'ISSUED', issued_rev = ?, issued_at = ?, transmittal_id = ?
                     WHERE id = ?""".trimIndent(), issuedRev, Timestamp.from(now), trId, revId)
            if (r["model_version_id"] != null) {
                dem.jdbc().update("UPDATE dem.analysis_model_version SET frozen = true WHERE id = ? AND NOT frozen",
                    r["model_version_id"])
            }
            dem.jdbc().update("INSERT INTO dem.transmittal_item(transmittal_id, revision_id) VALUES (?, ?)", trId, revId)
            issued.add(DemEvents.IssuedRevision(revId, r["doc_no"] as String?, r["rev_code"] as String?, issuedRev))
        }
        outbox.publish(DemEvents.RevisionIssued(trId, trNo, c.workPackageId, c.purpose, issued))
        audit.append("DEM", AuditLog.Action.APPROVE, "transmittal", trId, null,
            java.util.Map.of("transmittalNo", trNo, "purpose", c.purpose, "revisions", ids))
        val m = mutableMapOf<String, Any?>()
        m["id"] = trId
        m["transmittalNo"] = trNo
        m["purpose"] = c.purpose
        m["issuedAt"] = now
        m["revisions"] = issued
        return m
    }

    // ------------------------------------------------------------------ 검토의견 (A6.3, BR-DEM-009)

    /** 도서들(모든 리비전)의 미결 의견 — OPEN · RESPONDED · REJECTED */
    internal fun unresolved(documentIds: List<UUID?>): List<MutableMap<String, Any?>> =
        dem.jdbc().queryForList("""
                SELECT c.id, c.status FROM dem.review_comment c JOIN dem.document_revision r ON r.id = c.revision_id
                 WHERE r.document_id = ANY(?::uuid[]) AND c.status IN ('OPEN','RESPONDED','REJECTED')
                 ORDER BY c.id""".trimIndent(), DemJdbc.uuidArray(documentIds))

    internal fun unresolvedCount(documentIds: List<UUID?>): Int = unresolved(documentIds).size

    @Transactional
    fun addComment(revisionId: UUID, c: NewComment): MutableMap<String, Any?> {
        access.requireRevision("dem:comment:write", revisionId)
        val r = lockRevision(revisionId)
        if (RevisionStatus.valueOf(r["status"] as String) == RevisionStatus.SUPERSEDED) {
            throw DomainException(DemErrors.INVALID, "대체(SUPERSEDED)된 리비전에는 의견을 달 수 없습니다")
        }
        var no = c.commentNo
        if (no == null || no.isBlankJava()) {
            val n = dem.jdbc().queryForObject("SELECT count(*) FROM dem.review_comment WHERE revision_id = ?",
                Int::class.javaObjectType, revisionId)
            no = "C-%03d".format((n ?: 0) + 1)
        }
        val id = UuidV7.next()
        dem.jdbc().update("""
                INSERT INTO dem.review_comment(id, revision_id, comment_no, source, severity, body, markup_json, author_id)
                VALUES (?, ?, ?, ?, ?, ?, ?::jsonb, ?)""".trimIndent(), id, revisionId, no, c.source ?: "INTERNAL",
            c.severity ?: "MINOR", c.body, dem.json(c.markup), actor.actorIdOrSystem())
        return comment(id)
    }

    /** 회신 · 상태 변경(A6.3). 회신 기록은 append-only, OPEN → CLOSED(철회)는 사유(body) 필수 */
    @Transactional
    fun reply(commentId: UUID, body: String?, resultingStatus: String?): MutableMap<String, Any?> {
        access.requireComment("dem:comment:write", commentId)
        val c = dem.one("검토의견", "SELECT id, revision_id, status, author_id FROM dem.review_comment WHERE id = ? FOR UPDATE",
            commentId)
        val from = CommentStatus.valueOf(c["status"] as String)
        val to: CommentStatus
        try {
            to = CommentStatus.valueOf(resultingStatus!!)
        } catch (e: IllegalArgumentException) {
            throw DomainException(DemErrors.INVALID, "알 수 없는 의견 상태: $resultingStatus")
        } catch (e: NullPointerException) {
            throw DomainException(DemErrors.INVALID, "알 수 없는 의견 상태: $resultingStatus")
        }
        from.assertCanMoveTo(to)
        if (body == null || body.isBlankJava()) {
            throw DomainException(DemErrors.INVALID, "회신 · 사유 본문 필수")
        }
        val by = actor.actorIdOrSystem()
        if (to == CommentStatus.ACCEPTED || to == CommentStatus.CLOSED) {   // DEM-03(d)
            val rev = dem.one("리비전", "SELECT created_by, review_requested_by, file_replaced_by FROM dem.document_revision " +
                "WHERE id = ?", c["revision_id"])
            val revisionAuthor = revisionAuthors(rev).contains(by)
            val commentAuthor = by == c["author_id"]
            if (revisionAuthor || !(commentAuthor || access.hasPermission("dem:revision:approve"))) {
                throw DomainException(DemErrors.COMMENT_CLOSE_NOT_ALLOWED,
                    "검토의견 수용 · 종결은 의견 작성자 또는 검토자만 할 수 있습니다(리비전 작성자 불가)")
                    .with("reason", "DEM_COMMENT_CLOSE_NOT_ALLOWED")
            }
        }
        dem.jdbc().update("""
                INSERT INTO dem.review_reply(id, comment_id, author_id, body, previous_status, resulting_status)
                VALUES (?, ?, ?, ?, ?, ?)""".trimIndent(), UuidV7.next(), commentId, by, body, from.name, to.name)
        dem.jdbc().update("UPDATE dem.review_comment SET status = ?, updated_at = now(), version = version + 1 WHERE id = ?",
            to.name, commentId)
        if (to == CommentStatus.CLOSED) {
            outbox.publish(DemEvents.CommentClosed(commentId, c["revision_id"] as UUID?, from.name))
        }
        return comment(commentId)
    }

    fun comment(commentId: UUID?): MutableMap<String, Any?> {
        val c = dem.one("검토의견", """
                SELECT id, revision_id, comment_no, source, severity, body, status, author_id, version
                  FROM dem.review_comment WHERE id = ?""".trimIndent(), commentId)
        val m = mutableMapOf<String, Any?>()
        m["id"] = c["id"]
        m["revisionId"] = c["revision_id"]
        m["commentNo"] = c["comment_no"]
        m["source"] = c["source"]
        m["severity"] = c["severity"]
        m["body"] = c["body"]
        m["status"] = c["status"]
        m["unresolved"] = CommentStatus.valueOf(c["status"] as String).unresolved()
        m["authorId"] = c["author_id"]
        m["replies"] = dem.jdbc().queryForList("""
                SELECT author_id AS "authorId", body, previous_status AS "previousStatus",
                       resulting_status AS "resultingStatus" FROM dem.review_reply WHERE comment_id = ?
                 ORDER BY created_at, id""".trimIndent(), commentId)
        return m
    }

    @Transactional(readOnly = true)
    fun comments(revisionId: UUID): List<MutableMap<String, Any?>> {
        access.requireRevision("dem:revision:read", revisionId)
        return dem.jdbc().queryForList("SELECT id FROM dem.review_comment WHERE revision_id = ? ORDER BY comment_no",
            UUID::class.java, revisionId).stream().map { id -> comment(id) }.toList()
    }

    companion object {
        @JvmStatic
        internal fun immutable(revisionId: UUID?): DomainException =
            DomainException(DemErrors.IMMUTABLE, "발행된 리비전은 수정 · 삭제할 수 없습니다(BR-DEM-008): $revisionId")
                .with("reason", "DEM_IMMUTABLE")

        /** 리비전 작성 측(작성자 · 검토 요청자 · 파일 교체자) — DEM-03(c)(d) */
        private fun revisionAuthors(r: Map<String, Any?>): Set<UUID> {
            val s = hashSetOf<UUID>()
            for (k in java.util.List.of("created_by", "review_requested_by", "file_replaced_by")) {
                if (r[k] != null) {
                    s.add(r[k] as UUID)
                }
            }
            return s
        }
    }
}
