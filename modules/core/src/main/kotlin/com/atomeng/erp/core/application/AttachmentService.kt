package com.atomeng.erp.core.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.CoreErrors
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.common.evidence.Buckets
import com.atomeng.common.evidence.HashChain
import com.atomeng.common.evidence.MediaSniffer
import com.atomeng.common.evidence.ObjectStorage
import com.atomeng.common.identity.AtomAuthentication
import com.atomeng.common.identity.AtomPrincipal
import com.atomeng.common.identity.authz.ProjectScopeResolver
import com.atomeng.erp.core.adapter.out.persistence.AttachmentJdbcRepository
import com.atomeng.erp.core.adapter.out.persistence.AttachmentJdbcRepository.Upload
import com.atomeng.erp.core.api.AttachmentIngestApi
import com.atomeng.erp.core.api.AttachmentIngestApi.ChainCheck
import com.atomeng.erp.core.api.AttachmentIngestApi.IngestCommand
import com.atomeng.erp.core.api.AttachmentIngestApi.Ingested
import com.atomeng.erp.core.api.AttachmentIngestApi.ObjectCheck
import com.atomeng.erp.core.api.AttachmentOwnerResolver
import com.atomeng.erp.core.api.AttachmentReadApi
import com.atomeng.erp.core.api.AttachmentReadApi.AttachmentInfo
import com.atomeng.erp.core.api.AttachmentStoredEvent
import java.io.ByteArrayInputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.UncheckedIOException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.Optional
import java.util.TreeSet
import java.util.UUID
import java.util.function.Supplier
import java.util.regex.Pattern
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate

/**
 * 첨부 업로드·무결성 (설계 11.2 단계 1~6, 00-IMPL Step 8).
 * 1. presign: 기기가 계산한 SHA-256·촬영시각을 받아 temp-upload 서명 URL(15분) 발급
 * 2. 클라이언트 PUT
 * 3. :complete: 서버가 임시 객체를 스트리밍 해시 재계산 → 불일치면 temp 삭제 + 422 CORE-422-010 (TC-CORE-006)
 * 4. 일치: field-original(WORM)로 서버측 복사 → 체인 잠금 → chain_hash 계산 → attachment INSERT
 *    + outbox core.attachment.stored + 감사 로그 (한 트랜잭션) → temp 삭제
 */
@Service
class AttachmentService(
    private val repo: AttachmentJdbcRepository,
    private val storage: ObjectStorage,
    private val outbox: OutboxPublisher,
    private val audit: AuditLog,
    private val actor: CurrentActor,
    private val clock: Clock,
    txManager: PlatformTransactionManager,
    ownerResolvers: List<AttachmentOwnerResolver>,
    private val scopes: ProjectScopeResolver,
    @param:Value("\${atom.attachment.max-bytes:52428800}") private val maxBytes: Long,
) : AttachmentIngestApi, AttachmentReadApi {

    @JvmRecord
    data class PresignCommand(
        val fileName: String?,
        val mimeType: String?,
        val sizeBytes: Long,
        val sha256: String?,
        val capturedAt: Instant?,
        val ownerModule: String?,
        val ownerType: String?,
        val ownerId: UUID?,
        val chainScope: UUID?,
    )

    @JvmRecord
    data class PresignResult(val uploadId: UUID, val uploadUrl: String, val tempKey: String, val expiresAt: Instant)

    @JvmRecord
    data class Stored(
        val attachmentId: UUID,
        val bucket: String,
        val objectKey: String,
        val sha256: String,
        val prevHash: String?,
        val chainHash: String,
        val chainScope: UUID,
    )

    @JvmRecord
    data class ChainReport(val chainScope: UUID, val valid: Boolean, val length: Int, val brokenAt: UUID?, val reason: String?)

    private val tx: TransactionTemplate = TransactionTemplate(txManager)
    private val owners: MutableMap<String, AttachmentOwnerResolver> = hashMapOf()

    init {
        ownerResolvers.forEach { r -> owners[r.ownerModule()] = r }
    }

    fun presign(c: PresignCommand): PresignResult {
        val sha = c.sha256?.lowercase(Locale.ROOT) ?: ""
        if (!SHA256.matcher(sha).matches()) {
            throw DomainException(
                CoreErrors.VALIDATION_FAILED, "sha256 은 소문자 16진수 64자",
                java.util.List.of(java.util.Map.of("field", "sha256", "reason", "PATTERN")),
            )
        }
        // 보안 검토 CORE-01(b)(c): 크기 상한 · MIME 허용 목록(실제 형식은 :complete 때 매직 바이트로 다시 확인)
        // 묶음 L(2026-12-03): 용도별 허용 목록 — 용도는 소유자로 정한다(EQP · FLIGHT_PLAN = 비행 로그: CSV · DAT 더 받음)
        val purpose = MediaSniffer.purposeOf(c.ownerModule, c.ownerType)
        val cap = capOf(purpose)
        if (c.sizeBytes > cap) {
            throw DomainException(CoreErrors.PAYLOAD_TOO_LARGE, "첨부 상한 $cap 바이트 초과")
        }
        if (!MediaSniffer.allowedFor(purpose, c.mimeType, c.fileName)) {
            throw DomainException(CoreErrors.ATTACHMENT_MEDIA_TYPE, "허용되지 않는 형식: " + c.mimeType)
                .with("allowed", TreeSet(MediaSniffer.allowedSet(purpose)))
        }
        requireOwner(c.ownerModule, c.ownerType, c.ownerId, c.chainScope)
        val uploadId = UuidV7.next()
        val tempKey = uploadId.toString() + "/" + safeName(c.fileName)
        val presigned = storage.presignPut(Buckets.TEMP_UPLOAD, tempKey, PRESIGN_TTL)
        val captured = c.capturedAt?.truncatedTo(ChronoUnit.MICROS)
        val u = Upload(
            uploadId, Buckets.TEMP_UPLOAD, tempKey, c.fileName, MediaSniffer.normalize(c.mimeType),
            c.sizeBytes, sha,
            c.ownerModule, c.ownerType, c.ownerId, c.chainScope, captured, "PENDING", null,
            presigned.expiresAt,
        )
        tx.executeWithoutResult { repo.insertUpload(u, actor.actorIdOrSystem()) }
        return PresignResult(uploadId, presigned.url.toString(), tempKey, presigned.expiresAt)
    }

    fun complete(uploadId: UUID): Stored {
        val u: Upload = tx.execute { repo.lockUpload(uploadId) }!!.orElse(null)
            ?: throw DomainException(CoreErrors.NOT_FOUND, "업로드 세션 없음: $uploadId")
        // SEC-CORE-002: 다른 사용자가 만든 업로드 세션을 확정(체인 편입)할 수 없다 — 세션 id 를 알아도 남의 증거를 확정 · 소진 불가
        val by = actor.actorIdOrSystem()
        if (!repo.uploadCreatedBy(uploadId).map { by == it }.orElse(false)) {
            throw DomainException(CoreErrors.PERMISSION_DENIED, "업로드를 시작한 사용자만 확정할 수 있습니다")
        }
        if ("PENDING" != u.status) {
            throw DomainException(CoreErrors.UPLOAD_NOT_PENDING, "이미 처리된 업로드입니다(" + u.status + ")")
        }
        val now = clock.instant()
        if (u.expiresAt.isBefore(now)) {
            reject(u, "EXPIRED", "presign 만료")
            throw DomainException(CoreErrors.UPLOAD_EXPIRED, "업로드 URL 이 만료되었습니다")
        }
        if (!storage.exists(u.tempBucket, u.tempKey)) {
            throw DomainException(CoreErrors.UPLOAD_OBJECT_MISSING, "업로드된 파일이 없습니다")
        }
        val purpose = MediaSniffer.purposeOf(u.ownerModule, u.ownerType)
        if (MediaSniffer.FLIGHT_LOG_EXTRA.contains(u.mimeType)) {
            // 비행 로그 CSV · DAT: 매직 바이트가 없어 전체 내용을 본다(용도 상한 20 MiB 안) — 실행 파일 · 압축 · 숨은 HTML · 비텍스트 거부.
            // CSV 는 수식으로 읽힐 칸이 없어야 한다(서버 경유 PUT log-file 이 무력화해 저장, 직접 올린 원본은 거부)
            val all = storage.get(u.tempBucket, u.tempKey).use { it.readNBytes((capOf(purpose) + 1).toInt()) }
            val v = MediaSniffer.inspect(purpose, u.mimeType, u.fileName, all)
            val reason = v.reason ?: if (v.formulaCells > 0) "CSV_FORMULA" else null
            if (reason != null) {
                reject(u, "REJECTED", "비행 로그 내용 거부 $reason")
                throw DomainException(CoreErrors.ATTACHMENT_MEDIA_TYPE, "파일 내용을 받을 수 없습니다($reason)")
                    .with("reason", reason)
            }
        } else if (!MediaSniffer.matches(u.mimeType, MediaSniffer.head(storage.get(u.tempBucket, u.tempKey)))) {
            reject(u, "REJECTED", "MIME 불일치")
            throw DomainException(CoreErrors.ATTACHMENT_MEDIA_TYPE, "파일 내용이 신고한 형식(" + u.mimeType + ")이 아닙니다")
        }
        val counted = CountingInputStream(storage.get(u.tempBucket, u.tempKey))
        val actual: String = try {
            counted.use { HashChain.sha256(it) }
        } catch (e: IOException) {
            throw UncheckedIOException(e)
        }
        if (counted.count > capOf(purpose)) {
            reject(u, "REJECTED", "크기 상한 초과")
            throw DomainException(CoreErrors.PAYLOAD_TOO_LARGE, "첨부 상한 ${capOf(purpose)} 바이트 초과")
        }
        // 실제 크기를 기록한다(클라이언트 신고값은 대략값일 수 있음 — 계약 유지)
        val sized = Upload(
            u.id, u.tempBucket, u.tempKey, u.fileName, u.mimeType, counted.count,
            u.claimedSha256, u.ownerModule, u.ownerType, u.ownerId, u.chainScope, u.capturedAt,
            u.status, u.attachmentId, u.expiresAt,
        )
        if (actual != u.claimedSha256) {
            reject(u, "REJECTED", "sha256 불일치")
            log.warn("attachment hash mismatch upload={} (claimed≠actual) — temp 객체 삭제", uploadId)
            throw DomainException(CoreErrors.ATTACHMENT_HASH_MISMATCH, "서버 재계산 SHA-256 이 기기 해시와 다릅니다(위조·전송 손상 의심)")
        }

        val attachmentId = UuidV7.next()
        val objectKey = objectKey(u, attachmentId, now)
        storage.copy(u.tempBucket, u.tempKey, Buckets.FIELD_ORIGINAL, objectKey) // WORM 보관
        val stored: Stored = tx.execute {
            val locked = repo.lockUpload(uploadId).orElseThrow()
            if ("PENDING" != locked.status) { // 동시 :complete 경합
                throw DomainException(CoreErrors.UPLOAD_NOT_PENDING, "이미 처리된 업로드입니다")
            }
            val chainScope = u.chainScope!! // Java 원본도 lockChain 에서 chainScope.toString() — null 이면 NPE
            repo.lockChain(chainScope)
            val prev = repo.tailHash(chainScope).orElse(null)
            val chainHash = HashChain.link(prev, actual, u.capturedAt, u.ownerId)
            repo.insertAttachment(attachmentId, Buckets.FIELD_ORIGINAL, objectKey, sized, actual, prev, chainHash, by)
            repo.markUpload(uploadId, "COMPLETED", null, attachmentId, clock.instant())
            outbox.publish(
                AttachmentStoredEvent(attachmentId, Buckets.FIELD_ORIGINAL, objectKey, u.mimeType, chainScope, actual),
            )
            val after: MutableMap<String, Any?> = hashMapOf()
            after["objectKey"] = objectKey
            after["sha256"] = actual
            after["chainHash"] = chainHash
            audit.append("CORE", AuditLog.Action.CREATE, "Attachment", attachmentId, null, after)
            Stored(attachmentId, Buckets.FIELD_ORIGINAL, objectKey, actual, prev, chainHash, chainScope)
        }!!
        storage.delete(u.tempBucket, u.tempKey)
        return stored
    }

    /**
     * core::api [AttachmentIngestApi] — 서버가 조립한 원본(FLD 이어 올리기)을 presign 과 같은 업로드 세션으로 temp 에 쓰고
     * :complete 로 확정한다(해시 재계산 · WORM · 체인 · outbox 는 동일 경로).
     */
    override fun ingest(cmd: IngestCommand, content: Supplier<InputStream>): Ingested {
        val p = presign(
            PresignCommand(
                cmd.fileName, cmd.mimeType, cmd.sizeBytes, cmd.sha256,
                cmd.capturedAt, cmd.ownerModule, cmd.ownerType, cmd.ownerId, cmd.chainScope,
            ),
        )
        try {
            content.get().use { input -> storage.put(Buckets.TEMP_UPLOAD, p.tempKey, input, cmd.mimeType) }
        } catch (e: IOException) {
            throw UncheckedIOException(e)
        }
        val s = complete(p.uploadId)
        return Ingested(s.attachmentId, s.bucket, s.objectKey, s.sha256, s.prevHash, s.chainHash, s.chainScope)
    }

    override fun verifyObject(attachmentId: UUID): Optional<ObjectCheck> =
        repo.stored(attachmentId).map { a ->
            val actual: String? = try {
                storage.get(a[0], a[1]).use { input -> HashChain.sha256(input) }
            } catch (e: IOException) {
                null // 원본 유실도 불일치
            } catch (e: RuntimeException) {
                null
            }
            ObjectCheck(attachmentId, a[2], actual, a[2] == actual)
        }

    override fun checkChain(chainScope: UUID): ChainCheck {
        val r = verifyChain(chainScope)
        return ChainCheck(r.chainScope, r.valid, r.length, r.brokenAt, r.reason)
    }

    /** 체인 검증: GENESIS 1개에서 시작해 끊김·분기·변조 없이 모든 고리를 지나야 valid */
    fun verifyChain(chainScope: UUID): ChainReport {
        val links = repo.chain(chainScope)
        if (links.isEmpty()) {
            return ChainReport(chainScope, true, 0, null, null)
        }
        val byPrev: MutableMap<String, AttachmentJdbcRepository.Link> = hashMapOf()
        for (l in links) {
            val k = l.prevHash ?: "GENESIS"
            if (byPrev.put(k, l) != null) {
                return ChainReport(chainScope, false, links.size, l.id, "분기(fork)")
            }
        }
        val prev = "GENESIS"
        var walked = 0
        var cur = byPrev[prev]
        while (cur != null) {
            val expected = HashChain.link(cur.prevHash, cur.sha256, cur.capturedAt, cur.ownerId)
            if (expected != cur.chainHash) {
                return ChainReport(chainScope, false, links.size, cur.id, "chain_hash 불일치")
            }
            walked++
            cur = byPrev[cur.chainHash]
        }
        if (walked != links.size) {
            return ChainReport(chainScope, false, links.size, null, "끊긴 고리 " + (links.size - walked) + "개")
        }
        return ChainReport(chainScope, true, walked, null, null)
    }

    /**
     * 보안 검토 CORE-01(a): 소유자 · 체인 범위를 소유 모듈의 해석기로 프로젝트까지 풀고, 웹 호출자는 그 프로젝트 투입 인원
     * (또는 해석기가 허용한 직원 — 예 DEM 활성 감리자)만 올릴 수 있다. 해석기가 없는 모듈 · 풀 수 없는 소유자는 거부.
     */
    private fun requireOwner(ownerModule: String?, ownerType: String?, ownerId: UUID?, chainScope: UUID?) {
        val r: AttachmentOwnerResolver? = owners[ownerModule]
        val project: UUID? = r?.projectOf(ownerType, ownerId, chainScope)?.orElse(null)
        if (r == null || project == null) {
            throw DomainException(
                CoreErrors.ATTACHMENT_OWNER_INVALID,
                "첨부 소유자 · 체인 범위를 확인할 수 없습니다($ownerModule/$ownerType)",
            )
        }
        val p: AtomPrincipal = AtomAuthentication.currentPrincipal().orElse(null)
            ?: return // 시스템 실행(웹 경계 밖)
        val emp = p.employeeId
        val ok = emp != null && (
            scopes.isMember(emp, project, LocalDate.now(clock.withZone(SEOUL))) ||
                r.mayAttach(emp, ownerType, ownerId, chainScope)
            )
        if (!ok) {
            throw DomainException(CoreErrors.ATTACHMENT_OWNER_INVALID, "이 프로젝트에 첨부를 올릴 수 없습니다")
        }
    }

    override fun find(attachmentId: UUID): Optional<AttachmentInfo> =
        repo.find(attachmentId).map { a ->
            val r = owners[a.ownerModule]
            val project: UUID? = r?.projectOf(a.ownerType, a.ownerId, a.chainScope)?.orElse(null)
            AttachmentInfo(
                a.id, project, a.ownerModule, a.ownerType, a.ownerId, a.chainScope,
                a.sha256, a.mimeType, a.sizeBytes, a.createdBy,
            )
        }

    override fun readOriginal(attachmentId: UUID, maxBytes: Long): ByteArray {
        val loc = repo.stored(attachmentId)
            .orElseThrow { DomainException(CoreErrors.NOT_FOUND, "첨부 없음: $attachmentId") }
        val bytes: ByteArray = try {
            storage.get(loc[0], loc[1]).use { input ->
                input.readNBytes(minOf((Int.MAX_VALUE - 8).toLong(), maxBytes + 1).toInt())
            }
        } catch (e: IOException) {
            throw UncheckedIOException(e)
        }
        if (bytes.size > maxBytes) {
            throw DomainException(CoreErrors.PAYLOAD_TOO_LARGE, "첨부가 상한 $maxBytes 바이트를 넘습니다")
        }
        if (loc[2] != HashChain.sha256(ByteArrayInputStream(bytes))) {
            throw DomainException(CoreErrors.ATTACHMENT_HASH_MISMATCH, "저장된 원본 해시가 기록과 다릅니다")
        }
        return bytes
    }

    /** 읽은 바이트 수를 세는 스트림 */
    private class CountingInputStream(input: InputStream) : FilterInputStream(input) {
        var count: Long = 0
            private set

        override fun read(): Int {
            val b = super.read()
            if (b >= 0) {
                count++
            }
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val n = super.read(b, off, len)
            if (n > 0) {
                count += n
            }
            return n
        }
    }

    /** 용도별 크기 상한 — 비행 로그는 20 MiB 와 전체 상한 중 작은 값 */
    private fun capOf(purpose: String): Long =
        if (purpose == MediaSniffer.PURPOSE_EQP_FLIGHT_LOG) minOf(maxBytes, MediaSniffer.FLIGHT_LOG_MAX_BYTES) else maxBytes

    private fun reject(u: Upload, status: String, reason: String) {
        storage.delete(u.tempBucket, u.tempKey)
        tx.executeWithoutResult { repo.markUpload(u.id, status, reason, null, clock.instant()) }
    }

    companion object {
        private val log = LoggerFactory.getLogger(AttachmentService::class.java)
        private val PRESIGN_TTL: Duration = Duration.ofMinutes(15)
        private val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")
        private val SHA256: Pattern = Pattern.compile("^[0-9a-f]{64}$")
        private val EXT: Pattern = Pattern.compile("^[a-z0-9]{1,8}$")
        private val UNSAFE_NAME = Regex("[^A-Za-z0-9._-]")

        /**
         * 첨부 1건 상한 기본값 50MB — 보안 검토 FLD-02b 확정값(2026-10-26). `atom.attachment.max-bytes` 로만 바꾼다
         * (application.yml 에 같은 값 명시, FLD 사진 상한 atom.fld.upload.max-file-bytes 와 같은 수치).
         */
        const val DEFAULT_MAX_BYTES: Long = 52_428_800L

        private fun objectKey(u: Upload, attachmentId: UUID, now: Instant): String {
            val name = u.fileName ?: ""
            val dot = name.lastIndexOf('.')
            var ext = if (dot < 0) "bin" else name.substring(dot + 1).lowercase(Locale.ROOT)
            if (!EXT.matcher(ext).matches()) {
                ext = "bin"
            }
            val year = now.atZone(ZoneOffset.UTC).year
            return "%d/%s/%s/%s.%s".format(year, u.ownerModule!!.lowercase(Locale.ROOT), u.chainScope, attachmentId, ext)
        }

        private fun safeName(fileName: String?): String {
            val n = fileName?.replace(UNSAFE_NAME, "_") ?: "file"
            return if (n.isBlank() || n.contains("..")) "file" else n
        }
    }
}
