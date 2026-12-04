@file:Suppress("PLATFORM_CLASS_MAPPED_TO_KOTLIN") // java.util.List.of/copyOf — Java 와 같은 불변 · null 거부 의미 유지

package com.atomeng.erp.dem.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.TreeMap
import java.util.UUID

/**
 * 인접건축물 사전/사후 결함 매칭 (설계 10 B7.2, FR-DEM-018, TC-DEM-011) — 순수 도메인.
 * 1. 결함을 (건물, 층, 벽체/부재) 그룹으로 묶는다
 * 2. 그룹 안에서 도면 좌표 거리 ≤ maxDistance 이고 결함 유형이 같으면 후보 쌍
 * 3. 후보 쌍을 헝가리안 알고리즘으로 1:1 최적 매칭(비용 = 거리)
 * 4. 매칭 쌍: 균열폭 증가 ≥ widthGrowthMm 또는 길이 증가율 ≥ lengthGrowthPct → PROGRESSED, 아니면 SAME
 * 5. 미매칭 사후 결함 = NEW, 미매칭 사전 결함 = REPAIRED_OR_UNCONFIRMED
 *
 * 결과는 입력 순서와 무관하게 결정적(그룹 · 결함번호 정렬)이다.
 */
class AdjacentMatcher private constructor() {

    enum class Kind { SAME, PROGRESSED, NEW, REPAIRED_OR_UNCONFIRMED }

    /** 결함 1건(좌표 m, 균열폭 mm, 길이 mm) */
    @JvmRecord
    data class Defect(val id: UUID?, val defectNo: String?, val building: String?, val floor: String?,
                      val memberRef: String?, val type: String?, val x: BigDecimal?, val y: BigDecimal?,
                      val crackWidthMm: BigDecimal?, val lengthMm: BigDecimal?) {
        internal fun groupKey(): String = "$building|$floor|$memberRef"
    }

    @JvmRecord
    data class Thresholds(val maxDistanceM: BigDecimal?, val widthGrowthMm: BigDecimal?,
                          val lengthGrowthPct: BigDecimal?)

    @JvmRecord
    data class Row(val kind: Kind?, val group: String?, val preId: UUID?, val preNo: String?, val postId: UUID?,
                   val postNo: String?, val distanceM: BigDecimal?, val widthDeltaMm: BigDecimal?,
                   val lengthGrowthPct: BigDecimal?)

    @JvmRecord
    data class Result(val rows: List<Row>?, val summary: Map<Kind, Int>?)

    /** 정방 비용 행렬 최소 비용 완전 매칭(헝가리안, O(n³), 포텐셜 방식) */
    internal class Hungarian private constructor() {
        companion object {
            /** @return 행 i 에 배정된 열 */
            @JvmStatic
            fun solve(a: Array<DoubleArray>): IntArray {
                val n = a.size
                val u = DoubleArray(n + 1)
                val v = DoubleArray(n + 1)
                val p = IntArray(n + 1)
                val way = IntArray(n + 1)
                for (i in 1..n) {
                    p[0] = i
                    var j0 = 0
                    val minv = DoubleArray(n + 1)
                    val used = BooleanArray(n + 1)
                    java.util.Arrays.fill(minv, Double.POSITIVE_INFINITY)
                    do {
                        used[j0] = true
                        val i0 = p[j0]
                        var j1 = 0
                        var delta = Double.POSITIVE_INFINITY
                        for (j in 1..n) {
                            if (!used[j]) {
                                val cur = a[i0 - 1][j - 1] - u[i0] - v[j]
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
                        for (j in 0..n) {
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
                val colOfRow = IntArray(n)
                java.util.Arrays.fill(colOfRow, -1)
                for (j in 1..n) {
                    if (p[j] != 0) {
                        colOfRow[p[j] - 1] = j - 1
                    }
                }
                return colOfRow
            }
        }
    }

    companion object {
        private const val BIG = 1e9

        @JvmStatic
        fun compare(pre: List<Defect>, post: List<Defect>, t: Thresholds): Result {
            val preByGroup = group(pre)
            val postByGroup = group(post)
            val keys = TreeMap<String, Boolean>()
            preByGroup.keys.forEach { k -> keys[k] = true }
            postByGroup.keys.forEach { k -> keys[k] = true }
            val rows = mutableListOf<Row>()
            for (g in keys.keys) {
                rows.addAll(matchGroup(g, preByGroup.getOrDefault(g, java.util.List.of()),
                    postByGroup.getOrDefault(g, java.util.List.of()), t))
            }
            val summary = mutableMapOf<Kind, Int>()
            for (k in Kind.entries) {
                summary[k] = 0
            }
            rows.forEach { r -> summary.merge(r.kind!!, 1) { x, y -> x + y } }
            return Result(java.util.List.copyOf(rows), summary)
        }

        private fun group(ds: List<Defect>): Map<String, MutableList<Defect>> {
            val m: MutableMap<String, MutableList<Defect>> = TreeMap()
            for (d in ds) {
                m.computeIfAbsent(d.groupKey()) { mutableListOf() }.add(d)
            }
            m.values.forEach { l -> l.sortWith(Comparator.comparing { x: Defect -> x.defectNo!! }) }
            return m
        }

        private fun matchGroup(g: String, pre: List<Defect>, post: List<Defect>, t: Thresholds): List<Row> {
            val n = pre.size
            val m = post.size
            val k = Math.max(n, m)
            val assign = IntArray(n)
            java.util.Arrays.fill(assign, -1)
            if (n > 0 && m > 0) {
                val cost = Array(k) { DoubleArray(k) }
                for (i in 0 until k) {
                    for (j in 0 until k) {
                        cost[i][j] = if (i < n && j < m) cost(pre[i], post[j], t) else BIG
                    }
                }
                val colOfRow = Hungarian.solve(cost)
                for (i in 0 until n) {
                    val j = colOfRow[i]
                    if (j >= 0 && j < m && cost[i][j] < BIG) {
                        assign[i] = j
                    }
                }
            }
            val rows = mutableListOf<Row>()
            val postMatched = BooleanArray(m)
            for (i in 0 until n) {
                val a = pre[i]
                if (assign[i] < 0) {
                    rows.add(Row(Kind.REPAIRED_OR_UNCONFIRMED, g, a.id, a.defectNo, null, null, null, null, null))
                    continue
                }
                val b = post[assign[i]]
                postMatched[assign[i]] = true
                val dist = BigDecimal.valueOf(distance(a, b)).setScale(3, RoundingMode.HALF_UP)
                val widthDelta = if (a.crackWidthMm != null && b.crackWidthMm != null)
                    b.crackWidthMm.subtract(a.crackWidthMm) else null
                val lengthPct = if (a.lengthMm != null && b.lengthMm != null && a.lengthMm.signum() > 0)
                    b.lengthMm.subtract(a.lengthMm).multiply(BigDecimal.valueOf(100))
                        .divide(a.lengthMm, 2, RoundingMode.HALF_UP)
                else null
                val progressed = (widthDelta != null && widthDelta.compareTo(t.widthGrowthMm!!) >= 0) ||
                    (lengthPct != null && lengthPct.compareTo(t.lengthGrowthPct!!) >= 0)
                rows.add(Row(if (progressed) Kind.PROGRESSED else Kind.SAME, g, a.id, a.defectNo, b.id, b.defectNo,
                    dist, widthDelta, lengthPct))
            }
            for (j in 0 until m) {
                if (!postMatched[j]) {
                    val b = post[j]
                    rows.add(Row(Kind.NEW, g, null, null, b.id, b.defectNo, null, null, null))
                }
            }
            return rows
        }

        /** 후보 아님 = BIG. 같은 유형 + 거리 ≤ 임계 → 비용 = 거리 */
        @JvmStatic
        internal fun cost(a: Defect, b: Defect, t: Thresholds): Double {
            if (a.type!! != b.type) {
                return BIG
            }
            val d = distance(a, b)
            return if (d <= t.maxDistanceM!!.toDouble() + 1e-9) d else BIG
        }

        @JvmStatic
        internal fun distance(a: Defect, b: Defect): Double =
            Math.hypot(a.x!!.toDouble() - b.x!!.toDouble(), a.y!!.toDouble() - b.y!!.toDouble())
    }
}
