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

/** V0067 다통화 — 환율 · 외화 원장 근거 append-only, 계약 통화 CHECK, 기존 행 KRW 기본값. 내장 PostgreSQL, 합성 데이터 */
class FxMigrationTest {

    @Test
    @DisplayName("V0067: fx_rate 는 append-only(CST-409-040) · KRW · 0 이하 · 소문자 통화 거부")
    fun fxRateAppendOnly() {
        conn().use { c ->
            c.createStatement().use { st ->
                val id = UUID.randomUUID()
                st.execute(fx(id, "USD", "2026-12-01", "1390.250000"))
                assertThatThrownBy { st.executeUpdate("UPDATE cst.fx_rate SET krw_per_unit = 1 WHERE id = '$id'") }
                    .hasMessageContaining("CST-409-040")
                assertThatThrownBy { st.executeUpdate("DELETE FROM cst.fx_rate WHERE id = '$id'") }
                    .hasMessageContaining("CST-409-040")
                assertThatThrownBy { st.execute(fx(UUID.randomUUID(), "KRW", "2026-12-01", "1")) }.hasMessageContaining("check")
                assertThatThrownBy { st.execute(fx(UUID.randomUUID(), "VND", "2026-12-01", "0")) }.hasMessageContaining("check")
                assertThatThrownBy { st.execute(fx(UUID.randomUUID(), "usd", "2026-12-01", "1")) }.hasMessageContaining("check")
                assertThat(scalar(st, "SELECT krw_per_unit::text FROM cst.fx_rate WHERE id = '$id'")).isEqualTo("1390.250000")
            }
        }
    }

    @Test
    @DisplayName("V0067: ledger_fx 는 원장 행을 가리키고(FK) 수정 · 삭제 불가, 원장 행도 그대로 불변(CST-409-001)")
    fun ledgerFxImmutable() {
        conn().use { c ->
            c.createStatement().use { st ->
                val rate = UUID.randomUUID()
                st.execute(fx(rate, "VND", "2026-11-30", "0.054712"))
                val entry = UUID.randomUUID()
                st.execute(("INSERT INTO cst.cost_ledger_entry(id, project_id, posting_date, period_ym, source_type, source_id, " +
                    "cost_element, amount_krw, amount_std_krw, orig_currency, orig_amount, fx_rate, flags, created_by) VALUES " +
                    "('%s', '%s', DATE '2026-11-30', '202611', 'ADJUST', '%s', 'SUBCONTRACT', 54712, 54712, 'VND', 1000000, " +
                    "0.054712, '{FX_MANUAL}', '%s')").format(entry, project, UUID.randomUUID(), ACTOR))
                st.execute(("INSERT INTO cst.ledger_fx(entry_id, period_ym, currency, fx_rate_id, rate_date, krw_per_unit, source) " +
                    "VALUES ('%s', '202611', 'VND', '%s', DATE '2026-11-30', 0.054712, '합성 고시표')").format(entry, rate))
                assertThatThrownBy { st.executeUpdate("UPDATE cst.ledger_fx SET source = 'x' WHERE entry_id = '$entry'") }
                    .hasMessageContaining("CST-409-040")
                assertThatThrownBy { st.executeUpdate("UPDATE cst.cost_ledger_entry SET fx_rate = 1 WHERE id = '$entry'") }
                    .hasMessageContaining("CST-409-001")
                assertThatThrownBy {
                    st.execute(("INSERT INTO cst.ledger_fx(entry_id, period_ym, currency, fx_rate_id, rate_date, krw_per_unit, " +
                        "source) VALUES ('%s', '202611', 'VND', '%s', DATE '2026-11-30', 1, 'x')").format(UUID.randomUUID(), rate))
                }.hasMessageContaining("foreign key")
            }
        }
    }

    @Test
    @DisplayName("V0067: 실행예산 계약 통화 기본 KRW, 외화면 원통화 금액 · 환율 · 일자 필수(ck_budget_contract_fx)")
    fun budgetContractCurrency() {
        conn().use { c ->
            c.createStatement().use { st ->
                val rev = UUID.randomUUID()
                st.execute(("INSERT INTO cst.budget_revision(id, project_id, rev_no, status, contract_amount_krw, created_by) " +
                    "VALUES ('%s', '%s', 0, 'DRAFT', 100000000, '%s')").format(rev, project, ACTOR))
                assertThat(scalar(st, "SELECT contract_currency FROM cst.budget_revision WHERE id = '$rev'")).isEqualTo("KRW")
                assertThatThrownBy { st.executeUpdate("UPDATE cst.budget_revision SET contract_currency = 'USD' WHERE id = '$rev'") }
                    .hasMessageContaining("ck_budget_contract_fx")
                st.executeUpdate(("UPDATE cst.budget_revision SET contract_currency = 'USD', contract_amount_orig = 71929.47, " +
                    "contract_fx_rate = 1390.250000, contract_fx_date = DATE '2026-12-01', contract_amount_krw = 100000000 " +
                    "WHERE id = '%s'").format(rev))
                assertThat(scalar(st, "SELECT contract_amount_orig::text FROM cst.budget_revision WHERE id = '$rev'"))
                    .isEqualTo("71929.47")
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
            url = EmbeddedPg.newDatabaseUrl("cst_fx")
            assertThat(Flyway.configure().dataSource(url, EmbeddedPg.user(), EmbeddedPg.password())
                .schemas("core", "fac", "cst").createSchemas(true)
                .locations("classpath:db/migration/core", "classpath:db/migration/fac", "classpath:db/migration/cst")
                .load().migrate().success).isTrue()
            project = UUID.randomUUID()
            val client = UUID.randomUUID()
            conn().use { c ->
                c.createStatement().use { st ->
                    st.execute(("INSERT INTO core.client(id, client_no, name, client_type, created_by, updated_by) VALUES " +
                        "('%s', 'CL-FX', '합성 해외고객', 'PRIVATE', '%s', '%s')").format(client, ACTOR, ACTOR))
                    st.execute(("INSERT INTO core.project(id, project_no, name, service_type, client_id, created_by, updated_by) " +
                        "VALUES ('%s', 'PRJ-2026-8901', '합성 해외 진단', 'PRECISE_DIAG', '%s', '%s', '%s')")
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

        fun fx(id: UUID, cur: String, date: String, rate: String): String =
            ("INSERT INTO cst.fx_rate(id, currency, rate_date, krw_per_unit, source, entered_by) VALUES " +
                "('%s', '%s', DATE '%s', %s, '합성 · 수동', '%s')").format(id, cur, date, rate, ACTOR)
    }
}
