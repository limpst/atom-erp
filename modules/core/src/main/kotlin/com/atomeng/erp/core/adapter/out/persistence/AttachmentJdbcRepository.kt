package com.atomeng.erp.core.adapter.out.persistence

import java.sql.Timestamp
import java.time.Instant
import java.util.Optional
import java.util.UUID
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Repository

/**
 * core.attachment / core.attachment_upload JDBC 저장소. attachment 는 append-only(트리거)라 공통 6컬럼
 * BaseEntity 대신 JDBC 로 다룬다.
 */
@Repository
class AttachmentJdbcRepository(private val jdbc: JdbcTemplate) {

    @JvmRecord
    data class Upload(
        val id: UUID,
        val tempBucket: String,
        val tempKey: String,
        val fileName: String?,
        val mimeType: String?,
        val sizeBytes: Long,
        val claimedSha256: String,
        val ownerModule: String?,
        val ownerType: String?,
        val ownerId: UUID?,
        val chainScope: UUID?,
        val capturedAt: Instant?,
        val status: String,
        val attachmentId: UUID?,
        val expiresAt: Instant,
    )

    @JvmRecord
    data class Link(
        val id: UUID,
        val sha256: String,
        val prevHash: String?,
        val chainHash: String,
        val capturedAt: Instant?,
        val ownerId: UUID,
    )

    fun insertUpload(u: Upload, createdBy: UUID) {
        jdbc.update(
            """
            INSERT INTO core.attachment_upload(id, temp_bucket, temp_key, file_name, mime_type, size_bytes,
                claimed_sha256, owner_module, owner_type, owner_id, chain_scope, captured_at, expires_at, created_by)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent(),
            u.id, u.tempBucket, u.tempKey, u.fileName, u.mimeType, u.sizeBytes, u.claimedSha256,
            u.ownerModule, u.ownerType, u.ownerId, u.chainScope, ts(u.capturedAt), ts(u.expiresAt),
            createdBy,
        )
    }

    /** 업로드 세션을 만든 사용자 (SEC-CORE-002 :complete 소유자 검사) */
    fun uploadCreatedBy(id: UUID): Optional<UUID> =
        jdbc.query(
            "SELECT created_by FROM core.attachment_upload WHERE id = ?",
            RowMapper { rs, _ -> rs.getObject("created_by", UUID::class.java) }, id,
        ).stream().findFirst()

    /** 행 잠금으로 같은 업로드의 동시 :complete 직렬화 */
    fun lockUpload(id: UUID): Optional<Upload> =
        jdbc.query(
            "SELECT * FROM core.attachment_upload WHERE id = ? FOR UPDATE",
            RowMapper { rs, _ ->
                Upload(
                    rs.getObject("id", UUID::class.java), rs.getString("temp_bucket"), rs.getString("temp_key"),
                    rs.getString("file_name"), rs.getString("mime_type"), rs.getLong("size_bytes"),
                    rs.getString("claimed_sha256"), rs.getString("owner_module"), rs.getString("owner_type"),
                    rs.getObject("owner_id", UUID::class.java), rs.getObject("chain_scope", UUID::class.java),
                    inst(rs.getTimestamp("captured_at")), rs.getString("status"),
                    rs.getObject("attachment_id", UUID::class.java), inst(rs.getTimestamp("expires_at"))!!,
                )
            },
            id,
        ).stream().findFirst()

    fun markUpload(id: UUID, status: String, reason: String?, attachmentId: UUID?, at: Instant?) {
        jdbc.update(
            """
            UPDATE core.attachment_upload SET status = ?, reject_reason = ?, attachment_id = ?, completed_at = ?
             WHERE id = ?
            """.trimIndent(),
            status, reason, attachmentId, ts(at), id,
        )
    }

    /** 체인 단위 직렬화 (트랜잭션 종료 시 해제) */
    fun lockChain(chainScope: UUID) {
        jdbc.queryForObject(
            "SELECT pg_advisory_xact_lock(hashtextextended(?::text, 7))", Any::class.java,
            chainScope.toString(),
        )
    }

    /** 체인의 마지막 고리(다른 행의 prev_hash 로 참조되지 않는 행)의 chain_hash */
    fun tailHash(chainScope: UUID): Optional<String> =
        jdbc.queryForList(
            """
            SELECT a.chain_hash FROM core.attachment a
             WHERE a.chain_scope = ?
               AND NOT EXISTS (SELECT 1 FROM core.attachment b
                                WHERE b.chain_scope = a.chain_scope AND b.prev_hash = a.chain_hash)
            """.trimIndent(),
            String::class.java, chainScope,
        ).stream().findFirst()

    fun insertAttachment(
        id: UUID,
        bucket: String,
        objectKey: String,
        u: Upload,
        sha256: String,
        prevHash: String?,
        chainHash: String,
        createdBy: UUID,
    ) {
        jdbc.update(
            """
            INSERT INTO core.attachment(id, bucket, object_key, file_name, mime_type, size_bytes, sha256, prev_hash,
                chain_hash, owner_module, owner_type, owner_id, chain_scope, captured_at, created_by)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent(),
            id, bucket, objectKey, u.fileName, u.mimeType, u.sizeBytes, sha256, prevHash, chainHash,
            u.ownerModule, u.ownerType, u.ownerId, u.chainScope, ts(u.capturedAt), createdBy,
        )
    }

    fun chain(chainScope: UUID): List<Link> =
        jdbc.query(
            """
            SELECT id, sha256, prev_hash, chain_hash, captured_at, owner_id FROM core.attachment
             WHERE chain_scope = ? ORDER BY created_at, id
            """.trimIndent(),
            RowMapper { rs, _ ->
                Link(
                    rs.getObject("id", UUID::class.java), rs.getString("sha256"), rs.getString("prev_hash"),
                    rs.getString("chain_hash"), inst(rs.getTimestamp("captured_at")),
                    rs.getObject("owner_id", UUID::class.java),
                )
            },
            chainScope,
        )

    @JvmRecord
    data class Row(
        val id: UUID,
        val ownerModule: String,
        val ownerType: String,
        val ownerId: UUID,
        val chainScope: UUID,
        val sha256: String,
        val mimeType: String,
        val sizeBytes: Long,
        val createdBy: UUID,
    )

    /** 삭제되지 않은 첨부 메타데이터 */
    fun find(id: UUID): Optional<Row> =
        jdbc.query(
            """
            SELECT id, owner_module, owner_type, owner_id, chain_scope, sha256, mime_type, size_bytes, created_by
              FROM core.attachment WHERE id = ? AND deleted_at IS NULL
            """.trimIndent(),
            RowMapper { rs, _ ->
                Row(
                    rs.getObject("id", UUID::class.java), rs.getString("owner_module"), rs.getString("owner_type"),
                    rs.getObject("owner_id", UUID::class.java), rs.getObject("chain_scope", UUID::class.java),
                    rs.getString("sha256").trim(), rs.getString("mime_type"), rs.getLong("size_bytes"),
                    rs.getObject("created_by", UUID::class.java),
                )
            },
            id,
        ).stream().findFirst()

    /** 저장된 원본 위치 · 기록 해시 (삭제 제외) — [bucket, objectKey, sha256] */
    fun stored(attachmentId: UUID): Optional<Array<String>> =
        jdbc.query(
            "SELECT bucket, object_key, sha256 FROM core.attachment WHERE id = ? AND deleted_at IS NULL",
            RowMapper { rs, _ -> arrayOf(rs.getString(1), rs.getString(2), rs.getString(3).trim()) },
            attachmentId,
        ).stream().findFirst()

    private companion object {
        fun ts(i: Instant?): Timestamp? = if (i == null) null else Timestamp.from(i)

        fun inst(t: Timestamp?): Instant? = t?.toInstant()
    }
}
