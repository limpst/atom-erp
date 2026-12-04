package com.atomeng.erp.fld

import com.atomeng.erp.fld.domain.lineage.DefectLineage
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/** 결함 계보 순수 도메인 — 후보 점수 · 승계 상태 추천 · 이벤트 → 프로젝션(순서 결정론) · 사슬 · 진행 속도(mm/년). 합성 값만. */
class DefectLineageTest {

    private val r1 = UUID.fromString("00000000-0000-7000-8000-0000000000a1")
    private val r2 = UUID.fromString("00000000-0000-7000-8000-0000000000a2")
    private val r3 = UUID.fromString("00000000-0000-7000-8000-0000000000a3")
    private val node = UUID.fromString("00000000-0000-7000-8000-0000000000c1")
    private val other = UUID.fromString("00000000-0000-7000-8000-0000000000c2")

    private fun p(id: Int, round: UUID, on: String, node: UUID?, u: Double?, v: Double?, w: String?, l: String?,
                  type: String = "CRK", floor: String? = "1F", member: String? = "COL") =
        DefectLineage.Point(UUID.fromString("00000000-0000-7000-8000-%012x".format(id)), round, LocalDate.parse(on), type,
            node, floor, member, u, v, w?.let { BigDecimal(it) }, l?.let { BigDecimal(it) })

    @Test
    @DisplayName("후보 점수: 같은 부재 · 가까운 좌표 · 비슷한 폭 → STRONG, 다른 부재 같은 층 → 낮은 점수, 나중 관측 · 같은 회차 · 다른 유형은 제외")
    fun candidateScoring() {
        val next = p(10, r3, "2026-11-20", node, 0.42, 0.33, "0.40", "1.40")
        val same = p(1, r2, "2025-11-10", node, 0.41, 0.33, "0.30", "1.20")
        val near = p(2, r2, "2025-11-10", other, 0.60, 0.70, "0.30", "1.20")
        val later = p(3, r3, "2026-11-20", node, 0.42, 0.33, "0.40", "1.40")
        val leak = p(4, r1, "2024-11-05", node, 0.42, 0.33, null, null, type = "LEK")
        val list = DefectLineage.candidates(next, listOf(near, same, later, leak), 10)
        assertThat(list.map { it.defectId }).containsExactly(same.defectId, near.defectId)
        val top = list[0]
        // 위치 1.0 · 좌표 거리 0.01 → 0.96 · 크기 1-0.1/0.4 = 0.75 → 0.5 + 0.288 + 0.15 = 0.938
        assertThat(top.score).isEqualByComparingTo("0.938")
        assertThat(top.level).isEqualTo("STRONG")
        assertThat(top.suggestedSuccession).isEqualTo("PROGRESSED")   // 폭 +0.10mm
        // 같은 층 + 같은 부재 유형(0.6) · 좌표 거리 ≥ 0.25 → 0 · 크기 0.75 → 0.3 + 0 + 0.15 = 0.450
        assertThat(list[1].score).isEqualByComparingTo("0.450")
        assertThat(list[1].level).isEqualTo("WEAK")
    }

    @Test
    @DisplayName("값이 없으면 판단 보류 0.5 · 승계 상태: 길이 +10% 이상 PROGRESSED, 그 밖 UNCHANGED")
    fun neutralAndSuccession() {
        val a = p(1, r1, "2024-01-01", null, null, null, null, "1.00", floor = null, member = null)
        val b = p(2, r2, "2025-01-01", null, null, null, null, "1.09", floor = null, member = null)
        val c = p(3, r2, "2025-01-01", null, null, null, null, "1.10", floor = null, member = null)
        assertThat(DefectLineage.geometryScore(a, b)).isEqualTo(0.5)
        assertThat(DefectLineage.locationScore(a, b)).isEqualTo(0.0)
        assertThat(DefectLineage.suggestSuccession(a, b)).isEqualTo("UNCHANGED")
        assertThat(DefectLineage.suggestSuccession(a, c)).isEqualTo("PROGRESSED")
    }

    @Test
    @DisplayName("이벤트 → 프로젝션: 연결 · 승계 상태 정정 · 해제 · 재연결, 입력 순서를 섞어도 seq 순 결과가 같다")
    fun projectionIsDeterministic() {
        val a = UUID.randomUUID()
        val b = UUID.randomUUID()
        val c = UUID.randomUUID()
        val actor = UUID.randomUUID()
        val t = Instant.parse("2026-12-01T00:00:00Z")
        val ev = listOf(
            DefectLineage.Event(1, "LINKED", a, b, "UNCHANGED", BigDecimal("0.910"), actor, t),
            DefectLineage.Event(2, "LINKED", a, b, "PROGRESSED", null, actor, t),
            DefectLineage.Event(3, "LINKED", b, c, "PROGRESSED", null, actor, t),
            DefectLineage.Event(4, "UNLINKED", b, c, null, null, actor, t),
            DefectLineage.Event(5, "LINKED", b, c, "REPAIRED", null, actor, t),
        )
        val p1 = DefectLineage.project(ev)
        val p2 = DefectLineage.project(ev.reversed())
        assertThat(p1).isEqualTo(p2)
        assertThat(p1).hasSize(2)
        assertThat(p1[b]!!.succession).isEqualTo("PROGRESSED")
        assertThat(p1[b]!!.linkedSeq).isEqualTo(2L)
        assertThat(p1[c]!!.succession).isEqualTo("REPAIRED")
        // 해제만 하고 끝나면 연결 없음 · 다른 짝의 해제는 무시
        val p3 = DefectLineage.project(ev.take(4) + DefectLineage.Event(6, "UNLINKED", c, b, null, null, actor, t))
        assertThat(p3.keys).containsExactly(b)
        assertThatThrownBy { DefectLineage.project(listOf(DefectLineage.Event(1, "MERGED", a, b, null, null, actor, t))) }
            .isInstanceOf(IllegalArgumentException::class.java)
        // 사슬: 어느 결함에서 시작해도 오래된 순 a → b → c
        assertThat(DefectLineage.chain(c, p1.values)).containsExactly(a, b, c)
        assertThat(DefectLineage.chain(a, p1.values)).containsExactly(a, b, c)
        assertThat(DefectLineage.chain(UUID.randomUUID(), p1.values)).hasSize(1)
    }

    @Test
    @DisplayName("승계 상태 5종(05 FSD BR-FLD-005 원문) · 연결용 3종 · carry 3종 · 옛 값 RECURRED · 임계값 0.800 / 0.550 원문 값")
    fun successionFiveAndThresholds() {
        assertThat(DefectLineage.SUCCESSIONS)
            .containsExactly("PROGRESSED", "UNCHANGED", "REPAIRED", "DISAPPEARED", "INACCESSIBLE")
        assertThat(DefectLineage.LINK_SUCCESSIONS).containsExactly("PROGRESSED", "UNCHANGED", "REPAIRED")
        assertThat(DefectLineage.CARRY_STATUSES).containsExactly("REPAIRED", "DISAPPEARED", "INACCESSIBLE")
        assertThat(DefectLineage.LINK_SUCCESSIONS + DefectLineage.CARRY_STATUSES)
            .containsExactlyInAnyOrderElementsOf(DefectLineage.SUCCESSIONS)
        assertThat(DefectLineage.SUCCESSIONS).doesNotContainAnyElementsOf(DefectLineage.LEGACY_SUCCESSIONS)
        assertThat(DefectLineage.STRONG).isEqualByComparingTo("0.80")
        assertThat(DefectLineage.CANDIDATE).isEqualByComparingTo("0.55")
        assertThat(DefectLineage.PROGRESS_WIDTH_DELTA_MM).isEqualByComparingTo("0.05")
        assertThat(DefectLineage.PROGRESS_LENGTH_GROWTH).isEqualByComparingTo("0.10")
    }

    @Test
    @DisplayName("거부 규칙: 연결에 DISAPPEARED · INACCESSIBLE 불가, carry 에 PROGRESSED · UNCHANGED 불가, RECURRED 는 옛 값, 접근 불가는 사유 5자")
    fun rejectRules() {
        for (s in DefectLineage.LINK_SUCCESSIONS) {
            assertThat(DefectLineage.rejectReason(s, false, null)).`as`(s).isNull()
        }
        assertThat(DefectLineage.rejectReason("DISAPPEARED", false, null)).contains("carry")
        assertThat(DefectLineage.rejectReason("INACCESSIBLE", false, "(합성) 출입 통제 구역")).contains("carry")
        assertThat(DefectLineage.rejectReason("PROGRESSED", true, null)).contains("lineage")
        assertThat(DefectLineage.rejectReason("UNCHANGED", true, null)).isNotNull()
        assertThat(DefectLineage.rejectReason("REPAIRED", true, null)).isNull()
        assertThat(DefectLineage.rejectReason("DISAPPEARED", true, null)).isNull()
        assertThat(DefectLineage.rejectReason("INACCESSIBLE", true, null)).contains("사유")
        assertThat(DefectLineage.rejectReason("INACCESSIBLE", true, "짧음")).contains("사유")
        assertThat(DefectLineage.rejectReason("INACCESSIBLE", true, "(합성) 출입 통제 구역")).isNull()
        assertThat(DefectLineage.rejectReason("RECURRED", false, null)).contains("옛 값")
        assertThat(DefectLineage.rejectReason("RECURRED", true, null)).contains("옛 값")
        assertThat(DefectLineage.rejectReason("SAME", false, null)).contains("중 하나")
        assertThat(DefectLineage.rejectReason(null, false, null)).isNotNull()
    }

    @Test
    @DisplayName("carry 이벤트 → 프로젝션: 지정 · 정정 · 지우기 · 다시 지정, (회차, 이전 결함) 키, 입력 순서를 섞어도 같다")
    fun carryProjection() {
        val a = UUID.randomUUID()
        val b = UUID.randomUUID()
        val actor = UUID.randomUUID()
        val t = Instant.parse("2026-12-01T00:00:00Z")
        val ev = listOf(
            DefectLineage.CarryEvent(1, "SET", r2, a, "DISAPPEARED", null, actor, t),
            DefectLineage.CarryEvent(2, "SET", r2, a, "INACCESSIBLE", "(합성) 천장재 미철거", actor, t),
            DefectLineage.CarryEvent(3, "SET", r3, a, "REPAIRED", null, actor, t),
            DefectLineage.CarryEvent(4, "SET", r2, b, "REPAIRED", null, actor, t),
            DefectLineage.CarryEvent(5, "CLEARED", r2, b, null, "(합성) 다른 결함으로 확인", actor, t),
        )
        val p1 = DefectLineage.projectCarry(ev)
        assertThat(p1).isEqualTo(DefectLineage.projectCarry(ev.reversed()))
        assertThat(p1.keys).containsExactlyInAnyOrder(Pair(r2, a), Pair(r3, a))
        assertThat(p1[Pair(r2, a)]!!.status).isEqualTo("INACCESSIBLE")
        assertThat(p1[Pair(r2, a)]!!.setSeq).isEqualTo(2L)
        val p2 = DefectLineage.projectCarry(ev + DefectLineage.CarryEvent(6, "SET", r2, b, "DISAPPEARED", null, actor, t))
        assertThat(p2[Pair(r2, b)]!!.status).isEqualTo("DISAPPEARED")
        assertThatThrownBy { DefectLineage.projectCarry(listOf(DefectLineage.CarryEvent(1, "SET", r2, a, null, null, actor, t))) }
            .isInstanceOf(IllegalArgumentException::class.java)
        assertThatThrownBy { DefectLineage.projectCarry(listOf(DefectLineage.CarryEvent(1, "MOVED", r2, a, null, null, actor, t))) }
            .isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    @DisplayName("진행 속도: 폭 0.20 → 0.35mm 를 730일 → 0.075mm/년, 길이 1.10 → 1.50m → 200mm/년 · 진행성 판단")
    fun ratesAndAssessment() {
        val a = p(1, r1, "2024-11-20", node, 0.4, 0.3, "0.20", "1.10")
        val b = p(2, r2, "2025-11-20", node, 0.4, 0.3, "0.25", "1.30")
        val c = p(3, r3, "2026-11-20", node, 0.4, 0.3, "0.35", "1.50")
        val r = DefectLineage.overallRates(listOf(a, b, c))
        assertThat(r.days).isEqualTo(730L)
        assertThat(r.widthMmPerYear).isEqualByComparingTo("0.075")
        assertThat(r.lengthMmPerYear).isEqualByComparingTo("200.137")   // 400mm × 365.25 / 730
        assertThat(DefectLineage.rates(a, b).widthMmPerYear).isEqualByComparingTo("0.050")
        assertThat(DefectLineage.assess(listOf(a, b, c), "PROGRESSED")).isEqualTo("PROGRESSING")
        assertThat(DefectLineage.assess(listOf(a, b, c), "REPAIRED")).isEqualTo("REPAIRED")
        assertThat(DefectLineage.assess(listOf(a), null)).isEqualTo("INSUFFICIENT")
        val flat = p(4, r2, "2025-11-20", node, 0.4, 0.3, "0.21", "1.11")
        assertThat(DefectLineage.assess(listOf(a, flat), "UNCHANGED")).isEqualTo("STABLE")
        // 같은 날 관측이면 속도 없음
        assertThat(DefectLineage.rates(a, a).widthMmPerYear).isNull()
    }

    @Test
    @DisplayName("직전 회차: 기준일이 더 이른 회차 중 가장 늦은 것(같은 날이면 늦게 만든 것), 같은 날 · 나중 회차는 이전이 아님")
    fun previousRound() {
        val t = Instant.parse("2026-12-01T00:00:00Z")
        val me = DefectLineage.RoundRef(r3, LocalDate.parse("2026-11-20"), t)
        val y2 = DefectLineage.RoundRef(r1, LocalDate.parse("2024-11-05"), t)
        val y1 = DefectLineage.RoundRef(r2, LocalDate.parse("2025-11-10"), t)
        val sameDay = DefectLineage.RoundRef(UUID.randomUUID(), LocalDate.parse("2026-11-20"), t.minusSeconds(60))
        val later = DefectLineage.RoundRef(UUID.randomUUID(), LocalDate.parse("2027-11-20"), t)
        assertThat(DefectLineage.previousRound(me, listOf(later, y2, me, y1, sameDay))).isEqualTo(r2)
        assertThat(DefectLineage.previousRound(me, listOf(me, sameDay, later))).isNull()
        assertThat(DefectLineage.previousRound(y2, listOf(me, y1, y2))).isNull()
        // 같은 기준일 두 회차 → 늦게 만든 회차
        val y1b = DefectLineage.RoundRef(UUID.randomUUID(), LocalDate.parse("2025-11-10"), t.plusSeconds(5))
        assertThat(DefectLineage.previousRound(me, listOf(y1, y1b))).isEqualTo(y1b.roundId)
    }

    @Test
    @DisplayName("승계 미지정(TC-FLD-011): 직전 회차 결함 − 연결된 것 − carry 지정된 것, 회차 기준일 이후 관측은 제외 · id 순")
    fun pendingCarry() {
        val a = p(1, r2, "2025-11-10", node, 0.4, 0.3, "0.20", "1.0")
        val b = p(2, r2, "2025-11-10", node, 0.5, 0.3, "0.20", "1.0")
        val c = p(3, r2, "2025-11-10", other, 0.6, 0.3, "0.20", "1.0")
        val late = p(4, r2, "2026-11-25", other, 0.7, 0.3, "0.20", "1.0")
        val on = LocalDate.parse("2026-11-20")
        assertThat(DefectLineage.pendingCarry(listOf(c, b, a, late), on, setOf(), setOf()))
            .containsExactly(a.defectId, b.defectId, c.defectId)
        assertThat(DefectLineage.pendingCarry(listOf(c, b, a), on, setOf(a.defectId), setOf(c.defectId)))
            .containsExactly(b.defectId)
        assertThat(DefectLineage.pendingCarry(listOf(a, b), on, setOf(a.defectId), setOf(b.defectId))).isEmpty()
        assertThat(DefectLineage.pendingCarry(listOf(), on, setOf(), setOf())).isEmpty()
    }

    @Test
    @DisplayName("오래된 미해결(사용자 결정 2026-12-04): 직전보다 오래된 회차 결함 중 이번 회차 전 마지막 carry 가 접근 불가 · 연결 없음 → 다시 묻기, 해소 · 연결 · 이후 회차 carry 는 제외")
    fun staleOpen() {
        val t = Instant.parse("2026-12-01T00:00:00Z")
        val r0 = UUID.fromString("00000000-0000-7000-8000-0000000000a0")
        val r4 = UUID.fromString("00000000-0000-7000-8000-0000000000a4")
        val rounds = listOf(
            DefectLineage.RoundRef(r0, LocalDate.parse("2023-11-01"), t),
            DefectLineage.RoundRef(r1, LocalDate.parse("2024-11-05"), t),
            DefectLineage.RoundRef(r2, LocalDate.parse("2025-11-10"), t),   // 직전 회차
            DefectLineage.RoundRef(r3, LocalDate.parse("2026-11-20"), t),   // 이번 회차
            DefectLineage.RoundRef(r4, LocalDate.parse("2027-11-20"), t),   // 이후 회차
        )
        val me = rounds[3]
        val a = p(1, r1, "2024-11-05", node, 0.1, 0.3, "0.20", "1.0")    // r2 접근 불가 → 대기
        val b = p(2, r0, "2023-11-01", node, 0.2, 0.3, "0.20", "1.0")    // r1 접근 불가 → r2 미발견(해소)
        val c = p(3, r0, "2023-11-01", node, 0.3, 0.3, "0.20", "1.0")    // r1 미발견 → r2 접근 불가(마지막) → 대기
        val d = p(4, r1, "2024-11-05", node, 0.4, 0.3, "0.20", "1.0")    // r2 접근 불가 · 뒤에 연결됨
        val e = p(5, r1, "2024-11-05", node, 0.5, 0.3, "0.20", "1.0")    // r2 접근 불가 · 이번 회차 보수 지정
        val f = p(6, r2, "2025-11-10", node, 0.6, 0.3, "0.20", "1.0")    // 직전 회차 결함 → pendingCarry 담당
        val g = p(7, r1, "2024-11-05", node, 0.7, 0.3, "0.20", "1.0")    // carry 없음
        val h = p(8, r1, "2024-11-05", node, 0.8, 0.3, "0.20", "1.0")    // r2 접근 불가 · r4(이후) 보수 → 이번엔 대기
        var seq = 0L
        fun cy(round: UUID, pt: DefectLineage.Point, st: String) = DefectLineage.Carry(round, pt.defectId, st,
            if (st == "INACCESSIBLE") "(합성) 비계 미설치" else null, ++seq, node, t)
        val carries = listOf(
            cy(r2, a, "INACCESSIBLE"),
            cy(r1, b, "INACCESSIBLE"), cy(r2, b, "DISAPPEARED"),
            cy(r2, c, "INACCESSIBLE"), cy(r1, c, "DISAPPEARED"),
            cy(r2, d, "INACCESSIBLE"),
            cy(r2, e, "INACCESSIBLE"), cy(r3, e, "REPAIRED"),
            cy(r2, h, "INACCESSIBLE"), cy(r4, h, "REPAIRED"),
        )
        val out = DefectLineage.staleOpen(me, r2, rounds, listOf(h, g, f, e, d, c, b, a), setOf(d.defectId), carries)
        assertThat(out.map { it.defectId }).containsExactly(a.defectId, c.defectId, e.defectId, h.defectId)
        assertThat(out.map { it.lastCarry.roundId }).containsOnly(r2)
        assertThat(out.first { it.defectId == e.defectId }.currentCarry?.status).isEqualTo("REPAIRED")
        assertThat(out.filter { it.currentCarry == null }.map { it.defectId }).containsExactly(a.defectId, c.defectId, h.defectId)
        // 직전 회차가 없으면(첫 회차) 묻지 않는다
        assertThat(DefectLineage.staleOpen(rounds[0], null, rounds, listOf(a, c), setOf(), carries)).isEmpty()
        // 직전 회차(r2) 시점에서는 r1 결함의 r2 carry 가 "이번 회차" 라 해소 판단에 쓰지 않는다 → r1 이 직전, r0 만 오래된 회차
        val asOfR2 = DefectLineage.staleOpen(rounds[2], r1, rounds, listOf(a, b, c), setOf(), carries)
        assertThat(asOfR2.map { it.defectId }).containsExactly(b.defectId)
        assertThat(asOfR2[0].currentCarry?.status).isEqualTo("DISAPPEARED")
    }
}
