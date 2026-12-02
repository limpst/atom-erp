package com.atomeng.erp.fac.api

import com.atomeng.common.events.DomainEvent
import java.util.UUID

/**
 * fac.drawing.version-published — 도면 시트의 새 판(그림 · 크기 확정). 소비: FLD(회차 패키지에 도면 판을 담는다, 05 Step 4).
 * 같은 원본(SHA-256)을 다시 올려 판이 생기지 않으면 발행하지 않는다.
 */
@JvmRecord
data class DrawingVersionPublished(
    val drawingId: UUID,
    val buildingId: UUID,
    val versionId: UUID,
    val versionNo: Int,
    val sha256: String,
    val widthPx: Int,
    val heightPx: Int,
    val mimeType: String,
) : DomainEvent {
    override fun eventType(): String = TYPE
    override fun aggregateType(): String = "Drawing"
    override fun aggregateId(): UUID = drawingId

    companion object {
        const val TYPE: String = "fac.drawing.version-published"
    }
}
