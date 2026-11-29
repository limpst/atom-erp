package com.atomeng.erp.qar.application

import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.qar.adapter.out.persistence.QarJdbc
import com.atomeng.erp.qar.application.port.QarEvidencePort
import com.atomeng.erp.qar.domain.QarCodes
import com.atomeng.erp.qar.domain.ReviewStatus
import com.atomeng.erp.qar.domain.Severity
import com.atomeng.erp.qar.domain.autocheck.AutoCheckEngine
import com.atomeng.erp.qar.domain.autocheck.ReviewContext
import com.atomeng.erp.rpt.api.RptRevisionQuery.RevisionContent
import java.time.LocalDate
import java.util.Optional
import java.util.UUID
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * AUTO-CHECK 실행 (FR-QAR-008, 07-IMPL Step 4 · 5): 기준일(오늘) 유효 규칙 세트로 RPT 리비전 컨텍스트에 규칙 15종을 돌려
 * 실행 묶음(autocheck_run)과 결과(append-only)를 남기고 체크리스트를 미리 채운다. 화면 · 가드는 항상 최신 실행만 본다.
 */
@Service
class AutoCheckService(
    private val sup: ReviewSupport,
    private val rules: QarRuleSetService,
    private val engine: AutoCheckEngine,
    private val evidence: QarEvidencePort,
    private val checklist: ChecklistService,
) {

    private val qar: QarJdbc = sup.jdbc()

    /** POST /reviews/{id}/autocheck-runs — 자체검토(SELF_CHECK) 단계 */
    @Transactional
    fun run(reviewId: UUID?): Map<String, Any?> {
        val review = sup.reviewFor(reviewId, "qar:author:update", true)
        val st = ReviewStatus.valueOf(QarJdbc.str(review, "status")!!)
        if (st != ReviewStatus.SELF_CHECK) {
            throw DomainException(QarCodes.STATE, "AUTO-CHECK 는 자체검토(SELF_CHECK) 단계에서 실행합니다: $st")
        }
        val round = sup.currentRound(review)
        val runId = execute(review, round, sup.today())
        return runView(runId)
    }

    internal fun execute(review: Map<String, Any?>, round: Map<String, Any?>, asOf: LocalDate): UUID {
        val t0 = System.nanoTime()
        val set = rules.ruleSetAsOf(asOf)
        val revisionId = QarJdbc.uuid(round, "revision_id")
        val content = sup.content(revisionId)
        val ctx = context(review, content, asOf)
        val results = engine.run(ctx, set.defs)
        val counts = AutoCheckEngine.counts(results)
        val runId = UuidV7.next()
        val by = sup.actorId()
        qar.jdbc().update("""
                INSERT INTO qar.autocheck_run(id, round_id, rule_set_id, rule_version, as_of, content_hash, blocking_count,
                                              warning_count, info_count, duration_ms, ran_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""".trimIndent(), runId, round["id"], set.id, set.version,
            QarJdbc.d(asOf), content.revision!!.contentHash, counts[Severity.BLOCKING],   // Java 판도 revision() 역참조(NPE 같음)
            counts[Severity.WARNING], counts[Severity.INFO],
            ((System.nanoTime() - t0) / 1_000_000).toInt(), by)
        val nonInfo = HashMap<String, Int>()
        for (r in results) {
            qar.jdbc().update("""
                    INSERT INTO qar.autocheck_result(id, round_id, run_id, rule_id, severity, report_anchor, source_ref,
                                                     expected, actual, message)
                    VALUES (?, ?, ?, ?, ?, ?::jsonb, ?::jsonb, ?, ?, ?)""".trimIndent(), UuidV7.next(), round["id"], runId,
                r.ruleId, r.severity.name, QarJdbc.json(r.finding.reportAnchor),
                QarJdbc.json(r.finding.sourceRef), r.finding.expected, r.finding.actual,
                r.finding.message)
            if (r.severity != Severity.INFO) {
                nonInfo.merge(r.ruleId, 1) { a, b -> a + b }
            }
        }
        checklist.prefill(QarJdbc.uuid(round, "id"), checklist.template(round, QarJdbc.str(review, "report_type")).id,
            nonInfo, by)
        return runId
    }

    internal fun context(review: Map<String, Any?>, content: RevisionContent, asOf: LocalDate): ReviewContext {
        // Java 판 content.revision().revisionId() 역참조 — revision 이 null 이면 같은 NPE
        val rev = content.revision!!
        val participants = sup.sectionEditors(rev.revisionId)
        val ev = evidence.evidence(QarEvidencePort.Query(QarJdbc.uuid(review, "project_id"),
            rev.revisionId, rev.facilityId, participants, asOf))
        return ReviewContext(content, asOf, ev ?: ReviewContext.ExternalEvidence.NONE)
    }

    fun latestRun(roundId: UUID?): Optional<Map<String, Any?>> =
        qar.jdbc().queryForList("SELECT * FROM qar.autocheck_run WHERE round_id = ? ORDER BY ran_at DESC, id DESC " +
            "LIMIT 1", roundId).stream().findFirst().map { it }

    /** 최신 실행의 BLOCKING 결과 id (waiver 불가) */
    internal fun blockingOfLatest(roundId: UUID?): List<UUID> =
        latestRun(roundId).map<List<UUID>> { r ->
            qar.jdbc().queryForList("SELECT id FROM qar.autocheck_result WHERE run_id = ? " +
                "AND severity = 'BLOCKING' ORDER BY rule_id, id", UUID::class.java, r["id"])
        }.orElse(listOf())

    @Transactional(readOnly = true)
    fun latestResults(roundId: UUID?): Map<String, Any?> {
        val round = sup.round(roundId)
        sup.reviewOfRound(round, "qar:review:read")
        return latestRun(roundId).map { r -> runView(QarJdbc.uuid(r, "id")) }
            .orElseThrow { DomainException(QarCodes.NOT_FOUND, "AUTO-CHECK 실행 기록이 없습니다") }
    }

    internal fun runView(runId: UUID?): Map<String, Any?> {
        val r: Map<String, Any?> = qar.jdbc().queryForMap("SELECT * FROM qar.autocheck_run WHERE id = ?", runId)
        val v = LinkedHashMap<String, Any?>()
        v["runId"] = runId
        v["roundId"] = r["round_id"]
        v["ruleVersion"] = r["rule_version"]
        v["asOf"] = r["as_of"]!!.toString()
        v["contentHash"] = QarJdbc.str(r, "content_hash")
        v["blocking"] = r["blocking_count"]
        v["warning"] = r["warning_count"]
        v["info"] = r["info_count"]
        v["durationMs"] = r["duration_ms"]
        val results = ArrayList<Map<String, Any?>>()
        for (x in qar.jdbc().queryForList("""
                SELECT r.*, w.status AS waiver_status FROM qar.autocheck_result r
                  LEFT JOIN qar.waiver w ON w.autocheck_result_id = r.id
                 WHERE r.run_id = ? ORDER BY CASE r.severity WHEN 'BLOCKING' THEN 0 WHEN 'WARNING' THEN 1 ELSE 2 END,
                       r.rule_id, r.created_at, r.id""".trimIndent(), runId)) {
            val m = LinkedHashMap<String, Any?>()
            m["id"] = x["id"]
            m["ruleId"] = x["rule_id"]
            m["severity"] = x["severity"]
            m["message"] = x["message"]
            m["expected"] = x["expected"]
            m["actual"] = x["actual"]
            m["reportAnchor"] = QarJdbc.tree(x["report_anchor"])
            m["sourceRef"] = QarJdbc.tree(x["source_ref"])
            m["waiver"] = x["waiver_status"]
            results.add(m)
        }
        v["results"] = results
        return v
    }
}
