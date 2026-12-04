package com.atomeng.erp.fld.adapter.out.persistence

import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.fld.application.FldErrors
import com.atomeng.erp.fld.domain.DefectState
import com.atomeng.erp.fld.domain.StoredEvent
import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import java.sql.ResultSet
import java.sql.Timestamp
import java.time.Instant
import java.util.Optional
import java.util.UUID
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Repository

/**
 * fld 스키마 JDBC — 이벤트 저장소(append) · 프로젝션 upsert · 공통 변환. append-only 테이블이 많아 JPA 대신 JDBC
 * (HRQ · EQP · RPT · DEM 과 같은 방식). defect_event 에는 UPDATE · DELETE 문을 두지 않는다(DB 트리거도 거부).
 */
@Repository
class FldJdbc(private val jdbc: JdbcTemplate, private val om: ObjectMapper) {

    @JvmRecord
    data class Round(
        val id: UUID?, val projectId: UUID?, val buildingId: UUID?, val roundNo: Int, val surveyType: String?,
        val evidenceMode: Boolean, val status: String?, val completedAt: Instant?,
    )

    @JvmRecord
    data class Zone(
        val id: UUID?, val roundId: UUID?, val name: String?, val assigneeId: UUID?, val status: String?, val floorNodeId: UUID?,
        val sheetId: UUID? = null,
    ) {
        fun locked(): Boolean = "LOCKED" == status
    }

    fun jdbc(): JdbcTemplate = jdbc

    fun om(): ObjectMapper = om

    fun json(o: Any?): String? {
        try {
            return if (o == null) null else om.writeValueAsString(o)
        } catch (e: JsonProcessingException) {
            throw DomainException(FldErrors.INVALID, "JSON 직렬화 오류")
        }
    }

    fun tree(json: String?): JsonNode? {
        try {
            return if (json == null) null else om.readTree(json)
        } catch (e: JsonProcessingException) {
            throw IllegalStateException("저장된 JSON 오류", e)
        }
    }

    fun one(what: String, sql: String, vararg args: Any?): MutableMap<String, Any?> {
        val rows: List<MutableMap<String, Any?>> = jdbc.queryForList(sql, *args)
        if (rows.isEmpty()) {
            throw DomainException(FldErrors.NOT_FOUND, "$what 없음")
        }
        return rows[0]
    }

    // ------------------------------------------------------------------ 회차 · 구역

    fun findRound(id: UUID?): Optional<Round> =
        jdbc.query("SELECT * FROM fld.survey_round WHERE id = ?", ROUND, id).stream().findFirst()

    fun round(id: UUID?): Round = findRound(id).orElseThrow { DomainException(FldErrors.NOT_FOUND, "조사 회차 없음: $id") }

    fun findZone(id: UUID?): Optional<Zone> =
        jdbc.query("SELECT * FROM fld.zone_assignment WHERE id = ?", ZONE, id).stream().findFirst()

    fun zone(id: UUID?): Zone = findZone(id).orElseThrow { DomainException(FldErrors.NOT_FOUND, "구역 없음: $id") }

    fun zones(roundId: UUID?): List<Zone> =
        jdbc.query("SELECT * FROM fld.zone_assignment WHERE round_id = ? ORDER BY zone_name", ZONE, roundId)

    /** 결함 번호 채번 CRK-0001 (INSERT … ON CONFLICT 카운터, max()+1 금지) */
    fun nextCode(roundId: UUID?, typeCode: String?): String {
        val seq: Int? = jdbc.queryForObject(
            """
            INSERT INTO fld.code_counter(round_id, type_code, last_seq) VALUES (?, ?, 1)
            ON CONFLICT (round_id, type_code) DO UPDATE SET last_seq = fld.code_counter.last_seq + 1
            RETURNING last_seq
            """.trimIndent(), Int::class.javaObjectType, roundId, typeCode,
        )
        return "%s-%04d".format(typeCode, seq)
    }

    // ------------------------------------------------------------------ 이벤트 저장소

    fun appendEvent(opId: UUID?, defectId: UUID?, roundId: UUID?, zoneId: UUID?, eventType: String?, payload: JsonNode?,
                    hlc: String?, deviceId: UUID?, actorId: UUID?, afterLock: Boolean, receivedAt: Instant?): Long {
        val seq: Long? = jdbc.queryForObject(
            """
            INSERT INTO fld.defect_event(op_id, defect_id, round_id, zone_id, event_type, payload, hlc, device_id,
                                         actor_id, after_lock, received_at)
            VALUES (?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?, ?, ?) RETURNING seq
            """.trimIndent(), Long::class.javaObjectType, opId, defectId, roundId,
            zoneId, eventType, json(payload), hlc, deviceId, actorId, afterLock, ts(receivedAt),
        )
        return seq ?: -1
    }

    private fun event(rs: ResultSet): StoredEvent = StoredEvent(rs.getLong("seq"), rs.getObject("op_id", UUID::class.java),
        rs.getObject("defect_id", UUID::class.java), rs.getObject("round_id", UUID::class.java),
        rs.getObject("zone_id", UUID::class.java), rs.getString("event_type"), tree(rs.getString("payload")),
        rs.getString("hlc"), rs.getObject("device_id", UUID::class.java), rs.getObject("actor_id", UUID::class.java),
        rs.getBoolean("after_lock"), rs.getTimestamp("received_at").toInstant())

    private val eventMapper = RowMapper { rs, _ -> event(rs) }

    fun events(defectId: UUID?): List<StoredEvent> =
        jdbc.query("SELECT * FROM fld.defect_event WHERE defect_id = ? ORDER BY seq", eventMapper, defectId)

    /** 시점 재현(FR-FLD-020): 서버 수신 시각 ≤ asOf 인 이벤트 */
    fun eventsAsOf(defectId: UUID?, asOf: Instant?): List<StoredEvent> =
        jdbc.query("SELECT * FROM fld.defect_event WHERE defect_id = ? AND received_at <= ? ORDER BY seq",
            eventMapper, defectId, ts(asOf))

    fun roundEvents(roundId: UUID?): List<StoredEvent> =
        jdbc.query("SELECT * FROM fld.defect_event WHERE round_id = ? ORDER BY seq", eventMapper, roundId)

    /** change feed — seq &gt; since, 자기 기기 제외, 가시성 지연 창(received_at ≤ cutoff) */
    fun feed(roundId: UUID?, since: Long, excludeDevice: UUID?, cutoff: Instant?, limit: Int): List<StoredEvent> =
        jdbc.query(
            """
            SELECT * FROM fld.defect_event
             WHERE round_id = ? AND seq > ? AND (?::uuid IS NULL OR device_id <> ?::uuid) AND received_at <= ?
             ORDER BY seq LIMIT ?
            """.trimIndent(), eventMapper, roundId, since, excludeDevice, excludeDevice, ts(cutoff), limit,
        )

    fun maxSeq(roundId: UUID?): Long {
        val v: Long? = jdbc.queryForObject("SELECT max(seq) FROM fld.defect_event WHERE round_id = ?",
            Long::class.javaObjectType, roundId)
        return v ?: 0
    }

    // ------------------------------------------------------------------ 프로젝션

    fun upsertProjection(s: DefectState) {
        jdbc.update(
            """
            INSERT INTO fld.defect_current(id, round_id, zone_id, code, location_node_id, sheet_id, sheet_version,
                   type_code, subtype_code, geom_norm, attrs, measure_meta, field_hlc, version_vector, photos,
                   voice_memos, ai_pending, status, removed_reason, version, last_seq, created_by, created_device,
                   updated_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?::jsonb, ?::jsonb, ?::jsonb, ?::jsonb, ?::jsonb, ?::jsonb,
                    ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (id) DO UPDATE SET zone_id = EXCLUDED.zone_id, location_node_id = EXCLUDED.location_node_id,
                   sheet_id = EXCLUDED.sheet_id, sheet_version = EXCLUDED.sheet_version,
                   type_code = EXCLUDED.type_code, subtype_code = EXCLUDED.subtype_code,
                   geom_norm = EXCLUDED.geom_norm, attrs = EXCLUDED.attrs, measure_meta = EXCLUDED.measure_meta,
                   field_hlc = EXCLUDED.field_hlc, version_vector = EXCLUDED.version_vector,
                   photos = EXCLUDED.photos, voice_memos = EXCLUDED.voice_memos, ai_pending = EXCLUDED.ai_pending,
                   status = EXCLUDED.status, removed_reason = EXCLUDED.removed_reason, version = EXCLUDED.version,
                   last_seq = EXCLUDED.last_seq, updated_at = EXCLUDED.updated_at
            """.trimIndent(),
            s.id(), s.roundId(), s.zoneId(), s.code(), s.locationNodeId(), s.sheetId(), s.sheetVersion(),
            s.typeCode(), s.subtypeCode(), json(s.geomNorm()), json(s.attrs()), json(s.measureMeta()),
            json(s.fieldHlcMap()), json(s.versionVector()), json(s.attachedPhotos()), json(s.voiceMemos()),
            s.aiPending(), s.status(), s.removedReason(), s.version(), s.lastSeq(), s.createdBy(),
            s.createdDevice(), ts(s.updatedAt()),
        )
    }

    fun defectRow(id: UUID?): Optional<MutableMap<String, Any?>> {
        val rows: List<MutableMap<String, Any?>> = jdbc.queryForList("SELECT * FROM fld.defect_current WHERE id = ?", id)
        return rows.stream().findFirst()
    }

    companion object {
        @JvmStatic
        fun ts(x: Instant?): Timestamp? = if (x == null) null else Timestamp.from(x)

        @JvmStatic
        fun inst(v: Any?): Instant? = if (v == null) null else (v as Timestamp).toInstant()

        private fun mapRound(rs: ResultSet): Round {
            val c: Timestamp? = rs.getTimestamp("completed_at")
            return Round(rs.getObject("id", UUID::class.java), rs.getObject("project_id", UUID::class.java),
                rs.getObject("building_id", UUID::class.java), rs.getInt("round_no"), rs.getString("survey_type"),
                rs.getBoolean("evidence_mode"), rs.getString("status"), c?.toInstant())
        }

        private fun mapZone(rs: ResultSet): Zone = Zone(rs.getObject("id", UUID::class.java), rs.getObject("round_id", UUID::class.java),
            rs.getString("zone_name"), rs.getObject("assignee_id", UUID::class.java), rs.getString("status"),
            rs.getObject("floor_node_id", UUID::class.java), rs.getObject("sheet_id", UUID::class.java))

        private val ROUND = RowMapper { rs, _ -> mapRound(rs) }
        private val ZONE = RowMapper { rs, _ -> mapZone(rs) }
    }
}
