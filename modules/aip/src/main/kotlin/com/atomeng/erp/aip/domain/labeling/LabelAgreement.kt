package com.atomeng.erp.aip.domain.labeling

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * 이중 라벨 합의(단순판) — 두 라벨러의 균열 유형이 같고, 도형(박스 ∪ 다각형) 영역의 IoU 가 기준 이상이면 합의.
 * 좌표는 사진 기준 정규화 값(0~1). 영역은 [GRID]×[GRID] 격자 칸 중심점 표본으로 잰다(결정론 · 순수 계산).
 * 둘 다 균열 없음(NONE)이면 도형이 없으므로 IoU = 1 로 본다.
 */
object LabelAgreement {

    /** 격자 한 변 칸 수(정규화 좌표 1/200 = 0.005 해상도) */
    const val GRID = 200

    /** 합의 기준 IoU 기본값 */
    @JvmField
    val DEFAULT_MIN_IOU: BigDecimal = BigDecimal("0.500")

    /** 정규화 박스 (x0, y0) ~ (x1, y1). x = 가로(u), y = 세로(v) */
    data class Box(val x0: Double, val y0: Double, val x1: Double, val y1: Double) {
        fun valid(): Boolean = inUnit(x0) && inUnit(y0) && inUnit(x1) && inUnit(y1) && x1 > x0 && y1 > y0
    }

    /** 정규화 다각형(꼭짓점 3개 이상) */
    data class Polygon(val points: List<Pair<Double, Double>>) {
        fun valid(): Boolean = points.size in 3..500 && points.all { inUnit(it.first) && inUnit(it.second) }
    }

    data class Shapes(val crackType: String, val boxes: List<Box>, val polygons: List<Polygon>)

    data class Result(val sameType: Boolean, val iou: BigDecimal, val agreed: Boolean)

    fun compare(a: Shapes, b: Shapes, minIou: BigDecimal = DEFAULT_MIN_IOU): Result {
        val sameType = a.crackType == b.crackType
        val iou = iou(a, b)
        return Result(sameType, iou, sameType && iou >= minIou)
    }

    /** 두 도형 집합의 IoU(소수 3자리 HALF_EVEN). 둘 다 비면 1, 한쪽만 비면 0 */
    fun iou(a: Shapes, b: Shapes): BigDecimal {
        var inter = 0
        var union = 0
        for (gy in 0 until GRID) {
            val y = (gy + 0.5) / GRID
            for (gx in 0 until GRID) {
                val x = (gx + 0.5) / GRID
                val ina = covers(a, x, y)
                val inb = covers(b, x, y)
                if (ina && inb) inter++
                if (ina || inb) union++
            }
        }
        val v = if (union == 0) BigDecimal.ONE else BigDecimal(inter).divide(BigDecimal(union), 6, RoundingMode.HALF_EVEN)
        return v.setScale(3, RoundingMode.HALF_EVEN)
    }

    private fun covers(s: Shapes, x: Double, y: Double): Boolean =
        s.boxes.any { x >= it.x0 && x <= it.x1 && y >= it.y0 && y <= it.y1 } || s.polygons.any { inside(it, x, y) }

    /** 짝수-홀수 규칙(ray casting) */
    internal fun inside(p: Polygon, x: Double, y: Double): Boolean {
        var c = false
        val n = p.points.size
        var j = n - 1
        for (i in 0 until n) {
            val (xi, yi) = p.points[i]
            val (xj, yj) = p.points[j]
            if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) {
                c = !c
            }
            j = i
        }
        return c
    }

    private fun inUnit(v: Double): Boolean = !v.isNaN() && v >= 0.0 && v <= 1.0
}
