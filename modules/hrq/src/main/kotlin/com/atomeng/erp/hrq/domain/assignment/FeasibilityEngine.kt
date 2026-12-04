package com.atomeng.erp.hrq.domain.assignment

import com.atomeng.erp.hrq.domain.compliance.ComplianceEngine.Grade
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.UUID

/**
 * 투입 가능성 사전 검사 (BR-SAL-011, 03-IMPL Step 9 ConcurrencyRule · LoadRule 의 읽기 전용 판). 순수 도메인 로직 — 입력은 서비스가 DB 에서 읽는다.
 *
 * 1. 지명 기술자
 *    - R-RESIGNED(HARD): 기간 안에 퇴사(예정)일이 있다(퇴사일 다음날부터 투입 불가 — staffAt 과 같은 "당일까지 재직").
 *    - 동시 수행(concurrency_rule): 같은 역할의 기존 투입을 일자별로 세어 최댓값 + 1 > max_concurrent 면 위반, 강도는 규칙 행(HARD/SOFT).
 *    - LoadRule: 일자별 기존 투입률 합 + 이번 투입률이 1.5 초과 R-LOAD-150(HARD), 1.0 초과 R-LOAD-100(SOFT).
 *    - R-GRADE(SOFT, 2026-12-03): 제안 등급이 있으면 HRQ 등급(요청 기간 시작일)이 그 이상인지. 등급 이력 없음도 R-GRADE.
 *    - 기술자마다 기간(from · to)을 따로 줄 수 있다. 없으면 요청 기간. 위 검사는 그 기술자 기간으로 한다.
 * 2. 등급별 수요(R-CAPACITY, SOFT): 필요 인원 = 인·일 ÷ 기간 평일 수. 여력 = 그 등급 이상 재직자(기간 전체 재직)의 1.0 − 기간 중 최대 투입률 합.
 *    높은 등급 수요부터, 가장 낮은 적격 등급의 여력부터 쓴다(ComplianceEngine 과 같은 그리디).
 *
 * 등급별 수요는 견적 인·일 추정이라 차단하지 않는다(설계 01-IMPL: 계약 단계 검사는 "사전 경고", 최종 배정은 HRQ).
 */
object FeasibilityEngine {

    const val RESIGNED = "R-RESIGNED"
    const val LOAD_HARD = "R-LOAD-150"
    const val LOAD_SOFT = "R-LOAD-100"
    const val CAPACITY = "R-CAPACITY"
    const val INPUT = "R-INPUT"
    const val GRADE = "R-GRADE"

    @JvmField
    val LOAD_SOFT_LIMIT: BigDecimal = BigDecimal("1.00")

    @JvmField
    val LOAD_HARD_LIMIT: BigDecimal = BigDecimal("1.50")

    /** 지명 기술자. grade = 제안 등급(null 이면 대조 안 함), from · to = 이 기술자 기간(null 이면 요청 기간) */
    data class Planned(
        val employeeId: UUID,
        val role: String,
        val ratio: BigDecimal,
        val grade: Grade? = null,
        val from: LocalDate? = null,
        val to: LocalDate? = null,
    )

    data class Demand(val grade: Grade, val manDays: BigDecimal)

    /** 재직 정보. lastDay = 퇴사일 · 퇴사 예정일 중 이른 날(그날까지 재직), 없으면 null */
    data class Staff(val id: UUID, val grade: Grade?, val hiredOn: LocalDate, val lastDay: LocalDate?)

    /** 기존 투입 1건(양 끝 포함) */
    data class Load(val employeeId: UUID, val role: String, val start: LocalDate, val end: LocalDate, val ratio: BigDecimal)

    data class Concurrency(val code: String, val role: String, val maxConcurrent: Int, val severity: String)

    data class Violation(val code: String, val severity: String, val employeeId: UUID?, val grade: String?, val reason: String)

    data class Result(val hard: List<Violation>, val soft: List<Violation>) {
        val ok: Boolean get() = hard.isEmpty()
    }

    fun evaluate(
        from: LocalDate,
        to: LocalDate,
        planned: List<Planned>,
        demands: List<Demand>,
        staff: Map<UUID, Staff>,
        loads: List<Load>,
        concurrency: List<Concurrency>,
    ): Result {
        val out = ArrayList<Violation>()
        for (p in planned) {
            val s = staff[p.employeeId]
            if (s == null) {
                out.add(Violation(INPUT, "HARD", p.employeeId, null, "HRQ 직원이 아니거나 삭제된 직원"))
                continue
            }
            val pFrom = p.from ?: from
            val pTo = p.to ?: to
            if (pTo < pFrom) {
                out.add(Violation(INPUT, "HARD", p.employeeId, s.grade?.name, "기술자 기간 끝($pTo)이 시작($pFrom)보다 앞섬"))
                continue
            }
            if (s.lastDay != null && s.lastDay < pTo) {
                out.add(Violation(RESIGNED, "HARD", p.employeeId, s.grade?.name, "퇴사(예정)일 ${s.lastDay} 이후 기간(~$pTo)에 투입 불가"))
            }
            if (s.hiredOn > pFrom) {
                out.add(Violation(INPUT, "HARD", p.employeeId, s.grade?.name, "입사일 ${s.hiredOn} 전 기간($pFrom~)에 투입 불가"))
            }
            if (p.grade != null && (s.grade == null || !s.grade.atLeast(p.grade))) {
                out.add(Violation(GRADE, "SOFT", p.employeeId, s.grade?.name,
                    "제안 등급 ${p.grade} > HRQ 등급 ${s.grade?.name ?: "없음"}($from 기준)"))
            }
            val mine = loads.filter { it.employeeId == p.employeeId && it.start <= pTo && it.end >= pFrom }
            for (c in concurrency.filter { it.role == p.role }) {
                val peak = peakCount(mine.filter { it.role == c.role }, pFrom, pTo)
                if (peak + 1 > c.maxConcurrent) {
                    out.add(Violation(c.code, c.severity, p.employeeId, s.grade?.name,
                        "${c.role} 동시 수행 ${peak + 1}건 > 한도 ${c.maxConcurrent}건(${c.code})"))
                }
            }
            val total = peakRatio(mine, pFrom, pTo).add(p.ratio)
            if (total > LOAD_HARD_LIMIT) {
                out.add(Violation(LOAD_HARD, "HARD", p.employeeId, s.grade?.name, "일자별 투입률 합 최대 ${pct(total)} > 150%"))
            } else if (total > LOAD_SOFT_LIMIT) {
                out.add(Violation(LOAD_SOFT, "SOFT", p.employeeId, s.grade?.name, "일자별 투입률 합 최대 ${pct(total)} > 100%"))
            }
        }
        out.addAll(capacity(from, to, demands, staff, loads))
        return Result(out.filter { it.severity == "HARD" }, out.filter { it.severity != "HARD" })
    }

    /** 평일(월~금) 수, 양 끝 포함. 공휴일은 빼지 않는다(⚠️ 근사 — 결과 문구에 표시) */
    fun weekdays(from: LocalDate, to: LocalDate): Int {
        var n = 0
        var d = from
        while (!d.isAfter(to)) {
            if (d.dayOfWeek != DayOfWeek.SATURDAY && d.dayOfWeek != DayOfWeek.SUNDAY) n++
            d = d.plusDays(1)
        }
        return n
    }

    private fun capacity(
        from: LocalDate,
        to: LocalDate,
        demands: List<Demand>,
        staff: Map<UUID, Staff>,
        loads: List<Load>,
    ): List<Violation> {
        val need = demands.groupBy { it.grade }.mapValues { (_, l) -> l.fold(BigDecimal.ZERO) { a, d -> a.add(d.manDays) } }
            .filterValues { it.signum() > 0 }
        if (need.isEmpty()) return listOf()
        val days = weekdays(from, to)
        if (days == 0) {
            return listOf(Violation(CAPACITY, "SOFT", null, null, "기간($from~$to)에 평일이 없어 등급별 필요 인원을 계산할 수 없음"))
        }
        // 등급별 남은 여력(FTE) — 기간 전체 재직자만
        val spare = Grade.entries.associateWith { BigDecimal.ZERO }.toMutableMap()
        for (s in staff.values) {
            val g = s.grade ?: continue
            if (s.hiredOn > from || (s.lastDay != null && s.lastDay < to)) continue
            val used = peakRatio(loads.filter { it.employeeId == s.id && it.start <= to && it.end >= from }, from, to)
            val free = BigDecimal.ONE.subtract(used)
            if (free.signum() > 0) spare[g] = spare.getValue(g).add(free)
        }
        val out = ArrayList<Violation>()
        for (g in Grade.entries.reversed()) {
            val md = need[g] ?: continue
            var required = md.divide(BigDecimal(days), 2, RoundingMode.UP)
            for (cand in Grade.entries.filter { it.atLeast(g) }) {
                if (required.signum() <= 0) break
                val take = spare.getValue(cand).min(required)
                spare[cand] = spare.getValue(cand).subtract(take)
                required = required.subtract(take)
            }
            if (required.signum() > 0) {
                out.add(Violation(CAPACITY, "SOFT", null, g.name,
                    "$g 이상 필요 ${md.stripTrailingZeros().toPlainString()}인·일(평일 ${days}일, 공휴일 미반영) — 여력 부족 ${required.toPlainString()}명분"))
            }
        }
        return out
    }

    /** 기간 안 일자별 겹치는 투입 건수의 최댓값 */
    private fun peakCount(loads: List<Load>, from: LocalDate, to: LocalDate): Int =
        peak(loads, from, to) { BigDecimal.ONE }.toInt()

    /** 기간 안 일자별 투입률 합의 최댓값 */
    private fun peakRatio(loads: List<Load>, from: LocalDate, to: LocalDate): BigDecimal =
        peak(loads, from, to) { it.ratio }

    /** sweep-line: 시작일 +w, 종료 다음날 −w. 기간 [from, to] 로 자른 뒤 최댓값 */
    private fun peak(loads: List<Load>, from: LocalDate, to: LocalDate, w: (Load) -> BigDecimal): BigDecimal {
        if (loads.isEmpty()) return BigDecimal.ZERO
        val delta = java.util.TreeMap<LocalDate, BigDecimal>()
        for (l in loads) {
            val s = if (l.start < from) from else l.start
            val e = if (l.end > to) to else l.end
            if (s > e) continue
            delta.merge(s, w(l), BigDecimal::add)
            delta.merge(e.plusDays(1), w(l).negate(), BigDecimal::add)
        }
        var cur = BigDecimal.ZERO
        var max = BigDecimal.ZERO
        for (v in delta.values) {
            cur = cur.add(v)
            if (cur > max) max = cur
        }
        return max
    }

    private fun pct(r: BigDecimal): String = r.movePointRight(2).stripTrailingZeros().toPlainString() + "%"
}
