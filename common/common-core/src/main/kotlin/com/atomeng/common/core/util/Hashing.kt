package com.atomeng.common.core.util

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.NoSuchAlgorithmException
import java.util.HexFormat

object Hashing {

    @JvmStatic
    fun sha256Hex(data: ByteArray): String {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data))
        } catch (e: NoSuchAlgorithmException) {
            throw IllegalStateException(e)
        }
    }

    @JvmStatic
    fun sha256Hex(s: String): String = sha256Hex(s.toByteArray(StandardCharsets.UTF_8))
}
