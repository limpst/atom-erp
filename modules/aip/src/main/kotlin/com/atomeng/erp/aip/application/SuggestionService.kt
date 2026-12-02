package com.atomeng.erp.aip.application

import com.atomeng.common.core.text.isBlankJava
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.erp.aip.adapter.out.persistence.AipJdbc
import com.atomeng.erp.aip.api.AipEvents
import com.atomeng.erp.aip.domain.AipCodes
import com.atomeng.erp.aip.domain.AipRules
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.node.ObjectNode
import java.math.BigDecimal
import java.util.Locale
import java.util.UUID
import org.slf4j.LoggerFactory
import org.springframework.dao.DuplicateKeyException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

/**
 * AI 제안 · HITL 피드백 · 라벨 큐 · 데이터셋 커밋 (설계 A6.2 · B3 ③④⑤, BR-AIP-001 · 002 · 005 · 012, TC-AIP-020).
 * <ul>
 *   <li>제안은 항상 SUGGESTED 로 시작 — 기술자 확인(ACCEPTED/MODIFIED) 전에는 결함 확정 · 보고서에 못 들어간다(BR-AIP-001)</li>
 *   <li>결정 시점 feedback.training_eligible = false(항상), (b) 동의 ∧ (c) 블러면 라벨링 큐 후보만 등록(수락은 약한 양성 표본)</li>
 *   <li>데이터셋 커밋 시 (a) 검수 승인까지 충족한 피드백만 true(DB 트리거가 커밋 없는 true 전환을 막는다)</li>
 * </ul>
 */
@Service
class SuggestionService(
    private val db: AipJdbc,
    private val outbox: OutboxPublisher,
    private val actor: CurrentActor,
    private val props: AipProperties,
) {

    // ------------------------------------------------------------------ 제안 생성

    /** CRACK_DETECT 결과 → 제안(사진 입력이 core.attachment 에 있을 때만). 측정 성분마다 1건, 성분이 없으면 사진 단위 1건 */
    @Transactional(propagation = Propagation.MANDATORY)
    fun fromCrackDetect(job: Map<String, Any?>, out: JsonNode): List<UUID> {
        val ids = ArrayList<UUID>()
        if (!out.path("detected").asBoolean(false)) {
            return ids
        }
        val input = AipJdbc.tree(job["input_refs"])
        if (!input.isArray || input.isEmpty || input.get(0).path("attachmentId").isNull ||
            input.get(0).path("attachmentId").isMissingNode
        ) {
            return ids
        }
        val photo = UUID.fromString(input.get(0).path("attachmentId").asText())
        val exists: Int? = db.jdbc().queryForObject("SELECT count(*) FROM core.attachment WHERE id = ?",
            Int::class.javaObjectType, photo)
        if (exists == null || exists == 0) {
            log.warn("AIP 제안 생략 — 첨부 없음 {}", photo)
            return ids
        }
        val finding: JsonNode? = if (out.path("finding").path("valid").asBoolean(false)) out.path("finding").path("finding") else null
        val type = if (finding == null) "CRACK" else finding.path("defectType").asText("CRACK")
        if (!DEFECTS.contains(type)) {
            return ids   // VLM 이 결함 없음(NONE) 판정
        }
        var conf = out.path("score").path("pCrack").asDouble(0.0)
        if (finding != null) {
            conf = Math.min(conf, finding.path("confidence").asDouble(conf))
        }
        val pattern: String? = finding?.path("crackPattern")?.asText(null)
        val desc: String? = finding?.path("description")?.asText(null)
        val measure = out.path("measure")
        val scaleSource = measure.path("image").path("scaleSource").asText("NONE")
        val mmpp: Double? = if (measure.path("image").path("mmPerPx").isNumber) measure.path("image").path("mmPerPx").asDouble() else null
        val comps = ArrayList<JsonNode?>()
        measure.path("components").forEach { comps.add(it) }
        if (comps.isEmpty()) {
            comps.add(null)
        }
        for (c in comps) {
            val geom = AipJdbc.MAPPER.createObjectNode()
            val flags = ArrayList<String>()
            var wmax: BigDecimal? = null
            var wmean: BigDecimal? = null
            var wp95: BigDecimal? = null
            var wunc: BigDecimal? = null
            var len: BigDecimal? = null
            if (c == null) {
                geom.put("type", "image")
                flags.add("MEASURE_REQUIRED")
            } else {
                geom.put("type", "bbox")
                geom.set<JsonNode>("px", c.path("bbox"))
                c.path("flags").forEach { f -> flags.add(f.asText()) }
                if ("CRACK" == type && c.path("widthMaxMm").isNumber) {   // 폭 수치는 균열에만(Step 7 병합 규칙)
                    wmax = c.path("widthMaxMm").decimalValue()
                    wmean = dec(c, "widthMeanMm")
                    wp95 = dec(c, "widthP95Mm")
                    wunc = dec(c, "widthUncertMm")
                    len = dec(c, "lengthM")
                }
            }
            val id: UUID? = db.jdbc().queryForObject(
                """
                INSERT INTO aip.suggestion(job_id, project_id, photo_attachment_id, defect_type, crack_pattern, geometry,
                       width_max_mm, width_mean_mm, width_p95_mm, width_uncert_mm, length_m, mm_per_px, scale_source,
                       confidence, description, flags)
                VALUES (?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?::text[]) RETURNING id
                """.trimIndent(), UUID::class.java,
                AipJdbc.uuid(job, "id"), AipJdbc.uuid(job, "project_id"), photo, type,
                if ("NA" == pattern) null else pattern, geom.toString(), wmax, wmean, wp95, wunc, len,
                if (wmax == null) null else mmpp, if (wmax == null && "NONE" == scaleSource) "NONE" else scaleSource,
                BigDecimal.valueOf(Math.round(conf * 1000) / 1000.0), desc, "{" + flags.joinToString(",") + "}",
            )
            ids.add(id!!)   // RETURNING id 는 null 이 아님
        }
        return ids
    }

    fun byPhoto(attachmentId: UUID?): List<Map<String, Any?>> =
        db.jdbc().queryForList("SELECT * FROM aip.suggestion WHERE photo_attachment_id = ? ORDER BY created_at, id",
            attachmentId)

    /** 웹 목록(읽기 전용): 제안(상태별) + Job 요청자(범위 판정용) — 범위 거르기는 호출자(AipAccess)가 한다 */
    fun list(status: String?, limit: Int): List<Map<String, Any?>> = db.jdbc().queryForList(
        """
        SELECT s.id, s.job_id, s.project_id, s.photo_attachment_id, s.defect_type, s.crack_pattern, s.width_max_mm,
               s.width_mean_mm, s.width_uncert_mm, s.length_m, s.mm_per_px, s.scale_source, s.confidence,
               s.description, s.flags, s.status, s.created_at, j.requested_by AS job_requested_by,
               f.decision, f.reason_code, f.decided_by, f.decided_at
          FROM aip.suggestion s JOIN aip.job j ON j.id = s.job_id LEFT JOIN aip.feedback f ON f.suggestion_id = s.id
         WHERE (?::text IS NULL OR s.status = ?) ORDER BY s.created_at DESC, s.id LIMIT ?
        """.trimIndent(), status, status, limit,
    )

    fun get(id: UUID?): Map<String, Any?> = db.get("suggestion", id)

    // ------------------------------------------------------------------ 결정(HITL)

    @JvmRecord
    data class Decision(val decision: String?, val reasonCode: String?, val modified: Map<String, Any?>?)

    /** 수락 · 수정 · 거절 — diff 자동 계산, feedback(training_eligible=false), 조건 충족 시 라벨 큐, aip.suggestion.decided */
    @Transactional
    fun decide(suggestionId: UUID, d: Decision): Map<String, Any?> {
        val s = db.lock("suggestion", suggestionId)
        if ("SUGGESTED" != AipJdbc.str(s, "status")) {
            throw DomainException(AipCodes.INVALID_TRANSITION, "이미 결정된 제안: " + AipJdbc.str(s, "status"))
                .with("status", AipJdbc.str(s, "status"))
        }
        val decision = d.decision?.uppercase(Locale.ROOT) ?: ""
        if (!setOf("ACCEPTED", "MODIFIED", "REJECTED").contains(decision)) {
            throw DomainException(AipCodes.INVALID, "decision 은 ACCEPTED · MODIFIED · REJECTED")
        }
        if ("REJECTED" == decision && (d.reasonCode == null || d.reasonCode.isBlankJava())) {
            throw DomainException(AipCodes.INVALID, "거절은 사유 코드가 필요합니다")
        }
        val mod: Map<String, Any?> = d.modified ?: mapOf()
        if ("MODIFIED" == decision && mod.isEmpty()) {
            throw DomainException(AipCodes.INVALID, "수정 수락은 바뀐 값(modified)이 필요합니다")
        }
        val diff = AipJdbc.MAPPER.createObjectNode()
        for ((key, value) in mod) {
            if (!EDITABLE.contains(key)) {
                throw DomainException(AipCodes.INVALID, "수정할 수 없는 항목: $key")
            }
            val before = s[snake(key)]
            diff.set<JsonNode>(key, AipJdbc.MAPPER.createArrayNode().add(AipJdbc.MAPPER.valueToTree<JsonNode>(
                if (before == null) null else if (before is BigDecimal) before.stripTrailingZeros() else before.toString()))
                .add(AipJdbc.MAPPER.valueToTree<JsonNode>(value)))
        }
        db.jdbc().update("UPDATE aip.suggestion SET status = ? WHERE id = ?", decision, suggestionId)
        val project = AipJdbc.uuid(s, "project_id")
        val photo = AipJdbc.uuid(s, "photo_attachment_id")
        val consent = consent(project)
        val blur = blurDone(photo)
        val queue = AipRules.labelQueueCandidate(decision, consent, blur,
            AipRules.acceptSampled(suggestionId, props.suggestion().acceptSampleRate()!!))
        val feedbackId: UUID? = db.jdbc().queryForObject(
            """
            INSERT INTO aip.feedback(suggestion_id, decision, reason_code, diff, decided_by, label_queued, training_eligible)
            VALUES (?, ?, ?, ?::jsonb, ?, ?, false) RETURNING id
            """.trimIndent(), UUID::class.java, suggestionId, decision,
            d.reasonCode, if (diff.isEmpty) null else diff.toString(), actor.actorIdOrSystem(), queue,
        )
        var taskId: UUID? = null
        if (queue) {
            val sha: String? = db.jdbc().queryForObject("SELECT sha256 FROM core.attachment WHERE id = ?", String::class.java,
                photo)
            val conf = (s["confidence"] as BigDecimal).toDouble()
            taskId = db.jdbc().queryForObject(
                """
                INSERT INTO aip.label_task(source, feedback_id, project_id, image_attachment_id, image_sha256,
                       priority_score, guideline_version) VALUES ('FEEDBACK', ?, ?, ?, ?, ?, ?) RETURNING id
                """.trimIndent(),
                UUID::class.java, feedbackId, project, photo, sha, AipRules.labelPriority(conf, decision), GUIDELINE_VERSION,
            )
        }
        outbox.publish(AipEvents.SuggestionDecided(suggestionId, decision, d.reasonCode))
        val out = LinkedHashMap<String, Any?>(db.get("feedback", feedbackId))
        out["labelTaskId"] = taskId
        return out
    }

    /** 30일 미확인 제안 → EXPIRED (A6.2) */
    @Transactional
    fun expireStale(): Int = db.jdbc().update("UPDATE aip.suggestion SET status = 'EXPIRED' WHERE status = 'SUGGESTED' " +
        "AND created_at < now() - make_interval(days => ?)", props.suggestion().expireDays())

    // ------------------------------------------------------------------ 동의 · 블러 플래그

    fun consent(projectId: UUID?): Boolean {
        if (projectId == null) {
            return false
        }
        val v: List<Boolean?> = db.jdbc().queryForList("SELECT training_consent FROM aip.project_consent WHERE project_id = ?",
            Boolean::class.javaObjectType, projectId)
        return !v.isEmpty() && true == v[0]
    }

    fun blurDone(attachmentId: UUID?): Boolean {
        val v: List<Boolean?> = db.jdbc().queryForList("SELECT blur_done FROM aip.input_privacy WHERE attachment_id = ?",
            Boolean::class.javaObjectType, attachmentId)
        return !v.isEmpty() && true == v[0]
    }

    @Transactional
    fun setConsent(projectId: UUID, consent: Boolean, source: String?): Map<String, Any?> {
        db.jdbc().update(
            """
            INSERT INTO aip.project_consent(project_id, training_consent, source, recorded_by) VALUES (?, ?, ?, ?)
            ON CONFLICT (project_id) DO UPDATE SET training_consent = EXCLUDED.training_consent, source = EXCLUDED.source,
                   recorded_by = EXCLUDED.recorded_by, recorded_at = now()
            """.trimIndent(),
            projectId, consent, source ?: "MANUAL", actor.actorIdOrSystem(),
        )
        return db.jdbc().queryForMap("SELECT * FROM aip.project_consent WHERE project_id = ?", projectId)
    }

    @Transactional
    fun setPrivacy(attachmentId: UUID, blurDone: Boolean, faces: Int, plates: Int): Map<String, Any?> {
        db.jdbc().update(
            """
            INSERT INTO aip.input_privacy(attachment_id, blur_done, faces_blurred, plates_blurred) VALUES (?, ?, ?, ?)
            ON CONFLICT (attachment_id) DO UPDATE SET blur_done = EXCLUDED.blur_done,
                   faces_blurred = EXCLUDED.faces_blurred, plates_blurred = EXCLUDED.plates_blurred, checked_at = now()
            """.trimIndent(),
            attachmentId, blurDone, faces, plates,
        )
        return db.jdbc().queryForMap("SELECT * FROM aip.input_privacy WHERE attachment_id = ?", attachmentId)
    }

    // ------------------------------------------------------------------ 라벨 검수 · 데이터셋 커밋

    /** 검수 판정(Senior Labeler 역할은 아직 없음 → QA · SYSADMIN): 승인 → DONE, 반려 → DISCARDED */
    @Transactional
    fun adjudicate(taskId: UUID, approved: Boolean, finalResult: JsonNode?, iou: BigDecimal?, card: String?): Map<String, Any?> {
        val t = db.lock("label_task", taskId)
        val st = AipJdbc.str(t, "status")
        if ("DONE" == st || "DISCARDED" == st) {
            throw DomainException(AipCodes.INVALID_TRANSITION, "이미 판정된 라벨 과제: $st")
        }
        val me: UUID = actor.actorIdOrSystem()
        // 보안 검토 AIP-08: 판정자 ≠ 라벨러. 라벨러 = 라벨 제출자(label_task.labeled_by, Label Studio 연동 시 기록) 또는
        // 이 과제의 원천 라벨(피드백 MODIFIED/REJECTED 정정)을 만든 결정자(aip.feedback.decided_by). DB 트리거(V0050)도 같은 규칙.
        if (labelers(t).contains(me)) {
            throw DomainException(AipCodes.SEGREGATION_OF_DUTIES, "자기 라벨은 판정할 수 없습니다(AIP-08)")
        }
        db.jdbc().update(
            """
            INSERT INTO aip.adjudication(task_id, approved, agreement_iou, final_result, adjudicator_id, feedback_card)
            VALUES (?, ?, ?, ?::jsonb, ?, ?)
            """.trimIndent(), taskId, approved, iou,
            finalResult?.toString() ?: "{}", me, card,
        )
        db.jdbc().update("UPDATE aip.label_task SET status = ? WHERE id = ?", if (approved) "DONE" else "DISCARDED", taskId)
        return db.get("label_task", taskId)
    }

    /** 라벨 과제의 라벨러(제출자 + 원천 피드백 결정자) */
    private fun labelers(task: Map<String, Any?>): Set<UUID?> {
        val out = HashSet<UUID?>()
        val labeledBy = AipJdbc.uuid(task, "labeled_by")
        if (labeledBy != null) {
            out.add(labeledBy)
        }
        val feedback = AipJdbc.uuid(task, "feedback_id")
        if (feedback != null) {
            out.addAll(db.jdbc().queryForList("SELECT decided_by FROM aip.feedback WHERE id = ?", UUID::class.java, feedback))
        }
        return out
    }

    /**
     * 데이터셋 커밋(LakeFS 연동 전 — 매니페스트 SHA-256 을 커밋 id 로 기록). 대상 = 라벨 큐에 올라 검수 승인(a)된 피드백 중
     * 지금도 동의(b) ∧ 블러(c)이고 아직 커밋되지 않은 것. 분할 = sha256(project|date) 그룹 결정론(val 15%).
     * 포함된 피드백만 training_eligible=true(BR-AIP-012 ②), aip.dataset.committed 발행.
     */
    @Transactional
    fun commitDataset(name: String?, tag: String?): Map<String, Any?> {
        if (name == null || !name.matches(Regex("^[a-z0-9][a-z0-9-]{1,58}$")) || tag == null ||
            !tag.matches(Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,39}$"))
        ) {
            throw DomainException(AipCodes.INVALID, "데이터셋 이름(소문자 · 숫자 · -)과 태그(40자 이내)가 필요합니다")
        }
        val cands: List<Map<String, Any?>> = db.jdbc().queryForList(
            """
            SELECT f.id AS feedback_id, t.id AS task_id, t.image_sha256, t.image_attachment_id, t.project_id,
                   to_char(coalesce(a.captured_at, a.created_at) AT TIME ZONE 'Asia/Seoul', 'YYYY-MM-DD') AS capture_date,
                   adj.approved
              FROM aip.feedback f JOIN aip.label_task t ON t.feedback_id = f.id
              JOIN aip.adjudication adj ON adj.task_id = t.id
              JOIN core.attachment a ON a.id = t.image_attachment_id
             WHERE f.training_eligible = false AND f.committed_dataset_id IS NULL AND t.status = 'DONE'
             ORDER BY f.decided_at, f.id FOR UPDATE OF f
            """.trimIndent(),
        )
        val items = ArrayList<MutableMap<String, Any?>>()
        for (c in cands) {
            val ok = AipRules.trainingEligibleAtCommit(true == c["approved"],
                consent(AipJdbc.uuid(c, "project_id")), blurDone(AipJdbc.uuid(c, "image_attachment_id")))
            if (ok) {
                val it = LinkedHashMap<String, Any?>(c)
                it["split"] = split(AipJdbc.str(c, "project_id"), AipJdbc.str(c, "capture_date"))
                items.add(it)
            }
        }
        val manifest = AipJdbc.MAPPER.createObjectNode()
        manifest.put("name", name)
        manifest.put("tag", tag)
        val arr = manifest.putArray("items")
        var train = 0
        var `val` = 0
        for (it in items) {
            arr.addObject().put("sha256", AipJdbc.str(it, "image_sha256")).put("split", it["split"] as String?)
            if ("val" == it["split"]) {
                `val`++
            } else {
                train++
            }
        }
        val commit = AipRules.sha256Hex(AipRules.canonical(manifest))
        val split: ObjectNode = AipJdbc.MAPPER.createObjectNode().put("train", train).put("val", `val`)
        val card: ObjectNode = AipJdbc.MAPPER.createObjectNode().put("items", items.size).put("consentRatio", 1.0)
            .put("blurRatio", 1.0).put("source", "FEEDBACK").put("note", "합성 · 로컬 기록(LakeFS 연동 전)")
        val dsId: UUID? = try {
            db.jdbc().queryForObject(
                """
                INSERT INTO aip.dataset_version(name, lakefs_repo, lakefs_commit, tag, split_manifest, data_card, committed_by)
                VALUES (?, ?, ?, ?, ?::jsonb, ?::jsonb, ?) RETURNING id
                """.trimIndent(), UUID::class.java, name, name, commit, tag,
                split.toString(), card.toString(), actor.actorIdOrSystem(),
            )
        } catch (e: DuplicateKeyException) {
            throw DomainException(AipCodes.INVALID_TRANSITION, "이미 있는 데이터셋 태그: $name@$tag")
        }
        for (it in items) {
            val fb = AipJdbc.uuid(it, "feedback_id")
            db.jdbc().update("INSERT INTO aip.dataset_item(dataset_version_id, feedback_id, label_task_id, image_sha256, split) " +
                "VALUES (?, ?, ?, ?, ?)", dsId, fb, AipJdbc.uuid(it, "task_id"), AipJdbc.str(it, "image_sha256"),
                it["split"])
            db.jdbc().update("UPDATE aip.feedback SET committed_dataset_id = ?, training_eligible = true WHERE id = ?", dsId, fb)
        }
        outbox.publish(AipEvents.DatasetCommitted(dsId, name, tag, items.size))
        val out = LinkedHashMap<String, Any?>(db.get("dataset_version", dsId))
        out["count"] = items.size
        return out
    }

    companion object {
        private val log = LoggerFactory.getLogger(SuggestionService::class.java)
        private val DEFECTS: Set<String> = setOf("CRACK", "SPALL", "SCALING", "EFFLORESCENCE", "REBAR", "LEAK")
        private val EDITABLE: Set<String> = setOf("defectType", "crackPattern", "widthMaxMm", "lengthM", "geometry",
            "description")
        internal const val GUIDELINE_VERSION = "g1.0"

        private fun dec(c: JsonNode, k: String): BigDecimal? = if (c.path(k).isNumber) c.path(k).decimalValue() else null

        private fun snake(camel: String): String =
            camel.replace(Regex("([a-z0-9])([A-Z])"), "\$1_\$2").lowercase(Locale.ROOT)

        /** 결정론적 그룹 분할(11-IMPL Step 10 splits.py 와 같은 식): sha256("project|date") 앞 8hex % 10000 / 10000 < 0.15 → val */
        @JvmStatic
        internal fun split(projectId: String?, captureDate: String?): String {
            val h = AipRules.sha256Hex("$projectId|$captureDate")
            val v: Long = h.substring(0, 8).toLong(16)
            return if ((v % 10_000) / 10_000.0 < 0.15) "val" else "train"
        }
    }
}
