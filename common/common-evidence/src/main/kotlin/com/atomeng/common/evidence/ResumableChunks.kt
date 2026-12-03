package com.atomeng.common.evidence

import com.atomeng.common.core.text.isBlankJava
import com.atomeng.common.core.text.splitJava
import com.atomeng.common.core.text.trimJava
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.io.SequenceInputStream
import java.security.MessageDigest
import java.time.Instant
import java.util.Base64
import java.util.Collections
import java.util.HexFormat
import java.util.Locale
import java.util.UUID

/**
 * 이어 올리기(tus 1.0 core 의미) 공용 머리 · 규칙 (묶음 L, 2026-12-03 — FLD 사진 전용 tus 를 일반화).
 * 서버는 tusd 를 쓰지 않고 업무 모듈 엔드포인트가 이 규칙을 쓴다: 생성(POST) → HEAD(Upload-Offset) → PATCH(Upload-Offset ·
 * 선택 Upload-Checksum "sha256 {base64}") → 마지막 청크에서 조립 · 검증. 모듈은 세션 · 청크 표(자기 스키마)와 오류 코드만 둔다.
 */
object TusProtocol {
    const val VERSION = "1.0.0"
    const val CONTENT_TYPE = "application/offset+octet-stream"
    const val RESUMABLE = "Tus-Resumable"
    const val OFFSET = "Upload-Offset"
    const val LENGTH = "Upload-Length"
    const val CHECKSUM = "Upload-Checksum"

    /** 서버 청크 상한(바이트) — 클라이언트가 청크 크기를 맞춘다. FLD 는 예전 머리 Fld-Max-Chunk-Bytes 도 함께 보낸다 */
    const val MAX_CHUNK = "Upload-Max-Chunk-Bytes"

    /** 응답 머리(순서 고정): Tus-Resumable · Upload-Offset · Upload-Length */
    @JvmStatic
    fun headers(offset: Long, length: Long): Map<String, String> =
        linkedMapOf(RESUMABLE to VERSION, OFFSET to offset.toString(), LENGTH to length.toString())

    /**
     * Upload-Checksum 확인 — 없거나 빈 값이면 true. 형식 "sha256 {base64}" 이 아니거나 base64 가 깨졌거나 값이 다르면 false.
     */
    @JvmStatic
    fun checksumMatches(header: String?, chunkSha256Hex: String): Boolean {
        if (header == null || header.isBlankJava()) {
            return true
        }
        val parts = header.trimJava().splitJava("\\s+")
        if (parts.size != 2 || !"sha256".equals(parts[0], ignoreCase = true)) {
            return false
        }
        return try {
            HexFormat.of().formatHex(Base64.getDecoder().decode(parts[1])) == chunkSha256Hex.lowercase(Locale.ROOT)
        } catch (e: IllegalArgumentException) {
            false
        }
    }
}

/**
 * 이어 올리기 청크 처리(모듈 공용) — 검사 순서 · 임시 저장 키 · 조립을 한곳에 둔다. 세션 행 잠금 · 기록은 모듈 트랜잭션이 한다.
 * 위반은 [Rejected](violation, 서버 offset)로 던지고, 모듈이 자기 오류 코드로 바꾼다(FLD-409-002 · AIP-409-004 …).
 *
 * @param prefix temp-upload 버킷 안 키 접두사(FLD = "fld", AIP 드론 영상 = "aip-video-upload") — 키 = `{prefix}/{uploadId}/{offset 15자리}`
 */
class ResumableChunks(private val storage: ObjectStorage, private val prefix: String) {

    enum class Violation { EMPTY_CHUNK, CHUNK_TOO_LARGE, CHECKSUM_MISMATCH, NOT_OPEN, EXPIRED, OFFSET_MISMATCH, EXCEEDS_LENGTH }

    /** 청크 거부 — currentOffset = 서버가 지금까지 받은 바이트(클라이언트가 여기서부터 다시 보낸다) */
    class Rejected(val violation: Violation, val currentOffset: Long) : RuntimeException(violation.name)

    /** 잠근 세션의 지금 상태(status OPEN 만 청크를 받는다) */
    @JvmRecord
    data class Session(val status: String?, val received: Long, val total: Long, val expiresAt: Instant?)

    /**
     * 본문만 보는 검사(트랜잭션 전): 빈 청크 → 상한 → 체크섬.
     * @return 청크 SHA-256(16진수 소문자)
     */
    fun precheck(chunk: ByteArray?, maxChunkBytes: Int, checksum: String?, currentOffset: Long): String {
        if (chunk == null || chunk.isEmpty()) {
            throw Rejected(Violation.EMPTY_CHUNK, currentOffset)
        }
        if (chunk.size > maxChunkBytes) {
            throw Rejected(Violation.CHUNK_TOO_LARGE, currentOffset)
        }
        val sha = sha256Hex(chunk)
        if (!TusProtocol.checksumMatches(checksum, sha)) {
            throw Rejected(Violation.CHECKSUM_MISMATCH, currentOffset)
        }
        return sha
    }

    /** 세션을 잠근 뒤 검사: OPEN → 만료 전 → offset = 서버 수신 바이트 → 선언 길이 안 */
    fun accept(s: Session, offset: Long, chunkSize: Int, now: Instant) {
        if (OPEN != s.status) {
            throw Rejected(Violation.NOT_OPEN, s.received)
        }
        if (s.expiresAt == null || !s.expiresAt.isAfter(now)) {
            throw Rejected(Violation.EXPIRED, s.received)
        }
        if (offset != s.received) {
            throw Rejected(Violation.OFFSET_MISMATCH, s.received)
        }
        if (s.received + chunkSize > s.total) {
            throw Rejected(Violation.EXCEEDS_LENGTH, s.received)
        }
    }

    fun key(uploadId: UUID, offset: Long): String = "%s/%s/%015d".format(prefix, uploadId, offset)

    /** 청크를 temp-upload 버킷에 쓴다 → 키 */
    fun store(uploadId: UUID, offset: Long, chunk: ByteArray): String {
        val k = key(uploadId, offset)
        storage.put(Buckets.TEMP_UPLOAD, k, ByteArrayInputStream(chunk), "application/octet-stream")
        return k
    }

    /** offset 순 키를 이어 한 스트림으로(조립 · 해시 · 복사에 여러 번 열 수 있다) */
    fun open(keys: List<String>): InputStream {
        val parts: List<InputStream> = keys.map { k -> storage.get(Buckets.TEMP_UPLOAD, k) }
        return SequenceInputStream(Collections.enumeration(parts))
    }

    fun discard(keys: List<String>) {
        keys.forEach { k -> storage.delete(Buckets.TEMP_UPLOAD, k) }
    }

    companion object {
        const val OPEN = "OPEN"

        @JvmStatic
        fun sha256Hex(b: ByteArray): String = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b))
    }
}
