package com.atomeng.erp.aip.domain

import com.atomeng.erp.aip.domain.labeling.LabelAgreement
import com.atomeng.erp.aip.domain.labeling.LabelAgreement.Box
import com.atomeng.erp.aip.domain.labeling.LabelAgreement.Polygon
import com.atomeng.erp.aip.domain.labeling.LabelAgreement.Shapes
import java.math.BigDecimal
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/** 이중 라벨 합의(단순판) — 격자 표본 IoU · 같은 유형 · 기준 0.5 */
class LabelAgreementTest {

    private fun boxes(type: String, vararg b: Box) = Shapes(type, b.toList(), listOf())

    @Test
    @DisplayName("같은 박스 · 같은 유형 → IoU 1.000 · 합의")
    fun identical() {
        val a = boxes("HORIZONTAL", Box(0.1, 0.1, 0.5, 0.3))
        val r = LabelAgreement.compare(a, a)
        assertThat(r.iou).isEqualByComparingTo("1.000")
        assertThat(r.agreed).isTrue()
    }

    @Test
    @DisplayName("반만 겹친 박스 → IoU 1/3 = 0.333 · 불일치(기준 0.5)")
    fun halfOverlap() {
        val r = LabelAgreement.compare(boxes("VERTICAL", Box(0.0, 0.0, 0.5, 0.5)), boxes("VERTICAL", Box(0.25, 0.0, 0.75, 0.5)))
        assertThat(r.iou).isEqualByComparingTo("0.333")
        assertThat(r.sameType).isTrue()
        assertThat(r.agreed).isFalse()
    }

    @Test
    @DisplayName("영역은 같아도 유형이 다르면 불일치")
    fun typeMismatch() {
        val r = LabelAgreement.compare(boxes("HORIZONTAL", Box(0.1, 0.1, 0.9, 0.2)), boxes("DIAGONAL", Box(0.1, 0.1, 0.9, 0.2)))
        assertThat(r.iou).isEqualByComparingTo("1.000")
        assertThat(r.agreed).isFalse()
    }

    @Test
    @DisplayName("둘 다 균열 없음(NONE, 도형 없음) → IoU 1 · 합의 / 한쪽만 도형 → IoU 0")
    fun noneAndEmpty() {
        val none = Shapes("NONE", listOf(), listOf())
        assertThat(LabelAgreement.compare(none, none).agreed).isTrue()
        assertThat(LabelAgreement.iou(none, boxes("MAP", Box(0.0, 0.0, 1.0, 1.0)))).isEqualByComparingTo(BigDecimal.ZERO)
    }

    @Test
    @DisplayName("다각형(삼각형)과 그 외접 박스 → IoU ≈ 0.5, 기준 0.45 면 합의")
    fun polygonVsBox() {
        val tri = Shapes("OTHER", listOf(), listOf(Polygon(listOf(0.0 to 0.0, 1.0 to 0.0, 0.0 to 1.0))))
        val box = boxes("OTHER", Box(0.0, 0.0, 1.0, 1.0))
        val iou = LabelAgreement.iou(tri, box)
        assertThat(iou.toDouble()).isBetween(0.49, 0.51)
        assertThat(LabelAgreement.compare(tri, box, BigDecimal("0.45")).agreed).isTrue()
    }

    @Test
    @DisplayName("좌표 검사: 0~1 밖 · 뒤집힌 박스 · 꼭짓점 2개 다각형은 무효")
    fun validity() {
        assertThat(Box(0.1, 0.1, 0.2, 0.2).valid()).isTrue()
        assertThat(Box(0.2, 0.1, 0.1, 0.2).valid()).isFalse()
        assertThat(Box(-0.1, 0.1, 0.2, 1.2).valid()).isFalse()
        assertThat(Polygon(listOf(0.1 to 0.1, 0.2 to 0.2)).valid()).isFalse()
    }
}
