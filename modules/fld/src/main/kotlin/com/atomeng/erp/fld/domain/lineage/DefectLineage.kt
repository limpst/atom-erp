package com.atomeng.erp.fld.domain.lineage

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID

/**
 * 결함 계보(defect lineage) — 같은 균열을 점검 회차마다 이어 진행을 본다(설계 05 Step 12 "이전 회차 결함 매칭 · 승계 상태",
 * 보고서 "진행성 판단" 근거). 순수 도메인: 후보 점수 · 승계 상태 추천 · 연결 이벤트 → 프로젝션 · 계보 사슬 · 진행 속도.
 *
 * ⚠️ 점수 가중치 · 임계값(0.80 / 0.55) · 진행 판정 기준은 05-IMPL 초기안 값을 옮긴 **예시**다. 05 FSD 원문과 현업 확인 뒤
 * 바꾼다(바꾸면 golden 시험도 같이). 매칭 결과는 언제나 제안이고, 연결은 사람이 확정한다.
 */
class DefectLineage private constructor() {

    /** 계보 비교에 쓰는 결함 1건(회차 · 관측일 · 위치 · 측정값) */
    @JvmRecord
    data class Point(
        val defectId: UUID,
        val roundId: UUID,
        val observedOn: LocalDate,
        val typeCode: String,
        val locationNodeId: UUID?,
        val floorCode: String?,
        val memberType: String?,
        val u: Double?,
        val v: Double?,
        val widthMm: BigDecimal?,
        val lengthM: BigDecimal?,
    )

    /** 후보 1건: 총점 = 위치 0.5 + 도면 좌표 0.3 + 크기 0.2 */
    @JvmRecord
    data class Candidate(
        val defectId: UUID,
        val score: BigDecimal,
        val level: String,
        val location: BigDecimal,
        val geometry: BigDecimal,
        val size: BigDecimal,
        val suggestedSuccession: String,
    )

    /** 연결 이벤트(append-only 원천). type = LINKED · UNLINKED */
    @JvmRecord
    data class Event(
        val seq: Long,
        val type: String,
        val prevDefectId: UUID,
        val nextDefectId: UUID,
        val succession: String?,
        val score: BigDecimal?,
        val actorId: UUID,
        val at: Instant,
    )

    /** 프로젝션 행(이전 결함 → 다음 결함 1:1) */
    @JvmRecord
    data class Link(
        val prevDefectId: UUID,
        val nextDefectId: UUID,
        val succession: String,
        val score: BigDecimal?,
        val linkedSeq: Long,
        val linkedBy: UUID,
        val linkedAt: Instant,
    )

    /** 진행 속도(연 단위 환산). 값이 2개 미만이거나 기간이 0일이면 null */
    @JvmRecord
    data class Rates(val widthMmPerYear: BigDecimal?, val lengthMmPerYear: BigDecimal?, val days: Long)

    /** 회차 사이 최적 매칭의 짝 1건(이전 결함 → 다음 결함, 점수 · 근거 · 추천 승계 상태) */
    @JvmRecord
    data class Match(val prevDefectId: UUID, val nextDefectId: UUID, val candidate: Candidate)

    /**
     * 회차 사이 1:1 최적 매칭 결과. pairs = 다음 결함 id 순, unmatchedNext = 짝 없는 다음 결함(신규 후보),
     * unmatchedPrev = 짝 없는 이전 결함(이번에 못 찾은 결함 — 확인 대상), totalScore = 짝 점수 합
     */
    @JvmRecord
    data class Matching(
        val pairs: List<Match>,
        val unmatchedNext: List<UUID>,
        val unmatchedPrev: List<UUID>,
        val totalScore: BigDecimal,
    )

    companion object {
        /** 승계 상태(⚠️ 05 FSD 5종 원문 확인 전 — 신규 NEW 는 연결이 없는 상태라 여기 없다) */
        @JvmField
        val SUCCESSIONS: Set<String> = linkedSetOf("PROGRESSED", "UNCHANGED", "REPAIRED", "RECURRED")

        /** ⚠️ 예시: 자동 확정 후보(강) · 후보 하한 · 목록 하한 */
        @JvmField val STRONG: BigDecimal = BigDecimal("0.800")
        @JvmField val CANDIDATE: BigDecimal = BigDecimal("0.550")
        @JvmField val LIST_FLOOR: BigDecimal = BigDecimal("0.300")

        /** ⚠️ 예시: 같은 균열로 볼 도면 좌표 거리 상한(정규화 0~1) */
        const val MAX_DISTANCE: Double = 0.25

        /** ⚠️ 예시: "진전" 추천 · 진행성 판정 기준 */
        @JvmField val PROGRESS_WIDTH_DELTA_MM: BigDecimal = BigDecimal("0.05")
        @JvmField val PROGRESS_LENGTH_GROWTH: BigDecimal = BigDecimal("0.10")
        @JvmField val PROGRESSIVE_WIDTH_MM_PER_YEAR: BigDecimal = BigDecimal("0.050")
        @JvmField val PROGRESSIVE_LENGTH_MM_PER_YEAR: BigDecimal = BigDecimal("100.000")

        private val DAYS_PER_YEAR = BigDecimal("365.25")
        private val THOUSAND = BigDecimal(1000)

        private fun s3(d: Double): BigDecimal = BigDecimal.valueOf(d).setScale(3, RoundingMode.HALF_UP)

        /** 위치 점수: 같은 부재 노드 1.0 · 같은 층 + 같은 부재 유형 0.6 · 같은 층 0.3 · 그 밖 0 */
        @JvmStatic
        fun locationScore(prev: Point, next: Point): Double = when {
            prev.locationNodeId != null && prev.locationNodeId == next.locationNodeId -> 1.0
            prev.floorCode != null && prev.floorCode == next.floorCode &&
                prev.memberType != null && prev.memberType == next.memberType -> 0.6
            prev.floorCode != null && prev.floorCode == next.floorCode -> 0.3
            else -> 0.0
        }

        /** 도면 좌표 점수: 중심 거리 0 → 1, [MAX_DISTANCE] 이상 → 0. 좌표가 없으면 0.5(판단 보류) */
        @JvmStatic
        fun geometryScore(prev: Point, next: Point): Double {
            if (prev.u == null || prev.v == null || next.u == null || next.v == null) {
                return 0.5
            }
            val d = Math.hypot(prev.u - next.u, prev.v - next.v)
            return Math.max(0.0, 1.0 - d / MAX_DISTANCE)
        }

        /** 크기 점수: 균열폭(없으면 길이) 상대 차이 1 - |a-b|/max(a,b). 값이 없으면 0.5 */
        @JvmStatic
        fun sizeScore(prev: Point, next: Point): Double {
            val a = prev.widthMm ?: prev.lengthM
            val b = (if (prev.widthMm != null) next.widthMm else next.lengthM)
            if (a == null || b == null) {
                return 0.5
            }
            val x = a.toDouble()
            val y = b.toDouble()
            val m = Math.max(x, y)
            return if (m <= 0.0) 1.0 else 1.0 - Math.min(1.0, Math.abs(x - y) / m)
        }

        @JvmStatic
        fun score(prev: Point, next: Point): Candidate {
            val loc = locationScore(prev, next)
            val geo = geometryScore(prev, next)
            val size = sizeScore(prev, next)
            val total = s3(0.5 * loc + 0.3 * geo + 0.2 * size)
            val level = when {
                total >= STRONG -> "STRONG"
                total >= CANDIDATE -> "CANDIDATE"
                else -> "WEAK"
            }
            return Candidate(prev.defectId, total, level, s3(loc), s3(geo), s3(size), suggestSuccession(prev, next))
        }

        /**
         * 후보 목록: 다음 결함보다 **먼저 관측된 다른 회차**의 같은 유형 결함만, 점수 [LIST_FLOOR] 이상, 점수 내림차순 · 같으면 관측일
         * 최근 · id 순(결정론), 최대 [limit] 건.
         */
        @JvmStatic
        fun candidates(next: Point, earlier: List<Point>, limit: Int): List<Candidate> {
            val byId = earlier.associateBy { it.defectId }
            return earlier.asSequence()
                .filter { comparable(it, next) }
                .map { score(it, next) }
                .filter { it.score >= LIST_FLOOR }
                .sortedWith(compareByDescending<Candidate> { it.score }
                    .thenByDescending { byId.getValue(it.defectId).observedOn }
                    .thenBy { it.defectId.toString() })
                .take(limit)
                .toList()
        }

        /** 계보로 이을 수 있는 짝인가: 다른 회차 · 이전 결함이 먼저 관측 · 같은 유형 */
        @JvmStatic
        fun comparable(prev: Point, next: Point): Boolean =
            prev.roundId != next.roundId && prev.observedOn.isBefore(next.observedOn) && prev.typeCode == next.typeCode

        /**
         * 회차 사이 1:1 최적 매칭(TC-FLD-010, 05_FLD P4-4). 이을 수 있는 짝([comparable]) 가운데 점수가 [minScore] 이상인 짝만
         * 자격이 있고, 자격 있는 짝의 **점수 합이 가장 큰** 1:1 짝을 Hungarian(Kuhn–Munkres)으로 고른다. 자격 없는 짝은 연결하지
         * 않는다(다음 결함은 신규 후보, 이전 결함은 확인 대상). 점수 높은 짝부터 고르는 탐욕 방식은 1순위 짝을 뺏긴 결함이
         * 짝을 잃을 수 있어 쓰지 않는다. 입력 순서와 무관하게 결정론(id 순 정렬 뒤 계산). 결과는 제안이고 연결은 사람이 확정한다.
         */
        @JvmStatic
        @JvmOverloads
        fun matchRounds(prev: List<Point>, next: List<Point>, minScore: BigDecimal = CANDIDATE): Matching {
            val ps = prev.distinctBy { it.defectId }.sortedBy { it.defectId.toString() }
            val ns = next.distinctBy { it.defectId }.sortedBy { it.defectId.toString() }
            val scored = Array(ns.size) { arrayOfNulls<Candidate>(ps.size) }
            val weight = Array(ns.size) { LongArray(ps.size) }
            for ((i, n) in ns.withIndex()) {
                for ((j, p) in ps.withIndex()) {
                    if (p.defectId == n.defectId || !comparable(p, n)) {
                        continue
                    }
                    val c = score(p, n)
                    if (c.score >= minScore && c.score.signum() > 0) {
                        scored[i][j] = c
                        weight[i][j] = c.score.movePointRight(3).longValueExact()   // 천분율 정수 — 부동소수 오차 없음
                    }
                }
            }
            val assign = LineageAssignment.maximize(weight)
            val pairs = mutableListOf<Match>()
            val usedPrev = BooleanArray(ps.size)
            var total = BigDecimal.ZERO.setScale(3)
            for ((i, j) in assign.withIndex()) {
                val c = if (j >= 0) scored[i][j] else null
                if (c != null) {
                    pairs.add(Match(ps[j].defectId, ns[i].defectId, c))
                    usedPrev[j] = true
                    total = total.add(c.score)
                }
            }
            val matchedNext = pairs.map { it.nextDefectId }.toSet()
            return Matching(
                pairs.toList(),
                ns.map { it.defectId }.filter { !matchedNext.contains(it) },
                ps.indices.filter { !usedPrev[it] }.map { ps[it].defectId },
                total,
            )
        }

        /** 승계 상태 추천: 폭 +0.05mm 이상 또는 길이 +10% 이상 → PROGRESSED, 그 밖 UNCHANGED (보수 · 재발은 사람이 고른다) */
        @JvmStatic
        fun suggestSuccession(prev: Point, next: Point): String {
            if (prev.widthMm != null && next.widthMm != null &&
                next.widthMm.subtract(prev.widthMm) >= PROGRESS_WIDTH_DELTA_MM
            ) {
                return "PROGRESSED"
            }
            if (prev.lengthM != null && next.lengthM != null && prev.lengthM.signum() > 0 &&
                next.lengthM.subtract(prev.lengthM).divide(prev.lengthM, 6, RoundingMode.HALF_UP) >= PROGRESS_LENGTH_GROWTH
            ) {
                return "PROGRESSED"
            }
            return "UNCHANGED"
        }

        /**
         * 이벤트 → 프로젝션(다음 결함 id → 연결). seq 순으로 적용: LINKED 는 같은 다음 결함 · 같은 이전 결함의 옛 연결을
         * 대신하고(승계 상태 바꾸기 포함), UNLINKED 는 그 짝이 지금 연결일 때만 지운다. 같은 이벤트 목록이면 언제나 같은 결과.
         */
        @JvmStatic
        fun project(events: List<Event>): Map<UUID, Link> {
            val out = mutableMapOf<UUID, Link>()
            for (e in events.sortedBy { it.seq }) {
                when (e.type) {
                    "LINKED" -> {
                        out.values.removeIf { it.prevDefectId == e.prevDefectId && it.nextDefectId != e.nextDefectId }
                        out[e.nextDefectId] = Link(e.prevDefectId, e.nextDefectId, e.succession ?: "UNCHANGED", e.score,
                            e.seq, e.actorId, e.at)
                    }
                    "UNLINKED" -> {
                        val cur = out[e.nextDefectId]
                        if (cur != null && cur.prevDefectId == e.prevDefectId) {
                            out.remove(e.nextDefectId)
                        }
                    }
                    else -> throw IllegalArgumentException("알 수 없는 계보 이벤트: " + e.type)
                }
            }
            return out
        }

        /** 기준 결함이 들어 있는 계보 사슬(가장 오래된 결함 → 최신 결함). 연결이 없으면 기준 결함 하나 */
        @JvmStatic
        fun chain(anchor: UUID, links: Collection<Link>): List<UUID> {
            val byNext = links.associateBy { it.nextDefectId }
            val byPrev = links.associateBy { it.prevDefectId }
            val seen = hashSetOf<UUID>()
            var root = anchor
            seen.add(root)
            while (true) {
                val p = byNext[root]?.prevDefectId ?: break
                if (!seen.add(p)) {
                    break   // 순환 방어(서비스가 관측일 순서로 막지만 프로젝션이 깨져도 멈춘다)
                }
                root = p
            }
            val out = mutableListOf<UUID>()
            val walked = hashSetOf<UUID>()
            var cur: UUID? = root
            while (cur != null && walked.add(cur)) {
                out.add(cur)
                cur = byPrev[cur]?.nextDefectId
            }
            return out
        }

        /** 두 관측 사이 진행 속도(mm/년). 길이는 m → mm 로 바꿔 같은 단위 */
        @JvmStatic
        fun rates(first: Point, last: Point): Rates {
            val days = ChronoUnit.DAYS.between(first.observedOn, last.observedOn)
            if (days <= 0) {
                return Rates(null, null, days)
            }
            return Rates(perYear(first.widthMm, last.widthMm, days),
                perYear(first.lengthM?.multiply(THOUSAND), last.lengthM?.multiply(THOUSAND), days), days)
        }

        /** 사슬 전체 속도: 폭 · 길이 각각 값이 있는 첫 관측 → 마지막 관측 */
        @JvmStatic
        fun overallRates(points: List<Point>): Rates {
            val w = points.filter { it.widthMm != null }
            val l = points.filter { it.lengthM != null }
            val wr = if (w.size >= 2) rates(w.first(), w.last()).widthMmPerYear else null
            val lr = if (l.size >= 2) rates(l.first(), l.last()).lengthMmPerYear else null
            val days = if (points.size >= 2) ChronoUnit.DAYS.between(points.first().observedOn, points.last().observedOn) else 0
            return Rates(wr, lr, days)
        }

        /**
         * 진행성 판단(보고서 근거 문구용): 관측 2회 미만 INSUFFICIENT · 마지막 연결이 보수 REPAIRED ·
         * 폭 ≥ 0.050mm/년 또는 길이 ≥ 100mm/년 PROGRESSING · 그 밖 STABLE (⚠️ 예시 기준)
         */
        @JvmStatic
        fun assess(points: List<Point>, lastSuccession: String?): String {
            if (points.size < 2) {
                return "INSUFFICIENT"
            }
            if ("REPAIRED" == lastSuccession) {
                return "REPAIRED"
            }
            val r = overallRates(points)
            if ((r.widthMmPerYear != null && r.widthMmPerYear >= PROGRESSIVE_WIDTH_MM_PER_YEAR) ||
                (r.lengthMmPerYear != null && r.lengthMmPerYear >= PROGRESSIVE_LENGTH_MM_PER_YEAR)
            ) {
                return "PROGRESSING"
            }
            if (r.widthMmPerYear == null && r.lengthMmPerYear == null) {
                return "INSUFFICIENT"
            }
            return "STABLE"
        }

        private fun perYear(a: BigDecimal?, b: BigDecimal?, days: Long): BigDecimal? {
            if (a == null || b == null) {
                return null
            }
            return b.subtract(a).multiply(DAYS_PER_YEAR).divide(BigDecimal.valueOf(days), 3, RoundingMode.HALF_UP)
        }
    }
}
