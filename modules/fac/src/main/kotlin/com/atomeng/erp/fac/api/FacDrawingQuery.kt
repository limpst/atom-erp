package com.atomeng.erp.fac.api

import java.util.Optional
import java.util.UUID

/**
 * FAC 도면 시트 공개 조회 (2026-12-03, 05 FLD 구역 sheetId · 현장 앱 도면 핀). 도면 타일 · 그림은 FAC 가 만든다
 * (2026-11-29 사용자 결정). 다른 모듈은 fac.drawing 표를 읽지 않고 이 인터페이스만 부른다. 권한 검사는 호출 모듈 책임.
 */
interface FacDrawingQuery {

    /**
     * 도면 시트 1장의 현재 판. sheetId = fac.drawing.id. 그림 = `GET /api/v1/fac/drawings/{sheetId}/image`(현재 판),
     * 크기 = widthPx × heightPx(핀 좌표는 이 그림 기준 0~1 정규화). tiled = false 면 단일 이미지 모드.
     */
    @JvmRecord
    data class DrawingSheet(
        val sheetId: UUID,
        val buildingId: UUID,
        val floorNodeId: UUID?,
        val drawingKind: String,
        val title: String,
        val versionId: UUID?,
        val versionNo: Int?,
        val widthPx: Int?,
        val heightPx: Int?,
        val mimeType: String?,
        val sha256: String?,
        val sizeBytes: Long?,
        val tiled: Boolean,
    )

    /** 삭제되지 않은 도면 시트(현재 판이 없으면 versionId 등이 null). 없으면 empty */
    fun sheet(sheetId: UUID?): Optional<DrawingSheet>
}
