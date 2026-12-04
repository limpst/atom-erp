package com.atomeng.erp.hrq

import com.atomeng.common.core.error.DomainException
import com.atomeng.common.testing.EmbeddedPg
import com.atomeng.erp.hrq.application.DisabilityExpiryService
import java.sql.DriverManager
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.flywaydb.core.Flyway
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.datasource.DriverManagerDataSource

/** 묶음 AA(V0087) — 장애 인정 만료 임박 집계: 건수만 · 창 양 끝 포함 · 삭제 직원 제외 · 일수 검사 · 권한 시드. 합성 직원만 */
class DisabilityExpirySummaryTest {

    @Test
    @DisplayName("일수: 없으면 설정 기본값, 1 ~ 366 만 — 0 · 367 · 음수는 422 HRQ-422-001")
    fun window() {
        assertThat(DisabilityExpiryService.window(null, 30)).isEqualTo(30)
        assertThat(DisabilityExpiryService.window(7, 30)).isEqualTo(7)
        assertThat(DisabilityExpiryService.window(366, 30)).isEqualTo(366)
        for (bad in listOf(0, -1, 367)) {
            assertThatThrownBy { DisabilityExpiryService.window(bad, 30) }.isInstanceOf(DomainException::class.java)
                .satisfies({ assertThat((it as DomainException).code()).isEqualTo("HRQ-422-001") })
        }
        assertThatThrownBy { DisabilityExpiryService.window(null, 0) }.isInstanceOf(DomainException::class.java)
    }

    @Test
    @DisplayName("V0087: 오늘(서울) ~ 오늘+30 인정 끝만 센다(양 끝 포함) · 어제 · 31일 뒤 · 기한 없음 · 삭제 직원 제외 · 응답에 개인 값 없음 · ADMIN 권한 시드")
    fun countsOnlyWindow() {
        val url = EmbeddedPg.newDatabaseUrl("hrq_v87")
        assertThat(Flyway.configure().dataSource(url, EmbeddedPg.user(), EmbeddedPg.password())
            .schemas("core", "hrq").createSchemas(true)
            .locations("classpath:db/migration/core", "classpath:db/migration/hrq").load().migrate().success).isTrue()
        // 2031-05-09T20:00Z = 서울 2031-05-10 05:00 — UTC 날짜가 아니라 서울 날짜를 오늘로 본다
        val clock = Clock.fixed(Instant.parse("2031-05-09T20:00:00Z"), ZoneOffset.UTC)
        val today = LocalDate.of(2031, 5, 10)
        val actor = UUID.randomUUID()
        val cases = listOf(today to false, today.plusDays(30) to false, today.plusDays(12) to false, today.minusDays(1) to false,
            today.plusDays(31) to false, null to false, today.plusDays(3) to true)
        for ((i, c) in cases.withIndex()) {
            val id = UUID.randomUUID()
            exec(url,
                "INSERT INTO core.employee(id, emp_no, name, hire_date, created_by, updated_by) VALUES ('$id', 'X87-$i', '합성', DATE '2020-01-01', '$actor', '$actor')",
                "INSERT INTO hrq.employee(id, emp_no, name, field, employment_type, hired_on, created_by, updated_by" +
                    (if (c.second) ", deleted_at" else "") + ") VALUES ('$id', 'X87-$i', '합성', 'OTHER', 'FULLTIME', DATE '2020-01-01', '$actor', '$actor'" +
                    (if (c.second) ", now()" else "") + ")",
                "INSERT INTO hrq.disability_profile(employee_id, severity_enc, pii_key_version, recognized_on, valid_to, created_by, updated_by) " +
                    "VALUES ('$id', 'pii:v1:synthetic', 1, DATE '2020-01-01', ${c.first?.let { "DATE '$it'" } ?: "NULL"}, '$actor', '$actor')",
            )
        }
        val svc = DisabilityExpiryService(JdbcTemplate(DriverManagerDataSource(url, EmbeddedPg.user(), EmbeddedPg.password())), clock, 30)
        val s = svc.summary(null)
        assertThat(s).isEqualTo(DisabilityExpiryService.ExpiringSummary(today, 30, today.plusDays(30), 3))
        assertThat(s.toString()).doesNotContain("X87").doesNotContain("pii")
        assertThat(svc.summary(3).count).isEqualTo(1)   // 오늘만(3일 뒤 행은 삭제 직원)
        assertThat(svc.summary(31).count).isEqualTo(4)
        assertThat(scalar(url, "SELECT string_agg(role || '/' || scope, ',' ORDER BY role) FROM core.role_permission " +
            "WHERE permission = 'hrq:disability:expiry-summary'")).isEqualTo("ADMIN/ALL")
    }

    private fun exec(url: String, vararg sql: String) {
        DriverManager.getConnection(url, EmbeddedPg.user(), EmbeddedPg.password()).use { c ->
            c.createStatement().use { st -> sql.forEach { st.execute(it) } }
        }
    }

    private fun scalar(url: String, sql: String): String? =
        DriverManager.getConnection(url, EmbeddedPg.user(), EmbeddedPg.password()).use { c ->
            c.createStatement().use { st -> st.executeQuery(sql).use { rs -> if (rs.next()) rs.getString(1) else null } }
        }
}
