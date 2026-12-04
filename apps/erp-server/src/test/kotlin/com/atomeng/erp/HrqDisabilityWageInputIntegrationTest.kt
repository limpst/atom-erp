package com.atomeng.erp

import com.atomeng.erp.support.IntegrationTestBase
import com.fasterxml.jackson.databind.JsonNode
import java.util.Base64
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.http.MediaType
import org.springframework.mock.web.MockMultipartFile
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

/**
 * 묶음 Q(2026-12-03, V0079 · V0080) — 장애 정보 · 월 임금 입력 API · CSV 일괄 업로드.
 * 입력 ADMIN 만 · 조회 ADMIN · AUDITOR · 장애 정보 접근마다 감사(VIEW_PII · CREATE · UPDATE) · 응답에 장애 정도 최소 노출 · 이력 보존.
 * 표준사업장 지표 시험(1990년대)과 섞이지 않게 2001년 입사 합성 직원 · 2001년 임금만 쓴다.
 */
class HrqDisabilityWageInputIntegrationTest : IntegrationTestBase() {

    private val admin: UUID = UUID.randomUUID()

    private fun call(b: MockHttpServletRequestBuilder, role: String, expect: Int, who: UUID = admin): JsonNode {
        val r = mvc.perform(`as`(b, who, role)).andExpect(status().`is`(expect)).andReturn()
        val bytes = r.response.contentAsByteArray
        return if (bytes.isEmpty()) objectMapper.createObjectNode() else objectMapper.readTree(bytes)
    }

    private fun body(b: MockHttpServletRequestBuilder, m: Map<String, Any?>): MockHttpServletRequestBuilder =
        b.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(m))

    /** 합성 직원(2001-01-01 입사) → id */
    private fun employee(no: String): UUID {
        val id = UUID.randomUUID()
        jdbc.update("INSERT INTO core.employee(id, emp_no, name, hire_date, created_by, updated_by) VALUES (?, ?, ?, DATE '2001-01-01', ?, ?)",
            id, no, "합성입력$no", id, id)
        jdbc.update(
            "INSERT INTO hrq.employee(id, emp_no, name, field, employment_type, status, hired_on, created_by, updated_by) " +
                "VALUES (?, ?, ?, 'OTHER', 'FULLTIME', 'ACTIVE', DATE '2001-01-01', ?, ?)",
            id, no, "합성입력$no", id, id,
        )
        return id
    }

    private fun no(prefix: String) = prefix + UUID.randomUUID().toString().substring(0, 6)

    private fun audits(targetId: UUID): List<Map<String, Any?>> = jdbc.queryForList(
        "SELECT action, target_type, coalesce(after_json::text, '') AS after FROM core.audit_log WHERE target_id = ? ORDER BY id", targetId)

    @Test
    @DisplayName("장애 정보: ADMIN 등록 · 수정 · 종료 → 이벤트 3개(덮어쓰지 않음, 암호문) · 쓰기 응답 · 감사에 장애 정도 없음 · revision 충돌 · 권한")
    fun disabilityLifecycle() {
        val e = employee(no("QD-"))
        val base = "/api/v1/hrq/employees/$e/disability"
        val reg = call(body(post(base), mapOf("severity" to "SEVERE", "recognizedOn" to "2001-03-01")), "ADMIN", 201)
        assertThat(reg.get("revision").asInt()).isEqualTo(1)
        assertThat(reg.toString()).doesNotContain("SEVERE").doesNotContain("severity")
        call(body(post(base), mapOf("severity" to "MILD", "recognizedOn" to "2001-03-01")), "ADMIN", 409)
            .also { assertThat(it.get("code").asText()).isEqualTo("HRQ-409-005") }

        // 권한: 입력은 ADMIN 만, 조회는 ADMIN · AUDITOR
        call(body(post(base), mapOf("severity" to "SEVERE", "recognizedOn" to "2001-03-01")), "AUDITOR", 403)
        call(body(put(base), mapOf("severity" to "MILD", "recognizedOn" to "2001-03-01", "reason" to "x")), "EXEC", 403)
        call(get(base), "EXEC", 403)
        call(get("/api/v1/hrq/disability-profiles"), "PM", 403)

        call(body(put(base), mapOf("severity" to "MILD", "recognizedOn" to "2001-03-01")), "ADMIN", 422)   // 사유 없음
        val upd = call(body(put(base), mapOf("severity" to "MILD", "recognizedOn" to "2001-03-01", "reason" to "재판정 결과", "revision" to 1)),
            "ADMIN", 200)
        assertThat(upd.get("revision").asInt()).isEqualTo(2)
        call(body(put(base), mapOf("severity" to "SEVERE", "recognizedOn" to "2001-03-01", "reason" to "늦은 화면", "revision" to 1)), "ADMIN", 409)
            .also { assertThat(it.get("code").asText()).isEqualTo("HRQ-409-006") }
        call(body(post("$base:end"), mapOf("endOn" to "2001-02-01", "reason" to "시작 전 종료")), "ADMIN", 422)
        val end = call(body(post("$base:end"), mapOf("endOn" to "2001-12-31", "reason" to "인정 기간 만료", "revision" to 2)), "ADMIN", 200)
        assertThat(end.get("event").asText()).isEqualTo("END")
        assertThat(end.get("validTo").asText()).isEqualTo("2001-12-31")

        val d = call(get(base), "AUDITOR", 200)
        val p = d.get("profile")
        assertThat(p.get("severity").asText()).isEqualTo("MILD")
        assertThat(p.get("maskedName").asText()).doesNotContain("합성입력")
        assertThat(p.get("events").map { it.get("event").asText() + it.get("revision").asInt() + ":" + it.get("severity").asText() })
            .containsExactly("END3:MILD", "UPDATE2:MILD", "REGISTER1:SEVERE")
        val enc = jdbc.queryForList("SELECT severity_enc FROM hrq.disability_profile_event WHERE employee_id = ?", String::class.java, e)
        assertThat(enc).hasSize(3).allMatch { it.startsWith("pii:v1:") && !it.contains("SEVERE") && !it.contains("MILD") }

        val list = call(get("/api/v1/hrq/disability-profiles"), "ADMIN", 200)
        val row = list.first { it.get("employeeId").asText() == e.toString() }
        assertThat(row.has("severity")).isFalse()
        assertThat(row.get("active").asBoolean()).isFalse()   // 2001-12-31 종료

        val a = audits(e)
        assertThat(a.map { it["action"].toString() + "/" + it["target_type"] })
            .containsExactly("CREATE/DisabilityProfile", "UPDATE/DisabilityProfile", "UPDATE/DisabilityProfile", "VIEW_PII/DisabilityProfile")
        assertThat(a.map { it["after"].toString() }).allMatch { !it.contains("SEVERE") && !it.contains("MILD") }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core.audit_log WHERE action = 'VIEW_PII' AND target_type = 'DisabilityProfileList' " +
            "AND actor_id = ?", Int::class.javaObjectType, admin)).isEqualTo(1)
    }

    @Test
    @DisplayName("근거 문서: PDF 업로드 → 파일 이름 · 내용 암호문 · 응답에 이름 없음, 등록에 연결, 받기(VIEW_PII) 원본 같음, 형식 · 다른 직원 문서 거절")
    fun evidenceEncryptedAndAudited() {
        val e = employee(no("QE-"))
        val other = employee(no("QE-"))
        val pdf = "%PDF-1.4\n% synthetic evidence\n%%EOF\n".toByteArray()
        val up = call(multipart("/api/v1/hrq/employees/$e/disability/evidence")
            .file(MockMultipartFile("file", "합성_장애인증명서.pdf", "application/pdf", pdf)), "ADMIN", 201)
        assertThat(up.get("mimeType").asText()).isEqualTo("application/pdf")
        assertThat(up.toString()).doesNotContain("증명서")
        val evId = UUID.fromString(up.get("id").asText())
        val stored = jdbc.queryForMap("SELECT file_name_enc, content_enc FROM hrq.disability_evidence WHERE id = ?", evId)
        assertThat(stored["file_name_enc"].toString()).startsWith("pii:v1:").doesNotContain("증명서")
        assertThat(stored["content_enc"].toString()).startsWith("pii:v1:").doesNotContain(Base64.getEncoder().encodeToString(pdf).take(12))

        call(multipart("/api/v1/hrq/employees/$e/disability/evidence")
            .file(MockMultipartFile("file", "x.exe", "application/octet-stream", "MZ synthetic".toByteArray())), "ADMIN", 422)
        call(multipart("/api/v1/hrq/employees/$e/disability/evidence")
            .file(MockMultipartFile("file", "a.pdf", "application/pdf", pdf)), "AUDITOR", 403)
        call(body(post("/api/v1/hrq/employees/$other/disability"), mapOf("severity" to "MILD", "recognizedOn" to "2001-01-01", "evidenceId" to evId)),
            "ADMIN", 422)
        val reg = call(body(post("/api/v1/hrq/employees/$e/disability"), mapOf("severity" to "MILD", "recognizedOn" to "2001-01-01", "evidenceId" to evId)),
            "ADMIN", 201)
        assertThat(reg.get("evidenceId").asText()).isEqualTo(evId.toString())

        val d = call(get("/api/v1/hrq/employees/$e/disability"), "ADMIN", 200)
        assertThat(d.get("evidence")[0].get("fileName").asText()).isEqualTo("합성_장애인증명서.pdf")
        val r = mvc.perform(`as`(get("/api/v1/hrq/employees/$e/disability/evidence/$evId"), admin, "AUDITOR"))
            .andExpect(status().isOk()).andReturn()
        assertThat(r.response.contentAsByteArray).isEqualTo(pdf)
        assertThat(r.response.getHeader("Content-Disposition")).contains("attachment")
        assertThat(r.response.getHeader("Cache-Control")).isEqualTo("no-store")
        call(get("/api/v1/hrq/employees/$other/disability/evidence/$evId"), "ADMIN", 404)   // 다른 직원 경로
        call(get("/api/v1/hrq/employees/$e/disability/evidence/$evId"), "EXEC", 403)
        assertThat(audits(evId).map { it["action"].toString() }).containsExactly("CREATE", "VIEW_PII")
    }

    @Test
    @DisplayName("월 임금: 등록 · 중복 409 · 정정(사유 · revision) 이력 · 인가 근거 필수 · 미래 달 · SQL 로 들어온 행은 BASELINE 뒤 정정 · 권한")
    fun wageRegisterCorrectHistory() {
        val no = no("QW-")
        val e = employee(no)
        val base = "/api/v1/hrq/employees/$e/wages"
        val first = call(body(post(base), mapOf("yearMonth" to "200101", "paidAmount" to 2000000, "paidHours" to 209)), "ADMIN", 201)
        assertThat(first.get("revision").asInt()).isEqualTo(1)
        call(body(post(base), mapOf("yearMonth" to "200101", "paidAmount" to 1, "paidHours" to 1)), "ADMIN", 409)
        call(body(post(base), mapOf("yearMonth" to "200102", "paidAmount" to 1000000, "paidHours" to 209, "minWageExempt" to true)), "ADMIN", 422)
        call(body(post(base), mapOf("yearMonth" to "209912", "paidAmount" to 1, "paidHours" to 1)), "ADMIN", 422)
        call(body(post(base), mapOf("yearMonth" to "200103", "paidAmount" to 1, "paidHours" to 1)), "AUDITOR", 403)

        call(body(post("$base/200101:correct"), mapOf("paidAmount" to 2100000, "paidHours" to 209)), "ADMIN", 422)   // 사유 없음
        val c = call(body(post("$base/200101:correct"),
            mapOf("paidAmount" to 2100000, "paidHours" to 209, "reason" to "수당 누락분 반영", "revision" to 1)), "ADMIN", 200)
        assertThat(c.get("revision").asInt()).isEqualTo(2)
        call(body(post("$base/200101:correct"), mapOf("paidAmount" to 1, "paidHours" to 1, "reason" to "늦은 화면", "revision" to 1)), "ADMIN", 409)
        val revs = call(get("$base/200101/revisions"), "AUDITOR", 200)
        assertThat(revs.map { it.get("revision").asInt().toString() + ":" + it.get("paidAmount").asLong() + ":" + it.get("source").asText() })
            .containsExactly("2:2100000:MANUAL", "1:2000000:MANUAL")

        val month = call(get("/api/v1/hrq/wages").param("ym", "200101"), "AUDITOR", 200)
        val row = month.first { it.get("empNo").asText() == no }
        assertThat(row.get("revision").asInt()).isEqualTo(2)
        assertThat(row.get("hourlyWage").decimalValue()).isEqualByComparingTo("10047.85")
        call(get("/api/v1/hrq/wages").param("ym", "200101"), "EXEC", 403)

        // V0079 뒤 직접 SQL 로 들어온 행(더존 연동 전 수기 적재 가정) — 정정 때 BASELINE 을 먼저 남긴다
        jdbc.update("INSERT INTO hrq.wage_month(employee_id, year_month, paid_amount, paid_hours, min_wage_exempt, created_by) " +
            "VALUES (?, '200104', 1500000, 150, false, ?)", e, e)
        call(body(post("$base/200104:correct"), mapOf("paidAmount" to 1600000, "paidHours" to 150, "minWageExempt" to true,
            "exemptBasis" to "합성 인가 제2001-1호", "reason" to "인가 반영")), "ADMIN", 200)
        assertThat(call(get("$base/200104/revisions"), "ADMIN", 200).map { it.get("source").asText() + it.get("revision").asInt() })
            .containsExactly("MANUAL2", "BASELINE1")
    }

    @Test
    @DisplayName("CSV 월 임금: 미리보기 행 오류(수식 · 없는 사번 · 정정 사유 없음 · 파일 안 중복) → 확정 거절 · 고친 파일 확정 → CSV 이력 · 사본 삭제 · 재확정 409 · 폐기")
    fun csvWageImport() {
        val n1 = no("QC-")
        val n2 = no("QC-")
        val e1 = employee(n1)
        employee(n2)
        call(body(post("/api/v1/hrq/employees/$e1/wages"), mapOf("yearMonth" to "200201", "paidAmount" to 2000000, "paidHours" to 209)), "ADMIN", 201)

        val bad = "사번,연월,지급액,근로시간,근거\n" +
            "$n1,200201,2100000,209,\n" +                        // 이미 있음 → 정정 사유 없음
            "$n2,200201,=1+1,209,\n" +                            // 수식
            "NOPE-1,200201,100,10,\n" +                          // 없는 사번
            "$n2,200202,2000000,209,\"=HYPERLINK(\"\"x\"\")\"\n" + // 수식(근거)
            "$n2,200203,2000000,209,\n$n2,200203,2000000,209,\n"  // 파일 안 중복
        val p1 = call(body(post("/api/v1/hrq/wages/imports:preview"), mapOf("csv" to bad)), "ADMIN", 200)
        assertThat(p1.get("errorCount").asInt()).isEqualTo(5)
        assertThat(p1.get("rows").map { it.get("lineNo").asInt().toString() + ":" + it.get("action").asText() })
            .containsExactly("2:ERROR", "3:ERROR", "4:ERROR", "5:ERROR", "6:CREATE", "7:ERROR")
        assertThat(p1.get("rows")[1].get("errors")[0].asText()).contains("수식")
        call(post("/api/v1/hrq/wages/imports/${p1.get("batchId").asText()}:confirm"), "ADMIN", 422)
            .also { assertThat(it.get("code").asText()).isEqualTo("HRQ-422-005") }
        call(body(post("/api/v1/hrq/wages/imports:preview"), mapOf("csv" to "emp_no,paid_amount\nX,1\n")), "ADMIN", 422)
        call(body(post("/api/v1/hrq/wages/imports:preview"), mapOf("csv" to bad)), "AUDITOR", 403)

        val good = "emp_no,year_month,paid_amount,paid_hours,correction_reason\n" +
            "$n1,200201,2100000,209,수당 누락\n$n2,200201,1900000,209,\n$n2,200202,1950000,209.0,\n"
        val p2 = call(body(post("/api/v1/hrq/wages/imports:preview"), mapOf("csv" to good)), "ADMIN", 200)
        assertThat(p2.get("errorCount").asInt()).isZero()
        assertThat(p2.get("actions").get("CORRECT").asInt()).isEqualTo(1)
        assertThat(p2.get("actions").get("CREATE").asInt()).isEqualTo(2)
        val batch = p2.get("batchId").asText()
        assertThat(jdbc.queryForObject("SELECT payload_enc FROM hrq.import_batch WHERE id = ?::uuid", String::class.java, batch))
            .startsWith("pii:v1:").doesNotContain(n1)
        val ok = call(post("/api/v1/hrq/wages/imports/$batch:confirm"), "ADMIN", 200)
        assertThat(ok.get("applied").get("CREATE").asInt()).isEqualTo(2)
        assertThat(ok.get("applied").get("CORRECT").asInt()).isEqualTo(1)
        assertThat(jdbc.queryForMap("SELECT status, payload_enc FROM hrq.import_batch WHERE id = ?::uuid", batch))
            .containsEntry("status", "CONFIRMED").containsEntry("payload_enc", null)
        assertThat(jdbc.queryForList(
            "SELECT source || revision FROM hrq.wage_month_revision WHERE employee_id = ? AND year_month = '200201' ORDER BY revision",
            String::class.java, e1)).containsExactly("MANUAL1", "CSV2")
        call(post("/api/v1/hrq/wages/imports/$batch:confirm"), "ADMIN", 409)

        // 같은 파일을 다시 → 모두 변경 없음 → 폐기
        val p3 = call(body(post("/api/v1/hrq/wages/imports:preview"), mapOf("csv" to good)), "ADMIN", 200)
        assertThat(p3.get("actions").get("NOCHANGE").asInt()).isEqualTo(3)
        call(post("/api/v1/hrq/disability/imports/${p3.get("batchId").asText()}:confirm"), "ADMIN", 404)   // 종류가 다른 경로
        call(post("/api/v1/hrq/wages/imports/${p3.get("batchId").asText()}:discard"), "ADMIN", 200)
        assertThat(jdbc.queryForMap("SELECT status, payload_enc FROM hrq.import_batch WHERE id = ?::uuid", p3.get("batchId").asText()))
            .containsEntry("status", "DISCARDED").containsEntry("payload_enc", null)
    }

    @Test
    @DisplayName("CSV 장애 정보: 미리보기 응답에 장애 정도 없음 · 등록/수정(사유) 확정 → CSV 이벤트 · 감사 · 미리보기 뒤 바뀐 행은 409 로 아무것도 안 씀")
    fun csvDisabilityImport() {
        val n1 = no("QX-")
        val n2 = no("QX-")
        val e1 = employee(n1)
        val e2 = employee(n2)
        call(body(post("/api/v1/hrq/employees/$e1/disability"), mapOf("severity" to "MILD", "recognizedOn" to "2001-02-01")), "ADMIN", 201)

        val csv = "emp_no,severity,recognized_on,valid_to,reason\n$n1,중증,2001-02-01,,재판정 중증\n$n2,MILD,2001-05-01,2003-04-30,\n"
        val p = call(body(post("/api/v1/hrq/disability/imports:preview"), mapOf("csv" to csv)), "ADMIN", 200)
        assertThat(p.toString()).doesNotContain("SEVERE").doesNotContain("MILD").doesNotContain("중증").doesNotContain("경증")
        assertThat(p.get("rows").map { it.get("action").asText() }).containsExactly("UPDATE", "REGISTER")
        val batch = UUID.fromString(p.get("batchId").asText())
        val ok = call(post("/api/v1/hrq/disability/imports/$batch:confirm"), "ADMIN", 200)
        assertThat(ok.get("applied").get("UPDATE").asInt()).isEqualTo(1)
        assertThat(ok.get("applied").get("REGISTER").asInt()).isEqualTo(1)
        val d1 = call(get("/api/v1/hrq/employees/$e1/disability"), "ADMIN", 200).get("profile")
        assertThat(d1.get("severity").asText()).isEqualTo("SEVERE")
        assertThat(d1.get("events")[0].get("source").asText()).isEqualTo("CSV")
        assertThat(d1.get("events")[0].get("reason").asText()).isEqualTo("재판정 중증")
        assertThat(audits(batch).map { it["action"].toString() + "/" + it["target_type"] })
            .containsExactly("CREATE/DisabilityImportBatch", "UPDATE/DisabilityImportBatch")
        assertThat(audits(batch).map { it["after"].toString() }).allMatch { !it.contains("SEVERE") && !it.contains("MILD") }

        // 미리보기 뒤 다른 사람이 같은 사람을 고침 → 확정 409 · 아무것도 쓰지 않음
        val p2 = call(body(post("/api/v1/hrq/disability/imports:preview"),
            mapOf("csv" to "emp_no,severity,recognized_on\n$n2,SEVERE,2001-05-01\n")), "ADMIN", 200)
        assertThat(p2.get("rows")[0].get("errors")[0].asText()).contains("reason")
        val n3 = no("QX-")
        employee(n3)
        val p3 = call(body(post("/api/v1/hrq/disability/imports:preview"), mapOf("csv" to "emp_no,severity,recognized_on\n$n3,SEVERE,2001-05-01\n")),
            "ADMIN", 200)
        assertThat(p3.get("errorCount").asInt()).isZero()
        val e3 = jdbc.queryForObject("SELECT id FROM hrq.employee WHERE emp_no = ?", UUID::class.java, n3)!!
        call(body(post("/api/v1/hrq/employees/$e3/disability"), mapOf("severity" to "MILD", "recognizedOn" to "2001-01-01")), "ADMIN", 201)
        call(post("/api/v1/hrq/disability/imports/${p3.get("batchId").asText()}:confirm"), "ADMIN", 409)
        assertThat(jdbc.queryForObject("SELECT count(*) FROM hrq.disability_profile_event WHERE employee_id = ?", Int::class.javaObjectType, e3))
            .isEqualTo(1)
        assertThat(jdbc.queryForObject("SELECT status FROM hrq.import_batch WHERE id = ?::uuid", String::class.java, p3.get("batchId").asText()))
            .isEqualTo("PREVIEW")
        call(body(post("/api/v1/hrq/disability/imports:preview"), mapOf("csv" to csv)), "AUDITOR", 403)
        assertThat(e2).isNotNull()
    }
}
