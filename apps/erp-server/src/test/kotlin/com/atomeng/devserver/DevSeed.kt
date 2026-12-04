package com.atomeng.devserver

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.IsoFields
import java.util.LinkedHashMap
import java.util.UUID

/**
 * 웹 개발용 합성 시드 — 실제 HTTP API 로만 만든다(직접 SQL 없음 — 영업팀장 그룹 · QA 검토자 · 기준 요율도 관리 API).
 * 사람 · 회사 · 금액은 전부 가짜. 사용자 ID 는 apps/erp-web/src/auth/devUsers.ts 와 같다.
 */
class DevSeed(private val base: String, private val evidenceRoot: java.nio.file.Path) {

    private val http: HttpClient = HttpClient.newHttpClient()
    private val om = ObjectMapper()
    private val today: LocalDate = LocalDate.now(ZoneId.of("Asia/Seoul"))

    fun run() {
        log("시작")
        // 0. 직원 대장(HRQ 등록 = core.employee 보장)
        val people = arrayOf<Array<Any?>>(
            arrayOf(EXEC, "D-001", "김임원", "OTHER", null), arrayOf(SALES, "D-002", "박영업", "OTHER", null),
            arrayOf(SALES_LEAD, "D-003", "이영업팀장", "OTHER", null), arrayOf(PM, "D-004", "최책임", "ARCH", "SENIOR"),
            arrayOf(ENG, "D-005", "정참여", "ARCH", "INTER"), arrayOf(QA, "D-006", "한품질", "STRUCT", "SENIOR"),
            arrayOf(AUDITOR, "D-007", "오감사", "OTHER", null), arrayOf(FIN, "D-008", "윤재무", "OTHER", null),
            arrayOf(ADMIN, "D-009", "서경영", "OTHER", null), arrayOf(PM2, "D-010", "문책임", "CIVIL", "MASTER"),
            arrayOf(SYSADMIN, "D-013", "시스템관리", "OTHER", null),
        )
        for (p in people) {
            val b = map("id", p[0], "empNo", p[1], "name", p[2], "field", p[3],
                "employmentType", "FULLTIME", "registeredField", p[4] != null, "hiredOn", "2020-03-02")
            if (p[4] != null) {
                b["initialGrade"] = p[4]
                b["gradeFrom"] = "2020-03-02"
            }
            call("POST", "/api/v1/hrq/employees", b, ADMIN, "ADMIN", null)
        }
        // 묶음 O(2026-12-03): 계약 서명은 등급별 투입 여력이 모자라면 409(SAL-409-020, atom.sal.feasibility.block-on-shortage 기본 true).
        // dev 계정 기술자만으로는 4차 시드의 두 번째 · 세 번째 계약 때 MASTER(특급) 여력이 0 이 되므로 로그인 없는 합성 기술자를 더 둔다.
        for ((i, g) in listOf("MASTER", "MASTER", "SENIOR").withIndex()) {
            call("POST", "/api/v1/hrq/employees", map("id", user(4001 + i), "empNo", "D-4%02d".format(i + 1),
                "name", "(합성) 투입여력${i + 1}", "field", "STRUCT", "employmentType", "FULLTIME", "registeredField", false,
                "hiredOn", "2020-03-02", "initialGrade", g, "gradeFrom", "2020-03-02"), ADMIN, "ADMIN", null)
        }
        // 영업팀장 그룹(할인 한도 10%) · QA 검토자 프로필 — ADMIN 관리 API(V0036 · V0037)
        call("POST", "/api/v1/sal/sales-group-members", map("employeeId", SALES_LEAD, "groupCode", "SALES_LEAD",
            "note", "(합성) 영업1팀장"), ADMIN, "ADMIN", null)
        call("POST", "/api/v1/qar/reviewer-profiles", map("employeeId", QA, "maxOpen", 5,
            "expertise", map("RT_PSD", 3), "qualifications", java.util.List.of("(합성) 건축구조 검토 자격")), ADMIN, "ADMIN", null)

        // 1. 고객 · 영업기회 · 견적 · 계약 → 프로젝트 · 예산 초안(CST, outbox 비동기)
        val client = id(call("POST", "/api/v1/core/clients",
            map("name", "(합성) 한빛자산관리", "clientType", "PRIVATE", "address", "서울시 합성구 예시로 1"),
            SALES, "SALES", null))
        val clientB = id(call("POST", "/api/v1/core/clients", map("name", "(합성) 푸른시설공단", "clientType", "PUBLIC"),
            SALES, "SALES", null))
        val opp = call("POST", "/api/v1/sal/opportunities", map("source", "INQUIRY", "clientId", client,
            "serviceType", "PRECISE_DIAG", "title", "(합성) 한빛타워 정밀안전진단", "ownerId", SALES,
            "expectedAmount", 60000000, "probability", 70), SALES, "SALES", null)
        val oppId = id(opp)
        val v = move(oppId, opp.get("version").asLong(), "QUALIFYING")
        move(oppId, v, "PROPOSING")
        val est = call("POST", "/api/v1/sal/opportunities/$oppId/estimates", feeRequest(0.03), SALES,
            "SALES", null)
        val estId = id(est)
        call("POST", "/api/v1/sal/estimates/$estId:issue", map(), SALES, "SALES", null)
        call("POST", "/api/v1/sal/estimates/$estId:send", map(), SALES, "SALES", null)
        call("POST", "/api/v1/sal/estimates/$estId:accept", map(), SALES, "SALES", null)
        // 제안 기술자(V0078, 묶음 O) — 서명 때 HRQ 지명 기술자 검사가 실제로 돈다. 합성 직원(PM 책임 50% · ENG 참여 100%)
        call("PUT", "/api/v1/sal/opportunities/$oppId/planned-engineers", map("engineers", java.util.List.of(
            map("employeeId", PM, "role", "RESPONSIBLE", "grade", "ADVANCED", "ratio", 0.5, "note", "(합성) 책임기술자"),
            map("employeeId", ENG, "role", "PARTICIPANT", "grade", "INTERMEDIATE", "ratio", 1.0, "note", "(합성) 참여기술자"))),
            SALES, "SALES", "\"v0\"")
        val contract = call("POST", "/api/v1/sal/contracts", map("opportunityId", oppId, "estimateId", estId,
            "title", "(합성) 한빛타워 정밀안전진단 용역", "contractMethod", "PRIVATE_SECTOR",
            "amount", est.get("offerAmount").decimalValue(), "signDate", today.toString(),
            "startDate", today.minusWeeks(3).toString(), "endDate", today.plusDays(100).toString()),
            SALES, "SALES", null)
        val pending = call("POST", "/api/v1/sal/contracts/" + id(contract) + ":approve",
            map("signers", java.util.List.of("(합성) 발주처 대표")), EXEC, "EXEC", etag(contract))
        val signed = call("POST", "/api/v1/sal/contracts/" + id(contract) + ":sign",
            map("signedOn", today.toString()), SALES, "SALES", etag(pending))
        val project = UUID.fromString(signed.get("projectId").asText())

        // 두 번째 영업기회(견적 작성 화면 연습용 — QUALIFYING)
        val opp2 = call("POST", "/api/v1/sal/opportunities", map("source", "REFERRAL", "clientId", client,
            "serviceType", "PRECISE_DIAG", "title", "(합성) 푸른물류센터 정밀점검", "ownerId", SALES), SALES,
            "SALES", null)
        move(id(opp2), opp2.get("version").asLong(), "QUALIFYING")

        // 2. 투입 지정(EXEC) — PM RESP, ENG · PM2 PART
        val from = today.minusMonths(1).toString()
        val to = today.plusMonths(6).toString()
        call("POST", "/api/v1/core/projects/$project/members",
            map("employeeId", PM, "roleInProject", "RESP", "fromDate", from, "toDate", to), EXEC, "EXEC", null)
        call("POST", "/api/v1/core/projects/$project/members",
            map("employeeId", ENG, "roleInProject", "PART", "fromDate", from, "toDate", to), PM, "PM", null)
        call("POST", "/api/v1/core/projects/$project/members",
            map("employeeId", PM2, "roleInProject", "PART", "fromDate", from, "toDate", to), PM, "PM", null)

        // 3. 예산 초안 대기(Relay 500ms) → EXEC 승인 → 진척 10%
        var budgets: JsonNode? = null
        for (i in 0 until 40) {
            budgets = call("GET", "/api/v1/cst/projects/$project/budget-revisions", null, EXEC, "EXEC", null)
            if (budgets.size() > 0) {
                break
            }
            Thread.sleep(250)
        }
        if (budgets != null && budgets.size() > 0) {
            val draft = budgets.get(0)
            // CST-01: 책임기술자(PM) 상신 → EXEC 결재(작성 · 상신자 ≠ 결재자)
            val submitted = call("POST", "/api/v1/cst/projects/" + project + "/budget-revisions/" +
                draft.get("id").asText() + ":submit", map(), PM, "PM",
                "\"v" + draft.get("version").asLong() + "\"")
            val approved = call("POST", "/api/v1/cst/projects/" + project + "/budget-revisions/" +
                draft.get("id").asText() + ":approve", map(), EXEC, "EXEC",
                "\"v" + submitted.get("version").asLong() + "\"")
            for (w in approved.get("wbs")) {
                if (w.get("code").asText().endsWith("-FIELD")) {
                    call("POST", "/api/v1/cst/projects/$project/progress", map("wbsId", w.get("id").asText(),
                        "pctComplete", 10, "reason", "(합성) 현장조사 착수"), PM, "PM", null)
                }
            }
        }

        // 4-0. CST 표준 노임 일 단가(⚠️ 예시 · 합성 값, 실제 노임단가 아님) — ADMIN 초안 → EXEC 승인(4-eyes, V0038).
        //      없으면 승인 타임시트가 원장에 못 올라간다. 마이그레이션에는 값을 넣지 않는다(ADMIN 입력만).
        val std = arrayOf<Array<Any>>(
            arrayOf("JUNIOR", 207000), arrayOf("INTER", 271000), arrayOf("SENIOR", 336000), arrayOf("MASTER", 418000),
        )
        for (r in std) {
            val draft = call("POST", "/api/v1/cst/rates", map("rateKind", "STD_LABOR", "keyCode", r[0],
                "value", r[1], "validFrom", "2000-01-01", "sourceRef", "⚠️ 예시 — (합성) 개발 시드 단가"), ADMIN,
                "ADMIN", null)
            call("POST", "/api/v1/cst/rates/" + id(draft) + ":approve", map(), EXEC, "EXEC", etag(draft))
        }

        // 4. 타임시트 — 지난주 제출 → PM 승인(원가 원장 반영), 이번 주는 비워 둔다
        val lastMon = today.minusWeeks(1).with(DayOfWeek.MONDAY)
        val lastWeek = isoWeek(lastMon)
        val rows = call("PUT", "/api/v1/hrq/timesheets/$ENG/weeks/$lastWeek", map("submit", true,
            "entries", java.util.List.of(
                map("projectId", project, "workDate", lastMon.toString(), "workType", "FIELD", "hours", 8),
                map("projectId", project, "workDate", lastMon.plusDays(1).toString(), "workType", "FIELD",
                    "hours", 8),
                map("projectId", project, "workDate", lastMon.plusDays(2).toString(), "workType", "REPORT",
                    "hours", 6))), ENG, "ENG", null)
        call("POST", "/api/v1/hrq/timesheets/approvals",
            map("entryIds", java.util.List.of(rows.get(0).get("id").asText(), rows.get(1).get("id").asText())), PM, "PM",
            null)

        // 5. 법인카드 — 카드 등록 · 명세서(CSV) 업로드 · 확정(자동 점수) · 검토 큐(THRESHOLD) · 소명 요청 1건
        call("POST", "/api/v1/fcd/cards", map("cardCompany", "ACARD", "pan", luhnPan("999999", "1234"),
            "cardType", "PERSONAL_ASSIGNED", "holderEmployeeId", ENG, "dept", "진단1팀", "limitPerTxn", 300000,
            "limitDaily", 450000, "limitMonthly", 5000000), FIN, "FIN", null)
        val csv = """
                (가상)에이카드 법인카드 이용내역(승인)
                조회기간,합성,출력일,2026.10.19
                이용일자,이용시간,카드번호,승인번호,가맹점명,사업자번호,업종,이용금액,통화,현지금액,비고
                2026.05.06,21:10,999999******1234,31000002,(예시)룸라운지,,유흥주점,"150,000",KRW,,
                2026.05.07,14:00,999999******1234,31000003,(예시)대성공구상사,999-81-00004,철물공구,"280,000",KRW,,
                2026.05.07,14:40,999999******1234,31000004,(예시)대성공구상사,999-81-00004,철물공구,"270,000",KRW,,
                2026.05.12,12:10,999999******1234,31000005,(예시)한식당,999-81-00005,일반음식점,"38,000",KRW,,
                합계,,,,,,,"738,000",,,
                """.trimIndent() + "\n"
        val batch = multipart("/api/v1/fcd/imports", "statement-2026-05.csv", csv.toByteArray(StandardCharsets.UTF_8),
            FIN, "FIN")
        call("POST", "/api/v1/fcd/imports/" + id(batch) + ":commit", map(), FIN, "FIN", null)
        val queue = call("POST", "/api/v1/fcd/review-queue/2026-05:run", map("policy", "THRESHOLD"), FIN, "FIN",
            null)
        if (queue.get("casesOpened").size() > 0) {
            call("POST", "/api/v1/fcd/cases/" + queue.get("casesOpened").get(0).asText() + ":request-explanation",
                map(), FIN, "FIN", null)
        }
        // 6~10. 두 번째 화면 묶음(FAC · EQP · FLD · DEM · PTL) — 모두 API
        DevSeedRound2(this, today, evidenceRoot).run(client, clientB, project)
        // 11~15. 세 번째 화면 묶음(HRQ · CST · FCD · AIP) — 모두 API
        DevSeedRound3(this, today).run(project)
        // 16~19. 네 번째 화면 묶음(SAL 파이프라인 · 공고, 직무 분리 연습, 두 번째 계약 · 예산 초안, DEM 정정 대기) — 모두 API
        DevSeedRound4(this, today).run(client, project)
        // 20. 합성 도면 시트 1장(FAC 도면 그림) + 그 시트를 쓰는 FLD 구역 "1F-도면" — Flutter 현장 화면의 도면 핀
        DevSeedDrawing(this).run(project)
        // 21. 결함 계보(지난 점검 2회 · 회차별 같은 균열 연결 · 진행 그래프) — 모두 API
        DevSeedLineage(this, today).run(project)
        log("완료 — 프로젝트 " + signed.get("projectNo").asText() + " (" + project + ")")
    }

    // ------------------------------------------------------------------ helpers

    private fun move(opp: UUID, version: Long, stage: String): Long {
        return call("POST", "/api/v1/sal/opportunities/$opp:move", map("toStage", stage), SALES, "SALES",
            "\"v$version\"").get("version").asLong()
    }

    private fun feeRequest(discount: Double): MutableMap<String, Any?> {
        return map("asOfDate", today.toString(), "serviceType", "PRECISE_DIAG",
            "facility", map("facilityClass", "BUILDING", "grossAreaM2", 12000.5, "structure", "RC",
                "basementFloors", 1, "floors", 5, "completionYear", 2001, "inUse", true),
            "expenses", java.util.List.of(map("item", "TRAVEL", "quantity", 4, "unitPrice", 150000)),
            "discountRate", discount)
    }

    /**
     * 시드 요청 1건. OIDC 모드 dev 서버([DevServer], ATOM_DEV_AUTH=oidc)면 프로세스마다 새로 만든 시드 키
     * (X-Dev-Seed-Key)를 붙인다 — 그 키가 맞는 요청만 헤더 인증([DevSeedAuth])으로 들어가고, 나머지는 Keycloak 토큰.
     */
    private fun newRequest(path: String): HttpRequest.Builder {
        val b = HttpRequest.newBuilder(URI.create(base + path))
        DevSeedAuth.key()?.let { b.header(DevSeedAuth.HEADER, it) }
        return b
    }

    fun call(method: String, path: String, body: Any?, actor: UUID, roles: String, ifMatch: String?): JsonNode {
        return parse(method, path, send(method, path, body, actor, roles, ifMatch, java.util.Map.of()))
    }

    /** 응답 그대로(상태 · 헤더 확인용) — extra 헤더(X-Client-Org-Id 등) 지정 가능 */
    fun send(
        method: String, path: String, body: Any?, actor: UUID, roles: String, ifMatch: String?,
        extra: Map<String, String>,
    ): HttpResponse<String> {
        val b = newRequest(path).header("X-Actor-Id", actor.toString())
            .header("X-Roles", roles).header("Accept", "application/json")
        if (ifMatch != null) {
            b.header("If-Match", ifMatch)
        }
        extra.forEach { (k, value) -> b.header(k, value) }
        if (body == null) {
            b.method(method, HttpRequest.BodyPublishers.noBody())
        } else {
            b.header("Content-Type", "application/json")
            if ("POST" == method) {
                b.header("Idempotency-Key", UUID.randomUUID().toString())
            }
            b.method(method, HttpRequest.BodyPublishers.ofString(om.writeValueAsString(body)))
        }
        return http.send(b.build(), HttpResponse.BodyHandlers.ofString())
    }

    /** 원문 본문(YAML 등) 요청 — Idempotency-Key 포함 */
    fun sendRaw(
        method: String, path: String, body: String, contentType: String, actor: UUID, roles: String,
    ): HttpResponse<String> {
        val b = newRequest(path).header("X-Actor-Id", actor.toString())
            .header("X-Roles", roles).header("Accept", "application/json").header("Content-Type", contentType)
            .header("Idempotency-Key", UUID.randomUUID().toString())
        return http.send(b.method(method, HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8)).build(),
            HttpResponse.BodyHandlers.ofString())
    }

    /** 원시 바이트 PATCH(FLD tus 업로드) */
    fun patchBytes(path: String, bytes: ByteArray, headers: Map<String, String>, actor: UUID,
                   roles: String): HttpResponse<String> {
        val b = newRequest(path).header("X-Actor-Id", actor.toString())
            .header("X-Roles", roles).header("Accept", "application/json")
            .header("Content-Type", "application/offset+octet-stream")
        headers.forEach { (k, value) -> b.header(k, value) }
        return http.send(b.method("PATCH", HttpRequest.BodyPublishers.ofByteArray(bytes)).build(),
            HttpResponse.BodyHandlers.ofString())
    }

    /** GET 응답의 ETag */
    fun etagOf(path: String, actor: UUID, roles: String): String {
        val r = send("GET", path, null, actor, roles, null, java.util.Map.of())
        if (r.statusCode() >= 300) {
            throw IllegalStateException("GET " + path + " → " + r.statusCode() + " " + r.body())
        }
        return r.headers().firstValue("ETag").orElseThrow()
    }

    fun tree(body: String?): JsonNode {
        return if (body == null || body.isBlank()) om.createObjectNode() else om.readTree(body)
    }

    fun multipart(path: String, filename: String, content: ByteArray, actor: UUID, roles: String): JsonNode {
        val boundary = "----atomdev" + UUID.randomUUID()
        val out = java.io.ByteArrayOutputStream()
        out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"" + filename +
            "\"\r\nContent-Type: text/csv\r\n\r\n").toByteArray(StandardCharsets.UTF_8))
        out.write(content)
        out.write(("\r\n--$boundary--\r\n").toByteArray(StandardCharsets.UTF_8))
        val req = newRequest(path).header("X-Actor-Id", actor.toString())
            .header("X-Roles", roles).header("Content-Type", "multipart/form-data; boundary=$boundary")
            .POST(HttpRequest.BodyPublishers.ofByteArray(out.toByteArray())).build()
        return parse("POST", path, http.send(req, HttpResponse.BodyHandlers.ofString()))
    }

    fun parse(method: String, path: String, r: HttpResponse<String>): JsonNode {
        if (r.statusCode() >= 300) {
            throw IllegalStateException(method + " " + path + " → " + r.statusCode() + " " + r.body())
        }
        val body: String? = r.body()
        return if (body == null || body.isBlank()) om.createObjectNode() else om.readTree(body)
    }

    companion object {

        @JvmStatic
        fun user(n: Int): UUID {
            return UUID.fromString("00000000-0000-7000-8000-%012x".format(n))
        }

        @JvmField val EXEC: UUID = user(1)
        @JvmField val SALES: UUID = user(2)
        @JvmField val SALES_LEAD: UUID = user(3)
        @JvmField val PM: UUID = user(4)
        @JvmField val ENG: UUID = user(5)
        @JvmField val QA: UUID = user(6)
        @JvmField val AUDITOR: UUID = user(7)
        @JvmField val FIN: UUID = user(8)
        @JvmField val ADMIN: UUID = user(9)
        @JvmField val PM2: UUID = user(10)
        @JvmField val SYSADMIN: UUID = user(13)

        private fun isoWeek(d: LocalDate): String {
            return "%d-W%02d".format(d.get(IsoFields.WEEK_BASED_YEAR), d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR))
        }

        /** 합성 PAN(Luhn 유효) — 실제 카드 아님 */
        @JvmStatic
        fun luhnPan(prefix: String, last4: String): String {
            for (mid in 0 until 1_000_000) {
                val pan = prefix + "%06d".format(mid) + last4
                if (luhn(pan)) {
                    return pan
                }
            }
            throw IllegalStateException()
        }

        private fun luhn(s: String): Boolean {
            var sum = 0
            var alt = false
            for (i in s.length - 1 downTo 0) {
                var n = s[i] - '0'
                if (alt) {
                    n *= 2
                    if (n > 9) {
                        n -= 9
                    }
                }
                sum += n
                alt = !alt
            }
            return sum % 10 == 0
        }

        @JvmStatic
        fun etag(n: JsonNode): String {
            return "\"v" + n.get("version").asLong() + "\""
        }

        @JvmStatic
        fun id(n: JsonNode): UUID {
            return UUID.fromString(n.get("id").asText())
        }

        @JvmStatic
        fun map(vararg kv: Any?): MutableMap<String, Any?> {
            val m: MutableMap<String, Any?> = LinkedHashMap()
            var i = 0
            while (i < kv.size) {
                val value = kv[i + 1]
                m[kv[i] as String] = if (value is UUID) value.toString() else value
                i += 2
            }
            return m
        }

        @JvmStatic
        fun log(s: String) {
            println("[dev-seed] $s")
        }
    }
}
