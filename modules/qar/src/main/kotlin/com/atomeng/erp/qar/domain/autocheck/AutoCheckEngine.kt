package com.atomeng.erp.qar.domain.autocheck

import com.atomeng.erp.qar.domain.Severity
import java.time.Duration
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit

/**
 * RuleRunner 의 순수 부분 (07-IMPL Step 4): 규칙 세트의 활성 규칙을 가상 스레드로 병렬 실행, 규칙별 타임아웃,
 * 예외 · 타임아웃은 해당 규칙 INFO(RULE_ERROR)로 남기고 계속한다. 결과 순서 = 규칙 세트 순서(재현성).
 */
class AutoCheckEngine(rules: List<AutoCheckRule>, private val perRuleTimeout: Duration) {

    /** 규칙 세트에 고정된 규칙 정의 */
    @JvmRecord
    data class RuleDef(
        val ruleId: String,
        val severity: Severity,
        val params: RuleParams,
        val enabled: Boolean,
        val appliesTo: List<String>,
    ) {
        fun applies(reportType: String?): Boolean =
            enabled && (appliesTo.contains("*") || appliesTo.contains(reportType))
    }

    @JvmRecord
    data class Result(val ruleId: String, val severity: Severity, val finding: Finding)

    private val rules = mutableMapOf<String, AutoCheckRule>()

    init {
        rules.forEach { r -> this.rules[r.id()] = r }
    }

    fun ruleIds(): List<String> = rules.keys.toList()

    fun run(ctx: ReviewContext, defs: List<RuleDef>): List<Result> {
        val active = defs.filter { it.applies(ctx.reportType()) }
        val out = mutableListOf<Result>()
        Executors.newVirtualThreadPerTaskExecutor().use { exec ->
            val futures = mutableListOf<Future<List<Finding>>?>()
            for (d in active) {
                val rule = rules[d.ruleId]
                futures.add(if (rule == null) null else exec.submit(Callable { rule.evaluate(ctx, d.params) }))
            }
            for (i in active.indices) {
                val d = active[i]
                val f = futures[i]
                if (f == null) {
                    out.add(Result(d.ruleId, Severity.INFO, Finding.info(null, "RULE_ERROR: 구현 없는 규칙 " + d.ruleId)))
                    continue
                }
                try {
                    for (x in f.get(perRuleTimeout.toMillis(), TimeUnit.MILLISECONDS)) {
                        out.add(Result(d.ruleId, x.effective(d.severity), x))
                    }
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw IllegalStateException(e)
                } catch (e: Exception) {
                    f.cancel(true)
                    out.add(Result(d.ruleId, Severity.INFO, Finding.info(null, "RULE_ERROR: " + rootMessage(e))))
                }
            }
        }
        return out
    }

    companion object {
        private fun rootMessage(t: Throwable): String {
            var c = t
            while (c.cause != null) {
                c = c.cause!!
            }
            return c.javaClass.simpleName + (if (c.message == null) "" else " " + c.message)
        }

        /** 심각도별 개수 */
        @JvmStatic
        fun counts(results: List<Result>): Map<Severity, Int> {
            val m = mutableMapOf<Severity, Int>()
            for (s in Severity.entries) {
                m[s] = 0
            }
            results.forEach { r -> m.merge(r.severity, 1) { a, b -> a + b } }
            return m
        }
    }
}
