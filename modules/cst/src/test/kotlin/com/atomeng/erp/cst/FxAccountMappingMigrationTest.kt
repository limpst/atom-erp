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

/** V0081 환산손익 → 더존 계정 매핑 · V0082 환산손익 전표 기록 (묶음 V). 내장 PostgreSQL, 합성 계정 코드 */
class FxAccountMappingMigrationTest {

    private fun mapping(id: UUID, gl: String, from: String, by: UUID = REG): String =
        // V0088 에서 칸 이름 gain_loss → account_role
        ("INSERT INTO cst.fx_account_mapping(id, company_code, effective_from, account_role, account_code, account_name, registered_by) " +
            "VALUES ('%s', 'ATOM', DATE '%s', '%s', 'T9001', '합성 계정', '%s')").format(id, from, gl, by)

    @Test
    @DisplayName("V0081: 빈 표(시드 없음) · verified=false 기본 · 결정만 허용(PENDING→APPROVED/REJECTED) · 4-eyes · 반려 사유 · 키 중복 · 권한")
    fun mappingTable() {
        conn().use { c ->
            c.createStatement().use { st ->
                assertThat(scalar(st, "SELECT count(*) FROM cst.fx_account_mapping")).isEqualTo(0L)
                val id = UUID.randomUUID()
                st.execute(mapping(id, "GAIN", "2032-01-01"))
                assertThat(scalar(st, "SELECT verified FROM cst.fx_account_mapping WHERE id = '$id'")).isEqualTo(false)
                assertThat(scalar(st, "SELECT status FROM cst.fx_account_mapping WHERE id = '$id'")).isEqualTo("PENDING")
                // 같은 키(회사 · 이익 · 미실현 · 시행일) 두 번째 행 거부
                assertThatThrownBy { st.execute(mapping(UUID.randomUUID(), "GAIN", "2032-01-01")) }
                    .hasMessageContaining("ux_fx_account_mapping")
                // 등록 내용은 못 고친다 · 지울 수 없다
                assertThatThrownBy { st.executeUpdate("UPDATE cst.fx_account_mapping SET account_code = 'X1' WHERE id = '$id'") }
                    .hasMessageContaining("CST-409-081")
                assertThatThrownBy { st.executeUpdate("DELETE FROM cst.fx_account_mapping WHERE id = '$id'") }
                    .hasMessageContaining("CST-409-081")
                // 4-eyes: 등록자 = 승인자 거부, verified 는 APPROVED 와 같이
                assertThatThrownBy { st.executeUpdate(("UPDATE cst.fx_account_mapping SET status = 'APPROVED', verified = true, " +
                    "approver_id = '%s', decided_at = now() WHERE id = '%s'").format(REG, id)) }
                    .hasMessageContaining("ck_fx_account_four_eyes")
                assertThatThrownBy { st.executeUpdate(("UPDATE cst.fx_account_mapping SET status = 'APPROVED', verified = false, " +
                    "approver_id = '%s', decided_at = now() WHERE id = '%s'").format(EXEC, id)) }
                    .hasMessageContaining("ck_fx_account_verified")
                st.executeUpdate(("UPDATE cst.fx_account_mapping SET status = 'APPROVED', verified = true, approver_id = '%s', " +
                    "decided_at = now() WHERE id = '%s'").format(EXEC, id))
                // 결정 뒤에는 못 바꾼다
                assertThatThrownBy { st.executeUpdate("UPDATE cst.fx_account_mapping SET status = 'REJECTED', verified = false, " +
                    "reject_reason = 'x' WHERE id = '$id'") }.hasMessageContaining("CST-409-081")
                // 반려는 사유 필수, 반려한 키는 다시 넣을 수 있다
                val loss = UUID.randomUUID()
                st.execute(mapping(loss, "LOSS", "2032-01-01"))
                assertThatThrownBy { st.executeUpdate(("UPDATE cst.fx_account_mapping SET status = 'REJECTED', approver_id = '%s', " +
                    "decided_at = now() WHERE id = '%s'").format(EXEC, loss)) }.hasMessageContaining("ck_fx_account_reject_reason")
                st.executeUpdate(("UPDATE cst.fx_account_mapping SET status = 'REJECTED', approver_id = '%s', decided_at = now(), " +
                    "reject_reason = '합성 — 코드 오타' WHERE id = '%s'").format(EXEC, loss))
                st.execute(mapping(UUID.randomUUID(), "LOSS", "2032-01-01"))
                assertThatThrownBy { st.execute(mapping(UUID.randomUUID(), "BOTH", "2032-02-01")) }.hasMessageContaining("check")
                assertThat(scalar(st, "SELECT string_agg(role || ':' || permission, ',' ORDER BY role, permission) FROM " +
                    "core.role_permission WHERE permission LIKE 'cst:fx-account:%'")).isEqualTo(
                    "ADMIN:cst:fx-account:read,ADMIN:cst:fx-account:write,AUDITOR:cst:fx-account:read," +
                        "EXEC:cst:fx-account:approve,EXEC:cst:fx-account:read,FIN:cst:fx-account:read,FIN:cst:fx-account:write")
            }
        }
    }

    @Test
    @DisplayName("V0088: 상대 계정(COUNTER_ASSET)도 같은 표 · 같은 규칙 — 키 중복 · 4-eyes · 결정 뒤 불변(역할 칸 포함), 그 밖의 역할 값 거부, 옛 칸 이름 없음")
    fun counterAccountRole() {
        // 다른 시험(V0081 빈 표 검사)과 행이 섞이지 않게 따로 만든 DB
        val own = EmbeddedPg.newDatabaseUrl("cst_fx_counter")
        assertThat(Flyway.configure().dataSource(own, EmbeddedPg.user(), EmbeddedPg.password())
            .schemas("core", "fac", "cst").createSchemas(true)
            .locations("classpath:db/migration/core", "classpath:db/migration/fac", "classpath:db/migration/cst")
            .load().migrate().success).isTrue()
        DriverManager.getConnection(own, EmbeddedPg.user(), EmbeddedPg.password()).use { c ->
            c.createStatement().use { st ->
                val id = UUID.randomUUID()
                st.execute(mapping(id, "COUNTER_ASSET", "2033-01-01"))
                assertThatThrownBy { st.execute(mapping(UUID.randomUUID(), "COUNTER_ASSET", "2033-01-01")) }
                    .hasMessageContaining("ux_fx_account_mapping")
                assertThatThrownBy { st.execute(mapping(UUID.randomUUID(), "COUNTER_LIABILITY", "2033-01-01")) }
                    .hasMessageContaining("ck_fx_account_role")
                assertThatThrownBy { st.executeUpdate("UPDATE cst.fx_account_mapping SET account_role = 'GAIN' WHERE id = '$id'") }
                    .hasMessageContaining("CST-409-081")
                assertThatThrownBy { st.executeUpdate(("UPDATE cst.fx_account_mapping SET status = 'APPROVED', verified = true, " +
                    "approver_id = '%s', decided_at = now() WHERE id = '%s'").format(REG, id)) }
                    .hasMessageContaining("ck_fx_account_four_eyes")
                st.executeUpdate(("UPDATE cst.fx_account_mapping SET status = 'APPROVED', verified = true, approver_id = '%s', " +
                    "decided_at = now() WHERE id = '%s'").format(EXEC, id))
                assertThat(scalar(st, "SELECT verified FROM cst.fx_account_mapping WHERE id = '$id'")).isEqualTo(true)
                assertThatThrownBy { st.executeUpdate("DELETE FROM cst.fx_account_mapping WHERE id = '$id'") }
                    .hasMessageContaining("CST-409-081")
                assertThat(scalar(st, "SELECT count(*) FROM information_schema.columns WHERE table_schema = 'cst' " +
                    "AND table_name = 'fx_account_mapping' AND column_name = 'gain_loss'")).isEqualTo(0L)
            }
        }
    }

    @Test
    @DisplayName("V0082: 전표 기록 append-only(CST-409-040) · SYNCED 는 전표번호 · FAILED 는 오류 코드 · 평가 1건에 SYNCED 하나")
    fun voucherTable() {
        conn().use { c ->
            c.createStatement().use { st ->
                val rate = UUID.randomUUID()
                st.execute(("INSERT INTO cst.fx_rate(id, currency, rate_date, krw_per_unit, source, entered_by) VALUES " +
                    "('%s', 'EUR', DATE '2032-01-30', 1350, '합성 · 수동', '%s')").format(rate, REG))
                val rev = UUID.randomUUID()
                st.execute(("INSERT INTO cst.budget_revision(id, project_id, rev_no, status, contract_amount_krw, contract_currency, " +
                    "contract_amount_orig, contract_fx_rate, contract_fx_date, created_by) VALUES ('%s', '%s', 0, 'APPROVED', 130000000, " +
                    "'EUR', 100000.00, 1300, DATE '2032-01-05', '%s')").format(rev, project, REG))
                val reval = UUID.randomUUID()
                st.execute(("INSERT INTO cst.fx_revaluation(id, project_id, currency, valuation_date, trigger_type, budget_revision_id, " +
                    "contract_amount_orig, contract_amount_krw, contract_fx_rate, valuation_fx_rate_id, valuation_fx_rate, " +
                    "valuation_rate_date, revalued_krw, difference_krw, delta_krw, created_by) VALUES ('%s', '%s', 'EUR', " +
                    "DATE '2032-01-31', 'MANUAL', '%s', 100000.00, 130000000, 1300, '%s', 1350, DATE '2032-01-30', 135000000, 5000000, " +
                    "5000000, '%s')").format(reval, project, rev, rate, REG))
                val ins = "INSERT INTO cst.fx_reval_voucher(id, revaluation_id, period_ym, company_code, status, douzone_doc_no, " +
                    "error_code, created_by) VALUES ('%s', '$reval', '203201', 'ATOM', '%s', %s, %s, '$REG')"
                val failed = UUID.randomUUID()
                st.execute(ins.format(failed, "FAILED", "NULL", "'CST-422-081'"))
                assertThatThrownBy { st.execute(ins.format(UUID.randomUUID(), "FAILED", "NULL", "NULL")) }
                    .hasMessageContaining("ck_fx_reval_voucher_status")
                assertThatThrownBy { st.execute(ins.format(UUID.randomUUID(), "SYNCED", "NULL", "NULL")) }
                    .hasMessageContaining("ck_fx_reval_voucher_status")
                st.execute(ins.format(UUID.randomUUID(), "SYNCED", "'DZ-STUB-203201-FXabcdef01'", "NULL"))
                assertThatThrownBy { st.execute(ins.format(UUID.randomUUID(), "SYNCED", "'DZ-STUB-203201-FXabcdef02'", "NULL")) }
                    .hasMessageContaining("ux_fx_reval_voucher_synced")
                assertThatThrownBy { st.executeUpdate("UPDATE cst.fx_reval_voucher SET error = 'x' WHERE id = '$failed'") }
                    .hasMessageContaining("CST-409-040")
                assertThatThrownBy { st.executeUpdate("DELETE FROM cst.fx_reval_voucher WHERE id = '$failed'") }
                    .hasMessageContaining("CST-409-040")
            }
        }
    }

    companion object {
        lateinit var url: String
        lateinit var project: UUID
        val REG: UUID = UUID.randomUUID()
        val EXEC: UUID = UUID.randomUUID()

        @JvmStatic
        @BeforeAll
        fun migrate() {
            url = EmbeddedPg.newDatabaseUrl("cst_fx_account")
            assertThat(Flyway.configure().dataSource(url, EmbeddedPg.user(), EmbeddedPg.password())
                .schemas("core", "fac", "cst").createSchemas(true)
                .locations("classpath:db/migration/core", "classpath:db/migration/fac", "classpath:db/migration/cst")
                .load().migrate().success).isTrue()
            project = UUID.randomUUID()
            val client = UUID.randomUUID()
            conn().use { c ->
                c.createStatement().use { st ->
                    st.execute(("INSERT INTO core.client(id, client_no, name, client_type, created_by, updated_by) VALUES " +
                        "('%s', 'CL-FXA', '합성 해외고객', 'PRIVATE', '%s', '%s')").format(client, REG, REG))
                    st.execute(("INSERT INTO core.project(id, project_no, name, service_type, client_id, created_by, updated_by) " +
                        "VALUES ('%s', 'PRJ-2032-8902', '합성 해외 진단', 'PRECISE_DIAG', '%s', '%s', '%s')")
                        .format(project, client, REG, REG))
                }
            }
        }

        fun conn(): Connection = DriverManager.getConnection(url, EmbeddedPg.user(), EmbeddedPg.password())

        fun scalar(st: Statement, sql: String): Any? =
            st.executeQuery(sql).use { rs ->
                rs.next()
                rs.getObject(1)
            }
    }
}
