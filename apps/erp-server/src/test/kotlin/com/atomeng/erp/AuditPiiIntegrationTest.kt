package com.atomeng.erp

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.audit.AuditPartitionMaintenance
import com.atomeng.erp.support.IntegrationTestBase
import java.time.LocalDate
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

/** 00-IMPL Step 6 감사 로그 — @Audited, PII 마스킹, VIEW_PII (TC-CORE-010), 월 파티션 배치 */
@ExtendWith(OutputCaptureExtension::class)
class AuditPiiIntegrationTest : IntegrationTestBase() {

    @Autowired
    lateinit var auditLog: AuditLog

    @Autowired
    lateinit var partitions: AuditPartitionMaintenance

    private fun employee(name: String, disabled: Boolean): UUID {
        val id = UUID.randomUUID()
        jdbc.update(
            """
            INSERT INTO core.employee(id, emp_no, name, hire_date, is_disabled_worker, created_by, updated_by)
            VALUES (?, ?, ?, DATE '2023-05-02', ?, ?, ?)
            """.trimIndent(),
            id, "P-" + id.toString().substring(0, 8), name, disabled, id, id,
        )
        return id
    }

    @Test
    @DisplayName("TC-CORE-010: PII 조회 API → audit_log VIEW_PII 1건, 감사·애플리케이션 로그에 원문 없음")
    fun tcCore010_viewPiiIsAuditedAndMasked(output: CapturedOutput) {
        val rawName = "합성직원가나다"
        val emp = employee(rawName, true)
        val admin = actor()

        mvc.perform(`as`(get("/api/v1/core/employees/$emp/sensitive"), admin, "ADMIN"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value(rawName)) // 권한자 응답은 원문
            .andExpect(jsonPath("$.disabledWorker").value(true))

        val rows = jdbc.queryForList(
            """
            SELECT action, actor_id, target_type, after_json::text AS after FROM core.audit_log
             WHERE target_id = ? ORDER BY id
            """.trimIndent(),
            emp,
        )
        assertThat(rows).hasSize(1)
        val row = rows[0]
        assertThat(row["action"]).isEqualTo("VIEW_PII")
        assertThat(row["target_type"]).isEqualTo("Employee")
        assertThat(row["actor_id"]).isEqualTo(admin)
        val after = row["after"] as String
        assertThat(after).contains("합*****다").doesNotContain(rawName)
        assertThat(after).contains("\"disabledWorker\": \"***\"")
        assertThat(output.all).contains("VIEW_PII").doesNotContain(rawName)
        assertThat(auditLog.verifyChain()).isEmpty()
    }

    @Test
    @DisplayName("SEC-CORE-001: 개인(INDIVIDUAL) 고객 생성 감사 로그 → 이름 · 주소 원문 없음(가림), 법인 고객은 원문 유지")
    fun individualClientAuditIsMasked() {
        val rawName = "합성개인고객가"
        val rawAddress = "서울시 합성구 비밀로 77"
        val r = mvc.perform(
            `as`(
                postJson(
                    "/api/v1/core/clients",
                    "{\"name\":\"" + rawName + "\",\"clientType\":\"INDIVIDUAL\",\"address\":\"" + rawAddress + "\"}",
                ),
                actor(), "SALES",
            ),
        ).andExpect(status().isCreated()).andReturn()
        val id = UUID.fromString(json(r).get("id").asText())
        val after = jdbc.queryForObject(
            "SELECT after_json::text FROM core.audit_log WHERE target_id = ? " +
                "AND action = 'CREATE'",
            String::class.java, id,
        )
        assertThat(after).doesNotContain(rawName).doesNotContain(rawAddress).contains("합*****가")

        val corpName = "합성법인고객-" + UUID.randomUUID()
        val corp = createClient(actor(), corpName)
        assertThat(
            jdbc.queryForObject(
                "SELECT after_json::text FROM core.audit_log WHERE target_id = ? " +
                    "AND action = 'CREATE'",
                String::class.java, corp,
            ),
        ).contains(corpName)
    }

    @Test
    @DisplayName("TC-CORE-010 보조: 권한 없는 역할(PM)·AUDITOR 비교 — 거부 시 VIEW_PII 미기록, AUDITOR 조회는 기록")
    fun deniedViewIsNotAudited() {
        val emp = employee("합성직원라마", false)
        mvc.perform(`as`(get("/api/v1/core/employees/$emp/sensitive"), actor(), "PM"))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("CORE-403-001"))
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core.audit_log WHERE target_id = ?", Int::class.java, emp))
            .isZero()
        mvc.perform(`as`(get("/api/v1/core/employees/$emp/sensitive"), actor(), "AUDITOR"))
            .andExpect(status().isOk())
        assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM core.audit_log WHERE target_id = ? AND action = 'VIEW_PII'",
                Int::class.java, emp,
            ),
        ).isEqualTo(1)
    }

    @Test
    @DisplayName("Step6: 월 파티션 배치 — 다음·다다음 달 audit_log 파티션 생성(멱등)")
    fun partitionMaintenance() {
        partitions.ensureNextPartitions()
        partitions.ensureNextPartitions()
        val in2 = LocalDate.now().plusMonths(2)
        val name = "audit_log_%d%02d".format(in2.year, in2.monthValue)
        assertThat(
            jdbc.queryForObject(
                """
                SELECT count(*) FROM pg_inherits i JOIN pg_class c ON c.oid = i.inhrelid
                 WHERE i.inhparent = 'core.audit_log'::regclass AND c.relname = ?
                """.trimIndent(),
                Int::class.java, name,
            ),
        ).isEqualTo(1)
    }
}
