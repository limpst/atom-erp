package com.atomeng.erp.qar.application

import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.identity.Role
import com.atomeng.erp.qar.adapter.out.persistence.QarJdbc
import com.atomeng.erp.qar.domain.QarCodes
import com.atomeng.erp.qar.domain.ReviewStatus
import java.util.UUID
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 체크리스트 (FR-QAR-006 · 007): 라운드 고정 템플릿 문항 + 단계별 응답. AUTO-CHECK 실행 결과로 연계 문항을 미리 채운다
 * (결과 0건 → PASS, 1건 이상 → FAIL, INFO 제외 — 07-IMPL Step 3 Prefiller). 사람이 고친 응답은 덮어쓰지 않는다.
 * 화면 문구는 "자동 PASS(사람 확인 권장)".
 */
@Service
class ChecklistService(private val sup: ReviewSupport, private val rules: QarRuleSetService) {

    enum class Stage { SELF, QA }

    private val qar: QarJdbc = sup.jdbc()

    internal fun template(round: Map<String, Any?>, reportType: String?): QarRuleSetService.Template =
        rules.templateByLabel(rules.versionsFor(round, reportType, sup.today())["CHECKLIST"]!!)

    internal fun items(templateId: UUID?): List<Map<String, Any?>> =
        qar.jdbc().queryForList("SELECT * FROM qar.checklist_item WHERE template_id = ? ORDER BY item_no", templateId)

    @Transactional(readOnly = true)
    fun view(roundId: UUID?): Map<String, Any?> {
        val round = sup.round(roundId)
        val review = sup.reviewOfRound(round, "qar:review:read")
        val t = template(round, QarJdbc.str(review, "report_type"))
        val answers = LinkedHashMap<String, Map<String, Any?>>()
        qar.jdbc().queryForList("SELECT * FROM qar.checklist_response WHERE round_id = ?", roundId)
            .forEach { a -> answers["${a["item_id"]}:${a["stage"]}"] = a }
        val out = ArrayList<Map<String, Any?>>()
        for (i in items(t.id)) {
            val v = LinkedHashMap<String, Any?>()
            v["itemId"] = i["id"]
            v["itemNo"] = i["item_no"]
            v["category"] = i["category"]
            v["question"] = i["question"]
            v["legalBasis"] = i["legal_basis"]
            v["criticality"] = i["criticality"]
            v["autocheckRuleId"] = i["autocheck_rule_id"]
            v["stage"] = i["stage"]
            for (s in Stage.entries) {
                val a = answers["${i["id"]}:${s.name}"]
                if (a != null) {
                    val ans = LinkedHashMap<String, Any?>()
                    ans["answer"] = a["answer"]
                    ans["autoPrefilled"] = a["auto_prefilled"]
                    ans["label"] = if (a["auto_prefilled"] == true) "자동 " + a["answer"] + "(사람 확인 권장)"
                    else a["answer"].toString()
                    ans["note"] = a["note"]
                    ans["answeredBy"] = a["answered_by"]
                    v[s.name.lowercase()] = ans
                }
            }
            out.add(v)
        }
        val r = LinkedHashMap<String, Any?>()
        r["roundId"] = roundId
        r["template"] = t.label()
        r["items"] = out
        r["missingSelf"] = missing(roundId, t.id, Stage.SELF)
        r["missingQa"] = missing(roundId, t.id, Stage.QA)
        return r
    }

    /**
     * 응답. SELF = 보고서 작성 측(PM · ENG, 자체검토 단계), QA = 이 라운드 QA 담당자(QA 검토 단계).
     */
    @Transactional
    fun answer(roundId: UUID?, itemId: UUID?, stage: Stage, answer: String?, note: String?): Map<String, Any?> {
        val round = sup.round(roundId)
        val review = sup.reviewFor(QarJdbc.uuid(round, "review_id"), "qar:answer:update", true)
        if (QarJdbc.integer(review, "current_round") != QarJdbc.integer(round, "round_no")) {
            throw DomainException(QarCodes.STATE, "지난 라운드의 체크리스트는 고칠 수 없습니다")
        }
        val st = ReviewStatus.valueOf(QarJdbc.str(review, "status")!!)
        if (!setOf("PASS", "FAIL", "NA").contains(answer)) {
            throw DomainException(QarCodes.INVALID, "answer 는 PASS · FAIL · NA")
        }
        val actor = sup.actorId()
        if (stage == Stage.SELF) {
            if (st != ReviewStatus.SELF_CHECK) {
                throw DomainException(QarCodes.STATE, "자체검토 체크리스트는 SELF_CHECK 단계에서만: $st")
            }
            if (!sup.access().has(Role.PM) && !sup.access().has(Role.ENG) && sup.access().roles().isNotEmpty()) {
                throw DomainException(QarCodes.NOT_AUTHOR_SIDE, "자체검토는 보고서 작성 측(PM · ENG)만")
            }
        } else {
            if (st != ReviewStatus.QA_REVIEWING) {
                throw DomainException(QarCodes.STATE, "QA 체크리스트는 QA_REVIEWING 단계에서만: $st")
            }
            val assignee = activeAssignee(roundId, "QA_REVIEW")
            if (actor != assignee) {
                throw DomainException(QarCodes.NOT_ASSIGNEE, "이 라운드 QA 담당자만 판정할 수 있습니다")
            }
        }
        val item = qar.get("checklist_item", itemId)
        val t = template(round, QarJdbc.str(review, "report_type"))
        if (QarJdbc.uuid(item, "template_id") != t.id || !inStage(QarJdbc.str(item, "stage")!!, stage)) {
            throw DomainException(QarCodes.INVALID, "이 라운드 · 단계의 문항이 아닙니다: " + item["item_no"])
        }
        qar.jdbc().update("""
                INSERT INTO qar.checklist_response(id, round_id, item_id, stage, answer, auto_prefilled, note, answered_by)
                VALUES (?, ?, ?, ?, ?, false, ?, ?)
                ON CONFLICT (round_id, item_id, stage) DO UPDATE SET answer = EXCLUDED.answer, auto_prefilled = false,
                       note = EXCLUDED.note, answered_by = EXCLUDED.answered_by, answered_at = now()""".trimIndent(),
            UuidV7.next(), roundId, itemId, stage.name, answer, note, actor)
        return view(roundId)
    }

    internal fun activeAssignee(roundId: UUID?, step: String): UUID? =
        qar.jdbc().queryForList("SELECT assignee_id FROM qar.review_assignment WHERE round_id = ? " +
            "AND step_code = ? AND completed_at IS NULL", UUID::class.java, roundId, step).stream().findFirst().orElse(null)

    /** AUTO-CHECK 결과로 연계 문항 미리 채움(두 단계 모두, 사람 응답은 유지) */
    internal fun prefill(roundId: UUID?, templateId: UUID?, nonInfoCountByRule: Map<String, Int>, by: UUID?) {
        for (i in items(templateId)) {
            val rule = QarJdbc.str(i, "autocheck_rule_id") ?: continue
            val n = nonInfoCountByRule.getOrDefault(rule, 0)
            for (s in Stage.entries) {
                if (!inStage(QarJdbc.str(i, "stage")!!, s)) {
                    continue
                }
                qar.jdbc().update("""
                        INSERT INTO qar.checklist_response(id, round_id, item_id, stage, answer, auto_prefilled, note, answered_by)
                        VALUES (?, ?, ?, ?, ?, true, ?, ?)
                        ON CONFLICT (round_id, item_id, stage) DO UPDATE SET answer = EXCLUDED.answer,
                               note = EXCLUDED.note, answered_by = EXCLUDED.answered_by, answered_at = now()
                         WHERE qar.checklist_response.auto_prefilled""".trimIndent(),
                    UuidV7.next(), roundId, i["id"], s.name, if (n == 0) "PASS" else "FAIL",
                    "AUTO-CHECK %s 결과 %d건".format(rule, n), by)
            }
        }
    }

    /** 미응답 문항 번호 */
    internal fun missing(roundId: UUID?, templateId: UUID?, stage: Stage): List<String> =
        qar.jdbc().queryForList("""
                SELECT i.item_no FROM qar.checklist_item i
                 WHERE i.template_id = ? AND (i.stage = 'BOTH' OR i.stage = ?)
                   AND NOT EXISTS (SELECT 1 FROM qar.checklist_response r WHERE r.round_id = ? AND r.item_id = i.id
                                                                          AND r.stage = ?)
                 ORDER BY i.item_no""".trimIndent(), String::class.java, templateId, stage.name, roundId, stage.name)

    companion object {
        internal fun inStage(itemStage: String, s: Stage): Boolean = "BOTH" == itemStage || itemStage == s.name
    }
}
