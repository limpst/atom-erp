package com.atomeng.erp.rpt.domain.drawing

import com.atomeng.erp.rpt.domain.snapshot.SnapshotDocument.Defect
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Comparator
import java.util.Locale

/**
 * 외관조사망도 DXF 작성기 — AutoCAD R12(AC1009) ASCII, 외부 라이브러리 없음 (FR-RPT-004, 06-IMPL Step 7).
 * 06-IMPL 은 R2018(LWPOLYLINE · HATCH)이지만 이번 단계는 가장 호환성이 넓은 R12 의 POLYLINE/VERTEX/SEQEND · LINE ·
 * CIRCLE · TEXT 만 쓴다. 좌표 = 도면 mm. 레이어: 0 · GRID_AXIS · DEF_CRACK · DEF_SPALL · DEF_REBAR · DEF_EFFLOR ·
 * DEF_LEAK · DEF_LABEL · LEGEND. 텍스트는 ASCII 만(한글 STYLE 매핑은 CAD 표준 합의 후 — Step 7 팁).
 */
class DxfR12Writer private constructor() {

    /** 작성 결과: DXF 본문 · 엔티티 수(POLYLINE · LINE · CIRCLE · TEXT) · 결함별 레이어 */
    @JvmRecord
    data class Sheet(val dxf: String, val entityCount: Int, val defectCount: Int)

    private val sb = StringBuilder()
    private var entities = 0

    private fun build(buildingCode: String?, floorCode: String?, input: List<Defect>): Sheet {
        val defects: List<Defect> = input.stream().sorted(Comparator.comparing { d: Defect -> d.id!! }).toList()
        val ext = extents(defects)
        val minX = ext[0].subtract(BigDecimal("2000"))
        val minY = ext[1].subtract(BigDecimal("2000"))
        val maxX = ext[2].add(BigDecimal("2000"))
        val maxY = ext[3].add(BigDecimal("4000"))
        // HEADER
        pair(0, "SECTION")
        pair(2, "HEADER")
        pair(9, "\$ACADVER")
        pair(1, "AC1009")
        pair(9, "\$DWGCODEPAGE")
        pair(3, "ANSI_949")
        pair(9, "\$INSBASE")
        point(BigDecimal.ZERO, BigDecimal.ZERO)
        pair(9, "\$EXTMIN")
        point(minX, minY)
        pair(9, "\$EXTMAX")
        point(maxX, maxY)
        pair(0, "ENDSEC")
        // TABLES: LTYPE · LAYER · STYLE
        pair(0, "SECTION")
        pair(2, "TABLES")
        pair(0, "TABLE")
        pair(2, "LTYPE")
        pair(70, "1")
        pair(0, "LTYPE")
        pair(2, "CONTINUOUS")
        pair(70, "0")
        pair(3, "Solid line")
        pair(72, "65")
        pair(73, "0")
        pair(40, "0.0")
        pair(0, "ENDTAB")
        pair(0, "TABLE")
        pair(2, "LAYER")
        pair(70, LAYERS.size.toString())
        for (i in LAYERS.indices) {
            pair(0, "LAYER")
            pair(2, LAYERS[i])
            pair(70, "0")
            pair(62, COLORS[i].toString())
            pair(6, "CONTINUOUS")
        }
        pair(0, "ENDTAB")
        pair(0, "TABLE")
        pair(2, "STYLE")
        pair(70, "1")
        pair(0, "STYLE")
        pair(2, "STANDARD")
        pair(70, "0")
        pair(40, "0.0")
        pair(41, "1.0")
        pair(50, "0.0")
        pair(71, "0")
        pair(42, "2.5")
        pair(3, "txt")
        pair(4, "")
        pair(0, "ENDTAB")
        pair(0, "ENDSEC")
        pair(0, "SECTION")
        pair(2, "BLOCKS")
        pair(0, "ENDSEC")
        // ENTITIES
        pair(0, "SECTION")
        pair(2, "ENTITIES")
        polyline("GRID_AXIS", java.util.List.of(xy(minX, minY), xy(maxX, minY), xy(maxX, maxY), xy(minX, maxY)), true)
        text("LEGEND", minX.add(BigDecimal("500")), maxY.subtract(BigDecimal("1000")), BigDecimal("400"),
            ascii("ATOM-ERP RPT DEFECT MAP " + buildingCode + " " + floorCode + " (" + defects.size + ")"))
        text("LEGEND", minX.add(BigDecimal("500")), maxY.subtract(BigDecimal("1800")), LABEL_H,
            "CRACK=DEF_CRACK SPALL=DEF_SPALL REBAR=DEF_REBAR EFFLOR=DEF_EFFLOR LEAK=DEF_LEAK")
        for (d in defects) {
            val pts = points(d)
            val p0 = pts[0]
            val type = d.defectType ?: "CRACK"
            when (type) {
                "CRACK" -> polyline("DEF_CRACK",
                    if (pts.size >= 2) pts else java.util.List.of(p0, xy(p0[0].add(MARK), p0[1])), false)
                "SPALL" -> {
                    val p1 = if (pts.size >= 2) pts[1] else xy(p0[0].add(MARK), p0[1].add(MARK))
                    polyline("DEF_SPALL", java.util.List.of(p0, xy(p1[0], p0[1]), p1, xy(p0[0], p1[1])), true)
                }
                "REBAR_EXPOSURE" -> polyline("DEF_REBAR", java.util.List.of(p0, xy(p0[0].add(MARK), p0[1]),
                    xy(p0[0].add(MARK.divide(BigDecimal.TWO, RoundingMode.HALF_UP)), p0[1].add(MARK))), true)
                "LEAK" -> circle("DEF_LEAK", p0, BigDecimal("250"))
                else -> circle("DEF_EFFLOR", p0, BigDecimal("200"))
            }
            val label = d.id + (if (d.widthMm != null) " " + num(d.widthMm) + "mm" else "") +
                (if (d.areaM2 != null) " " + num(d.areaM2) + "m2" else "")
            text("DEF_LABEL", p0[0].add(BigDecimal("100")), p0[1].add(BigDecimal("150")), LABEL_H, ascii(label))
        }
        pair(0, "ENDSEC")
        pair(0, "EOF")
        return Sheet(sb.toString(), entities, defects.size)
    }

    private fun polyline(layer: String, pts: List<Array<BigDecimal>>, closed: Boolean) {
        entities++
        pair(0, "POLYLINE")
        pair(8, layer)
        pair(66, "1")
        pair(10, "0.0")
        pair(20, "0.0")
        pair(30, "0.0")
        pair(70, if (closed) "1" else "0")
        for (p in pts) {
            pair(0, "VERTEX")
            pair(8, layer)
            pair(10, num(p[0]))
            pair(20, num(p[1]))
            pair(30, "0.0")
        }
        pair(0, "SEQEND")
        pair(8, layer)
    }

    private fun circle(layer: String, c: Array<BigDecimal>, r: BigDecimal) {
        entities++
        pair(0, "CIRCLE")
        pair(8, layer)
        pair(10, num(c[0]))
        pair(20, num(c[1]))
        pair(30, "0.0")
        pair(40, num(r))
    }

    private fun text(layer: String, x: BigDecimal, y: BigDecimal, h: BigDecimal, value: String) {
        entities++
        pair(0, "TEXT")
        pair(8, layer)
        pair(10, num(x))
        pair(20, num(y))
        pair(30, "0.0")
        pair(40, num(h))
        pair(1, value)
    }

    private fun point(x: BigDecimal, y: BigDecimal) {
        pair(10, num(x))
        pair(20, num(y))
        pair(30, "0.0")
    }

    private fun pair(code: Int, value: String) {
        sb.append(String.format(Locale.ROOT, "%3d", code)).append("\r\n").append(value).append("\r\n")
    }

    companion object {
        @JvmField
        val LAYERS: List<String> = java.util.List.of("0", "GRID_AXIS", "DEF_CRACK", "DEF_SPALL", "DEF_REBAR",
            "DEF_EFFLOR", "DEF_LEAK", "DEF_LABEL", "LEGEND")
        private val COLORS = intArrayOf(7, 8, 1, 3, 6, 4, 5, 2, 7)
        private val LABEL_H = BigDecimal("250")
        private val MARK = BigDecimal("300")
        private val NON_ASCII = Regex("[^\\x20-\\x7E]")

        @JvmStatic
        fun write(buildingCode: String?, floorCode: String?, defects: List<Defect>): Sheet =
            DxfR12Writer().build(buildingCode, floorCode, defects)

        private fun points(d: Defect): List<Array<BigDecimal>> {
            val out = ArrayList<Array<BigDecimal>>()
            val polyline = d.polyline
            if (polyline != null) {
                for (p in polyline) {
                    if (p != null && p.size >= 2 && p[0] != null && p[1] != null) {
                        out.add(xy(p[0]!!, p[1]!!))
                    }
                }
            }
            if (out.isEmpty()) {
                // 좌표 없음 → 결함번호로 정한 격자 위치(그리드 fallback, A8 — VAL-DRAWING-POLYLINE-MISSING 경고)
                val h = Math.floorMod(d.id!!.hashCode(), 400)
                out.add(xy(BigDecimal.valueOf(1000L + (h % 20) * 1500L), BigDecimal.valueOf(1000L + (h / 20) * 1200L)))
            }
            return out
        }

        private fun extents(defects: List<Defect>): Array<BigDecimal> {
            var minX: BigDecimal? = null
            var minY: BigDecimal? = null
            var maxX: BigDecimal? = null
            var maxY: BigDecimal? = null
            for (d in defects) {
                for (p in points(d)) {
                    minX = if (minX == null || p[0] < minX) p[0] else minX
                    minY = if (minY == null || p[1] < minY) p[1] else minY
                    maxX = if (maxX == null || p[0] > maxX) p[0] else maxX
                    maxY = if (maxY == null || p[1] > maxY) p[1] else maxY
                }
            }
            if (minX == null) {
                return arrayOf(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal("10000"), BigDecimal("10000"))
            }
            return arrayOf(minX, minY!!, maxX!!, maxY!!)
        }

        private fun xy(x: BigDecimal, y: BigDecimal): Array<BigDecimal> = arrayOf(x, y)

        /** 지수 표기 없는 소수(최대 3자리) — DXF 실수 값 */
        @JvmStatic
        internal fun num(v: BigDecimal): String {
            val s = v.setScale(3, RoundingMode.HALF_UP).stripTrailingZeros()
            val t = (if (s.scale() < 0) s.setScale(0) else s).toPlainString()
            return if (t.contains(".")) t else "$t.0"
        }

        private fun ascii(s: String): String = NON_ASCII.replace(s, "?")
    }
}
