package com.atomeng.erp.fac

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

/** 02-IMPL Step 1 FacMigrationTest — 내장 PostgreSQL 16 (ltree·pg_trgm·btree_gist 포함, PostGIS 제외) */
internal class FacMigrationTest {

    @Test
    @DisplayName("Step1: fac 테이블 15개(+node_defect_ref) + 시드 규칙 적재 — V0006 예시 행은 V0075 에서 폐기, 쓰는 행은 원문 대조")
    fun schemaAndSeed() {
        conn().use { c ->
            c.createStatement().use { st ->
                assertThat(scalar(st, "SELECT count(*) FROM information_schema.tables WHERE table_schema = 'fac'"))
                    .isEqualTo(15L)
                assertThat(scalar(st, "SELECT count(*) FROM fac.inspection_cycle_rule") as Long).isGreaterThanOrEqualTo(30L)
                assertThat(scalar(st, "SELECT count(*) FROM fac.inspection_cycle_rule WHERE legal_reference LIKE '%⚠️ 예시%' " +
                    "AND retired_at IS NULL")).`as`("예시 행은 모두 폐기(V0075)").isEqualTo(0L)
                assertThat(scalar(st, "SELECT count(*) FROM fac.inspection_cycle_rule WHERE retired_at IS NULL AND NOT verified"))
                    .`as`("쓰는 행은 모두 원문 대조").isEqualTo(0L)
                assertThat(scalar(st, "SELECT count(*) FROM fac.inspection_cycle_rule WHERE approved_by IS NOT NULL"))
                    .`as`("QA 승인 전").isEqualTo(0L)
            }
        }
    }

    @Test
    @DisplayName("V0075: 원문 대조 규칙 50행 · 출처 URL · 조문 · 시행일 · 확인일, 핵심 값(최초 정밀점검 48 · 최초 진단 132 · 건축물관리법 60/36−1일)")
    fun verifiedCycleRules() {
        conn().use { c ->
            c.createStatement().use { st ->
                assertThat(scalar(st, "SELECT count(*) FROM fac.inspection_cycle_rule WHERE retired_at IS NULL " +
                    "AND law_code IN ('SITBEOP','BMA')")).isEqualTo(50L)
                assertThat(scalar(st, "SELECT count(*) FROM fac.inspection_cycle_rule WHERE verified AND (source_url NOT LIKE " +
                    "'https://www.law.go.kr/%' OR source_article IS NULL OR verified_on <> DATE '2026-12-03')")).isEqualTo(0L)
                assertThat(scalar(st, "SELECT first_due_months FROM fac.inspection_cycle_rule " +
                    "WHERE rule_code = 'SITBEOP-CLASS2-DET-NG-L2026'")).isEqualTo(48)
                assertThat(scalar(st, "SELECT first_due_months FROM fac.inspection_cycle_rule " +
                    "WHERE rule_code = 'SITBEOP-CLASS1-PD-NG-L2018'")).isEqualTo(132)
                assertThat(scalar(st, "SELECT first_due_months::text || '/' || cycle_months || '/' || due_offset_days " +
                    "FROM fac.inspection_cycle_rule WHERE rule_code = 'BMA-BMA-CHK-L2020'")).isEqualTo("60/36/-1")
                // 제3종 정밀안전점검은 D · E 등급만, 2023-05-16 부터
                assertThat(scalar(st, "SELECT string_agg(DISTINCT grade::text, ',' ORDER BY grade::text) || '@' || min(effective_from) " +
                    "FROM fac.inspection_cycle_rule WHERE retired_at IS NULL AND facility_class = 'CLASS3' " +
                    "AND inspection_type = 'DETAILED'")).isEqualTo("D,E@2023-05-16")
                // 2026-08-28 부터 정밀점검 · 진단은 완료한 달의 마지막 날 기준(비고 8)
                assertThat(scalar(st, "SELECT count(*) FROM fac.inspection_cycle_rule WHERE retired_at IS NULL " +
                    "AND inspection_type IN ('DETAILED','PRECISION_DIAG') AND basis_month_end <> (effective_from >= DATE '2026-08-28')"))
                    .isEqualTo(0L)
                // 정밀안전진단은 제1종만(건축물 — 비고 6의2 · 6의3 은 건축물 제외)
                assertThat(scalar(st, "SELECT count(*) FROM fac.inspection_cycle_rule WHERE retired_at IS NULL " +
                    "AND inspection_type = 'PRECISION_DIAG' AND facility_class <> 'CLASS1'")).isEqualTo(0L)
            }
        }
    }

    @Test
    @DisplayName("V0075: verified 행은 출처 필수(CHECK), 폐기 행은 기간이 겹쳐도 된다(EXCLUDE 는 쓰는 행만)")
    fun verifiedNeedsSourceAndRetiredMayOverlap() {
        conn().use { c ->
            c.createStatement().use { st ->
                val ins = "INSERT INTO fac.inspection_cycle_rule(id, rule_code, law_code, facility_class, grade, inspection_type, " +
                    "cycle_months, effective_from, legal_reference, verified, source_url, retired_at, retired_reason) VALUES " +
                    "(gen_random_uuid(), '%s', 'TEST2', 'CLASS1', 'A', 'REGULAR', 6, DATE '2020-01-01', '시험', %s, %s, %s, %s)"
                assertThatThrownBy { st.execute(ins.format("V-1", "true", "NULL", "NULL", "NULL")) }
                    .hasMessageContaining("ck_rule_verified_source")
                st.execute(ins.format("V-2", "false", "NULL", "NULL", "NULL"))
                st.execute(ins.format("V-3", "false", "NULL", "now()", "'대체됨'"))   // 폐기 행 — 겹쳐도 됨
                assertThatThrownBy { st.execute(ins.format("V-4", "false", "NULL", "NULL", "NULL")) }
                    .hasMessageContaining("inspection_cycle_rule_excl")
                assertThatThrownBy { st.execute(ins.format("V-5", "false", "NULL", "now()", "NULL")) }
                    .hasMessageContaining("ck_rule_retired_reason")
            }
        }
    }

    @Test
    @DisplayName("TC-FAC-007: grade_history UPDATE·DELETE·TRUNCATE → 예외(restrict_violation 23001), 행 변경 없음")
    fun tcFac007_gradeHistoryIsAppendOnly() {
        conn().use { c ->
            c.createStatement().use { st ->
                assertThatThrownBy { st.executeUpdate("UPDATE fac.grade_history SET grade = 'A'") }
                    .isInstanceOfSatisfying(SQLException::class.java) { e ->
                        assertThat(e.sqlState).isEqualTo("23001")
                        assertThat(e.message).contains("append-only")
                    }
                assertThatThrownBy { st.executeUpdate("DELETE FROM fac.grade_history") }
                    .isInstanceOfSatisfying(SQLException::class.java) { e -> assertThat(e.sqlState).isEqualTo("23001") }
                assertThatThrownBy { st.execute("TRUNCATE fac.grade_history") }
                    .isInstanceOfSatisfying(SQLException::class.java) { e -> assertThat(e.sqlState).isEqualTo("23001") }
                assertThat(scalar(st, "SELECT grade FROM fac.grade_history WHERE building_id = '$buildingId'"))
                    .isEqualTo("B")
            }
        }
    }

    @Test
    @DisplayName("BR-FAC-006: 같은 (법령·종별·등급·유형) 규칙의 시행 기간 중복 → EXCLUDE 위반, 연속 기간은 허용")
    fun cycleRulePeriodsMustNotOverlap() {
        conn().use { c ->
            c.createStatement().use { st ->
                val ins = "INSERT INTO fac.inspection_cycle_rule(id, rule_code, law_code, facility_class, grade, " +
                    "inspection_type, cycle_months, effective_from, effective_to, legal_reference) VALUES " +
                    "(gen_random_uuid(), '%s', 'TEST', 'CLASS1', 'B', 'DETAILED', %d, DATE '%s', %s, '⚠️ 예시 테스트')"
                st.execute(ins.format("T-1", 36, "2020-01-01", "DATE '2027-01-01'"))
                st.execute(ins.format("T-2", 30, "2027-01-01", "NULL")) // 연속 — 허용
                assertThatThrownBy { st.execute(ins.format("T-3", 24, "2026-06-01", "NULL")) }
                    .hasMessageContaining("inspection_cycle_rule_excl")
            }
        }
    }

    @Test
    @DisplayName("BR-FAC-002: 활성 시설물의 PNU+동명 유일")
    fun pnuDongUnique() {
        conn().use { c ->
            c.createStatement().use { st ->
                val site = scalar(st, "SELECT site_id FROM fac.building WHERE id = '$buildingId'") as UUID
                val a = UUID.randomUUID()
                assertThatThrownBy {
                    st.execute(("INSERT INTO fac.building(id, site_id, name, dong_name, pnu, created_by, " +
                        "updated_by) VALUES ('%s', '%s', '중복', '본관', '1100000000000000001', '%s', '%s')")
                        .format(UUID.randomUUID(), site, a, a))
                }.hasMessageContaining("ux_building_pnu_dong")
            }
        }
    }

    @Test
    @DisplayName("설계 v0.2: repair_target 대리키 — node/defect 중 NULL 허용, (repair,node,defect) 유일, 둘 다 NULL 거부")
    fun repairTargetSurrogateKey() {
        conn().use { c ->
            c.createStatement().use { st ->
                val actor = UUID.randomUUID()
                val repair = UUID.randomUUID()
                st.execute(("INSERT INTO fac.repair_history(id, building_id, method, created_by, updated_by) " +
                    "VALUES ('%s', '%s', '에폭시 주입(합성)', '%s', '%s')").format(repair, buildingId, actor, actor))
                val defect = UUID.randomUUID()
                val ins = "INSERT INTO fac.repair_target(id, repair_id, node_id, defect_id) VALUES (gen_random_uuid(), '%s', NULL, %s)"
                st.execute(ins.format(repair, "'$defect'"))
                assertThatThrownBy { st.execute(ins.format(repair, "'$defect'")) }
                    .hasMessageContaining("ux_repair_target")
                assertThatThrownBy { st.execute(ins.format(repair, "NULL")) }.hasMessageContaining("check")
            }
        }
    }

    companion object {
        lateinit var url: String
        lateinit var buildingId: UUID

        @JvmStatic
        @BeforeAll
        fun migrate() {
            url = EmbeddedPg.newDatabaseUrl("fac_mig")
            val result = Flyway.configure().dataSource(url, EmbeddedPg.user(), EmbeddedPg.password())
                .schemas("core", "fac").createSchemas(true)
                .locations("classpath:db/migration/core", "classpath:db/migration/fac").load().migrate()
            assertThat(result.success).isTrue()
            conn().use { c ->
                c.createStatement().use { st ->
                    val site = UUID.randomUUID()
                    buildingId = UUID.randomUUID()
                    val actor = UUID.randomUUID()
                    st.execute("INSERT INTO fac.site(id, name, created_by, updated_by) VALUES ('%s', '합성 단지', '%s', '%s')"
                        .format(site, actor, actor))
                    st.execute(("INSERT INTO fac.building(id, site_id, name, dong_name, pnu, created_by, updated_by) " +
                        "VALUES ('%s', '%s', '합성 본관', '본관', '1100000000000000001', '%s', '%s')")
                        .format(buildingId, site, actor, actor))
                    st.execute(("INSERT INTO fac.grade_history(id, building_id, grade, inspection_type, performed_on, source, " +
                        "recorded_by) VALUES ('%s', '%s', 'B', 'DETAILED', DATE '2024-03-14', 'MIGRATION', '%s')")
                        .format(UUID.randomUUID(), buildingId, actor))
                }
            }
        }

        @JvmStatic
        fun conn(): Connection = DriverManager.getConnection(url, EmbeddedPg.user(), EmbeddedPg.password())

        @JvmStatic
        fun scalar(st: Statement, sql: String): Any? =
            st.executeQuery(sql).use { rs ->
                rs.next()
                rs.getObject(1)
            }
    }
}
