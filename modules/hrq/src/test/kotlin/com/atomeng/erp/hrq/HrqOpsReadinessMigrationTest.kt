package com.atomeng.erp.hrq

import com.atomeng.common.testing.EmbeddedPg
import java.sql.DriverManager
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.flywaydb.core.Flyway
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/**
 * V0071(장애 정도 암호화 칸 · 드론 조종자 증명 규칙) · V0072(표준사업장 요건 법령 대조) — 내장 PostgreSQL 16.
 * V0069 까지 올린 뒤 평문 행을 넣고 V0071 · V0072 를 올려 "기존 행 보존 + 이전 대기 형식" 을 확인한다.
 */
class HrqOpsReadinessMigrationTest {

    @Test
    @DisplayName("V0071: 기존 평문 행은 그대로 남아 이전 대기, 새 행은 암호문만 · 평문+암호문 동시 금지 · 조종자 규칙 4행 verified")
    fun v0071() {
        val url = EmbeddedPg.newDatabaseUrl("hrq_v71")
        flyway(url, "0069").migrate()
        val actor = UUID.randomUUID()
        val legacy = UUID.randomUUID()
        val fresh = UUID.randomUUID()
        DriverManager.getConnection(url, EmbeddedPg.user(), EmbeddedPg.password()).use { c ->
            c.createStatement().use { st ->
                for ((id, no) in listOf(legacy to "M71-1", fresh to "M71-2")) {
                    st.execute("INSERT INTO core.employee(id, emp_no, name, hire_date, created_by, updated_by) VALUES " +
                        "('$id', '$no', '합성', DATE '2020-01-01', '$actor', '$actor')")
                    st.execute("INSERT INTO hrq.employee(id, emp_no, name, field, employment_type, hired_on, created_by, updated_by) " +
                        "VALUES ('$id', '$no', '합성', 'OTHER', 'FULLTIME', DATE '2020-01-01', '$actor', '$actor')")
                }
                st.execute("INSERT INTO hrq.disability_profile(employee_id, severity, recognized_on, created_by, updated_by) " +
                    "VALUES ('$legacy', 'SEVERE', DATE '2020-01-01', '$actor', '$actor')")
            }
        }
        // V0080(평문 칸 제거)은 남은 평문 행이 있으면 실패하도록 막혀 있다 — 이 시험은 V0071 · V0072 직후 상태를 본다(V0080 은 HrqInputMigrationTest)
        assertThat(flyway(url, "0072").migrate().success).isTrue()
        DriverManager.getConnection(url, EmbeddedPg.user(), EmbeddedPg.password()).use { c ->
            c.createStatement().use { st ->
                val rs = st.executeQuery("SELECT severity, severity_enc FROM hrq.disability_profile WHERE employee_id = '$legacy'")
                assertThat(rs.next()).isTrue()
                assertThat(rs.getString(1)).isEqualTo("SEVERE")   // 앱 기동 때 이전(DisabilityPiiMigrationRunner)
                assertThat(rs.getString(2)).isNull()
                st.execute("INSERT INTO hrq.disability_profile(employee_id, severity_enc, pii_key_version, recognized_on, created_by, updated_by) " +
                    "VALUES ('$fresh', 'pii:v1:synthetic', 1, DATE '2020-01-01', '$actor', '$actor')")
                assertThatThrownBy {
                    st.execute("UPDATE hrq.disability_profile SET severity = 'MILD' WHERE employee_id = '$fresh'")
                }.hasMessageContaining("ck_disability_pii_form")
                assertThatThrownBy {
                    st.execute("UPDATE hrq.disability_profile SET severity_enc = 'plain', severity = NULL, pii_key_version = 1 " +
                        "WHERE employee_id = '$legacy'")
                }.hasMessageContaining("ck_disability_pii_form")
                val p = st.executeQuery("SELECT count(*) FILTER (WHERE verified), count(*) FROM hrq.pilot_class_rule")
                p.next()
                assertThat(p.getInt(1)).isEqualTo(4)
                assertThat(p.getInt(2)).isEqualTo(4)
            }
        }
    }

    @Test
    @DisplayName("V0072: 표준사업장 요건 verified 행(10명 · 30% · 중증 구간 3 · 최저임금 2) 모두 출처 · 조문 · 확인일, 추정 중증 비율 행 삭제, 출처 없는 verified 금지")
    fun v0072() {
        val url = EmbeddedPg.newDatabaseUrl("hrq_v72")
        assertThat(flyway(url, null).migrate().success).isTrue()
        DriverManager.getConnection(url, EmbeddedPg.user(), EmbeddedPg.password()).use { c ->
            c.createStatement().use { st ->
                val rs = st.executeQuery(
                    "SELECT code, effective_from::text, headcount_min, value, plus_persons, verified, source_url, article, checked_on " +
                        "FROM hrq.standard_workplace_rule ORDER BY code, effective_from, headcount_min",
                )
                val rows = ArrayList<String>()
                while (rs.next()) {
                    assertThat(rs.getBoolean("verified")).`as`(rs.getString("code")).isTrue()
                    assertThat(rs.getString("source_url")).startsWith("https://www.")
                    assertThat(rs.getString("article")).isNotBlank()
                    assertThat(rs.getDate("checked_on").toString()).isEqualTo("2026-12-03")
                    rows.add(rs.getString(1) + "@" + rs.getString(2) + "/" + rs.getInt(3) + "=" +
                        rs.getBigDecimal(4).stripTrailingZeros().toPlainString() + "+" + rs.getInt(5))
                }
                assertThat(rows).containsExactly(
                    "MIN_DISABLED_COUNT@2019-07-01/0=10+0",
                    "MIN_DISABLED_RATIO@2019-07-01/0=0.3+0",
                    "MIN_SEVERE_COUNT_RATIO@2019-07-01/0=0.15+0",
                    "MIN_SEVERE_COUNT_RATIO@2019-07-01/100=0.1+5",
                    "MIN_SEVERE_COUNT_RATIO@2019-07-01/300=0.05+20",
                    "MIN_WAGE_HOURLY@2025-01-01/0=10030+0",
                    "MIN_WAGE_HOURLY@2026-01-01/0=10320+0",
                )
                assertThatThrownBy {
                    st.execute("INSERT INTO hrq.standard_workplace_rule(code, effective_from, value, unit, verified, source_note) " +
                        "VALUES ('MIN_WAGE_HOURLY', DATE '2027-01-01', 1, 'KRW_HOUR', true, '출처 없음')")
                }.hasMessageContaining("ck_sw_verified_source")
            }
        }
    }

    private fun flyway(url: String, target: String?): Flyway {
        val cfg = Flyway.configure().dataSource(url, EmbeddedPg.user(), EmbeddedPg.password())
            .schemas("core", "hrq").createSchemas(true)
            .locations("classpath:db/migration/core", "classpath:db/migration/hrq")
        if (target != null) cfg.target(target)
        return cfg.load()
    }
}
