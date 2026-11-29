package com.atomeng.erp.aip.domain.measure

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Arrays
import java.util.Collections
import java.util.Locale

/**
 * 균열폭 · 길이 측정 (설계 11 v0.3 B7.3 · 11-IMPL Step 6, BR-AIP-002 · 003) — 순수 도메인, 결정론적.
 * <ol>
 *   <li>중심선(워커가 세선화한 것) → 10px 미만 가지 프루닝 → 마스크와 교집합</li>
 *   <li>길이 px = [Skeletons.lengthPx], 국부 폭 px = 2·EDT − 1 (0 이하 제외)</li>
 *   <li>스케일 없음 → 폭 · 길이 mm 없이 MEASURE_REQUIRED</li>
 *   <li>최대폭 = P99, 평균, P95 (numpy linear 백분위), 불확도 = √((1·mm/px)² + (최대폭 · 스케일 상대오차)²)</li>
 *   <li>|최대폭 − 경계| ≤ 불확도 → NEAR_GRADE_BOUNDARY_x_yMM, mm/px &gt; 0.05 → LOW_RESOLUTION_RETAKE</li>
 * </ol>
 * 반올림은 소수 3자리 HALF_EVEN(이진 값 그대로) — Python round() 와 같은 결과.
 */
class CrackMeasurer private constructor() {

    companion object {
        /** ⚠️ 예시 경계 — 운영은 rule_param CRACK_WIDTH_GRADE_BOUNDARIES_MM(세부지침 최신본 확인 필요) */
        @JvmField
        val DEFAULT_BOUNDARIES_MM: List<Double> = listOf(0.1, 0.2, 0.3)
        const val LOW_RESOLUTION_MM_PER_PX = 0.05

        @JvmStatic
        fun measure(mask: BinaryGrid, skeleton: BinaryGrid, scale: Scale?, boundariesMm: List<Double>, prunePx: Int): CrackMeasurement {
            val pruned = Skeletons.pruneSpurs(skeleton, prunePx).and(mask)
            val removed = skeleton.count() - pruned.count()
            val lengthPx = Skeletons.lengthPx(pruned)
            val dist = DistanceTransform.edt(mask)
            val w = ArrayList<Double>()
            for (p in pruned.points()) {
                val v = 2.0 * dist[p[0]][p[1]] - 1.0
                if (v > 0) {
                    w.add(v)
                }
            }
            val prunedCount = pruned.count()
            if (w.isEmpty()) {
                return CrackMeasurement(lengthPx, prunedCount, removed, null, null, null, null, null, null,
                    listOf("EMPTY_SKELETON"))
            }
            val px = w.toDoubleArray()
            val wmaxPx = percentile(px, 99.0)
            if (scale == null || !scale.valid()) {
                return CrackMeasurement(lengthPx, prunedCount, removed, wmaxPx, null, null, null, null, null,
                    listOf("MEASURE_REQUIRED"))
            }
            val mmpp: Double = scale.mmPerPx()!!
            val mmppUnc: Double = scale.mmPerPxUncert() ?: 0.0
            val mm = DoubleArray(px.size)
            var sum = 0.0
            for (i in px.indices) {
                mm[i] = px[i] * mmpp
                sum += mm[i]
            }
            val wmax = percentile(mm, 99.0)
            val unc = Math.sqrt(Math.pow(1.0 * mmpp, 2.0) + Math.pow(wmax * mmppUnc / mmpp, 2.0))
            val wmaxR = round3(wmax)
            val uncR = round3(unc)
            val flags = ArrayList(boundaryFlags(wmaxR.toDouble(), uncR.toDouble(), boundariesMm))
            if (mmpp > LOW_RESOLUTION_MM_PER_PX) {
                flags.add("LOW_RESOLUTION_RETAKE")
            }
            return CrackMeasurement(lengthPx, prunedCount, removed, wmaxPx, wmaxR, round3(sum / mm.size),
                round3(percentile(mm, 95.0)), uncR, round3(lengthPx * mmpp / 1000.0), Collections.unmodifiableList(ArrayList(flags)))
        }

        /** BR-AIP-003 경계 근접 플래그 */
        @JvmStatic
        fun boundaryFlags(wmax: Double, unc: Double, boundaries: List<Double>): List<String> {
            val out = ArrayList<String>()
            for (b in boundaries) {
                if (Math.abs(wmax - b) <= unc) {
                    out.add("NEAR_GRADE_BOUNDARY_" + fmt(b) + "MM")
                }
            }
            return out
        }

        @JvmStatic
        internal fun fmt(b: Double): String {
            val s = String.format(Locale.ROOT, "%.3f", b).replace(Regex("0+$"), "").replace(Regex("\\.$"), "")
            return s.replace('.', '_')
        }

        /** numpy.percentile(linear) 와 같은 정의 */
        @JvmStatic
        fun percentile(values: DoubleArray, q: Double): Double {
            val v = values.clone()
            Arrays.sort(v)
            if (v.size == 1) {
                return v[0]
            }
            val pos = (v.size - 1) * q / 100.0
            val lo = Math.floor(pos).toInt()
            val hi = Math.min(lo + 1, v.size - 1)
            val frac = pos - lo
            return v[lo] + (v[hi] - v[lo]) * frac
        }

        @JvmStatic
        internal fun round3(v: Double): BigDecimal = BigDecimal(v).setScale(3, RoundingMode.HALF_EVEN)
    }
}
