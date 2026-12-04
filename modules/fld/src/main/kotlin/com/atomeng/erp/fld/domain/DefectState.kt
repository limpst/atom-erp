package com.atomeng.erp.fld.domain

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.node.JsonNodeFactory
import com.fasterxml.jackson.databind.node.ObjectNode
import java.time.Instant
import java.util.Collections
import java.util.TreeMap
import java.util.UUID
import java.util.function.Predicate

/**
 * 결함 상태 리듀서 (설계 B6.1 · B7.2, 05-IMPL Step 3) — I/O 없는 순수 규칙. 이벤트를 seq 순으로 적용하면 defect_current 1행이 된다
 * (재구축 · 시점 재현 · 실시간 프로젝션이 모두 이 클래스 하나를 쓴다 → TC-FLD-013).
 * <ul>
 *   <li>스칼라 · 기하 · 유형 · 위치 · 측정값: 필드별 LWW-Register(HLC 큰 값 승) — 늦게 도착한 옛 값은 무시</li>
 *   <li>측정값 중 서버 재검증 실패(잠정, `_server.provisional`)는 attrs 에 반영하지 않는다(BR-FLD-008, TC-FLD-014)</li>
 *   <li>사진: 사진별 LWW(첨부/분리) · 음성 메모: 추가만(집합) · AI 제안: 첨부 집합 − 결정 집합</li>
 *   <li>삭제: remove-wins(이후 어떤 이벤트도 되살리지 않음) · 검수(VERIFIED): LWW</li>
 * </ul>
 * 모든 규칙이 교환 법칙을 만족해 같은 이벤트 집합이면 적용 순서와 관계없이 같은 상태로 수렴한다(DefectStateTest).
 */
class DefectState(private val id: UUID?) {

    private var roundId: UUID? = null
    private var zoneId: UUID? = null
    private var code: String? = null
    private var locationNodeId: UUID? = null
    private var sheetId: UUID? = null
    private var sheetVersion: Int? = null
    private var typeCode: String? = null
    private var subtypeCode: String? = null
    private var geomNorm: JsonNode = F.objectNode()
    private val attrs: ObjectNode = F.objectNode()
    private val measureMeta: ObjectNode = F.objectNode()
    private val fieldHlc = TreeMap<String, String?>()
    private val versionVector = TreeMap<String, String>()
    private val photos = TreeMap<String, Boolean>()
    private val voiceMemos = TreeMap<String, ObjectNode>()
    private val aiAttached = TreeMap<String, String>()   // suggestionId → hlc
    private val aiDecided = TreeMap<String, String>()    // suggestionId → decision
    private var verified = false
    private var removed = false
    private var removedReason: String? = null
    private var version = 0L
    private var lastSeq = 0L
    private var updatedAt: Instant? = null
    private var createdBy: UUID? = null
    private var createdDevice: UUID? = null
    private var created = false

    fun apply(e: StoredEvent): DefectState {
        // Java 판처럼 payload 는 쓰는 분기에서만 꺼낸다(null 이면 그 자리에서 NullPointerException)
        val p: JsonNode by lazy(LazyThreadSafetyMode.NONE) { e.payload!! }
        val hlc = e.hlc
        when (e.eventType!!) {
            "DefectCreated" -> {
                if (!created) {
                    created = true
                    roundId = e.roundId
                    zoneId = uuid(p, "zoneId")
                    code = p.path("_server").path("code").asText(null)
                    createdBy = e.actorId
                    createdDevice = e.deviceId
                    sheetId = uuid(p, "sheetId")
                    sheetVersion = if (p.hasNonNull("sheetVersion")) p.get("sheetVersion").asInt() else null
                }
                lww("type", hlc) {
                    typeCode = p.path("typeCode").asText(null)
                    subtypeCode = p.path("subtypeCode").asText(null)
                }
                lww("geom", hlc) { geomNorm = p.path("geomNorm").deepCopy() }
                if (p.hasNonNull("locationNodeId")) {
                    lww("location", hlc) { locationNodeId = uuid(p, "locationNodeId") }
                }
            }
            "DefectGeometryChanged" -> lww("geom", hlc) { geomNorm = p.path("geomNorm").deepCopy() }
            "DefectClassified" -> lww("type", hlc) {
                typeCode = p.path("typeCode").asText(null)
                subtypeCode = p.path("subtypeCode").asText(null)
            }
            "DefectMeasured" -> {
                if (!p.path("_server").path("provisional").asBoolean(false)) {
                    val item = p.path("item").asText()
                    lww("attrs.$item", hlc) {
                        attrs.set<JsonNode>(item, p.path("value").deepCopy<JsonNode>())
                        val meta = F.objectNode()
                        meta.put("unit", p.path("unit").asText(null))
                        meta.put("method", p.path("method").asText(null))
                        meta.put("equipmentId", p.path("equipmentId").asText(null))
                        meta.put("measuredAt", p.path("measuredAt").asText(null))
                        meta.put("measurementId", p.path("_server").path("measurementId").asText(null))
                        measureMeta.set<JsonNode>(item, meta)
                    }
                }
            }
            "DefectAttributesSet" -> p.path("fields").properties().forEach { f ->
                lww("attrs." + f.key, hlc) { attrs.set<JsonNode>(f.key, f.value.deepCopy<JsonNode>()) }
            }
            "DefectMemberLinked" -> lww("location", hlc) { locationNodeId = uuid(p, "locationNodeId") }
            "PhotoAttached" -> {
                val photo = p.path("photoId").asText()
                lww("photo:$photo", hlc) { photos[photo] = true }
            }
            "PhotoDetached" -> {
                val photo = p.path("photoId").asText()
                lww("photo:$photo", hlc) { photos[photo] = false }
            }
            "VoiceMemoAttached" -> {
                val v = F.objectNode()
                v.put("voiceMemoId", p.path("voiceMemoId").asText())
                v.put("attachmentId", p.path("attachmentId").asText(null))
                v.put("transcript", p.path("transcript").asText(null))
                v.put("sttModel", p.path("sttModel").asText(null))
                voiceMemos.putIfAbsent(p.path("voiceMemoId").asText(), v)
            }
            "AiSuggestionAttached" -> aiAttached.merge(p.path("suggestionId").asText(), hlc!!) { a, b ->
                if (Hlc.compare(a, b) >= 0) a else b
            }
            "AiSuggestionDecided" -> aiDecided.putIfAbsent(p.path("suggestionId").asText(), p.path("decision").asText())
            "DefectVerified" -> lww("verified", hlc) { verified = true }
            "DefectUnverified" -> lww("verified", hlc) { verified = false }
            "DefectRemoved" -> {
                removed = true
                lww("removed", hlc) { removedReason = p.path("reason").asText(null) }
            }
            else -> throw IllegalArgumentException("알 수 없는 결함 이벤트: " + e.eventType)
        }
        versionVector.merge(e.deviceId!!.toString(), hlc!!) { a, b -> if (Hlc.compare(a, b) >= 0) a else b }
        version++
        lastSeq = Math.max(lastSeq, e.seq)
        val at = updatedAt
        if (at == null || e.receivedAt!!.isAfter(at)) {
            updatedAt = e.receivedAt
        }
        return this
    }

    private fun lww(field: String, hlc: String?, change: () -> Unit) {
        val cur = fieldHlc[field]
        if (cur != null && Hlc.compare(cur, hlc) >= 0) {
            return   // 늦게 도착한 옛 값
        }
        change()
        fieldHlc[field] = hlc
    }

    // ------------------------------------------------------------------ 파생 상태

    fun complete(): Boolean {
        val t = typeCode
        return t != null && DefectTypes.complete(t, Predicate { attrs.hasNonNull(it) })
    }

    /** 미결 AI 제안(첨부 − 결정 중 HLC 가 가장 늦은 것) */
    fun aiPending(): UUID? {
        var best: String? = null
        var bestHlc: String? = null
        for ((key, value) in aiAttached) {
            if (!aiDecided.containsKey(key) && (bestHlc == null || Hlc.compare(value, bestHlc) > 0)) {
                best = key
                bestHlc = value
            }
        }
        return if (best == null) null else UUID.fromString(best)
    }

    /** A6.1: REMOVED > VERIFIED > (필수값 완비 ? (미결 AI ? AI_SUGGESTED : RECORDED) : DRAFT) */
    fun status(): String {
        if (removed) {
            return "REMOVED"
        }
        if (verified) {
            return "VERIFIED"
        }
        if (!complete()) {
            return "DRAFT"
        }
        return if (aiPending() != null) "AI_SUGGESTED" else "RECORDED"
    }

    fun attachedPhotos(): List<String> {
        val out = mutableListOf<String>()
        photos.forEach { (k, v) ->
            if (v) {
                out.add(k)
            }
        }
        return out
    }

    fun fieldHlc(field: String): String? = fieldHlc[field]

    fun id(): UUID? = id
    fun roundId(): UUID? = roundId
    fun zoneId(): UUID? = zoneId
    fun code(): String? = code
    fun locationNodeId(): UUID? = locationNodeId
    fun sheetId(): UUID? = sheetId
    fun sheetVersion(): Int? = sheetVersion
    fun typeCode(): String? = typeCode
    fun subtypeCode(): String? = subtypeCode
    fun geomNorm(): JsonNode = geomNorm
    fun attrs(): ObjectNode = attrs
    fun measureMeta(): ObjectNode = measureMeta
    fun fieldHlcMap(): Map<String, String?> = Collections.unmodifiableMap(fieldHlc)
    fun versionVector(): Map<String, String> = Collections.unmodifiableMap(versionVector)
    fun voiceMemos(): List<ObjectNode> = Collections.unmodifiableList(ArrayList(voiceMemos.values))
    fun removed(): Boolean = removed
    fun removedReason(): String? = removedReason
    fun version(): Long = version
    fun lastSeq(): Long = lastSeq
    fun updatedAt(): Instant? = updatedAt
    fun createdBy(): UUID? = createdBy
    fun createdDevice(): UUID? = createdDevice
    fun created(): Boolean = created

    /** 수렴성 비교용 정규 표현(버전 · seq · 시각 제외 — 적용 순서와 무관한 내용만) */
    fun contentView(): Map<String, Any?> {
        val m = TreeMap<String, Any?>()
        m["code"] = code.toString()
        m["type"] = "$typeCode/$subtypeCode"
        m["geom"] = geomNorm.toString()
        m["location"] = locationNodeId.toString()
        m["attrs"] = asMap(attrs)
        m["photos"] = attachedPhotos()
        m["voice"] = ArrayList(voiceMemos.keys)
        m["ai"] = aiPending().toString()
        m["status"] = status()
        m["versionVector"] = TreeMap(versionVector)
        m["fieldHlc"] = TreeMap(fieldHlc)
        return m
    }

    companion object {
        private val F: JsonNodeFactory = JsonNodeFactory.instance

        @JvmStatic
        fun replay(id: UUID?, events: List<StoredEvent>): DefectState {
            val s = DefectState(id)
            events.forEach { s.apply(it) }
            return s
        }

        private fun uuid(p: JsonNode, f: String): UUID? = if (p.hasNonNull(f)) UUID.fromString(p.get(f).asText()) else null

        private fun asMap(n: ObjectNode): Map<String, String> {
            val m = TreeMap<String, String>()
            n.properties().forEach { f -> m[f.key] = f.value.toString() }
            return m
        }
    }
}
