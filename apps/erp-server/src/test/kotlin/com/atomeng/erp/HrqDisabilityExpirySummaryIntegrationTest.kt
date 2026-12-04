package com.atomeng.erp

import com.atomeng.erp.support.IntegrationTestBase
import com.fasterxml.jackson.databind.JsonNode
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

/**
 * 묶음 AA(2026-12-04, V0087) — 장애 인정 만료 임박 집계 API. 건수만 · ADMIN 만 · VIEW_PII 감사 없음.
 * 다른 시험이 같은 DB 에 장애 정보를 넣을 수 있어 건수는 "넣기 전 → 넣은 뒤" 차이로 본다. 합성 직원만.
 */
class HrqDisabilityExpirySummaryIntegrationTest : IntegrationTestBase() {

    private val admin: UUID = UUID.randomUUID()
    private val base = "/api/v1/hrq/disability-profiles/expiring-summary"

    private fun call(b: MockHttpServletRequestBuilder, role: String, expect: Int, who: UUID = admin): JsonNode {
        val r = mvc.perform(`as`(b, who, role)).andExpect(status().`is`(expect)).andReturn()
        val bytes = r.response.contentAsByteArray
        return if (bytes.isEmpty()) objectMapper.createObjectNode() else objectMapper.readTree(bytes)
    }

    private fun employee(no: String): UUID {
        val id = UUID.randomUUID()
        jdbc.update("INSERT INTO core.employee(id, emp_no, name, hire_date, created_by, updated_by) VALUES (?, ?, ?, DATE '2002-01-01', ?, ?)",
            id, no, "합성만료$no", id, id)
        jdbc.update(
            "INSERT INTO hrq.employee(id, emp_no, name, field, employment_type, status, hired_on, created_by, updated_by) " +
                "VALUES (?, ?, ?, 'OTHER', 'FULLTIME', 'ACTIVE', DATE '2002-01-01', ?, ?)",
            id, no, "합성만료$no", id, id,
        )
        return id
    }

    private fun register(validTo: LocalDate?, today: LocalDate): UUID {
        val e = employee("AX-" + UUID.randomUUID().toString().substring(0, 6))
        val body = linkedMapOf<String, Any?>("severity" to "MILD", "recognizedOn" to today.minusYears(1).toString())
        if (validTo != null) body["validTo"] = validTo.toString()
        call(post("/api/v1/hrq/employees/$e/disability").contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(body)), "ADMIN", 201)
        return e
    }

    private fun pii(actor: UUID): Int = jdbc.queryForObject(
        "SELECT count(*) FROM core.audit_log WHERE actor_id = ? AND action = 'VIEW_PII'", Int::class.javaObjectType, actor) ?: 0

    @Test
    @DisplayName("만료 임박 집계: 오늘 ~ 30일(설정 기본) 건수만 · days 바꾸기 · 범위 밖 422 · ADMIN 만(AUDITOR · EXEC · PM 403) · 개인 값 없음 · VIEW_PII 감사 없음")
    fun expiringSummary() {
        val today = LocalDate.now(clock.withZone(ZoneId.of("Asia/Seoul")))
        val reader = UUID.randomUUID()
        val before = call(get(base), "ADMIN", 200, reader)
        assertThat(before.get("days").asInt()).isEqualTo(30)
        assertThat(before.get("asOf").asText()).isEqualTo(today.toString())
        assertThat(before.get("until").asText()).isEqualTo(today.plusDays(30).toString())
        val c0 = before.get("count").asInt()
        val c0Week = call(get(base).param("days", "7"), "ADMIN", 200, reader).get("count").asInt()

        register(today, today)                  // 오늘 끝 — 셈
        register(today.plusDays(5), today)      // 7일 · 30일 창 모두
        register(today.plusDays(30), today)     // 30일 창 끝 — 셈
        register(today.plusDays(31), today)     // 창 밖
        register(today.minusDays(1), today)     // 이미 지남
        register(null, today)                   // 기한 없음

        val after = call(get(base), "ADMIN", 200, reader)
        assertThat(after.get("count").asInt() - c0).isEqualTo(3)
        assertThat(call(get(base).param("days", "7"), "ADMIN", 200, reader).get("count").asInt() - c0Week).isEqualTo(2)
        val names = after.fieldNames().asSequence().toList()
        assertThat(names).containsExactlyInAnyOrder("asOf", "days", "until", "count")
        assertThat(after.toString()).doesNotContain("AX-").doesNotContain("합성만료").doesNotContain("MILD")

        call(get(base).param("days", "0"), "ADMIN", 422, reader).also { assertThat(it.get("code").asText()).isEqualTo("HRQ-422-001") }
        call(get(base).param("days", "367"), "ADMIN", 422, reader)
        for (role in listOf("AUDITOR", "EXEC", "PM", "FIN")) {
            call(get(base), role, 403, reader)
        }
        // 배지를 몇 번 그려도 개인정보 조회 감사가 쌓이지 않는다(개인별 명단은 그대로 VIEW_PII)
        assertThat(pii(reader)).isZero()
        call(get("/api/v1/hrq/disability-profiles"), "ADMIN", 200, reader)
        assertThat(pii(reader)).isEqualTo(1)
    }
}
