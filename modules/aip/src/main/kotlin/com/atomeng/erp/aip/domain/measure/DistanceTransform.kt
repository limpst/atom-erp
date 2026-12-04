package com.atomeng.erp.aip.domain.measure

/**
 * 정확한 유클리드 거리변환(EDT) — 켜진 칸마다 가장 가까운 꺼진 칸(격자 안)까지의 거리(픽셀 중심 기준).
 * scipy.ndimage.distance_transform_edt 와 같은 정의. Felzenszwalb–Huttenlocher 분리형 알고리즘(행 → 열, 제곱거리).
 */
class DistanceTransform private constructor() {

    companion object {
        private const val INF = 1e20

        @JvmStatic
        fun edt(mask: BinaryGrid): Array<DoubleArray> {
            val h = mask.height()
            val w = mask.width()
            val f = Array(h) { DoubleArray(w) }
            // 1단계: 열 방향
            val col = DoubleArray(h)
            val colOut = DoubleArray(h)
            for (c in 0 until w) {
                for (r in 0 until h) {
                    col[r] = if (mask.get(r, c)) INF else 0.0
                }
                dt1d(col, colOut, h)
                for (r in 0 until h) {
                    f[r][c] = colOut[r]
                }
            }
            // 2단계: 행 방향
            val row = DoubleArray(w)
            val rowOut = DoubleArray(w)
            val out = Array(h) { DoubleArray(w) }
            for (r in 0 until h) {
                System.arraycopy(f[r], 0, row, 0, w)
                dt1d(row, rowOut, w)
                for (c in 0 until w) {
                    out[r][c] = if (mask.get(r, c)) Math.sqrt(rowOut[c]) else 0.0
                }
            }
            return out
        }

        /** 1차원 제곱거리 하한 포락선(lower envelope of parabolas) */
        private fun dt1d(f: DoubleArray, d: DoubleArray, n: Int) {
            val v = IntArray(n)
            val z = DoubleArray(n + 1)
            var k = 0
            v[0] = 0
            z[0] = Double.NEGATIVE_INFINITY
            z[1] = Double.POSITIVE_INFINITY
            for (q in 1 until n) {
                var s = ((f[q] + q.toDouble() * q) - (f[v[k]] + v[k].toDouble() * v[k])) / (2.0 * q - 2.0 * v[k])
                while (s <= z[k]) {
                    k--
                    s = ((f[q] + q.toDouble() * q) - (f[v[k]] + v[k].toDouble() * v[k])) / (2.0 * q - 2.0 * v[k])
                }
                k++
                v[k] = q
                z[k] = s
                z[k + 1] = Double.POSITIVE_INFINITY
            }
            k = 0
            for (q in 0 until n) {
                while (z[k + 1] < q) {
                    k++
                }
                val dq = (q - v[k]).toDouble()
                d[q] = dq * dq + f[v[k]]
            }
        }
    }
}
