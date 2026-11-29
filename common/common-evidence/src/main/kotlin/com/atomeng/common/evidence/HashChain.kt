package com.atomeng.common.evidence

import com.atomeng.common.core.util.Hashing
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.UncheckedIOException
import java.security.DigestInputStream
import java.security.MessageDigest
import java.security.NoSuchAlgorithmException
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.HexFormat
import java.util.UUID

/**
 * 증거 해시 (설계 11.2-4·6).
 * chain_hash = SHA-256( prev_hash | sha256 | captured_at(UTC, µs) | owner_id ), 첫 고리는 prev = "GENESIS".
 */
object HashChain {

    private val TS: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSSSS'Z'").withZone(ZoneOffset.UTC)

    /** 스트리밍 SHA-256 (대용량 원본도 메모리에 올리지 않음) */
    @JvmStatic
    fun sha256(input: InputStream): String {
        try {
            val md = MessageDigest.getInstance("SHA-256")
            DigestInputStream(input, md).use { din -> din.transferTo(OutputStream.nullOutputStream()) }
            return HexFormat.of().formatHex(md.digest())
        } catch (e: NoSuchAlgorithmException) {
            throw IllegalStateException(e)
        } catch (e: IOException) {
            throw UncheckedIOException(e)
        }
    }

    @JvmStatic
    fun link(prevHash: String?, sha256: String?, capturedAt: Instant?, ownerId: UUID?): String {
        val ts = if (capturedAt == null) "" else TS.format(capturedAt)
        return Hashing.sha256Hex(
            java.lang.String.join("|", prevHash ?: "GENESIS", sha256, ts, ownerId.toString()),
        )
    }
}
