package com.atomeng.erp.eqp.domain

/**
 * 비행 경로의 승인 구역 이탈 판정 (FR-EQP-018, TC-EQP-010) — PostGIS 없는 환경용 순수 구현.
 * 경위도를 평면으로 보고(소구역 근사) 고도는 무시, 경계선 위 점은 안쪽으로 본다.
 * PostGIS 프로필에서는 설계 B3/Step 11 의 ST_Within(ST_Force2D(track), ST_Buffer(area, 5m)) 로 교체 예정.
 */
class Geo private constructor() {

    companion object {
        private const val EPS = 1e-12

        /** @param ring [[lng, lat], …] 외곽 링(닫힘 여부 무관) */
        @JvmStatic
        fun pointInPolygon(lng: Double, lat: Double, ring: List<DoubleArray>): Boolean {
            val n = ring.size
            if (n < 3) {
                throw IllegalArgumentException("폴리곤 꼭짓점은 3개 이상")
            }
            var inside = false
            var i = 0
            var j = n - 1
            while (i < n) {
                val xi = ring[i][0]
                val yi = ring[i][1]
                val xj = ring[j][0]
                val yj = ring[j][1]
                if (onSegment(lng, lat, xi, yi, xj, yj)) {
                    return true
                }
                if ((yi > lat) != (yj > lat) && lng < (xj - xi) * (lat - yi) / (yj - yi) + xi) {
                    inside = !inside
                }
                j = i++
            }
            return inside
        }

        /** 경로 점 중 하나라도 구역 밖이면 true */
        @JvmStatic
        fun anyOutside(track: List<DoubleArray>, ring: List<DoubleArray>): Boolean =
            track.stream().anyMatch { p -> !pointInPolygon(p[0], p[1], ring) }

        private fun onSegment(px: Double, py: Double, ax: Double, ay: Double, bx: Double, by: Double): Boolean {
            val cross = (px - ax) * (by - ay) - (py - ay) * (bx - ax)
            if (Math.abs(cross) > EPS) {
                return false
            }
            return px >= Math.min(ax, bx) - EPS && px <= Math.max(ax, bx) + EPS &&
                py >= Math.min(ay, by) - EPS && py <= Math.max(ay, by) + EPS
        }
    }
}
