package com.atomeng.erp.fld.domain.lineage

/**
 * 최대 가중 1:1 배정(Hungarian / Kuhn–Munkres, 포텐셜 방식 O(k³)) — 결함 계보 회차 매칭 전용 순수 함수.
 *
 * 가중치는 정수(점수 천분율)라 부동소수 오차가 없다. 직사각 행렬은 0 가중의 가짜 행 · 열로 정방으로 채운다.
 * 가중 0 칸(자격 없는 짝)에 배정되어도 호출자가 "연결 없음" 으로 본다.
 *
 * DEM `AdjacentMatcher.Hungarian` 과 같은 알고리즘이다. fld 는 dem 을 참조할 수 없고(모듈 경계) 공용 라이브러리로 옮기는 일은
 * dem · common 범위라, 이번에는 정수 가중 판을 이 패키지에 둔다(공용화는 후속 — 05_FLD P4-4 참고).
 */
internal object LineageAssignment {

    /**
     * @param weight 행(다음 결함) × 열(이전 결함) 가중치. 0 이상 정수, 0 은 "짝 아님".
     * @return 행마다 배정된 열 번호, 배정이 없거나 가짜 열이면 -1. 가중치 합이 최대인 배정 하나.
     */
    fun maximize(weight: Array<LongArray>): IntArray {
        val n = weight.size
        val m = if (n == 0) 0 else weight[0].size
        val out = IntArray(n) { -1 }
        if (n == 0 || m == 0) {
            return out
        }
        val k = maxOf(n, m)
        // 최소 비용 문제로: cost = -weight (가짜 칸 0)
        val cost = Array(k) { i -> LongArray(k) { j -> if (i < n && j < m) -weight[i][j] else 0L } }
        val inf = Long.MAX_VALUE / 4
        val u = LongArray(k + 1)
        val v = LongArray(k + 1)
        val p = IntArray(k + 1)        // p[j] = 열 j 에 배정된 행(1부터, 0 = 없음)
        val way = IntArray(k + 1)
        for (i in 1..k) {
            p[0] = i
            var j0 = 0
            val minv = LongArray(k + 1) { inf }
            val used = BooleanArray(k + 1)
            do {
                used[j0] = true
                val i0 = p[j0]
                var delta = inf
                var j1 = 0
                for (j in 1..k) {
                    if (!used[j]) {
                        val cur = cost[i0 - 1][j - 1] - u[i0] - v[j]
                        if (cur < minv[j]) {
                            minv[j] = cur
                            way[j] = j0
                        }
                        if (minv[j] < delta) {
                            delta = minv[j]
                            j1 = j
                        }
                    }
                }
                for (j in 0..k) {
                    if (used[j]) {
                        u[p[j]] += delta
                        v[j] -= delta
                    } else {
                        minv[j] -= delta
                    }
                }
                j0 = j1
            } while (p[j0] != 0)
            do {
                val j1 = way[j0]
                p[j0] = p[j1]
                j0 = j1
            } while (j0 != 0)
        }
        for (j in 1..k) {
            val row = p[j] - 1
            if (row in 0 until n && j - 1 < m) {
                out[row] = j - 1
            }
        }
        return out
    }
}
