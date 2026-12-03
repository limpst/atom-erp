package com.atomeng.erp.hrq.application

import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.core.pii.Pii
import com.atomeng.common.core.pii.PiiCipher
import com.atomeng.common.core.pii.PiiMasking
import com.atomeng.erp.hrq.domain.workplace.StandardWorkplaceMetrics.Severity
import java.sql.Date
import java.sql.ResultSet
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import org.slf4j.LoggerFactory
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowCallbackHandler
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 장애 정보(hrq.disability_profile) 저장 · 읽기 — 장애 정도(severity)는 [PiiCipher] 로 암호화해 `severity_enc` 에만 둔다
 * (BR-HRQ-010, 설계 03 B3 "severity_enc — 중증/경증", V0071). 인정 시작 · 끝 날짜는 설계대로 평문(집계 기간 판정용).
 *
 * - AAD = `hrq.disability_profile:{employeeId}` — 암호문을 다른 직원 행으로 옮기면 복호화 실패.
 * - 복호화 결과(장애 정도)를 밖으로 내는 곳은 권한 있는 조회(@Audited VIEW_PII)뿐이다. 월별 지표는 서버 안에서 세기만 하고
 *   개인 값을 돌려주지 않는다(설계 03 "집계는 배치 전용 계정에서만 복호화" 의 앱 판).
 * - [encryptLegacyAndRotate]: V0071 전 평문 행(severity) 이전 + 활성 키가 아닌 버전 행 다시 감싸기(키 회전). 기동 때 1회 · 멱등.
 *
 * 2026-12-03 묶음 Q(V0079 · V0080): 입력 API 용 등록 · 수정 · 종료. 현재 값은 `disability_profile` 한 행이고, 바뀔 때마다
 * `disability_profile_event` 에 새 행(append-only, 장애 정도 암호문 AAD = `hrq.disability_profile_event:{eventId}`)을 남긴다 —
 * 덮어써도 이력은 남는다. 이벤트가 없는 옛 행(시드 · V0079 전)은 처음 고칠 때 현재 값을 BASELINE 이벤트로 먼저 남긴다.
 * 평문 칸 `severity` 는 V0080 에서 지운다. 이 서비스는 그 칸이 있는 DB(V0079 까지) · 없는 DB 둘 다에서 동작한다
 * (V0080 이 남은 평문 때문에 실패하면 `SPRING_FLYWAY_TARGET=0079` 로 기동해 이전한다).
 * 로그 · 예외 메시지에는 장애 정도를 넣지 않는다.
 */
@Service
class DisabilityProfileService(private val jdbc: JdbcTemplate, private val cipher: PiiCipher) {

    /** 한 사람의 장애 정보(복호화된 값 — 서비스 밖으로는 감사되는 조회만) */
    data class Profile(val employeeId: UUID, val severity: Severity, val recognizedOn: LocalDate, val validTo: LocalDate?) {
        fun activeOn(d: LocalDate): Boolean = !recognizedOn.isAfter(d) && (validTo == null || !validTo.isBefore(d))
    }

    /** @param rotated 현재 값 행 회전 수, @param rotatedOther 이벤트 · 근거 문서 · CSV 미리보기 회전 수 */
    data class MigrationResult(val encrypted: Int, val rotated: Int, val rotatedOther: Int = 0)

    /** 쓰기 응답 — 장애 정도는 돌려주지 않는다(응답 노출 최소화) */
    @JvmRecord
    data class Saved(
        val employeeId: UUID,
        val revision: Int,
        val event: String,
        val recognizedOn: LocalDate,
        val validTo: LocalDate?,
        val evidenceId: UUID?,
    )

    /** 목록 한 줄(장애 정도 없음 · 이름 가림) */
    @JvmRecord
    data class Summary(
        val employeeId: UUID,
        val empNo: String,
        @Pii(Pii.Kind.NAME) val maskedName: String?,
        val recognizedOn: LocalDate,
        val validTo: LocalDate?,
        val active: Boolean,
        val revision: Int,
        val hasEvidence: Boolean,
        val updatedAt: Instant?,
    )

    @JvmRecord
    data class EventView(
        val id: UUID,
        val revision: Int,
        val event: String,
        @Pii val severity: String,
        val recognizedOn: LocalDate,
        val validTo: LocalDate?,
        val evidenceId: UUID?,
        val reason: String?,
        val source: String,
        val recordedAt: Instant?,
        val recordedBy: UUID,
    )

    /** 한 사람 상세(복호화) — 컨트롤러가 VIEW_PII 감사를 남긴다 */
    @JvmRecord
    data class Detail(
        val employeeId: UUID,
        val empNo: String,
        @Pii(Pii.Kind.NAME) val maskedName: String?,
        val registered: Boolean,
        @Pii val severity: String?,
        val recognizedOn: LocalDate?,
        val validTo: LocalDate?,
        val revision: Int?,
        val evidenceId: UUID?,
        val events: List<EventView>,
    )

    /** 입력 출처(이벤트 source) */
    enum class Source { MANUAL, CSV, SYSTEM }

    /** 저장(있으면 수정). 개발 시드 · 시험용 — 수정이면 이벤트 사유 "시스템 갱신" */
    @Transactional
    fun upsert(employeeId: UUID, severity: Severity, recognizedOn: LocalDate, validTo: LocalDate?, by: UUID) {
        if (exists(employeeId)) {
            update(employeeId, null, severity, recognizedOn, validTo, null, "시스템 갱신", by, Source.SYSTEM, null)
        } else {
            register(employeeId, severity, recognizedOn, validTo, null, by, Source.SYSTEM, null)
        }
    }

    /** 새로 등록(revision 1, REGISTER 이벤트). 이미 있으면 409 HRQ-409-005 */
    @Transactional
    fun register(
        employeeId: UUID,
        severity: Severity,
        recognizedOn: LocalDate,
        validTo: LocalDate?,
        evidenceId: UUID?,
        by: UUID,
        source: Source = Source.MANUAL,
        importBatchId: UUID? = null,
    ): Saved {
        requireEmployee(employeeId)
        requirePeriod(recognizedOn, validTo)
        requireEvidence(employeeId, evidenceId)
        if (lockCurrent(employeeId) != null) {
            throw DomainException(HrqInputErrors.ALREADY_EXISTS, "이미 장애 정보가 있습니다 — 수정 또는 종료를 쓰세요")
        }
        jdbc.update(
            """
            INSERT INTO hrq.disability_profile(employee_id, severity_enc, pii_key_version, recognized_on, valid_to, evidence_id,
                                               revision, created_by, updated_by)
            VALUES (?, ?, ?, ?, ?, ?, 1, ?, ?)
            """.trimIndent(),
            employeeId, cipher.encrypt(severity.name, aad(employeeId)), cipher.activeVersion, Date.valueOf(recognizedOn),
            validTo?.let { Date.valueOf(it) }, evidenceId, by, by,
        )
        appendEvent(employeeId, 1, "REGISTER", severity, recognizedOn, validTo, evidenceId, null, source, importBatchId, by)
        return Saved(employeeId, 1, "REGISTER", recognizedOn, validTo, evidenceId)
    }

    /**
     * 수정 — 현재 값을 바꾸고 UPDATE 이벤트를 남긴다(옛 값은 이벤트로 남아 있다). [expectedRevision] 이 있으면 낙관적 잠금(409 HRQ-409-006).
     * [evidenceId] null 이면 기존 근거 문서를 그대로 둔다.
     */
    @Transactional
    fun update(
        employeeId: UUID,
        expectedRevision: Int?,
        severity: Severity,
        recognizedOn: LocalDate,
        validTo: LocalDate?,
        evidenceId: UUID?,
        reason: String?,
        by: UUID,
        source: Source = Source.MANUAL,
        importBatchId: UUID? = null,
    ): Saved {
        requirePeriod(recognizedOn, validTo)
        requireEvidence(employeeId, evidenceId)
        val cur = lockedForChange(employeeId, expectedRevision)
        val reasonText = requireReason(reason)
        val next = cur.revision + 1
        val evidence = evidenceId ?: cur.evidenceId
        writeCurrent(employeeId, severity, recognizedOn, validTo, evidence, next, by)
        appendEvent(employeeId, next, "UPDATE", severity, recognizedOn, validTo, evidence, reasonText, source, importBatchId, by)
        return Saved(employeeId, next, "UPDATE", recognizedOn, validTo, evidence)
    }

    /** 종료 — 인정 끝 날짜를 [endOn] 으로(END 이벤트). 지표는 그 다음 날부터 장애인으로 세지 않는다 */
    @Transactional
    fun end(employeeId: UUID, expectedRevision: Int?, endOn: LocalDate, reason: String?, by: UUID): Saved {
        val cur = lockedForChange(employeeId, expectedRevision)
        val reasonText = requireReason(reason)
        if (endOn.isBefore(cur.recognizedOn)) {
            throw DomainException(HrqErrors.INVALID, "종료일은 인정 시작일과 같거나 뒤여야 합니다")
        }
        if (cur.validTo == endOn) {
            throw DomainException(HrqErrors.INVALID_STATE, "이미 그날로 종료되어 있습니다")
        }
        val next = cur.revision + 1
        writeCurrent(employeeId, cur.severity, cur.recognizedOn, endOn, cur.evidenceId, next, by)
        appendEvent(employeeId, next, "END", cur.severity, cur.recognizedOn, endOn, cur.evidenceId, reasonText, Source.MANUAL, null, by)
        return Saved(employeeId, next, "END", cur.recognizedOn, endOn, cur.evidenceId)
    }

    /** 등록된 사람 목록(장애 정도 없음 · 이름 가림) */
    @Transactional(readOnly = true)
    fun summaries(today: LocalDate): List<Summary> = jdbc.query(
        """
        SELECT d.employee_id, e.emp_no, e.name, d.recognized_on, d.valid_to, d.revision, d.evidence_id, d.updated_at
          FROM hrq.disability_profile d JOIN hrq.employee e ON e.id = d.employee_id
         WHERE e.deleted_at IS NULL
         ORDER BY e.emp_no
        """.trimIndent(),
        RowMapper { rs, _ ->
            val from = rs.getDate("recognized_on").toLocalDate()
            val to = rs.getDate("valid_to")?.toLocalDate()
            Summary(
                rs.getObject("employee_id", UUID::class.java), rs.getString("emp_no"), PiiMasking.mask(Pii.Kind.NAME, rs.getString("name")),
                from, to, !from.isAfter(today) && (to == null || !to.isBefore(today)), rs.getInt("revision"),
                rs.getObject("evidence_id") != null, rs.getTimestamp("updated_at")?.toInstant(),
            )
        },
    )

    /** 한 사람 상세 + 이벤트 전부(복호화). 등록 전이면 registered=false · 이벤트 빈 목록 */
    @Transactional(readOnly = true)
    fun detail(employeeId: UUID): Detail {
        val emp = requireEmployee(employeeId)
        val cur = current(employeeId, lock = false)
        val events = jdbc.query(
            """
            SELECT id, revision, event, severity_enc, recognized_on, valid_to, evidence_id, reason, source, recorded_at, recorded_by
              FROM hrq.disability_profile_event WHERE employee_id = ? ORDER BY revision DESC
            """.trimIndent(),
            RowMapper { rs, _ ->
                val id = rs.getObject("id", UUID::class.java)
                EventView(
                    id, rs.getInt("revision"), rs.getString("event"), cipher.decrypt(rs.getString("severity_enc"), eventAad(id)),
                    rs.getDate("recognized_on").toLocalDate(), rs.getDate("valid_to")?.toLocalDate(),
                    rs.getObject("evidence_id", UUID::class.java), rs.getString("reason"), rs.getString("source"),
                    rs.getTimestamp("recorded_at")?.toInstant(), rs.getObject("recorded_by", UUID::class.java),
                )
            },
            employeeId,
        )
        return Detail(
            employeeId, emp.first, PiiMasking.mask(Pii.Kind.NAME, emp.second), cur != null, cur?.severity?.name,
            cur?.recognizedOn, cur?.validTo, cur?.revision, cur?.evidenceId, events,
        )
    }

    /** 현재 값(복호화, 잠금 없음) — CSV 미리보기의 "변경 없음" 판정용. 없으면 null */
    @Transactional(readOnly = true)
    fun find(employeeId: UUID): Profile? = current(employeeId, lock = false)?.let { Profile(employeeId, it.severity, it.recognizedOn, it.validTo) }

    /** 전원(복호화). 아직 이전되지 않은 평문 행도 읽는다(V0080 전 · 기동 이전 전 짧은 구간 대비) */
    @Transactional(readOnly = true)
    fun all(): Map<UUID, Profile> {
        val legacy = hasLegacyColumn()
        val out = HashMap<UUID, Profile>()
        jdbc.query(
            "SELECT employee_id, ${if (legacy) "severity" else "NULL AS severity"}, severity_enc, recognized_on, valid_to FROM hrq.disability_profile",
            RowCallbackHandler { rs ->
                val id = rs.getObject("employee_id", UUID::class.java)
                val enc = rs.getString("severity_enc")
                val sev = if (enc != null) cipher.decrypt(enc, aad(id)) else rs.getString("severity")
                out[id] = Profile(id, Severity.valueOf(sev), rs.getDate("recognized_on").toLocalDate(), rs.getDate("valid_to")?.toLocalDate())
            },
        )
        return out
    }

    /**
     * V0071 이전 평문 행 암호화 + 키 회전(활성 버전이 아닌 행 — 현재 값 · 이벤트 · 근거 문서 · CSV 미리보기).
     * 행 잠금(SKIP LOCKED)으로 여러 인스턴스가 같이 돌아도 한 번만. 평문 칸이 이미 없으면(V0080) 이전은 건너뛴다.
     */
    @Transactional
    fun encryptLegacyAndRotate(): MigrationResult {
        var encrypted = 0
        var rotated = 0
        val legacy = hasLegacyColumn()
        val rows = jdbc.queryForList(
            if (legacy) {
                """
                SELECT employee_id, severity, severity_enc FROM hrq.disability_profile
                 WHERE severity_enc IS NULL OR pii_key_version <> ? FOR UPDATE SKIP LOCKED
                """.trimIndent()
            } else {
                "SELECT employee_id, NULL AS severity, severity_enc FROM hrq.disability_profile WHERE pii_key_version <> ? FOR UPDATE SKIP LOCKED"
            },
            cipher.activeVersion,
        )
        for (r in rows) {
            val id = r["employee_id"] as UUID
            val old = r["severity_enc"] as String?
            val enc = if (old == null) cipher.encrypt(Severity.valueOf(r["severity"] as String).name, aad(id)) else cipher.rotate(old, aad(id))
            jdbc.update(
                "UPDATE hrq.disability_profile SET ${if (legacy) "severity = NULL, " else ""}severity_enc = ?, pii_key_version = ?, updated_at = now() " +
                    "WHERE employee_id = ?",
                enc, cipher.activeVersion, id,
            )
            if (old == null) encrypted++ else rotated++
        }
        val other = rotateOthers()
        if (encrypted + rotated + other > 0) {
            log.info("hrq 장애 정보 암호화 이전 {}건 · 키 회전 {}건 · 이력 · 근거 · 미리보기 회전 {}건(활성 v{})", encrypted, rotated, other, cipher.activeVersion)
        }
        return MigrationResult(encrypted, rotated, other)
    }

    /** 평문 장애 정도 칸(V0080 에서 제거)이 아직 있는가 */
    fun hasLegacyColumn(): Boolean = jdbc.queryForObject(
        """
        SELECT EXISTS (SELECT 1 FROM information_schema.columns
                        WHERE table_schema = 'hrq' AND table_name = 'disability_profile' AND column_name = 'severity')
        """.trimIndent(),
        Boolean::class.javaObjectType,
    ) == true

    // ------------------------------------------------------------------ 내부

    private class Current(
        val severity: Severity,
        val recognizedOn: LocalDate,
        val validTo: LocalDate?,
        val revision: Int,
        val evidenceId: UUID?,
    )

    private fun exists(employeeId: UUID): Boolean =
        (jdbc.queryForObject("SELECT count(*) FROM hrq.disability_profile WHERE employee_id = ?", Int::class.javaObjectType, employeeId) ?: 0) > 0

    /** (사번, 이름). 없거나 지운 직원이면 404 */
    private fun requireEmployee(employeeId: UUID): Pair<String, String> = jdbc.query(
        "SELECT emp_no, name FROM hrq.employee WHERE id = ? AND deleted_at IS NULL",
        RowMapper { rs, _ -> rs.getString("emp_no") to rs.getString("name") }, employeeId,
    ).firstOrNull() ?: throw DomainException(HrqErrors.NOT_FOUND, "직원 없음: $employeeId")

    private fun requirePeriod(from: LocalDate, to: LocalDate?) {
        if (to != null && to.isBefore(from)) {
            throw DomainException(HrqErrors.INVALID, "인정 종료일은 시작일과 같거나 뒤여야 합니다")
        }
    }

    private fun requireReason(reason: String?): String {
        val r = reason?.trim().orEmpty()
        if (r.length < 2 || r.length > 500) {
            throw DomainException(HrqErrors.INVALID, "수정 · 종료 사유를 2~500자로 적어 주세요")
        }
        return r
    }

    /** 근거 문서는 같은 직원 것만 */
    private fun requireEvidence(employeeId: UUID, evidenceId: UUID?) {
        if (evidenceId == null) return
        val owner = jdbc.query(
            "SELECT employee_id FROM hrq.disability_evidence WHERE id = ?",
            RowMapper { rs, _ -> rs.getObject("employee_id", UUID::class.java) }, evidenceId,
        ).firstOrNull()
        if (owner != employeeId) {
            throw DomainException(HrqErrors.INVALID, "근거 문서가 없거나 다른 직원의 문서입니다")
        }
    }

    private fun lockCurrent(employeeId: UUID): Current? = current(employeeId, lock = true)

    private fun current(employeeId: UUID, lock: Boolean): Current? {
        val legacy = hasLegacyColumn()
        return jdbc.query(
            "SELECT ${if (legacy) "severity" else "NULL AS severity"}, severity_enc, recognized_on, valid_to, revision, evidence_id " +
                "FROM hrq.disability_profile WHERE employee_id = ?${if (lock) " FOR UPDATE" else ""}",
            RowMapper { rs, _ -> currentOf(rs, employeeId) }, employeeId,
        ).firstOrNull()
    }

    private fun currentOf(rs: ResultSet, employeeId: UUID): Current {
        val enc = rs.getString("severity_enc")
        val sev = if (enc != null) cipher.decrypt(enc, aad(employeeId)) else rs.getString("severity")
        return Current(
            Severity.valueOf(sev), rs.getDate("recognized_on").toLocalDate(), rs.getDate("valid_to")?.toLocalDate(),
            rs.getInt("revision"), rs.getObject("evidence_id", UUID::class.java),
        )
    }

    /** 잠그고 revision 확인 + 이벤트가 없으면 현재 값을 BASELINE 으로 먼저 남긴다 */
    private fun lockedForChange(employeeId: UUID, expectedRevision: Int?): Current {
        requireEmployee(employeeId)
        val cur = lockCurrent(employeeId) ?: throw DomainException(HrqErrors.NOT_FOUND, "장애 정보가 없습니다 — 먼저 등록하세요")
        if (expectedRevision != null && expectedRevision != cur.revision) {
            throw DomainException(HrqInputErrors.STALE_REVISION, "다른 사용자가 먼저 고쳤습니다(현재 revision ${cur.revision})")
                .with("currentRevision", cur.revision)
        }
        val has = (
            jdbc.queryForObject(
                "SELECT count(*) FROM hrq.disability_profile_event WHERE employee_id = ? AND revision = ?",
                Int::class.javaObjectType, employeeId, cur.revision,
            ) ?: 0
            ) > 0
        if (!has) {
            appendEvent(employeeId, cur.revision, "BASELINE", cur.severity, cur.recognizedOn, cur.validTo, cur.evidenceId, null,
                Source.SYSTEM, null, SYSTEM_ACTOR)
        }
        return cur
    }

    private fun writeCurrent(employeeId: UUID, severity: Severity, from: LocalDate, to: LocalDate?, evidenceId: UUID?, revision: Int, by: UUID) {
        val legacy = hasLegacyColumn()
        jdbc.update(
            """
            UPDATE hrq.disability_profile SET ${if (legacy) "severity = NULL, " else ""}severity_enc = ?, pii_key_version = ?,
                   recognized_on = ?, valid_to = ?, evidence_id = ?, revision = ?, updated_at = now(), updated_by = ?
             WHERE employee_id = ?
            """.trimIndent(),
            cipher.encrypt(severity.name, aad(employeeId)), cipher.activeVersion, Date.valueOf(from), to?.let { Date.valueOf(it) },
            evidenceId, revision, by, employeeId,
        )
    }

    private fun appendEvent(
        employeeId: UUID, revision: Int, event: String, severity: Severity, from: LocalDate, to: LocalDate?, evidenceId: UUID?,
        reason: String?, source: Source, importBatchId: UUID?, by: UUID,
    ) {
        val id = UuidV7.next()
        jdbc.update(
            """
            INSERT INTO hrq.disability_profile_event(id, employee_id, revision, event, severity_enc, pii_key_version, recognized_on,
                                                     valid_to, evidence_id, reason, source, import_batch_id, recorded_by)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent(),
            id, employeeId, revision, event, cipher.encrypt(severity.name, eventAad(id)), cipher.activeVersion, Date.valueOf(from),
            to?.let { Date.valueOf(it) }, evidenceId, reason, source.name, importBatchId, by,
        )
    }

    /** 이벤트 · 근거 문서 · CSV 미리보기 암호문 키 회전 */
    private fun rotateOthers(): Int {
        var n = 0
        val v = cipher.activeVersion
        for (r in jdbc.queryForList(
            "SELECT id, severity_enc FROM hrq.disability_profile_event WHERE pii_key_version <> ? FOR UPDATE SKIP LOCKED", v,
        )) {
            val id = r["id"] as UUID
            jdbc.update("UPDATE hrq.disability_profile_event SET severity_enc = ?, pii_key_version = ? WHERE id = ?",
                cipher.rotate(r["severity_enc"] as String, eventAad(id)), v, id)
            n++
        }
        for (r in jdbc.queryForList(
            "SELECT id, file_name_enc, content_enc FROM hrq.disability_evidence WHERE pii_key_version <> ? FOR UPDATE SKIP LOCKED", v,
        )) {
            val id = r["id"] as UUID
            jdbc.update("UPDATE hrq.disability_evidence SET file_name_enc = ?, content_enc = ?, pii_key_version = ? WHERE id = ?",
                cipher.rotate(r["file_name_enc"] as String, DisabilityEvidenceService.nameAad(id)),
                cipher.rotate(r["content_enc"] as String, DisabilityEvidenceService.contentAad(id)), v, id)
            n++
        }
        for (r in jdbc.queryForList(
            "SELECT id, payload_enc FROM hrq.import_batch WHERE status = 'PREVIEW' AND pii_key_version <> ? FOR UPDATE SKIP LOCKED", v,
        )) {
            val id = r["id"] as UUID
            jdbc.update("UPDATE hrq.import_batch SET payload_enc = ?, pii_key_version = ? WHERE id = ?",
                cipher.rotate(r["payload_enc"] as String, HrqImportService.payloadAad(id)), v, id)
            n++
        }
        return n
    }

    private companion object {
        val log = LoggerFactory.getLogger(DisabilityProfileService::class.java)

        /** BASELINE 이벤트 기록자(사람이 아니라 이력 표가 생기기 전 값) */
        val SYSTEM_ACTOR: UUID = CurrentActor.SYSTEM

        fun aad(employeeId: UUID): String = "hrq.disability_profile:$employeeId"

        fun eventAad(eventId: UUID): String = "hrq.disability_profile_event:$eventId"
    }
}
