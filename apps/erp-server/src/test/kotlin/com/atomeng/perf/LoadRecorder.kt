package com.atomeng.perf

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * 부하 시험 기록기 — API(메서드 + 경로 틀)마다 응답 시간 · 상태 코드 · 오류를 모은다. 스레드 안전.
 *
 * 오류 = HTTP 4xx · 5xx · 연결 실패 · 시간 초과. [measureFromNanos] 이전에 시작한 요청(예열)은 버린다.
 */
internal class LoadRecorder {

    /** 측정 시작 시각(System.nanoTime). Long.MAX_VALUE 면 아직 예열 중 — 기록하지 않는다 */
    @Volatile
    var measureFromNanos: Long = Long.MAX_VALUE

    private val byLabel = ConcurrentHashMap<String, LabelStat>()

    /** 기능 오류(HTTP 는 2xx 인데 업무 결과가 거절 — 예: FLD push 결과 REJECTED) */
    val functionalErrors = ConcurrentHashMap<String, AtomicLong>()

    fun record(label: String, startNanos: Long, endNanos: Long, status: Int) {
        if (startNanos < measureFromNanos) {
            return
        }
        byLabel.computeIfAbsent(label) { LabelStat() }.add((endNanos - startNanos) / 1_000, status)
    }

    fun functionalError(kind: String) {
        if (System.nanoTime() < measureFromNanos) {
            return
        }
        functionalErrors.computeIfAbsent(kind) { AtomicLong() }.incrementAndGet()
    }

    /** API 별 요약(p95 큰 순) */
    fun summaries(): List<Summary> = byLabel.entries.map { (k, v) -> v.summary(k) }.sortedByDescending { it.p95Ms }

    /** 전체 요약(모든 API 를 합친 분포) */
    fun overall(): Summary {
        val all = LabelStat()
        byLabel.values.forEach { all.addAll(it) }
        return all.summary("(전체)")
    }

    /** API 하나의 누적값 */
    private class LabelStat {
        private val micros = ArrayList<Long>()
        private val statuses = HashMap<Int, Long>()
        private var errors = 0L

        @Synchronized
        fun add(us: Long, status: Int) {
            micros += us
            statuses.merge(status, 1L, Long::plus)
            if (status >= 400 || status <= 0) {
                errors++
            }
        }

        @Synchronized
        fun addAll(o: LabelStat) {
            val (m, s, e) = o.copy()
            micros.addAll(m)
            s.forEach { (k, v) -> statuses.merge(k, v, Long::plus) }
            errors += e
        }

        @Synchronized
        fun copy(): Triple<List<Long>, Map<Int, Long>, Long> = Triple(ArrayList(micros), HashMap(statuses), errors)

        @Synchronized
        fun summary(label: String): Summary {
            val sorted = micros.sorted()
            fun pct(p: Double): Double = if (sorted.isEmpty()) 0.0 else
                sorted[Math.min(sorted.size - 1, Math.max(0, Math.ceil(p * sorted.size).toInt() - 1))] / 1000.0
            return Summary(label, sorted.size.toLong(), errors, pct(0.50), pct(0.95), pct(0.99),
                if (sorted.isEmpty()) 0.0 else sorted.last() / 1000.0,
                if (sorted.isEmpty()) 0.0 else sorted.average() / 1000.0, HashMap(statuses))
        }
    }

    /** 요약 한 줄. 시간 단위 ms(nearest-rank 백분위) */
    data class Summary(
        val label: String, val count: Long, val errors: Long, val p50Ms: Double, val p95Ms: Double, val p99Ms: Double,
        val maxMs: Double, val meanMs: Double, val statuses: Map<Int, Long>,
    ) {
        val errorRate: Double get() = if (count == 0L) 0.0 else errors.toDouble() / count
    }
}
