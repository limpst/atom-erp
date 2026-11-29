package com.atomeng.erp.core.adapter.`in`.event

import com.atomeng.common.events.EventEnvelope
import com.atomeng.common.events.IdempotentListener
import com.atomeng.common.evidence.Buckets
import com.atomeng.common.evidence.ObjectStorage
import com.atomeng.common.evidence.Thumbnailer
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.UncheckedIOException
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

/**
 * core.attachment.stored 구독 → field-derived/{원본키}/thumb.png (설계 11.1·11.2-8).
 * Relay 가 at-least-once 로 전달하므로 processed_event 로 멱등 처리. 파생 버킷은 WORM 이 아니라 재생성 가능.
 */
@Component
class ThumbnailGenerator(private val storage: ObjectStorage, private val thumbnailer: Thumbnailer) {

    @EventListener(condition = "#env.eventType == 'core.attachment.stored'")
    @IdempotentListener(consumer = CONSUMER)
    fun on(env: EventEnvelope) {
        val mime = env.payload.path("mimeType").asText("")
        if (!mime.startsWith("image/")) {
            return
        }
        val bucket = env.payload.path("bucket").asText()
        val key = env.payload.path("objectKey").asText()
        try {
            storage.get(bucket, key).use { input ->
                thumbnailer.thumbnail(input, Thumbnailer.THUMB_EDGE).ifPresent { png ->
                    storage.put(Buckets.FIELD_DERIVED, thumbKey(key), ByteArrayInputStream(png), "image/png")
                }
            }
        } catch (e: IOException) {
            throw UncheckedIOException(e)
        }
    }

    companion object {
        const val CONSUMER = "core.thumbnail-generator"

        @JvmStatic
        fun thumbKey(originalKey: String): String = "$originalKey/thumb.png"
    }
}
