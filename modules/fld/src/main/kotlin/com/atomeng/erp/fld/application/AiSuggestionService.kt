package com.atomeng.erp.fld.application

import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.erp.aip.api.AipJobApi
import com.atomeng.erp.aip.api.AipServiceCode
import com.atomeng.erp.fld.adapter.out.persistence.FldJdbc
import com.atomeng.erp.fld.api.FldEvents
import com.atomeng.erp.fld.domain.DefectState
import com.atomeng.erp.fld.domain.Hlc
import com.atomeng.erp.fld.domain.StoredEvent
import com.atomeng.common.core.text.isBlankJava
import com.atomeng.common.core.text.trimJava
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.node.ObjectNode
import java.math.BigDecimal
import java.sql.Timestamp
import java.time.Clock
import java.time.Duration
import java.util.UUID
import org.springframework.stereotype.Service
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate

/**
 * AI 제안 (FR-FLD-012, BR-FLD-004, 05-IMPL Step 14 일부).
 * <ul>
 *   <li>분석 요청: 검증된 사진을 aip::api [AipJobApi] 동기 Job(CRACK_MEASURE)으로 보낸다 — 워커 미설정(기본)이면 DISABLED</li>
 *   <li>제안 첨부: fld.ai_suggestion + 서버 이벤트 AiSuggestionAttached(값은 attrs 가 아니라 제안에만 — 사람 수락 전 보고서 미반영)</li>
 *   <li>사람 확정 균열폭과 2배 이상 차이 → `fld.ai-suggestion.discrepancy`(QAR)</li>
 * </ul>
 * 결정(수락 · 수정 · 거절)은 앱이 오프라인 op(AiSuggestionDecided)로 보낸다(SyncService).
 */
@Service
class AiSuggestionService(
    private val fld: FldJdbc,
    private val access: FldAccess,
    private val aip: AipJobApi,
    private val discrepancy: AiDiscrepancyCheck,
    private val outbox: OutboxPublisher,
    private val actor: CurrentActor,
    private val clock: Clock,
    txManager: PlatformTransactionManager,
) {

    @JvmRecord
    data class Attach(
        val defectId: UUID?, val photoId: UUID?, val modelVersion: String?, val jobId: UUID?, val widthMm: BigDecimal?,
        val confidence: BigDecimal?, val result: JsonNode?,
    )

    private val tx: TransactionTemplate = TransactionTemplate(txManager)

    @Transactional
    fun attach(a: Attach): Map<String, Any?> {
        val events = fld.events(a.defectId)
        if (events.isEmpty()) {
            throw DomainException(FldErrors.NOT_FOUND, "결함 없음: " + a.defectId)
        }
        val s = DefectState.replay(a.defectId, events)
        val round = fld.round(s.roundId())
        if (a.modelVersion == null || a.modelVersion.isBlankJava()) {
            throw DomainException(FldErrors.INVALID, "modelVersion 필수")
        }
        if (a.photoId != null) {
            fld.one("사진", "SELECT id FROM fld.photo WHERE id = ? AND round_id = ?", a.photoId, round.id)
        }
        fld.jdbc().queryForObject("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", Any::class.java,
            "fld.round:" + round.id)
        val now = clock.instant()
        val id = UuidV7.next()
        val result: ObjectNode = if (a.result != null && a.result.isObject) a.result.deepCopy<JsonNode>() as ObjectNode
        else fld.om().createObjectNode()
        fld.jdbc().update(
            """
            INSERT INTO fld.ai_suggestion(id, defect_id, photo_id, round_id, model_version, job_id, result, width_mm,
                                          confidence, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?)
            """.trimIndent(), id, a.defectId, a.photoId, round.id,
            a.modelVersion, a.jobId, fld.json(result), a.widthMm, a.confidence, Timestamp.from(now),
        )
        val payload = fld.om().createObjectNode()
        payload.put("suggestionId", id.toString())
        payload.put("modelVersion", a.modelVersion)
        if (a.widthMm != null) {
            payload.put("widthMm", a.widthMm)
        }
        if (a.confidence != null) {
            payload.put("confidence", a.confidence)
        }
        if (a.photoId != null) {
            payload.put("photoId", a.photoId.toString())
        }
        val last: String? = s.versionVector().values.stream().max { x, y -> Hlc.compare(x, y) }.orElse(null)
        val hlc: Hlc = if (last == null) Hlc(now.toEpochMilli(), 0, SyncService.SERVER_NODE)
        else Hlc.parse(last).successor(now.toEpochMilli(), SyncService.SERVER_NODE)
        val opId = UuidV7.next()
        val seq = fld.appendEvent(opId, a.defectId, round.id, s.zoneId(), "AiSuggestionAttached", payload,
            hlc.pack(), SyncService.SERVER_DEVICE, actor.actorIdOrSystem(), false, now)
        s.apply(StoredEvent(seq, opId, a.defectId, round.id, s.zoneId(), "AiSuggestionAttached", payload,
            hlc.pack(), SyncService.SERVER_DEVICE, actor.actorIdOrSystem(), false, now))
        fld.upsertProjection(s)
        outbox.publish(FldEvents.DefectChanged(round.id, round.projectId, listOf(a.defectId!!), seq, seq, 1))
        val ratio = discrepancy.check(s, id, round.projectId)
        val m = mutableMapOf<String, Any?>()
        m["suggestionId"] = id
        m["defectId"] = a.defectId
        m["seq"] = seq
        m["defectStatus"] = s.status()
        m["discrepancyRatio"] = ratio
        return m
    }

    /** 검증된 사진 → AIP 동기 Job(CRACK_MEASURE). 워커 꺼짐 → status DISABLED(제안 없음, ERP 다른 기능 영향 없음) */
    fun analyze(photoId: UUID): Map<String, Any?> {
        val p = fld.one("사진",
            """
            SELECT p.id, p.defect_id, p.attachment_id, p.device_sha256, p.upload_state, r.project_id
              FROM fld.photo p JOIN fld.survey_round r ON r.id = p.round_id WHERE p.id = ?
            """.trimIndent(), photoId)
        val projectId = p["project_id"] as UUID?
        access.requireProject("fld:ai-suggestion:request", projectId)
        if ("VERIFIED" != p["upload_state"] || p["defect_id"] == null) {
            throw DomainException(FldErrors.INVALID, "결함에 연결된 검증(VERIFIED) 사진만 분석할 수 있습니다")
        }
        val m = mutableMapOf<String, Any?>()
        m["photoId"] = photoId
        if (!aip.enabled()) {
            m["status"] = "DISABLED"
            return m
        }
        val req = fld.om().createObjectNode()
        req.put("photoId", photoId.toString())
        req.put("attachmentId", p["attachment_id"].toString())
        req.put("sha256", (p["device_sha256"] as String).trimJava())
        val r: AipJobApi.SyncResult = try {
            aip.runSync(AipJobApi.SyncRequest(AipServiceCode.CRACK_MEASURE, "FLD", projectId,
                "fld-photo:$photoId", req, Duration.ofMinutes(2)))
        } catch (e: AipJobApi.AipUnavailableException) {
            m["status"] = if (e is AipJobApi.AipDisabledException) "DISABLED" else "UNAVAILABLE"
            m["message"] = e.message
            return m
        } catch (e: AipJobApi.AipTimeoutException) {
            m["status"] = "UNAVAILABLE"
            m["message"] = e.message
            return m
        }
        val out: JsonNode = r.output ?: fld.om().createObjectNode()
        // 워커 계약(services/aip-worker contract CRACK_MEASURE): components[].widthMaxMm — 스케일 없으면 폭 없음(MEASURE_REQUIRED)
        var width: BigDecimal? = null
        for (c in out.path("components")) {
            if (c.path("widthMaxMm").isNumber && (width == null || c.get("widthMaxMm").decimalValue() > width)) {
                width = c.get("widthMaxMm").decimalValue()
            }
        }
        val fWidth = width
        val conf: BigDecimal? = if (out.path("confidence").isNumber) out.get("confidence").decimalValue() else null
        val attached: Map<String, Any?> = tx.execute {
            attach(Attach(p["defect_id"] as UUID?, photoId,
                r.modelVersion ?: r.model.toString(), r.jobId, fWidth, conf, out))
        }!!
        m["status"] = "SUGGESTED"
        m.putAll(attached)
        return m
    }
}
