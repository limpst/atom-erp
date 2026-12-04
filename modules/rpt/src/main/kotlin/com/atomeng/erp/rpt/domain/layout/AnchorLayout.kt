package com.atomeng.erp.rpt.domain.layout

import com.atomeng.erp.rpt.domain.RptJson
import com.atomeng.erp.rpt.domain.hwpx.RenderModel
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.UUID

/**
 * 리비전 anchors.json 산출 — 블록마다 페이지 · 위치(rect, mm, 왼쪽 위 원점) · 텍스트 해시.
 * QAR 코멘트가 "몇 쪽 어느 문단"을 안정적으로 가리키게 하는 앵커다(QAR 연동 전제).
 *
 * 이번 단계는 HWPX 와 같은 블록 순서로 A4(210×297, 본문 170×257) 흐름 배치를 **추정**한다(source=ESTIMATED):
 * 1쪽 = 표지(제목 · 메타 · rule 표), 섹션은 2쪽부터, 제목 12mm · 문단 ceil(글자/40)×7+3mm · 표 머리 8 + 행 7mm(쪽 넘김 시 rect
 * 분할) · 그림 110+캡션 7mm(쪽 넘김 없음). 실제 PDF 글자 좌표 추출(PDFBox)로의 교체는 렌더 워커 단계.
 */
class AnchorLayout private constructor() {

    @JvmRecord
    data class Rect(val page: Int, val x: BigDecimal, val y: BigDecimal, val w: BigDecimal, val h: BigDecimal)

    @JvmRecord
    data class Anchor(val blockId: UUID?, val sectionKey: String?, val kind: String?, val page: Int, val rects: List<Rect>,
                      val textHash: String)

    @JvmRecord
    data class AnchorSet(val revisionId: UUID, val source: String, val unit: String, val pageCount: Int,
                         val anchors: List<Anchor>) {

        fun sha256(): String = RptJson.sha256(this)
    }

    private var page = 2
    private var y: BigDecimal = TOP

    private fun run(revisionId: UUID, model: RenderModel): AnchorSet {
        val anchors = ArrayList<Anchor>()
        for (s in model.sections) {
            place(BigDecimal("12"))   // 섹션 제목(앵커 대상 아님 — 블록만)
            for (b in s.blocks) {
                val rects: List<Rect> = when (b.kind!!) {
                    "TABLE" -> table(b.rows.size)
                    "IMAGE" -> java.util.List.of(place(BigDecimal("117")))
                    "HEADING" -> java.util.List.of(place(BigDecimal("12")))
                    else -> java.util.List.of(place(paragraphHeight(b.text)))
                }
                anchors.add(Anchor(b.blockId, s.key, b.kind, rects[0].page, rects, RptJson.textHash(b.text)))
            }
        }
        return AnchorSet(revisionId, "ESTIMATED", "mm", page, java.util.List.copyOf(anchors))
    }

    /** 쪽 넘김 없는 덩어리 배치 */
    private fun place(h: BigDecimal): Rect {
        if (y.add(h) > BOTTOM && y > TOP) {
            page++
            y = TOP
        }
        val r = Rect(page, LEFT, y, WIDTH, h.min(BOTTOM.subtract(TOP)).setScale(1, RoundingMode.HALF_UP))
        y = y.add(h)
        return r
    }

    /** 표: 머리 8mm + 행 7mm, 쪽을 넘기면 쪽마다 rect 하나 */
    private fun table(rows: Int): List<Rect> {
        val out = ArrayList<Rect>()
        val rowH = BigDecimal("7")
        val header = BigDecimal("8")
        if (y.add(header).add(rowH) > BOTTOM) {
            page++
            y = TOP
        }
        var start = y
        y = y.add(header)
        repeat(rows) {
            if (y.add(rowH) > BOTTOM) {
                out.add(Rect(page, LEFT, start, WIDTH, y.subtract(start)))
                page++
                y = TOP.add(header)   // 머리 행 반복(repeatHeader)
                start = TOP
            }
            y = y.add(rowH)
        }
        out.add(Rect(page, LEFT, start, WIDTH, y.subtract(start)))
        return out
    }

    companion object {
        @JvmField
        val LEFT = BigDecimal("20")

        @JvmField
        val TOP = BigDecimal("20")

        @JvmField
        val WIDTH = BigDecimal("170")

        @JvmField
        val BOTTOM = BigDecimal("277")

        @JvmStatic
        fun layout(revisionId: UUID, model: RenderModel): AnchorSet = AnchorLayout().run(revisionId, model)

        @JvmStatic
        internal fun paragraphHeight(text: String?): BigDecimal {
            val chars = text?.codePointCount(0, text.length) ?: 0
            val lines = Math.max(1, (chars + 39) / 40)
            return BigDecimal.valueOf(lines * 7L + 3L)
        }
    }
}
