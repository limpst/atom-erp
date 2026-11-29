package com.atomeng.erp

import com.atomeng.erp.support.IntegrationTestBase
import com.fasterxml.jackson.databind.JsonNode
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.mock.web.MockMultipartFile
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

/**
 * CST 청구 · 수금 · 통장 대사 통합 시험 (설계 08 Step 12·13, docs/CST_BILLING_COLLECTION_DESIGN.md).
 * 청구 발행 → 입금 등록(멱등) → 짝 후보 점수 → 제안 → 두 사람 규칙 → 확정 → 미수 · aging → 역분개 → 취소. 전부 합성값.
 */
class CstBillingIntegrationTest : IntegrationTestBase() {

    private fun project(pm: UUID, client: UUID): UUID {
        val r = mvc.perform(
            `as`(
                postJson(
                    "/api/v1/core/projects",
                    "{\"name\":\"합성 청구 프로젝트\",\"serviceType\":" +
                        "\"PRECISE_DIAG\",\"clientId\":\"" + client + "\"}",
                ),
                pm, "PM",
            ),
        ).andExpect(status().isCreated()).andReturn()
        return UUID.fromString(json(r).get("id").asText())
    }

    @Test
    @DisplayName("청구 → 입금 → 제안 → 확정(제안자 ≠ 확정자) → 미수 0 → 역분개 → 미수 복귀 → 취소")
    fun billingHappyPathAndFourEyes() {
        val fin = actor()
        val admin = actor()
        val pm = actor()
        val clientName = "합성빌링건설-" + UUID.randomUUID().toString().substring(0, 8)
        val client = createClient(actor(), clientName)
        val project = project(pm, client)

        // 1) 청구 발행: 재무만
        val issue = """
                {"projectId":"%s","clientId":"%s","issueDate":"2026-09-01","supplyKrw":10000000,"vatKrw":1000000,
                 "memo":"합성 1차 기성"}""".trimIndent().format(project, client)
        mvc.perform(`as`(postJson("/api/v1/cst/invoices", issue), actor(), "ENG")).andExpect(status().isForbidden())
        val inv = json(
            mvc.perform(`as`(postJson("/api/v1/cst/invoices", issue), fin, "FIN"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("ISSUED"))
                .andExpect(jsonPath("$.totalKrw").value(11000000)).andReturn(),
        )
        val invoiceId = inv.get("id").asText()
        assertThat(inv.get("invoiceNo").asText()).startsWith("INV-2026-")

        // 2) 입금 등록: 같은 명세서 줄은 한 번만(두 번째는 200 + 같은 id)
        val key = "syn-file:" + UUID.randomUUID()
        val rcp = """
                {"bankAccount":"SYN-운영","valueDate":"2026-09-20","amountKrw":11000000,"payerText":"%s","statementKey":"%s"}""".trimIndent()
            .format(clientName, key)
        val r1 = json(
            mvc.perform(`as`(postJson("/api/v1/cst/receipts", rcp), fin, "FIN"))
                .andExpect(status().isCreated()).andReturn(),
        )
        val r2 = json(
            mvc.perform(`as`(postJson("/api/v1/cst/receipts", rcp), fin, "FIN"))
                .andExpect(status().isOk()).andReturn(),
        )
        assertThat(r2.get("id").asText()).isEqualTo(r1.get("id").asText())
        val receiptId = r1.get("id").asText()

        // 3) 짝 후보: 금액 50 + 이름 30 + 날짜 20 = 100
        val cands = json(
            mvc.perform(
                `as`(
                    get("/api/v1/cst/allocations/candidates").param("asOf", "2026-10-31")
                        .param("minScore", "90"),
                    fin, "FIN",
                ),
            ).andExpect(status().isOk()).andReturn(),
        )
        var found = false
        for (c in cands) {
            if (c.get("invoiceId").asText() == invoiceId && c.get("receiptId").asText() == receiptId) {
                assertThat(c.get("score").asInt()).isEqualTo(100)
                assertThat(c.get("autoCandidate").asBoolean()).isTrue()
                found = true
            }
        }
        assertThat(found).`as`("후보 목록에 합성 청구 · 입금 짝이 있어야 한다").isTrue()

        // 4) 미수(기준일 2026-10-31): 60일 → B 구간, 11,000,000원
        val open = json(
            mvc.perform(`as`(get("/api/v1/cst/receivables/open-items").param("asOf", "2026-10-31"), fin, "FIN"))
                .andExpect(status().isOk()).andReturn(),
        )
        var mine: JsonNode? = null
        for (o in open) {
            if (o.get("invoiceId").asText() == invoiceId) {
                mine = o
            }
        }
        assertThat(mine).isNotNull()
        assertThat(mine!!.get("bucket").asText()).isEqualTo("B_31_60")
        assertThat(mine.get("openKrw").asLong()).isEqualTo(11_000_000L)

        // 5) 제안(재무) → 재무는 확정 권한이 없고, 같은 사람이 ADMIN 역할로 와도 두 사람 규칙으로 거부
        val propose = "{\"invoiceId\":\"%s\",\"receiptId\":\"%s\",\"amountKrw\":11000000}".format(invoiceId, receiptId)
        val prop = json(
            mvc.perform(`as`(postJson("/api/v1/cst/allocations:propose", propose), fin, "FIN"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.matchScore").value(100)).andReturn(),
        )
        val proposalId = prop.get("id").asText()
        mvc.perform(`as`(postJson("/api/v1/cst/allocations:propose", propose), fin, "FIN")).andExpect(status().isConflict())
        mvc.perform(`as`(postJson("/api/v1/cst/allocation-proposals/$proposalId:confirm", "{}"), fin, "FIN"))
            .andExpect(status().isForbidden())
        mvc.perform(`as`(postJson("/api/v1/cst/allocation-proposals/$proposalId:confirm", "{}"), fin, "ADMIN"))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CST-403-010"))

        // 6) 확정(다른 사람, ADMIN) → 미수 목록에서 빠짐
        val alloc = json(
            mvc.perform(
                `as`(
                    postJson("/api/v1/cst/allocation-proposals/$proposalId:confirm", "{}"),
                    admin, "ADMIN",
                ),
            ).andExpect(status().isOk()).andReturn(),
        )
        val allocationId = alloc.get("id").asText()
        mvc.perform(`as`(postJson("/api/v1/cst/allocation-proposals/$proposalId:confirm", "{}"), admin, "ADMIN"))
            .andExpect(status().isConflict())
        val after = json(
            mvc.perform(`as`(get("/api/v1/cst/receivables/open-items").param("asOf", "2026-10-31"), fin, "FIN"))
                .andExpect(status().isOk()).andReturn(),
        )
        for (o in after) {
            assertThat(o.get("invoiceId").asText()).isNotEqualTo(invoiceId)
        }
        // 받은 돈이 남아 있으면 취소 불가
        mvc.perform(`as`(postJson("/api/v1/cst/invoices/$invoiceId:void", "{\"reason\":\"합성 취소 시도\"}"), fin, "FIN"))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CST-409-021"))

        // 7) 역분개(ADMIN) → 미수 복귀, 두 번은 안 됨 → 취소 가능
        mvc.perform(`as`(postJson("/api/v1/cst/allocations/$allocationId:reverse", "{\"reason\":\"합성 오배분\"}"), admin, "ADMIN"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.amountKrw").value(-11000000))
        mvc.perform(`as`(postJson("/api/v1/cst/allocations/$allocationId:reverse", "{\"reason\":\"다시\"}"), admin, "ADMIN"))
            .andExpect(status().isConflict())
        mvc.perform(`as`(postJson("/api/v1/cst/invoices/$invoiceId:void", "{\"reason\":\"합성 취소\"}"), fin, "FIN"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("VOID"))

        // 8) 프로젝트 청구 목록: 책임기술자가 아닌 PM 은 볼 수 없다(범위 PROJECT), 재무는 본다
        mvc.perform(`as`(get("/api/v1/cst/projects/$project/invoices"), actor(), "PM")).andExpect(status().isForbidden())
        mvc.perform(`as`(get("/api/v1/cst/projects/$project/invoices"), fin, "FIN")).andExpect(status().isOk())
            .andExpect(jsonPath("$[0].invoiceNo").value(inv.get("invoiceNo").asText()))

        // 9) 이벤트(Outbox): issued 1 · allocated 2(확정 + 역분개) · settled 1 · reopened 1 · voided 1 — 같은 트랜잭션에 기록
        val expectedEvents = arrayOf(
            arrayOf("cst.invoice.issued", "1"), arrayOf("cst.receipt.allocated", "2"), arrayOf("cst.invoice.settled", "1"),
            arrayOf("cst.invoice.reopened", "1"), arrayOf("cst.invoice.voided", "1"),
        )
        for (e in expectedEvents) {
            val n = jdbc.queryForObject(
                "SELECT count(*) FROM core.outbox_event WHERE event_type = ? AND aggregate_id = ?::uuid",
                Int::class.java, e[0], invoiceId,
            )
            assertThat(n).`as`(e[0]).isEqualTo(e[1].toInt())
        }
        assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM core.outbox_event WHERE event_type = 'cst.invoice.issued' " +
                    "AND payload::text LIKE '%payer%'",
                Int::class.java,
            ),
        ).`as`("payload 에 입금자 표기 없음").isZero()
    }

    @Test
    @DisplayName("독촉: 기준일로 L0·L1·L2 초안을 한 번씩만 만들고, 보류 청구는 건너뛰고, L2 는 다른 사람 결재 뒤에만 발송 기록, 전액 입금되면 취소")
    fun dunningRun() {
        val fin = actor()
        val admin = actor()
        val pm = actor()
        val client = createClient(actor(), "합성독촉건설-" + UUID.randomUUID().toString().substring(0, 8))
        val project = project(pm, client)
        val issue = """
                {"projectId":"%s","clientId":"%s","issueDate":"2026-06-01","supplyKrw":1000000,"vatKrw":100000}""".trimIndent()
            .format(project, client)
        val inv = json(mvc.perform(`as`(postJson("/api/v1/cst/invoices", issue), fin, "FIN")).andExpect(status().isCreated()).andReturn())
        val invoiceId = inv.get("id").asText()
        val held = json(
            mvc.perform(`as`(postJson("/api/v1/cst/invoices", issue.replace("2026-06-01", "2026-05-01")), fin, "FIN"))
                .andExpect(status().isCreated()).andReturn(),
        ).get("id").asText()
        mvc.perform(`as`(postJson("/api/v1/cst/dunning/invoices/$held:hold", "{\"reason\":\"합성 하자 협의 중\"}"), fin, "FIN"))
            .andExpect(status().isOk())

        // 기준일 2026-10-31: 152일 → L0 · L1 · L2 세 초안. 두 번 돌려도 새로 생기지 않는다(멱등)
        mvc.perform(`as`(postJson("/api/v1/cst/dunning:run", "{\"asOf\":\"2026-10-31\"}"), actor(), "ENG")).andExpect(status().isForbidden())
        val r1 = json(
            mvc.perform(`as`(postJson("/api/v1/cst/dunning:run", "{\"asOf\":\"2026-10-31\"}"), fin, "FIN"))
                .andExpect(status().isOk()).andReturn(),
        )
        assertThat(r1.get("skippedOnHold").asInt()).isGreaterThanOrEqualTo(1)
        val r2 = json(
            mvc.perform(`as`(postJson("/api/v1/cst/dunning:run", "{\"asOf\":\"2026-10-31\"}"), fin, "FIN"))
                .andExpect(status().isOk()).andReturn(),
        )
        assertThat(r2.get("created").asInt()).isZero()
        val mine = jdbc.queryForObject("SELECT count(*) FROM cst.dunning_notice WHERE invoice_id = ?::uuid", Int::class.java, invoiceId)
        assertThat(mine).isEqualTo(3)
        assertThat(jdbc.queryForObject("SELECT count(*) FROM cst.dunning_notice WHERE invoice_id = ?::uuid", Int::class.java, held))
            .`as`("보류 청구는 초안 없음").isZero()
        val l2 = jdbc.queryForObject(
            "SELECT id::text FROM cst.dunning_notice WHERE invoice_id = ?::uuid AND level = 'L2'",
            String::class.java, invoiceId,
        )

        // 발송 기록은 결재(APPROVED) 뒤에만. 결재는 초안 작성자(FIN=run 실행자)가 아닌 EXEC · ADMIN
        mvc.perform(`as`(postJson("/api/v1/cst/dunning/notices/$l2:sent", "{\"channel\":\"EMAIL\"}"), fin, "FIN"))
            .andExpect(status().isConflict())
        mvc.perform(`as`(postJson("/api/v1/cst/dunning/notices/$l2:approve", "{}"), fin, "ADMIN"))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CST-403-011"))
        mvc.perform(`as`(postJson("/api/v1/cst/dunning/notices/$l2:approve", "{}"), admin, "ADMIN")).andExpect(status().isOk())
        mvc.perform(`as`(postJson("/api/v1/cst/dunning/notices/$l2:sent", "{\"channel\":\"EMAIL\"}"), fin, "FIN"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("SENT"))
        // 목록(감사 조회 가능)
        mvc.perform(`as`(get("/api/v1/cst/dunning/notices").param("status", "SENT"), actor(), "AUDITOR")).andExpect(status().isOk())
            .andExpect(jsonPath("$[?(@.invoiceId == '" + invoiceId + "')].level").value(org.hamcrest.Matchers.hasItem("L2")))

        // 전액 입금 → 다음 run 에서 남은 초안(L0 · L1 DRAFT)은 CANCELLED, SENT 는 그대로
        val key = "syn-dun:" + UUID.randomUUID()
        val rcp = """
                {"bankAccount":"SYN-운영","valueDate":"2026-10-20","amountKrw":1100000,"payerText":"합성독촉건설","statementKey":"%s"}""".trimIndent()
            .format(key)
        val receiptId = json(
            mvc.perform(`as`(postJson("/api/v1/cst/receipts", rcp), fin, "FIN")).andExpect(status().isCreated()).andReturn(),
        ).get("id").asText()
        val proposalId = json(
            mvc.perform(
                `as`(
                    postJson(
                        "/api/v1/cst/allocations:propose",
                        "{\"invoiceId\":\"%s\",\"receiptId\":\"%s\",\"amountKrw\":1100000}".format(invoiceId, receiptId),
                    ),
                    fin, "FIN",
                ),
            )
                .andExpect(status().isCreated()).andReturn(),
        ).get("id").asText()
        mvc.perform(`as`(postJson("/api/v1/cst/allocation-proposals/$proposalId:confirm", "{}"), admin, "ADMIN")).andExpect(status().isOk())
        val r3 = json(
            mvc.perform(`as`(postJson("/api/v1/cst/dunning:run", "{\"asOf\":\"2026-10-31\"}"), fin, "FIN"))
                .andExpect(status().isOk()).andReturn(),
        )
        assertThat(r3.get("cancelled").asInt()).isGreaterThanOrEqualTo(2)
        assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM cst.dunning_notice WHERE invoice_id = ?::uuid AND status = 'CANCELLED'",
                Int::class.java, invoiceId,
            ),
        ).isEqualTo(2)
        assertThat(jdbc.queryForObject("SELECT status FROM cst.dunning_notice WHERE id = ?::uuid", String::class.java, l2)).isEqualTo("SENT")
    }

    @Test
    @DisplayName("통장 명세 업로드: 입금 줄만 등록 · 출금은 세기만 · 같은 파일 재업로드는 전부 replayed · 재무만")
    fun statementUpload() {
        val fin = actor()
        val tag = UUID.randomUUID().toString().substring(0, 8)
        val csv = "거래일자,구분,거래내용,출금액,입금액,잔액\n" +
            "2026.09.01,입금,합성업로드건설-" + tag + ",0,\"4,400,000\",\"4,400,000\"\n" +
            "2026.09.03,출금,9월 급여 지급,\"1,000,000\",0,\"3,400,000\"\n" +
            "2026.09.10,입금,합성업로드관리단-" + tag + ",,\"2,200,000\",\"5,600,000\"\n"
        val data = csv.toByteArray(java.nio.charset.Charset.forName("MS949"))
        val f = MockMultipartFile("file", "synthetic.csv", "text/csv", data)
        mvc.perform(`as`(multipart("/api/v1/cst/receipts:upload").file(f).param("bankAccount", "SYN-운영"), actor(), "ENG"))
            .andExpect(status().isForbidden())
        val r1 = json(
            mvc.perform(`as`(multipart("/api/v1/cst/receipts:upload").file(f).param("bankAccount", "SYN-운영"), fin, "FIN"))
                .andExpect(status().isOk()).andReturn(),
        )
        assertThat(r1.get("encoding").asText()).isEqualTo("MS949")
        assertThat(r1.get("inflowLines").asInt()).isEqualTo(2)
        assertThat(r1.get("outflowLines").asInt()).isEqualTo(1)
        assertThat(r1.get("registered").asInt()).isEqualTo(2)
        assertThat(r1.get("replayed").asInt()).isZero()
        assertThat(r1.get("balanceMismatchRows").size()).isZero()
        val r2 = json(
            mvc.perform(`as`(multipart("/api/v1/cst/receipts:upload").file(f).param("bankAccount", "SYN-운영"), fin, "FIN"))
                .andExpect(status().isOk()).andReturn(),
        )
        assertThat(r2.get("registered").asInt()).isZero()
        assertThat(r2.get("replayed").asInt()).isEqualTo(2)
        assertThat(jdbc.queryForObject("SELECT count(*) FROM cst.bank_receipt WHERE payer_text LIKE ?", Int::class.java, "%" + tag + "%"))
            .isEqualTo(2)
        mvc.perform(
            `as`(
                multipart("/api/v1/cst/receipts:upload").file(
                    MockMultipartFile(
                        "file", "x.csv", "text/csv",
                        "a,b\n1,2\n".toByteArray(java.nio.charset.Charset.defaultCharset()),
                    ),
                ).param("bankAccount", "SYN-운영"),
                fin, "FIN",
            ),
        ).andExpect(status().isUnprocessableEntity())
        // 줄 원장: 3줄 저장(입금 2 = 매출입금 제안, 출금 1 '9월 급여 지급' = 급여 제안), 재업로드엔 0
        assertThat(r1.get("linesStored").asInt()).isEqualTo(3)
        assertThat(r1.get("suggested").asInt()).isEqualTo(3)
        assertThat(r1.get("autoClassified").asInt()).isZero()
        assertThat(r2.get("linesStored").asInt()).isZero()
        val lines = json(
            mvc.perform(
                `as`(
                    get("/api/v1/cst/bank-lines").param("from", "2026-09-01").param("to", "2026-09-30")
                        .param("unclassifiedOnly", "true").param("direction", "OUT"),
                    fin, "FIN",
                ),
            ).andExpect(status().isOk()).andReturn(),
        )
        var salary: JsonNode? = null
        for (n in lines) {
            if (n.get("memoText").asText() == "9월 급여 지급" && n.get("bankAccount").asText() == "SYN-운영") {
                salary = n
            }
        }
        assertThat(salary).isNotNull()
        assertThat(salary!!.get("suggestedAcct").asText()).isEqualTo("급여")
        val lineId = UUID.fromString(salary.get("id").asText())
        mvc.perform(`as`(postJson("/api/v1/cst/bank-lines/$lineId:classify", "{\"acct\":\"급여\"}"), actor(), "ENG"))
            .andExpect(status().isForbidden())
        mvc.perform(`as`(postJson("/api/v1/cst/bank-lines/$lineId:classify", "{\"acct\":\"없는계정\"}"), fin, "FIN"))
            .andExpect(status().isUnprocessableEntity())
        val done = json(
            mvc.perform(`as`(postJson("/api/v1/cst/bank-lines/$lineId:classify", "{\"acct\":\"급여\"}"), fin, "FIN"))
                .andExpect(status().isOk()).andReturn(),
        )
        assertThat(done.get("confirmedAcct").asText()).isEqualTo("급여")
        mvc.perform(`as`(postJson("/api/v1/cst/bank-lines/$lineId:classify", "{\"acct\":\"4대보험\"}"), fin, "FIN"))
            .andExpect(status().isConflict())
        mvc.perform(
            `as`(
                postJson("/api/v1/cst/bank-lines/$lineId:classify", "{\"acct\":\"4대보험\",\"force\":true,\"reason\":\"합성 정정\"}"),
                fin, "FIN",
            ),
        )
            .andExpect(status().isOk())
        val sum = json(
            mvc.perform(`as`(get("/api/v1/cst/bank-lines/summary").param("from", "2026-09-01").param("to", "2026-09-30"), fin, "FIN"))
                .andExpect(status().isOk()).andReturn(),
        )
        assertThat(sum.toString()).contains("4대보험")
    }
}
