package com.atomeng.erp.aip.application

import com.atomeng.erp.aip.adapter.out.persistence.AipJdbc
import com.fasterxml.jackson.databind.JsonNode
import java.sql.Timestamp
import java.time.Duration
import java.time.Instant
import java.util.UUID
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

/**
 * 추론 감사 (BR-AIP-009 · FR-AIP-020, TC-AIP-017). aip.inference_audit 는 월 파티션(PK (job_id, created_at)) · append-only 이고,
 * aip.job FK 를 두지 않는 대신 성공 Job 에 감사 행이 없으면 누락 탐지 배치가 aip.audit_gap_alert 에 남기고 경고 로그를 낸다.
 * 파티션은 pg_partman 대신 aip.ensure_audit_partition() 으로 현재월 + 3개월을 미리 만든다(36개월 보존 DETACH 는 후속).
 */
@Service
class InferenceAuditService(private val db: AipJdbc) {

    /** 감사 1행 — model · adapter · prompt 버전, 입력/출력 해시, params(이미지 본문 제외), provenance, 지연 */
    @JvmRecord
    data class Entry(
        val jobId: UUID?, val serviceCode: String?, val modelName: String?, val modelVersion: String?, val adapter: String?,
        val promptKey: String?, val promptVersion: String?, val inputSha256: String?, val outputSha256: String?,
        val params: JsonNode?, val provenance: JsonNode?, val retrievedChunkIds: List<String>?, val latencyMs: Int?,
    )

    @Transactional(propagation = Propagation.MANDATORY)
    fun record(e: Entry) {
        recordAt(e, null)
    }

    /** createdAt 지정(시험 · 이관용) — null 이면 DB now() */
    @Transactional(propagation = Propagation.MANDATORY)
    fun recordAt(e: Entry, createdAt: Instant?) {
        val at: Timestamp? = if (createdAt == null) null else Timestamp.from(createdAt)
        db.jdbc().queryForObject("SELECT aip.ensure_audit_partition(coalesce(?::timestamptz, now())::date)", Boolean::class.javaObjectType,
            at)
        db.jdbc().update(
            """
            INSERT INTO aip.inference_audit(job_id, created_at, service_code, model_name, model_version, adapter,
                   prompt_key, prompt_version, input_sha256, output_sha256, params, provenance, retrieved_chunk_ids,
                   latency_ms)
            VALUES (?, coalesce(?::timestamptz, now()), ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?::jsonb, ?::text[], ?)
            """.trimIndent(),
            e.jobId, at, e.serviceCode, e.modelName, e.modelVersion, e.adapter, e.promptKey,
            e.promptVersion, e.inputSha256, e.outputSha256, e.params?.toString(),
            if (e.provenance == null || e.provenance.isNull) null else e.provenance.toString(),
            if (e.retrievedChunkIds == null) null else "{" + e.retrievedChunkIds.joinToString(",") + "}",
            e.latencyMs,
        )
    }

    /** 현재월 + months 개월 파티션 보장 — 새로 만든 수 */
    @Transactional
    fun ensurePartitions(monthsAhead: Int): Int {
        val n: Int? = db.jdbc().queryForObject(
            """
            SELECT count(*) FILTER (WHERE created) FROM (
              SELECT aip.ensure_audit_partition((now() + make_interval(months => m))::date) AS created
                FROM generate_series(0, ?) AS m) t
            """.trimIndent(), Int::class.javaObjectType, monthsAhead,
        )
        return n ?: 0
    }

    /** 누락 탐지: grace 이전에 끝난 성공 Job 중 감사 행이 없는 것 → 경보 기록(멱등) · 새로 찾은 jobId 목록 */
    @Transactional
    fun detectGaps(grace: Duration): List<UUID> {
        val found: List<UUID> = db.jdbc().queryForList(
            """
            INSERT INTO aip.audit_gap_alert(job_id)
            SELECT j.id FROM aip.job j
             WHERE j.status = 'SUCCEEDED' AND j.finished_at < now() - make_interval(secs => ?)
               AND NOT EXISTS (SELECT 1 FROM aip.inference_audit a WHERE a.job_id = j.id)
            ON CONFLICT (job_id) DO NOTHING
            RETURNING job_id
            """.trimIndent(), UUID::class.java, grace.toSeconds().toDouble(),
        )
        if (!found.isEmpty()) {
            log.warn("AIP 감사 누락 탐지 {}건(BR-AIP-009): {}", found.size, found)
        }
        return found
    }

    fun query(jobId: UUID?, projectId: UUID?, from: Instant?, to: Instant?): List<Map<String, Any?>> =
        db.jdbc().queryForList(
            """
            SELECT a.job_id, a.created_at, a.service_code, a.model_name, a.model_version, a.adapter, a.prompt_key,
                   a.prompt_version, a.input_sha256, a.output_sha256, a.params, a.provenance, a.latency_ms,
                   a.tableoid::regclass::text AS partition_name, j.project_id, j.requested_by
              FROM aip.inference_audit a JOIN aip.job j ON j.id = a.job_id
             WHERE (?::uuid IS NULL OR a.job_id = ?) AND (?::uuid IS NULL OR j.project_id = ?)
               AND a.created_at >= coalesce(?::timestamptz, '-infinity') AND a.created_at < coalesce(?::timestamptz, 'infinity')
             ORDER BY a.created_at DESC LIMIT 500
            """.trimIndent(), jobId, jobId, projectId, projectId,
            if (from == null) null else Timestamp.from(from), if (to == null) null else Timestamp.from(to),
        )

    private companion object {
        val log = LoggerFactory.getLogger(InferenceAuditService::class.java)
    }
}
