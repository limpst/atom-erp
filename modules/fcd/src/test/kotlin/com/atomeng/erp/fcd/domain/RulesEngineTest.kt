package com.atomeng.erp.fcd.domain

import com.atomeng.erp.fcd.domain.casework.CaseMachine
import com.atomeng.erp.fcd.domain.features.CategoryCatalog
import com.atomeng.erp.fcd.domain.features.HolidayCalendar
import com.atomeng.erp.fcd.domain.features.L1FeatureBuilder
import com.atomeng.erp.fcd.domain.features.L1FeatureBuilder.CardInfo
import com.atomeng.erp.fcd.domain.features.L1FeatureBuilder.MerchantInfo
import com.atomeng.erp.fcd.domain.features.L1FeatureBuilder.TxnInput
import com.atomeng.erp.fcd.domain.review.ReviewBudgetPolicy
import com.atomeng.erp.fcd.domain.review.ReviewBudgetPolicy.Candidate
import com.atomeng.erp.fcd.domain.rules.PyExpr
import com.atomeng.erp.fcd.domain.rules.PyFormat
import com.atomeng.erp.fcd.domain.rules.PyOps
import com.atomeng.erp.fcd.domain.rules.RuleSet
import com.atomeng.erp.fcd.domain.rules.RuleSetRegistry
import com.atomeng.erp.fcd.domain.scoring.RiskCombiner
import com.atomeng.erp.fcd.domain.scoring.RiskCombiner.ScoreResult
import java.time.LocalDate
import java.time.LocalDateTime
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/**
 * L1 규칙 엔진 · 안전 평가기 · L4 결합 · 정책 (12-IMPL Step 5·7) — TC-FCD-016 · 017 · 018 · 024 + 평가기 안전성.
 * 모든 값은 합성.
 */
class RulesEngineTest {

    companion object {
        fun ev(src: String, env: Map<String, Any?>): Any? = PyExpr.evaluate(src, env)

        /** B7.6 계산 예 환경: 토요일 01:40 · 일반주점(RESTRICT 1.4배) · 현장 일정 없음 · 본사 62km · L3 백분위 0.97 */
        fun exampleTx(): MutableMap<String, Any?> {
            val tx: MutableMap<String, Any?> = HashMap()
            tx["cancelled"] = false
            tx["precision"] = "MINUTE"
            tx["is_night"] = true
            tx["is_deep_night"] = true
            tx["recurring"] = false
            tx["is_holiday"] = true
            tx["local_time"] = "01:40"
            tx["date"] = "2026-09-05"
            tx["policy"] = "RESTRICT"
            tx["preapproved_cat"] = false
            tx["preapproved"] = false
            tx["amount"] = 420_000.0
            tx["cat_max"] = 300_000.0
            tx["category"] = "BAR_PUB"
            tx["category_name"] = "일반주점"
            tx["limit_txn"] = 1_000_000.0
            tx["limit_day"] = 1_500_000.0
            tx["limit_month"] = 6_000_000.0
            tx["day_total"] = 420_000.0
            tx["month_cum"] = 420_000.0
            return tx
        }

        fun txn(id: String, seq: Long, at: LocalDateTime, amount: Long, merchant: String): TxnInput =
            TxnInput(
                id, seq, "CARD-1", "EMP-1", at, "MINUTE", amount, 0, "APPROVED", "KRW", null, null, merchant,
                "(예시)가맹점", null, false,
            )
    }

    @Test
    @DisplayName("안전 평가기: eval·임의 호출·람다·컴프리헨션·딕셔너리·슬라이스·비트연산·밑줄 이름/속성/키·대입 전부 거부")
    fun forbiddenSyntax() {
        val bads = listOf(
            "__import__('os')", "open('x')", "(lambda: 1)()", "[x for x in y]", "{'a': 1}", "x[1:2]",
            "a | b", "a & b", "~a", "tx._secret", "_x", "x['_k']", "a = 1", "getattr(tx, 'a')", "tx.amount.__class__",
            "f(x=1)", "max(*xs)", "a @ b", "{x for x in y}",
        )
        for (bad in bads) {
            assertThatThrownBy { PyExpr.evaluate(bad, mapOf("x" to mapOf("_k" to 1L), "tx" to mapOf<String, Any?>())) }
                .`as`(bad).isInstanceOf(PyExpr.ExprError::class.java)
        }
    }

    @Test
    @DisplayName("Python 의미론: None 대소비교=거짓 · and/or 피연산자 반환 · 체이닝 · in · 삼항 · int/int=float · float % · round 짝수 · 결측=None")
    fun pythonSemantics() {
        val env: MutableMap<String, Any?> = HashMap()
        env["tx"] = HashMap<String, Any?>(mapOf("amount" to 10_000.0, "n" to 3L, "cat" to "BAR_PUB", "flag" to true))
        env["params"] = mapOf("cats" to listOf("BAR_PUB", "GOLF"))
        assertThat(ev("tx.missing > 1", env)).isEqualTo(false)
        assertThat(ev("tx.missing is None", env)).isEqualTo(true)
        assertThat(ev("tx.missing == None", env)).isEqualTo(true)
        assertThat(ev("tx.missing + 1", env)).isNull()
        assertThat(ev("tx.n and tx.cat", env)).isEqualTo("BAR_PUB")
        assertThat(ev("0 or tx.missing or 'x'", env)).isEqualTo("x")
        assertThat(ev("1 < tx.n <= 3", env)).isEqualTo(true)
        assertThat(ev("tx.cat in params.cats and 'GOLF' in params.cats", env)).isEqualTo(true)
        assertThat(ev("'a' if tx.flag else 'b'", env)).isEqualTo("a")
        assertThat(ev("7 / 2", env)).isEqualTo(3.5)
        assertThat(ev("7 // 2", env)).isEqualTo(3L)
        assertThat(ev("-7 // 2", env)).isEqualTo(-4L)
        assertThat(ev("-7 % 3", env)).isEqualTo(2L)
        assertThat(ev("tx.amount % 10000 == 0", env)).isEqualTo(true)
        assertThat(ev("-5.5 % 2", env)).isEqualTo(0.5)
        assertThat(ev("round(2.5)", env)).isEqualTo(2L)
        assertThat(ev("round(3.5)", env)).isEqualTo(4L)
        assertThat(ev("round(2.675, 2)", env)).isEqualTo(2.67) // 이진값 그대로 반올림(Python 과 같음)
        assertThat(ev("clip(1.7, 0, 1)", env)).isEqualTo(1L)
        assertThat(ev("clip(0.3, 0, 1)", env)).isEqualTo(0.3)
        assertThat(ev("max(0.8, min(1.0, 2.0 - 0.5))", env)).isEqualTo(1.0)
        assertThat(ev("max(tx.missing, 1)", env)).isNull() // TypeError → None
        assertThat(ev("coalesce(tx.missing, 5)", env)).isEqualTo(5L)
        assertThat(ev("2 ** 10", env)).isEqualTo(1024L)
        assertThat(ev("-2 ** 2", env)).isEqualTo(-4L)
        assertThat(ev("not tx.missing", env)).isEqualTo(true)
        assertThat(ev("'3' < 4", env)).isEqualTo(false) // 비교 TypeError → 거짓
        assertThatThrownBy { ev("1 / 0", env) }.isInstanceOf(ArithmeticException::class.java)
        assertThatThrownBy { ev("'a' + 1", env) }.isInstanceOf(PyOps.PyTypeError::class.java)
    }

    @Test
    @DisplayName("메시지 포맷: {x:,.0f} · {x:.1f} · {x:.0%} · {x:.2g} · 결측 '-' · bool 'True' — Python format 과 같은 글자")
    fun messageFormat() {
        val env: Map<String, Any?> = mapOf(
            "tx" to mapOf(
                "amount" to 1234567.5, "r" to 0.456, "p" to 0.000012345, "b" to true,
                "big" to 1.5e16, "i" to 15L,
            ),
        )
        assertThat(RuleSet.formatMessage("{tx.amount:,.0f}원 {tx.r:.1f} {tx.r:.0%} {tx.p:.2g} {tx.none} {tx.b} {tx.i}", env))
            .isEqualTo("1,234,568원 0.5 46% 1.2e-05 - True 15")
        assertThat(PyFormat.repr(1.5e16)).isEqualTo("1.5e+16")
        assertThat(PyFormat.repr(0.1 + 0.2)).isEqualTo("0.30000000000000004")
        assertThat(PyFormat.repr(100000.0)).isEqualTo("100000.0")
        assertThat(PyFormat.format(0.5, ".0f")).isEqualTo("0") // 짝수 반올림
        assertThat(PyFormat.format(1.5, ".0f")).isEqualTo("2")
    }

    @Test
    @DisplayName("TC-FCD-024 · BR-FCD-009: 4-eyes — 작성자 = 승인자 YAML 거부, 승인 없는 ACTIVE 거부, 작성자 본인 approve 거부 / legal_basis 빈 규칙 거부")
    fun fourEyesAndLegalBasis() {
        val base = Fixtures.text("/fcd/rulesets/fcd-2026.5.0.yaml")
        assertThatThrownBy { RuleSet.parse(base.replace("approved_by: AUD-005", "approved_by: FIN-001"), "fcd") }
            .hasMessageContaining("4-eyes")
        assertThatThrownBy { RuleSet.parse(base.replace("approved_by: AUD-005", "approved_by: null"), "fcd") }
            .hasMessageContaining("ACTIVE ruleset requires approved_by")
        val draft = RuleSet.parse(
            base.replace("status: ACTIVE", "status: DRAFT")
                .replace("approved_by: AUD-005", "approved_by: null").replace("version: 2026.5.0", "version: 2026.9.0"),
            "fcd",
        )
        assertThatThrownBy { draft.approve("FIN-001") }.isInstanceOf(SecurityException::class.java)
        draft.approve("AUD-777")
        assertThat(draft.status()).isEqualTo("ACTIVE")
        // Java text block 과 같게 끝 줄바꿈을 붙인다(trimIndent 는 끝 줄바꿈을 남기지 않음)
        assertThatThrownBy {
            RuleSet.parse(
                """
                ruleset: fcd
                version: 1.0.0
                effective_from: '2026-01-01'
                status: DRAFT
                rules:
                - rule_id: X
                  condition_expr: 'True'
                  legal_basis: []
                """.trimIndent() + "\n",
                "fcd",
            )
        }.hasMessageContaining("legal_basis")
        assertThatThrownBy {
            RuleSet.parse(
                """
                ruleset: fcd
                version: 1.0.1
                effective_from: '2026-01-01'
                status: DRAFT
                rules:
                - rule_id: X
                  condition_expr: "__import__('os').system('x')"
                  legal_basis: [테스트]
                """.trimIndent() + "\n",
                "fcd",
            )
        }.isInstanceOf(PyExpr.ExprError::class.java)
    }

    @Test
    @DisplayName("TC-FCD-018: B7.6 계산 예 — 90점 고위험 / 같은 거래가 야간 현장 일정 3km 이내면 X-SITE-MATCH 완화로 34점 주의")
    fun b76Example() {
        val reg: RuleSetRegistry = Fixtures.registry()
        val sat = LocalDate.of(2026, 9, 5)
        val l3: Map<String, Any?> = mapOf("s3" to 0.97, "top_text" to "합성")
        val ctx: MutableMap<String, Any?> = HashMap(mapOf("d_min_km" to 62.0, "trip_domestic" to false, "on_schedule" to false))
        val hi: ScoreResult = RiskCombiner.score(reg, sat, exampleTx(), ctx, l3, RiskCombiner.ALL_LAYERS, null)
        assertThat(hi.hits.map { it.ruleId })
            .containsExactlyInAnyOrder("R-CAT-RESTRICT", "R-NIGHT", "R-HOLIDAY", "X-SITE-DIST", "L3-ANOMALY")
        assertThat(hi.score).isEqualTo(90)
        assertThat(hi.grade).isEqualTo("고위험")
        val site: MutableMap<String, Any?> = HashMap(
            mapOf(
                "d_min_km" to 3.0, "site_km" to 2.9, "site_match" to true,
                "trip_domestic" to false, "on_schedule" to true,
            ),
        )
        val mit = RiskCombiner.score(reg, sat, exampleTx(), site, l3, RiskCombiner.ALL_LAYERS, null)
        assertThat(mit.mitigations.map { it.ruleId }).containsExactly("X-SITE-MATCH")
        assertThat(mit.score).isEqualTo(34)
        assertThat(mit.grade).isEqualTo("주의")
    }

    @Test
    @DisplayName(
        "TC-FCD-016 · 017: 쪼개기(같은 가맹점 40분 내 280,000+270,000, 1회 한도 300,000) → R-SPLIT · 점수 ≥ 70 · 같은 묶음 / " +
            "금지 업종(BLOCK) → 점수 ≥ 85 고위험",
    )
    fun splitAndBlock() {
        val reg = Fixtures.registry()
        val cards: Map<String, CardInfo> = mapOf(
            "CARD-1" to CardInfo("PERSONAL_ASSIGNED", "ACTIVE", null, 300_000, 450_000, 3_000_000),
        )
        val merchants: Map<String, MerchantInfo> = mapOf(
            "M-HW" to MerchantInfo("(예시)대성공구상사", "HARDWARE", false, "KR", false, false),
            "M-CLUB" to MerchantInfo("(예시)룸라운지", "ENT_CLUB", false, "KR", false, false),
        )
        val txns: MutableList<TxnInput> = ArrayList(
            listOf(
                txn("T1", 1, LocalDateTime.of(2026, 9, 8, 14, 0), 280_000, "M-HW"),
                txn("T2", 2, LocalDateTime.of(2026, 9, 8, 14, 40), 270_000, "M-HW"),
                txn("T3", 3, LocalDateTime.of(2026, 9, 9, 20, 0), 150_000, "M-CLUB"),
            ),
        )
        val rows = L1FeatureBuilder.build(
            txns, cards, merchants, mapOf(), mapOf(),
            reg.resolve(LocalDate.of(2026, 9, 8)).params(), CategoryCatalog.fromClasspath(), HolidayCalendar.fromClasspath(),
        )
        val res: MutableMap<String, ScoreResult> = HashMap()
        for (r in rows) {
            res[r.txn.txnId] = RiskCombiner.score(reg, r.date, r.tx, r.ctx, mapOf(), RiskCombiner.ALL_LAYERS, null)
        }
        for (id in listOf("T1", "T2")) {
            assertThat(res.getValue(id).hits.map { it.ruleId }).contains("R-SPLIT")
            assertThat(res.getValue(id).score).isGreaterThanOrEqualTo(70)
        }
        assertThat(rows[0].tx["split_group"]).isEqualTo("T1").isEqualTo(rows[1].tx["split_group"])
        assertThat(res.getValue("T3").hits.map { it.ruleId }).contains("R-CAT-BLOCK")
        assertThat(res.getValue("T3").score).isGreaterThanOrEqualTo(85)
        assertThat(res.getValue("T3").grade).isEqualTo("고위험")
    }

    @Test
    @DisplayName("월 예산 검토 큐: kk = round_half_even(n·k/1000), 점수 내림차순 안정 정렬(동점은 원래 순서), minScore 미만 제외")
    fun budgetPolicy() {
        val month: MutableList<Candidate> = ArrayList()
        for (i in 0 until 1250) {
            month.add(Candidate("T$i", if (i % 100 == 0) 90 else (if (i % 7 == 0) 40 else 5), i.toLong()))
        }
        assertThat(ReviewBudgetPolicy.budget(1250, 20.0)).isEqualTo(25)
        assertThat(ReviewBudgetPolicy.budget(1125, 20.0)).isEqualTo(22) // 22.5 → 22 (짝수 반올림)
        val sel = ReviewBudgetPolicy.select(month, 20.0, 0)
        assertThat(sel).hasSize(25)
        assertThat(sel.subList(0, 13)).allMatch { c -> c.score == 90 }
        assertThat(sel[0].txnId).isEqualTo("T0")
        assertThat(sel[13].txnId).isEqualTo("T7") // 동점 40점은 원래 순서
        assertThat(ReviewBudgetPolicy.select(month, 20.0, 50)).hasSize(13)
    }

    @Test
    @DisplayName("케이스 상태 머신(A6.2): 허용 전이만, 판정 라벨 → 정당/부당 이벤트, 소명 대기 상태")
    fun caseMachine() {
        assertThat(CaseMachine.next("OPEN", "request")).contains("EXPLANATION_REQUESTED")
        assertThat(CaseMachine.next("OPEN", "resolve_legit")).isEmpty() // 소명 없이 판정 불가
        assertThat(CaseMachine.next("EXPLANATION_REQUESTED", "overdue")).contains("OVERDUE")
        assertThat(CaseMachine.next("OVERDUE", "submit")).contains("SUBMITTED")
        assertThat(CaseMachine.next("SUBMITTED", CaseMachine.resolveEvent("MISUSE"))).contains("RESOLVED_MISUSE")
        assertThat(CaseMachine.next("SUBMITTED", CaseMachine.resolveEvent("FALSE_POSITIVE"))).contains("RESOLVED_LEGIT")
        assertThat(CaseMachine.next("CLOSED", "close")).isEmpty()
        assertThat(CaseMachine.AWAITING_EXPLANATION).contains("OVERDUE", "SUPPLEMENT_REQUESTED")
    }
}
