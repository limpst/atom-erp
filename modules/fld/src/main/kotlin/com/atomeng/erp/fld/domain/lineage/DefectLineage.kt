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
 * 기준값 출처(docs/DEFECT_LINEAGE_RULES.md, 확인일 2026-12-03):
 *  - 승계 상태 5종 · 임계값 0.80 / 0.55 · "진전" 추천 기준(폭 +0.05mm · 길이 +10 %) = 05 FSD BR-FLD-005 · A6.2 · B7.4 원문과 같다.
 *  - ⚠️ 점수 가중치는 설계와 다름(05 FSD B7.4 4항: 거리 0.40 · 부재 0.25 · 형상 0.20 · 방향 0.15) — 설계 4항의 입력(인접 부재 ·
 *    Fréchet 유사도 변환 · 주방향 · 시트 실제 대각선)이 설계 · 데이터에 없어 지금 3항을 유지한다. 사람 결정.
 *  - ⚠️ 연 단위 진행성 판단(폭 0.050mm/년 · 길이 100mm/년)은 설계 · 세부지침 원문에서 찾지 못했다(미확인).
 * 매칭 결과는 언제나 제안이고, 연결 · 승계 상태는 사람이 확정한다. 최종 확인은 사람이 한다.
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

    /**
     * 다음 결함이 없는 승계 상태(carry) 이벤트(append-only 원천). type = SET · CLEARED.
     * roundId = 이번 회차(이전 결함을 확인한 회차), status = REPAIRED · DISAPPEARED · INACCESSIBLE (CLEARED 는 null)
     */
    @JvmRecord
    data class CarryEvent(
        val seq: Long,
        val type: String,
        val roundId: UUID,
        val prevDefectId: UUID,
        val status: String?,
        val reason: String?,
        val actorId: UUID,
        val at: Instant,
    )

    /** carry 프로젝션 행 — (이번 회차, 이전 결함) 하나에 상태 하나 */
    @JvmRecord
    data class Carry(
        val roundId: UUID,
        val prevDefectId: UUID,
        val status: String,
        val reason: String?,
        val setSeq: Long,
        val setBy: UUID,
        val setAt: Instant,
    )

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

    /** 회차 1개 — 기준일(시작일 → 없으면 생성일 KST) · 생성 시각. 직전 회차 고르기([previousRound])에 쓴다 */
    @JvmRecord
    data class RoundRef(val roundId: UUID, val on: LocalDate, val createdAt: Instant)

    /**
     * 오래된 미해결 결함 1건([staleOpen]) — 직전 회차보다 오래된 회차의 결함, 마지막 carry([lastCarry], INACCESSIBLE) ·
     * 이번 회차 carry([currentCarry], 없으면 null = 다시 지정 대기)
     */
    @JvmRecord
    data class StaleOpen(val defectId: UUID, val lastCarry: Carry, val currentCarry: Carry?)

    companion object {
        /**
         * 승계 상태 5종 — 05 FSD BR-FLD-005 원문 "{PROGRESSED, UNCHANGED, REPAIRED, DISAPPEARED, INACCESSIBLE}"(확인 2026-12-03).
         * 신규(NEW)는 이전 결함이 없는 다음 결함이라 여기 없다.
         */
        @JvmField
        val SUCCESSIONS: Set<String> = linkedSetOf("PROGRESSED", "UNCHANGED", "REPAIRED", "DISAPPEARED", "INACCESSIBLE")

        /** 이전 결함 → 다음 결함 연결(link)에 쓰는 상태: 진전 · 동일 · 보수(보수 뒤 다시 관측) */
        @JvmField
        val LINK_SUCCESSIONS: Set<String> = linkedSetOf("PROGRESSED", "UNCHANGED", "REPAIRED")

        /** 다음 결함이 없는 상태(carry, 회차 단위): 보수되어 없음 · 미발견 · 접근 불가 */
        @JvmField
        val CARRY_STATUSES: Set<String> = linkedSetOf("REPAIRED", "DISAPPEARED", "INACCESSIBLE")

        /** 사유(5자 이상)가 꼭 필요한 carry 상태 — A6.2 "접근 불가(사유)" */
        @JvmField
        val CARRY_REASON_REQUIRED: Set<String> = setOf("INACCESSIBLE")

        /** 옛 값(V0061 의 RECURRED, 설계 5종 밖) — 기존 이벤트 읽기에만 쓰고 새로 쓰지 않는다 */
        @JvmField
        val LEGACY_SUCCESSIONS: Set<String> = setOf("RECURRED")

        /** 사유 최소 길이(해제 · 접근 불가 · carry 해제) */
        const val MIN_REASON = 5

        /** 05 FSD B7.4 원문: s ≥ 0.80 자동 제안(높음) · 0.55–0.80 확인 필요 · 미만 신규 계보. 목록 하한 0.300 은 화면용(설계 밖) */
        @JvmField val STRONG: BigDecimal = BigDecimal("0.800")
        @JvmField val CANDIDATE: BigDecimal = BigDecimal("0.550")
        @JvmField val LIST_FLOOR: BigDecimal = BigDecimal("0.300")

        /** ⚠️ 설계와 다름: 같은 균열로 볼 도면 좌표 거리 상한(정규화 0~1). 설계는 후보 거리 ≤ 시트 대각선 5 % · σ = 1.5 % */
        const val MAX_DISTANCE: Double = 0.25

        /** 05 FSD B7.4 원문: Δwidth ≥ 0.05mm 또는 Δlength ≥ 10 % → PROGRESSED 제안 */
        @JvmField val PROGRESS_WIDTH_DELTA_MM: BigDecimal = BigDecimal("0.05")
        @JvmField val PROGRESS_LENGTH_GROWTH: BigDecimal = BigDecimal("0.10")

        /** ⚠️ 미확인: 연 단위 진행성 판단 기준 — 05 FSD · 세부지침 원문에서 값을 찾지 못했다(05-IMPL 초기안 값) */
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

        /** 승계 상태 추천: 폭 +0.05mm 이상 또는 길이 +10% 이상 → PROGRESSED, 그 밖 UNCHANGED (보수는 사람이 고른다) */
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

        /**
         * carry 이벤트 → 프로젝션((회차, 이전 결함) → 상태). seq 순으로 적용: SET 은 같은 키의 옛 상태를 대신하고(정정),
         * CLEARED 는 지운다. 같은 이벤트 목록이면 언제나 같은 결과.
         */
        @JvmStatic
        fun projectCarry(events: List<CarryEvent>): Map<Pair<UUID, UUID>, Carry> {
            val out = linkedMapOf<Pair<UUID, UUID>, Carry>()
            for (e in events.sortedBy { it.seq }) {
                val key = Pair(e.roundId, e.prevDefectId)
                when (e.type) {
                    "SET" -> out[key] = Carry(e.roundId, e.prevDefectId,
                        e.status ?: throw IllegalArgumentException("SET 에는 상태가 필요합니다: seq " + e.seq),
                        e.reason, e.seq, e.actorId, e.at)
                    "CLEARED" -> out.remove(key)
                    else -> throw IllegalArgumentException("알 수 없는 carry 이벤트: " + e.type)
                }
            }
            return out
        }

        /**
         * 직전 회차(구역 잠금 검증 TC-FLD-011 · 회차 매칭 기본 이전 회차) — 같은 시설물의 다른 회차 중 기준일이 [me] 보다
         * 이른 것 가운데 가장 늦은 것. 기준일이 같으면 늦게 만든 회차. 기준일이 같거나 늦은 회차는 이전 회차가 아니다
         * (carry 는 "이 회차 전에 관측된 결함" 만 받으므로). 없으면 null.
         */
        @JvmStatic
        fun previousRound(me: RoundRef, others: Collection<RoundRef>): UUID? = others
            .filter { it.roundId != me.roundId && it.on.isBefore(me.on) }
            .maxWithOrNull(compareBy<RoundRef> { it.on }.thenBy { it.createdAt }.thenBy { it.roundId.toString() })
            ?.roundId

        /**
         * 이번 회차에서 승계 상태가 아직 없는 이전 결함(05 FSD B7.4 5) "carry_status 지정 대기", TC-FLD-011 "미지정 승계 0").
         * [prev] = 직전 회차 결함(삭제 제외)의 점 목록. 다음 결함으로 이미 이어졌거나([linkedPrev]) 이번 회차 carry 가 있으면([carried])
         * 지정된 것이다. 이번 회차 기준일([roundOn]) 이후에 관측된 결함은 carry 를 받을 수 없어 뺀다(서비스 setCarry 규칙과 같다).
         * 결과는 id 문자열 순(결정론).
         */
        @JvmStatic
        fun pendingCarry(prev: Collection<Point>, roundOn: LocalDate, linkedPrev: Set<UUID>, carried: Set<UUID>): List<UUID> =
            prev.asSequence()
                .filter { it.observedOn.isBefore(roundOn) && !linkedPrev.contains(it.defectId) && !carried.contains(it.defectId) }
                .map { it.defectId }
                .distinct()
                .sortedBy { it.toString() }
                .toList()

        /** 회차 순서 — 기준일 · 생성 시각 · id (직전 회차 고르기와 같은 순서) */
        private val ROUND_ORDER: Comparator<RoundRef> =
            compareBy<RoundRef> { it.on }.thenBy { it.createdAt }.thenBy { it.roundId.toString() }

        /**
         * 오래된 미해결 결함(사용자 결정 2026-12-04, docs/DEFECT_LINEAGE_RULES.md) — 직전 회차보다 오래된 회차([me] 기준일보다 이른 회차 중
         * [previousRoundId] 가 아닌 것)의 결함 가운데, [me] 전 회차들의 carry 중 가장 늦은 것이 INACCESSIBLE(접근 불가)이고 그 뒤
         * 다음 결함으로 이어지지도([linkedPrev]) 보수 · 미발견 carry 로 해소되지도 않은 것. 이번 회차 carry([me] 회차)는 해소 판단에
         * 쓰지 않고 결과의 [StaleOpen.currentCarry] 로 돌려준다(null 이면 이번 회차에서 다시 지정 대기 — 잠금이 센다).
         * [points] = 같은 시설물 결함(삭제 제외). 이번 회차 기준일 이후에 관측된 결함은 뺀다(carry 규칙과 같다). 결과는 id 문자열 순.
         */
        @JvmStatic
        fun staleOpen(me: RoundRef, previousRoundId: UUID?, rounds: Collection<RoundRef>, points: Collection<Point>,
                      linkedPrev: Set<UUID>, carries: Collection<Carry>): List<StaleOpen> {
            if (previousRoundId == null) {
                return listOf()
            }
            val before = rounds.filter { it.roundId != me.roundId && it.on.isBefore(me.on) }.associateBy { it.roundId }
            val older = before.keys - previousRoundId
            val byDefect = carries.groupBy { it.prevDefectId }
            return points.asSequence()
                .filter { older.contains(it.roundId) && it.observedOn.isBefore(me.on) && !linkedPrev.contains(it.defectId) }
                .mapNotNull { p ->
                    val mine = byDefect[p.defectId] ?: return@mapNotNull null
                    val last = mine.filter { before.containsKey(it.roundId) }
                        .maxWithOrNull(compareBy<Carry, RoundRef>(ROUND_ORDER) { before.getValue(it.roundId) }.thenBy { it.setSeq })
                    if (last == null || "INACCESSIBLE" != last.status) null
                    else StaleOpen(p.defectId, last, mine.firstOrNull { it.roundId == me.roundId })
                }
                .distinctBy { it.defectId }
                .sortedBy { it.defectId.toString() }
                .toList()
        }

        /**
         * 새로 쓰는 승계 상태 검사. 연결(link)이면 [LINK_SUCCESSIONS], carry 면 [CARRY_STATUSES] 만 받는다.
         * 문제가 없으면 null, 있으면 사람이 읽을 이유(옛 값 RECURRED · 다른 쪽 상태 · 사유 누락).
         */
        @JvmStatic
        fun rejectReason(status: String?, forCarry: Boolean, reason: String?): String? {
            if (status == null || status.isEmpty()) {
                return "승계 상태가 필요합니다"
            }
            if (LEGACY_SUCCESSIONS.contains(status)) {
                return "$status 는 설계 5종(" + SUCCESSIONS + ") 밖의 옛 값이라 새로 쓸 수 없습니다"
            }
            if (!SUCCESSIONS.contains(status)) {
                return "승계 상태는 " + SUCCESSIONS + " 중 하나"
            }
            if (forCarry && !CARRY_STATUSES.contains(status)) {
                return "$status 는 다음 결함과 잇는 상태입니다 — 결함 연결(POST /defects/{id}/lineage)을 쓰세요"
            }
            if (!forCarry && !LINK_SUCCESSIONS.contains(status)) {
                return "$status 는 다음 결함이 없는 상태입니다 — 회차 carry(POST /rounds/{roundId}/lineage/carry)를 쓰세요"
            }
            if (forCarry && CARRY_REASON_REQUIRED.contains(status) && (reason?.length ?: 0) < MIN_REASON) {
                return "$status 는 사유(" + MIN_REASON + "자 이상)가 필요합니다"
            }
            return null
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
         * 폭 ≥ 0.050mm/년 또는 길이 ≥ 100mm/년 PROGRESSING · 그 밖 STABLE (⚠️ 미확인 기준 — 판단은 책임기술자)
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
