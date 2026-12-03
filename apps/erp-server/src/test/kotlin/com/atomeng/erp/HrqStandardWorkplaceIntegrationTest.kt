package com.atomeng.erp

import com.atomeng.common.core.pii.PiiCipher
import com.atomeng.erp.hrq.application.DisabilityProfileService
import com.atomeng.erp.hrq.domain.workplace.StandardWorkplaceMetrics.Severity
import com.atomeng.erp.support.IntegrationTestBase
import com.fasterxml.jackson.databind.JsonNode
import java.time.LocalDate
import java.util.Base64
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

/**
 * 장애인 표준사업장 인증 유지 지표(V0069) — 월말 재직 기준 인원 · 비율 · 중증 비율 · 최저임금, 규칙 미확인 표시,
 * 개인별 명단은 이름 가림 + VIEW_PII 감사, 일반 역할 403. 다른 시험 데이터와 섞이지 않게 1990년대 합성 직원만 쓴다.
 * 2026-12-03(V0071 · V0072): 장애 정도는 암호문(severity_enc)으로만 저장 · 최저임금 판정은 장애인 근로자만(시행규칙 제3조제4호) ·
 * 규칙 시드는 법령 원문 대조 결과(verified + 출처).
 */
class HrqStandardWorkplaceIntegrationTest : IntegrationTestBase() {

    @Autowired
    lateinit var profiles: DisabilityProfileService

    @Autowired
    lateinit var cipher: PiiCipher

    private fun call(b: MockHttpServletRequestBuilder, role: String, expect: Int, actor: UUID = UUID.randomUUID()): JsonNode {
        val r = mvc.perform(`as`(b, actor, role)).andExpect(status().`is`(expect)).andReturn()
        return objectMapper.readTree(r.response.contentAsByteArray)
    }

    private fun employee(no: String, name: String, hired: String, resigned: String?, severity: String?, wage: Long?, exempt: Boolean = false) {
        val id = UUID.randomUUID()
        jdbc.update("INSERT INTO core.employee(id, emp_no, name, hire_date, created_by, updated_by) VALUES (?, ?, ?, ?::date, ?, ?)",
            id, no, name, hired, id, id)
        jdbc.update(
            """
            INSERT INTO hrq.employee(id, emp_no, name, field, employment_type, status, hired_on, resigned_on, created_by, updated_by)
            VALUES (?, ?, ?, 'OTHER', 'FULLTIME', ?, ?::date, ?::date, ?, ?)
            """.trimIndent(), id, no, name, if (resigned == null) "ACTIVE" else "RESIGNED", hired, resigned, id, id,
        )
        if (severity != null) {
            profiles.upsert(id, Severity.valueOf(severity), LocalDate.of(1989, 1, 1), null, id)
        }
        if (wage != null) {
            jdbc.update("INSERT INTO hrq.wage_month(employee_id, year_month, paid_amount, paid_hours, min_wage_exempt, created_by) " +
                "VALUES (?, '199006', ?, 209, ?, ?)", id, wage, exempt, id)
        }
    }

    @BeforeEach
    fun seed() {
        if ((jdbc.queryForObject("SELECT count(*) FROM hrq.employee WHERE emp_no LIKE 'SW90-%'", Int::class.javaObjectType) ?: 0) > 0) {
            return
        }
        // 1990 년 규칙 행(시험 전용, 미확인) — 시드 행(2020~)보다 앞 시기라 다른 달 판정에 영향 없음
        jdbc.update(
            """
            INSERT INTO hrq.standard_workplace_rule(code, effective_from, value, unit, verified, source_note) VALUES
             ('MIN_DISABLED_COUNT', DATE '1990-01-01', 10, 'PERSON', false, '시험'),
             ('MIN_DISABLED_RATIO', DATE '1990-01-01', 0.3, 'RATIO', false, '시험'),
             ('MIN_SEVERE_SHARE', DATE '1990-01-01', 0.5, 'RATIO', false, '시험'),
             ('MIN_WAGE_HOURLY', DATE '1990-01-01', 10320, 'KRW_HOUR', false, '시험')
            ON CONFLICT DO NOTHING
            """.trimIndent(),
        )
        // 1990-06 말 재직 25명: 장애인 12(중증 6 · 경증 6) · 비장애 13, 경증 1명(홍길동)은 최저임금 미만(시간당 10,000원),
        // 비장애 1명은 적용 제외 인가(장애인이 아니라 표준사업장 최저임금 판정 밖)
        var n = 0
        repeat(6) { employee("SW90-%02d".format(++n), "합성중증$it", "1990-01-01", null, "SEVERE", 2173600) }
        repeat(5) { employee("SW90-%02d".format(++n), "합성경증$it", "1990-01-01", null, "MILD", 2173600) }
        repeat(12) { employee("SW90-%02d".format(++n), "합성일반$it", "1990-01-01", null, null, 2173600) }
        employee("SW90-%02d".format(++n), "홍길동", "1990-01-01", null, "MILD", 2090000)
        employee("SW90-%02d".format(++n), "합성인가", "1990-01-01", null, null, 1000000, exempt = true)
        // 6월 중 퇴사(5월 말 재직 · 6월 말 아님) · 7월 입사(6월 말 재직 아님)
        employee("SW90-%02d".format(++n), "합성퇴사", "1990-01-01", "1990-06-15", "SEVERE", null)
        employee("SW90-%02d".format(++n), "합성입사", "1990-07-01", null, "SEVERE", null)
    }

    @Test
    @DisplayName("월별 지표: 1990-06 재직 25 · 장애 12(중증 6) → 비율 0.4800(필요 ⌊7.5⌋=7명) · 중증 0.5000, 장애인 최저임금 미만 1명 → FAIL, 규칙 미확인")
    fun monthlyMetrics() {
        val r = call(get("/api/v1/hrq/standard-workplace/metrics").param("from", "199005").param("to", "199007"), "EXEC", 200)
        assertThat(r.get("months")).hasSize(3)
        val june = r.get("months").first { it.get("yearMonth").asText() == "199006" }
        assertThat(june.get("headcount").asInt()).isEqualTo(25)
        assertThat(june.get("disabledCount").asInt()).isEqualTo(12)
        assertThat(june.get("severeCount").asInt()).isEqualTo(6)
        assertThat(june.get("disabledRatio").decimalValue()).isEqualByComparingTo("0.4800")
        assertThat(june.get("severeShare").decimalValue()).isEqualByComparingTo("0.5000")
        assertThat(june.get("wageBelowMinimum").asInt()).isEqualTo(1)
        assertThat(june.get("wageExempt").asInt()).isEqualTo(0)
        assertThat(june.get("excludedShortHours").asInt()).isEqualTo(0)
        val checks = june.get("checks").associateBy { it.get("code").asText() }
        assertThat(checks["MIN_DISABLED_RATIO"]!!.get("required").asInt()).isEqualTo(7)
        assertThat(checks["MIN_SEVERE_COUNT_RATIO"]!!.get("status").asText()).isEqualTo("UNKNOWN")   // 1990 년엔 별표 2 구간 행 없음
        assertThat(checks["MIN_DISABLED_COUNT"]!!.get("status").asText()).isEqualTo("PASS")
        assertThat(checks["MIN_WAGE_HOURLY"]!!.get("status").asText()).isEqualTo("FAIL")
        assertThat(checks.values.map { it.get("verified").asBoolean() }).containsOnly(false)
        assertThat(june.get("overall").asText()).isEqualTo("FAIL")
        assertThat(june.get("allRulesVerified").asBoolean()).isFalse()
        // 5월: 퇴사자 포함 재직 26, 임금 행 없음 26 → 최저임금 UNKNOWN
        val may = r.get("months").first { it.get("yearMonth").asText() == "199005" }
        assertThat(may.get("headcount").asInt()).isEqualTo(26)
        // 응답에 개인 식별 정보 없음
        assertThat(r.toString()).doesNotContain("홍길동").doesNotContain("SW90-")
        // 규칙 시드(V0072): 법령 원문 대조 결과 — verified 행은 출처 URL · 조문 · 확인일이 있다, 추정 중증 비율 시드는 없다
        val rules = call(get("/api/v1/hrq/standard-workplace/rules"), "AUDITOR", 200)
        val verified = rules.filter { it.get("verified").asBoolean() }
        assertThat(verified).hasSizeGreaterThanOrEqualTo(7)
        assertThat(verified.map { it.get("sourceUrl").asText() }).allMatch { it.startsWith("https://www.") }
        assertThat(verified.map { it.get("checkedOn").asText() }).containsOnly("2026-12-03")
        assertThat(rules.filter { it.get("code").asText() == "MIN_SEVERE_SHARE" && it.get("effectiveFrom").asText() == "2020-01-01" })
            .isEmpty()
        call(get("/api/v1/hrq/standard-workplace/metrics").param("from", "199013"), "EXEC", 422)
        call(get("/api/v1/hrq/standard-workplace/metrics").param("from", "198001").param("to", "199012"), "EXEC", 422)
    }

    @Test
    @DisplayName("개인별 명단: ADMIN 은 이름 가림(홍*동) · 장애 정도 · 시간당 임금, 감사 로그 VIEW_PII 1줄(원문 없음) / EXEC · PM 403")
    fun rosterMaskedAndAudited() {
        val admin = UUID.randomUUID()
        val r = call(get("/api/v1/hrq/standard-workplace/roster").param("ym", "199006"), "ADMIN", 200, admin)
        val rows = r.get("rows").filter { it.get("empNo").asText().startsWith("SW90-") }
        assertThat(rows).hasSize(25)
        val hong = rows.first { it.get("maskedName").asText() == "홍*동" }
        assertThat(hong.get("minWageStatus").asText()).isEqualTo("FAIL")
        assertThat(hong.get("hourlyWage").decimalValue()).isEqualByComparingTo("10000.00")
        assertThat(rows.count { it.get("severity").asText() == "SEVERE" }).isEqualTo(6)
        assertThat(rows.count { it.get("minWageStatus").asText() == "EXEMPT" }).isEqualTo(1)
        assertThat(r.toString()).doesNotContain("홍길동")

        val audit = jdbc.queryForList(
            "SELECT action, target_type, after_json::text AS after FROM core.audit_log WHERE actor_id = ? ORDER BY occurred_at", admin)
        assertThat(audit).hasSize(1)
        assertThat(audit[0]["action"]).isEqualTo("VIEW_PII")
        assertThat(audit[0]["target_type"]).isEqualTo("StandardWorkplaceRoster")
        assertThat(audit[0]["after"].toString()).doesNotContain("홍길동").doesNotContain("SEVERE")

        val exec = UUID.randomUUID()
        call(get("/api/v1/hrq/standard-workplace/roster").param("ym", "199006"), "EXEC", 403, exec)
        call(get("/api/v1/hrq/standard-workplace/metrics"), "PM", 403)
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core.audit_log WHERE actor_id = ?", Int::class.javaObjectType, exec))
            .isZero()
    }

    @Test
    @DisplayName("BR-HRQ-010: 장애 정도는 암호문(pii:v1:…)만 저장 · 평문 칸 비움, V0071 전 평문 행은 이전 · 키 회전(v2) 뒤에도 지표 같음")
    fun disabilityEncryptedAtRest() {
        val rows = jdbc.queryForList(
            """
            SELECT d.severity, d.severity_enc, d.pii_key_version FROM hrq.disability_profile d
              JOIN hrq.employee e ON e.id = d.employee_id WHERE e.emp_no LIKE 'SW90-%'
            """.trimIndent(),
        )
        assertThat(rows).hasSize(14)   // 중증 6 · 경증 6 · 6월 퇴사 중증 1 · 7월 입사 중증 1
        assertThat(rows.map { it["severity"] }).containsOnlyNulls()
        assertThat(rows.map { it["severity_enc"].toString() }).allMatch { it.startsWith("pii:v1:") && !it.contains("SEVERE") && !it.contains("MILD") }

        // V0071 전 평문 행(직접 SQL) → 기동 이전 작업과 같은 메서드로 암호화
        val legacy = UUID.randomUUID()
        jdbc.update("INSERT INTO core.employee(id, emp_no, name, hire_date, created_by, updated_by) VALUES (?, 'SW95-L1', '합성이전', DATE '1995-01-01', ?, ?)",
            legacy, legacy, legacy)
        jdbc.update("INSERT INTO hrq.employee(id, emp_no, name, field, employment_type, status, hired_on, created_by, updated_by) " +
            "VALUES (?, 'SW95-L1', '합성이전', 'OTHER', 'FULLTIME', 'ACTIVE', DATE '1995-01-01', ?, ?)", legacy, legacy, legacy)
        jdbc.update("INSERT INTO hrq.disability_profile(employee_id, severity, recognized_on, created_by, updated_by) " +
            "VALUES (?, 'SEVERE', DATE '1995-01-01', ?, ?)", legacy, legacy, legacy)
        assertThat(profiles.encryptLegacyAndRotate().encrypted).isGreaterThanOrEqualTo(1)
        val after = jdbc.queryForMap("SELECT severity, severity_enc FROM hrq.disability_profile WHERE employee_id = ?", legacy)
        assertThat(after["severity"]).isNull()
        assertThat(after["severity_enc"].toString()).startsWith("pii:v1:")
        assertThat(profiles.all()[legacy]!!.severity).isEqualTo(Severity.SEVERE)

        // 키 회전: v2(합성 키) 활성 → 모든 행 v2, 지표 그대로 → 다시 v1 로 돌려 다른 시험에 영향 없게
        val k1 = Base64.getDecoder().decode(PiiCipher.DEV_TEST_KEY_B64)
        val k2 = ByteArray(32) { (it * 11 + 5).toByte() }
        val before = call(get("/api/v1/hrq/standard-workplace/metrics").param("from", "199006").param("to", "199006"), "EXEC", 200)
        val v2 = DisabilityProfileService(jdbc, PiiCipher(mapOf(1 to k1, 2 to k2), 2))
        try {
            assertThat(v2.encryptLegacyAndRotate().rotated).isGreaterThanOrEqualTo(15)
            assertThat(jdbc.queryForObject("SELECT count(*) FROM hrq.disability_profile WHERE pii_key_version <> 2", Int::class.javaObjectType))
                .isZero()
            assertThat(v2.all()[legacy]!!.severity).isEqualTo(Severity.SEVERE)
        } finally {
            DisabilityProfileService(jdbc, PiiCipher(mapOf(1 to k1, 2 to k2), 1)).encryptLegacyAndRotate()
        }
        val again = call(get("/api/v1/hrq/standard-workplace/metrics").param("from", "199006").param("to", "199006"), "EXEC", 200)
        assertThat(again.get("months")).isEqualTo(before.get("months"))
        assertThat(cipher.activeVersion).isEqualTo(1)
    }
}
