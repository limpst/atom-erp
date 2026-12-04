package com.atomeng.erp.aip.application

import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.aip.adapter.out.persistence.AipJdbc
import com.atomeng.erp.aip.application.port.JobImageLoader
import com.atomeng.erp.aip.domain.AipCodes
import com.atomeng.erp.core.api.AttachmentReadApi
import com.fasterxml.jackson.databind.JsonNode
import java.util.Locale
import java.util.UUID
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * AI 균열 검토 화면(Flutter "AI 균열 검토", 설계 11 SCR-AIP-01 제안 뷰어 · A6.2 · BR-AIP-001 · 012).
 * <ul>
 *   <li>사진 원본 보기: 서버 저장 원본(core 첨부, 해시 재확인 · 15MB 상한)을 사진이 속한 프로젝트 투입 인원에게만 돌려준다</li>
 *   <li>사진별 Job: 같은 사진으로 만든 균열 탐지 · 측정 Job(재요청 대신 기존 결과를 다시 보게)</li>
 *   <li>검토 묶음: 제안 + 원 Job 의 이미지 크기(오버레이 좌표계) + 결정(feedback diff) + 학습 데이터 경로 상태</li>
 *   <li>결함 초안 연결: 수락 · 수정된 제안에 FLD 결함 id 를 한 번만 기록(confirmed_defect_id, V0060 DB 규칙)</li>
 * </ul>
 * 프로젝트 범위 검사는 [AipAccess] 로 한다(PROJECT 역할 = 투입 인원, 프로젝트 없는 Job 은 요청자 본인).
 */
@Service
class CrackReviewService(
    private val db: AipJdbc,
    private val access: AipAccess,
    private val attachments: AttachmentReadApi,
    private val images: JobImageLoader,
    private val suggestions: SuggestionService,
) {

    /** 사진 원본(바이트 · MIME). 이미지 MIME 만 돌려준다 */
    class Photo(val bytes: ByteArray, val mimeType: String, val sha256: String)

    fun photo(attachmentId: UUID): Photo {
        val a = attachments.find(attachmentId)
            .orElseThrow { AipJdbc.notFound("attachment", attachmentId) }
        access.requireProject("aip:suggestion:read", a.projectId, if (a.projectId == null) a.createdBy else null)
        val mime = a.mimeType.lowercase(Locale.ROOT)
        if (!IMAGE_MIME.contains(mime)) {
            throw DomainException(AipCodes.INVALID, "이미지 첨부가 아닙니다: $mime")
        }
        return Photo(images.load(attachmentId), mime, a.sha256)
    }

    /** 이 사진을 입력으로 쓴 균열 Job(최근 순) — 범위는 사진 소속 프로젝트로 판정 */
    fun photoJobs(attachmentId: UUID): List<Map<String, Any?>> {
        val a = attachments.find(attachmentId)
            .orElseThrow { AipJdbc.notFound("attachment", attachmentId) }
        access.requireProject("aip:inference-job:read", a.projectId, if (a.projectId == null) a.createdBy else null)
        val probe = AipJdbc.MAPPER.createArrayNode()
        probe.addObject().put("attachmentId", attachmentId.toString())
        return db.jdbc().queryForList(
            """
            SELECT id, service_code, status, priority, attempts, max_attempts, progress_pct, project_id, requested_by,
                   queued_at, started_at, finished_at, error
              FROM aip.job
             WHERE input_refs @> ?::jsonb AND service_code IN ('CRACK_DETECT', 'CRACK_MEASURE')
             ORDER BY queued_at DESC, id DESC LIMIT 50
            """.trimIndent(), probe.toString(),
        ).filter { j ->
            access.allows("aip:inference-job:read", AipJdbc.uuid(j, "project_id"), AipJdbc.uuid(j, "requested_by"))
        }.map { j ->
            val v = LinkedHashMap<String, Any?>()
            v["id"] = j["id"]
            v["serviceCode"] = j["service_code"]
            v["status"] = j["status"]
            v["priority"] = j["priority"]
            v["attempts"] = j["attempts"]
            v["maxAttempts"] = j["max_attempts"]
            v["progressPct"] = j["progress_pct"]
            v["projectId"] = j["project_id"]
            v["queuedAt"] = j["queued_at"]
            v["startedAt"] = j["started_at"]
            v["finishedAt"] = j["finished_at"]
            v["error"] = if (j["error"] == null) null else AipJdbc.tree(j["error"])
            v
        }
    }

    /** 제안 1건 검토 묶음(오버레이 · 결정 · 학습 데이터 경로) */
    fun review(suggestionId: UUID): Map<String, Any?> {
        val s = suggestions.get(suggestionId)
        val job = db.get("job", AipJdbc.uuid(s, "job_id"))
        access.requireProject("aip:suggestion:read", AipJdbc.uuid(s, "project_id"), AipJdbc.uuid(job, "requested_by"))
        return reviewView(s, job)
    }

    /**
     * 결함 초안 연결 — 앱이 FLD 동기화로 만든 결함 id 를 기록한다. 결정 전(SUGGESTED) · 거절 · 만료 제안은 409,
     * 이미 다른 결함에 연결된 제안은 409, 같은 결함으로 다시 부르면 그대로(멱등).
     */
    @Transactional
    fun linkDefect(suggestionId: UUID, defectId: UUID?): Map<String, Any?> {
        if (defectId == null) {
            throw DomainException(AipCodes.INVALID, "defectId 필수")
        }
        val s = db.lock("suggestion", suggestionId)
        val job = db.get("job", AipJdbc.uuid(s, "job_id"))
        access.requireProject("aip:suggestion:update", AipJdbc.uuid(s, "project_id"), AipJdbc.uuid(job, "requested_by"))
        val status = AipJdbc.str(s, "status")
        if ("ACCEPTED" != status && "MODIFIED" != status) {
            throw DomainException(AipCodes.INVALID_TRANSITION, "수락 · 수정된 제안만 결함 초안에 연결할 수 있습니다: $status")
                .with("status", status)
        }
        val current = AipJdbc.uuid(s, "confirmed_defect_id")
        if (current != null && current != defectId) {
            throw DomainException(AipCodes.INVALID_TRANSITION, "이미 다른 결함에 연결된 제안입니다: $current")
                .with("confirmedDefectId", current.toString())
        }
        if (current == null) {
            db.jdbc().update("UPDATE aip.suggestion SET confirmed_defect_id = ? WHERE id = ?", defectId, suggestionId)
        }
        return reviewView(db.get("suggestion", suggestionId), job)
    }

    private fun reviewView(s: Map<String, Any?>, job: Map<String, Any?>): Map<String, Any?> {
        val out = LinkedHashMap<String, Any?>()
        out["suggestion"] = AipJdbc.clean(s)
        val result: JsonNode = AipJdbc.tree(job["result_ref"])
        val image = result.path("measure").path("image")
        val view = LinkedHashMap<String, Any?>()
        view["jobId"] = job["id"]
        view["serviceCode"] = job["service_code"]
        view["status"] = job["status"]
        view["imageWidth"] = if (image.path("width").isNumber) image.path("width").asInt() else null
        view["imageHeight"] = if (image.path("height").isNumber) image.path("height").asInt() else null
        view["scaleSource"] = if (image.path("scaleSource").isTextual) image.path("scaleSource").asText() else null
        view["bboxOrder"] = "r0,c0,r1,c1"   // 워커 measure.components()[].bbox = (min_row, min_col, max_row, max_col)
        out["job"] = view
        val fb: List<Map<String, Any?>> = db.jdbc().queryForList(
            "SELECT * FROM aip.feedback WHERE suggestion_id = ?", AipJdbc.uuid(s, "id"))
        val feedback = if (fb.isEmpty()) null else AipJdbc.clean(fb[0])
        out["feedback"] = feedback
        var task: Map<String, Any?>? = null
        if (feedback != null) {
            val t: List<Map<String, Any?>> = db.jdbc().queryForList(
                "SELECT id, status, priority_score, guideline_version, created_at FROM aip.label_task WHERE feedback_id = ?",
                feedback["id"])
            task = if (t.isEmpty()) null else AipJdbc.clean(t[0])
        }
        out["labelTask"] = task
        out["training"] = trainingPath(s, feedback, task)
        return out
    }

    /**
     * 학습 데이터 경로(BR-AIP-005 · 012) — 결정 → 피드백(diff) → (동의 ∧ 블러) 라벨 큐 → 검수 승인 → 데이터셋 커밋 때만
     * training_eligible=true. 화면이 "지금 어디까지 왔고 무엇이 막고 있나" 를 보여 주도록 단계와 막힌 이유를 돌려준다.
     */
    private fun trainingPath(s: Map<String, Any?>, feedback: Map<String, Any?>?, task: Map<String, Any?>?): Map<String, Any?> {
        val consent = suggestions.consent(AipJdbc.uuid(s, "project_id"))
        val blur = suggestions.blurDone(AipJdbc.uuid(s, "photo_attachment_id"))
        val stage = when {
            feedback == null -> "UNDECIDED"
            true == feedback["training_eligible"] -> "COMMITTED"
            task == null -> "NOT_QUEUED"
            "DONE" == task["status"] -> "ADJUDICATED"
            "DISCARDED" == task["status"] -> "DISCARDED"
            else -> "LABEL_QUEUE"
        }
        val blockers = ArrayList<String>()
        if (!consent) {
            blockers.add("NO_PROJECT_CONSENT")
        }
        if (!blur) {
            blockers.add("BLUR_NOT_DONE")
        }
        if (feedback != null && task == null && consent && blur && "ACCEPTED" == feedback["decision"]) {
            blockers.add("ACCEPT_NOT_SAMPLED")   // 수락은 결정론 표본(기본 20%)만 라벨 큐
        }
        val m = LinkedHashMap<String, Any?>()
        m["stage"] = stage
        m["consent"] = consent
        m["blurDone"] = blur
        m["blockers"] = blockers
        m["trainingEligible"] = feedback != null && true == feedback["training_eligible"]
        m["datasetVersionId"] = feedback?.get("committed_dataset_id")
        return m
    }

    companion object {
        private val IMAGE_MIME: Set<String> = setOf("image/jpeg", "image/png", "image/webp")
    }
}
