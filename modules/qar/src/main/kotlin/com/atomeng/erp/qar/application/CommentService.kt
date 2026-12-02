package com.atomeng.erp.qar.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.identity.Role
import com.atomeng.erp.qar.adapter.out.persistence.QarJdbc
import com.atomeng.erp.qar.domain.CommentStatus
import com.atomeng.erp.qar.domain.CommentStatus.ReplyAction
import com.atomeng.erp.qar.domain.QarCodes
import com.atomeng.erp.qar.domain.ReviewStatus
import com.atomeng.erp.qar.domain.anchor.AnchorResolver
import com.atomeng.common.core.text.isBlankJava
import com.atomeng.common.core.text.stripJava
import com.atomeng.erp.rpt.api.RptRevisionQuery.AnchorSet
import com.atomeng.erp.rpt.api.RptRevisionQuery.Block
import com.atomeng.erp.rpt.api.RptRevisionQuery.RevisionContent
import java.util.Optional
import java.util.UUID
import java.util.regex.Pattern
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 앵커 코멘트 · 스레드 (FR-QAR-004 · 005 · 012, A6 코멘트 상태, BR-QAR-004, TC-QAR-014).
 * - 앵커: TEXT_RANGE 는 라운드 고정 리비전의 블록 원문과 [start, end) · quote 가 일치해야 하고, 그 리비전에
 *   anchors.json 이 있으면 블록 앵커가 있어야 한다. anchors.json 이 없는 리비전(렌더 전)은 SECTION 앵커로 폴백
 * - 답변 · 해결 요청은 보고서 작성 측, 해결 확인 · 재오픈 · 철회는 코멘트 작성자(QA)만(QAR_ONLY_COMMENT_AUTHOR)
 * - 답변(comment_reply)은 append-only(DB 트리거, TC-QAR-013)
 * - 재제출 시 미해결 코멘트를 새 라운드로 이월(origin_round_no 유지) + 앵커 재매핑(OK · REMAPPED · LOST)
 */
@Service
class CommentService(private val sup: ReviewSupport) {

    @JvmRecord
    data class NewComment(val severity: String?, val issueCode: String?, val anchor: Map<String, Any?>?, val body: String?)

    private val qar: QarJdbc = sup.jdbc()

    @Transactional
    fun create(roundId: UUID?, c: NewComment): Map<String, Any?> {
        val round = sup.round(roundId)
        val review = sup.reviewFor(QarJdbc.uuid(round, "review_id"), "qar:remark:create", true)
        val st = QarJdbc.enumOf<ReviewStatus>(review, "status")
        if (QarJdbc.integer(review, "current_round") != QarJdbc.integer(round, "round_no") ||
            !(st == ReviewStatus.QA_REVIEWING || st == ReviewStatus.PENDING_APPROVAL)) {
            throw DomainException(QarCodes.STATE, "코멘트는 현재 라운드의 QA 검토 · 승인 단계에서만 남깁니다: $st")
        }
        return insert(round, c, sup.actorId(), null)
    }

    /** 코멘트 저장(검증된 앵커) — AI 제안 채택도 이 경로 */
    internal fun insert(round: Map<String, Any?>, c: NewComment, author: UUID?, aiFindingId: UUID?): Map<String, Any?> {
        if (c.severity == null || !SEVERITIES.contains(c.severity)) {
            throw DomainException(QarCodes.INVALID, "severity 는 CRITICAL · MAJOR · MINOR · INFO")
        }
        if (c.issueCode == null || !ISSUE_CODE.matcher(c.issueCode).matches()) {
            throw DomainException(QarCodes.INVALID, "issueCode 형식(QI-XXX) 오류")
        }
        if (c.body == null || c.body.isBlankJava()) {
            throw DomainException(QarCodes.INVALID, "코멘트 본문이 필요합니다")
        }
        val revisionId = QarJdbc.uuid(round, "revision_id")
        val anchor = resolveAnchor(revisionId, c.anchor)
        val id = UuidV7.next()
        qar.jdbc().update("""
                INSERT INTO qar.review_comment(id, round_id, origin_round_no, author_id, severity, issue_code, anchor,
                                               anchor_status, body, status, ai_finding_id, created_by, updated_by)
                VALUES (?, ?, ?, ?, ?, ?, ?::jsonb, 'OK', ?, 'OPEN', ?, ?, ?)""".trimIndent(), id, round["id"],
            round["round_no"], author, c.severity, c.issueCode, QarJdbc.json(anchor), c.body.stripJava(),
            aiFindingId, author, author)
        sup.audit().append("QAR", AuditLog.Action.CREATE, "ReviewComment", id, null,
            mapOf("severity" to c.severity, "issueCode" to c.issueCode, "anchorType" to anchor["type"]))
        return view(qar.get("review_comment", id))
    }

    /** 앵커 검증 · 폴백 (TC-QAR-014) */
    fun resolveAnchor(revisionId: UUID?, `in`: Map<String, Any?>?): Map<String, Any?> {
        if (`in` == null || `in`["type"] == null || !ANCHOR_TYPES.contains(`in`["type"].toString())) {
            throw DomainException(QarCodes.ANCHOR_INVALID, "anchor.type 은 $ANCHOR_TYPES 중 하나")
        }
        if (`in`["revisionId"] != null && revisionId.toString() != `in`["revisionId"].toString()) {
            throw DomainException(QarCodes.ANCHOR_INVALID, "앵커 리비전이 라운드 고정 리비전과 다릅니다")
        }
        val type = `in`["type"].toString()
        val content: RevisionContent = sup.content(revisionId)
        val anchors: Optional<AnchorSet> = sup.anchors(revisionId)
        val out = LinkedHashMap(`in`)
        out["revisionId"] = revisionId
        if ("SECTION" == type) {
            val key = `in`["sectionKey"].toString()
            if (content.sections.none { s -> s.sectionKey.equals(key) }) {
                throw DomainException(QarCodes.ANCHOR_INVALID, "섹션 없음: $key")
            }
            return out
        }
        val blockIdText: String? = `in`["blockId"]?.toString()
        val block: Block = (if (blockIdText == null) null else content.sections.asSequence()
            .flatMap { s -> s.blocks.asSequence() }.firstOrNull { b -> b.blockId.toString() == blockIdText })
            ?: throw DomainException(QarCodes.ANCHOR_INVALID, "리비전에 없는 blockId: " + `in`["blockId"])
        if (anchors.isEmpty) {
            // anchors.json 없는 리비전 → SECTION 폴백(원래 요청은 requested 로 보존)
            val fb = mutableMapOf<String, Any?>()
            fb["type"] = "SECTION"
            fb["revisionId"] = revisionId
            fb["sectionKey"] = block.sectionKey
            fb["fallback"] = "NO_ANCHORS_JSON"
            fb["requested"] = `in`
            return fb
        }
        // Java 판 a.blockId().equals(..) 는 null 이면 NPE — 같은 NPE 를 위해 !!
        if (anchors.get().anchors.none { a -> a.blockId!! == block.blockId }) {
            throw DomainException(QarCodes.ANCHOR_INVALID, "anchors.json 에 없는 블록: " + block.blockId)
        }
        anchors.get().anchors.firstOrNull { a -> a.blockId!! == block.blockId }
            ?.let { a -> out.putIfAbsent("pdf", mapOf("page" to a.page)) }
        if ("TEXT_RANGE" == type) {
            return AnchorResolver.validateTextRange(out, block).orElseThrow {
                DomainException(QarCodes.ANCHOR_INVALID, "앵커 start/end · quote 가 블록 원문과 일치하지 않습니다")
            }
        }
        out["sectionKey"] = block.sectionKey
        return out
    }

    @Transactional(readOnly = true)
    fun list(roundId: UUID?): List<Map<String, Any?>> {
        val round = sup.round(roundId)
        sup.reviewOfRound(round, "qar:review:read")
        return qar.jdbc().queryForList("SELECT * FROM qar.review_comment WHERE round_id = ? ORDER BY created_at, id",
            roundId).map { view(it) }
    }

    @Transactional
    fun reply(commentId: UUID?, action: ReplyAction, body: String?): Map<String, Any?> {
        val c = qar.lock("review_comment", commentId)
        val round = sup.round(QarJdbc.uuid(c, "round_id"))
        val review = sup.reviewFor(QarJdbc.uuid(round, "review_id"), "qar:thread:create", false)
        // SEC-QAR-04: 이월로 닫힌 지난 라운드 코멘트 · 승인 완료 검토의 코멘트는 상태를 바꿀 수 없다
        if (QarJdbc.enumOf<ReviewStatus>(review, "status") == ReviewStatus.APPROVED ||
            QarJdbc.integer(review, "current_round") != QarJdbc.integer(round, "round_no")) {
            throw DomainException(QarCodes.COMMENT_STATE, "현재 라운드의 진행 중인 검토 코멘트만 답변 · 상태 변경할 수 있습니다")
        }
        val actor = sup.actorId()
        val isCommentAuthor = actor == QarJdbc.uuid(c, "author_id")
        if (CommentStatus.commentAuthorOnly(action)) {
            if (!isCommentAuthor) {
                throw DomainException(QarCodes.ONLY_COMMENT_AUTHOR, "코멘트 작성자만 할 수 있습니다: $action")
                    .with("reason", "QAR_ONLY_COMMENT_AUTHOR")
            }
        } else if (isCommentAuthor || (sup.access().has(Role.QA) && !sup.access().has(Role.PM) &&
                !sup.access().has(Role.ENG))) {
            throw DomainException(QarCodes.NOT_AUTHOR_SIDE, "답변 · 해결 요청은 보고서 작성 측(PM · ENG)만 합니다")
        }
        val from = QarJdbc.enumOf<CommentStatus>(c, "status")
        val to = from.next(action).orElseThrow {
            DomainException(QarCodes.COMMENT_STATE, "코멘트 상태 전이 불가: %s → %s".format(from, action))
        }
        qar.jdbc().update("""
                INSERT INTO qar.comment_reply(id, comment_id, author_id, body, action, from_status, to_status)
                VALUES (?, ?, ?, ?, ?, ?, ?)""".trimIndent(), UuidV7.next(), commentId, actor, body?.stripJava() ?: "",
            action.name, from.name, to.name)
        qar.jdbc().update("""
                UPDATE qar.review_comment SET status = ?, resolved_by = CASE WHEN ? THEN ? ELSE resolved_by END,
                       resolved_at = CASE WHEN ? THEN now() ELSE resolved_at END,
                       version = version + 1, updated_at = now(), updated_by = ? WHERE id = ?""".trimIndent(),
            to.name, to == CommentStatus.RESOLVED, actor, to == CommentStatus.RESOLVED, actor, commentId)
        sup.audit().append("QAR", AuditLog.Action.UPDATE, "ReviewComment", commentId, mapOf("status" to from.name),
            mapOf("status" to to.name, "action" to action.name))
        return view(qar.get("review_comment", commentId))
    }

    /** 효과 CARRY_OVER_OPEN_COMMENTS — 미해결 코멘트를 새 라운드로 복제 + 앵커 재매핑 */
    internal fun carryOver(oldRoundId: UUID?, newRound: Map<String, Any?>): Int {
        val newRevision = QarJdbc.uuid(newRound, "revision_id")
        val content = sup.content(newRevision)
        var n = 0
        for (c in qar.jdbc().queryForList("""
                SELECT * FROM qar.review_comment WHERE round_id = ? AND status NOT IN ('RESOLVED','WITHDRAWN')
                 ORDER BY created_at, id""".trimIndent(), oldRoundId)) {
            val remap = AnchorResolver.remap(QarJdbc.map(c["anchor"])!!, newRevision, content.sections)
            qar.jdbc().update("""
                    INSERT INTO qar.review_comment(id, round_id, origin_round_no, carried_from, author_id, severity,
                                                   issue_code, anchor, anchor_status, body, status, ai_finding_id,
                                                   created_by, updated_by)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?, ?, ?, ?)""".trimIndent(), UuidV7.next(), newRound["id"],
                c["origin_round_no"], c["id"], c["author_id"], c["severity"], c["issue_code"],
                QarJdbc.json(remap.anchor), remap.status.name, c["body"], c["status"],
                c["ai_finding_id"], sup.actorId(), sup.actorId())
            n++
        }
        return n
    }

    /** 미해결 코멘트(심각도별) */
    internal fun open(roundId: UUID?, severities: Set<String>?): List<Map<String, Any?>> {
        val out = mutableListOf<Map<String, Any?>>()
        for (c in qar.jdbc().queryForList("""
                SELECT id, severity, issue_code, body FROM qar.review_comment
                 WHERE round_id = ? AND status NOT IN ('RESOLVED','WITHDRAWN') ORDER BY created_at, id""".trimIndent(),
            roundId)) {
            if (severities == null || severities.contains(QarJdbc.str(c, "severity"))) {
                out.add(c)
            }
        }
        return out
    }

    internal fun view(c: Map<String, Any?>): Map<String, Any?> {
        val v = mutableMapOf<String, Any?>()
        v["id"] = c["id"]
        v["roundId"] = c["round_id"]
        v["originRoundNo"] = c["origin_round_no"]
        v["carriedFrom"] = c["carried_from"]
        v["authorId"] = c["author_id"]
        v["severity"] = c["severity"]
        v["issueCode"] = c["issue_code"]
        v["anchor"] = QarJdbc.tree(c["anchor"])
        v["anchorStatus"] = c["anchor_status"]
        v["body"] = c["body"]
        v["status"] = c["status"]
        v["aiFindingId"] = c["ai_finding_id"]
        v["version"] = QarJdbc.version(c)
        val replies = mutableListOf<Map<String, Any?>>()
        for (r in qar.jdbc().queryForList(
            "SELECT * FROM qar.comment_reply WHERE comment_id = ? ORDER BY created_at, id", c["id"])) {
            val x = mutableMapOf<String, Any?>()
            x["id"] = r["id"]
            x["authorId"] = r["author_id"]
            x["action"] = r["action"]
            x["body"] = r["body"]
            x["from"] = r["from_status"]
            x["to"] = r["to_status"]
            replies.add(x)
        }
        v["replies"] = replies
        return v
    }

    private companion object {
        val SEVERITIES: Set<String> = setOf("CRITICAL", "MAJOR", "MINOR", "INFO")
        val ANCHOR_TYPES: Set<String> = setOf("TEXT_RANGE", "TABLE_CELL", "PHOTO", "DRAWING_PIN", "GRADE",
            "SECTION", "BLOCK")
        val ISSUE_CODE: Pattern = Pattern.compile("^QI-[A-Z]+$")
    }
}
