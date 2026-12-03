package com.atomeng.erp.cst

import com.atomeng.common.testing.EmbeddedPg
import java.sql.Connection
import java.sql.DriverManager
import java.sql.Statement
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.flywaydb.core.Flyway
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/** V0073 외화환산손익 — 원가요소 FX_REVAL · 평가 기록 append-only · 멱등 키(프로젝트 · 통화 · 평가일) · 권한. 내장 PostgreSQL, 합성 데이터 */
class FxRevaluationMigrationTest {

    @Test
    @DisplayName("V0073: FX_REVAL 원가요소로 원장 행(손실 = 양수 원가), fx_revaluation 은 append-only · (프로젝트, 통화, 평가일) 유일 · 미실현만 · KRW 거부")
    fun revaluationTable() {
        conn().use { c ->
            c.createStatement().use { st ->
                val rate = UUID.randomUUID()
                st.execute(("INSERT INTO cst.fx_rate(id, currency, rate_date, krw_per_unit, source, entered_by) VALUES " +
                    "('%s', 'EUR', DATE '2032-01-30', 1350, '합성 · 수동', '%s')").format(rate, ACTOR))
                val rev = UUID.randomUUID()
                st.execute(("INSERT INTO cst.budget_revision(id, project_id, rev_no, status, contract_amount_krw, contract_currency, " +
                    "contract_amount_orig, contract_fx_rate, contract_fx_date, created_by) VALUES ('%s', '%s', 0, 'APPROVED', 130000000, " +
                    "'EUR', 100000.00, 1300, DATE '2032-01-05', '%s')").format(rev, project, ACTOR))
                val id = UUID.randomUUID()
                val entry = UUID.randomUUID()
                st.execute("SELECT cst.ensure_ledger_partition('203201')")
                st.execute(("INSERT INTO cst.cost_ledger_entry(id, project_id, posting_date, period_ym, source_type, source_id, " +
                    "cost_element, amount_krw, amount_std_krw, orig_currency, orig_amount, fx_rate, flags, created_by) VALUES " +
                    "('%s', '%s', DATE '2032-01-31', '203201', 'ADJUST', '%s', 'FX_REVAL', -5000000, -5000000, 'KRW', -5000000, 1, " +
                    "'{FX_REVAL,UNREALIZED}', '%s')").format(entry, project, id, ACTOR))
                st.execute(reval(id, rev, rate, "EUR", "2032-01-31", "'$entry', '203201'"))
                assertThatThrownBy { st.executeUpdate("UPDATE cst.fx_revaluation SET note = 'x' WHERE id = '$id'") }
                    .hasMessageContaining("CST-409-040")
                assertThatThrownBy { st.executeUpdate("DELETE FROM cst.fx_revaluation WHERE id = '$id'") }
                    .hasMessageContaining("CST-409-040")
                assertThatThrownBy { st.execute(reval(UUID.randomUUID(), rev, rate, "EUR", "2032-01-31", "NULL, NULL")) }
                    .hasMessageContaining("ux_fx_revaluation")
                assertThatThrownBy { st.execute(reval(UUID.randomUUID(), rev, rate, "KRW", "2032-02-01", "NULL, NULL")) }
                    .hasMessageContaining("check")
                assertThatThrownBy { st.execute(reval(UUID.randomUUID(), rev, rate, "EUR", "2032-02-02", "'$entry', NULL")) }
                    .hasMessageContaining("ck_fx_reval_entry")
                assertThat(scalar(st, "SELECT kind FROM cst.fx_revaluation WHERE id = '$id'")).isEqualTo("UNREALIZED")
                assertThat(scalar(st, "SELECT count(*) FROM core.role_permission WHERE permission = 'cst:fx-reval:run'")).isEqualTo(2L)
                assertThat(scalar(st, "SELECT count(*) FROM core.role_permission WHERE permission LIKE 'cst:fx-reval:%' AND role = 'PM'"))
                    .isEqualTo(0L)
            }
        }
    }

    companion object {
        lateinit var url: String
        lateinit var project: UUID
        val ACTOR: UUID = UUID.randomUUID()

        @JvmStatic
        @BeforeAll
        fun migrate() {
            url = EmbeddedPg.newDatabaseUrl("cst_fx_reval")
            assertThat(Flyway.configure().dataSource(url, EmbeddedPg.user(), EmbeddedPg.password())
                .schemas("core", "fac", "cst").createSchemas(true)
                .locations("classpath:db/migration/core", "classpath:db/migration/fac", "classpath:db/migration/cst")
                .load().migrate().success).isTrue()
            project = UUID.randomUUID()
            val client = UUID.randomUUID()
            conn().use { c ->
                c.createStatement().use { st ->
                    st.execute(("INSERT INTO core.client(id, client_no, name, client_type, created_by, updated_by) VALUES " +
                        "('%s', 'CL-FXR', '합성 해외고객', 'PRIVATE', '%s', '%s')").format(client, ACTOR, ACTOR))
                    st.execute(("INSERT INTO core.project(id, project_no, name, service_type, client_id, created_by, updated_by) " +
                        "VALUES ('%s', 'PRJ-2032-8901', '합성 해외 진단', 'PRECISE_DIAG', '%s', '%s', '%s')")
                        .format(project, client, ACTOR, ACTOR))
                }
            }
        }

        fun conn(): Connection = DriverManager.getConnection(url, EmbeddedPg.user(), EmbeddedPg.password())

        fun scalar(st: Statement, sql: String): Any? =
            st.executeQuery(sql).use { rs ->
                rs.next()
                rs.getObject(1)
            }

        fun reval(id: UUID, rev: UUID, rate: UUID, cur: String, date: String, entry: String): String =
            ("INSERT INTO cst.fx_revaluation(id, project_id, currency, valuation_date, trigger_type, budget_revision_id, " +
                "contract_amount_orig, contract_amount_krw, contract_fx_rate, valuation_fx_rate_id, valuation_fx_rate, " +
                "valuation_rate_date, revalued_krw, difference_krw, delta_krw, entry_id, entry_period_ym, created_by) VALUES " +
                "('%s', '%s', '%s', DATE '%s', 'MANUAL', '%s', 100000.00, 130000000, 1300, '%s', 1350, DATE '2032-01-30', " +
                "135000000, 5000000, 5000000, %s, '%s')").format(id, project, cur, date, rev, rate, entry, ACTOR)
    }
}
