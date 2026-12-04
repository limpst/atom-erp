package com.atomeng.erp.qar.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.erp.qar.adapter.out.persistence.QarJdbc
import com.atomeng.erp.qar.api.QarEvents
import com.atomeng.erp.qar.domain.QarCodes
import com.atomeng.erp.qar.domain.ReviewStatus
import java.time.Duration
import java.time.Instant
import java.util.Random
import java.util.UUID
import java.util.function.Function
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 검토자 배정 · SoD (FR-QAR-003, BR-QAR-002, B7.2).
 * - SoD 하드 필터: 보고서 작성자(검토 생성자 · 라운드 제출자) · **섹션 편집 이력자**(rpt::api
 *   `RptRevisionQuery.sectionEditors`, 자동 생성 실행자 포함) · 같은 라운드 승인 단계 담당자
 * - 자동 배정 점수 = 0.45 전문성(유형별 과거 검토 건수 정규화) + 0.35 여유도(1 − 미완료/최대) + 0.10 연속성 + 0.10 지터
 *   (시드 = roundId → 재현 가능), 동점은 최근 배정이 오래된 사람. 근거는 score_detail 저장
 * - 후보 없음 → 배정 보류(QA 팀장 수동 배정), 수동 배정도 SoD 재검사 — 위반 시 403 + 감사 로그(TC-QAR-002)
 */
@Service
class AssignmentService(private val sup: ReviewSupport, private val outbox: OutboxPublisher) {

    private val qar: QarJdbc = sup.jdbc()

    private class Scored(val id: UUID?, val score: Double, val detail: Map<String, Any?>, val lastAt: Instant?)

    /** SoD 로 제외되는 사람과 사유 */
    internal fun excluded(review: Map<String, Any?>, round: Map<String, Any?>, step: String?): Map<UUID?, String> {
        val ex = mutableMapOf<UUID?, String>()
        ex[QarJdbc.uuid(review, "created_by")] = "AUTHOR"
        if (round["submitted_by"] != null) {
            ex.putIfAbsent(QarJdbc.uuid(round, "submitted_by"), "AUTHOR")
        }
        for (e in sup.sectionEditors(QarJdbc.uuid(round, "revision_id"))) {
            ex.putIfAbsent(e, "SECTION_EDITOR")
        }
        qar.jdbc().queryForList("SELECT DISTINCT assignee_id FROM qar.review_assignment WHERE round_id = ? AND step_code <> ?",
            UUID::class.java, round["id"], step).forEach { a -> ex.putIfAbsent(a, "OTHER_STEP_ASSIGNEE") }
        return ex
    }

    /** 효과 ASSIGN_QA — 자동 배정(후보 없으면 보류) */
    internal fun autoAssign(review: Map<String, Any?>, round: Map<String, Any?>, step: String, slaHours: Int?): UUID? {
        val ex = excluded(review, round, step)
        val type = QarJdbc.str(review, "report_type")
        val cands: List<Map<String, Any?>> = qar.jdbc().queryForList("""
                SELECT p.employee_id, p.max_open, p.expertise::text AS expertise,
                       (SELECT count(*) FROM qar.review_assignment a WHERE a.assignee_id = p.employee_id
                                                                     AND a.completed_at IS NULL) AS open_count,
                       (SELECT max(a.created_at) FROM qar.review_assignment a WHERE a.assignee_id = p.employee_id) AS last_at
                  FROM qar.reviewer_profile p WHERE p.active AND p.step_code = ? ORDER BY p.employee_id""".trimIndent(), step)
        val previous: UUID? = qar.jdbc().queryForList("""
                SELECT a.assignee_id FROM qar.review_assignment a JOIN qar.review_round r ON r.id = a.round_id
                 WHERE r.review_id = ? AND a.step_code = ? AND r.round_no < ? ORDER BY r.round_no DESC LIMIT 1""".trimIndent(),
            UUID::class.java, review["id"], step, round["round_no"]).stream().findFirst().orElse(null)
        var maxExpertise = 1
        for (c in cands) {
            maxExpertise = Math.max(maxExpertise, QarJdbc.tree(c["expertise"])!!.path(type).asInt(0))
        }
        val jitter = Random(QarJdbc.uuid(round, "id")!!.mostSignificantBits)
        val scored = mutableListOf<Scored>()
        for (c in cands) {
            val id = QarJdbc.uuid(c, "employee_id")
            val j = jitter.nextDouble()   // 후보 순서 고정 → 같은 라운드는 같은 지터
            if (ex.containsKey(id)) {
                continue
            }
            val open = (c["open_count"] as Number).toInt()
            val max = QarJdbc.integer(c, "max_open")
            if (open >= max) {
                continue
            }
            val expertise = QarJdbc.tree(c["expertise"])!!.path(type).asInt(0).toDouble() / maxExpertise
            val capacity = 1.0 - open.toDouble() / max
            val continuity: Double = if (id == previous) 1.0 else 0.0
            val score = 0.45 * expertise + 0.35 * capacity + 0.10 * continuity + 0.10 * j
            val d = mutableMapOf<String, Any?>()
            d["expertise"] = round4(expertise)
            d["capacity"] = round4(capacity)
            d["continuity"] = continuity
            d["jitter"] = round4(j)
            d["score"] = round4(score)
            d["excludedBySoD"] = ex.size
            scored.add(Scored(id, score, d, QarJdbc.instant(c["last_at"])))
        }
        val cmp: Comparator<Scored> = Comparator.comparingDouble<Scored> { it.score }
            .thenComparing(Function<Scored, Instant> { s -> s.lastAt ?: Instant.MIN }, Comparator.reverseOrder())
        // maxWithOrNull = Stream.max(cmp): 같은 점수면 먼저 나온 후보(둘 다 첫 최댓값을 남긴다)
        val best: Scored? = scored.maxWithOrNull(cmp)
        if (best == null) {
            log.info("QA 자동 배정 후보 없음(SoD · 부하) — 수동 배정 필요 round={}", round["id"])
            return null
        }
        insert(review, round, step, best.id, "AUTO", best.detail, slaHours)
        return best.id!!   // Java 판 Optional.of(id) — id 가 null 이면 NPE. 같은 동작으로 !!
    }

    private fun insert(review: Map<String, Any?>, round: Map<String, Any?>, step: String?, assignee: UUID?, by: String,
                       detail: Map<String, Any?>, slaHours: Int?) {
        val due: Instant? = if (slaHours == null) null else sup.now().plus(Duration.ofHours(slaHours.toLong()))
        qar.jdbc().update("""
                INSERT INTO qar.review_assignment(id, round_id, step_code, assignee_id, assigned_by, score_detail, due_at,
                                                  started_at)
                VALUES (?, ?, ?, ?, ?, ?::jsonb, ?, ?)""".trimIndent(), UuidV7.next(), round["id"], step, assignee, by,
            QarJdbc.json(detail), QarJdbc.ts(due), QarJdbc.ts(sup.now()))
        outbox.publish(QarEvents.ReviewAssigned(QarJdbc.uuid(review, "id"), QarJdbc.uuid(round, "id"), step,
            assignee, by, due))
    }

    /** POST /rounds/{roundId}/assignments — QA 팀장 수동 배정 · 재배정 (SoD 재검사) */
    @Transactional
    fun manual(roundId: UUID?, step: String?, assigneeId: UUID?): Map<String, Any?> {
        val round = sup.round(roundId)
        val review = sup.reviewFor(QarJdbc.uuid(round, "review_id"), "qar:assignment:update", true)
        if ("QA_REVIEW" != step) {
            throw DomainException(QarCodes.INVALID, "수동 배정 단계는 QA_REVIEW 만 지원합니다")
        }
        if (QarJdbc.integer(review, "current_round") != QarJdbc.integer(round, "round_no") ||
            QarJdbc.enumOf<ReviewStatus>(review, "status") != ReviewStatus.QA_REVIEWING) {
            throw DomainException(QarCodes.STATE, "QA 검토 중인 현재 라운드만 배정할 수 있습니다")
        }
        // 보안 검토 2026-10-19 QAR-03b: 12역할에 QA_LEAD 가 없어 배정 권한을 나누지 않고, 자기 배정을 금지한다(배정자 ≠ 새 담당자)
        if (sup.actorId() == assigneeId) {
            val after = mutableMapOf<String, Any?>()
            after["violation"] = "QAR_SELF_ASSIGNMENT"
            after["assigneeId"] = assigneeId
            after["step"] = step
            sup.auditIndependently(AuditLog.Action.UPDATE, "ReviewAssignment", roundId, null, after)
            throw DomainException(QarCodes.SELF_ASSIGNMENT, "자기 자신을 QA 검토자로 배정 · 재배정할 수 없습니다")
                .with("reason", "QAR_SELF_ASSIGNMENT")
        }
        val ex = excluded(review, round, step)
        if (ex.containsKey(assigneeId)) {
            val after = mutableMapOf<String, Any?>()
            after["violation"] = "QAR_SOD_VIOLATION"
            after["reason"] = ex[assigneeId]
            after["assigneeId"] = assigneeId
            after["step"] = step
            sup.auditIndependently(AuditLog.Action.UPDATE, "ReviewAssignment", roundId, null, after)
            throw DomainException(QarCodes.SOD_VIOLATION,
                "직무 분리 위반: 작성자 · 섹션 편집 이력자는 이 라운드 QA 검토자가 될 수 없습니다(" + ex[assigneeId] + ")")
                .with("reason", "QAR_SOD_VIOLATION").with("sodRule", ex[assigneeId])
        }
        // SEC-QAR-02: 수동 배정 대상도 그 단계의 활성 검토자 프로필이어야 한다(자동 배정 후보와 같은 기준)
        val profiles: Int? = qar.jdbc().queryForObject(
            "SELECT count(*) FROM qar.reviewer_profile WHERE employee_id = ? AND step_code = ? AND active",
            Int::class.javaObjectType, assigneeId, step)
        if (profiles == null || profiles == 0) {
            throw DomainException(QarCodes.INVALID, "활성 QA 검토자 프로필이 없는 직원은 배정할 수 없습니다")
                .with("reason", "NOT_A_REVIEWER")
        }
        qar.jdbc().update("""
                UPDATE qar.review_assignment SET completed_at = now(), decision = 'REASSIGNED'
                 WHERE round_id = ? AND step_code = ? AND completed_at IS NULL""".trimIndent(), roundId, step)
        insert(review, round, step, assigneeId, "MANUAL", mapOf("manualBy" to sup.actorId()), null)
        sup.audit().append("QAR", AuditLog.Action.UPDATE, "ReviewAssignment", roundId, null,
            mapOf("step" to step, "assigneeId" to assigneeId, "assignedBy" to "MANUAL"))
        return assignments(roundId)[assignments(roundId).size - 1]
    }

    internal fun assignments(roundId: UUID?): List<Map<String, Any?>> {
        val out = mutableListOf<Map<String, Any?>>()
        for (a in qar.jdbc().queryForList(
            "SELECT * FROM qar.review_assignment WHERE round_id = ? ORDER BY created_at, id", roundId)) {
            val v = mutableMapOf<String, Any?>()
            v["id"] = a["id"]
            v["step"] = a["step_code"]
            v["assigneeId"] = a["assignee_id"]
            v["assignedBy"] = a["assigned_by"]
            v["scoreDetail"] = QarJdbc.tree(a["score_detail"])
            v["dueAt"] = QarJdbc.instant(a["due_at"])
            v["completedAt"] = QarJdbc.instant(a["completed_at"])
            v["decision"] = a["decision"]
            out.add(v)
        }
        return out
    }

    /**
     * 이 검토(모든 라운드)에서 QA 단계를 맡았던 모든 사람(재배정 포함) — 승인자 SoD.
     * 보안 검토 2026-10-19 SEC-QAR-01: 이전에는 재배정된 QA 와 이전 라운드 QA 가 빠져 있어, QA 로 검토한 뒤
     * 재배정되거나 다음 라운드로 넘어가면 같은 사람이 최종 승인할 수 있었다.
     */
    internal fun qaAssignees(roundId: UUID?): Set<UUID?> = LinkedHashSet<UUID?>(qar.jdbc().queryForList("""
            SELECT DISTINCT a.assignee_id FROM qar.review_assignment a
              JOIN qar.review_round r ON r.id = a.round_id
             WHERE a.step_code = 'QA_REVIEW'
               AND r.review_id = (SELECT review_id FROM qar.review_round WHERE id = ?)""".trimIndent(), UUID::class.java,
        roundId))

    private companion object {
        val log = LoggerFactory.getLogger(AssignmentService::class.java)

        fun round4(v: Double): Double = Math.round(v * 10_000) / 10_000.0
    }
}
