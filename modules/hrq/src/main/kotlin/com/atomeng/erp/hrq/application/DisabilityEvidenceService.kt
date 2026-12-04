package com.atomeng.erp.hrq.application

import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.error.CoreErrors
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.core.pii.Pii
import com.atomeng.common.core.pii.PiiCipher
import java.security.MessageDigest
import java.time.Instant
import java.util.Base64
import java.util.HexFormat
import java.util.UUID
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 장애 인정 근거 문서(V0079 hrq.disability_evidence) — 장애인 증명서 등 민감정보 원본이라 core 첨부(WORM 객체 저장소 · 프로젝트 범위)에 두지 않고
 * HRQ 표에 [PiiCipher] 암호문으로만 둔다. 파일 이름(사람 이름이 들어 있을 수 있음)도 암호화한다.
 * PDF · PNG · JPEG 만(매직 바이트로 확인), 5 MB 이하. 내려받을 때 SHA-256 을 다시 계산해 기록과 비교한다.
 * 국내 보관 설계(이 표를 국내 DB 로 옮기는 안): docs/PII_DOMESTIC_STORAGE.md.
 */
@Service
class DisabilityEvidenceService(private val jdbc: JdbcTemplate, private val cipher: PiiCipher) {

    /** 저장 결과(파일 이름은 돌려주지 않는다 — 올린 사람이 이미 안다) */
    @JvmRecord
    data class Stored(val id: UUID, val employeeId: UUID, val mimeType: String, val sizeBytes: Int, val sha256: String)

    @JvmRecord
    data class Info(
        val id: UUID,
        @Pii val fileName: String,
        val mimeType: String,
        val sizeBytes: Int,
        val sha256: String,
        val createdAt: Instant?,
        val createdBy: UUID,
    )

    class Content(val fileName: String, val mimeType: String, val bytes: ByteArray)

    @Transactional
    fun store(employeeId: UUID, fileName: String?, bytes: ByteArray, by: UUID): Stored {
        val exists = (jdbc.queryForObject("SELECT count(*) FROM hrq.employee WHERE id = ? AND deleted_at IS NULL",
            Int::class.javaObjectType, employeeId) ?: 0) > 0
        if (!exists) {
            throw DomainException(HrqErrors.NOT_FOUND, "직원 없음: $employeeId")
        }
        if (bytes.isEmpty()) {
            throw DomainException(HrqErrors.INVALID, "빈 파일입니다")
        }
        if (bytes.size > MAX_BYTES) {
            throw DomainException(CoreErrors.PAYLOAD_TOO_LARGE, "근거 문서는 ${MAX_BYTES / 1024 / 1024} MB 이하")
        }
        val mime = sniff(bytes) ?: throw DomainException(HrqErrors.INVALID, "PDF · PNG · JPEG 만 올릴 수 있습니다")
        val name = safeName(fileName, mime)
        val id = UuidV7.next()
        val sha = sha256(bytes)
        jdbc.update(
            """
            INSERT INTO hrq.disability_evidence(id, employee_id, file_name_enc, content_enc, pii_key_version, mime_type, size_bytes,
                                                sha256, created_by)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent(),
            id, employeeId, cipher.encrypt(name, nameAad(id)), cipher.encrypt(B64.encodeToString(bytes), contentAad(id)),
            cipher.activeVersion, mime, bytes.size, sha, by,
        )
        return Stored(id, employeeId, mime, bytes.size, sha)
    }

    /** 그 직원의 근거 문서 목록(파일 이름 복호화 — 감사되는 상세 조회에서만 쓴다) */
    @Transactional(readOnly = true)
    fun list(employeeId: UUID): List<Info> = jdbc.query(
        """
        SELECT id, file_name_enc, mime_type, size_bytes, sha256, created_at, created_by
          FROM hrq.disability_evidence WHERE employee_id = ? ORDER BY created_at DESC, id DESC
        """.trimIndent(),
        RowMapper { rs, _ ->
            val id = rs.getObject("id", UUID::class.java)
            Info(id, cipher.decrypt(rs.getString("file_name_enc"), nameAad(id)), rs.getString("mime_type"), rs.getInt("size_bytes"),
                rs.getString("sha256"), rs.getTimestamp("created_at")?.toInstant(), rs.getObject("created_by", UUID::class.java))
        },
        employeeId,
    )

    /** 원본(복호화 + SHA-256 재확인). 다른 직원 경로로 부르면 404 */
    @Transactional(readOnly = true)
    fun read(employeeId: UUID, evidenceId: UUID): Content {
        val row = jdbc.query(
            "SELECT file_name_enc, content_enc, mime_type, sha256 FROM hrq.disability_evidence WHERE id = ? AND employee_id = ?",
            RowMapper { rs, _ -> listOf(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4)) },
            evidenceId, employeeId,
        ).firstOrNull() ?: throw DomainException(HrqErrors.NOT_FOUND, "근거 문서 없음: $evidenceId")
        val bytes = Base64.getDecoder().decode(cipher.decrypt(row[1], contentAad(evidenceId)))
        if (sha256(bytes) != row[3]) {
            throw DomainException(CoreErrors.ATTACHMENT_HASH_MISMATCH, "근거 문서 해시가 기록과 다릅니다")
        }
        return Content(cipher.decrypt(row[0], nameAad(evidenceId)), row[2], bytes)
    }

    companion object {
        const val MAX_BYTES = 5 * 1024 * 1024
        private val B64: Base64.Encoder = Base64.getEncoder()

        @JvmStatic
        fun nameAad(id: UUID): String = "hrq.disability_evidence:$id:name"

        @JvmStatic
        fun contentAad(id: UUID): String = "hrq.disability_evidence:$id:content"

        /** 매직 바이트 → MIME(허용 3종 밖이면 null) */
        @JvmStatic
        fun sniff(b: ByteArray): String? = when {
            b.size >= 5 && b[0] == '%'.code.toByte() && b[1] == 'P'.code.toByte() && b[2] == 'D'.code.toByte() &&
                b[3] == 'F'.code.toByte() && b[4] == '-'.code.toByte() -> "application/pdf"
            b.size >= 8 && b[0] == 0x89.toByte() && b[1] == 'P'.code.toByte() && b[2] == 'N'.code.toByte() && b[3] == 'G'.code.toByte() &&
                b[4] == 0x0D.toByte() && b[5] == 0x0A.toByte() && b[6] == 0x1A.toByte() && b[7] == 0x0A.toByte() -> "image/png"
            b.size >= 3 && b[0] == 0xFF.toByte() && b[1] == 0xD8.toByte() && b[2] == 0xFF.toByte() -> "image/jpeg"
            else -> null
        }

        private fun sha256(b: ByteArray): String = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b))

        /** 경로 · 제어 문자를 지운 이름(없으면 evidence.확장자), 200자까지 */
        private fun safeName(name: String?, mime: String): String {
            val base = name.orEmpty().substringAfterLast('/').substringAfterLast('\\')
                .filter { !it.isISOControl() && it != '"' }.trim().take(200)
            if (base.isNotEmpty()) return base
            return "evidence." + when (mime) {
                "application/pdf" -> "pdf"
                "image/png" -> "png"
                else -> "jpg"
            }
        }
    }
}
