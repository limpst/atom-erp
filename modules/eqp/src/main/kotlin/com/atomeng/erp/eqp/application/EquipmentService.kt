package com.atomeng.erp.eqp.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.common.web.http.IfMatch
import com.atomeng.erp.eqp.adapter.out.persistence.EqpJdbc
import com.atomeng.erp.eqp.adapter.out.persistence.EqpJdbc.EquipmentRow
import com.atomeng.erp.eqp.api.EqpEvents
import com.atomeng.erp.eqp.domain.EquipmentStatus
import com.atomeng.erp.eqp.domain.QrToken
import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.databind.ObjectMapper
import java.math.BigDecimal
import java.security.SecureRandom
import java.sql.Timestamp
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import org.springframework.dao.DuplicateKeyException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 장비 대장 (FR-EQP-001·002, BR-EQP-008, 04-IMPL Step 3·5).
 * 코드 채번 EQ-{유형}-{4자리}(카운터 테이블 ON CONFLICT), QR 서명키 32바이트(응답 · 감사 로그에 노출 금지),
 * 교정 비대상 유형은 등록 즉시 AVAILABLE, 폐기는 상태 DISPOSED(행 삭제 금지 트리거).
 */
@Service
class EquipmentService(
    private val eqp: EqpJdbc,
    private val outbox: OutboxPublisher,
    private val audit: AuditLog,
    private val actor: CurrentActor,
    private val validity: CalibrationValidityService,
    private val om: ObjectMapper,
    private val clock: Clock,
) {

    @JvmRecord
    data class Register(
        val typeCode: String?,
        val serialNo: String?,
        val model: String?,
        val manufacturer: String?,
        val ownership: String?,
        val parentId: UUID?,
        val spec: Map<String, Any?>?,
        val nfcUid: String?,
        val homeLocation: String?,
        val acquiredOn: LocalDate?,
        val acquisitionCost: BigDecimal?,
        val usefulLifeMonths: Int?,
        val salvageValue: BigDecimal?,
        val depreciationMethod: String?,
        val dailyRate: BigDecimal?,
    )

    @JvmRecord
    data class Change(
        val model: String?,
        val manufacturer: String?,
        val homeLocation: String?,
        val dailyRate: BigDecimal?,
        val nfcUid: String?,
        val spec: Map<String, Any?>?,
    )

    private val random = SecureRandom()

    fun today(): LocalDate = LocalDate.now(clock.withZone(SEOUL))

    @Transactional
    fun register(r: Register): EquipmentRow {
        val by = actor.actorIdOrSystem()
        val types = eqp.jdbc().queryForList("SELECT id, calibration_required FROM eqp.equipment_type WHERE code = ?",
            r.typeCode)
        if (types.isEmpty()) {
            throw DomainException(EqpErrors.INVALID, "알 수 없는 장비 유형: " + r.typeCode)
        }
        val typeId = types[0]["id"] as UUID?
        val calRequired = types[0]["calibration_required"] as Boolean
        if (r.parentId != null) {
            eqp.get(r.parentId)
        }
        val dup: Int? = eqp.jdbc().queryForObject("SELECT count(*) FROM eqp.equipment WHERE type_id = ? AND serial_no = ?",
            Int::class.javaObjectType, typeId, r.serialNo)
        if (dup != null && dup > 0) {
            throw DomainException(EqpErrors.SERIAL_DUPLICATE, "같은 유형에 이미 등록된 시리얼: " + r.serialNo)
        }
        val seq: Int? = eqp.jdbc().queryForObject(
            """
            INSERT INTO eqp.code_sequence(type_code, last_seq) VALUES (?, 1)
            ON CONFLICT (type_code) DO UPDATE SET last_seq = eqp.code_sequence.last_seq + 1
            RETURNING last_seq
            """.trimIndent(), Int::class.javaObjectType, r.typeCode)
        val code = "EQ-%s-%04d".format(r.typeCode, seq)
        val secret = ByteArray(32)
        random.nextBytes(secret)
        val id = UuidV7.next()
        try {
            eqp.jdbc().update(
                """
                INSERT INTO eqp.equipment(id, code, type_id, parent_id, model, manufacturer, serial_no, ownership, spec,
                                          nfc_uid, qr_secret, home_location, acquired_on, acquisition_cost,
                                          useful_life_months, salvage_value, depreciation_method, daily_rate,
                                          created_by, updated_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(),
                id, code, typeId, r.parentId, r.model, r.manufacturer, r.serialNo,
                r.ownership ?: "OWNED", json(r.spec), r.nfcUid, secret,
                r.homeLocation, EqpJdbc.d(r.acquiredOn), r.acquisitionCost, r.usefulLifeMonths,
                r.salvageValue ?: BigDecimal.ZERO,
                r.depreciationMethod ?: "SL", r.dailyRate, by, by)
        } catch (e: DuplicateKeyException) {
            throw DomainException(EqpErrors.SERIAL_DUPLICATE, "중복 등록(시리얼 · NFC UID): " + r.serialNo)
        }
        eqp.history(id, null, EquipmentStatus.REGISTERED.name, "REGISTER", null, by)
        var row = eqp.get(id)
        if (!calRequired) {   // 교정 비대상(코어채취기 · 드론 등) — 최초 교정 없이 사용 가능
            eqp.transition(row, EquipmentStatus.AVAILABLE, "REGISTER_NO_CAL", null, by)
            row = eqp.get(id)
        }
        outbox.publish(EqpEvents.EquipmentRegistered(id, code, r.typeCode, r.acquisitionCost))
        audit.append("EQP", AuditLog.Action.CREATE, "equipment", id, null, view(row))
        return row
    }

    fun get(id: UUID?): EquipmentRow = eqp.get(id)

    /** 상세 카드(설계 A7.2): 대장 + 오늘 유효성 + 최근 교정 5건 + 최근 반출 10건 */
    @Transactional(readOnly = true)
    fun card(id: UUID?): MutableMap<String, Any?> {
        val e = eqp.get(id)
        val m = view(e)
        m["validityToday"] = validity.validate(id, today(), null)
        m["calibrations"] = eqp.jdbc().queryForList(
            """
            SELECT id, calibrated_on, next_due_on, next_due_estimated, result, cert_no, lab_name, lab_accreditation_no
              FROM eqp.calibration WHERE equipment_id = ? ORDER BY calibrated_on DESC, created_at DESC LIMIT 5
            """.trimIndent(), id)
        m["checkouts"] = eqp.jdbc().queryForList(
            """
            SELECT id, project_id, out_by, out_at, in_at, usage_days, sync_conflict FROM eqp.checkout
             WHERE equipment_id = ? ORDER BY out_at DESC LIMIT 10
            """.trimIndent(), id)
        m["children"] = eqp.children(id).map { c -> mapOf("id" to c.id, "code" to c.code) }
        return m
    }

    fun list(status: String?, type: String?, calDueWithinDays: Int?, page: Int, size: Int): List<EquipmentRow> =
        eqp.list(status, type, calDueWithinDays, today(), size, page.toLong() * size) // int 곱 오버플로 → 음수 OFFSET 500 방지(SEC)

    fun count(status: String?, type: String?, calDueWithinDays: Int?): Long =
        eqp.count(status, type, calDueWithinDays, today())

    @Transactional
    fun change(id: UUID?, expectedVersion: Long, c: Change): EquipmentRow {
        val by = actor.actorIdOrSystem()
        val before = eqp.lock(id)
        IfMatch.check(expectedVersion, before.version)
        if (before.status == EquipmentStatus.DISPOSED) {
            throw DomainException(EqpErrors.STATE, "폐기 장비는 수정할 수 없습니다")
        }
        try {
            eqp.jdbc().update(
                """
                UPDATE eqp.equipment SET model = coalesce(?, model), manufacturer = coalesce(?, manufacturer),
                       home_location = coalesce(?, home_location), daily_rate = coalesce(?, daily_rate),
                       nfc_uid = coalesce(?, nfc_uid), spec = coalesce(?::jsonb, spec),
                       version = version + 1, updated_at = now(), updated_by = ?
                 WHERE id = ?
                """.trimIndent(), c.model, c.manufacturer, c.homeLocation, c.dailyRate, c.nfcUid,
                if (c.spec == null) null else json(c.spec), by, id)
        } catch (e: DuplicateKeyException) {
            throw DomainException(EqpErrors.INVALID, "이미 다른 장비에 연결된 NFC UID: " + c.nfcUid)
        }
        val after = eqp.get(id)
        audit.append("EQP", AuditLog.Action.UPDATE, "equipment", id, view(before), view(after))
        return after
    }

    /** BR-EQP-008: 삭제 대신 DISPOSED (전이표: AVAILABLE · IN_REPAIR · LOST → DISPOSED) */
    @Transactional
    fun dispose(id: UUID?, expectedVersion: Long, disposedOn: LocalDate?, amount: BigDecimal?, reason: String?): EquipmentRow {
        val by = actor.actorIdOrSystem()
        val before = eqp.lock(id)
        IfMatch.check(expectedVersion, before.version)
        eqp.transition(before, EquipmentStatus.DISPOSED, "DISPOSE", null, by)
        eqp.jdbc().update("UPDATE eqp.equipment SET disposed_on = ?, disposal_amount = ?, nfc_uid = NULL WHERE id = ?",
            EqpJdbc.d(disposedOn ?: today()), amount, id)
        val after = eqp.get(id)
        val a = view(after)
        a["reason"] = reason
        audit.append("EQP", AuditLog.Action.DELETE, "equipment", id, view(before), a)
        return after
    }

    /**
     * 라벨 발급(FR-EQP-002, 04-IMPL Step 5). rotate=true 면 qr_secret 을 새로 만들어 이전 라벨을 모두 무효화한다.
     * 반환: token · qrUrl · zpl (50×30mm, 203dpi). secret 은 반환하지 않는다.
     */
    @Transactional
    fun issueLabel(id: UUID?, rotate: Boolean): Map<String, Any?> {
        val by = actor.actorIdOrSystem()
        val e = eqp.lock(id)
        if (rotate) {
            val secret = ByteArray(32)
            random.nextBytes(secret)
            eqp.jdbc().update("UPDATE eqp.equipment SET qr_secret = ? WHERE id = ?", secret, id)
        }
        val now = clock.instant()
        eqp.jdbc().update("UPDATE eqp.equipment SET qr_issued_at = ?, updated_at = now(), updated_by = ? WHERE id = ?",
            Timestamp.from(now), by, id)
        val token = QrToken.issue(e.code, now.epochSecond, eqp.qrSecret(id))
        val url = QR_URL_BASE + token
        // Java text block 과 같은 결과: 들여쓰기 제거, 줄 사이 \n, 마지막 줄 뒤 줄바꿈 없음
        val zpl = """
            ^XA^CI28
            ^PW400^LL240
            ^FO15,15^BQN,2,4^FDLA,%s^FS
            ^FO190,25^A0N,28,28^FD%s^FS
            ^FO190,65^A0N,22,22^FD%s^FS
            ^FO190,100^A0N,20,20^FDS/N %s^FS
            ^FO190,135^A0N,20,20^FDATOM ENG^FS
            ^XZ
            """.trimIndent().format(url, zplSafe(e.code), zplSafe(e.typeName), zplSafe(e.serialNo))
        audit.append("EQP", AuditLog.Action.UPDATE, "equipment-label", id, null,
            mapOf("code" to e.code, "rotated" to rotate, "issuedAt" to now.toString()))
        val m = LinkedHashMap<String, Any?>()
        m["equipmentId"] = id
        m["code"] = e.code
        m["token"] = token
        m["qrUrl"] = url
        m["zpl"] = zpl
        m["rotated"] = rotate
        return m
    }

    /** QR 토큰 검증 → 장비. 형식 오류 400, 서명 불일치(위조 · 회전 전 라벨) 403 */
    fun verifyQr(token: String?): EquipmentRow {
        val p: QrToken.Parsed
        try {
            p = QrToken.parse(token)
        } catch (ex: IllegalArgumentException) {
            throw DomainException(EqpErrors.QR_FORMAT, "QR 토큰 형식 오류")
        }
        val e = eqp.findByCode(p.code)
            .orElseThrow { DomainException(EqpErrors.QR_SIGNATURE, "등록되지 않은 장비 코드(위조 의심)") }
        if (!QrToken.verify(p, eqp.qrSecret(e.id))) {
            throw DomainException(EqpErrors.QR_SIGNATURE, "QR 서명 불일치: " + p.code)
        }
        return e
    }

    /** GET /scan/{token}: 장비 요약 + 오늘 유효성 + 가능 액션 */
    @Transactional(readOnly = true)
    fun scan(token: String?): Map<String, Any?> {
        val e = verifyQr(token)
        val v = validity.validate(e.id, today(), null)
        val active = eqp.jdbc().queryForList(
            """
            SELECT id, project_id, out_by, out_at FROM eqp.checkout
             WHERE equipment_id = ? AND in_at IS NULL AND NOT sync_conflict
            """.trimIndent(), e.id)
        val actions = ArrayList<String>()
        if (active.isNotEmpty()) {
            actions.add("RETURN")
        } else if (v.valid && !e.status.isUnusable()) {
            actions.add("CHECKOUT")
        }
        actions.add("REPORT_FAULT")
        val m = LinkedHashMap<String, Any?>()
        m["equipmentId"] = e.id
        m["code"] = e.code
        m["typeCode"] = e.typeCode
        m["typeName"] = e.typeName
        m["status"] = e.status
        m["validity"] = v
        m["activeCheckout"] = if (active.isEmpty()) null else active[0]
        m["actions"] = actions
        return m
    }

    fun view(e: EquipmentRow): MutableMap<String, Any?> {
        val m = LinkedHashMap<String, Any?>()
        m["id"] = e.id
        m["code"] = e.code
        m["typeCode"] = e.typeCode
        m["typeName"] = e.typeName
        m["parentId"] = e.parentId
        m["model"] = e.model
        m["manufacturer"] = e.manufacturer
        m["serialNo"] = e.serialNo
        m["ownership"] = e.ownership
        m["status"] = e.status
        m["spec"] = readMap(e.spec)
        m["nfcUid"] = e.nfcUid
        m["homeLocation"] = e.homeLocation
        m["acquiredOn"] = e.acquiredOn
        m["acquisitionCost"] = e.acquisitionCost
        m["usefulLifeMonths"] = e.usefulLifeMonths
        m["dailyRate"] = e.dailyRate
        m["disposedOn"] = e.disposedOn
        m["version"] = e.version
        return m
    }

    private fun json(m: Map<String, Any?>?): String {
        try {
            return om.writeValueAsString(m ?: mapOf<String, Any?>())
        } catch (e: JsonProcessingException) {
            throw DomainException(EqpErrors.INVALID, "spec JSON 오류")
        }
    }

    private fun readMap(json: String?): Any? {
        try {
            return if (json == null) null else om.readTree(json)
        } catch (e: JsonProcessingException) {
            return null
        }
    }

    companion object {
        @JvmField
        val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")
        const val QR_URL_BASE = "https://erp.atom-eng.local/q/"

        /**
         * ZPL 필드 데이터 정화 (보안 검토 2026-10-19): 사용자가 입력한 시리얼 · 유형명에 ZPL 명령 접두(^ · ~)나 줄바꿈이 있으면
         * 라벨 프린터 명령이 주입된다(예: "^FS^XA…"). 명령 문자를 제거하고 줄바꿈은 공백으로 바꾼다.
         */
        @JvmStatic
        fun zplSafe(v: String?): String {
            if (v == null) {
                return ""
            }
            return v.replace("^", "").replace("~", "").replace('\r', ' ').replace('\n', ' ')
        }
    }
}
