package com.atomeng.erp.aip.application

import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.aip.adapter.out.persistence.AipJdbc
import com.atomeng.erp.aip.application.port.JobImageLoader
import com.atomeng.erp.aip.domain.AipCodes
import com.atomeng.erp.aip.domain.labeling.LabelAgreement
import com.atomeng.erp.core.api.AttachmentReadApi
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.node.ObjectNode
import java.math.BigDecimal
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.UUID
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 균열 라벨링 직무(장애인 표준사업장 × AI) — 라벨 과제 할당 · 제출 · 이중 라벨 합의 · 검수.
 * <ul>
 *   <li>라벨러(LABELER, aip:label-task:* SELF): 다음 과제 받기(한 번에 1건) · 사진 보기 · 제출 · 반납 · 오늘 작업량</li>
 *   <li>검수자(QA · SYSADMIN): 큐 조회 · 할당(aip:label-queue:*) · 합의 보기 · 판정(aip:adjudication:create)</li>
 * </ul>
 * 사진은 블러(얼굴 · 번호판) 완료된 것만 라벨러에게 보인다. 판정자 ≠ 라벨러(AIP-08, 두 제출자 모두 — DB 트리거 V0068).
 * 상태: OPEN → IN_PROGRESS(할당) → SUBMITTED(단일) | AGREED · ADJUDICATION(이중) → DONE · DISCARDED(판정).
 */
@Service
class LabelingService(
    private val db: AipJdbc,
    private val actor: CurrentActor,
    private val attachments: AttachmentReadApi,
    private val images: JobImageLoader,
    private val suggestions: SuggestionService,
    private val clock: Clock,
    @Value("\${atom.aip.labeling.min-iou:0.500}") private val minIou: BigDecimal,
    @Value("\${atom.aip.labeling.break-every-minutes:50}") private val breakEveryMinutes: Int,
) {

    /** 라벨러 제출 내용(정규화 좌표). 화면 요청 DTO 를 그대로 받는다 */
    class Submission(
        val crackType: String?,
        val confidence: String?,
        val boxes: List<List<Double>>?,
        val polygons: List<List<List<Double>>>?,
        val durationSec: Int?,
    )

    class Image(val bytes: ByteArray, val mimeType: String)

    // ------------------------------------------------------------------ 라벨러

    /** 내 과제(진행 중 + 오늘 제출) · 오늘 작업량 · 휴식 알림 간격 */
    fun mine(): Map<String, Any?> {
        val me = actor.actorIdOrSystem()
        val active = db.jdbc().queryForList(
            """
            SELECT t.id, t.status, t.priority_score, t.guideline_version, t.dual_label, t.created_at, a.slot, a.assigned_at
              FROM aip.label_assignment a JOIN aip.label_task t ON t.id = a.task_id
             WHERE a.labeler_id = ? AND a.released_at IS NULL
               AND NOT EXISTS (SELECT 1 FROM aip.label_submission s WHERE s.task_id = a.task_id AND s.labeler_id = a.labeler_id)
             ORDER BY a.assigned_at
            """.trimIndent(), me,
        ).map { taskView(it) }
        val (from, to) = todayRange()
        val today = db.jdbc().queryForMap(
            """
            SELECT count(*) AS submitted, coalesce(sum(duration_sec), 0) AS seconds
              FROM aip.label_submission WHERE labeler_id = ? AND submitted_at >= ?::timestamptz AND submitted_at < ?::timestamptz
            """.trimIndent(), me, from, to,
        )
        val recent = db.jdbc().queryForList(
            """
            SELECT s.task_id, s.crack_type, s.confidence, s.submitted_at, t.status
              FROM aip.label_submission s JOIN aip.label_task t ON t.id = s.task_id
             WHERE s.labeler_id = ? AND s.submitted_at >= ?::timestamptz AND s.submitted_at < ?::timestamptz
             ORDER BY s.submitted_at DESC LIMIT 50
            """.trimIndent(), me, from, to,
        ).map { r ->
            linkedMapOf<String, Any?>(
                "taskId" to r["task_id"], "crackType" to r["crack_type"], "confidence" to r["confidence"],
                "submittedAt" to r["submitted_at"], "taskStatus" to r["status"],
            )
        }
        val out = LinkedHashMap<String, Any?>()
        out["active"] = active
        out["today"] = linkedMapOf(
            "submitted" to (today["submitted"] as Number).toInt(),
            "activeSeconds" to (today["seconds"] as Number).toLong(),
            "recent" to recent,
        )
        out["breakEveryMinutes"] = breakEveryMinutes
        out["crackTypes"] = CRACK_TYPES
        out["confidences"] = CONFIDENCES
        return out
    }

    /**
     * 다음 과제 받기 — 진행 중인 내 과제가 있으면 그것을 돌려준다(한 번에 1건, 단계별 작업).
     * 없으면 우선순위가 높은 열린 과제 중 빈 slot 이 있고 블러가 끝난 것을 잠그고(SKIP LOCKED) 할당한다. 없으면 null.
     */
    @Transactional
    fun claimNext(): Map<String, Any?>? {
        val me = actor.actorIdOrSystem()
        val current = db.jdbc().queryForList(
            """
            SELECT a.task_id FROM aip.label_assignment a
             WHERE a.labeler_id = ? AND a.released_at IS NULL
               AND NOT EXISTS (SELECT 1 FROM aip.label_submission s WHERE s.task_id = a.task_id AND s.labeler_id = a.labeler_id)
             ORDER BY a.assigned_at LIMIT 1
            """.trimIndent(), UUID::class.java, me,
        )
        if (current.isNotEmpty()) {
            return task(current[0])
        }
        val candidates = db.jdbc().queryForList(
            """
            SELECT t.id FROM aip.label_task t
              JOIN aip.input_privacy p ON p.attachment_id = t.image_attachment_id AND p.blur_done
             WHERE t.status IN ('OPEN', 'IN_PROGRESS')
               AND (SELECT count(*) FROM aip.label_assignment a WHERE a.task_id = t.id AND a.released_at IS NULL)
                 + (SELECT count(*) FROM aip.label_submission s WHERE s.task_id = t.id
                      AND NOT EXISTS (SELECT 1 FROM aip.label_assignment a2 WHERE a2.task_id = s.task_id
                                        AND a2.labeler_id = s.labeler_id AND a2.released_at IS NULL))
                 < CASE WHEN t.dual_label THEN 2 ELSE 1 END
               AND NOT EXISTS (SELECT 1 FROM aip.label_assignment a WHERE a.task_id = t.id AND a.labeler_id = ?
                                 AND a.released_at IS NULL)
               AND NOT EXISTS (SELECT 1 FROM aip.label_submission s WHERE s.task_id = t.id AND s.labeler_id = ?)
             ORDER BY t.priority_score DESC, t.created_at, t.id
             LIMIT 1 FOR UPDATE OF t SKIP LOCKED
            """.trimIndent(), UUID::class.java, me, me,
        )
        if (candidates.isEmpty()) {
            return null
        }
        allocate(candidates[0], me, me)
        return task(candidates[0])
    }

    /** 내게 할당된(또는 내가 제출한) 과제 1건 */
    fun task(taskId: UUID): Map<String, Any?> {
        val me = actor.actorIdOrSystem()
        val rows = db.jdbc().queryForList(
            """
            SELECT t.id, t.status, t.priority_score, t.guideline_version, t.dual_label, t.created_at, a.slot, a.assigned_at
              FROM aip.label_task t JOIN aip.label_assignment a ON a.task_id = t.id AND a.labeler_id = ? AND a.released_at IS NULL
             WHERE t.id = ?
            """.trimIndent(), me, taskId,
        )
        if (rows.isEmpty()) {
            throw notMine(taskId)
        }
        val v = taskView(rows[0])
        val mine = db.jdbc().queryForList(
            "SELECT * FROM aip.label_submission WHERE task_id = ? AND labeler_id = ?", taskId, me)
        v["mySubmission"] = if (mine.isEmpty()) null else submissionView(mine[0])
        return v
    }

    /** 과제 사진(블러 완료 원본). 할당된 라벨러만 */
    fun image(taskId: UUID): Image {
        val me = actor.actorIdOrSystem()
        val n: Int = db.jdbc().queryForObject(
            "SELECT count(*) FROM aip.label_assignment WHERE task_id = ? AND labeler_id = ? AND released_at IS NULL",
            Int::class.javaObjectType, taskId, me) ?: 0
        if (n == 0) {
            throw notMine(taskId)
        }
        val t = db.get("label_task", taskId)
        val att = AipJdbc.uuid(t, "image_attachment_id")!!
        if (!suggestions.blurDone(att)) {
            throw DomainException(AipCodes.INVALID_TRANSITION, "블러가 끝나지 않은 사진은 라벨러에게 보이지 않습니다")
        }
        val a = attachments.find(att).orElseThrow { AipJdbc.notFound("attachment", att) }
        val mime = a.mimeType.lowercase(Locale.ROOT)
        if (!IMAGE_MIME.contains(mime)) {
            throw DomainException(AipCodes.INVALID, "이미지 첨부가 아닙니다: $mime")
        }
        return Image(images.load(att), mime)
    }

    /** 라벨 제출 — 할당된 slot 으로 1회. 이중 라벨은 두 번째 제출 때 합의를 계산한다 */
    @Transactional
    fun submit(taskId: UUID, req: Submission): Map<String, Any?> {
        val me = actor.actorIdOrSystem()
        val t = db.lock("label_task", taskId)
        val st = AipJdbc.str(t, "status")
        if (st !in setOf("OPEN", "IN_PROGRESS")) {
            throw DomainException(AipCodes.INVALID_TRANSITION, "제출할 수 없는 상태: $st").with("status", st)
        }
        val slot: List<Int> = db.jdbc().queryForList(
            "SELECT slot FROM aip.label_assignment WHERE task_id = ? AND labeler_id = ? AND released_at IS NULL",
            Int::class.javaObjectType, taskId, me).filterNotNull()
        if (slot.isEmpty()) {
            throw notMine(taskId)
        }
        val shapes = parse(req)
        val dup: Int = db.jdbc().queryForObject(
            "SELECT count(*) FROM aip.label_submission WHERE task_id = ? AND labeler_id = ?", Int::class.javaObjectType, taskId, me) ?: 0
        if (dup > 0) {
            throw DomainException(AipCodes.INVALID_TRANSITION, "이미 제출한 과제입니다")
        }
        db.jdbc().update(
            """
            INSERT INTO aip.label_submission(task_id, slot, labeler_id, crack_type, confidence, boxes, polygons, duration_sec)
            VALUES (?, ?, ?, ?, ?, ?::jsonb, ?::jsonb, ?)
            """.trimIndent(),
            taskId, slot[0], me, shapes.crackType, req.confidence!!.uppercase(Locale.ROOT),
            AipJdbc.json(shapes.boxes.map { listOf(it.x0, it.y0, it.x1, it.y1) }),
            AipJdbc.json(shapes.polygons.map { p -> p.points.map { listOf(it.first, it.second) } }),
            req.durationSec,
        )
        // 라벨 제출자(AIP-08 판정자 ≠ 라벨러) — 첫 제출자를 기록(이중 라벨의 두 번째 제출자는 V0068 트리거가 막는다)
        db.jdbc().update("UPDATE aip.label_task SET labeled_by = coalesce(labeled_by, ?) WHERE id = ?", me, taskId)
        val dual = true == t["dual_label"]
        val subs = submissions(taskId)
        val next = when {
            !dual -> "SUBMITTED"
            subs.size < 2 -> "IN_PROGRESS"
            else -> if (LabelAgreement.compare(shapesOf(subs[0]), shapesOf(subs[1]), minIou).agreed) "AGREED" else "ADJUDICATION"
        }
        db.jdbc().update("UPDATE aip.label_task SET status = ? WHERE id = ?", next, taskId)
        return task(taskId)
    }

    /** 반납(휴식 · 어려움) — 제출 전 할당만. 다른 할당 · 제출이 없으면 과제는 OPEN 으로 */
    @Transactional
    fun release(taskId: UUID): Map<String, Any?> {
        val me = actor.actorIdOrSystem()
        db.lock("label_task", taskId)
        val submitted: Int = db.jdbc().queryForObject(
            "SELECT count(*) FROM aip.label_submission WHERE task_id = ? AND labeler_id = ?", Int::class.javaObjectType, taskId, me) ?: 0
        if (submitted > 0) {
            throw DomainException(AipCodes.INVALID_TRANSITION, "제출한 과제는 반납할 수 없습니다")
        }
        val n = db.jdbc().update(
            "UPDATE aip.label_assignment SET released_at = now() WHERE task_id = ? AND labeler_id = ? AND released_at IS NULL",
            taskId, me)
        if (n == 0) {
            throw notMine(taskId)
        }
        refreshOpen(taskId)
        return mine()
    }

    // ------------------------------------------------------------------ 검수자(QA · SYSADMIN)

    /** 라벨 큐 — 상태 필터(없으면 판정 전 전부), 우선순위 순 */
    fun queue(status: String?): List<Map<String, Any?>> {
        val filter = status?.uppercase(Locale.ROOT)
        if (filter != null && filter !in TASK_STATUSES) {
            throw DomainException(AipCodes.INVALID, "status 는 ${TASK_STATUSES.joinToString(" · ")}")
        }
        val rows = db.jdbc().queryForList(
            """
            SELECT t.id, t.status, t.priority_score, t.guideline_version, t.dual_label, t.created_at, t.source,
                   coalesce(p.blur_done, false) AS blur_done,
                   (SELECT count(*) FROM aip.label_assignment a WHERE a.task_id = t.id AND a.released_at IS NULL) AS assigned,
                   (SELECT count(*) FROM aip.label_submission s WHERE s.task_id = t.id) AS submitted
              FROM aip.label_task t LEFT JOIN aip.input_privacy p ON p.attachment_id = t.image_attachment_id
             WHERE (?::text IS NULL AND t.status NOT IN ('DONE', 'DISCARDED')) OR t.status = ?::text
             ORDER BY t.priority_score DESC, t.created_at, t.id LIMIT 500
            """.trimIndent(), filter, filter,
        )
        return rows.map { r ->
            val v = taskView(r)
            v["source"] = r["source"]
            v["blurDone"] = r["blur_done"]
            v["assigned"] = (r["assigned"] as Number).toInt()
            v["submitted"] = (r["submitted"] as Number).toInt()
            v["needed"] = if (true == r["dual_label"]) 2 else 1
            v
        }
    }

    /** 할당 — 라벨러 1명을 빈 slot 에. dual=true 면 제출 전 과제를 이중 라벨로 바꾼다 */
    @Transactional
    fun assign(taskId: UUID, labelerId: UUID?, dual: Boolean?): Map<String, Any?> {
        if (labelerId == null) {
            throw DomainException(AipCodes.INVALID, "labelerId 필수")
        }
        val t = db.lock("label_task", taskId)
        val st = AipJdbc.str(t, "status")
        if (st !in setOf("OPEN", "IN_PROGRESS")) {
            throw DomainException(AipCodes.INVALID_TRANSITION, "할당할 수 없는 상태: $st").with("status", st)
        }
        if (!suggestions.blurDone(AipJdbc.uuid(t, "image_attachment_id"))) {
            throw DomainException(AipCodes.INVALID_TRANSITION, "블러가 끝나지 않은 사진은 라벨러에게 할당할 수 없습니다")
        }
        if (true == dual && true != t["dual_label"]) {
            db.jdbc().update("UPDATE aip.label_task SET dual_label = true WHERE id = ?", taskId)
        }
        allocate(taskId, labelerId, actor.actorIdOrSystem())
        return consensus(taskId)
    }

    /** 합의 보기 — 제출(최대 2) · 할당 · 비교 결과(같은 유형 · IoU · 합의) */
    fun consensus(taskId: UUID): Map<String, Any?> {
        val t = db.get("label_task", taskId)
        val subs = submissions(taskId)
        val out = taskView(t)
        out["source"] = t["source"]
        out["labeledBy"] = t["labeled_by"]
        out["assignments"] = db.jdbc().queryForList(
            "SELECT slot, labeler_id, assigned_by, assigned_at, released_at FROM aip.label_assignment WHERE task_id = ? " +
                "ORDER BY assigned_at", taskId,
        ).map { r ->
            linkedMapOf<String, Any?>(
                "slot" to r["slot"], "labelerId" to r["labeler_id"], "assignedBy" to r["assigned_by"],
                "assignedAt" to r["assigned_at"], "releasedAt" to r["released_at"],
            )
        }
        out["submissions"] = subs.map { submissionView(it) }
        out["agreement"] = if (subs.size == 2) {
            val r = LabelAgreement.compare(shapesOf(subs[0]), shapesOf(subs[1]), minIou)
            linkedMapOf<String, Any?>("sameType" to r.sameType, "iou" to r.iou, "agreed" to r.agreed, "minIou" to minIou)
        } else {
            null
        }
        val adj = db.jdbc().queryForList("SELECT * FROM aip.adjudication WHERE task_id = ?", taskId)
        out["adjudication"] = if (adj.isEmpty()) null else AipJdbc.clean(adj[0])
        return out
    }

    /**
     * 검수 판정 — 제출이 다 모인 과제(SUBMITTED · AGREED · ADJUDICATION)만. 승인은 최종 라벨을 하나 고른다:
     * submissionId 를 주면 그 제출, 없으면 단일 · 합의 과제의 slot 1 제출(불일치 ADJUDICATION 은 선택 필수).
     * 실제 기록은 기존 판정(SuggestionService.adjudicate — 판정자 ≠ 라벨러, DONE · DISCARDED)을 그대로 쓴다.
     */
    @Transactional
    fun review(taskId: UUID, approved: Boolean, submissionId: UUID?, card: String?): Map<String, Any?> {
        val t = db.lock("label_task", taskId)
        val st = AipJdbc.str(t, "status")
        if (st !in setOf("SUBMITTED", "AGREED", "ADJUDICATION")) {
            throw DomainException(AipCodes.INVALID_TRANSITION, "제출이 다 모이지 않은 과제: $st").with("status", st)
        }
        val me = actor.actorIdOrSystem()
        val subs = submissions(taskId)
        if (subs.any { AipJdbc.uuid(it, "labeler_id") == me }) {
            throw DomainException(AipCodes.SEGREGATION_OF_DUTIES, "자기 라벨은 판정할 수 없습니다(AIP-08)")
        }
        var chosen: Map<String, Any?>? = null
        if (approved) {
            chosen = if (submissionId != null) {
                subs.firstOrNull { AipJdbc.uuid(it, "id") == submissionId }
                    ?: throw DomainException(AipCodes.INVALID, "이 과제의 제출이 아닙니다: $submissionId")
            } else if ("ADJUDICATION" == st) {
                throw DomainException(AipCodes.INVALID, "불일치 과제는 최종 라벨(submissionId)을 골라야 합니다")
            } else {
                subs.first()
            }
        }
        val agreement = if (subs.size == 2) LabelAgreement.compare(shapesOf(subs[0]), shapesOf(subs[1]), minIou) else null
        val result: ObjectNode = AipJdbc.MAPPER.createObjectNode()
        if (chosen != null) {
            result.put("submissionId", chosen["id"].toString())
            result.put("crackType", chosen["crack_type"].toString())
            result.put("confidence", chosen["confidence"].toString())
            result.set<JsonNode>("boxes", AipJdbc.tree(chosen["boxes"]))
            result.set<JsonNode>("polygons", AipJdbc.tree(chosen["polygons"]))
        }
        result.put("guidelineVersion", AipJdbc.str(t, "guideline_version"))
        suggestions.adjudicate(taskId, approved, result, agreement?.iou, card)
        return consensus(taskId)
    }

    // ------------------------------------------------------------------ 내부

    private fun allocate(taskId: UUID, labelerId: UUID, assignedBy: UUID) {
        val t = db.get("label_task", taskId)
        val dual = true == t["dual_label"]
        val already: Int = db.jdbc().queryForObject(
            "SELECT count(*) FROM aip.label_assignment WHERE task_id = ? AND labeler_id = ? AND released_at IS NULL",
            Int::class.javaObjectType, taskId, labelerId) ?: 0
        val submitted: Int = db.jdbc().queryForObject(
            "SELECT count(*) FROM aip.label_submission WHERE task_id = ? AND labeler_id = ?", Int::class.javaObjectType, taskId,
            labelerId) ?: 0
        if (already > 0 || submitted > 0) {
            throw DomainException(AipCodes.INVALID_TRANSITION, "이미 이 과제를 맡은 라벨러입니다")
        }
        val used: Set<Int> = db.jdbc().queryForList(
            """
            SELECT slot FROM aip.label_assignment WHERE task_id = ? AND released_at IS NULL
            UNION SELECT slot FROM aip.label_submission WHERE task_id = ?
            """.trimIndent(), Int::class.javaObjectType, taskId, taskId).filterNotNull().toSet()
        val free = (if (dual) listOf(1, 2) else listOf(1)).firstOrNull { it !in used }
            ?: throw DomainException(AipCodes.INVALID_TRANSITION, "빈 자리가 없는 과제입니다(라벨러 ${if (dual) 2 else 1}명)")
        db.jdbc().update(
            "INSERT INTO aip.label_assignment(task_id, slot, labeler_id, assigned_by) VALUES (?, ?, ?, ?)",
            taskId, free, labelerId, assignedBy)
        db.jdbc().update("UPDATE aip.label_task SET status = 'IN_PROGRESS' WHERE id = ? AND status = 'OPEN'", taskId)
    }

    private fun refreshOpen(taskId: UUID) {
        db.jdbc().update(
            """
            UPDATE aip.label_task t SET status = 'OPEN'
             WHERE t.id = ? AND t.status = 'IN_PROGRESS'
               AND NOT EXISTS (SELECT 1 FROM aip.label_assignment a WHERE a.task_id = t.id AND a.released_at IS NULL)
               AND NOT EXISTS (SELECT 1 FROM aip.label_submission s WHERE s.task_id = t.id)
            """.trimIndent(), taskId)
    }

    private fun submissions(taskId: UUID): List<Map<String, Any?>> =
        db.jdbc().queryForList("SELECT * FROM aip.label_submission WHERE task_id = ? ORDER BY slot", taskId)

    private fun parse(req: Submission): LabelAgreement.Shapes {
        val type = req.crackType?.uppercase(Locale.ROOT)
        if (type == null || type !in CRACK_TYPES) {
            throw DomainException(AipCodes.INVALID, "crackType 은 ${CRACK_TYPES.joinToString(" · ")}")
        }
        val conf = req.confidence?.uppercase(Locale.ROOT)
        if (conf == null || conf !in CONFIDENCES) {
            throw DomainException(AipCodes.INVALID, "confidence 는 ${CONFIDENCES.joinToString(" · ")}")
        }
        val boxes = (req.boxes ?: listOf()).map { b ->
            if (b.size != 4) throw DomainException(AipCodes.INVALID, "박스는 [x0, y0, x1, y1] 정규화 좌표")
            LabelAgreement.Box(b[0], b[1], b[2], b[3]).also {
                if (!it.valid()) throw DomainException(AipCodes.INVALID, "박스 좌표는 0~1, x0 < x1, y0 < y1")
            }
        }
        val polygons = (req.polygons ?: listOf()).map { p ->
            LabelAgreement.Polygon(p.map { pt ->
                if (pt.size != 2) throw DomainException(AipCodes.INVALID, "다각형 꼭짓점은 [u, v]")
                pt[0] to pt[1]
            }).also {
                if (!it.valid()) throw DomainException(AipCodes.INVALID, "다각형은 꼭짓점 3~500개, 좌표 0~1")
            }
        }
        if (boxes.size + polygons.size > MAX_SHAPES) {
            throw DomainException(AipCodes.INVALID, "도형은 ${MAX_SHAPES}개까지")
        }
        if ("NONE" == type && (boxes.isNotEmpty() || polygons.isNotEmpty())) {
            throw DomainException(AipCodes.INVALID, "균열 없음(NONE)에는 도형을 넣지 않습니다")
        }
        if ("NONE" != type && boxes.isEmpty() && polygons.isEmpty()) {
            throw DomainException(AipCodes.INVALID, "균열 위치를 박스나 다각형으로 1개 이상 표시하세요")
        }
        return LabelAgreement.Shapes(type, boxes, polygons)
    }

    private fun shapesOf(row: Map<String, Any?>): LabelAgreement.Shapes {
        val boxes = AipJdbc.tree(row["boxes"]).map { b ->
            LabelAgreement.Box(b[0].asDouble(), b[1].asDouble(), b[2].asDouble(), b[3].asDouble())
        }
        val polygons = AipJdbc.tree(row["polygons"]).map { p -> LabelAgreement.Polygon(p.map { it[0].asDouble() to it[1].asDouble() }) }
        return LabelAgreement.Shapes(row["crack_type"].toString(), boxes, polygons)
    }

    private fun taskView(r: Map<String, Any?>): MutableMap<String, Any?> {
        val v = LinkedHashMap<String, Any?>()
        v["id"] = r["id"]
        v["status"] = r["status"]
        v["priorityScore"] = r["priority_score"]
        v["guidelineVersion"] = r["guideline_version"]
        v["dualLabel"] = r["dual_label"]
        v["createdAt"] = r["created_at"]
        if (r.containsKey("slot")) {
            v["slot"] = r["slot"]
            v["assignedAt"] = r["assigned_at"]
        }
        return v
    }

    private fun submissionView(r: Map<String, Any?>): Map<String, Any?> = linkedMapOf(
        "id" to r["id"], "slot" to r["slot"], "labelerId" to r["labeler_id"], "crackType" to r["crack_type"],
        "confidence" to r["confidence"], "boxes" to AipJdbc.tree(r["boxes"]), "polygons" to AipJdbc.tree(r["polygons"]),
        "durationSec" to r["duration_sec"], "submittedAt" to r["submitted_at"],
    )

    private fun todayRange(): Pair<String, String> {
        val d = LocalDate.now(clock.withZone(SEOUL))
        return d.atStartOfDay(SEOUL).toOffsetDateTime().toString() to d.plusDays(1).atStartOfDay(SEOUL).toOffsetDateTime().toString()
    }

    private fun notMine(taskId: UUID): DomainException =
        DomainException(AipCodes.NOT_FOUND, "내게 할당된 라벨 과제가 아닙니다: $taskId")

    companion object {
        @JvmField
        val CRACK_TYPES: List<String> = listOf("NONE", "HORIZONTAL", "VERTICAL", "DIAGONAL", "MAP", "OTHER")

        @JvmField
        val CONFIDENCES: List<String> = listOf("LOW", "MEDIUM", "HIGH")

        private val TASK_STATUSES = setOf("OPEN", "IN_PROGRESS", "SUBMITTED", "AGREED", "ADJUDICATION", "DONE", "DISCARDED")
        private val IMAGE_MIME: Set<String> = setOf("image/jpeg", "image/png", "image/webp")
        private val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")
        private const val MAX_SHAPES = 50
    }
}
