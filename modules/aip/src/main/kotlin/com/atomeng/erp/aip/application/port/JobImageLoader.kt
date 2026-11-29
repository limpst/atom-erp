package com.atomeng.erp.aip.application.port

import java.util.UUID

/**
 * 분석할 이미지 원본을 서버가 읽는다 (보안 검토 AIP-03) — 클라이언트가 보낸 imageB64 는 쓰지 않는다.
 * 구현은 core::api AttachmentReadApi(저장 원본 · 해시 재확인 · 크기 상한).
 */
fun interface JobImageLoader {

    fun load(attachmentId: UUID): ByteArray

    companion object {
        /** 이미지 원본 상한(AIP-07 base64 15MB 와 같은 수준) */
        const val MAX_IMAGE_BYTES: Long = 15L * 1024 * 1024
    }
}
