package com.atomeng.erp.aip.adapter.out.attachment

import com.atomeng.erp.aip.application.port.JobImageLoader
import com.atomeng.erp.core.api.AttachmentReadApi
import java.util.UUID
import org.springframework.stereotype.Component

/** core 첨부 원본 로더 — 저장 원본을 읽고 기록 해시와 다시 대조한다(AIP-03). */
@Component
internal class CoreAttachmentImageLoader(private val attachments: AttachmentReadApi) : JobImageLoader {

    override fun load(attachmentId: UUID): ByteArray = attachments.readOriginal(attachmentId, JobImageLoader.MAX_IMAGE_BYTES)
}
