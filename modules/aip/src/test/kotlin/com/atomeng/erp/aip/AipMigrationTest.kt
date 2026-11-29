package com.atomeng.erp.aip

import com.atomeng.common.testing.EmbeddedPg
import java.sql.Connection
import java.sql.DriverManager
import java.sql.SQLException
import java.sql.Statement
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.flywaydb.core.Flyway
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/**
 * aip 스키마 마이그레이션 시험 — 내장 PostgreSQL 16, 합성 데이터만.
 * TC-AIP-017(감사 월 파티션 · PK (job_id, created_at) · append-only), BR-AIP-012(DB 트리거), BR-AIP-002(폭 ↔ 스케일 CHECK),
 * 배포 별칭 기간 겹침 금지(btree_gist EXCLUDE), 시드 레지스트리.
 */
class AipMigrationTest {

    @Test
    @DisplayName("TC-AIP-017: 현재월 · 다음달 INSERT → 해당 월 파티션(3개월 선생성), 같은 (job_id, created_at) 재삽입 → PK 위반, 수정 · 삭제 금지")
    fun auditPartitions() {
        conn().use { c ->
            c.createStatement().use { st ->
                val now = LocalDate.now(ZoneOffset.UTC).withDayOfMonth(1)
                for (m in 0..3) {
                    assertThat(scalar(st, "SELECT to_regclass('" + partitionName(now.plusMonths(m.toLong())) + "')")).isNotNull()
                }
                val j1 = job(st)
                val cur = now.withDayOfMonth(15).toString() + "T03:00:00Z"
                val next = now.plusMonths(1).withDayOfMonth(2).toString() + "T03:00:00Z"
                st.execute(("INSERT INTO aip.inference_audit(job_id, created_at, service_code, input_sha256) VALUES " +
                    "('%s', '%s', 'CRACK_DETECT', '%s'), ('%s', '%s', 'CRACK_DETECT', '%s')")
                    .format(j1, cur, "a".repeat(64), j1, next, "a".repeat(64)))
                assertThat(scalar(st, "SELECT tableoid::regclass::text FROM aip.inference_audit WHERE job_id = '" + j1 +
                    "' AND created_at = '" + cur + "'")).isEqualTo(partitionName(now))
                assertThat(scalar(st, "SELECT tableoid::regclass::text FROM aip.inference_audit WHERE job_id = '" + j1 +
                    "' AND created_at = '" + next + "'")).isEqualTo(partitionName(now.plusMonths(1)))
                assertThatThrownBy {
                    st.execute(("INSERT INTO aip.inference_audit(job_id, created_at, service_code, " +
                        "input_sha256) VALUES ('%s', '%s', 'CRACK_DETECT', '%s')").format(j1, cur, "a".repeat(64)))
                }.isInstanceOf(SQLException::class.java).hasMessageContaining("duplicate key")
                assertThatThrownBy { st.execute("UPDATE aip.inference_audit SET latency_ms = 1 WHERE job_id = '$j1'") }
                    .hasMessageContaining("AIP_APPEND_ONLY")
                assertThatThrownBy { st.execute("DELETE FROM aip.inference_audit WHERE job_id = '$j1'") }
                    .hasMessageContaining("AIP_APPEND_ONLY")
                // 선생성 범위 밖(+6개월) — 파티션이 없으면 실패, ensure 후 성공(배치 보장)
                val far = now.plusMonths(6).withDayOfMonth(3).toString() + "T00:00:00Z"
                assertThatThrownBy {
                    st.execute(("INSERT INTO aip.inference_audit(job_id, created_at, service_code, " +
                        "input_sha256) VALUES ('%s', '%s', 'X', '%s')").format(j1, far, "a".repeat(64)))
                }.hasMessageContaining("no partition")
                assertThat(scalar(st, "SELECT aip.ensure_audit_partition('" + now.plusMonths(6) + "')")).isEqualTo("t")
                assertThat(scalar(st, "SELECT aip.ensure_audit_partition('" + now.plusMonths(6) + "')")).isEqualTo("f")
                st.execute(("INSERT INTO aip.inference_audit(job_id, created_at, service_code, input_sha256) VALUES " +
                    "('%s', '%s', 'X', '%s')").format(j1, far, "a".repeat(64)))
            }
        }
    }

    @Test
    @DisplayName("BR-AIP-012 DB 가드: 결정 시점 true 거부 · 데이터셋 커밋 없이 true 전환 거부 · 커밋 후 되돌리기 거부")
    fun trainingEligibleGuard() {
        conn().use { c ->
            c.createStatement().use { st ->
                val j = job(st)
                val photo = attachment(st)
                val s1 = UUID.fromString(scalar(st, ("INSERT INTO aip.suggestion(job_id, project_id, photo_attachment_id, " +
                    "defect_type, geometry, confidence) VALUES ('%s', '%s', '%s', 'CRACK', '{}', 0.9) RETURNING id")
                    .format(j, project, photo)))
                assertThatThrownBy {
                    st.execute(("INSERT INTO aip.feedback(suggestion_id, decision, decided_by, " +
                        "training_eligible) VALUES ('%s', 'ACCEPTED', '%s', true)").format(s1, ACTOR))
                }.hasMessageContaining("AIP_TRAINING_ELIGIBLE_AT_DECISION")
                val fb = UUID.fromString(scalar(st, ("INSERT INTO aip.feedback(suggestion_id, decision, decided_by) VALUES " +
                    "('%s', 'ACCEPTED', '%s') RETURNING id").format(s1, ACTOR)))
                assertThatThrownBy { st.execute("UPDATE aip.feedback SET training_eligible = true WHERE id = '$fb'") }
                    .hasMessageContaining("AIP_TRAINING_ELIGIBLE_WITHOUT_COMMIT")
                val task = UUID.fromString(scalar(st, ("INSERT INTO aip.label_task(source, feedback_id, image_attachment_id, " +
                    "image_sha256, priority_score, guideline_version, status) VALUES ('FEEDBACK', '%s', '%s', '%s', 0.1, " +
                    "'g1.0', 'DONE') RETURNING id").format(fb, photo, "c".repeat(64))))
                val ds = UUID.fromString(scalar(st, ("INSERT INTO aip.dataset_version(name, lakefs_repo, lakefs_commit, tag, " +
                    "split_manifest, data_card, committed_by) VALUES ('crack-seg', 'crack-seg', '%s', 'v-test', '{}', '{}', " +
                    "'%s') RETURNING id").format("e".repeat(64), ACTOR)))
                st.execute(("INSERT INTO aip.dataset_item(dataset_version_id, feedback_id, label_task_id, image_sha256, split) " +
                    "VALUES ('%s', '%s', '%s', '%s', 'train')").format(ds, fb, task, "c".repeat(64)))
                st.execute("UPDATE aip.feedback SET committed_dataset_id = '%s', training_eligible = true WHERE id = '%s'"
                    .format(ds, fb))
                assertThatThrownBy { st.execute("UPDATE aip.feedback SET training_eligible = false WHERE id = '$fb'") }
                    .hasMessageContaining("AIP_TRAINING_ELIGIBLE_REVOKE")
                assertThatThrownBy {
                    st.execute("UPDATE aip.feedback SET decision = 'REJECTED', reason_code = 'X' WHERE id = '" +
                        fb + "'")
                }.hasMessageContaining("AIP_FEEDBACK_IMMUTABLE")
                st.execute("INSERT INTO aip.job_event(job_id, kind, payload) VALUES ('$j', 'STATE', '{}')")
                assertThatThrownBy { st.execute("UPDATE aip.job_event SET kind = 'LOG' WHERE job_id = '$j'") }
                    .hasMessageContaining("AIP_APPEND_ONLY")
            }
        }
    }

    @Test
    @DisplayName("BR-AIP-002 CHECK: 스케일 없는(NONE) 제안에 폭 수치 금지")
    fun widthNeedsScale() {
        conn().use { c ->
            c.createStatement().use { st ->
                val j = job(st)
                val photo = attachment(st)
                assertThatThrownBy {
                    st.execute(("INSERT INTO aip.suggestion(job_id, photo_attachment_id, defect_type, geometry, " +
                        "confidence, width_max_mm, scale_source) VALUES ('%s', '%s', 'CRACK', '{}', 0.8, 0.3, 'NONE')")
                        .format(j, photo))
                }.hasMessageContaining("ck_width_needs_scale")
                st.execute(("INSERT INTO aip.suggestion(job_id, photo_attachment_id, defect_type, geometry, confidence, " +
                    "width_max_mm, scale_source) VALUES ('%s', '%s', 'CRACK', '{}', 0.8, 0.3, 'ARUCO')").format(j, photo))
            }
        }
    }

    @Test
    @DisplayName("배포 별칭: 같은 서비스 · 별칭 활성 기간 겹침 거부(EXCLUDE), 시드 production 5건")
    fun deploymentOverlap() {
        conn().use { c ->
            c.createStatement().use { st ->
                assertThat(scalar(st, "SELECT count(*) FROM aip.deployment WHERE alias = 'production' AND active_to IS NULL"))
                    .isEqualTo("5")
                assertThatThrownBy {
                    st.execute("INSERT INTO aip.deployment(service_code, alias, model_version_id, traffic_pct) " +
                        "VALUES ('CRACK_DETECT', 'production', '01920000-0000-7000-8000-00000000a101', 100)")
                }.hasMessageContaining("ex_deployment_alias_period")
                st.execute("INSERT INTO aip.deployment(service_code, alias, model_version_id, traffic_pct) " +
                    "VALUES ('CRACK_DETECT', 'canary', '01920000-0000-7000-8000-00000000a101', 10)")
                assertThat(scalar(st, "SELECT count(*) FROM core.role_permission WHERE permission LIKE 'aip:suggestion:%'"))
                    .isEqualTo("6")
            }
        }
    }

    companion object {
        lateinit var url: String

        @JvmField
        val ACTOR: UUID = UUID.randomUUID()
        lateinit var project: UUID

        @BeforeAll
        @JvmStatic
        fun migrate() {
            url = EmbeddedPg.newDatabaseUrl("aip_mig")
            assertThat(Flyway.configure().dataSource(url, EmbeddedPg.user(), EmbeddedPg.password())
                .schemas("core", "aip").createSchemas(true)
                .locations("classpath:db/migration/core", "classpath:db/migration/aip")
                .load().migrate().success).isTrue()
            conn().use { c ->
                c.createStatement().use { st ->
                    val client = UUID.randomUUID()
                    project = UUID.randomUUID()
                    st.execute(("INSERT INTO core.client(id, client_no, name, client_type, created_by, updated_by) VALUES " +
                        "('%s', 'CL-AIP-1', '합성고객', 'PRIVATE', '%s', '%s')").format(client, ACTOR, ACTOR))
                    st.execute(("INSERT INTO core.project(id, project_no, name, service_type, client_id, created_by, updated_by) " +
                        "VALUES ('%s', 'PRJ-AIP-0001', '합성 프로젝트', 'PRECISE_DIAG', '%s', '%s', '%s')")
                        .format(project, client, ACTOR, ACTOR))
                }
            }
        }

        @JvmStatic
        fun conn(): Connection = DriverManager.getConnection(url, EmbeddedPg.user(), EmbeddedPg.password())

        @JvmStatic
        fun scalar(st: Statement, sql: String): String? = st.executeQuery(sql).use { rs ->
            rs.next()
            rs.getString(1)
        }

        @JvmStatic
        fun job(st: Statement): UUID = UUID.fromString(scalar(st, ("INSERT INTO aip.job(service_code, requested_by, input_sha256, " +
            "vram_budget_mb, project_id) VALUES ('CRACK_DETECT', '%s', '%s', 1200, '%s') RETURNING id")
            .format(ACTOR, "a".repeat(64), project)))

        @JvmStatic
        fun attachment(st: Statement): UUID {
            val id = UUID.randomUUID()
            st.execute(("INSERT INTO core.attachment(id, bucket, object_key, file_name, mime_type, size_bytes, sha256, chain_hash, " +
                "owner_module, owner_type, owner_id, chain_scope, created_by) VALUES ('%s', 'photos', 'k/%s', 'syn.png', " +
                "'image/png', 10, '%s', '%s', 'AIP', 'Synthetic', '%s', '%s', '%s')").format(id, id, "c".repeat(64),
                "d".repeat(64), id, UUID.randomUUID(), ACTOR))
            return id
        }

        @JvmStatic
        fun partitionName(month: LocalDate): String = "aip.inference_audit_" + month.format(DateTimeFormatter.ofPattern("yyyyMM"))
    }
}
