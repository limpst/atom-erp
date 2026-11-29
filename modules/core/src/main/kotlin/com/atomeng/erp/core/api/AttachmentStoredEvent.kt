package com.atomeng.erp.core.api

import com.atomeng.common.events.DomainEvent
import java.util.UUID

/** core.attachment.stored — 원본이 WORM 버킷에 저장되고 체인에 연결됨 (썸네일·AIP 추론 트리거) */
@JvmRecord
data class AttachmentStoredEvent(
    val attachmentId: UUID,
    val bucket: String,
    val objectKey: String,
    val mimeType: String?,
    val chainScope: UUID,
    val sha256: String,
) : DomainEvent {

    override fun eventType(): String = TYPE

    override fun aggregateType(): String = "Attachment"

    override fun aggregateId(): UUID = attachmentId

    companion object {
        const val TYPE = "core.attachment.stored"
    }
}
