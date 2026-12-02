package com.atomeng.erp.fld.application

import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.erp.core.api.AttachmentIngestApi
import com.atomeng.erp.eqp.api.CalibrationValidityPort
import com.atomeng.erp.eqp.api.CalibrationValidityPort.ValidityResult
import com.atomeng.erp.eqp.api.MeasurementTracePort
import com.atomeng.erp.fac.api.FacQueryApi
import com.atomeng.erp.fld.adapter.out.persistence.FldJdbc
import com.atomeng.erp.fld.adapter.out.persistence.FldJdbc.Round
import com.atomeng.erp.fld.adapter.out.persistence.FldJdbc.Zone
import com.atomeng.erp.fld.api.FldEvents
import com.atomeng.erp.fld.domain.DefectState
import com.atomeng.erp.fld.domain.DefectTypes
import com.atomeng.erp.fld.domain.Hlc
import com.atomeng.erp.fld.domain.StoredEvent
import com.atomeng.common.core.text.isBlankJava
import com.atomeng.common.core.text.splitJava
import com.atomeng.common.core.text.trimJava
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.node.ObjectNode
import java.math.BigDecimal
import java.nio.charset.StandardCharsets
import java.sql.Timestamp
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeParseException
import java.util.Base64
import java.util.Collections
import java.util.Locale
import java.util.UUID
import java.util.regex.Pattern
import org.springframework.stereotype.Service
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.TransactionDefinition
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate

/**
 * 오프라인 동기화 프로토콜 서버 (설계 B4 · B5.1 · B7.2, 05-IMPL Step 10 · 11 · 13 일부 · 14 일부).
 *
 * push: 회차 단위 advisory lock 으로 직렬화한 한 트랜잭션에서 op 를 HLC 순(요청 순)으로 처리한다. op 별 판정:
 * <ul>
 *   <li>DUPLICATE — 같은 clientOpId 가 이미 처리됨(이벤트 중복 0, TC-FLD-002). CONFLICT · REJECTED 였던 op 는 같은 판정을 다시 돌려준다</li>
 *   <li>REJECTED — 형식 · 권한 · 잠금(BR-FLD-009) · 위치 노드(fac::api) · 장비 미기재 등. 이벤트로 저장하지 않는다</li>
 *   <li>CONFLICT — 측정값(MANUAL) · 기하(5분) · 삭제 뒤 측정(REMOVE_WINS) 필드에 clientLastPulledSeq(또는 op.baseSeq) 이후
 *       다른 기기 변경이 있으면 sync_conflict 를 만들고 이벤트는 저장하지 않는다(TC-FLD-003). 그 외 필드는 HLC LWW 로 자동 수렴(TC-FLD-004)</li>
 *   <li>ACCEPTED — defect_event INSERT + 같은 트랜잭션에서 프로젝션 갱신. 측정값은 eqp::api 로 측정일 기준 재검증 →
 *       무효면 provisional(잠정) 로 저장하고 attrs 에 반영하지 않는다(BR-FLD-008, TC-FLD-014), 유효면 eqp 측정 추적 행</li>
 * </ul>
 * pull: change token(또는 sinceSeq) 이후 다른 기기 이벤트를 seq 순으로, 가시성 지연 창 이전 것만 돌려준다. 재업로드 지시 ·
 * 내 미해결 충돌을 함께 싣는다.
 */
@Service
class SyncService(
    private val fld: FldJdbc,
    private val access: FldAccess,
    private val props: FldProperties,
    private val fac: FacQueryApi,
    private val calibration: CalibrationValidityPort,
    private val traces: MeasurementTracePort,
    private val attachments: AttachmentIngestApi,
    private val discrepancy: AiDiscrepancyCheck,
    private val outbox: OutboxPublisher,
    private val actor: CurrentActor,
    private val clock: Clock,
    txManager: PlatformTransactionManager,
) {

    @JvmRecord
    data class PushOp(
        val opId: UUID?, val defectId: UUID?, val eventType: String?, val hlc: String?, val baseSeq: Long?,
        val lockOverrideReason: String?, val payload: JsonNode?,
    )

    @JvmRecord
    data class PushRequest(val deviceId: UUID?, val roundId: UUID?, val clientLastPulledSeq: Long, val ops: List<PushOp>?)

    @JvmRecord
    data class Resolve(val opId: UUID?, val deviceId: UUID?, val hlc: String?, val resolution: String?, val merged: JsonNode?)

    private val isolatedRead: TransactionTemplate = TransactionTemplate(txManager).also {
        it.propagationBehavior = TransactionDefinition.PROPAGATION_REQUIRES_NEW
        it.isReadOnly = true
    }

    // ================================================================== push

    /** 배치 안에서 결함별 상태 캐시(리플레이 1회) + 배치 시작 시점 상태(fld.defect.recorded 전이 판정) */
    private inner class Batch(
        val round: Round,
        val deviceId: UUID?,
        val actorId: UUID,
        val since: Long,
        val now: Instant,
    ) {
        val states = mutableMapOf<UUID, DefectState>()
        val before = mutableMapOf<UUID, Array<String?>>()   // [status, locationNodeId]
        val results = mutableMapOf<UUID, Map<String, Any?>>()   // opId → 첫 판정(배치 안 중복 판정용)
        val ordered = mutableListOf<Map<String, Any?>>()          // 요청 순서 그대로의 응답
        val opRows = mutableListOf<Array<Any?>>()
        val touched = mutableSetOf<UUID>()
        var fromSeq = Long.MAX_VALUE
        var toSeq = -1L
        var accepted = 0
        var duplicates = 0
        var conflicts = 0
        var rejected = 0

        fun state(defectId: UUID): DefectState = states.computeIfAbsent(defectId) { id ->
            val s = DefectState.replay(id, fld.events(id))
            before[id] = arrayOf(if (s.created()) s.status() else null, s.locationNodeId()?.toString())
            s
        }
    }

    /** op 단위 거부 — 이벤트 저장 없이 REJECTED(트랜잭션은 계속) */
    private class Reject(val reason: String, message: String?) : RuntimeException(message, null, false, false) {
        private companion object {
            private const val serialVersionUID = 1L
        }
    }

    @Transactional
    fun push(req: PushRequest): Map<String, Any?> {
        if (req.ops == null || req.ops.isEmpty()) {
            throw DomainException(FldErrors.INVALID, "ops 가 비어 있습니다")
        }
        if (req.ops.size > props.sync().maxOps()!!) {
            throw DomainException(FldErrors.INVALID, "push 배치 상한 " + props.sync().maxOps() + "건 초과")
        }
        val round = fld.round(req.roundId)
        access.requireProject("fld:defect:update", round.projectId)
        fld.jdbc().queryForObject("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", Any::class.java,
            "fld.round:" + round.id)
        val now = clock.instant()
        val b = Batch(round, req.deviceId, actor.actorIdOrSystem(), req.clientLastPulledSeq, now)
        var maxDrift = 0L
        val batchId = UuidV7.next()
        for (op in req.ops) {
            if (op.opId == null) {
                throw DomainException(FldErrors.INVALID, "opId(clientOpId) 는 필수입니다")
            }
            if (Hlc.valid(op.hlc)) {
                val d = Hlc.parse(op.hlc).wallMs - now.toEpochMilli()
                if (Math.abs(d) > Math.abs(maxDrift)) {
                    maxDrift = d
                }
            }
            val r = processOp(b, op)
            b.results.putIfAbsent(op.opId, r)
            b.ordered.add(r)
        }
        // op 로그(배치 → op) — 재전송 멱등 응답의 원천
        fld.jdbc().update(
            """
            INSERT INTO fld.sync_batch(id, round_id, device_id, actor_id, client_last_pulled_seq, op_count, accepted,
                                       duplicates, conflicts, rejected, clock_drift_ms, received_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent(), batchId, round.id, req.deviceId, b.actorId,
            req.clientLastPulledSeq, req.ops.size, b.accepted, b.duplicates, b.conflicts, b.rejected, maxDrift,
            Timestamp.from(now),
        )
        insertOpRows(b, batchId)
        flush(b)
        val out = mutableMapOf<String, Any?>()
        out["batchId"] = batchId
        out["results"] = b.ordered
        out["serverTime"] = OffsetDateTime.ofInstant(now, SEOUL)
        out["serverHlc"] = Hlc(now.toEpochMilli(), 0, SERVER_NODE).pack()
        out["hasMoreToPull"] = fld.jdbc().queryForObject(
            """
            SELECT EXISTS (SELECT 1 FROM fld.defect_event WHERE round_id = ? AND seq > ? AND device_id <> ?)
            """.trimIndent(),
            Boolean::class.javaObjectType, round.id, req.clientLastPulledSeq, req.deviceId,
        )
        val warnings = mutableListOf<String>()
        if (Math.abs(maxDrift) > props.sync().clockDriftWarn().toMillis()) {
            warnings.add("CLOCK_DRIFT")   // A8-5 · TC-FLD-015 — 증거 모드는 서버 · TSA 시각만 법적 기준
        }
        out["clockDriftMs"] = maxDrift
        out["warnings"] = warnings
        return out
    }

    private fun insertOpRows(b: Batch, batchId: UUID) {
        for (row in b.opRows) {
            row[1] = batchId
            fld.jdbc().update(
                """
                INSERT INTO fld.sync_op(op_id, batch_id, round_id, defect_id, device_id, actor_id, event_type, hlc,
                                        status, seq, conflict_id, reason, result, received_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?)
                """.trimIndent(), *row,
            )
        }
    }

    private fun processOp(b: Batch, op: PushOp): Map<String, Any?> {
        val inBatch = b.results[op.opId]
        if (inBatch != null) {   // 같은 배치 안 중복
            b.duplicates++
            return replay(inBatch)
        }
        val prior: List<Map<String, Any?>> = fld.jdbc().queryForList("SELECT status, seq, result::text AS result, actor_id, " +
            "round_id FROM fld.sync_op WHERE op_id = ?", op.opId)
        if (!prior.isEmpty()) {
            // SEC-2026-10-19: opId 는 전역 PK — 다른 사용자 · 다른 회차의 op 결과를 재반환하지 않는다(결과 노출 방지)
            if (b.actorId != prior[0]["actor_id"] || b.round.id != prior[0]["round_id"]) {
                b.rejected++
                return opIdInUse(op)
            }
            b.duplicates++
            val r = LinkedHashMap<String, Any?>(asMap(fld.tree(prior[0]["result"] as String?)))
            return replay(r)
        }
        val evs: List<Map<String, Any?>> = fld.jdbc().queryForList(
            "SELECT seq, actor_id, round_id FROM fld.defect_event WHERE op_id = ?", op.opId)
        if (!evs.isEmpty() && (b.actorId != evs[0]["actor_id"] || b.round.id != evs[0]["round_id"])) {
            b.rejected++
            return opIdInUse(op)
        }
        val seqs: List<Long> = evs.map { e -> (e["seq"] as Number).toLong() }
        if (!seqs.isEmpty()) {   // 충돌 해결 op 등 sync_op 없이 저장된 이벤트
            b.duplicates++
            return replay(result(op, "ACCEPTED", seqs[0]))
        }
        try {
            val r = accept(b, op)
            b.accepted++
            log(b, op, "ACCEPTED", r["seq"] as Long?, null, null, r)
            return r
        } catch (c: ConflictRaised) {
            b.conflicts++
            log(b, op, "CONFLICT", null, c.conflictId, null, c.result)
            return c.result
        } catch (x: Reject) {
            b.rejected++
            val r = result(op, "REJECTED", null)
            r["reason"] = x.reason
            r["message"] = x.message
            log(b, op, "REJECTED", null, null, x.reason, r)
            return r
        }
    }

    /** SEC-2026-10-19: 미래 HLC 거부 기준(서버 시각 + maxFutureSkew) */
    private fun tooFarInFuture(hlc: String?, now: Instant): Boolean =
        Hlc.parse(hlc).wallMs > now.plus(props.sync().maxFutureSkew()).toEpochMilli()

    private fun log(b: Batch, op: PushOp, status: String, seq: Long?, conflictId: UUID?, reason: String?,
                    result: Map<String, Any?>) {
        b.opRows.add(arrayOf(op.opId, null, b.round.id, op.defectId, b.deviceId, b.actorId,
            if (op.eventType == null) null else truncate(op.eventType, 40),
            if (op.hlc == null) null else truncate(op.hlc, 64), status, seq, conflictId,
            if (reason == null) null else truncate(reason, 60), fld.json(result), Timestamp.from(b.now)))
    }

    private fun asMap(n: JsonNode?): Map<String, Any?> {
        @Suppress("UNCHECKED_CAST")   // Java 판과 같은 비검사 변환(JSON 객체 → Map)
        return fld.om().convertValue(n, Map::class.java) as Map<String, Any?>
    }

    private class ConflictRaised(@Transient val conflictId: UUID, @Transient val result: Map<String, Any?>) :
        RuntimeException(null, null, false, false) {
        private companion object {
            private const val serialVersionUID = 1L
        }
    }

    /** 검증 → 충돌 판정 → (측정) 장비 재검증 → 이벤트 저장 → 상태 적용 · 부속 테이블 */
    private fun accept(b: Batch, op: PushOp): MutableMap<String, Any?> {
        val type = op.eventType
        if (type == null || !CLIENT_EVENTS.contains(type)) {
            throw Reject("UNKNOWN_EVENT_TYPE", "앱이 보낼 수 없는 이벤트: $type")
        }
        if (!Hlc.valid(op.hlc)) {
            throw Reject("INVALID_HLC", "HLC 형식 오류(wallMs16:counter4:node): " + op.hlc)
        }
        if (tooFarInFuture(op.hlc, b.now)) {
            throw Reject("HLC_IN_FUTURE", "기기 시계가 서버보다 " + props.sync().maxFutureSkew() + " 넘게 앞섭니다: " + op.hlc)
        }
        if (op.defectId == null || op.payload == null || !op.payload.isObject) {
            throw Reject("INVALID_PAYLOAD", "defectId · payload(object) 필수")
        }
        val p: JsonNode = op.payload
        if (p.has("_server")) {
            throw Reject("INVALID_PAYLOAD", "_server 는 서버 예약 필드입니다")
        }
        val s = b.state(op.defectId)
        val zone: Zone?
        if ("DefectCreated" == type) {
            if (s.created()) {
                throw Reject("DEFECT_EXISTS", "이미 생성된 결함 id 입니다")
            }
            val zoneId = uuidField(p, "zoneId")
            zone = if (zoneId == null) null else fld.findZone(zoneId).orElse(null)
            if (zone == null || zone.roundId != b.round.id) {
                throw Reject("UNKNOWN_ZONE", "회차의 구역이 아닙니다: $zoneId")
            }
        } else {
            if (!s.created()) {
                throw Reject("UNKNOWN_DEFECT", "결함이 없습니다(DefectCreated 먼저): " + op.defectId)
            }
            if (s.roundId() != b.round.id) {
                throw Reject("ROUND_MISMATCH", "다른 회차의 결함입니다")
            }
            zone = if (s.zoneId() == null) null else fld.findZone(s.zoneId()).orElse(null)
        }
        val pm = access.isPm()
        var afterLock = false
        if (zone != null && zone.locked()) {
            if (!pm) {
                throw Reject("ZONE_LOCKED", "잠긴 구역은 PM 만 수정할 수 있습니다(BR-FLD-009)")
            }
            if (op.lockOverrideReason == null || op.lockOverrideReason.trimJava().length < 5) {
                throw Reject("LOCK_REASON_REQUIRED", "잠긴 구역 수정은 사유(5자 이상)가 필요합니다(BR-FLD-009)")
            }
            afterLock = true
        }
        if (!pm && zone != null && b.actorId != zone.assigneeId &&
            !(s.created() && b.actorId == s.createdBy())
        ) {
            throw Reject("NOT_ASSIGNED", "ENG 는 배정 구역 · 본인 작성 결함만 수정할 수 있습니다(A2)")
        }

        val stored: ObjectNode = p.deepCopy()
        val server = stored.putObject("_server")
        if (afterLock) {
            server.put("lockOverrideReason", op.lockOverrideReason!!.trimJava())
        }
        val extra = mutableMapOf<String, Any?>()
        var after: () -> Unit = { }
        when (type) {
            "DefectCreated" -> {
                val typeCode = p.path("typeCode").asText(null)
                if (!DefectTypes.known(typeCode)) {
                    throw Reject("UNKNOWN_TYPE_CODE", "결함 유형 코드(A1.3) 아님: $typeCode")
                }
                requireGeom(p.path("geomNorm"))
                checkNode(b.round, uuidField(p, "locationNodeId"))
                val code = fld.nextCode(b.round.id, typeCode)
                server.put("code", code)
                extra["code"] = code
            }
            "DefectGeometryChanged" -> {
                requireGeom(p.path("geomNorm"))
                detectGeometryConflict(b, op, s)
            }
            "DefectClassified" -> {
                if (!DefectTypes.known(p.path("typeCode").asText(null))) {
                    throw Reject("UNKNOWN_TYPE_CODE", "결함 유형 코드(A1.3) 아님: " + p.path("typeCode").asText())
                }
            }
            "DefectMemberLinked" -> {
                val node = uuidField(p, "locationNodeId") ?: throw Reject("INVALID_PAYLOAD", "locationNodeId 필수")
                checkNode(b.round, node)
            }
            "DefectAttributesSet" -> {
                val fields = p.path("fields")
                if (!fields.isObject || fields.isEmpty) {
                    throw Reject("INVALID_PAYLOAD", "fields(object) 필수")
                }
                fields.fieldNames().forEachRemaining { f ->
                    if (!DefectTypes.ATTRIBUTES.contains(f)) {
                        throw Reject("UNKNOWN_ATTRIBUTE", if (DefectTypes.MEASURE_ITEMS.contains(f))
                            "측정값은 DefectMeasured 로만 기록합니다: $f" else "알 수 없는 속성: $f")
                    }
                }
            }
            "DefectMeasured" -> after = measured(b, op, s, server, extra)
            "PhotoAttached" -> after = photoAttached(b, op, s)
            "PhotoDetached" -> {
                if (uuidField(p, "photoId") == null) {
                    throw Reject("INVALID_PAYLOAD", "photoId 필수")
                }
            }
            "VoiceMemoAttached" -> after = voiceMemo(b, op, s)
            "AiSuggestionDecided" -> after = aiDecided(b, op, s, extra)
            "DefectRemoved" -> {
                val reason = p.path("reason").asText("")
                if (reason.trimJava().length < 2) {
                    throw Reject("REMOVE_REASON_REQUIRED", "삭제 사유 필수(BR-FLD-006)")
                }
                if (!pm && !(b.actorId == s.createdBy() && createdWithin24h(s))) {
                    throw Reject("REMOVE_NOT_ALLOWED", "ENG 는 본인 작성 24시간 이내 결함만 삭제할 수 있습니다(A2)")
                }
            }
            else -> { }
        }
        if (server.isEmpty) {
            stored.remove("_server")
        }
        val zoneId = zone?.id
        val seq = fld.appendEvent(op.opId, op.defectId, b.round.id, zoneId, type, stored, op.hlc, b.deviceId,
            b.actorId, afterLock, b.now)
        val e = StoredEvent(seq, op.opId, op.defectId, b.round.id, zoneId, type, stored, op.hlc,
            b.deviceId, b.actorId, afterLock, b.now)
        s.apply(e)
        b.touched.add(op.defectId)
        b.fromSeq = Math.min(b.fromSeq, seq)
        b.toSeq = Math.max(b.toSeq, seq)
        if (zone != null && "NOT_STARTED" == zone.status) {
            fld.jdbc().update("UPDATE fld.zone_assignment SET status = 'IN_PROGRESS', version = version + 1 " +
                "WHERE id = ? AND status = 'NOT_STARTED'", zone.id)
        }
        after()
        if ("AiSuggestionDecided" == type) {
            discrepancy.check(s, uuidField(p, "suggestionId"), b.round.projectId)
        }
        val r = result(op, "ACCEPTED", seq)
        r.putAll(extra)
        r["defectVersion"] = s.version()
        r["defectStatus"] = s.status()
        if (afterLock) {
            r["afterLock"] = true
        }
        return r
    }

    private fun createdWithin24h(s: DefectState): Boolean {
        val ev = fld.events(s.id())
        return !ev.isEmpty() && Duration.between(ev[0].receivedAt, clock.instant()).toHours() < 24
    }

    /** BR-FLD-001: 위치 노드는 fac::api 로 확인 — 회차 건물의 살아 있는 노드만 */
    private fun checkNode(round: Round, nodeId: UUID?) {
        if (nodeId == null) {
            return
        }
        val n = fac.locationNode(nodeId)
        if (n.isEmpty || n.get().buildingId != round.buildingId) {
            throw Reject("UNKNOWN_LOCATION_NODE", "회차 건물의 위치 노드가 아닙니다: $nodeId")
        }
        if (n.get().deleted) {
            throw Reject("LOCATION_NODE_DELETED", "삭제된 위치 노드입니다(대체 노드: " + n.get().replacedById + ")")
        }
    }

    // ------------------------------------------------------------------ 충돌 (B7.2)

    private fun since(b: Batch, op: PushOp): Long = if (op.baseSeq != null) Math.max(op.baseSeq, b.since) else b.since

    private fun detectGeometryConflict(b: Batch, op: PushOp, s: DefectState) {
        val other: List<Map<String, Any?>> = fld.jdbc().queryForList(
            """
            SELECT seq, hlc, device_id, payload->'geomNorm' AS v FROM fld.defect_event
             WHERE defect_id = ? AND seq > ? AND device_id <> ?
               AND event_type IN ('DefectGeometryChanged','DefectCreated')
             ORDER BY seq DESC LIMIT 1
            """.trimIndent(), op.defectId, since(b, op), b.deviceId,
        )
        if (other.isEmpty()) {
            return
        }
        val o = other[0]
        val gap = Hlc.parse(o["hlc"] as String?).distanceMillis(Hlc.parse(op.hlc))
        if (gap <= props.sync().geometryConflictWindow().toMillis()) {
            raiseConflict(b, op, s, "geom", "GEOM_5MIN", op.payload!!.path("geomNorm"), s.geomNorm(), o)
        }
    }

    private fun raiseConflict(b: Batch, op: PushOp, s: DefectState, field: String, strategy: String, local: JsonNode?,
                              serverValue: JsonNode?, serverEvent: Map<String, Any?>): Nothing {
        val id = UuidV7.next()
        fld.jdbc().update(
            """
            INSERT INTO fld.sync_conflict(id, round_id, zone_id, defect_id, field, strategy, local_op_id,
                   local_event_type, local_payload, local_value, local_hlc, local_device_id, local_actor_id,
                   server_seq, server_value, server_hlc, server_device_id, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?::jsonb, ?, ?, ?, ?, ?::jsonb, ?, ?, ?)
            """.trimIndent(),
            id, b.round.id, s.zoneId(), s.id(), field, strategy, op.opId, op.eventType, fld.json(op.payload),
            fld.json(local), op.hlc, b.deviceId, b.actorId, (serverEvent["seq"] as Number).toLong(),
            fld.json(serverValue), serverEvent["hlc"], serverEvent["device_id"], Timestamp.from(b.now),
        )
        val r = result(op, "CONFLICT", null)
        r["conflictId"] = id
        r["field"] = field
        r["strategy"] = strategy
        r["localValue"] = local
        r["serverValue"] = serverValue
        r["serverHlc"] = serverEvent["hlc"]
        r["serverSeq"] = serverEvent["seq"]
        throw ConflictRaised(id, r)
    }

    // ------------------------------------------------------------------ 측정값 (BR-FLD-003 · 008 · 011)

    private fun measured(b: Batch, op: PushOp, s: DefectState, server: ObjectNode, extra: MutableMap<String, Any?>): () -> Unit {
        val p: JsonNode = op.payload!!
        val item = p.path("item").asText("")
        val method = p.path("method").asText("")
        if (!DefectTypes.MEASURE_ITEMS.contains(item)) {
            throw Reject("UNKNOWN_MEASURE_ITEM", "측정 항목 아님: $item")
        }
        if (!p.path("value").isNumber || p.path("value").decimalValue().signum() < 0) {
            throw Reject("INVALID_PAYLOAD", "value 는 0 이상 숫자")
        }
        if (p.path("unit").asText("").isBlankJava()) {
            throw Reject("INVALID_PAYLOAD", "unit 필수")
        }
        if (!DefectTypes.METHODS.contains(method)) {
            throw Reject("UNKNOWN_METHOD", "측정 방법(BR-FLD-003) 아님: $method")
        }
        val equipmentId = uuidField(p, "equipmentId")
        if (DefectTypes.EQUIPMENT_METHODS.contains(method) && equipmentId == null) {
            throw Reject("EQUIPMENT_REQUIRED", "장비 측정 · 게이지 값은 equipmentId 가 필요합니다(FR-FLD-010)")
        }
        val measuredAt: OffsetDateTime = try {
            OffsetDateTime.parse(p.path("measuredAt").asText(""))
        } catch (ex: DateTimeParseException) {
            throw Reject("INVALID_PAYLOAD", "measuredAt 은 ISO-8601 오프셋 시각")
        }
        val value: BigDecimal = p.path("value").decimalValue()
        // 충돌: 삭제 뒤 측정(REMOVE_WINS 예외) → 측정값 수동 충돌(MANUAL)
        if (s.removed() && Hlc.compare(s.fieldHlc("removed"), op.hlc) < 0) {
            raiseConflict(b, op, s, "status", "REMOVE_WINS", fld.om().valueToTree(value),
                fld.om().nodeFactory.textNode("REMOVED"), mapOf("seq" to s.lastSeq(),
                    "hlc" to s.fieldHlc("removed"), "device_id" to s.createdDevice()))
        }
        val other: List<Map<String, Any?>> = fld.jdbc().queryForList(
            """
            SELECT seq, hlc, device_id, payload->'value' AS v FROM fld.defect_event
             WHERE defect_id = ? AND seq > ? AND device_id <> ? AND event_type = 'DefectMeasured'
               AND payload->>'item' = ? AND coalesce((payload->'_server'->>'provisional')::boolean, false) = false
             ORDER BY seq DESC LIMIT 1
            """.trimIndent(), op.defectId, since(b, op), b.deviceId, item,
        )
        if (!other.isEmpty()) {
            val theirs = fld.tree(other[0]["v"].toString())
            if (theirs == null || !theirs.isNumber || theirs.decimalValue().compareTo(value) != 0) {
                val serverValue = if (s.attrs().hasNonNull(item)) s.attrs().get(item) else theirs
                raiseConflict(b, op, s, "attrs.$item", "MANUAL", p.path("value"), serverValue, other[0])
            }
        }
        // 장비 재검증(측정일 KST 기준) — 별도 읽기 트랜잭션(장비 없음 예외가 push 트랜잭션을 오염시키지 않게)
        val measuredOn = measuredAt.atZoneSameInstant(SEOUL).toLocalDate()
        val measurementId = UuidV7.next()
        var calStatus = "NOT_APPLICABLE"
        var basis: String? = null
        var calReason: String? = null
        var traceId: UUID? = null
        if (equipmentId != null) {
            val v: ValidityResult? = try {
                isolatedRead.execute { calibration.validate(equipmentId, measuredOn, b.round.projectId) }
            } catch (ex: RuntimeException) {
                throw Reject("UNKNOWN_EQUIPMENT", "장비를 확인할 수 없습니다: $equipmentId")
            }
            if (v != null && v.valid) {
                try {
                    traceId = traces.recordTrace(MeasurementTracePort.TraceCommand(equipmentId, b.round.projectId,
                        measuredOn, "FLD", "MEASUREMENT", measurementId, item, value,
                        p.path("unit").asText())).traceId
                    calStatus = "VALID"
                    basis = v.basis
                } catch (ex: MeasurementTracePort.TraceRejectedException) {
                    calStatus = "INVALID"
                    calReason = ex.reason()
                }
            } else {
                calStatus = "INVALID"
                calReason = if (v == null) "UNKNOWN" else v.reason
            }
        }
        val provisional = "INVALID" == calStatus
        server.put("measurementId", measurementId.toString())
        server.put("calibration", calStatus)
        if (provisional) {
            server.put("provisional", true)
            server.put("calibrationReason", calReason)
            extra["provisional"] = true
            extra["blockedReason"] = calReason   // BR-FLD-008: 확정 차단(잠정 유지) — 보고서 · 상태 미반영
        }
        extra["measurementId"] = measurementId
        extra["calibration"] = calStatus
        val fStatus = calStatus
        val fBasis = basis
        val fReason = calReason
        val fTrace = traceId
        return {
            val seq: Long? = fld.jdbc().queryForObject("SELECT seq FROM fld.defect_event WHERE op_id = ?",
                Long::class.javaObjectType, op.opId)
            fld.jdbc().update(
                """
                INSERT INTO fld.measurement(id, op_id, seq, defect_id, round_id, item, value, unit, method,
                       equipment_id, measured_at, calibration_status, calibration_basis, calibration_reason,
                       trace_id, provisional, recorded_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(), measurementId, op.opId, seq,
                op.defectId, b.round.id, item, value, p.path("unit").asText(), method, equipmentId,
                Timestamp.from(measuredAt.toInstant()), fStatus, fBasis, fReason, fTrace, provisional,
                Timestamp.from(b.now),
            )
        }
    }

    // ------------------------------------------------------------------ 사진 · 음성 · AI

    private fun photoAttached(b: Batch, op: PushOp, s: DefectState): () -> Unit {
        val p: JsonNode = op.payload!!
        val photoId = uuidField(p, "photoId")
        val sha = p.path("sha256").asText("").lowercase(Locale.ROOT)
        if (photoId == null || !SHA256.matcher(sha).matches()) {
            throw Reject("INVALID_PAYLOAD", "photoId · sha256(소문자 16진수 64자) 필수")
        }
        val rows: List<Map<String, Any?>> = fld.jdbc().queryForList(
            "SELECT id, round_id, device_sha256 FROM fld.photo WHERE id = ? OR device_sha256 = ?", photoId, sha)
        for (r in rows) {
            if (r["id"] != photoId) {
                throw Reject("PHOTO_DUPLICATE", "같은 원본(해시)이 다른 사진으로 이미 등록됨: " + r["id"])
            }
            if (sha != (r["device_sha256"] as String).trimJava() || b.round.id != r["round_id"]) {
                throw Reject("PHOTO_MISMATCH", "photoId 의 해시 · 회차가 기존 등록과 다릅니다")
            }
        }
        val exists = !rows.isEmpty()
        return {
            if (!exists) {
                var taken: Instant? = null
                try {
                    taken = if (p.hasNonNull("takenAt")) OffsetDateTime.parse(p.get("takenAt").asText()).toInstant() else null
                } catch (ignored: DateTimeParseException) {
                    // 촬영 시각 형식 오류는 null(EXIF 원문은 exif 에 보존)
                }
                fld.jdbc().update(
                    """
                    INSERT INTO fld.photo(id, round_id, defect_id, owner_type, kind, device_sha256, size_bytes, exif,
                                          taken_at, device_id, created_at, created_by)
                    VALUES (?, ?, ?, 'DEFECT', ?, ?, ?, ?::jsonb, ?, ?, ?, ?)
                    """.trimIndent(), photoId, b.round.id, s.id(),
                    kindOf(p), sha, if (p.hasNonNull("sizeBytes")) p.get("sizeBytes").asLong() else null,
                    fld.json(if (p.hasNonNull("exif")) p.get("exif") else fld.om().createObjectNode()),
                    if (taken == null) null else Timestamp.from(taken), b.deviceId, Timestamp.from(b.now), b.actorId,
                )
            } else {
                fld.jdbc().update("UPDATE fld.photo SET defect_id = ? WHERE id = ? AND defect_id IS NULL", s.id(), photoId)
            }
        }
    }

    private fun voiceMemo(b: Batch, op: PushOp, s: DefectState): () -> Unit {
        val p: JsonNode = op.payload!!
        val memoId = uuidField(p, "voiceMemoId") ?: throw Reject("INVALID_PAYLOAD", "voiceMemoId 필수")
        val attachmentId = uuidField(p, "attachmentId")
        if (attachmentId != null && attachments.verifyObject(attachmentId).map { c -> !c.match }.orElse(true)) {
            throw Reject("UNKNOWN_ATTACHMENT", "음성 원본 첨부가 없거나 해시가 맞지 않습니다: $attachmentId")
        }
        return {
            val seq: Long? = fld.jdbc().queryForObject("SELECT seq FROM fld.defect_event WHERE op_id = ?",
                Long::class.javaObjectType, op.opId)
            fld.jdbc().update(
                """
                INSERT INTO fld.voice_memo(id, op_id, seq, defect_id, round_id, attachment_id, transcript, stt_model,
                                           duration_ms, recorded_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?) ON CONFLICT (id) DO NOTHING
                """.trimIndent(), memoId, op.opId, seq, s.id(),
                b.round.id, attachmentId, p.path("transcript").asText(null), p.path("sttModel").asText(null),
                if (p.hasNonNull("durationMs")) p.get("durationMs").asInt() else null, Timestamp.from(b.now),
            )
        }
    }

    private fun aiDecided(b: Batch, op: PushOp, s: DefectState, extra: MutableMap<String, Any?>): () -> Unit {
        val p: JsonNode = op.payload!!
        val suggestionId = uuidField(p, "suggestionId")
        val decision = p.path("decision").asText("")
        if (suggestionId == null || !setOf("ACCEPTED", "MODIFIED", "REJECTED").contains(decision)) {
            throw Reject("INVALID_PAYLOAD", "suggestionId · decision(ACCEPTED|MODIFIED|REJECTED) 필수")
        }
        val rows: List<Map<String, Any?>> = fld.jdbc().queryForList(
            "SELECT defect_id, decision, width_mm FROM fld.ai_suggestion WHERE id = ?", suggestionId)
        if (rows.isEmpty() || s.id() != rows[0]["defect_id"]) {
            throw Reject("UNKNOWN_SUGGESTION", "이 결함의 AI 제안이 아닙니다: $suggestionId")
        }
        if (rows[0]["decision"] != null) {
            throw Reject("SUGGESTION_DECIDED", "이미 결정된 AI 제안입니다")
        }
        val aiWidth = rows[0]["width_mm"] as BigDecimal?
        val decided: BigDecimal? = if (p.path("widthMm").isNumber) p.get("widthMm").decimalValue()
        else if ("ACCEPTED" == decision) aiWidth else null
        extra["decision"] = decision
        return {
            fld.jdbc().update(
                """
                UPDATE fld.ai_suggestion SET decision = ?, decided_width_mm = ?, decided_by = ?, decided_at = ?
                 WHERE id = ? AND decision IS NULL
                """.trimIndent(), decision, decided, b.actorId, Timestamp.from(b.now),
                suggestionId,
            )
            outbox.publish(FldEvents.AiSuggestionDecided(suggestionId, s.id(), decision, aiWidth, decided))
        }
    }

    // ------------------------------------------------------------------ 배치 마무리: 프로젝션 · outbox

    private fun flush(b: Batch) {
        if (b.touched.isEmpty()) {
            return
        }
        for (id in b.touched) {
            val s = b.states[id]!!
            fld.upsertProjection(s)
            val before = b.before[id]!!
            val wasRecorded = before[0] != null && RECORDED_LIKE.contains(before[0])
            val isRecorded = RECORDED_LIKE.contains(s.status())
            val nodeChanged = s.locationNodeId() != null && s.locationNodeId().toString() != before[1]
            if (isRecorded && s.locationNodeId() != null && (!wasRecorded || nodeChanged)) {
                outbox.publish(FldEvents.DefectRecorded(s.id(), s.roundId(), b.round.projectId,
                    b.round.buildingId, s.locationNodeId(), s.code(), s.typeCode()))
            }
            before[0] = s.status()
            before[1] = s.locationNodeId()?.toString()
        }
        outbox.publish(FldEvents.DefectChanged(b.round.id, b.round.projectId, Collections.unmodifiableList(ArrayList(b.touched)),
            b.fromSeq, b.toSeq, b.accepted))
    }

    // ================================================================== pull

    @Transactional
    fun pull(roundId: UUID, deviceId: UUID?, sinceSeq: Long?, changeToken: String?, limit: Int?): Map<String, Any?> {
        val round = fld.round(roundId)
        access.requireProject("fld:defect:read", round.projectId)
        val since: Long = if (changeToken != null && !changeToken.isBlankJava()) parseToken(changeToken, roundId)
        else sinceSeq ?: 0
        val lim = if (limit == null) 1000 else Math.max(1, Math.min(limit, 5000))
        val now = clock.instant()
        val cutoff = now.minus(props.sync().visibilityWindow())
        var events: List<StoredEvent> = fld.feed(roundId, since, deviceId, cutoff, lim + 1)
        val more = events.size > lim
        if (more) {
            events = events.subList(0, lim)
        }
        var last: Long = if (events.isEmpty()) since else events[events.size - 1].seq
        if (!more && deviceId != null) {
            // 자기 기기 이벤트만 남은 구간도 커서를 넘긴다(가시성 창 이전 범위까지)
            val own: Long? = fld.jdbc().queryForObject("SELECT max(seq) FROM fld.defect_event WHERE round_id = ? AND seq > ? " +
                "AND received_at <= ?", Long::class.javaObjectType, roundId, last, Timestamp.from(cutoff))
            if (own != null) {
                last = own
            }
        }
        val pendingWindow = true == fld.jdbc().queryForObject(
            "SELECT EXISTS (SELECT 1 FROM fld.defect_event WHERE round_id = ? AND seq > ? AND received_at > ?)",
            Boolean::class.javaObjectType, roundId, last, Timestamp.from(cutoff))
        if (deviceId != null) {
            fld.jdbc().update(
                """
                INSERT INTO fld.device_cursor(device_id, round_id, last_pulled_seq, last_seen_at) VALUES (?, ?, ?, ?)
                ON CONFLICT (device_id, round_id) DO UPDATE SET last_pulled_seq = EXCLUDED.last_pulled_seq,
                                                               last_seen_at = EXCLUDED.last_seen_at
                """.trimIndent(),
                deviceId, roundId, last, Timestamp.from(now),
            )
        }
        val out = mutableMapOf<String, Any?>()
        out["roundId"] = roundId
        out["events"] = events.map { eventView(it) }
        out["lastSeq"] = last
        out["changeToken"] = token(roundId, last)
        out["hasMore"] = more
        out["pendingVisibility"] = pendingWindow   // 가시성 창 안 이벤트 있음 — 잠시 뒤 다시 pull
        out["serverTime"] = OffsetDateTime.ofInstant(now, SEOUL)
        out["reuploadRequests"] = fld.jdbc().queryForList(
            """
            SELECT id AS "photoId", device_sha256 AS "sha256", reject_reason AS "reason", reject_count AS "rejectCount"
              FROM fld.photo WHERE round_id = ? AND upload_state = 'REJECTED'
               AND (?::uuid IS NULL OR device_id = ?::uuid) ORDER BY created_at, id
            """.trimIndent(), roundId, deviceId, deviceId,
        )
        out["conflicts"] = openConflicts(roundId, null)
        return out
    }

    // ================================================================== 충돌 해결 (FR-FLD-016, SCR-FLD-09)

    fun openConflicts(roundId: UUID, zoneId: UUID?): List<Map<String, Any?>> = fld.jdbc().queryForList(
        """
        SELECT id FROM fld.sync_conflict WHERE round_id = ? AND status = 'OPEN' AND (?::uuid IS NULL OR zone_id = ?)
         ORDER BY created_at, id
        """.trimIndent(), UUID::class.java, roundId, zoneId, zoneId,
    ).map { conflictView(it) }

    fun conflictView(id: UUID?): MutableMap<String, Any?> {
        val c = fld.one("충돌", "SELECT * FROM fld.sync_conflict WHERE id = ?", id)
        val m = mutableMapOf<String, Any?>()
        m["id"] = c["id"]
        m["roundId"] = c["round_id"]
        m["zoneId"] = c["zone_id"]
        m["defectId"] = c["defect_id"]
        m["field"] = c["field"]
        m["strategy"] = c["strategy"]
        m["localOpId"] = c["local_op_id"]
        m["localEventType"] = c["local_event_type"]
        m["localValue"] = fld.tree(c["local_value"].toString())
        m["localPayload"] = fld.tree(c["local_payload"].toString())
        m["localHlc"] = c["local_hlc"]
        m["localDeviceId"] = c["local_device_id"]
        m["localActorId"] = c["local_actor_id"]
        m["serverSeq"] = c["server_seq"]
        m["serverValue"] = fld.tree(c["server_value"].toString())
        m["serverHlc"] = c["server_hlc"]
        m["serverDeviceId"] = c["server_device_id"]
        m["status"] = c["status"]
        m["resolution"] = c["resolution"]
        m["resolvedValue"] = if (c["resolved_value"] == null) null else fld.tree(c["resolved_value"].toString())
        m["resolutionSeq"] = c["resolution_seq"]
        m["resolvedBy"] = c["resolved_by"]
        m["resolvedAt"] = FldJdbc.inst(c["resolved_at"])
        return m
    }

    /**
     * 충돌 해결: KEEP_SERVER(이벤트 없음) · KEEP_CLIENT(내 원 op 를 새 opId 로) · MERGE(내 원 payload 위에 merged 필드 덮어쓰기).
     * 새 이벤트 HLC 는 서버 값보다 반드시 늦게(서버가 보정) — 해결 값이 LWW 에서 이긴다. 측정값이면 장비를 다시 검증한다.
     * 같은 opId 재요청은 같은 결과(멱등). ENG 는 본인 충돌만(A2), 잠긴 구역은 PM + 사유 없이는 불가.
     */
    @Transactional
    fun resolve(conflictId: UUID, r: Resolve): Map<String, Any?> {
        val c = fld.one("충돌", "SELECT * FROM fld.sync_conflict WHERE id = ? FOR UPDATE", conflictId)
        val round = fld.round(c["round_id"] as UUID?)
        access.requireProject("fld:conflict:resolve", round.projectId)
        val me: UUID = actor.actorIdOrSystem()
        if (!access.isPm() && me != c["local_actor_id"]) {
            throw DomainException(FldErrors.FORBIDDEN, "ENG 는 본인 충돌만 해결할 수 있습니다(A2)")
        }
        if ("RESOLVED" == c["status"]) {
            if (r.opId != null && r.opId == c["resolution_op_id"]) {
                val v = conflictView(conflictId)
                v["replayed"] = true
                return v
            }
            throw DomainException(FldErrors.CONFLICT_RESOLVED, "이미 해결된 충돌입니다")
        }
        val resolution = r.resolution ?: ""
        if (!setOf("KEEP_SERVER", "KEEP_CLIENT", "MERGE").contains(resolution)) {
            throw DomainException(FldErrors.INVALID, "resolution 은 KEEP_SERVER · KEEP_CLIENT · MERGE")
        }
        val now = clock.instant()
        var seq: Long? = null
        var resolvedValue: JsonNode? = fld.tree(c["server_value"].toString())
        if ("KEEP_SERVER" != resolution) {
            if (r.opId == null || r.deviceId == null) {
                throw DomainException(FldErrors.INVALID, "KEEP_CLIENT · MERGE 는 opId · deviceId 가 필요합니다")
            }
            val payload = fld.tree(c["local_payload"].toString()) as ObjectNode
            if ("MERGE" == resolution) {
                if (r.merged == null || !r.merged.isObject || r.merged.isEmpty) {
                    throw DomainException(FldErrors.INVALID, "MERGE 는 merged(object, 덮어쓸 필드) 가 필요합니다")
                }
                r.merged.properties().forEach { f ->
                    if (!f.key.startsWith("_")) {
                        payload.set<JsonNode>(f.key, f.value.deepCopy<JsonNode>())
                    }
                }
            }
            payload.put("resolvesConflict", conflictId.toString())
            val serverHlc = c["server_hlc"] as String?
            val s = DefectState.replay(c["defect_id"] as UUID?, fld.events(c["defect_id"] as UUID?))
            val fieldHlc = s.fieldHlc(if ((c["field"] as String) == "status") "removed" else c["field"] as String)
            val floor = if (Hlc.compare(serverHlc, fieldHlc) >= 0) serverHlc else fieldHlc
            val hlc = if (Hlc.valid(r.hlc) && !tooFarInFuture(r.hlc, now) && Hlc.compare(r.hlc, floor) > 0) r.hlc
            else (if (floor == null) Hlc(now.toEpochMilli(), 0, SERVER_NODE)
            else Hlc.parse(floor).successor(now.toEpochMilli(), SERVER_NODE)).pack()
            if ("status" == c["field"]) {
                throw DomainException(FldErrors.INVALID,
                    "삭제된 결함(remove-wins)에는 측정값을 되살릴 수 없습니다 — KEEP_SERVER 로 해결하세요")
            }
            val pr = PushRequest(r.deviceId, round.id, Long.MAX_VALUE / 2,
                listOf(PushOp(r.opId, c["defect_id"] as UUID?, c["local_event_type"] as String?, hlc, null,
                    null, payload)))
            val pushed = pushResolution(pr, round)
            if ("ACCEPTED" != pushed["status"] && "DUPLICATE" != pushed["status"]) {
                throw DomainException(FldErrors.INVALID, "해결 op 가 거부되었습니다: " + pushed["reason"])
                    .with("result", pushed)
            }
            seq = (pushed["seq"] as Number).toLong()
            val v = if ("geom" == c["field"]) payload.path("geomNorm") else payload.path("value")
            resolvedValue = v
            if (true == pushed["provisional"]) {
                resolvedValue = payload.path("value")
            }
        }
        fld.jdbc().update(
            """
            UPDATE fld.sync_conflict SET status = 'RESOLVED', resolution = ?, resolved_value = ?::jsonb,
                   resolution_op_id = ?, resolution_seq = ?, resolved_by = ?, resolved_at = ? WHERE id = ?
            """.trimIndent(),
            resolution, fld.json(resolvedValue), r.opId, seq, me, Timestamp.from(now), conflictId,
        )
        return conflictView(conflictId)
    }

    /** 해결 op 는 일반 push 경로(검증 · 장비 · 프로젝션 · outbox)를 그대로 타되, 충돌 판정은 건너뛴다(since = 무한) */
    private fun pushResolution(req: PushRequest, round: Round): Map<String, Any?> {
        fld.jdbc().queryForObject("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", Any::class.java,
            "fld.round:" + round.id)
        val b = Batch(round, req.deviceId, actor.actorIdOrSystem(), req.clientLastPulledSeq, clock.instant())
        val op = req.ops!![0]
        val r = processOp(b, op)
        val batchId = UuidV7.next()
        fld.jdbc().update(
            """
            INSERT INTO fld.sync_batch(id, round_id, device_id, actor_id, client_last_pulled_seq, op_count, accepted,
                                       duplicates, conflicts, rejected, clock_drift_ms, received_at)
            VALUES (?, ?, ?, ?, ?, 1, ?, ?, ?, ?, NULL, ?)
            """.trimIndent(), batchId, round.id, req.deviceId, b.actorId,
            req.clientLastPulledSeq, b.accepted, b.duplicates, b.conflicts, b.rejected, Timestamp.from(b.now),
        )
        insertOpRows(b, batchId)
        flush(b)
        return r
    }

    companion object {
        private val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")
        private val SHA256: Pattern = Pattern.compile("^[0-9a-f]{64}$")
        internal const val SERVER_NODE = "srv"

        /** 서버가 만드는 이벤트(구역 잠금 검수 · AI 제안 첨부)의 기기 id */
        @JvmField
        val SERVER_DEVICE: UUID = UUID.fromString("00000000-0000-7000-8000-00000000f1d0")

        @JvmField
        internal val CLIENT_EVENTS: Set<String> = setOf("DefectCreated", "DefectGeometryChanged", "DefectClassified",
            "DefectMeasured", "DefectAttributesSet", "DefectMemberLinked", "PhotoAttached", "PhotoDetached",
            "VoiceMemoAttached", "AiSuggestionDecided", "DefectRemoved")

        @JvmField
        internal val RECORDED_LIKE: Set<String> = setOf("RECORDED", "AI_SUGGESTED", "VERIFIED")

        private fun replay(original: Map<String, Any?>): Map<String, Any?> {
            val r = LinkedHashMap<String, Any?>(original)
            if ("ACCEPTED" == r["status"]) {
                r["status"] = "DUPLICATE"
            }
            r["replayed"] = true
            return r
        }

        /** 남의 opId 와 겹침 — 저장 결과 없이 거부만 알린다(op 로그 PK 가 같아 기록하지 않음) */
        private fun opIdInUse(op: PushOp): Map<String, Any?> {
            val r = result(op, "REJECTED", null)
            r["reason"] = "OP_ID_IN_USE"
            r["message"] = "이미 다른 사용자 · 회차에서 사용된 opId 입니다 — 새 opId 로 다시 보내십시오"
            return r
        }

        private fun result(op: PushOp, status: String, seq: Long?): MutableMap<String, Any?> {
            val r = mutableMapOf<String, Any?>()
            r["opId"] = op.opId
            r["defectId"] = op.defectId
            r["status"] = status
            if (seq != null) {
                r["seq"] = seq
            }
            return r
        }

        private fun truncate(s: String, n: Int): String = if (s.length <= n) s else s.substring(0, n)

        private fun uuidField(p: JsonNode, f: String): UUID? {
            if (!p.hasNonNull(f)) {
                return null
            }
            try {
                return UUID.fromString(p.get(f).asText())
            } catch (e: IllegalArgumentException) {
                throw Reject("INVALID_PAYLOAD", "$f 는 UUID 여야 합니다")
            }
        }

        /** 정규화 좌표(B2: u, v ∈ [0,1]) — Point · LineString · Polygon */
        private fun requireGeom(g: JsonNode) {
            val t = g.path("type").asText("")
            val coords = g.path("coords")
            if (!setOf("Point", "LineString", "Polygon").contains(t) || !coords.isArray || coords.isEmpty) {
                throw Reject("INVALID_GEOMETRY", "geomNorm 은 {type: Point|LineString|Polygon, coords: [[u,v]...]}")
            }
            val pts = mutableListOf<JsonNode>()
            if ("Point" == t && coords.size() == 2 && coords.get(0).isNumber) {
                pts.add(coords)
            } else {
                coords.forEach { pts.add(it) }
            }
            for (pt in pts) {
                if (!pt.isArray || pt.size() != 2) {
                    throw Reject("INVALID_GEOMETRY", "좌표는 [u, v]")
                }
                for (c in pt) {
                    if (!c.isNumber || c.asDouble() < 0 || c.asDouble() > 1) {
                        throw Reject("INVALID_GEOMETRY", "정규화 좌표는 0~1 (도면 시트 기준)")
                    }
                }
            }
        }

        @JvmStatic
        internal fun kindOf(p: JsonNode): String {
            val k = p.path("kind").asText("NEAR")
            return if (setOf("FAR", "NEAR", "SCALE", "OVERVIEW").contains(k)) k else "NEAR"
        }

        /** change token = base64url("v1:{roundId}:{seq}") — 불투명 커서(앱은 해석하지 않고 그대로 돌려준다) */
        @JvmStatic
        fun token(roundId: UUID, seq: Long): String = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(("v1:$roundId:$seq").toByteArray(StandardCharsets.UTF_8))

        @JvmStatic
        internal fun parseToken(token: String, roundId: UUID): Long {
            try {
                val parts = String(Base64.getUrlDecoder().decode(token), StandardCharsets.UTF_8).splitJava(":")
                if (parts.size != 3 || "v1" != parts[0] || UUID.fromString(parts[1]) != roundId) {
                    throw IllegalArgumentException("round")
                }
                return parts[2].toLong()
            } catch (e: IllegalArgumentException) {
                throw DomainException(FldErrors.INVALID, "change token 이 이 회차의 것이 아니거나 손상됨")
            }
        }

        @JvmStatic
        internal fun eventView(e: StoredEvent): Map<String, Any?> {
            val m = mutableMapOf<String, Any?>()
            m["seq"] = e.seq
            m["opId"] = e.opId
            m["defectId"] = e.defectId
            m["zoneId"] = e.zoneId
            m["eventType"] = e.eventType
            m["payload"] = e.payload
            m["hlc"] = e.hlc
            m["deviceId"] = e.deviceId
            m["actorId"] = e.actorId
            m["afterLock"] = e.afterLock
            m["receivedAt"] = e.receivedAt
            return m
        }
    }
}
