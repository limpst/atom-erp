package com.atomeng.erp.eqp

import com.atomeng.common.testing.EmbeddedPg
import java.sql.Connection
import java.sql.DriverManager
import java.sql.SQLException
import java.sql.Statement
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.assertj.core.api.ThrowingConsumer
import org.flywaydb.core.Flyway
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/** 04-IMPL Step 1 EqpMigrationTest — 내장 PostgreSQL 16(Docker 없음, btree_gist 사용 가능 · PostGIS 없음), 합성 데이터만 */
class EqpMigrationTest {

    companion object {
        lateinit var url: String
        val ACTOR: UUID = UUID.randomUUID()
        const val RH_TYPE = "0192c000-0000-7000-8000-000000000001"
        lateinit var project: UUID
        lateinit var eq: UUID
        var serial = 0

        @BeforeAll
        @JvmStatic
        fun migrate() {
            url = EmbeddedPg.newDatabaseUrl("eqp_mig")
            assertThat(Flyway.configure().dataSource(url, EmbeddedPg.user(), EmbeddedPg.password())
                .schemas("core", "eqp").createSchemas(true)
                .locations("classpath:db/migration/core", "classpath:db/migration/eqp")
                .load().migrate().success).isTrue()
            project = UUID.randomUUID()
            val client = UUID.randomUUID()
            conn().use { c ->
                c.createStatement().use { st ->
                    st.execute(("INSERT INTO core.client(id, client_no, name, client_type, created_by, updated_by) VALUES " +
                        "('%s', 'CL-EQP', '합성고객', 'PRIVATE', '%s', '%s')").format(client, ACTOR, ACTOR))
                    st.execute(("INSERT INTO core.project(id, project_no, name, service_type, client_id, created_by, updated_by) " +
                        "VALUES ('%s', 'PRJ-2026-9401', '합성 장비', 'PRECISE_DIAG', '%s', '%s', '%s')")
                        .format(project, client, ACTOR, ACTOR))
                    eq = equipment(st)
                }
            }
        }

        fun equipment(st: Statement): UUID {
            val id = UUID.randomUUID()
            serial++
            st.execute(("INSERT INTO eqp.equipment(id, code, type_id, serial_no, qr_secret, status, created_by, updated_by) " +
                "VALUES ('%s', 'EQ-NDT-RH-9%03d', '%s', 'SYN-%d', decode(repeat('ab', 32), 'hex'), 'AVAILABLE', '%s', '%s')")
                .format(id, serial, RH_TYPE, serial, ACTOR, ACTOR))
            return id
        }

        fun conn(): Connection = DriverManager.getConnection(url, EmbeddedPg.user(), EmbeddedPg.password())

        fun scalar(st: Statement, sql: String): Any? =
            st.executeQuery(sql).use { rs ->
                rs.next()
                rs.getObject(1)
            }

        fun sqlState(t: Throwable?): String? = if (t is SQLException) t.sqlState else null

        /** AssertJ satisfies(ThrowingConsumer...) — SQLSTATE 비교 */
        fun state(expected: String): ThrowingConsumer<Throwable> =
            ThrowingConsumer { x -> assertThat(sqlState(x)).isEqualTo(expected) }
    }

    @Test
    @DisplayName("Step 1: eqp 테이블 · 유형 11종(A1.3 10종 + 키트 부속) · 규칙 · 세부 권한 시드, 규칙 기간 겹침은 EXCLUDE 거부")
    fun schemaAndSeeds() {
        conn().use { c ->
            c.createStatement().use { st ->
                assertThat(scalar(st, "SELECT count(*) FROM information_schema.tables WHERE table_schema = 'eqp'"))
                    .isEqualTo(18L)   // 14 + V0014 measurement_trace(Step 9) + V0064 flight_plan · flight_plan_event + V0076 flight_rule
                assertThat(scalar(st, "SELECT count(*) FROM eqp.equipment_type")).isEqualTo(11L)
                assertThat(scalar(st, "SELECT count(*) FROM eqp.calibration_rule")).isEqualTo(11L)
                assertThat(scalar(st, "SELECT pre_use_check->'anvil'->>'target' FROM eqp.calibration_rule r JOIN " +
                    "eqp.equipment_type t ON t.id = r.type_id WHERE t.code = 'NDT-RH'")).isEqualTo("80")
                assertThat(scalar(st, "SELECT count(*) FROM core.role_permission WHERE permission LIKE 'eqp:%' " +
                    "AND split_part(permission, ':', 2) NOT IN ('equipment','checkout','setting')") as Long).isEqualTo(41L)   // 31 + V0064 비행계획 10
                assertThatThrownBy {
                    st.execute("INSERT INTO eqp.calibration_rule(id, type_id, interval_months, legal_basis, " +
                        "effective_from) VALUES (gen_random_uuid(), '" + RH_TYPE + "', 6, '합성', DATE '2026-01-01')")
                }.satisfies(state("23P01"))
            }
        }
    }

    @Test
    @DisplayName("TC-EQP-002(DB): no_double_booking EXCLUDE — 겹치는 기간 23P01, 경계 맞닿음 허용, 취소하면 슬롯 해제")
    fun noDoubleBooking() {
        conn().use { c ->
            c.createStatement().use { st ->
                val e = equipment(st)
                val ins = "INSERT INTO eqp.reservation(id, equipment_id, project_id, period, status, requested_by) VALUES " +
                    "(gen_random_uuid(), '" + e + "', '" + project + "', daterange(DATE '%s', DATE '%s'), '%s', '" + ACTOR + "')"
                st.execute(ins.format("2026-11-01", "2026-11-04", "REQUESTED"))
                assertThatThrownBy { st.execute(ins.format("2026-11-03", "2026-11-06", "REQUESTED")) }
                    .satisfies(state("23P01"))
                st.execute(ins.format("2026-11-04", "2026-11-06", "CONFIRMED"))   // [11-01,11-04) 와 맞닿음
                st.execute(ins.format("2026-11-02", "2026-11-03", "CANCELLED"))    // 비활성 상태는 제약 밖
                st.execute("UPDATE eqp.reservation SET status = 'CANCELLED' WHERE equipment_id = '" + e +
                    "' AND lower(period) = DATE '2026-11-01'")
                st.execute(ins.format("2026-11-02", "2026-11-04", "REQUESTED"))
                assertThatThrownBy { st.execute(ins.format("2026-11-10", "2026-11-10", "REQUESTED")) }
                    .isInstanceOf(SQLException::class.java)   // 빈 기간 CHECK
            }
        }
    }

    @Test
    @DisplayName("BR-EQP-004: 활성 반출은 장비당 1건(ux_active_checkout), sync_conflict 행은 예외 · clientOpId 유니크")
    fun activeCheckoutUnique() {
        conn().use { c ->
            c.createStatement().use { st ->
                val e = equipment(st)
                val ins = "INSERT INTO eqp.checkout(id, equipment_id, project_id, out_by, out_at, pre_check, client_op_id, " +
                    "sync_conflict) VALUES (gen_random_uuid(), '" + e + "', '" + project + "', '" + ACTOR +
                    "', now(), '{}', '%s', %s)"
                val op = UUID.randomUUID()
                st.execute(ins.format(op, "false"))
                assertThatThrownBy { st.execute(ins.format(UUID.randomUUID(), "false")) }
                    .satisfies(state("23505"))
                st.execute(ins.format(UUID.randomUUID(), "true"))
                assertThatThrownBy { st.execute(ins.format(op, "true")) }
                    .satisfies(state("23505"))
            }
        }
    }

    @Test
    @DisplayName("TC-EQP-008(DB): Override 유효기간 8일 → CHECK 위반(23514), 7일 허용 · 사유 필수 · append-only")
    fun overrideMax7Days() {
        conn().use { c ->
            c.createStatement().use { st ->
                val ins = "INSERT INTO eqp.calibration_override(id, equipment_id, reason, valid_from, valid_to, approved_by) " +
                    "VALUES (gen_random_uuid(), '" + eq + "', '%s', DATE '2026-10-01', DATE '%s', '" + ACTOR + "')"
                assertThatThrownBy { st.execute(ins.format("합성 예외 사유", "2026-10-08")) }
                    .satisfies(state("23514"))
                assertThatThrownBy { st.execute(ins.format("짧음", "2026-10-03")) }
                    .satisfies(state("23514"))
                st.execute(ins.format("합성 예외 사유", "2026-10-07"))
                assertThatThrownBy { st.execute("UPDATE eqp.calibration_override SET valid_to = DATE '2026-10-02'") }
                    .hasMessageContaining("append-only")
            }
        }
    }

    @Test
    @DisplayName("NFR-EQP-03 · BR-EQP-008: 교정 이력 UPDATE/DELETE 거부, 장비 행 DELETE 거부(폐기는 상태), 차기일 ≤ 교정일 거부, 시리얼 중복 거부")
    fun immutability() {
        conn().use { c ->
            c.createStatement().use { st ->
                st.execute("INSERT INTO eqp.calibration(id, equipment_id, calibrated_on, next_due_on, result, created_by) VALUES " +
                    "(gen_random_uuid(), '" + eq + "', DATE '2026-03-10', DATE '2027-03-09', 'PASS', '" + ACTOR + "')")
                assertThatThrownBy { st.execute("UPDATE eqp.calibration SET result = 'FAIL' WHERE equipment_id = '" + eq + "'") }
                    .hasMessageContaining("EQP-409-010")
                assertThatThrownBy { st.execute("DELETE FROM eqp.calibration WHERE equipment_id = '" + eq + "'") }
                    .hasMessageContaining("append-only")
                assertThatThrownBy { st.execute("DELETE FROM eqp.equipment WHERE id = '" + eq + "'") }
                    .hasMessageContaining("BR-EQP-008")
                assertThatThrownBy {
                    st.execute("INSERT INTO eqp.calibration(id, equipment_id, calibrated_on, next_due_on, " +
                        "result, created_by) VALUES (gen_random_uuid(), '" + eq + "', DATE '2026-03-10', DATE '2026-03-10', " +
                        "'PASS', '" + ACTOR + "')")
                }.satisfies(state("23514"))
                assertThatThrownBy {
                    st.execute(("INSERT INTO eqp.equipment(id, code, type_id, serial_no, qr_secret, " +
                        "created_by, updated_by) VALUES (gen_random_uuid(), 'EQ-DUP-0001', '%s', 'SYN-1', " +
                        "decode(repeat('cd', 32), 'hex'), '%s', '%s')").format(RH_TYPE, ACTOR, ACTOR))
                }.satisfies(state("23505"))
            }
        }
    }

    @Test
    @DisplayName("V0064 비행계획(DB): 관할 승인 없이 제출 · 승인 금지, 승인자 = 작성자 · 조종자 금지(4-eyes CHECK), 반려 사유 필수, 이력 append-only")
    fun flightPlanConstraints() {
        conn().use { c ->
            c.createStatement().use { st ->
                val drone = equipment(st)
                val pilot = UUID.randomUUID()
                val other = UUID.randomUUID()
                st.execute(("INSERT INTO eqp.drone_profile(equipment_id, registration_no, mtow_kg, updated_by) VALUES " +
                    "('%s', 'SYN-UAV-MIG-%d', 6.5, '%s')").format(drone, serial, ACTOR))
                val plan = UUID.randomUUID()
                st.execute(("INSERT INTO eqp.flight_plan(id, equipment_id, project_id, site_name, planned_from, planned_to, " +
                    "max_alt_m, area, pilot_id, created_by) VALUES ('%s', '%s', '%s', '합성 현장', '2026-12-10T01:00:00Z', " +
                    "'2026-12-10T02:00:00Z', 60, '[[127.0,37.5],[127.01,37.5],[127.01,37.51]]', '%s', '%s')")
                    .format(plan, drone, project, pilot, ACTOR))
                assertThatThrownBy { st.execute("UPDATE eqp.flight_plan SET status = 'SUBMITTED' WHERE id = '$plan'") }
                    .hasMessageContaining("ck_fp_authority_required")
                val approval = UUID.randomUUID()
                st.execute(("INSERT INTO eqp.flight_approval(id, equipment_id, project_id, approval_no, area, max_alt_m, " +
                    "valid_from, valid_to, created_by) VALUES ('%s', '%s', '%s', 'SYN-DOS-MIG', " +
                    "'[[127.0,37.5],[127.01,37.5],[127.01,37.51]]', 60, '2026-12-09T00:00:00Z', '2026-12-11T00:00:00Z', '%s')")
                    .format(approval, drone, project, ACTOR))
                st.execute("UPDATE eqp.flight_plan SET status = 'SUBMITTED', flight_approval_id = '$approval' WHERE id = '$plan'")
                assertThatThrownBy {
                    st.execute("UPDATE eqp.flight_plan SET status = 'APPROVED', decided_by = '$ACTOR' WHERE id = '$plan'")
                }.hasMessageContaining("ck_fp_4eyes")
                assertThatThrownBy {
                    st.execute("UPDATE eqp.flight_plan SET status = 'APPROVED', decided_by = '$pilot' WHERE id = '$plan'")
                }.hasMessageContaining("ck_fp_4eyes")
                assertThatThrownBy { st.execute("UPDATE eqp.flight_plan SET status = 'REJECTED', decided_by = '$other' WHERE id = '$plan'") }
                    .hasMessageContaining("ck_fp_reject_reason")
                st.execute("UPDATE eqp.flight_plan SET status = 'APPROVED', decided_by = '$other' WHERE id = '$plan'")
                assertThatThrownBy { st.execute("UPDATE eqp.flight_plan SET status = 'COMPLETED' WHERE id = '$plan'") }
                    .hasMessageContaining("ck_fp_completed_log")
                st.execute(("INSERT INTO eqp.flight_plan_event(plan_id, action, to_status, actor_id) VALUES ('%s', 'CREATE', " +
                    "'DRAFT', '%s')").format(plan, ACTOR))
                assertThatThrownBy { st.execute("UPDATE eqp.flight_plan_event SET action = 'X' WHERE plan_id = '$plan'") }
                    .hasMessageContaining("EQP-409-010")
                assertThatThrownBy { st.execute("DELETE FROM eqp.flight_plan_event WHERE plan_id = '$plan'") }
                    .hasMessageContaining("append-only")
            }
        }
    }

    @Test
    @DisplayName("V0076 비행 법령 기준값: 5행 모두 원문 대조(출처 URL · 조문 · 확인일), 고도 150 m(2020-02-28~), 같은 규칙 기간 겹침 거부")
    fun flightRules() {
        conn().use { c ->
            c.createStatement().use { st ->
                assertThat(scalar(st, "SELECT count(*) FROM eqp.flight_rule WHERE verified AND source_url LIKE " +
                    "'https://www.law.go.kr/%' AND verified_on = DATE '2026-12-03'")).isEqualTo(5L)
                assertThat(scalar(st, "SELECT value_num::text || unit || '@' || effective_from FROM eqp.flight_rule " +
                    "WHERE rule_code = 'ALTITUDE_APPROVAL_M'")).isEqualTo("150.00m@2020-02-28")
                assertThatThrownBy {
                    st.execute("INSERT INTO eqp.flight_rule(id, rule_code, value_num, unit, description, effective_from) " +
                        "VALUES (gen_random_uuid(), 'ALTITUDE_APPROVAL_M', 120, 'm', '합성', DATE '2027-01-01')")
                }.hasMessageContaining("flight_rule_excl")
                assertThatThrownBy {
                    st.execute("INSERT INTO eqp.flight_rule(id, rule_code, description, effective_from, verified) " +
                        "VALUES (gen_random_uuid(), 'SYN', '합성', DATE '2027-01-01', true)")
                }.hasMessageContaining("ck_flight_rule_verified")
            }
        }
    }
}
