package com.atomeng.erp.fcd.domain.rules

import java.time.LocalDate
import java.util.Comparator
import java.util.Optional
import java.util.regex.Pattern

/**
 * 여러 버전의 룰셋을 보관하고 기준일에 유효한 ACTIVE 룰셋을 고른다 (Python RuleSetRegistry 이식, BR-FCD-009).
 * 같은 시행일이면 상위 버전 우선. 초안(DRAFT·PENDING_APPROVAL)은 어떤 경우에도 선택되지 않는다.
 */
class RuleSetRegistry {

    private val sets = mutableListOf<RuleSet>()

    fun add(rs: RuleSet): RuleSetRegistry {
        if (sets.stream().anyMatch { x -> x.name() == rs.name() && x.version() == rs.version() }) {
            throw RuleSet.RuleSetError("duplicate version " + rs.name() + ":" + rs.version())
        }
        sets.add(rs)
        return this
    }

    fun all(): List<RuleSet> = java.util.List.copyOf(sets)

    fun get(version: String): Optional<RuleSet> = sets.stream().filter { r -> r.version() == version }.findFirst()

    fun resolve(on: LocalDate): RuleSet =
        sets.stream().filter { rs -> rs.status() == "ACTIVE" && rs.covers(on) }
            .max(ORDER)
            .orElseThrow { RuleSet.RuleSetError("no ACTIVE ruleset covers $on") }

    companion object {
        private val DASH: Pattern = Pattern.compile("-")
        private val DOT: Pattern = Pattern.compile("\\.")
        private val DIGITS: Pattern = Pattern.compile("\\d+")

        /** Java Comparator.comparing(effectiveFrom).thenComparing(version, cmpVersion) 와 같은 순서 */
        private val ORDER: Comparator<RuleSet> = Comparator { a, b ->
            val c = a.effectiveFrom()!!.compareTo(b.effectiveFrom()!!)
            if (c != 0) c else cmpVersion(a.version(), b.version())
        }

        /** Python vkey: '2026.5.0-cal.x' → (2026, 5, 0), 숫자 아닌 조각은 0 */
        @JvmStatic
        fun cmpVersion(a: String, b: String): Int {
            val x = vkey(a)
            val y = vkey(b)
            for (i in 0 until Math.min(x.size, y.size)) {
                if (x[i] != y[i]) {
                    return java.lang.Long.compare(x[i], y[i])
                }
            }
            return Integer.compare(x.size, y.size)
        }

        @JvmStatic
        internal fun vkey(v: String): LongArray {
            val parts = DOT.split(DASH.split(v)[0], -1)
            val out = LongArray(parts.size)
            for (i in parts.indices) {
                out[i] = if (DIGITS.matcher(parts[i]).matches()) java.lang.Long.parseLong(parts[i]) else 0L
            }
            return out
        }
    }
}
