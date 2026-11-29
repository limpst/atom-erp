package com.atomeng.erp.rpt.domain.hwpx

import java.util.UUID

/**
 * 바인딩 컨텍스트 (06-IMPL Step 8 ManifestBinder) — 단순 placeholder 값 · 반복 표 행 · 섹션 블록 · 그림.
 * 모든 수치는 스냅샷 · 계산 결과에서 서버가 만든 표시 문자열이다(BR-RPT-001).
 */
@JvmRecord
data class RenderModel(
    val values: Map<String, String?>,
    val repeats: Map<String, List<Map<String, String?>>>,
    val sections: List<Section>,
    val images: Map<String, Image>,
) {

    @JvmRecord
    data class Section(val key: String?, val title: String?, val blocks: List<Block>)

    /**
     * 블록. kind: HEADING · PARAGRAPH · TABLE(columns · rows) · IMAGE(imageKey · text = 캡션).
     */
    @JvmRecord
    data class Block(
        val blockId: UUID?,
        val kind: String?,
        val text: String?,
        val columns: List<String?>,
        val rows: List<List<String?>>,
        val imageKey: String?,
    )

    /** PNG 바이트 + 크기(px) — HWPX 에는 mm 기준 HWPUNIT 로 배치 */
    @JvmRecord
    @Suppress("ArrayInDataClass")   // Java record 와 같이 배열은 참조 비교(equals 재정의 안 함)
    data class Image(val key: String?, val png: ByteArray, val widthPx: Int, val heightPx: Int)
}
