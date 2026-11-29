package com.atomeng.erp.aip

import com.atomeng.erp.aip.domain.measure.ArucoScale
import com.atomeng.erp.aip.domain.measure.BinaryGrid
import com.atomeng.erp.aip.domain.measure.CrackMeasurer
import com.atomeng.erp.aip.domain.measure.Scale
import com.atomeng.erp.aip.domain.measure.Skeletons
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import java.math.BigDecimal
import java.util.stream.Stream
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource

/**
 * 골든 패리티 — tools/aip_golden_gen.py 가 Python 워커(OpenCV · scikit-image · scipy)로 만든 합성 사례를 도메인이 같은 값으로
 * 재현하는지 검사한다(TC-AIP-006 · 019 · 021). 측정: 같은 중심선 입력 → 프루닝 · 길이 · EDT 폭 · 반올림 · 플래그 완전 일치.
 * 스케일: 같은 코너 → mm/px · 불확도 일치 · 유효 판정 일치, 재투영 오차는 알고리즘 차(cv2 LM 정밀화 vs 정규화 DLT)로
 * 유효 사례 ±0.05px · 무효 사례 상대 3%.
 */
class MeasureGoldenTest {

    @ParameterizedTest(name = "{0}")
    @MethodSource("measureCases")
    @DisplayName("TC-AIP-006 · 019 측정 골든: Java CrackMeasurer = Python measure_component")
    fun measureParity(id: String, c: JsonNode) {
        val h = c.path("height").asInt()
        val w = c.path("width").asInt()
        val runs = ArrayList<IntArray>()
        c.path("maskRuns").forEach { r -> runs.add(intArrayOf(r.get(0).asInt(), r.get(1).asInt(), r.get(2).asInt())) }
        val skel = ArrayList<IntArray>()
        c.path("skeleton").forEach { p -> skel.add(intArrayOf(p.get(0).asInt(), p.get(1).asInt())) }
        val s = c.path("scale")
        val scale = Scale(s.path("source").asText(), if (s.path("mmPerPx").isNull) null else s.path("mmPerPx").asDouble(),
            if (s.path("mmPerPxUncert").isNull) null else s.path("mmPerPxUncert").asDouble(), null)
        val bounds = ArrayList<Double>()
        c.path("boundariesMm").forEach { b -> bounds.add(b.asDouble()) }

        val m = CrackMeasurer.measure(BinaryGrid.fromRuns(h, w, runs), BinaryGrid.fromPoints(h, w, skel), scale,
            bounds, c.path("prunePx").asInt())
        val e = c.path("expected")
        assertThat(m.prunedSkeletonPixels).`as`("$id pruned").isEqualTo(e.path("prunedSkeletonPixels").asInt())
        assertThat(m.removedSpurPixels).`as`("$id removed").isEqualTo(e.path("removedSpurPixels").asInt())
        assertThat(m.skeletonLengthPx).`as`("$id length px").isCloseTo(e.path("skeletonLengthPx").asDouble(), within(1e-9))
        if (e.path("widthMaxPx").isNull) {
            assertThat(m.widthMaxPx).isNull()
        } else {
            assertThat(m.widthMaxPx).`as`("$id width px").isCloseTo(e.path("widthMaxPx").asDouble(), within(1e-9))
        }
        decEq("$id wmax", m.widthMaxMm, dec(e.get("widthMaxMm")))
        decEq("$id wmean", m.widthMeanMm, dec(e.get("widthMeanMm")))
        decEq("$id wp95", m.widthP95Mm, dec(e.get("widthP95Mm")))
        decEq("$id unc", m.widthUncertMm, dec(e.get("widthUncertMm")))
        decEq("$id length m", m.lengthM, dec(e.get("lengthM")))
        val flags = ArrayList<String>()
        e.path("flags").forEach { f -> flags.add(f.asText()) }
        assertThat(m.flags).`as`("$id flags").containsExactlyElementsOf(flags)
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("scaleCases")
    @DisplayName("TC-AIP-003 · 021 스케일 골든: Java ArucoScale = Python scale_from_markers(px 단위 재투영 오차)")
    fun scaleParity(id: String, c: JsonNode) {
        val markers = ArrayList<ArucoScale.MarkerCorners>()
        for (mk in c.path("markers")) {
            val corners = Array(4) { DoubleArray(2) }
            for (k in 0 until 4) {
                corners[k][0] = mk.path("cornersPx").get(k).get(0).asDouble()
                corners[k][1] = mk.path("cornersPx").get(k).get(1).asDouble()
            }
            markers.add(ArucoScale.MarkerCorners(mk.path("id").asInt(), corners,
                doubleArrayOf(mk.path("planeTopLeftMm").get(0).asDouble(), mk.path("planeTopLeftMm").get(1).asDouble())))
        }
        val s = ArucoScale.fromMarkers(markers, c.path("markerSizeMm").asDouble())
        val e = c.path("expected")
        assertThat(s.valid()).`as`("$id valid").isEqualTo(e.path("valid").asBoolean())
        // 유효(작은 오차)는 ±0.05px, 무효(큰 오차)는 최소제곱 기준 차이(cv2 LM 정밀화 vs 대수 DLT)로 상대 3% 안
        val expErr = e.path("reprojErrPx").asDouble()
        assertThat(s.reprojErrPx()).`as`("$id reproj px")
            .isCloseTo(expErr, within(if (e.path("valid").asBoolean()) 0.05 else expErr * 0.03))
        if (e.path("valid").asBoolean()) {
            assertThat(s.mmPerPx()).isCloseTo(e.path("mmPerPx").asDouble(), within(1e-12))
            assertThat(s.mmPerPxUncert()).isCloseTo(e.path("mmPerPxUncert").asDouble(), within(1e-15))
            assertThat(s.reprojErrPx()).isLessThanOrEqualTo(ArucoScale.REPROJ_LIMIT_PX)
        } else {
            assertThat(s.mmPerPx()).isNull()
            assertThat(s.reprojErrPx()).isGreaterThan(ArucoScale.REPROJ_LIMIT_PX)
            // 스케일 무효 → 폭 미산출(BR-AIP-002)
            val band = BinaryGrid(11, 40)
            for (r in 2 until 9) {
                for (col in 2 until 38) {
                    band.set(r, col, true)
                }
            }
            val line = BinaryGrid(11, 40)
            for (col in 3 until 37) {
                line.set(5, col, true)
            }
            val m = CrackMeasurer.measure(band, line, s, CrackMeasurer.DEFAULT_BOUNDARIES_MM, 10)
            assertThat(m.widthMaxMm).isNull()
            assertThat(m.flags).containsExactly("MEASURE_REQUIRED")
        }
    }

    @Test
    @DisplayName("TC-AIP-019 (Java 단독): 수평 101px = 100 ± 0, 45° 대각 101px = 100√2 ± 1%")
    fun skeletonLengthFormula() {
        val h = BinaryGrid(3, 105)
        val d = BinaryGrid(105, 105)
        for (i in 0 until 101) {
            h.set(1, 2 + i, true)
            d.set(2 + i, 2 + i, true)
        }
        assertThat(Skeletons.lengthPx(h)).isEqualTo(100.0)
        assertThat(Skeletons.lengthPx(d)).isCloseTo(100 * Math.sqrt(2.0), within(100 * Math.sqrt(2.0) * 0.01))
    }

    companion object {
        @JvmField
        val M = ObjectMapper()

        @JvmStatic
        fun golden(): JsonNode =
            MeasureGoldenTest::class.java.getResourceAsStream("/aip/golden/measure-golden.json").use { input -> M.readTree(input) }

        @JvmStatic
        fun measureCases(): Stream<Arguments> {
            val out = ArrayList<Arguments>()
            golden().path("measure").forEach { c -> out.add(Arguments.of(c.path("id").asText(), c)) }
            return out.stream()
        }

        @JvmStatic
        fun scaleCases(): Stream<Arguments> {
            val out = ArrayList<Arguments>()
            golden().path("scale").forEach { c -> out.add(Arguments.of(c.path("id").asText(), c)) }
            return out.stream()
        }

        @JvmStatic
        fun decEq(what: String, actual: BigDecimal?, expected: BigDecimal?) {
            if (expected == null) {
                assertThat(actual).`as`(what).isNull()
            } else {
                assertThat(actual).`as`(what).isEqualByComparingTo(expected)
            }
        }

        @JvmStatic
        fun dec(n: JsonNode?): BigDecimal? = if (n == null || n.isNull) null else BigDecimal(n.asText())
    }
}
