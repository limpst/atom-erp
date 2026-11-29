package com.atomeng.erp.aip.domain.measure

/**
 * ArUco 마커 스케일 (설계 11 v0.3 B7.1 · v0.2 정정, TC-AIP-003 · 021) — 순수 도메인.
 * <ul>
 *   <li>mm/px = 마커 한 변(mm) / 검출 코너로 잰 변 길이 평균(px), 불확도 = mm/px × (0.5√2 / 변 px)</li>
 *   <li>재투영 오차(px): 이미지 → 마커 평면(mm) 호모그래피(정규화 DLT 최소제곱)를 맞춘 뒤, 평면 좌표를 역변환해
 *       검출 코너와의 평균 거리(px). mm · px 를 섞지 않는다. 2px 초과 → 스케일 무효(BR-AIP-002)</li>
 *   <li>마커 1개(4점)는 호모그래피가 정확히 맞아 오차 ≈ 0 — 검증 효과가 없으므로 2마커 보드(8점)를 권장</li>
 * </ul>
 * Python 워커는 cv2.findHomography(method 0)를 쓴다 — 오차 값은 미세하게 다를 수 있으나 유효 판정과 mm/px 는 같아야 한다.
 */
class ArucoScale private constructor() {

    /** 검출된 마커 1개: 코너 TL · TR · BR · BL(px) + 평면상 좌상단(mm) */
    @JvmRecord
    data class MarkerCorners(val id: Int, val cornersPx: Array<DoubleArray>, val planeTopLeftMm: DoubleArray)

    companion object {
        const val REPROJ_LIMIT_PX = 2.0

        @JvmStatic
        fun fromMarkers(markers: List<MarkerCorners>?, markerMm: Double): Scale {
            if (markers == null || markers.isEmpty()) {
                return Scale.NONE
            }
            val n = markers.size * 4
            val img = arrayOfNulls<DoubleArray>(n)
            val plane = arrayOfNulls<DoubleArray>(n)
            var sideSum = 0.0
            var i = 0
            for (m in markers) {
                val x = m.planeTopLeftMm[0]
                val y = m.planeTopLeftMm[1]
                val pc = arrayOf(
                    doubleArrayOf(x, y), doubleArrayOf(x + markerMm, y), doubleArrayOf(x + markerMm, y + markerMm),
                    doubleArrayOf(x, y + markerMm),
                )
                for (k in 0 until 4) {
                    img[i] = m.cornersPx[k]
                    plane[i] = pc[k]
                    val a = m.cornersPx[k]
                    val b = m.cornersPx[(k + 1) % 4]
                    sideSum += Math.hypot(a[0] - b[0], a[1] - b[1])
                    i++
                }
            }
            val imgPts = Array(n) { img[it]!! }
            val planePts = Array(n) { plane[it]!! }
            val sidePx = sideSum / n
            val h = homography(imgPts, planePts)
            val inv = invert3(h)
            var err = 0.0
            for (k in 0 until n) {
                val back = apply(inv, planePts[k])
                err += Math.hypot(back[0] - imgPts[k][0], back[1] - imgPts[k][1])
            }
            err /= n
            if (err > REPROJ_LIMIT_PX) {
                return Scale.invalid(err)
            }
            val mmPerPx = markerMm / sidePx
            return Scale("ARUCO", mmPerPx, mmPerPx * (0.5 * Math.sqrt(2.0)) / sidePx, err)
        }

        /** src → dst 호모그래피(정규화 DLT, h33 = 1 최소제곱) */
        @JvmStatic
        internal fun homography(src: Array<DoubleArray>, dst: Array<DoubleArray>): Array<DoubleArray> {
            val ts = normalizer(src)
            val td = normalizer(dst)
            val n = src.size
            val ata = Array(8) { DoubleArray(8) }
            val atb = DoubleArray(8)
            for (k in 0 until n) {
                val s = apply(ts, src[k])
                val d = apply(td, dst[k])
                val x = s[0]
                val y = s[1]
                val u = d[0]
                val v = d[1]
                val rows = arrayOf(
                    doubleArrayOf(x, y, 1.0, 0.0, 0.0, 0.0, -u * x, -u * y),
                    doubleArrayOf(0.0, 0.0, 0.0, x, y, 1.0, -v * x, -v * y),
                )
                val rhs = doubleArrayOf(u, v)
                for (r in 0 until 2) {
                    for (a in 0 until 8) {
                        atb[a] += rows[r][a] * rhs[r]
                        for (b in 0 until 8) {
                            ata[a][b] += rows[r][a] * rows[r][b]
                        }
                    }
                }
            }
            val p = solve(ata, atb)
            val hn = arrayOf(doubleArrayOf(p[0], p[1], p[2]), doubleArrayOf(p[3], p[4], p[5]), doubleArrayOf(p[6], p[7], 1.0))
            val h = mul(invert3(td), mul(hn, ts))
            val s = h[2][2]
            for (row in h) {
                for (c in 0 until 3) {
                    row[c] /= s
                }
            }
            return h
        }

        /** Hartley 정규화: 중심 원점 · 평균 거리 √2 */
        private fun normalizer(pts: Array<DoubleArray>): Array<DoubleArray> {
            var cx = 0.0
            var cy = 0.0
            for (p in pts) {
                cx += p[0]
                cy += p[1]
            }
            cx /= pts.size
            cy /= pts.size
            var md = 0.0
            for (p in pts) {
                md += Math.hypot(p[0] - cx, p[1] - cy)
            }
            md /= pts.size
            val s = if (md == 0.0) 1.0 else Math.sqrt(2.0) / md
            return arrayOf(doubleArrayOf(s, 0.0, -s * cx), doubleArrayOf(0.0, s, -s * cy), doubleArrayOf(0.0, 0.0, 1.0))
        }

        @JvmStatic
        internal fun apply(h: Array<DoubleArray>, p: DoubleArray): DoubleArray {
            val w = h[2][0] * p[0] + h[2][1] * p[1] + h[2][2]
            return doubleArrayOf(
                (h[0][0] * p[0] + h[0][1] * p[1] + h[0][2]) / w,
                (h[1][0] * p[0] + h[1][1] * p[1] + h[1][2]) / w,
            )
        }

        private fun mul(a: Array<DoubleArray>, b: Array<DoubleArray>): Array<DoubleArray> {
            val c = Array(3) { DoubleArray(3) }
            for (i in 0 until 3) {
                for (j in 0 until 3) {
                    for (k in 0 until 3) {
                        c[i][j] += a[i][k] * b[k][j]
                    }
                }
            }
            return c
        }

        @JvmStatic
        internal fun invert3(m: Array<DoubleArray>): Array<DoubleArray> {
            val a = m[0][0]
            val b = m[0][1]
            val c = m[0][2]
            val d = m[1][0]
            val e = m[1][1]
            val f = m[1][2]
            val g = m[2][0]
            val h = m[2][1]
            val i = m[2][2]
            val det = a * (e * i - f * h) - b * (d * i - f * g) + c * (d * h - e * g)
            if (Math.abs(det) < 1e-300) {
                throw IllegalArgumentException("특이 행렬(호모그래피 계산 불가)")
            }
            return arrayOf(
                doubleArrayOf((e * i - f * h) / det, (c * h - b * i) / det, (b * f - c * e) / det),
                doubleArrayOf((f * g - d * i) / det, (a * i - c * g) / det, (c * d - a * f) / det),
                doubleArrayOf((d * h - e * g) / det, (b * g - a * h) / det, (a * e - b * d) / det),
            )
        }

        /** 가우스 소거(부분 피벗) */
        private fun solve(a0: Array<DoubleArray>, b0: DoubleArray): DoubleArray {
            val n = b0.size
            val a = Array(n) { a0[it].clone() }
            val b = b0.clone()
            for (col in 0 until n) {
                var piv = col
                for (r in col + 1 until n) {
                    if (Math.abs(a[r][col]) > Math.abs(a[piv][col])) {
                        piv = r
                    }
                }
                if (Math.abs(a[piv][col]) < 1e-15) {
                    throw IllegalArgumentException("호모그래피 연립방정식이 특이함(점 배치 확인)")
                }
                val t = a[col]
                a[col] = a[piv]
                a[piv] = t
                val tb = b[col]
                b[col] = b[piv]
                b[piv] = tb
                for (r in col + 1 until n) {
                    val f = a[r][col] / a[col][col]
                    b[r] -= f * b[col]
                    for (c in col until n) {
                        a[r][c] -= f * a[col][c]
                    }
                }
            }
            val x = DoubleArray(n)
            for (r in n - 1 downTo 0) {
                var s = b[r]
                for (c in r + 1 until n) {
                    s -= a[r][c] * x[c]
                }
                x[r] = s / a[r][r]
            }
            return x
        }
    }
}
