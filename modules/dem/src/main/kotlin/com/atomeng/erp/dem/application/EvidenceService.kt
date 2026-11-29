package com.atomeng.erp.dem.application

import com.atomeng.erp.dem.domain.trimJava
import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.common.evidence.HashChain
import com.atomeng.common.evidence.ObjectStorage
import com.atomeng.erp.dem.adapter.out.persistence.DemJdbc
import com.atomeng.erp.dem.api.DemEvents
import java.io.IOException
import java.io.UncheckedIOException
import java.math.BigDecimal
import java.sql.Timestamp
import java.time.Clock
import java.time.Instant
import java.util.Locale
import java.util.UUID
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 증거 사진 (FR-DEM-008, 10-IMPL Step 6, TC-DEM-009) — 사진 원본은 core 첨부 파이프라인(presign → PUT → :complete,
 * 서버 해시 재계산 · WORM · 해시 체인)으로 올리고, DEM 은 첨부를 증거 사진으로 등록한다.
 * - 등록: 기기 해시 = core.attachment.sha256 = 저장소 원본 재계산 해시여야 함 → 아니면 409 + 보안 감사(별도 트랜잭션)
 * - 같은 첨부 · 같은 해시 재등록 = 기존 photoId(멱등, UNIQUE sha256)
 * - 검증 API: 원본 재해시 → MATCH / MISMATCH(불일치는 증거 패키지 제외 표시 + 보안 감사)
 * - `dem.evidence-photo.registered` → AIP 위험요소 후보 탐지(FR-DEM-020)
 */
@Service
class EvidenceService(
    private val dem: DemJdbc,
    private val storage: ObjectStorage,
    private val security: DemSecurityAudit,
    private val outbox: OutboxPublisher,
    private val actor: CurrentActor,
    private val clock: Clock,
    private val access: DemAccess,
) {

    @JvmRecord
    data class Register(val attachmentId: UUID?, val sha256: String?, val workPackageId: UUID?,
                        val capturedAt: Instant?, val lat: BigDecimal?, val lng: BigDecimal?, val deviceId: String?)

    @JvmRecord
    data class Registered(val created: Boolean, val body: MutableMap<String, Any?>?)

    @Transactional
    fun register(r: Register): Registered {
        val claimed = r.sha256!!.lowercase(Locale.ROOT)
        val existing = dem.jdbc().queryForList("SELECT id, work_package_id FROM dem.evidence_photo " +
            "WHERE attachment_id = ? OR sha256 = ? ORDER BY received_at LIMIT 1", r.attachmentId, claimed)
        dem.one("업무 패키지", "SELECT id FROM dem.work_package WHERE id = ? AND deleted_at IS NULL", r.workPackageId)
        access.requirePackage("dem:evidence:register", r.workPackageId, true)   // DEM-02: 투입 인원 · 패키지 감리자
        val att = dem.one("첨부", """
                SELECT bucket, object_key, sha256, owner_module, chain_scope, created_by FROM core.attachment
                 WHERE id = ? AND deleted_at IS NULL""".trimIndent(), r.attachmentId)
        // 보안 검토 2026-10-19: 다른 모듈(FLD · RPT …)의 첨부나 남이 올린 첨부를 id 만 알고 증거 사진으로 끌어오지 못하게 한다.
        // DEM 첨부 파이프라인으로 호출자 본인이 올린 첨부만 등록(시스템 실행은 웹 경계 밖이라 작성자 검사 생략).
        if ("DEM" != att["owner_module"]) {
            throw DomainException(DemErrors.INVALID, "DEM 증거 사진 첨부(ownerModule=DEM)만 등록할 수 있습니다")
        }
        if (actor.current().isPresent && actor.actorIdOrSystem() != att["created_by"]) {
            throw DomainException(DemErrors.INVALID, "본인이 올린 첨부만 증거 사진으로 등록할 수 있습니다")
        }
        val recorded = (att["sha256"] as String).trimJava()
        val server = rehash(att["bucket"] as String?, att["object_key"] as String?)
        if (claimed != recorded || recorded != server) {
            val detail = LinkedHashMap<String, Any?>()
            detail["attachmentId"] = r.attachmentId!!.toString()
            detail["client"] = claimed
            detail["attachment"] = recorded
            detail["server"] = server
            detail["deviceId"] = r.deviceId
            security.hashMismatch("evidence-photo", r.attachmentId, detail)
            throw DomainException(DemErrors.EVIDENCE_HASH_MISMATCH, "사진 해시 불일치(위변조 의심)")
                .with("reason", "EVIDENCE_HASH_MISMATCH").with("serverSha256", server)
        }
        if (!existing.isEmpty()) {
            // 같은 사진(첨부 · 해시)이 다른 업무 패키지에 이미 있으면 그 패키지의 사진 정보를 돌려주지 않는다(sha256 UNIQUE)
            if (r.workPackageId!! != existing[0]["work_package_id"]) {
                throw DomainException(DemErrors.EVIDENCE_DUPLICATE_OTHER_PACKAGE,
                    "같은 사진이 다른 업무 패키지에 이미 등록되어 있습니다")
            }
            return Registered(false, view(existing[0]["id"] as UUID?))
        }
        // 보안 검토 CORE-01(a): 첨부의 체인 범위(= 업로드 때 소유자 확인을 거친 업무 패키지)가 등록 대상 패키지여야 한다
        if (r.workPackageId!! != att["chain_scope"]) {
            throw DomainException(DemErrors.INVALID, "다른 업무 패키지 체인으로 올린 첨부입니다")
        }
        val id = UuidV7.next()
        dem.jdbc().update("""
                INSERT INTO dem.evidence_photo(id, attachment_id, work_package_id, sha256, captured_at, received_at, lat,
                                               lng, device_id, last_verify, last_verified_at, created_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'MATCH', ?, ?)""".trimIndent(), id, r.attachmentId, r.workPackageId,
            server, DemJdbc.ts(r.capturedAt), Timestamp.from(clock.instant()), r.lat, r.lng, r.deviceId,
            Timestamp.from(clock.instant()), actor.actorIdOrSystem())
        outbox.publish(DemEvents.EvidencePhotoRegistered(id, r.attachmentId, server, r.workPackageId, null))
        return Registered(true, view(id))
    }

    private fun rehash(bucket: String?, key: String?): String {
        try {
            return storage.get(bucket!!, key!!).use { input -> HashChain.sha256(input) }
        } catch (e: IOException) {
            throw UncheckedIOException(e)
        }
    }

    /** 원본 재해시 → MATCH / MISMATCH (TC-DEM-009) */
    @Transactional
    fun verify(photoId: UUID): MutableMap<String, Any?> {
        val p = dem.one("증거 사진", """
                SELECT p.id, p.work_package_id, p.sha256, a.bucket, a.object_key FROM dem.evidence_photo p
                  JOIN core.attachment a ON a.id = p.attachment_id WHERE p.id = ?""".trimIndent(), photoId)
        access.requirePackage("dem:evidence:verify", p["work_package_id"] as UUID?, false)   // DEM-02
        val expected = p["sha256"] as String?
        val actual: String? = try {
            rehash(p["bucket"] as String?, p["object_key"] as String?)
        } catch (e: RuntimeException) {
            null   // 원본 유실도 불일치
        }
        val result = if (expected!! == actual) "MATCH" else "MISMATCH"
        val now = clock.instant()
        dem.jdbc().update("UPDATE dem.evidence_photo SET last_verify = ?, last_verified_at = ? WHERE id = ?", result,
            Timestamp.from(now), photoId)
        if ("MISMATCH" == result) {
            val detail = LinkedHashMap<String, Any?>()
            detail["photoId"] = photoId.toString()
            detail["expected"] = expected
            detail["actual"] = actual
            security.hashMismatch("evidence-photo", photoId, detail)
        }
        val m = LinkedHashMap<String, Any?>()
        m["photoId"] = photoId
        m["result"] = result
        m["expectedSha256"] = expected
        m["actualSha256"] = actual
        m["verifiedAt"] = now
        m["includedInEvidencePackage"] = "MATCH" == result
        return m
    }

    fun view(photoId: UUID?): MutableMap<String, Any?> {
        val p = dem.one("증거 사진", """
                SELECT id, attachment_id, work_package_id, sha256, captured_at, received_at, lat, lng, device_id,
                       last_verify FROM dem.evidence_photo WHERE id = ?""".trimIndent(), photoId)
        val m = LinkedHashMap<String, Any?>()
        m["id"] = p["id"]
        m["attachmentId"] = p["attachment_id"]
        m["workPackageId"] = p["work_package_id"]
        m["sha256"] = p["sha256"]
        m["capturedAt"] = DemJdbc.inst(p["captured_at"])
        m["receivedAt"] = DemJdbc.inst(p["received_at"])
        m["lat"] = p["lat"]
        m["lng"] = p["lng"]
        m["deviceId"] = p["device_id"]
        m["lastVerify"] = p["last_verify"]
        return m
    }

    /** 분쟁 대응 증거 목록(manifest 행) — 최근 검증 MISMATCH 는 제외 표시 */
    @Transactional(readOnly = true)
    fun manifest(workPackageId: UUID?): List<MutableMap<String, Any?>> {
        access.requirePackage("dem:evidence:verify", workPackageId, false)   // DEM-02
        return dem.jdbc().queryForList(
            "SELECT id FROM dem.evidence_photo WHERE work_package_id = ? ORDER BY received_at, id",
            UUID::class.java, workPackageId).stream().map { id -> view(id) }.toList()
    }
}
