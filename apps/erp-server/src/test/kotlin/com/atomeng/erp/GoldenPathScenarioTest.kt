package com.atomeng.erp

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.util.Hashing
import com.atomeng.common.events.OutboxRelay
import com.atomeng.common.evidence.HashChain
import com.atomeng.erp.fcd.domain.ingest.PanTools
import com.atomeng.erp.fld.domain.Hlc
import com.atomeng.erp.rpt.domain.hwpx.HwpxValidator
import com.atomeng.erp.support.IntegrationTestBase
import com.fasterxml.jackson.databind.JsonNode
import com.github.tomakehurst.wiremock.client.WireMock
import com.github.tomakehurst.wiremock.client.WireMock.equalTo
import com.github.tomakehurst.wiremock.client.WireMock.okJson
import com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.math.RoundingMode
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.IsoFields
import java.util.Arrays
import java.util.Base64
import java.util.HexFormat
import java.util.LinkedHashMap
import java.util.Random
import java.util.UUID
import java.util.concurrent.ThreadLocalRandom
import java.util.function.Predicate
import javax.imageio.ImageIO
import org.apache.pdfbox.Loader
import org.apache.pdfbox.text.PDFTextStripper
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.mock.web.MockMultipartFile
import org.springframework.modulith.core.ApplicationModules
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put

/**
 * 전체 업무 흐름 시험(골든 패스) — 한 회사의 일 하나가 영업부터 정산까지 모듈을 건너가는 과정을
 * <b>공개 HTTP API + 실제 Outbox Relay</b> 로만 재현한다(README 6장 순서도).
 *
 * <ol>
 *   <li>SAL 기회 → 견적(대가 엔진) → 한도 안 할인 → 발행 → 계약 결재(ready-to-sign) → 서명 ⇒ 프로젝트 + CST 실행예산 초안</li>
 *   <li>FAC 주소 조회(WireMock 공공 API) 등록 → 분류 → 점검 주기 계산</li>
 *   <li>HRQ 직원 · 자격 → 프로젝트 투입(책임 · 참여) → 타임시트 제출 · 승인 ⇒ CST 인건비 → 정정 1건 ⇒ 역분개 + 재전기</li>
 *   <li>EQP 검교정 장비 예약 · 반출 · 반납 ⇒ CST 장비 손료</li>
 *   <li>FLD 조사 회차 · 결함 · 측정(장비 id) · 사진 청크 업로드 검증 · 모든 구역 잠금 ⇒ fld.survey.completed</li>
 *   <li>RPT fld::api 스냅샷 · 등급 산정 · HWPX 렌더 · 검토 요청</li>
 *   <li>QAR 검토 라운드 · 자동검사 · 승인 ⇒ RPT 발행 ⇒ FAC 등급 · PTL 공개본</li>
 *   <li>PTL 고객 열람 · 워터마크 다운로드, 다른 고객사는 404</li>
 *   <li>FCD 명세서 CSV(쪼개기 결제 1건) ⇒ 케이스 ⇒ 소명 ⇒ 정산 ⇒ CST 경비 ⇒ 전표 동기화</li>
 *   <li>최종: CST 수익성 · EVM = 인건비 + 장비 + 카드 경비(BigDecimal 정확 일치), 감사 · 증거 해시 체인, PAN 0건,
 *       outbox 전량 처리(DLQ 0), 모듈 경계 위반 0</li>
 * </ol>
 * DB 직접 쓰기는 하지 않는다(시작 시 outbox 비우기만 — 다른 시험이 남긴 이벤트와 섞이지 않게). 모든 데이터는 합성값.
 */
class GoldenPathScenarioTest : IntegrationTestBase() {

    @Autowired
    lateinit var relay: OutboxRelay

    @Autowired
    lateinit var auditLog: AuditLog

    private val stepMillis: MutableMap<String, Long> = LinkedHashMap()
    private var stepStart: Long = 0
    private var stepName: String? = null

    // 사람(합성)
    lateinit var admin: UUID
    lateinit var exec: UUID
    lateinit var fin: UUID
    lateinit var auditor: UUID
    lateinit var sales: UUID
    lateinit var pm: UUID
    lateinit var eng: UUID
    lateinit var qa: UUID
    lateinit var customer: UUID

    @BeforeEach
    fun setUp() {
        clock.reset()
        jdbc.execute("TRUNCATE core.outbox_event, core.outbox_dead")
        admin = actor()
        exec = actor()
        fin = actor()
        auditor = actor()
        customer = actor()
    }

    @AfterEach
    fun tearDown() {
        clock.reset()
    }

    // ================================================================== 시나리오

    @Test
    @DisplayName("골든 패스: SAL → FAC → HRQ → EQP → FLD → RPT → QAR → PTL → FCD → CST 수익성 · EVM 정확 일치, 해시 체인 · PAN 0 · DLQ 0 · 경계 0")
    fun wholeCompanyWorkflow() {
        val t0 = System.nanoTime()
        val today = today()
        val workMon = today.minusWeeks(1).with(DayOfWeek.MONDAY)
        val workTue = workMon.plusDays(1)

        // ------------------------------------------------------------ 0. 사람 (HRQ 수동 등록 = 직원 대장)
        step("0 HRQ 직원 등록")
        sales = hrqEmployee("영업", "OTHER", null)
        pm = hrqEmployee("책임기술자", "ARCH", "SENIOR")
        eng = hrqEmployee("참여기술자", "ARCH", "INTER")
        qa = hrqEmployee("품질검토자", "ARCH", "SENIOR")
        // QA 검토자 등록(관리 API, V0037) — 수동 배정도 활성 검토자 프로필이 있어야 한다(보안 검토 SEC-QAR-02)
        call(
            postJson(
                "/api/v1/qar/reviewer-profiles",
                json(
                    map(
                        "employeeId", qa, "qualifications",
                        java.util.List.of("(합성) 건축구조 검토 자격"),
                    ),
                ),
            ),
            admin, "ADMIN", 201,
        )

        // ------------------------------------------------------------ 1. SAL
        step("1 SAL 기회 → 계약 → 프로젝트 · 예산 초안")
        val client = createClient(sales, "합성발주처-golden-" + UUID.randomUUID())
        val opp = call(
            postJson(
                "/api/v1/sal/opportunities",
                json(
                    map(
                        "source", "INQUIRY", "clientId", client,
                        "serviceType", "PRECISE_DIAG", "title", "합성 골든 정밀점검 문의", "ownerId", sales,
                    ),
                ),
            ),
            sales, "SALES", 201,
        )
        val oppId = id(opp)
        var v = opp.get("version").asLong()
        v = call(
            ifMatch(postJson("/api/v1/sal/opportunities/$oppId:move", json(map("toStage", "QUALIFYING"))), v),
            sales, "SALES", 200,
        ).get("version").asLong()
        call(
            ifMatch(postJson("/api/v1/sal/opportunities/$oppId:move", json(map("toStage", "PROPOSING"))), v),
            sales, "SALES", 200,
        )
        val fee = call(postJson("/api/v1/sal/fee-calculations", json(feeRequest(today, null))), sales, "SALES", 200)
        val subtotal = fee.get("subtotal").decimalValue()
        val est = call(
            postJson(
                "/api/v1/sal/opportunities/$oppId/estimates",
                json(feeRequest(today, BigDecimal("0.03"))),
            ),
            sales, "SALES", 201,
        )
        val estId = id(est)
        assertThat(est.get("subtotal").decimalValue()).isEqualByComparingTo(subtotal) // 대가 엔진 = 견적 합계
        val offer = subtotal.multiply(BigDecimal("0.97")).divide(BigDecimal("1000"), 0, RoundingMode.FLOOR)
            .multiply(BigDecimal("1000"))
        assertThat(est.get("offerAmount").decimalValue()).isEqualByComparingTo(offer) // 천 원 절사
        val issued = call(postJson("/api/v1/sal/estimates/$estId:issue", "{}"), sales, "SALES", 200)
        assertThat(issued.get("status").asText()).isEqualTo("ISSUED") // 3% ≤ SALES 한도 5% → 승인 불요
        call(postJson("/api/v1/sal/estimates/$estId:send", "{}"), sales, "SALES", 200)
        call(postJson("/api/v1/sal/estimates/$estId:accept", "{}"), sales, "SALES", 200)
        val contract = call(
            postJson(
                "/api/v1/sal/contracts",
                json(
                    map(
                        "opportunityId", oppId, "estimateId", estId,
                        "title", "합성 골든 정밀안전점검 용역", "contractMethod", "PRIVATE_SECTOR", "amount", offer,
                        "signDate", today.toString(), "startDate", today.toString(), "endDate", today.plusDays(120).toString(),
                    ),
                ),
            ),
            sales, "SALES", 201,
        )
        val contractId = id(contract)
        val pending = call(
            ifMatch(
                postJson(
                    "/api/v1/sal/contracts/$contractId:approve",
                    json(map("signers", java.util.List.of("합성 발주처 대표"))),
                ),
                contract.get("version").asLong(),
            ),
            exec, "EXEC", 200,
        )
        assertThat(pending.get("status").asText()).isEqualTo("PENDING")
        assertThat(outboxCount("sal.contract.ready-to-sign", null)).isEqualTo(1)
        val signed = call(
            ifMatch(
                postJson(
                    "/api/v1/sal/contracts/$contractId:sign",
                    json(map("signedOn", today.toString())),
                ),
                pending.get("version").asLong(),
            ),
            sales, "SALES", 200,
        )
        assertThat(signed.get("status").asText()).isEqualTo("APPROVED")
        val project = UUID.fromString(signed.get("projectId").asText())
        drain()
        val budgets = call(get("/api/v1/cst/projects/$project/budget-revisions"), exec, "EXEC", 200)
        assertThat(budgets).hasSize(1)
        val draft = budgets.get(0)
        assertThat(draft.get("status").asText()).isEqualTo("DRAFT")
        assertThat(draft.get("revNo").asInt()).isZero()
        assertThat(draft.get("contractAmountKrw").decimalValue()).isEqualByComparingTo(offer)
        // CST-01: DRAFT 직접 결재 409 → 상신(ADMIN) → 상신자 본인 결재 403(maker-checker) → EXEC 결재
        call(
            ifMatch(
                postJson(
                    "/api/v1/cst/projects/" + project + "/budget-revisions/" +
                        draft.get("id").asText() + ":approve",
                    "{}",
                ),
                draft.get("version").asLong(),
            ),
            exec, "EXEC", 409,
        )
        val submitted = call(
            ifMatch(
                postJson(
                    "/api/v1/cst/projects/" + project + "/budget-revisions/" +
                        draft.get("id").asText() + ":submit",
                    "{}",
                ),
                draft.get("version").asLong(),
            ),
            admin, "ADMIN", 200,
        )
        assertThat(submitted.get("status").asText()).isEqualTo("SUBMITTED")
        assertThat(
            call(
                ifMatch(
                    postJson(
                        "/api/v1/cst/projects/" + project + "/budget-revisions/" +
                            draft.get("id").asText() + ":approve",
                        "{}",
                    ),
                    submitted.get("version").asLong(),
                ),
                admin, "ADMIN", 403,
            )
                .get("code").asText(),
        ).isEqualTo("CST-403-002")
        val approvedBudget = call(
            ifMatch(
                postJson(
                    "/api/v1/cst/projects/" + project + "/budget-revisions/" +
                        draft.get("id").asText() + ":approve",
                    "{}",
                ),
                submitted.get("version").asLong(),
            ),
            exec, "EXEC", 200,
        )
        assertThat(approvedBudget.get("status").asText()).isEqualTo("APPROVED")
        val bac = approvedBudget.get("bacKrw").decimalValue()
        var fieldBudget: BigDecimal = BigDecimal.ZERO
        for (w in approvedBudget.get("wbs")) {
            if (w.get("code").asText().endsWith("-FIELD")) {
                assertThat(w.get("milestoneEvent").asText()).isEqualTo("fld.survey.completed")
                fieldBudget = w.get("budgetKrw").decimalValue()
            }
        }
        assertThat(fieldBudget).isPositive()

        // ------------------------------------------------------------ 2. FAC
        step("2 FAC 주소 조회 등록 · 점검 주기")
        val bun = stubPublicRegister("합성로 골든 " + ThreadLocalRandom.current().nextInt(1000, 9999))
        val lookup = call(get("/api/v1/fac/register-lookup").param("address", "합성로 골든 $bun"), pm, "SALES", 200)
        assertThat(lookup.at("/register/available").asBoolean()).isTrue()
        val bld = call(
            postJson(
                "/api/v1/fac/buildings",
                json(
                    map(
                        "lookupAddress", "합성로 골든 $bun",
                        "ownerClientId", client,
                    ),
                ),
            ).header("Idempotency-Key", UUID.randomUUID().toString()),
            pm, "PM", 201,
        )
        val building = id(bld)
        assertThat(bld.get("dataSource").asText()).isEqualTo("REGISTER")
        assertThat(bld.get("status").asText()).isEqualTo("VERIFIED")
        call(
            put("/api/v1/fac/buildings/$building/classification").contentType(MediaType.APPLICATION_JSON)
                .content("{\"sitbeopClass\":\"CLASS2\",\"bmaTarget\":false,\"evidence\":{\"note\":\"합성 근거\"}}"),
            pm, "PM", 200,
        )
        val dues = call(get("/api/v1/fac/buildings/$building/dues"), pm, "PM", 200)
        assertThat(dues).isNotEmpty()
        for (d in dues) {
            assertThat(LocalDate.parse(d.get("dueDate").asText())).isAfter(LocalDate.of(2001, 5, 20)) // 사용승인일 이후
            assertThat(d.get("calcTrace").get("ruleCode").asText()).isNotBlank() // 주기 엔진 근거
        }
        call(
            postJson(
                "/api/v1/fac/buildings/$building/nodes:generate",
                "{\"floorFrom\":1,\"floorTo\":2,\"xGrid\":[\"X1\",\"X2\"],\"yGrid\":[\"Y1\",\"Y2\"],\"memberTypes\":[\"COL\"]}",
            ),
            pm, "PM", 201,
        )
        val tree = call(get("/api/v1/fac/buildings/$building/nodes"), pm, "PM", 200)
        val floor1 = nodeId(tree, "1F")
        val floor2 = nodeId(tree, "2F")
        val col1 = nodeId(tree, "1F-C-X1Y1")
        val col2 = nodeId(tree, "1F-C-X2Y2")
        val col3 = nodeId(tree, "2F-C-X1Y2")

        // ------------------------------------------------------------ 3. HRQ
        step("3 HRQ 자격 · 투입 · 타임시트 ⇒ CST 인건비 · 정정")
        val cred = UUID.fromString(
            call(
                postJson(
                    "/api/v1/hrq/employees/$eng/credentials",
                    "{\"typeCode\":\"SAFETY_DIAG_CERT\",\"certNo\":\"SYN-GOLD-1\",\"acquiredOn\":\"2023-01-01\",\"expiresOn\":\"" +
                        today.plusYears(3) + "\"}",
                ),
                eng, "ENG", 201,
            ).get("id").asText(),
        )
        assertThat(
            call(postJson("/api/v1/hrq/credentials/$cred:approve", "{}"), admin, "ADMIN", 200)
                .get("status").asText(),
        ).isEqualTo("VALID")
        val cred2 = UUID.fromString(
            call(
                postJson(
                    "/api/v1/hrq/employees/$pm/credentials",
                    "{\"typeCode\":\"ARCH_ENG\",\"certNo\":\"SYN-GOLD-2\",\"acquiredOn\":\"2015-01-01\"}",
                ),
                pm, "ENG", 201,
            )
                .get("id").asText(),
        )
        call(postJson("/api/v1/hrq/credentials/$cred2:approve", "{}"), admin, "ADMIN", 200)
        // 투입: 임원이 책임기술자(RESP) 지정 → 책임기술자가 참여기술자(PART) 지정(PM 은 투입된 프로젝트만)
        call(
            postJson(
                "/api/v1/core/projects/$project/members",
                json(
                    map(
                        "employeeId", pm,
                        "roleInProject", "RESP", "fromDate", today.minusDays(30).toString(),
                        "toDate", today.plusDays(150).toString(),
                    ),
                ),
            ),
            exec, "EXEC", 201,
        )
        call(
            postJson(
                "/api/v1/core/projects/$project/members",
                json(
                    map(
                        "employeeId", eng,
                        "roleInProject", "PART", "fromDate", today.minusDays(30).toString(),
                        "toDate", today.plusDays(150).toString(),
                    ),
                ),
            ),
            UUID.randomUUID(), "PM", 403,
        ) // 비투입 PM
        call(
            postJson(
                "/api/v1/core/projects/$project/members",
                json(
                    map(
                        "employeeId", eng,
                        "roleInProject", "PART", "fromDate", today.minusDays(30).toString(),
                        "toDate", today.plusDays(150).toString(),
                    ),
                ),
            ),
            pm, "PM", 201,
        )
        assertThat(call(get("/api/v1/core/projects/$project/members"), pm, "PM", 200)).hasSize(2)
        assertThat(call(get("/api/v1/core/projects/$project"), eng, "ENG", 200).get("pmId").asText())
            .isEqualTo(pm.toString())
        // 단가(없으면 등록) — 기대 원가는 API 로 읽은 단가로 계산
        ensureStdRates()
        val std = stdRates(workMon)
        val isoWeek = "%d-W%02d".format(
            workMon.get(IsoFields.WEEK_BASED_YEAR),
            workMon.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR),
        )
        val week = call(
            put("/api/v1/hrq/timesheets/$eng/weeks/$isoWeek")
                .contentType(MediaType.APPLICATION_JSON).content(
                    json(
                        map(
                            "submit", true, "entries",
                            java.util.List.of(
                                map("projectId", project, "workDate", workMon.toString(), "workType", "FIELD", "hours", 8),
                                map("projectId", project, "workDate", workTue.toString(), "workType", "FIELD", "hours", 8),
                            ),
                        ),
                    ),
                ),
            eng, "ENG", 200,
        )
        assertThat(week.findValuesAsText("status")).containsOnly("SUBMITTED")
        val e1 = week.get(0).get("id").asText()
        val e2 = week.get(1).get("id").asText()
        call(postJson("/api/v1/hrq/timesheets/approvals", json(map("entryIds", java.util.List.of(e1, e2)))), pm, "PM", 200)
        drain()
        var ledger = call(get("/api/v1/cst/projects/$project/ledger"), exec, "EXEC", 200)
        assertThat(ledger).hasSize(2)
        assertThat(ledger.findValuesAsText("sourceType")).containsOnly("TIMESHEET")
        // 정정 1건: 화요일 8h → 6h (PM, Idempotency-Key) ⇒ 역분개 −8h + 재전기 6h
        val key = UUID.randomUUID().toString()
        call(
            postJson("/api/v1/hrq/timesheets/$e2:correct", "{\"hours\":6,\"reason\":\"합성: 현장 조기 종료\"}")
                .header("Idempotency-Key", key),
            pm, "PM", 201,
        )
        drain()
        ledger = call(get("/api/v1/cst/projects/$project/ledger"), exec, "EXEC", 200)
        assertThat(ledger).hasSize(4)
        val types: List<String> = ledger.findValuesAsText("sourceType")
        assertThat(types).containsExactlyInAnyOrder("TIMESHEET", "TIMESHEET", "REVERSAL", "TIMESHEET")
        val interDaily = std["INTER"]!!
        val expectedLabor = labor(interDaily, 8).add(labor(interDaily, 8)).subtract(labor(interDaily, 8))
            .add(labor(interDaily, 6))
        assertThat(sumOf(ledger, "amountKrw")).isEqualByComparingTo(expectedLabor)
        assertThat(sumOf(ledger, "amountStdKrw")).isEqualByComparingTo(expectedLabor) // 실단가 없음 → 표준 대체
        for (r in ledger) {
            if (r.get("sourceType").asText() == "REVERSAL") {
                assertThat(r.get("hours").decimalValue()).isEqualByComparingTo("-8")
                assertThat(r.get("reversalOf").isNull()).isFalse()
            }
        }

        // ------------------------------------------------------------ 4. EQP
        step("4 EQP 예약 · 반출 · 반납 ⇒ CST 장비 손료")
        val eq = call(
            postJson(
                "/api/v1/eqp/equipment",
                json(
                    map(
                        "typeCode", "MSR-CRK", "serialNo",
                        "GOLD-" + UUID.randomUUID().toString().substring(0, 8), "model", "합성 균열폭 측정기",
                        "homeLocation", "합성 장비실",
                    ),
                ),
            ),
            admin, "ADMIN", 201,
        )
        val equipment = id(eq)
        val eqCode = eq.get("code").asText()
        call(
            postJson(
                "/api/v1/eqp/equipment/$equipment/calibrations",
                json(
                    map(
                        "calibratedOn",
                        today.minusDays(100).toString(), "nextDueOn", today.plusDays(265).toString(), "result", "PASS",
                        "certNo", "KC-GOLD-$eqCode", "labName", "합성교정기관", "labAccreditationNo", "KC-000",
                    ),
                ),
            ),
            admin, "ADMIN", 201,
        )
        assertThat(
            call(get("/api/v1/eqp/equipment/$equipment/validity?date=$today"), admin, "ADMIN", 200)
                .get("valid").asBoolean(),
        ).isTrue()
        val equipDaily = BigDecimal("120000")
        approveRate(
            call(
                postJson(
                    "/api/v1/cst/rates",
                    json(
                        map(
                            "rateKind", "EQUIP_DAILY", "keyCode", eqCode,
                            "value", equipDaily, "validFrom", "2000-01-01", "sourceRef", "합성 손료",
                        ),
                    ),
                ),
                admin, "ADMIN", 201,
            ),
        )
        val res = call(
            postJson(
                "/api/v1/eqp/reservations",
                json(
                    map(
                        "equipmentId", equipment, "projectId", project,
                        "from", today.toString(), "to", today.plusDays(3).toString(),
                    ),
                ),
            ),
            eng, "ENG", 201,
        )
        // EQP-01: 승인자 ≠ 신청자, 승인자는 그 프로젝트의 PM(RESP 투입)
        call(postJson("/api/v1/eqp/reservations/" + id(res) + ":approve", "{}"), eng, "ENG", 403)
        call(postJson("/api/v1/eqp/reservations/" + id(res) + ":approve", "{}"), pm, "PM", 200)
        val qr = call(
            postJson("/api/v1/eqp/equipment/$equipment/labels", "{\"rotate\":false}"), admin, "ADMIN",
            200,
        ).get("token").asText()
        val co = call(
            postJson(
                "/api/v1/eqp/checkouts",
                json(
                    map(
                        "clientOpId", UUID.randomUUID(), "qrToken", qr,
                        "projectId", project, "location", map("lat", 37.5251, "lng", 126.9255),
                        "preCheck", map("exterior", "OK", "batteryPct", 90),
                    ),
                ),
            ),
            eng, "ENG", 200,
        )
        assertThat(co.get("reservationId").asText()).isEqualTo(id(res).toString())
        val checkout = UUID.fromString(co.get("checkoutId").asText())
        val ret = call(
            postJson(
                "/api/v1/eqp/checkouts/$checkout/return",
                "{\"postCheck\":{\"abnormal\":false}}",
            ),
            eng, "ENG", 200,
        )
        val usageDays = ret.get("usageDays").asInt()
        assertThat(usageDays).isEqualTo(1)
        drain()
        val expectedEquip = equipDaily.multiply(BigDecimal.valueOf(usageDays.toLong()))
        val eqRow = ledgerRow(project, "EQUIP")
        assertThat(eqRow.get("costElement").asText()).isEqualTo("EQUIP_USE")
        assertThat(eqRow.get("amountKrw").decimalValue()).isEqualByComparingTo(expectedEquip)

        // ------------------------------------------------------------ 5. FLD
        step("5 FLD 회차 · 결함 · 측정 · 사진 · 잠금 ⇒ fld.survey.completed")
        val round = call(
            postJson(
                "/api/v1/fld/rounds",
                json(
                    map(
                        "projectId", project, "buildingId", building,
                        "surveyType", "PRECISE_INSPECTION",
                    ),
                ),
            ),
            pm, "PM", 201,
        )
        val roundId = id(round)
        val zone1 = id(
            call(
                postJson(
                    "/api/v1/fld/rounds/$roundId/zones",
                    json(
                        map(
                            "zoneName", "1F-전체",
                            "floorNodeId", floor1, "assigneeId", eng,
                        ),
                    ),
                ),
                pm, "PM", 201,
            ),
        )
        val zone2 = id(
            call(
                postJson(
                    "/api/v1/fld/rounds/$roundId/zones",
                    json(
                        map(
                            "zoneName", "2F-전체",
                            "floorNodeId", floor2, "assigneeId", eng,
                        ),
                    ),
                ),
                pm, "PM", 201,
            ),
        )
        val device = UUID.randomUUID()
        val d1 = UUID.randomUUID()
        val d2 = UUID.randomUUID()
        val d3 = UUID.randomUUID()
        val pushed = push(
            device, roundId,
            op(d1, "DefectCreated", 0, created(zone1, "CRK", col1)),
            op(d1, "DefectMeasured", 1, measured("width_mm", "0.30", "INSTRUMENT", equipment)),
            op(d1, "DefectMeasured", 2, measured("length_m", "2.40", "VISUAL", null)),
            op(d2, "DefectCreated", 3, created(zone1, "CRK", col2)),
            op(d2, "DefectMeasured", 4, measured("width_mm", "0.20", "INSTRUMENT", equipment)),
            op(d2, "DefectMeasured", 5, measured("length_m", "1.10", "VISUAL", null)),
            op(d3, "DefectCreated", 6, created(zone2, "CRK", col3)),
            op(d3, "DefectMeasured", 7, measured("width_mm", "0.25", "INSTRUMENT", equipment)),
            op(d3, "DefectMeasured", 8, measured("length_m", "1.80", "VISUAL", null)),
        )
        assertThat(pushed.findValuesAsText("status")).containsOnly("ACCEPTED")
        assertThat(pushed.findValuesAsText("calibration")).containsOnly("VALID", "NOT_APPLICABLE") // 육안 = 장비 없음
            .filteredOn(Predicate<String> { "VALID" == it }).hasSize(3)
        // 사진: 청크 3개 + 청크 체크섬 → 서버 SHA-256 재계산 → core 첨부(WORM) · 회차 해시 체인 VERIFIED
        val photo = jpeg(42)
        val photoSha = sha(photo)
        val photoId = UUID.randomUUID()
        push(
            device, roundId,
            op(
                d1, "PhotoAttached", 9,
                "{\"photoId\":\"%s\",\"sha256\":\"%s\",\"kind\":\"NEAR\",\"sizeBytes\":%d}"
                    .format(photoId, photoSha, photo.size),
            ),
        )
        val upload = call(
            postJson(
                "/api/v1/fld/uploads",
                json(
                    map(
                        "photoId", photoId, "roundId", roundId,
                        "defectId", d1, "deviceId", device, "sha256", photoSha, "sizeBytes", photo.size, "kind", "NEAR",
                        "takenAt", clock.instant().toString(),
                    ),
                ),
            ),
            eng, "ENG", 201,
        )
        val uploadId = UUID.fromString(upload.get("uploadId").asText())
        val chunk = (photo.size + 2) / 3
        var last: JsonNode? = null
        var off = 0
        while (off < photo.size) {
            val part = Arrays.copyOfRange(photo, off, Math.min(photo.size, off + chunk))
            last = call(
                patch("/api/v1/fld/uploads/$uploadId").contentType("application/offset+octet-stream")
                    .header("Upload-Offset", off).header(
                        "Upload-Checksum",
                        "sha256 " +
                            Base64.getEncoder().encodeToString(HexFormat.of().parseHex(sha(part))),
                    ).content(part),
                eng, "ENG", 200,
            )
            off += chunk
        }
        assertThat(last!!.get("status").asText()).isEqualTo("COMPLETED")
        assertThat(last.get("photoState").asText()).isEqualTo("VERIFIED")
        assertThat(call(get("/api/v1/fld/photos/$photoId/verify"), pm, "QA", 200).get("result").asText())
            .isEqualTo("MATCH")
        for (z in java.util.List.of(zone1, zone2)) {
            assertThat(call(post("/api/v1/fld/zones/$z/lock"), pm, "PM", 200).get("status").asText())
                .isEqualTo("LOCKED")
        }
        assertThat(outboxCount("fld.survey.completed", roundId)).isEqualTo(1)
        drain()
        assertThat(call(get("/api/v1/fld/rounds/$roundId"), pm, "PM", 200).get("status").asText())
            .isEqualTo("COMPLETED")

        // ------------------------------------------------------------ 6. RPT
        step("6 RPT 스냅샷 · 등급 · HWPX · 검토 요청")
        val report = call(
            postJson(
                "/api/v1/rpt/reports",
                json(
                    map(
                        "projectId", project, "facilityId", building,
                        "reportType", "RT_PRC", "title", "합성 골든 정밀안전점검 보고서", "inspectionDate", today.toString(),
                    ),
                ),
            ),
            pm, "PM", 201,
        )
        val reportId = id(report)
        val rev = UUID.fromString(report.get("currentRevisionId").asText())
        val frozen = call(
            postJson(
                "/api/v1/rpt/reports/$reportId/snapshots",
                json(
                    map(
                        "facilityName", "합성 골든 사옥", "fldRoundId", roundId,
                        "buildings", java.util.List.of(map("code", "B01", "name", "본관", "buildingId", building, "grossAreaM2", 12000.5)),
                        "memberGroups",
                        java.util.List.of(
                            map("buildingCode", "B01", "floorCode", "1F", "memberType", "COLUMN", "memberCount", 4),
                            map("buildingCode", "B01", "floorCode", "2F", "memberType", "COLUMN", "memberCount", 4),
                        ),
                    ),
                ),
            ),
            pm, "PM", 201,
        )
        assertThat(frozen.get("defectCount").asInt()).isEqualTo(3)
        assertThat(frozen.get("blockingCount").asInt()).isZero()
        assertThat(frozen.at("/sourceWatermarks/fld").asText()).isEqualTo("fld::api")
        val composed = call(post("/api/v1/rpt/revisions/$rev/compose"), pm, "PM", 200)
        val grade = composed.get("computedGrade").asText()
        assertThat(grade).matches("[A-E]")
        call(
            put("/api/v1/rpt/revisions/$rev/grade/decision").header(
                "If-Match",
                etag(
                    "/api/v1/rpt/revisions/$rev", pm,
                    "PM",
                ),
            ).contentType(MediaType.APPLICATION_JSON).content(
                json(
                    map(
                        "finalGrade", grade, "reason", "",
                        "evidenceDefectIds", java.util.List.of<Any>(),
                    ),
                ),
            ),
            pm, "PM", 200,
        )
        val render = call(post("/api/v1/rpt/revisions/$rev/render"), pm, "PM", 200)
        assertThat(render.at("/hwpx/tables").asInt()).isPositive()
        val hwpx = mvc.perform(`as`(get("/api/v1/rpt/revisions/$rev/files/report.hwpx"), pm, "PM")).andReturn()
            .response.contentAsByteArray
        assertThat(HwpxValidator.validate(hwpx).errors).isEmpty()
        call(post("/api/v1/rpt/revisions/$rev/review-request"), pm, "PM", 200)
        assertThat(call(post("/api/v1/rpt/revisions/$rev/publish"), pm, "PM", 409).get("code").asText())
            .isEqualTo("RPT-409-001") // QAR 승인 전 발행 불가

        // ------------------------------------------------------------ 7. QAR
        step("7 QAR 검토 · 자동검사 · 승인 ⇒ 발행 ⇒ FAC 등급 · PTL 공개본")
        val review = call(postJson("/api/v1/qar/reviews", "{\"revisionId\":\"$rev\"}"), pm, "PM", 201)
        val reviewId = id(review)
        val run = call(post("/api/v1/qar/reviews/$reviewId/autocheck-runs"), pm, "PM", 201)
        assertThat(run.get("blocking").asInt()).isZero()
        val roundQ = UUID.fromString(review.get("round").get("id").asText())
        answerChecklist(roundQ, "SELF", pm, "PM")
        call(
            post("/api/v1/qar/reviews/$reviewId/submit").header(
                "If-Match",
                etag(
                    "/api/v1/qar/reviews/$reviewId",
                    pm, "PM",
                ),
            ),
            pm, "PM", 200,
        )
        call(post("/api/v1/qar/ai-jobs:run"), qa, "QA", 200)
        assertThat(call(get("/api/v1/qar/reviews/$reviewId"), pm, "PM", 200).get("status").asText())
            .isEqualTo("QA_REVIEWING")
        // QAR-03b: 자기 배정 금지 — QA 팀장(합성 QA 역할)이 배정
        call(
            postJson(
                "/api/v1/qar/rounds/$roundQ/assignments",
                json(
                    map(
                        "stepCode", "QA_REVIEW",
                        "assigneeId", qa,
                    ),
                ),
            ),
            UUID.randomUUID(), "QA", 201,
        )
        answerChecklist(roundQ, "QA", qa, "QA")
        assertThat(
            call(
                postJson("/api/v1/qar/rounds/$roundQ/decision", "{\"decision\":\"PASS\"}")
                    .header("If-Match", etag("/api/v1/qar/reviews/$reviewId", pm, "PM")),
                qa, "QA", 200,
            )
                .get("status").asText(),
        ).isEqualTo("PENDING_APPROVAL")
        // QAR-01: 최종 승인자는 작성 · 제출 · 등급 결정에 참여하지 않은 두 번째 PM(투입 PART)
        val approver = hrqEmployee("최종승인자", "ARCH", "SENIOR")
        call(
            postJson(
                "/api/v1/core/projects/$project/members",
                json(
                    map(
                        "employeeId", approver,
                        "roleInProject", "PART", "fromDate", today.minusDays(30).toString(),
                        "toDate", today.plusDays(150).toString(),
                    ),
                ),
            ),
            exec, "EXEC", 201,
        )
        assertThat(
            call(
                post("/api/v1/qar/reviews/$reviewId/approve").header(
                    "If-Match",
                    etag("/api/v1/qar/reviews/$reviewId", pm, "PM"),
                ),
                pm, "PM", 409,
            ).get("violations").get(0).get("code")
                .asText(),
        ).isEqualTo("QAR_SOD_VIOLATION")
        assertThat(
            call(
                post("/api/v1/qar/reviews/$reviewId/approve").header(
                    "If-Match",
                    etag("/api/v1/qar/reviews/$reviewId", pm, "PM"),
                ),
                approver, "PM", 200,
            ).get("status").asText(),
        )
            .isEqualTo("APPROVED")
        drain()
        val published = call(post("/api/v1/rpt/revisions/$rev/publish"), pm, "PM", 200)
        assertThat(published.get("status").asText()).isEqualTo("PUBLISHED")
        assertThat(published.at("/grade/finalGrade").asText()).isEqualTo(grade)
        drain()
        val grades = call(get("/api/v1/fac/buildings/$building/grades"), pm, "PM", 200)
        assertThat(grades).hasSize(1)
        assertThat(grades.get(0).get("grade").asText()).isEqualTo(grade)
        // 점검 수행(오늘) → 정밀점검 다음 도래일 재계산(오늘 이후), 이전 회차 도래는 수행 완료로 종료
        val duesAfter = call(get("/api/v1/fac/buildings/$building/dues"), pm, "PM", 200)
        assertThat(duesAfter.findValuesAsText("inspectionType")).contains("DETAILED")
        for (d in duesAfter) {
            if (d.get("inspectionType").asText() == "DETAILED") {
                assertThat(LocalDate.parse(d.get("dueDate").asText())).isAfter(today)
                assertThat(LocalDate.parse(d.get("baseDate").asText())).isEqualTo(today)
            }
        }
        assertThat(call(get("/api/v1/sal/opportunities/$oppId"), sales, "SALES", 200).get("stage").asText())
            .isEqualTo("CONTRACTED")
        call(
            postJson("/api/v1/rpt/revisions/$rev/delivery-confirmation", "{\"recipientName\":\"합성 고객 담당자\"}"),
            pm, "PM", 201,
        )
        drain()

        // ------------------------------------------------------------ 8. PTL
        step("8 PTL 고객 열람 · 워터마크 다운로드 · 교차 고객 404")
        val reports = call(asCustomer(get("/api/v1/ptl/reports"), client), null, null, 200)
        assertThat(reports).hasSize(1)
        val pub = id(reports.get(0))
        assertThat(reports.get(0).get("safetyGrade").asText()).isEqualTo(grade)
        assertThat(reports.get(0).get("downloadable").asBoolean()).isTrue()
        val myBuildings = call(asCustomer(get("/api/v1/ptl/buildings"), client), null, null, 200)
        assertThat(myBuildings).hasSize(1)
        assertThat(myBuildings.get(0).get("currentGrade").asText()).isEqualTo(grade)
        val dl = mvc.perform(asCustomer(post("/api/v1/ptl/reports/$pub:download"), client)).andReturn()
        assertThat(dl.response.status).isEqualTo(200)
        val pdf = dl.response.contentAsByteArray
        val downloadId = dl.response.getHeader("X-Download-Id")
        assertThat(dl.response.getHeader("X-Content-SHA256")).isEqualTo(Hashing.sha256Hex(pdf))
        Loader.loadPDF(pdf).use { doc ->
            val text = PDFTextStripper().getText(doc)
            assertThat(text).contains("download-id " + downloadId).contains("customer " + client)
            assertThat(doc.documentInformation.getCustomMetadataValue("AtomCustomerId")).isEqualTo(client.toString())
        }
        // 고객 알림 · 공유 문서: SAL 견적 발행 · 서명 요청, RPT 납품, FAC 등급(모두 이벤트 구독으로 도착)
        val kinds: List<String> = call(asCustomer(get("/api/v1/ptl/notifications"), client), null, null, 200)
            .findValuesAsText("kind")
        assertThat(kinds).contains("ESTIMATE_ISSUED", "REPORT_DELIVERED", "GRADE_RECORDED")
        assertThat(call(asCustomer(get("/api/v1/ptl/sales-documents"), client), null, null, 200).findValuesAsText("kind"))
            .contains("ESTIMATE")
        val otherClient = createClient(sales, "합성타고객-golden-" + UUID.randomUUID())
        assertThat(call(asCustomer(get("/api/v1/ptl/reports"), otherClient), null, null, 200)).isEmpty()
        assertThat(call(asCustomer(get("/api/v1/ptl/reports/$pub"), otherClient), null, null, 404).get("code").asText())
            .isEqualTo("PTL-404-001")
        assertThat(
            call(asCustomer(post("/api/v1/ptl/reports/$pub:download"), otherClient), null, null, 404)
                .get("code").asText(),
        ).isEqualTo("PTL-404-001")

        // ------------------------------------------------------------ 9. FCD
        step("9 FCD 명세서 · 쪼개기 케이스 · 소명 · 정산 ⇒ CST 경비 · 전표")
        val pan = PanTools.luhnComplete(
            "999999" + String.format(
                "%09d",
                ThreadLocalRandom.current()
                    .nextLong(1_000_000_000L),
            ),
        )
        val card = call(
            postJson(
                "/api/v1/fcd/cards",
                json(
                    map(
                        "cardCompany", "ACARD", "pan", pan,
                        "cardType", "PERSONAL_ASSIGNED", "holderEmployeeId", eng, "dept", "진단1팀", "limitPerTxn", 300_000,
                        "limitDaily", 450_000, "limitMonthly", 5_000_000,
                    ),
                ),
            ),
            fin, "FIN", 201,
        )
        assertThat(card.toString()).doesNotContain(pan)
        val day = workTue.format(DateTimeFormatter.ofPattern("yyyy.MM.dd"))
        val ym = YearMonth.from(workTue).toString()
        val csv = acardCsv(
            pan.substring(pan.length - 4),
            java.util.List.of(
                arrayOf(day, "12:05", "81000001", "(예시)골든설렁탕 본점", "999-81-00001", "한식", "12,000"),
                arrayOf(day, "14:00", "81000002", "(예시)골든공구상사", "999-81-00004", "철물공구", "280,000"),
                arrayOf(day, "14:40", "81000003", "(예시)골든공구상사", "999-81-00004", "철물공구", "270,000"),
            ),
        )
        val batch = json(
            mvc.perform(
                `as`(
                    multipart("/api/v1/fcd/imports").file(
                        MockMultipartFile(
                            "file",
                            "acard_golden.csv", "text/csv", csv,
                        ),
                    ),
                    fin, "FIN",
                ),
            ).andReturn(),
        )
        assertThat(batch.get("status").asText()).isEqualTo("VALIDATED")
        assertThat(batch.get("counts").get("NEW").asInt()).isEqualTo(3)
        call(postJson("/api/v1/fcd/imports/" + batch.get("id").asText() + ":commit", "{}"), fin, "FIN", 200)
        val items = call(get("/api/v1/fcd/transactions"), eng, "EMPLOYEE", 200) // 본인 거래만
        assertThat(items).hasSize(3)
        assertThat(items.toString()).doesNotContain(pan)
        val queue = call(
            postJson("/api/v1/fcd/review-queue/$ym:run", "{\"policy\":\"THRESHOLD\"}"),
            fin, "FIN", 200,
        )
        assertThat(queue.get("casesOpened")).hasSize(1) // 쪼개기 묶음 1케이스
        val caseId = UUID.fromString(queue.get("casesOpened").get(0).asText())
        call(postJson("/api/v1/fcd/cases/$caseId:request-explanation", "{}"), fin, "FIN", 200)
        call(
            postJson(
                "/api/v1/fcd/cases/$caseId/explanations",
                "{\"purpose\":\"BUSINESS\",\"text\":\"현장 긴급 안전용품을 두 번에 나눠 구매(합성)\"}",
            ),
            eng, "EMPLOYEE", 201,
        )
        assertThat(
            call(
                postJson(
                    "/api/v1/fcd/cases/$caseId:resolve",
                    "{\"label\":\"LEGIT\",\"reason\":\"긴급 구매 증빙 확인(합성)\"}",
                ),
                auditor, "AUDITOR", 200,
            )
                .get("status").asText(),
        ).isEqualTo("RESOLVED_LEGIT")
        var expectedExpense: BigDecimal = BigDecimal.ZERO
        for (t in items) {
            val amt = t.get("amount_krw").decimalValue().toLong()
            val supply = Math.round(amt / 1.1)
            val lunch = t.get("merchant_name").asText().contains("설렁탕")
            call(
                put("/api/v1/fcd/transactions/" + t.get("id").asText() + "/expense").contentType(MediaType.APPLICATION_JSON)
                    .content(
                        json(
                            map(
                                "accountCode", if (lunch) "MEAL" else "SUPPLIES", "purpose", if (lunch) "현장 중식" else "현장 안전용품",
                                "projectId", project, "supplyAmount", supply, "vatAmount", amt - supply,
                                "vatDeductible", true,
                            ),
                        ),
                    ),
                eng, "EMPLOYEE", 200,
            )
            expectedExpense = expectedExpense.add(BigDecimal.valueOf(supply))
        }
        val expenseReport = call(postJson("/api/v1/fcd/expense-reports/$ym:submit", "{}"), eng, "EMPLOYEE", 200)
            .get("reportId").asText()
        call(postJson("/api/v1/fcd/expense-reports/$expenseReport:approve", "{}"), fin, "FIN", 200)
        assertThat(
            call(postJson("/api/v1/fcd/expense-reports/$expenseReport:post", "{}"), fin, "FIN", 200)
                .get("postedLines"),
        ).hasSize(3)
        drain()
        assertThat(outboxCount("cst.voucher.synced", UUID.fromString(expenseReport))).isEqualTo(3)
        val expenseRows = ledgerRows(project, "EXPENSE")
        assertThat(expenseRows).hasSize(3)
        assertThat(sumOf(expenseRows, "amountKrw")).isEqualByComparingTo(expectedExpense)
        val rep = call(get("/api/v1/fcd/expense-reports/$expenseReport"), eng, "EMPLOYEE", 200)
        assertThat(rep.get("status").asText()).isEqualTo("POSTED")
        for (l in rep.get("lines")) {
            assertThat(l.get("sync_status").asText()).isEqualTo("SYNCED")
            assertThat(l.get("voucher_no").asText()).startsWith("DZ-STUB-") // 더존(스텁) 전표 번호
        }

        // ------------------------------------------------------------ 10. 최종 확인
        step("10 수익성 · EVM · 해시 체인 · PAN · DLQ · 경계")
        val expectedAc = expectedLabor.add(expectedEquip).add(expectedExpense)
        val prof = call(get("/api/v1/cst/projects/$project/profitability"), exec, "EXEC", 200)
        assertThat(prof.get("contractAmountKrw").decimalValue()).isEqualByComparingTo(offer)
        assertThat(prof.get("bacKrw").decimalValue()).isEqualByComparingTo(bac)
        assertThat(prof.get("acKrw").decimalValue()).isEqualByComparingTo(expectedAc)
        assertThat(prof.at("/byElement/LABOR").decimalValue()).isEqualByComparingTo(expectedLabor)
        assertThat(prof.at("/byElement/EQUIP_USE").decimalValue()).isEqualByComparingTo(expectedEquip)
        assertThat(prof.at("/bySource/EXPENSE").decimalValue()).isEqualByComparingTo(expectedExpense)
        assertThat(prof.get("marginKrw").decimalValue()).isEqualByComparingTo(offer.subtract(expectedAc))
        assertThat(prof.get("mandays").decimalValue()).isEqualByComparingTo("1.75") // (8 + 6) / 8
        val evm = call(get("/api/v1/cst/projects/$project/evm?asOf=$today"), exec, "EXEC", 200)
        assertThat(evm.get("acBasis").asText()).isEqualTo("REAL")
        assertThat(evm.at("/result/ac").decimalValue()).isEqualByComparingTo(expectedAc)
        assertThat(evm.at("/result/bac").decimalValue()).isEqualByComparingTo(bac)
        assertThat(evm.at("/result/ev").decimalValue()).isEqualByComparingTo(fieldBudget) // 현장조사 마일스톤 100%
        assertThat(evm.at("/result/cv").decimalValue()).isEqualByComparingTo(fieldBudget.subtract(expectedAc))

        // 해시 체인: 감사 로그 전체 · FLD 회차 증거 체인(core 첨부)
        assertThat(auditLog.verifyChain()).`as`("audit_log 해시 체인 첫 위조 행").isEmpty()
        val chain = call(get("/api/v1/fld/rounds/$roundId/evidence/verify"), pm, "PM", 200)
        assertThat(chain.get("valid").asBoolean()).isTrue()
        assertThat(chain.get("length").asInt()).isEqualTo(1)

        // PAN: 이 시나리오가 쓴 모든 업무 · 감사 · 이벤트 행에 Luhn 통과 카드번호 0건
        for (q in java.util.List.of(
            "SELECT row_to_json(x)::text FROM fcd.card x", "SELECT row_to_json(x)::text FROM fcd.txn x",
            "SELECT row_to_json(x)::text FROM fcd.txn_source x", "SELECT row_to_json(x)::text FROM fcd.import_staging x",
            "SELECT row_to_json(x)::text FROM fcd.import_batch x", "SELECT row_to_json(x)::text FROM fcd.risk_score x",
            "SELECT row_to_json(x)::text FROM fcd.expense_line x", "SELECT row_to_json(x)::text FROM fcd.fcd_case x",
            "SELECT row_to_json(x)::text FROM core.audit_log x",
            "SELECT row_to_json(x)::text FROM core.outbox_event x",
            "SELECT row_to_json(x)::text FROM cst.cost_ledger_entry x",
            "SELECT row_to_json(x)::text FROM cst.voucher_sync x",
        )) {
            val dump = jdbc.queryForList(q, String::class.java).joinToString(" | ")
            assertThat(dump).`as`(q).doesNotContain(pan)
            val scrubbed = dump.replace(Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"), "<uuid>")
                .replace(Regex("[0-9a-f]{32,}"), "<hex>")
                // 수기 등록 건물의 PNU(19자리 순번)는 카드번호가 아니지만 우연히 Luhn 을 통과할 수 있다 → 제외
                .replace(Regex("\"pnu\": \"\\d{19}\""), "\"pnu\": \"<pnu>\"")
            assertThat(PanTools.scanPans(scrubbed)).`as`(q).isEmpty()
        }

        // Outbox: 시나리오가 만든 이벤트 전량 전달 · DLQ 0
        drain()
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core.outbox_event WHERE published_at IS NULL", Int::class.java))
            .isZero()
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core.outbox_dead", Int::class.java)).isZero()
        assertThat(
            jdbc.queryForObject(
                "SELECT count(DISTINCT split_part(event_type, '.', 1)) FROM core.outbox_event",
                Int::class.java,
            ),
        ).`as`("이벤트를 낸 모듈 수").isGreaterThanOrEqualTo(9)

        // 모듈 경계: Spring Modulith verify() (위반 시 예외)
        ApplicationModules.of(ErpServerApplication::class.java).verify()
        stepEnd()

        val total = (System.nanoTime() - t0) / 1_000_000
        val sb = StringBuilder("\n[골든 패스] 단계별 소요(ms)\n")
        for ((k, ms) in stepMillis) {
            sb.append("  ").append(k).append(" : ").append(ms).append('\n')
        }
        sb.append("  합계 : ").append(total).append(" ms")
        System.out.println(sb)
    }

    // ================================================================== 도우미

    private fun step(name: String) {
        stepEnd()
        stepName = name
        stepStart = System.nanoTime()
    }

    private fun stepEnd() {
        val name = stepName
        if (name != null) {
            stepMillis[name] = (System.nanoTime() - stepStart) / 1_000_000
            stepName = null
        }
    }

    private fun today(): LocalDate {
        return LocalDate.now(clock.withZone(SEOUL))
    }

    private fun json(o: Any): String {
        return objectMapper.writeValueAsString(o)
    }

    private fun asCustomer(b: MockHttpServletRequestBuilder, clientId: UUID): MockHttpServletRequestBuilder {
        return b.header("X-Actor-Id", customer.toString()).header("X-Roles", "CUSTOMER")
            .header("X-Client-Org-Id", clientId.toString())
    }

    /** 요청 → 기대 상태 확인 → 본문(JSON). actor 가 null 이면 이미 헤더가 붙은 요청 */
    private fun call(b: MockHttpServletRequestBuilder, actor: UUID?, role: String?, expect: Int): JsonNode {
        val r = mvc.perform(if (actor == null) b else `as`(b, actor, role!!)).andReturn()
        val body = r.response.getContentAsString(StandardCharsets.UTF_8)
        assertThat(r.response.status).`as`(
            "%s %s → %s", r.request.method,
            r.request.requestURI, body,
        ).isEqualTo(expect)
        return if (body.isEmpty()) objectMapper.createObjectNode() else objectMapper.readTree(body)
    }

    private fun etag(url: String, actor: UUID, role: String): String? {
        return mvc.perform(`as`(get(url), actor, role)).andReturn().response.getHeader("ETag")
    }

    /** Relay 를 미전달 이벤트가 없어질 때까지(연쇄 이벤트 포함) */
    private fun drain() {
        repeat(200) {
            val r = relay.pollOnce()
            if (r.published == 0 && r.failed == 0) {
                return
            }
            assertThat(r.failed).`as`("Relay 전달 실패(재시도 대기)").isZero()
        }
    }

    private fun outboxCount(type: String, aggregate: UUID?): Int {
        return if (aggregate == null) {
            jdbc.queryForObject("SELECT count(*) FROM core.outbox_event WHERE event_type = ?", Int::class.java, type)!!
        } else {
            jdbc.queryForObject(
                "SELECT count(*) FROM core.outbox_event WHERE event_type = ? AND aggregate_id = ?",
                Int::class.java, type, aggregate,
            )!!
        }
    }

    /** HRQ 수동 등록(더존 연동 전 직원 대장) — core 직원 행도 함께 생긴다 */
    private fun hrqEmployee(name: String, field: String, grade: String?): UUID {
        val id = UUID.randomUUID()
        val empNo = "G-" + id.toString().substring(0, 8)
        val body = map(
            "id", id, "empNo", empNo, "name", "합성" + name, "field", field,
            "employmentType", "FULLTIME", "registeredField", false, "hiredOn", "2020-01-01",
        )
        if (grade != null) {
            body["initialGrade"] = grade
            body["gradeFrom"] = "2020-01-01"
        }
        call(postJson("/api/v1/hrq/employees", json(body)), admin, "ADMIN", 201)
        return id
    }

    /** 공공 API(도로명주소 · 건축HUB) 합성 응답 — 표제부 1건(지상 5 · 지하 1) */
    private fun stubPublicRegister(keyword: String): String {
        val bun = keyword.substring(keyword.length - 4)
        PUBLIC_API.stubFor(
            WireMock.get(urlPathEqualTo("/juso/addrLinkApi.do")).withQueryParam("keyword", equalTo(keyword))
                .willReturn(
                    okJson(
                        """
                        {"results":{"common":{"errorCode":"0","totalCount":"1"},"juso":[{"roadAddr":"서울 합성구 %s",
                         "jibunAddr":"서울 합성구 골든동 %s","admCd":"1156011000","mtYn":"0","lnbrMnnm":"%s",
                         "lnbrSlno":"7","bdNm":"합성골든빌딩"}]}}""".trimIndent().format(keyword, bun, bun),
                    ),
                ),
        )
        val hub = "{\"response\":{\"header\":{\"resultCode\":\"00\"},\"body\":{\"items\":%s}}}"
        PUBLIC_API.stubFor(
            WireMock.get(urlPathEqualTo("/hub/getBrRecapTitleInfo")).withQueryParam("bun", equalTo(bun))
                .willReturn(okJson(hub.format("\"\""))),
        )
        PUBLIC_API.stubFor(
            WireMock.get(urlPathEqualTo("/hub/getBrTitleInfo")).withQueryParam("bun", equalTo(bun))
                .willReturn(
                    okJson(
                        hub.format(
                            """
                            {"item":{"mgmBldrgstPk":"11560-G%s","bldNm":"합성 골든 사옥","dongNm":"","mainPurpsCdNm":"업무시설",
                             "strctCdNm":"철근콘크리트구조","totArea":"12000.5","grndFlrCnt":"5","ugrndFlrCnt":"1",
                             "useAprDay":"20010520"}}""".trimIndent().format(bun),
                        ),
                    ),
                ),
        )
        PUBLIC_API.stubFor(
            WireMock.get(urlPathEqualTo("/hub/getBrFlrOulnInfo")).withQueryParam("bun", equalTo(bun))
                .willReturn(okJson(hub.format("\"\""))),
        )
        return bun
    }

    /** CST 표준 노임 단가 — 등급별로 없을 때만 ADMIN 이 등록(공유 DB 의 다른 시험과 같은 합성 값) */
    private fun ensureStdRates() {
        val rates = call(get("/api/v1/cst/rates?kind=STD_LABOR"), admin, "ADMIN", 200)
        for (e in STD.entries) {
            if (!rates.findValuesAsText("keyCode").contains(e.key)) {
                approveRate(
                    call(
                        postJson(
                            "/api/v1/cst/rates",
                            json(
                                map(
                                    "rateKind", "STD_LABOR", "keyCode", e.key,
                                    "value", e.value, "validFrom", "2000-01-01", "sourceRef", "합성 테스트 단가",
                                ),
                            ),
                        ),
                        admin, "ADMIN",
                        201,
                    ),
                )
            }
        }
    }

    /** 요율 초안 → EXEC 승인(등록자 ≠ 승인자, V0038) */
    private fun approveRate(draft: JsonNode): JsonNode {
        return call(
            postJson("/api/v1/cst/rates/" + draft.get("id").asText() + ":approve", "{}")
                .header("If-Match", "\"v" + draft.get("version").asLong() + "\""),
            exec, "EXEC", 200,
        )
    }

    /** 근무일에 유효한 등급별 표준 일 단가(API 조회, 승인된 행만) */
    private fun stdRates(on: LocalDate): Map<String, BigDecimal> {
        val out: MutableMap<String, BigDecimal> = LinkedHashMap()
        for (r in call(get("/api/v1/cst/rates?kind=STD_LABOR"), admin, "ADMIN", 200)) {
            if ("APPROVED" != r.get("status").asText()) {
                continue
            }
            val from = LocalDate.parse(r.get("validFrom").asText())
            val to: LocalDate? = if (r.get("validTo").isNull()) null else LocalDate.parse(r.get("validTo").asText())
            if (!on.isBefore(from) && (to == null || on.isBefore(to))) {
                out[r.get("keyCode").asText()] = r.get("value").decimalValue()
            }
        }
        return out
    }

    private fun ledgerRows(project: UUID, sourceType: String): JsonNode {
        val out = objectMapper.createArrayNode()
        for (r in call(get("/api/v1/cst/projects/$project/ledger"), exec, "EXEC", 200)) {
            if (r.get("sourceType").asText() == sourceType) {
                out.add(r)
            }
        }
        return out
    }

    private fun ledgerRow(project: UUID, sourceType: String): JsonNode {
        val rows = ledgerRows(project, sourceType)
        assertThat(rows).hasSize(1)
        return rows.get(0)
    }

    // ------------------------------------------------------------------ FLD 동기화 프로토콜

    private fun created(zone: UUID, type: String, node: UUID): String {
        return """
            {"zoneId":"%s","typeCode":"%s","subtypeCode":"FLEXURE","sheetVersion":1,
             "geomNorm":{"type":"LineString","coords":[[0.412,0.338],[0.455,0.341]]},"locationNodeId":"%s"}"""
            .trimIndent()
            .format(zone, type, node)
    }

    private fun measured(item: String, value: String, method: String, equipment: UUID?): String {
        return """{"item":"%s","value":%s,"unit":"%s","method":"%s"%s,"measuredAt":"%s"}""".format(
            item, value,
            if (item.endsWith("_mm")) "mm" else "m", method, if (equipment == null) "" else ",\"equipmentId\":\"$equipment\"",
            OffsetDateTime.ofInstant(clock.instant(), SEOUL),
        )
    }

    private fun op(defect: UUID, type: String, seq: Int, payload: String): String {
        val hlc = Hlc(clock.instant().toEpochMilli() + seq, 0, "gold").pack()
        return "{\"opId\":\"%s\",\"defectId\":\"%s\",\"eventType\":\"%s\",\"hlc\":\"%s\",\"payload\":%s}"
            .format(UUID.randomUUID(), defect, type, hlc, payload)
    }

    private fun push(device: UUID, round: UUID, vararg ops: String): JsonNode {
        return call(
            postJson(
                "/api/v1/fld/sync/push",
                "{\"deviceId\":\"%s\",\"roundId\":\"%s\",\"clientLastPulledSeq\":0,\"ops\":[%s]}"
                    .format(device, round, ops.joinToString(",")),
            ),
            eng, "ENG", 200,
        )
    }

    // ------------------------------------------------------------------ QAR · FCD

    private fun answerChecklist(roundId: UUID, stage: String, actor: UUID, role: String) {
        val cl = call(get("/api/v1/qar/rounds/$roundId/checklist"), actor, role, 200)
        val missing: MutableList<String> = java.util.ArrayList()
        cl.get(if ("SELF" == stage) "missingSelf" else "missingQa").forEach { n -> missing.add(n.asText()) }
        for (item in cl.get("items")) {
            if (missing.contains(item.get("itemNo").asText())) {
                call(
                    put("/api/v1/qar/rounds/" + roundId + "/checklist/" + item.get("itemId").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stage\":\"" + stage + "\",\"answer\":\"PASS\",\"note\":\"합성 확인\"}"),
                    actor, role, 200,
                )
            }
        }
    }

    companion object {
        private val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")
        private val CP949: Charset = Charset.forName("x-windows-949")

        /** CST 표준 노임 일 단가가 아직 없을 때만 등록(CstIntegrationTest 와 같은 합성 값 ⚠️ 실제 노임단가 아님) */
        private val STD: Map<String, Long> = java.util.Map.of(
            "JUNIOR", 200_000L, "INTER", 250_000L, "SENIOR", 300_000L,
            "MASTER", 380_000L,
        )

        private fun map(vararg kv: Any?): MutableMap<String, Any?> {
            val m: MutableMap<String, Any?> = LinkedHashMap()
            var i = 0
            while (i < kv.size) {
                m[kv[i] as String] = kv[i + 1]
                i += 2
            }
            return m
        }

        private fun id(n: JsonNode): UUID {
            return UUID.fromString(n.get("id").asText())
        }

        private fun ifMatch(b: MockHttpServletRequestBuilder, version: Long): MockHttpServletRequestBuilder {
            return b.header("If-Match", "\"v$version\"")
        }

        private fun feeRequest(asOf: LocalDate, discount: BigDecimal?): MutableMap<String, Any?> {
            val m = map(
                "asOfDate", asOf.toString(), "serviceType", "PRECISE_DIAG",
                "facility",
                map(
                    "facilityClass", "BUILDING", "grossAreaM2", 12000.5, "structure", "RC",
                    "basementFloors", 1, "floors", 5, "completionYear", 2001, "inUse", true,
                ),
                "expenses", java.util.List.of(map("item", "TRAVEL", "quantity", 4, "unitPrice", 150000)),
            )
            if (discount != null) {
                m["discountRate"] = discount
            }
            return m
        }

        private fun nodeId(nodes: JsonNode, code: String): UUID {
            for (n in nodes) {
                if (code == n.get("code").asText()) {
                    return UUID.fromString(n.get("id").asText())
                }
                if (n.has("children")) {
                    try {
                        return nodeId(n.get("children"), code)
                    } catch (ignored: IllegalStateException) {
                        // 다른 가지
                    }
                }
            }
            throw IllegalStateException("위치 노드 없음: $code")
        }

        /** CST 인건비 = 단가 × 시간 ÷ 8, 원 단위 HALF_UP (LaborCost 와 독립 계산) */
        private fun labor(daily: BigDecimal, hours: Int): BigDecimal {
            return daily.multiply(BigDecimal.valueOf(hours.toLong())).divide(BigDecimal("8"), 0, RoundingMode.HALF_UP)
        }

        private fun sumOf(rows: JsonNode, field: String): BigDecimal {
            var s: BigDecimal = BigDecimal.ZERO
            for (r in rows) {
                s = s.add(r.get(field).decimalValue())
            }
            return s
        }

        private fun jpeg(seed: Int): ByteArray {
            val img = BufferedImage(240, 240, BufferedImage.TYPE_INT_RGB)
            val rnd = Random(seed.toLong())
            for (y in 0 until 240) {
                for (x in 0 until 240) {
                    img.setRGB(x, y, Color(rnd.nextInt(256), rnd.nextInt(256), rnd.nextInt(256)).rgb)
                }
            }
            val out = ByteArrayOutputStream()
            ImageIO.write(img, "jpg", out)
            return out.toByteArray()
        }

        private fun sha(b: ByteArray): String {
            return HashChain.sha256(ByteArrayInputStream(b))
        }

        /** 에이카드 승인내역 CSV(CP949 · 제목 2행 · 합계 행) — 카드번호는 마스킹 형식만 */
        private fun acardCsv(pan4: String, rows: List<Array<String>>): ByteArray {
            val sb = StringBuilder("(가상)에이카드 법인카드 이용내역(승인)\r\n조회기간,합성,출력일,합성\r\n")
            sb.append("이용일자,이용시간,카드번호,승인번호,가맹점명,사업자번호,업종,이용금액,통화,현지금액,비고\r\n")
            var total: Long = 0
            for (r in rows) {
                sb.append(
                    arrayOf(
                        r[0], r[1], "999999******" + pan4, r[2], r[3], r[4], r[5], "\"" + r[6] + "\"", "KRW",
                        "", "",
                    ).joinToString(","),
                ).append("\r\n")
                total += r[6].replace(",", "").toLong()
            }
            sb.append("합계,,,,,,,\"").append(String.format("%,d", total)).append("\",,,\r\n")
            return sb.toString().toByteArray(CP949)
        }
    }
}
