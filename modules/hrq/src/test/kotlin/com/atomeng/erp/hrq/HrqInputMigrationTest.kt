package com.atomeng.erp.hrq

import com.atomeng.common.core.pii.PiiCipher
import com.atomeng.common.testing.EmbeddedPg
import com.atomeng.erp.hrq.application.DisabilityProfileService
import com.atomeng.erp.hrq.domain.workplace.StandardWorkplaceMetrics.Severity
import java.sql.DriverManager
import java.time.LocalDate
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.flywaydb.core.Flyway
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.datasource.DriverManagerDataSource

/**
 * V0079(장애 정보 · 월 임금 입력 이력 · CSV 미리보기 표 · 권한) · V0080(평문 장애 정도 칸 제거 + 안전장치) — 내장 PostgreSQL 16.
 * 합성 직원만.
 */
class HrqInputMigrationTest {

    @Test
    @DisplayName("V0080 안전장치: 평문 장애 정도 행이 남으면 RAISE · 아무것도 안 바뀜 → 서비스 이전(target 0079 기동과 같음) 뒤 통과 · 칸 제거 · 값 그대로")
    fun v0080RefusesUntilLegacyRowsMigrated() {
        val url = EmbeddedPg.newDatabaseUrl("hrq_v80")
        flyway(url, "0069").migrate()
        val actor = UUID.randomUUID()
        val legacy = UUID.randomUUID()
        val wage = UUID.randomUUID()
        exec(url,
            emp(legacy, "Q80-1", actor), emp(wage, "Q80-2", actor),
            "INSERT INTO hrq.disability_profile(employee_id, severity, recognized_on, created_by, updated_by) " +
                "VALUES ('$legacy', 'SEVERE', DATE '2020-01-01', '$actor', '$actor')",
            "INSERT INTO hrq.wage_month(employee_id, year_month, paid_amount, paid_hours, created_by) VALUES ('$wage', '202001', 2000000, 209, '$actor')",
        )
        flyway(url, "0079").migrate()
        // V0079: 기존 임금 행은 revision 1 BASELINE 이력
        assertThat(scalar(url, "SELECT source || ':' || revision FROM hrq.wage_month_revision WHERE employee_id = '$wage'")).isEqualTo("BASELINE:1")

        assertThatThrownBy { flyway(url, null).migrate() }.hasMessageContaining("HRQ-V0080").hasMessageContaining("1건")
        assertThat(scalar(url, "SELECT max(version) FROM core.flyway_schema_history WHERE success")).isEqualTo("0079")
        assertThat(scalar(url, "SELECT severity FROM hrq.disability_profile WHERE employee_id = '$legacy'")).isEqualTo("SEVERE")
        exec(url, "DELETE FROM core.flyway_schema_history WHERE NOT success")   // 실패 기록 정리(운영은 flyway repair)

        val svc = DisabilityProfileService(jdbc(url), PiiCipher.fromProperties({ null }, false))
        assertThat(svc.hasLegacyColumn()).isTrue()
        assertThat(svc.encryptLegacyAndRotate().encrypted).isEqualTo(1)
        assertThat(flyway(url, null).migrate().success).isTrue()
        assertThat(svc.hasLegacyColumn()).isFalse()
        assertThat(scalar(url, "SELECT count(*) FROM information_schema.columns WHERE table_schema = 'hrq' AND table_name = 'disability_profile' " +
            "AND column_name = 'severity'")).isEqualTo("0")
        assertThat(svc.all()[legacy]!!.severity).isEqualTo(Severity.SEVERE)
        // 평문 칸이 없는 DB 에서도 수정 · 이력이 동작(이벤트 없던 옛 행 → BASELINE + UPDATE)
        val saved = svc.update(legacy, 1, Severity.MILD, LocalDate.of(2020, 1, 1), null, null, "재판정 결과 반영", actor)
        assertThat(saved.revision).isEqualTo(2)
        assertThat(scalar(url, "SELECT string_agg(event || revision, ',' ORDER BY revision) FROM hrq.disability_profile_event " +
            "WHERE employee_id = '$legacy'")).isEqualTo("BASELINE1,UPDATE2")
        assertThatThrownBy {
            exec(url, "INSERT INTO hrq.disability_profile(employee_id, severity_enc, pii_key_version, recognized_on, created_by, updated_by) " +
                "VALUES ('$wage', 'plain', 1, DATE '2020-01-01', '$actor', '$actor')")
        }.hasMessageContaining("ck_disability_pii_enc")
    }

    @Test
    @DisplayName("V0079: 이력 표 append-only(지우기 · 값 바꾸기 금지, 장애 이벤트는 키 회전 칸만) · 수정 이벤트 사유 필수 · CSV 미리보기 암호문 규칙 · 권한 시드")
    fun v0079HistoryIsAppendOnly() {
        val url = EmbeddedPg.newDatabaseUrl("hrq_v79")
        assertThat(flyway(url, null).migrate().success).isTrue()
        val actor = UUID.randomUUID()
        val e = UUID.randomUUID()
        val ev = UUID.randomUUID()
        exec(url, emp(e, "Q79-1", actor),
            "INSERT INTO hrq.disability_profile_event(id, employee_id, revision, event, severity_enc, pii_key_version, recognized_on, recorded_by) " +
                "VALUES ('$ev', '$e', 1, 'REGISTER', 'pii:v1:synthetic', 1, DATE '2020-01-01', '$actor')",
            "INSERT INTO hrq.wage_month_revision(employee_id, year_month, revision, paid_amount, paid_hours, min_wage_exempt, source, recorded_by) " +
                "VALUES ('$e', '202001', 1, 1000, 10, false, 'MANUAL', '$actor')",
        )
        assertThatThrownBy { exec(url, "DELETE FROM hrq.disability_profile_event WHERE id = '$ev'") }.hasMessageContaining("지울 수 없습니다")
        assertThatThrownBy { exec(url, "UPDATE hrq.disability_profile_event SET valid_to = DATE '2021-01-01' WHERE id = '$ev'") }
            .hasMessageContaining("키 회전")
        exec(url, "UPDATE hrq.disability_profile_event SET severity_enc = 'pii:v2:rotated', pii_key_version = 2 WHERE id = '$ev'")
        assertThatThrownBy { exec(url, "UPDATE hrq.wage_month_revision SET paid_amount = 1 WHERE employee_id = '$e'") }
            .hasMessageContaining("바꿀 수 없습니다")
        assertThatThrownBy { exec(url, "TRUNCATE hrq.wage_month_revision") }.hasMessageContaining("지울 수 없습니다")
        assertThatThrownBy {
            exec(url, "INSERT INTO hrq.disability_profile_event(id, employee_id, revision, event, severity_enc, pii_key_version, recognized_on, " +
                "recorded_by) VALUES (gen_random_uuid(), '$e', 2, 'UPDATE', 'pii:v1:x', 1, DATE '2020-01-01', '$actor')")
        }.hasMessageContaining("ck_disability_event_reason")
        assertThatThrownBy {
            exec(url, "INSERT INTO hrq.import_batch(id, kind, status, sha256, row_count, error_count, expires_at, created_by) " +
                "VALUES (gen_random_uuid(), 'WAGE', 'PREVIEW', repeat('a', 64), 1, 0, now(), '$actor')")
        }.hasMessageContaining("ck_import_payload")
        assertThat(scalar(url, "SELECT string_agg(role || '/' || permission, ',' ORDER BY permission, role) FROM core.role_permission " +
            "WHERE permission IN ('hrq:disability:write', 'hrq:wage:write', 'hrq:wage:read')"))
            .isEqualTo("ADMIN/hrq:disability:write,ADMIN/hrq:wage:read,AUDITOR/hrq:wage:read,ADMIN/hrq:wage:write")
    }

    private fun emp(id: UUID, no: String, actor: UUID) = arrayOf(
        "INSERT INTO core.employee(id, emp_no, name, hire_date, created_by, updated_by) VALUES ('$id', '$no', '합성', DATE '2019-01-01', '$actor', '$actor')",
        "INSERT INTO hrq.employee(id, emp_no, name, field, employment_type, hired_on, created_by, updated_by) " +
            "VALUES ('$id', '$no', '합성', 'OTHER', 'FULLTIME', DATE '2019-01-01', '$actor', '$actor')",
    )

    private fun exec(url: String, vararg sql: Any) {
        DriverManager.getConnection(url, EmbeddedPg.user(), EmbeddedPg.password()).use { c ->
            c.createStatement().use { st ->
                for (s in sql) {
                    if (s is Array<*>) s.forEach { st.execute(it as String) } else st.execute(s as String)
                }
            }
        }
    }

    private fun scalar(url: String, sql: String): String? =
        DriverManager.getConnection(url, EmbeddedPg.user(), EmbeddedPg.password()).use { c ->
            c.createStatement().use { st ->
                st.executeQuery(sql).use { rs -> if (rs.next()) rs.getString(1) else null }
            }
        }

    private fun jdbc(url: String) = JdbcTemplate(DriverManagerDataSource(url, EmbeddedPg.user(), EmbeddedPg.password()))

    private fun flyway(url: String, target: String?): Flyway {
        val cfg = Flyway.configure().dataSource(url, EmbeddedPg.user(), EmbeddedPg.password())
            .schemas("core", "hrq").createSchemas(true)
            .locations("classpath:db/migration/core", "classpath:db/migration/hrq")
        if (target != null) cfg.target(target)
        return cfg.load()
    }
}
