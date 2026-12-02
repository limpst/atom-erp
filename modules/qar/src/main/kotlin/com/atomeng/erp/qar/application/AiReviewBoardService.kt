package com.atomeng.erp.qar.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.qar.adapter.out.persistence.QarJdbc
import com.atomeng.erp.qar.domain.QarCodes
import com.atomeng.erp.qar.domain.ReviewStatus
import com.atomeng.erp.qar.domain.ai.CitationGuard
import com.atomeng.common.core.text.isBlankJava
import com.fasterxml.jackson.databind.JsonNode
import java.util.UUID
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 보고서 AI 검토 화면 (Notion 설계 차별화 F, V0063) — Flutter "AI 검토 결과" 화면 한 번에 그리기 + 조치 메모 + 다시 검토 요청.
 *  - [board]: 라운드의 보이는 지적(CitationGuard 통과분) + 인용 강조 정보(블록 원문 · 인용 위치 · data 인용 실제값) + 작업 이력 +
 *    가드 거부 건수(사유별, 내용은 비노출 TC-QAR-005) + 요약 + 지금 할 수 있는 동작(canDecide · canNote · canRerun)
 *  - [addNote]: 지적별 조치 메모(append-only)
 *  - [requestRerun]: QA 검토 중 같은 라운드에 AI 작업 추가(QUEUED). 워크플로우 상태는 그대로(AiReviewService.advance 가 걸러 냄)
 * 채택 · 기각 자체는 기존 [AiReviewService.decide] 를 쓴다.
 */
@Service
class AiReviewBoardService(
    private val sup: ReviewSupport,
    private val checklist: ChecklistService,
    private val ai: AiReviewService,
    private val props: QarProperties,
) {

    private val qar: QarJdbc = sup.jdbc()

    @Transactional(readOnly = true)
    fun board(roundId: UUID?): Map<String, Any?> {
        val round = sup.round(roundId)
        val review = sup.reviewOfRound(round, "qar:suggestion:read")
        val blocks = hashMapOf<String, BlockRef>()
        var facts: JsonNode? = null
        try {
            val content = sup.content(QarJdbc.uuid(round, "revision_id"))
            for (s in content.sections) {
                for (b in s.blocks) {
                    if (b.blockId != null) {
                        blocks[b.blockId.toString()] = BlockRef(s.sectionKey, s.title, b.text)
                    }
                }
            }
            facts = AiReviewService.facts(content)
        } catch (e: DomainException) {
            // 리비전을 읽지 못하면 인용 강조 없이 지적만 보여 준다
        }
        val notes = hashMapOf<Any?, MutableList<Map<String, Any?>>>()
        for (n in qar.jdbc().queryForList("""
                SELECT id, finding_id, body, created_by, created_at FROM qar.ai_finding_note
                 WHERE round_id = ? ORDER BY created_at, id""".trimIndent(), roundId)) {
            notes.computeIfAbsent(n["finding_id"]) { mutableListOf() }.add(noteView(n))
        }
        val findings = mutableListOf<Map<String, Any?>>()
        val bySeverity = mutableMapOf<String, Int>()
        SEVERITIES.forEach { bySeverity[it] = 0 }
        var open = 0
        var adopted = 0
        var dismissed = 0
        for (f in qar.jdbc().queryForList("""
                SELECT * FROM qar.ai_finding WHERE round_id = ? AND guard_passed ORDER BY created_at, id""".trimIndent(),
            roundId)) {
            val v = LinkedHashMap(ai.view(f))
            val decision = QarJdbc.str(f, "decision")
            v["status"] = decision ?: "OPEN"
            v["jobId"] = f["job_id"]
            v["createdAt"] = f["created_at"]
            v["decidedBy"] = f["decided_by"]
            v["decidedAt"] = f["decided_at"]
            v["citations"] = citations(QarJdbc.tree(f["citations"]), blocks, facts)
            v["notes"] = notes[f["id"]] ?: listOf<Map<String, Any?>>()
            findings.add(v)
            val sev = QarJdbc.str(f, "severity_suggested") ?: "MINOR"
            bySeverity[sev] = (bySeverity[sev] ?: 0) + 1
            when (decision) {
                "ADOPTED" -> adopted++
                "DISMISSED" -> dismissed++
                else -> open++
            }
        }
        val hidden = mutableMapOf<String, Int>()
        for (h in qar.jdbc().queryForList("""
                SELECT guard_reason, count(*) AS n FROM qar.ai_finding WHERE round_id = ? AND NOT guard_passed
                 GROUP BY guard_reason ORDER BY guard_reason""".trimIndent(), roundId)) {
            hidden[h["guard_reason"].toString()] = (h["n"] as Number).toInt()
        }
        val jobs = qar.jdbc().queryForList("""
                SELECT id, status, requested_by AS "requestedBy", created_at AS "createdAt", started_at AS "startedAt",
                       finished_at AS "finishedAt", deadline_at AS "deadlineAt", finding_count AS "findingCount", error,
                       rerun_reason AS "rerunReason", rerun_requested_by AS "rerunRequestedBy"
                  FROM qar.ai_review_job WHERE round_id = ? ORDER BY created_at DESC, id DESC""".trimIndent(), roundId)
        val status = QarJdbc.enumOf<ReviewStatus>(review, "status")
        val current = QarJdbc.integer(review, "current_round") == QarJdbc.integer(round, "round_no")
        val activeJob = jobs.any { it["status"] == "QUEUED" || it["status"] == "RUNNING" }
        val qaReviewing = status == ReviewStatus.QA_REVIEWING && current
        val me = sup.actorId()

        val out = mutableMapOf<String, Any?>()
        out["reviewId"] = review["id"]
        out["reviewStatus"] = status.name
        out["reviewVersion"] = review["version"]
        out["roundId"] = round["id"]
        out["roundNo"] = round["round_no"]
        out["currentRound"] = current
        out["revisionId"] = round["revision_id"]
        out["aiStatus"] = round["ai_status"]
        out["aiSkipReason"] = round["ai_skip_reason"]
        out["aiEnabled"] = props.ai.enabled()
        val summary = mutableMapOf<String, Any?>()
        summary["total"] = findings.size
        summary["open"] = open
        summary["adopted"] = adopted
        summary["dismissed"] = dismissed
        summary["bySeverity"] = bySeverity
        summary["hiddenByGuard"] = hidden
        out["summary"] = summary
        out["canDecide"] = qaReviewing && me == checklist.activeAssignee(QarJdbc.uuid(round, "id"), "QA_REVIEW")
        out["canRerun"] = qaReviewing && !activeJob
        out["activeJob"] = activeJob
        out["jobs"] = jobs
        out["findings"] = findings
        return out
    }

    /** POST /ai-findings/{id}/notes — 조치 메모(수락 · 기각 전후 모두 가능, append-only) */
    @Transactional
    fun addNote(findingId: UUID?, body: String?): Map<String, Any?> {
        val f = qar.get("ai_finding", findingId)
        if (f["guard_passed"] != true) {
            throw DomainException(QarCodes.NOT_FOUND, "AI 제안 없음: $findingId").with("reason", "QAR_AI_NOT_VISIBLE")
        }
        if (body == null || body.isBlankJava()) {
            throw DomainException(QarCodes.INVALID, "조치 메모가 비어 있습니다")
        }
        val round = sup.round(QarJdbc.uuid(f, "round_id"))
        sup.reviewFor(QarJdbc.uuid(round, "review_id"), "qar:suggestion:decide", false)
        val id = UuidV7.next()
        val actor = sup.actorId()
        qar.jdbc().update("""
                INSERT INTO qar.ai_finding_note(id, finding_id, round_id, body, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?)""".trimIndent(), id, findingId, round["id"], body, actor,
            QarJdbc.ts(sup.now()))
        sup.audit().append("QAR", AuditLog.Action.CREATE, "AiFindingNote", id, null,
            mapOf("findingId" to findingId, "length" to body.length))
        return noteView(qar.jdbc().queryForMap(
            "SELECT id, finding_id, body, created_by, created_at FROM qar.ai_finding_note WHERE id = ?", id))
    }

    /**
     * POST /rounds/{roundId}/ai-rerun — 다시 검토 요청. 조건: 현재 라운드 · 검토 QA_REVIEWING · 대기/실행 중 작업 없음 · 사유 필수.
     * 새 작업(QUEUED, MANUAL)은 워커(ai-jobs:run · 스케줄러)가 처리하고, 결과 지적은 같은 라운드에 더해진다.
     */
    @Transactional
    fun requestRerun(roundId: UUID?, reason: String?): Map<String, Any?> {
        if (reason == null || reason.isBlankJava()) {
            throw DomainException(QarCodes.INVALID, "다시 검토 요청 사유가 필요합니다")
        }
        val round = sup.round(roundId)
        val review = sup.reviewFor(QarJdbc.uuid(round, "review_id"), "qar:ai-job:run", true)
        if (QarJdbc.enumOf<ReviewStatus>(review, "status") != ReviewStatus.QA_REVIEWING ||
            QarJdbc.integer(review, "current_round") != QarJdbc.integer(round, "round_no")) {
            throw DomainException(QarCodes.STATE, "AI 다시 검토는 현재 라운드 QA 검토 중에만 요청합니다")
        }
        val active = qar.jdbc().queryForObject("""
                SELECT count(*) FROM qar.ai_review_job WHERE round_id = ? AND status IN ('QUEUED','RUNNING')""".trimIndent(),
            Int::class.javaObjectType, roundId) ?: 0
        if (active > 0) {
            throw DomainException(QarCodes.STATE, "이미 대기 · 실행 중인 AI 작업이 있습니다")
        }
        val id = UuidV7.next()
        val actor = sup.actorId()
        val now = sup.now()
        qar.jdbc().update("""
                INSERT INTO qar.ai_review_job(id, round_id, status, requested_by, deadline_at, created_at, rerun_reason,
                                              rerun_requested_by)
                VALUES (?, ?, 'QUEUED', 'MANUAL', ?, ?, ?, ?)""".trimIndent(), id, roundId,
            QarJdbc.ts(now.plus(props.ai.deadline)), QarJdbc.ts(now), reason, actor)
        sup.audit().append("QAR", AuditLog.Action.CREATE, "AiReviewRerun", id, null,
            mapOf("roundId" to roundId, "reason" to reason))
        return qar.jdbc().queryForMap("""
                SELECT id, round_id AS "roundId", status, requested_by AS "requestedBy", created_at AS "createdAt",
                       deadline_at AS "deadlineAt", rerun_reason AS "rerunReason", rerun_requested_by AS "rerunRequestedBy"
                  FROM qar.ai_review_job WHERE id = ?""".trimIndent(), id)
    }

    /** 인용 강조 정보 — report: 블록 원문 · 섹션 · 인용 시작/끝(원문 그대로 찾을 때), data: 주장값 · 실제값 · 일치 */
    private fun citations(cites: JsonNode?, blocks: Map<String, BlockRef>, facts: JsonNode?): List<Map<String, Any?>> {
        val out = mutableListOf<Map<String, Any?>>()
        if (cites == null || !cites.isArray) {
            return out
        }
        for (c in cites) {
            val m = mutableMapOf<String, Any?>()
            val kind = c.path("kind").asText("")
            m["kind"] = kind
            if ("report".equals(kind, ignoreCase = true)) {
                val blockId = if (c.hasNonNull("blockId")) c.path("blockId").asText() else null
                val quote = if (c.hasNonNull("quote")) c.path("quote").asText() else null
                m["blockId"] = blockId
                m["quote"] = quote
                val b = if (blockId == null) null else blocks[blockId]
                val text = b?.text
                m["sectionKey"] = b?.sectionKey
                m["sectionTitle"] = b?.sectionTitle
                m["blockText"] = text
                val start = if (text != null && quote != null && quote.isNotEmpty()) text.indexOf(quote) else -1
                m["matchStart"] = if (start >= 0) start else null
                m["matchEnd"] = if (start >= 0 && quote != null) start + quote.length else null
            } else if ("data".equals(kind, ignoreCase = true)) {
                val ref = if (c.hasNonNull("ref")) c.path("ref").asText() else null
                m["ref"] = ref
                m["claimed"] = if (c.has("value") && !c.path("value").isNull) c.path("value").asText() else null
                val actual = CitationGuard.resolve(facts, ref)
                m["actual"] = actual.map { it.asText() }.orElse(null)
                m["matches"] = actual.isPresent && c.has("value") &&
                    CitationGuard.sameValue(actual.get(), c.path("value").asText())
            }
            out.add(m)
        }
        return out
    }

    private data class BlockRef(val sectionKey: String?, val sectionTitle: String?, val text: String?)

    private companion object {
        val SEVERITIES = listOf("CRITICAL", "MAJOR", "MINOR", "INFO")

        fun noteView(n: Map<String, Any?>): Map<String, Any?> {
            val m = mutableMapOf<String, Any?>()
            m["id"] = n["id"]
            m["findingId"] = n["finding_id"]
            m["body"] = n["body"]
            m["createdBy"] = n["created_by"]
            m["createdAt"] = n["created_at"]
            return m
        }
    }
}
