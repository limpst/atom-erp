package com.atomeng.erp.hrq.domain.compliance

import java.util.UUID

/**
 * 안전진단전문기관 등록요건 평가 (설계 03 B7.2, 03-IMPL Step 7, BR-HRQ-001·006). 순수 도메인 로직.
 *
 * 분야별 규칙을 높은 등급 요건부터 충족시키고, 각 요건에는 **가장 낮은 적격 등급부터** 배정해 상위 인력을
 * 상위 요건에 남긴다(그리디). count_upward=false 면 정확히 그 등급만 인정. 규칙 값은 DB 규칙 테이블에서 온다.
 */
object ComplianceEngine {

    enum class Grade {
        JUNIOR, INTER, SENIOR, MASTER;

        fun atLeast(g: Grade): Boolean = compareTo(g) >= 0
    }

    /** 평가일 시점의 인원 1명 */
    @JvmRecord
    data class Staff(
        val id: UUID,
        val empNo: String,
        val field: String,
        val grade: Grade?,
        val onLeave: Boolean,
        val validCredentials: Set<String>,
    )

    @JvmRecord
    data class Rule(
        val id: UUID,
        val field: String,
        val minGrade: Grade,
        val minCount: Int,
        val requiredCredential: String?,
        val countLeave: Boolean,
        val countUpward: Boolean,
        val legalReference: String,
    )

    @JvmRecord
    data class RuleOutcome(val rule: Rule, val assignedEmpNos: List<String>, val shortage: Int)

    @JvmRecord
    data class FieldResult(val field: String, val satisfied: Boolean, val outcomes: List<RuleOutcome>) {
        fun shortageByGrade(): Map<String, Int> {
            val m = LinkedHashMap<String, Int>()
            outcomes.filter { o -> o.shortage > 0 }
                .forEach { o -> m.merge(o.rule.minGrade.name, o.shortage) { a, b -> a + b } }
            return m
        }
    }

    @JvmStatic
    fun evaluateAll(pool: List<Staff>, rules: List<Rule>): List<FieldResult> {
        val byField = LinkedHashMap<String, MutableList<Rule>>()
        rules.forEach { r -> byField.computeIfAbsent(r.field) { ArrayList() }.add(r) }
        val out = ArrayList<FieldResult>()
        byField.forEach { (field, rs) -> out.add(evaluateField(field, pool.filter { s -> s.field == field }, rs)) }
        return out
    }

    @JvmStatic
    fun evaluateField(field: String, pool: List<Staff>, rules: List<Rule>): FieldResult {
        val sorted = rules.sortedWith(compareBy<Rule> { it.minGrade }.reversed())
        val used = HashSet<UUID>()
        val outcomes = ArrayList<RuleOutcome>()
        for (r in sorted) {
            val eligible = pool
                .filter { s -> !used.contains(s.id) }
                .filter { s -> r.countLeave || !s.onLeave }
                .filter { s ->
                    val g = s.grade
                    g != null && (if (r.countUpward) g.atLeast(r.minGrade) else g == r.minGrade)
                }
                .filter { s -> r.requiredCredential == null || s.validCredentials.contains(r.requiredCredential) }
                .sortedWith(compareBy<Staff>({ it.grade }, { it.empNo })) // 낮은 적격 등급부터 소모
                .take(r.minCount)
            eligible.forEach { s -> used.add(s.id) }
            outcomes.add(RuleOutcome(r, eligible.map { it.empNo }, Math.max(0, r.minCount - eligible.size)))
        }
        return FieldResult(field, outcomes.all { o -> o.shortage == 0 }, outcomes)
    }
}
