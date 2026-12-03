package com.atomeng.erp.sal

import com.atomeng.common.testing.EmbeddedPg
import java.sql.Connection
import java.sql.DriverManager
import java.sql.SQLException
import java.sql.Statement
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.flywaydb.core.Flyway
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/** 01-IMPL Step 1 SalMigrationTest — 내장 PostgreSQL 16(Docker 없음), 합성 데이터만 */
internal class SalMigrationTest {

    @Test
    @DisplayName("Step 1: sal 테이블 18개 · 예시 규칙 2건(2025.1 · 2026.1) · 적격심사 기준 · 세부 권한 시드")
    fun schemaAndSeeds() {
        conn().use { c ->
            c.createStatement().use { st ->
                assertThat(scalar(st, "SELECT count(*) FROM information_schema.tables WHERE table_schema = 'sal' " +
                        "AND table_type = 'BASE TABLE'")).isEqualTo(23L)   // 18 + V0062 점검 도래 자동 등록 3개 + V0078 제안 기술자 2개
                assertThat(scalar(st, "SELECT string_agg(rule_version, ',' ORDER BY valid_from) FROM sal.fee_rule_set " +
                        "WHERE status = 'ACTIVE'")).isEqualTo("2025.1,2026.1")
                assertThat(scalar(st, "SELECT body->'laborUnitPrices'->>'SPECIAL' FROM sal.fee_rule_set " +
                        "WHERE rule_version = '2026.1'")).isEqualTo("418000")
                assertThat(scalar(st, "SELECT count(*) FROM sal.qual_criteria WHERE status = 'ACTIVE'")).isEqualTo(1L)
                assertThat(scalar(st, "SELECT string_agg(role, ',' ORDER BY role) FROM core.role_permission " +
                        "WHERE permission = 'sal:discount:approve'")).isEqualTo("EXEC")
            }
        }
    }

    @Test
    @DisplayName("FR-SAL-010: ACTIVE 대가 규칙 기간 겹침은 EXCLUDE 로 거부(DRAFT 는 허용)")
    fun activeRuleOverlap() {
        conn().use { c ->
            c.createStatement().use { st ->
                val ins = "INSERT INTO sal.fee_rule_set(id, rule_version, valid_from, status, body, legal_basis, created_by) " +
                        "VALUES ('%s', '%s', DATE '2026-06-01', '%s', '{}', '합성', '%s')"
                st.execute(ins.format(UUID.randomUUID(), "2026.D", "DRAFT", ACTOR))
                assertThatThrownBy { st.execute(ins.format(UUID.randomUUID(), "2026.X", "ACTIVE", ACTOR)) }
                    .isInstanceOf(SQLException::class.java).hasMessageContaining("ex_fee_rule_active")
            }
        }
    }

    @Test
    @DisplayName("TC-SAL-014 / NFR-SAL-05: ISSUED 견적 금액 UPDATE · 라인 INSERT/UPDATE/DELETE · 견적 DELETE → SAL-409-010, 상태 전이는 허용")
    fun issuedEstimateImmutable() {
        conn().use { c ->
            c.createStatement().use { st ->
                val e = estimate(st, "EST-2026-9001", 1, "DRAFT", "0.05")
                st.execute("UPDATE sal.estimate SET status = 'ISSUED' WHERE id = '$e'")
                assertThatThrownBy { st.execute("UPDATE sal.estimate SET subtotal = subtotal + 1 WHERE id = '$e'") }
                    .hasMessageContaining("SAL-409-010")
                assertThatThrownBy { st.execute("UPDATE sal.estimate SET discount_rate = 0.01 WHERE id = '$e'") }
                    .hasMessageContaining("SAL-409-010")
                assertThatThrownBy { st.execute("UPDATE sal.estimate_line SET amount = 1 WHERE estimate_id = '$e'") }
                    .hasMessageContaining("SAL-409-010")
                assertThatThrownBy { st.execute("DELETE FROM sal.estimate_line WHERE estimate_id = '$e'") }
                    .hasMessageContaining("SAL-409-010")
                assertThatThrownBy {
                    st.execute(("INSERT INTO sal.estimate_line(id, estimate_id, seq, line_type, work_item, " +
                            "amount) VALUES ('%s', '%s', 9, 'EXPENSE', 'TRAVEL', 1)").format(UUID.randomUUID(), e))
                }.hasMessageContaining("SAL-409-010")
                assertThatThrownBy { st.execute("DELETE FROM sal.estimate WHERE id = '$e'") }
                    .hasMessageContaining("SAL-409-010")
                assertThatThrownBy { st.execute("TRUNCATE sal.estimate_line") }
                    .hasMessageContaining("SAL-409-010")
                // 허용: 상태 전이 · 문서 · version
                st.execute("UPDATE sal.estimate SET status = 'SENT', version = version + 1 WHERE id = '$e'")
                assertThat(scalar(st, "SELECT subtotal FROM sal.estimate WHERE id = '$e'").toString()).isEqualTo("2520000")
            }
        }
    }

    @Test
    @DisplayName("BR-SAL-006: EXEC 승인(approved_by) 후 PENDING 견적도 금액 · 할인 불변(새 버전으로만), DB CHECK 할인율 < 50%")
    fun approvedPendingFrozenAndDiscountCap() {
        conn().use { c ->
            c.createStatement().use { st ->
                val e = estimate(st, "EST-2026-9002", 1, "PENDING_APPROVAL", "0.12")
                st.execute("UPDATE sal.estimate SET approved_by = '$ACTOR' WHERE id = '$e'")
                assertThatThrownBy { st.execute("UPDATE sal.estimate SET discount_rate = 0.30 WHERE id = '$e'") }
                    .hasMessageContaining("SAL-409-010")
                assertThatThrownBy { estimate(st, "EST-2026-9003", 1, "DRAFT", "0.50") }
                    .hasMessageContaining("ck_discount")
                assertThat(estimate(st, "EST-2026-9004", 1, "DRAFT", "0.49")).isNotNull()
                assertThatThrownBy { estimate(st, "EST-2026-9004", 1, "DRAFT", "0.10") }
                    .hasMessageContaining("ux_estimate_ver")
            }
        }
    }

    @Test
    @DisplayName("BR-SAL-007: 같은 시설물 · 점검종류 · 도래일 DUE_SOON 리드 2번째 INSERT → ux_opp_due, LOST 사유 · 담당 CHECK")
    fun dueLeadUniqueAndChecks() {
        conn().use { c ->
            c.createStatement().use { st ->
                val fac = UUID.randomUUID()
                val ins = ("INSERT INTO sal.opportunity(id, opp_no, source, facility_id, due_inspection_type, due_date, " +
                        "service_type, title, created_by, updated_by) VALUES ('%s', '%s', 'DUE_SOON', '" + fac +
                        "', 'PRECISE_INSP', DATE '2027-05-01', 'PRECISE_INSP', '합성 도래', '" + ACTOR + "', '" + ACTOR + "')")
                st.execute(ins.format(UUID.randomUUID(), "OPP-2026-9101"))
                assertThatThrownBy { st.execute(ins.format(UUID.randomUUID(), "OPP-2026-9102")) }
                    .hasMessageContaining("ux_opp_due")
                assertThatThrownBy {
                    st.execute("UPDATE sal.opportunity SET stage = 'QUALIFYING' WHERE opp_no = 'OPP-2026-9101'")
                }.hasMessageContaining("ck_opp_owner")
                val emp = UUID.randomUUID()
                st.execute(("INSERT INTO core.employee(id, emp_no, name, hire_date, created_by, updated_by) VALUES " +
                        "('%s', 'S-%s', '합성영업', DATE '2025-01-01', '%s', '%s')").format(emp,
                    emp.toString().substring(0, 8), ACTOR, ACTOR))
                assertThatThrownBy {
                    st.execute(("UPDATE sal.opportunity SET stage = 'LOST', owner_id = '%s' " +
                            "WHERE opp_no = 'OPP-2026-9101'").format(emp))
                }.hasMessageContaining("ck_lost_reason")
            }
        }
    }

    @Test
    @DisplayName("TC-SAL-041(DB): 실적증명서 번호 중복 → UNIQUE 위반, 지분율 0 · 100 초과 거부 / TC-SAL-032(DB): 수의계약 사유 누락 CHECK")
    fun performanceAndContractChecks() {
        conn().use { c ->
            c.createStatement().use { st ->
                val ins = "INSERT INTO sal.performance_record(id, cert_no, service_type, client_name, amount_krw, joint_share, " +
                        "start_date, end_date, source, created_by) VALUES ('%s', '%s', 'PRECISE_DIAG', '합성 발주처', 100000000, " +
                        "%s, DATE '2023-01-01', DATE '2023-06-30', 'MIGRATED', '" + ACTOR + "')"
                st.execute(ins.format(UUID.randomUUID(), "CERT-SYN-0001", "40"))
                assertThatThrownBy { st.execute(ins.format(UUID.randomUUID(), "CERT-SYN-0001", "100")) }
                    .hasMessageContaining("performance_record_cert_no_key")
                assertThatThrownBy { st.execute(ins.format(UUID.randomUUID(), "CERT-SYN-0002", "0")) }
                    .hasMessageContaining("joint_share")
                assertThatThrownBy {
                    st.execute(("INSERT INTO sal.contract(id, contract_no, client_id, title, service_type, " +
                            "contract_method, amount, amount_krw, sign_date, start_date, end_date, created_by, updated_by) VALUES " +
                            "('%s', 'CTR-2026-9001', '%s', '합성 수의', 'PRECISE_DIAG', 'PRIVATE_NEGOTIATED', 1000, 1000, " +
                            "DATE '2026-10-01', DATE '2026-10-02', DATE '2026-12-31', '%s', '%s')")
                        .format(UUID.randomUUID(), client, ACTOR, ACTOR))
                }.hasMessageContaining("ck_negotiated")
            }
        }
    }

    @Test
    @DisplayName("V0078 제안 기술자: 책임기술자 기회당 1명 · 같은 직원 중복 · 투입률 0 · 150% 초과 · 기간 한쪽만 거부, 권한 시드 SALES · PM 쓰기")
    fun plannedEngineerConstraints() {
        conn().use { c ->
            c.createStatement().use { st ->
                val e1 = UUID.randomUUID()
                val e2 = UUID.randomUUID()
                for (e in listOf(e1, e2)) {
                    st.execute(("INSERT INTO core.employee(id, emp_no, name, hire_date, created_by, updated_by) VALUES " +
                            "('%s', 'PE-%s', '합성기술자', DATE '2020-01-01', '%s', '%s')").format(e, e.toString().substring(0, 8), ACTOR, ACTOR))
                }
                st.execute("INSERT INTO sal.staffing_plan(opportunity_id, updated_by) VALUES ('$opp', '$ACTOR')")
                val ins = "INSERT INTO sal.planned_engineer(id, opportunity_id, seq, employee_id, role, grade, ratio, from_date, to_date) " +
                        "VALUES ('%s', '" + opp + "', %d, '%s', '%s', 'ADVANCED', %s, %s, %s)"
                st.execute(ins.format(UUID.randomUUID(), 1, e1, "RESPONSIBLE", "0.50", "NULL", "NULL"))
                assertThatThrownBy { st.execute(ins.format(UUID.randomUUID(), 2, e2, "RESPONSIBLE", "0.50", "NULL", "NULL")) }
                    .hasMessageContaining("ux_planned_engineer_resp")
                assertThatThrownBy { st.execute(ins.format(UUID.randomUUID(), 2, e1, "PARTICIPANT", "0.50", "NULL", "NULL")) }
                    .hasMessageContaining("ux_planned_engineer_emp")
                assertThatThrownBy { st.execute(ins.format(UUID.randomUUID(), 2, e2, "PARTICIPANT", "1.51", "NULL", "NULL")) }
                    .hasMessageContaining("planned_engineer_ratio_check")
                assertThatThrownBy { st.execute(ins.format(UUID.randomUUID(), 2, e2, "PARTICIPANT", "0", "NULL", "NULL")) }
                    .hasMessageContaining("planned_engineer_ratio_check")
                assertThatThrownBy { st.execute(ins.format(UUID.randomUUID(), 2, e2, "PARTICIPANT", "1.00", "DATE '2031-01-01'", "NULL")) }
                    .hasMessageContaining("ck_planned_engineer_period")
                st.execute(ins.format(UUID.randomUUID(), 2, e2, "PARTICIPANT", "1.50", "DATE '2031-01-01'", "DATE '2031-01-31'"))
                assertThat(scalar(st, "SELECT string_agg(role, ',' ORDER BY role) FROM core.role_permission " +
                        "WHERE permission = 'sal:planned-engineer:write'")).isEqualTo("PM,SALES")
                // 명단 행을 지우면 줄도 함께 지워진다(ON DELETE CASCADE)
                st.execute("DELETE FROM sal.staffing_plan WHERE opportunity_id = '$opp'")
                assertThat(scalar(st, "SELECT count(*) FROM sal.planned_engineer WHERE opportunity_id = '$opp'")).isEqualTo(0L)
            }
        }
    }

    companion object {
        lateinit var url: String

        @JvmField
        val ACTOR: UUID = UUID.randomUUID()
        const val RULE_2026 = "0192d000-0000-7000-8000-000000002026"
        lateinit var client: UUID
        lateinit var opp: UUID

        @JvmStatic
        @BeforeAll
        fun migrate() {
            url = EmbeddedPg.newDatabaseUrl("sal_mig")
            assertThat(Flyway.configure().dataSource(url, EmbeddedPg.user(), EmbeddedPg.password())
                .schemas("core", "sal").createSchemas(true)
                .locations("classpath:db/migration/core", "classpath:db/migration/sal")
                .load().migrate().success).isTrue()
            client = UUID.randomUUID()
            opp = UUID.randomUUID()
            conn().use { c ->
                c.createStatement().use { st ->
                    st.execute(("INSERT INTO core.client(id, client_no, name, client_type, created_by, updated_by) VALUES " +
                            "('%s', 'CL-SAL', '합성고객', 'PRIVATE', '%s', '%s')").format(client, ACTOR, ACTOR))
                    st.execute(("INSERT INTO sal.opportunity(id, opp_no, source, client_id, service_type, title, created_by, updated_by) " +
                            "VALUES ('%s', 'OPP-2026-9001', 'INQUIRY', '%s', 'PRECISE_DIAG', '합성 기회', '%s', '%s')")
                        .format(opp, client, ACTOR, ACTOR))
                }
            }
        }

        @JvmStatic
        fun conn(): Connection = DriverManager.getConnection(url, EmbeddedPg.user(), EmbeddedPg.password())

        @JvmStatic
        fun scalar(st: Statement, sql: String): Any? {
            st.executeQuery(sql).use { rs ->
                rs.next()
                return rs.getObject(1)
            }
        }

        @JvmStatic
        fun estimate(st: Statement, no: String, ver: Int, status: String, discount: String): UUID {
            val id = UUID.randomUUID()
            st.execute(("INSERT INTO sal.estimate(id, estimate_no, version_no, opportunity_id, service_type, as_of_date, " +
                    "fee_rule_set_id, rule_version, rule_snapshot, facility_snapshot, direct_labor, direct_expense, " +
                    "overhead_rate, overhead, tech_fee_rate, tech_fee, subtotal, discount_rate, offer_amount, vat, valid_until, " +
                    "status, created_by, updated_by) VALUES ('%s', '%s', %d, '%s', 'PRECISE_DIAG', DATE '2026-10-15', '%s', " +
                    "'2026.1', '{}', '{}', 1000000, 0, 1.1, 1100000, 0.2, 420000, 2520000, %s, 2394000, 239400, " +
                    "DATE '2026-11-14', '%s', '%s', '%s')").format(id, no, ver, opp, RULE_2026, discount, status, ACTOR,
                ACTOR))
            st.execute(("INSERT INTO sal.estimate_line(id, estimate_id, seq, line_type, work_item, grade, man_days, unit_price, " +
                    "amount) VALUES ('%s', '%s', 1, 'LABOR', 'FIELD', 'ADVANCED', 2.98, 336000, 1001280)")
                .format(UUID.randomUUID(), id))
            return id
        }

        @JvmStatic
        fun sqlMessage(t: Throwable): String? = t.message
    }
}
