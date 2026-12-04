package com.atomeng.erp.cst.domain.reconcile

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Objects
import java.util.TreeMap
import java.util.UUID

/**
 * HRQ 월 마감 인·일 ↔ CST 원장 대사 (BR-HRQ-013, FR-HRQ-014, TC-HRQ-010) - 순수 도메인.
 * HRQ 와 같은 단위로 비교한다: (프로젝트, 기술자, 등급, 업무유형) 그룹마다 round(sum(hours) / 8, 2).
 * 결과는 기록·경보에만 쓰며 원장을 고치지 않는다(이중 집계 방지).
 */
class MandayReconciler private constructor() {

    /**
     * 그룹 키. Kotlin 전환: Java record 의 compact constructor(null 등급 → UNGRADED, null 업무유형 → "")는 @JvmRecord 로
     * 옮길 수 없어, 같은 접근자 · equals · hashCode · toString 을 가진 final class 로 둔다.
     */
    class Key(projectId: UUID?, employeeId: UUID?, grade: String?, workType: String?) : Comparable<Key> {
        @get:JvmName("projectId")
        val projectId: UUID = Objects.requireNonNull(projectId, "projectId")!!

        @get:JvmName("employeeId")
        val employeeId: UUID = Objects.requireNonNull(employeeId, "employeeId")!!

        @get:JvmName("grade")
        val grade: String = grade ?: "UNGRADED"

        @get:JvmName("workType")
        val workType: String = workType ?: ""

        override fun compareTo(other: Key): Int {
            var c = projectId.compareTo(other.projectId)
            if (c == 0) {
                c = employeeId.compareTo(other.employeeId)
            }
            if (c == 0) {
                c = grade.compareTo(other.grade)
            }
            return if (c == 0) workType.compareTo(other.workType) else c
        }

        override fun equals(other: Any?): Boolean =
            this === other || (other is Key && projectId == other.projectId && employeeId == other.employeeId
                && grade == other.grade && workType == other.workType)

        override fun hashCode(): Int =
            ((projectId.hashCode() * 31 + employeeId.hashCode()) * 31 + grade.hashCode()) * 31 + workType.hashCode()

        override fun toString(): String =
            "Key[projectId=$projectId, employeeId=$employeeId, grade=$grade, workType=$workType]"
    }

    @JvmRecord
    data class HrqRow(val key: Key, val mandays: BigDecimal)

    /** CST 그룹 합계 시간(부호 포함: TIMESHEET +, 같은 월 원본의 REVERSAL -) */
    @JvmRecord
    data class CstRow(val key: Key, val hours: BigDecimal)

    @JvmRecord
    data class Diff(val key: Key, val hrqMandays: BigDecimal, val cstMandays: BigDecimal, val diff: BigDecimal)

    @JvmRecord
    data class Result(val matched: Boolean, val hrqTotal: BigDecimal, val cstTotal: BigDecimal, val diffTotal: BigDecimal,
                      val diffs: List<Diff>, val groups: Int)

    companion object {
        private val EIGHT = BigDecimal("8")

        @JvmStatic
        fun reconcile(hrq: List<HrqRow>, cst: List<CstRow>): Result {
            val h: MutableMap<Key, BigDecimal> = TreeMap()
            for (r in hrq) {
                h.merge(r.key, r.mandays.setScale(2, RoundingMode.HALF_UP)) { a, b -> a.add(b) }
            }
            val hours: MutableMap<Key, BigDecimal> = TreeMap()
            for (r in cst) {
                hours.merge(r.key, r.hours) { a, b -> a.add(b) }
            }
            val c: MutableMap<Key, BigDecimal> = TreeMap()
            hours.forEach { (k, v) -> c[k] = v.divide(EIGHT, 2, RoundingMode.HALF_UP) }

            val keys = TreeMap<Key, Boolean>()
            h.keys.forEach { keys[it] = true }
            c.keys.forEach { keys[it] = true }
            val diffs = ArrayList<Diff>()
            var ht = BigDecimal.ZERO.setScale(2)
            var ct = BigDecimal.ZERO.setScale(2)
            for (k in keys.keys) {
                val hv = h.getOrDefault(k, BigDecimal.ZERO.setScale(2))
                val cv = c.getOrDefault(k, BigDecimal.ZERO.setScale(2))
                ht = ht.add(hv)
                ct = ct.add(cv)
                if (hv.compareTo(cv) != 0) {
                    diffs.add(Diff(k, hv, cv, cv.subtract(hv)))
                }
            }
            return Result(diffs.isEmpty(), ht, ct, ct.subtract(ht), java.util.List.copyOf(diffs), keys.size)
        }
    }
}
