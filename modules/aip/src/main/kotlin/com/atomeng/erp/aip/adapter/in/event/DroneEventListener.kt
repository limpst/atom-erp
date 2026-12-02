package com.atomeng.erp.aip.adapter.`in`.event

import com.atomeng.common.events.EventEnvelope
import com.atomeng.common.events.IdempotentListener
import com.atomeng.erp.aip.adapter.out.persistence.AipJdbc
import com.atomeng.erp.aip.api.AipEvents
import com.atomeng.erp.aip.api.AipServiceCode
import com.atomeng.erp.aip.api.AipSubscriptionContracts.EqpFlightPlanCompleted
import com.atomeng.erp.aip.application.DroneVideoService
import com.atomeng.erp.aip.application.JobService
import com.atomeng.erp.aip.domain.DroneFrameRules
import com.fasterxml.jackson.databind.ObjectMapper
import java.sql.Timestamp
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

/**
 * 드론 파이프라인 구독 (V0065).
 * <ul>
 *   <li>`eqp.flight-plan.completed` → 비행 경로 읽기 모델(aip.drone_flight) upsert + 위치 없던 프레임 위치 보간(이벤트가 늦게 온 경우)</li>
 *   <li>`aip.inference.completed`(FRAME_EXTRACT) → 추출 프레임마다 기존 CRACK_DETECT Job(체인 CRACK_MEASURE, 우선순위 3 = 드론 대량).
 *       멱등 키 `drone-frame:{frameId}:crack` — 다시 받아도 Job 은 1개</li>
 * </ul>
 */
@Component
class DroneEventListener(
    private val db: AipJdbc,
    private val jobs: JobService,
    private val om: ObjectMapper,
) {

    @EventListener(condition = "#env.eventType == 'eqp.flight-plan.completed'")
    @IdempotentListener(consumer = FLIGHT_CONSUMER)
    fun onFlightCompleted(env: EventEnvelope) {
        val e = om.convertValue(env.payload, EqpFlightPlanCompleted::class.java)
        if (e.planId == null || e.flightLogId == null || e.projectId == null || e.startedAt == null || e.endedAt == null ||
            e.track.isNullOrEmpty()
        ) {
            return   // 계약상 모두 채워 보낸다 — 빠진 이벤트는 위치 계산에 쓸 수 없어 건너뜀
        }
        db.jdbc().update(
            """
            INSERT INTO aip.drone_flight(flight_plan_id, flight_log_id, project_id, equipment_id, pilot_id, site_name,
                   facility_name, started_at, ended_at, max_alt_m, track)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb)
            ON CONFLICT (flight_plan_id) DO UPDATE SET flight_log_id = EXCLUDED.flight_log_id, track = EXCLUDED.track,
                   started_at = EXCLUDED.started_at, ended_at = EXCLUDED.ended_at, max_alt_m = EXCLUDED.max_alt_m,
                   site_name = EXCLUDED.site_name, facility_name = EXCLUDED.facility_name, received_at = now()
            """.trimIndent(),
            e.planId, e.flightLogId, e.projectId, e.equipmentId, e.pilotId, e.siteName, e.facilityName,
            Timestamp.from(e.startedAt), Timestamp.from(e.endedAt), e.maxAltM, om.writeValueAsString(e.track))
        // 영상 프레임이 먼저 추출됐으면(이벤트 지연) 지금 위치를 채운다 — 텔레메트리 값은 건드리지 않음
        for (f in db.jdbc().queryForList(
            """
            SELECT f.id, f.t_ms, coalesce(v.recorded_at, ?) AS base
              FROM aip.drone_frame f JOIN aip.drone_video v ON v.id = f.video_id
             WHERE v.flight_plan_id = ? AND f.geo_source = 'NONE'
            """.trimIndent(), Timestamp.from(e.startedAt), e.planId)) {
            val at = AipJdbc.instant(f, "base")?.plusMillis((f["t_ms"] as Number).toLong())
            val p = DroneFrameRules.locate(e.track, e.startedAt, e.endedAt, at) ?: continue
            db.jdbc().update(
                "UPDATE aip.drone_frame SET lat = ?, lng = ?, alt_m = ?, geo_source = 'TRACK_INTERPOLATED', " +
                    "captured_at = coalesce(captured_at, ?) WHERE id = ?",
                p.lat, p.lng, p.altM, at?.let { Timestamp.from(it) }, f["id"])
        }
    }

    @EventListener(condition = "#env.eventType == 'aip.inference.completed'")
    @IdempotentListener(consumer = CRACK_CONSUMER)
    fun onInferenceCompleted(env: EventEnvelope) {
        val e = om.convertValue(env.payload, AipEvents.InferenceCompleted::class.java)
        if (AipServiceCode.FRAME_EXTRACT.name != e.serviceCode || e.jobId == null) {
            return
        }
        val job = db.get("job", e.jobId)
        val project = AipJdbc.uuid(job, "project_id")
        for (f in db.jdbc().queryForList(
            "SELECT id, attachment_id, sha256 FROM aip.drone_frame WHERE extract_job_id = ? AND crack_job_id IS NULL " +
                "ORDER BY frame_index", e.jobId)) {
            val frameId = AipJdbc.uuid(f, "id")
            val params = AipJdbc.MAPPER.createObjectNode()
            params.putArray("chain").add("CRACK_MEASURE")
            params.put("minConfidence", 0.35)
            params.put("droneFrameId", frameId.toString())
            val created = jobs.create(JobService.CreateCommand(AipServiceCode.CRACK_DETECT, 3, project,
                listOf(JobService.InputRef(AipJdbc.uuid(f, "attachment_id"), AipJdbc.str(f, "sha256")?.trim())), params,
                "drone-frame:$frameId:crack", null, 3, DroneVideoService.REQUESTER, "ASYNC"), false)
            db.jdbc().update("UPDATE aip.drone_frame SET crack_job_id = ? WHERE id = ?", AipJdbc.uuid(created.job, "id"),
                frameId)
        }
    }

    companion object {
        const val FLIGHT_CONSUMER = "aip.drone-flight"
        const val CRACK_CONSUMER = "aip.drone-frame-crack"
    }
}
