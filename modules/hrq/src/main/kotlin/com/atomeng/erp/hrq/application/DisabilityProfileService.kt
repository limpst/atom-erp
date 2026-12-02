package com.atomeng.erp.hrq.application

import com.atomeng.common.core.pii.PiiCipher
import com.atomeng.erp.hrq.domain.workplace.StandardWorkplaceMetrics.Severity
import java.sql.Date
import java.time.LocalDate
import java.util.UUID
import org.slf4j.LoggerFactory
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowCallbackHandler
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 장애 정보(hrq.disability_profile) 저장 · 읽기 — 장애 정도(severity)는 [PiiCipher] 로 암호화해 `severity_enc` 에만 둔다
 * (BR-HRQ-010, 설계 03 B3 "severity_enc — 중증/경증", V0071). 인정 시작 · 끝 날짜는 설계대로 평문(집계 기간 판정용).
 *
 * - AAD = `hrq.disability_profile:{employeeId}` — 암호문을 다른 직원 행으로 옮기면 복호화 실패.
 * - 복호화 결과(장애 정도)를 밖으로 내는 곳은 권한 있는 명단 조회(@Audited VIEW_PII)뿐이다. 월별 지표는 서버 안에서 세기만 하고
 *   개인 값을 돌려주지 않는다(설계 03 "집계는 배치 전용 계정에서만 복호화" 의 앱 판).
 * - [encryptLegacyAndRotate]: V0071 전 평문 행(severity) 이전 + 활성 키가 아닌 버전 행 다시 감싸기(키 회전). 기동 때 1회 · 멱등.
 */
@Service
class DisabilityProfileService(private val jdbc: JdbcTemplate, private val cipher: PiiCipher) {

    /** 한 사람의 장애 정보(복호화된 값 — 서비스 밖으로는 명단 조회만) */
    data class Profile(val employeeId: UUID, val severity: Severity, val recognizedOn: LocalDate, val validTo: LocalDate?) {
        fun activeOn(d: LocalDate): Boolean = !recognizedOn.isAfter(d) && (validTo == null || !validTo.isBefore(d))
    }

    data class MigrationResult(val encrypted: Int, val rotated: Int)

    /** 저장(있으면 교체). 평문 칸은 비운다 */
    @Transactional
    fun upsert(employeeId: UUID, severity: Severity, recognizedOn: LocalDate, validTo: LocalDate?, by: UUID) {
        val enc = cipher.encrypt(severity.name, aad(employeeId))
        jdbc.update(
            """
            INSERT INTO hrq.disability_profile(employee_id, severity, severity_enc, pii_key_version, recognized_on, valid_to,
                                               created_by, updated_by)
            VALUES (?, NULL, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (employee_id) DO UPDATE SET severity = NULL, severity_enc = EXCLUDED.severity_enc,
                pii_key_version = EXCLUDED.pii_key_version, recognized_on = EXCLUDED.recognized_on, valid_to = EXCLUDED.valid_to,
                updated_at = now(), updated_by = EXCLUDED.updated_by
            """.trimIndent(),
            employeeId, enc, cipher.activeVersion, Date.valueOf(recognizedOn), validTo?.let { Date.valueOf(it) }, by, by,
        )
    }

    /** 전원(복호화). 아직 이전되지 않은 평문 행도 읽는다(기동 이전 전 짧은 구간 대비) */
    @Transactional(readOnly = true)
    fun all(): Map<UUID, Profile> {
        val out = HashMap<UUID, Profile>()
        jdbc.query(
            "SELECT employee_id, severity, severity_enc, recognized_on, valid_to FROM hrq.disability_profile",
            RowCallbackHandler { rs ->
                val id = rs.getObject("employee_id", UUID::class.java)
                val enc = rs.getString("severity_enc")
                val sev = if (enc != null) cipher.decrypt(enc, aad(id)) else rs.getString("severity")
                out[id] = Profile(id, Severity.valueOf(sev), rs.getDate("recognized_on").toLocalDate(), rs.getDate("valid_to")?.toLocalDate())
            },
        )
        return out
    }

    /** V0071 이전 평문 행 암호화 + 키 회전(활성 버전이 아닌 행). 행 잠금(SKIP LOCKED)으로 여러 인스턴스가 같이 돌아도 한 번만 */
    @Transactional
    fun encryptLegacyAndRotate(): MigrationResult {
        var encrypted = 0
        var rotated = 0
        val rows = jdbc.queryForList(
            """
            SELECT employee_id, severity, severity_enc FROM hrq.disability_profile
             WHERE severity_enc IS NULL OR pii_key_version <> ? FOR UPDATE SKIP LOCKED
            """.trimIndent(),
            cipher.activeVersion,
        )
        for (r in rows) {
            val id = r["employee_id"] as UUID
            val old = r["severity_enc"] as String?
            val enc = if (old == null) cipher.encrypt(Severity.valueOf(r["severity"] as String).name, aad(id)) else cipher.rotate(old, aad(id))
            jdbc.update(
                "UPDATE hrq.disability_profile SET severity = NULL, severity_enc = ?, pii_key_version = ?, updated_at = now() WHERE employee_id = ?",
                enc, cipher.activeVersion, id,
            )
            if (old == null) encrypted++ else rotated++
        }
        if (encrypted + rotated > 0) {
            log.info("hrq disability_profile 암호화 이전 {}건 · 키 회전 {}건(활성 v{})", encrypted, rotated, cipher.activeVersion)
        }
        return MigrationResult(encrypted, rotated)
    }

    private companion object {
        val log = LoggerFactory.getLogger(DisabilityProfileService::class.java)

        fun aad(employeeId: UUID): String = "hrq.disability_profile:$employeeId"
    }
}
