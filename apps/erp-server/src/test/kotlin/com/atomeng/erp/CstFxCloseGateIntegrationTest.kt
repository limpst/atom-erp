package com.atomeng.erp

import com.atomeng.erp.support.FxCloseRates
import com.atomeng.erp.support.IntegrationTestBase
import com.fasterxml.jackson.databind.JsonNode
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

/**
 * 묶음 V(2026-12-04) — ① 월 마감 환율 관문(CST-409-041) ② 외화환산손익 → 더존 계정 매핑(V0081, 4-eyes) · 환산손익 전표(V0082).
 * 환율 · 금액 · 계정 코드 · 프로젝트는 모두 합성 값. 다른 시험과 겹치지 않게 ① CHF · 2034년 ② GBP · 2035년 날짜를 쓴다
 * (매핑은 시행일 2035-01-01 이라 2035년 전 평가 · 마감 시험의 전표에는 쓰이지 않는다).
 */
class CstFxCloseGateIntegrationTest : IntegrationTestBase() {

    lateinit var pm: UUID
    lateinit var fin: UUID

    @BeforeEach
    fun setUp() {
        clock.reset()
        pm = actor()
        fin = actor()
    }

    private fun call(b: MockHttpServletRequestBuilder, actor: UUID, role: String, expect: Int): JsonNode {
        val r = mvc.perform(`as`(b, actor, role)).andExpect(status().`is`(expect)).andReturn()
        val body = r.response.contentAsByteArray
        return if (body.isEmpty()) objectMapper.createObjectNode() else objectMapper.readTree(body)
    }

    private fun fx(cur: String, date: String, rate: String) {
        call(postJson("/api/v1/cst/fx-rates", """{"currency":"$cur","rateDate":"$date","krwPerUnit":$rate,
            "source":"합성 · 수동 고시표 $date"}"""), fin, "FIN", 201)
    }

    /** 외화 계약(원통화 100,000.00, 계약 환율 일자 fxDate) 실행예산 승인 */
    private fun project(cur: String, fxDate: String): Pair<UUID, String> {
        val client = createClient(actor(), "합성 해외발주처-" + UUID.randomUUID())
        val p = call(postJson("/api/v1/core/projects",
            "{\"name\":\"합성 해외 진단 $cur\",\"serviceType\":\"PRECISE_DIAG\",\"clientId\":\"$client\"}"), pm, "PM", 201)
        val id = UUID.fromString(p.get("id").asText())
        jdbc.update("INSERT INTO core.employee(id, emp_no, name, hire_date, created_by, updated_by) VALUES " +
            "(?, ?, '합성PM', DATE '2020-01-01', ?, ?) ON CONFLICT (id) DO NOTHING", pm, "FXG-" + pm.toString().substring(0, 13), pm, pm)
        jdbc.update("INSERT INTO core.project_member(project_id, employee_id, role_in_project, from_date, to_date) " +
            "VALUES (?, ?, 'RESP', DATE '2020-01-01', DATE '2099-12-31') ON CONFLICT DO NOTHING", id, pm)
        val rev = UUID.randomUUID()
        jdbc.update("INSERT INTO cst.budget_revision(id, project_id, rev_no, status, bac_krw, contract_amount_krw, created_by) " +
            "VALUES (?, ?, 0, 'DRAFT', 90000000, 100000000, ?)", rev, id, fin)
        call(put("/api/v1/cst/projects/$id/budget-revisions/$rev/contract-currency").contentType(MediaType.APPLICATION_JSON)
            .content("{\"currency\":\"$cur\",\"amount\":100000.00,\"fxDate\":\"$fxDate\"}").header("If-Match", "\"v0\""),
            pm, "PM", 200)
        jdbc.update("UPDATE cst.budget_revision SET status = 'APPROVED' WHERE id = ?", rev)
        return id to p.get("projectNo").asText()
    }

    @Test
    @DisplayName("월 마감 환율 관문: 외화 계약 통화에 말일 전 7일 안 환율이 없으면 409 CST-409-041(빠진 통화 · 프로젝트) · 아무것도 쓰지 않음 · 넣으면 마감")
    fun closeBlockedWithoutPeriodEndRate() {
        fx("CHF", "2034-01-05", "1500")
        val (prj, prjNo) = project("CHF", "2034-01-05")
        // 외화 계약이 없는 통화(NOK)는 오래된 환율만 있어도 검사하지 않는다
        fx("NOK", "2020-01-02", "120")
        FxCloseRates.prepareChecklist(jdbc, "203403")
        val admin = actor()
        try {
            val blocked = call(postJson("/api/v1/cst/periods/203403:close", "{}"), admin, "ADMIN", 409)
            assertThat(blocked.get("code").asText()).isEqualTo("CST-409-041")
            assertThat(blocked.get("valuationDate").asText()).isEqualTo("2034-03-31")
            assertThat(blocked.get("maxAgeDays").asLong()).isEqualTo(7L)
            val chf = blocked.get("missingRates").first { it.get("currency").asText() == "CHF" }
            assertThat(chf.get("reason").asText()).isEqualTo("STALE_RATE")
            assertThat(chf.get("latestRateDate").asText()).isEqualTo("2034-01-05")
            assertThat(chf.get("staleDays").asLong()).isEqualTo(85L)
            assertThat(chf.get("projects").map { it.get("projectId").asText() }).contains(prj.toString())
            assertThat(chf.get("projects").map { it.get("projectNo").asText() }).contains(prjNo)
            assertThat(blocked.get("missingRates").map { it.get("currency").asText() }).doesNotContain("NOK", "KRW")
            assertThat(blocked.get("detail").asText()).contains("CHF").contains(prjNo)
            // 409 = 롤백: 평가 기록 · 원장 · 기간 상태 모두 그대로
            assertThat(jdbc.queryForObject("SELECT count(*) FROM cst.fx_revaluation WHERE project_id = ?", Long::class.java, prj))
                .isEqualTo(0L)
            assertThat(jdbc.queryForObject("SELECT status FROM cst.accounting_period WHERE period_ym = '203403'", String::class.java))
                .isNotEqualTo("CLOSED")

            // 말일 2일 전 환율을 넣는다. 같은 DB 의 다른 시험 외화 계약(EUR · USD · SGD 등)은 값을 복사해 맞춘다(FxCloseRates 주석)
            fx("CHF", "2034-03-29", "1530")
            assertThat(FxCloseRates.topUp(jdbc, "203403", fin)).doesNotContain("CHF")
            val closed = call(postJson("/api/v1/cst/periods/203403:close", "{}"), admin, "ADMIN", 200)
            assertThat(closed.get("closed").asBoolean()).isTrue()
            val mine = closed.get("fxRevaluations").first { it.get("projectId").asText() == prj.toString() }
            assertThat(mine.get("status").asText()).isEqualTo("POSTED")
            // 100,000.00 × 1,530 = 153,000,000 − 150,000,000 = +3,000,000
            assertThat(mine.at("/revaluation/differenceKrw").decimalValue()).isEqualByComparingTo("3000000")
            // 2034-03 시행 매핑이 없으므로 전표는 FAILED 기록만(마감은 막지 않는다)
            assertThat(mine.at("/voucher/status").asText()).isEqualTo("FAILED")
            assertThat(mine.at("/voucher/errorCode").asText()).isEqualTo("CST-422-081")
        } finally {
            FxCloseRates.reopen(jdbc, "203403")
        }
    }

    @Test
    @DisplayName("계약 환율 일자가 말일 뒤인 외화 계약은 그 달 관문 · 평가 대상이 아니다")
    fun contractFixedAfterPeriodEndIsNotTarget() {
        fx("CHF", "2034-06-10", "1500")
        val (prj, _) = project("CHF", "2034-06-10")
        FxCloseRates.prepareChecklist(jdbc, "203405")
        try {
            FxCloseRates.topUp(jdbc, "203405", fin)
            val closed = call(postJson("/api/v1/cst/periods/203405:close", "{}"), actor(), "ADMIN", 200)
            assertThat(closed.get("closed").asBoolean()).isTrue()
            assertThat(closed.get("fxRevaluations").map { it.get("projectId").asText() }).doesNotContain(prj.toString())
        } finally {
            FxCloseRates.reopen(jdbc, "203405")
        }
    }

    @Test
    @DisplayName("환산손익 계정 매핑: 등록(FIN) → 승인(EXEC, 4-eyes) · 반려 · 중복 · 권한, 매핑 없으면 전표 FAILED · 수동 422, 상대 계정(COUNTER_ASSET)도 매핑 · 승인 뒤 전표 행에 양쪽 계정 코드")
    fun accountMappingAndVoucher() {
        val base = "/api/v1/cst/fx-account-mappings"
        // 권한: PM · 감사는 등록 불가, PM 은 조회도 불가
        call(get(base), pm, "PM", 403)
        val gainBody = """{"effectiveFrom":"2035-01-01","gainLoss":"GAIN","accountCode":"T9901","accountName":"(합성) 외화환산이익",
            "source":"합성 — 회계 담당 확인 전"}"""
        call(postJson(base, gainBody), actor(), "AUDITOR", 403)
        val gain = call(postJson(base, gainBody), fin, "FIN", 201)
        assertThat(gain.get("status").asText()).isEqualTo("PENDING")
        assertThat(gain.get("verified").asBoolean()).isFalse()
        assertThat(gain.get("companyCode").asText()).isEqualTo("ATOM")
        val gainId = gain.get("id").asText()
        // 같은 키 두 번째 등록 → 409
        assertThat(call(postJson(base, gainBody), fin, "FIN", 409).get("code").asText()).isEqualTo("CST-409-081")
        // 승인은 EXEC 만, 같은 사람(등록자)은 403 4-eyes
        call(postJson("$base/$gainId:approve", "{}"), actor(), "FIN", 403)
        assertThat(call(postJson("$base/$gainId:approve", "{}"), fin, "EXEC", 403).get("code").asText()).isEqualTo("CST-403-081")

        // 평가: GBP 100,000.00 @ 1,700 → 2035-01-31 @ 1,750 = +5,000,000. GAIN 매핑이 아직 승인 전 → 전표 FAILED
        fx("GBP", "2035-01-05", "1700")
        val (prj, prjNo) = project("GBP", "2035-01-05")
        fx("GBP", "2035-01-30", "1750")
        val r1 = call(postJson("/api/v1/cst/fx-revaluations:run",
            """{"valuationDate":"2035-01-31","projectId":"$prj","note":"합성 평가"}"""), fin, "FIN", 200)
        val one = r1.get("results").first { it.get("projectId").asText() == prj.toString() }
        assertThat(one.get("status").asText()).isEqualTo("POSTED")
        assertThat(one.at("/voucher/status").asText()).isEqualTo("FAILED")
        assertThat(one.at("/voucher/error").asText()).contains("외화환산이익(GAIN)")
        val revalId = one.at("/revaluation/id").asText()
        val manual = call(postJson("/api/v1/cst/fx-revaluations/$revalId:voucher", "{}"), fin, "FIN", 422)
        assertThat(manual.get("code").asText()).isEqualTo("CST-422-081")
        assertThat(manual.get("missingGainLoss").map { it.asText() }).containsExactly("GAIN")

        // EXEC 승인 → verified, 적용 매핑 조회
        val approved = call(postJson("$base/$gainId:approve", "{}"), actor(), "EXEC", 200)
        assertThat(approved.get("status").asText()).isEqualTo("APPROVED")
        assertThat(approved.get("verified").asBoolean()).isTrue()
        call(postJson("$base/$gainId:approve", "{}"), actor(), "EXEC", 409)
        val eff = call(get("$base/effective").param("date", "2035-01-31"), actor(), "AUDITOR", 200)
        assertThat(eff.at("/gain/accountCode").asText()).isEqualTo("T9901")
        assertThat(eff.get("loss").isNull).isTrue()
        assertThat(eff.get("counterAsset").isNull).isTrue()
        call(postJson("/api/v1/cst/fx-revaluations/$revalId:voucher", "{}"), pm, "PM", 403)

        // 묶음 AA(V0088): 상대 계정(COUNTER_ASSET) 매핑이 없으면 수동 전표도 422 — 무엇이 빠졌는지 missingAccountRoles
        val noCounter = call(postJson("/api/v1/cst/fx-revaluations/$revalId:voucher", "{}"), fin, "FIN", 422)
        assertThat(noCounter.get("code").asText()).isEqualTo("CST-422-081")
        assertThat(noCounter.get("missingAccountRoles").map { it.asText() }).containsExactly("COUNTER_ASSET")
        assertThat(noCounter.get("missingGainLoss").map { it.asText() }).isEmpty()
        // 상대 계정 등록(accountRole) → 같은 4-eyes 승인. 옛 칸 gainLoss 와 다른 값을 같이 보내면 422, 그 밖의 역할 값도 422
        val counterBody = """{"effectiveFrom":"2035-01-01","accountRole":"COUNTER_ASSET","accountCode":"T9903",
            "accountName":"(합성) 외화 계약자산","source":"합성 — 회계 담당 확인 전"}"""
        call(postJson(base, counterBody.replace("\"accountRole\"", "\"gainLoss\":\"GAIN\",\"accountRole\"")), fin, "FIN", 422)
        call(postJson(base, counterBody.replace("COUNTER_ASSET", "COUNTER_LIABILITY")), fin, "FIN", 422)
        val counter = call(postJson(base, counterBody), fin, "FIN", 201)
        assertThat(counter.get("accountRole").asText()).isEqualTo("COUNTER_ASSET")
        assertThat(counter.get("gainLoss").isNull).isTrue()
        assertThat(counter.get("verified").asBoolean()).isFalse()
        assertThat(call(postJson(base, counterBody), fin, "FIN", 409).get("code").asText()).isEqualTo("CST-409-081")
        assertThat(call(postJson("$base/${counter.get("id").asText()}:approve", "{}"), fin, "EXEC", 403).get("code").asText())
            .isEqualTo("CST-403-081")
        call(postJson("$base/${counter.get("id").asText()}:approve", "{}"), actor(), "EXEC", 200)
        assertThat(call(get("$base/effective").param("date", "2035-01-31"), actor(), "AUDITOR", 200).at("/counterAsset/accountCode")
            .asText()).isEqualTo("T9903")
        assertThat(approved.get("accountRole").asText()).isEqualTo("GAIN")
        assertThat(approved.get("gainLoss").asText()).isEqualTo("GAIN")

        // 수동 전표 → 201 SYNCED, 스텁 전표 행에 양쪽 계정 코드(대변 이익 T9901 · 차변 상대 계정 T9903)
        val v = call(postJson("/api/v1/cst/fx-revaluations/$revalId:voucher", "{}"), fin, "FIN", 201)
        assertThat(v.get("status").asText()).isEqualTo("SYNCED")
        assertThat(v.get("docNo").asText()).startsWith("DZ-STUB-203501-FX")
        assertThat(v.get("lines").map { listOf(it.get("side").asText(), it.get("accountCode").asText(), it.get("amountKrw").asText()) })
            .containsExactly(listOf("CREDIT", "T9901", "5000000"), listOf("DEBIT", "T9903", "5000000"))
        assertThat(v.at("/lines/0/memo").asText()).contains("GBP").contains(prjNo)
        // 다시 부르면 200 · 같은 전표
        assertThat(call(postJson("/api/v1/cst/fx-revaluations/$revalId:voucher", "{}"), fin, "FIN", 200).get("docNo").asText())
            .isEqualTo(v.get("docNo").asText())
        assertThat(call(get("/api/v1/cst/fx-revaluations/$revalId/vouchers"), actor(), "AUDITOR", 200).map { it.get("status").asText() })
            .containsExactly("SYNCED", "FAILED")
        assertThat(jdbc.queryForObject("SELECT count(*) FROM cst.fx_reval_voucher WHERE revaluation_id = ?::uuid", Long::class.java, revalId))
            .isEqualTo(2L)   // 수동 422 두 번은 기록을 남기지 않는다(자동 평가의 FAILED 하나 + SYNCED 하나)

        // 손실 매핑: 반려(사유 필수) → 같은 키 다시 등록 → 승인
        val lossBody = """{"effectiveFrom":"2035-01-01","gainLoss":"LOSS","accountCode":"T9902","accountName":"(합성) 외화환산손실"}"""
        val lossWrong = call(postJson(base, lossBody), fin, "FIN", 201).get("id").asText()
        call(postJson("$base/$lossWrong:reject", "{}"), actor(), "EXEC", 422)   // 요청 검증 오류 = 422(공통 problem 규칙)
        assertThat(call(postJson("$base/$lossWrong:reject", """{"reason":"합성 — 코드 확인 필요"}"""), actor(), "EXEC", 200)
            .get("status").asText()).isEqualTo("REJECTED")
        val lossId = call(postJson(base, lossBody), fin, "FIN", 201).get("id").asText()
        call(postJson("$base/$lossId:approve", "{}"), actor(), "EXEC", 200)
        assertThat(call(get(base).param("status", "REJECTED"), fin, "FIN", 200).map { it.get("id").asText() }).contains(lossWrong)

        // 2035-02-28 @ 1,680 → 누계 −2,000,000: 직전 +5,000,000 역분개 + 손실. 자동 전표 SYNCED, 차대 일치
        fx("GBP", "2035-02-27", "1680")
        val r2 = call(postJson("/api/v1/cst/fx-revaluations:run",
            """{"valuationDate":"2035-02-28","projectId":"$prj"}"""), fin, "FIN", 200)
        val two = r2.get("results").first { it.get("projectId").asText() == prj.toString() }
        assertThat(two.at("/voucher/status").asText()).isEqualTo("SYNCED")
        assertThat(two.at("/voucher/lines").map { listOf(it.get("side").asText(), it.get("accountCode").asText(), it.get("amountKrw").asText()) })
            .containsExactly(listOf("DEBIT", "T9901", "5000000"), listOf("DEBIT", "T9902", "2000000"), listOf("CREDIT", "T9903", "7000000"))
        assertThat(jdbc.queryForObject("SELECT count(*) FROM cst.fx_reval_voucher v JOIN cst.fx_revaluation f ON f.id = v.revaluation_id " +
            "WHERE f.project_id = ? AND v.status = 'SYNCED'", Long::class.java, prj)).isEqualTo(2L)
    }
}
