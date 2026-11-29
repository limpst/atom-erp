package com.atomeng.erp

import com.atomeng.common.events.OutboxPublisher
import com.atomeng.common.events.OutboxRelay
import com.atomeng.common.evidence.Buckets
import com.atomeng.common.evidence.HashChain
import com.atomeng.common.evidence.ObjectStorage
import com.atomeng.erp.hrq.api.HrqEvents
import com.atomeng.erp.support.IntegrationTestBase
import com.fasterxml.jackson.databind.JsonNode
import java.awt.Color
import java.awt.Graphics2D
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import javax.imageio.ImageIO
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.header
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.transaction.support.TransactionTemplate

/**
 * 10 DEM 통합 테스트 — 감리자 지정(TC-DEM-001·002·003, BR-DEM-001), HRQ 이벤트 구독(자격 만료 · 퇴사), 감리일지
 * (TC-DEM-004·005, 오프라인 clientOpId 재전송), 증거 사진(core 첨부 · TC-DEM-009), 도서 발행 · 검토의견(TC-DEM-007·008),
 * 해체 완료 → FAC 멸실(실제 이벤트 흐름), 프로젝트 종료, 인접건축물 비교. 모든 데이터는 합성값.
 */
class DemIntegrationTest : IntegrationTestBase() {

    @Autowired
    lateinit var relay: OutboxRelay

    @Autowired
    lateinit var storage: ObjectStorage

    @Autowired
    lateinit var outbox: OutboxPublisher

    @Autowired
    lateinit var tx: TransactionTemplate

    lateinit var admin: UUID
    lateinit var pm: UUID

    @BeforeEach
    fun setUp() {
        admin = actor()
        pm = actor()
        clock.reset()
    }

    @AfterEach
    fun reset() {
        clock.reset()
    }

    private fun today(): LocalDate {
        return LocalDate.now(clock.withZone(SEOUL))
    }

    private fun drain() {
        var i = 0
        while (i < 30 && relay.pollOnce().published > 0) {
            // 연쇄 이벤트까지 모두 배달
            i++
        }
    }

    private fun events(type: String, aggregate: UUID): Int {
        return jdbc.queryForObject(
            "SELECT count(*) FROM core.outbox_event WHERE event_type = ? AND aggregate_id = ?",
            Int::class.java, type, aggregate,
        )!!
    }

    private fun lastEvent(type: String, aggregate: UUID): JsonNode {
        return objectMapper.readTree(
            jdbc.queryForObject(
                "SELECT payload::text FROM core.outbox_event " +
                    "WHERE event_type = ? AND aggregate_id = ? ORDER BY occurred_at DESC, id DESC LIMIT 1",
                String::class.java, type, aggregate,
            ),
        )
    }

    private fun putJson(url: String, body: String): MockHttpServletRequestBuilder {
        return put(url).contentType(MediaType.APPLICATION_JSON).content(body)
    }

    // ------------------------------------------------------------------ 합성 기준 데이터

    /** core.employee + hrq.employee(등록 분야 아님 — HRQ 등록요건 시험에 영향 0) + 승인된 건축기사 자격(감리 자격 예시) */
    private fun engineer(qualified: Boolean): UUID {
        val id = UUID.randomUUID()
        val empNo = "D-" + SEQ.incrementAndGet()
        jdbc.update(
            "INSERT INTO core.employee(id, emp_no, name, hire_date, created_by, updated_by) " +
                "VALUES (?, ?, '합성감리자', DATE '2020-01-01', ?, ?)",
            id, empNo, id, id,
        )
        mvc.perform(
            `as`(
                postJson(
                    "/api/v1/hrq/employees",
                    """
                        {"id":"%s","empNo":"%s","name":"합성감리자","field":"ARCH","employmentType":"FULLTIME",
                         "registeredField":false,"hiredOn":"2020-01-01","initialGrade":"SENIOR","gradeFrom":"2020-01-01"}""".trimIndent()
                        .format(id, empNo),
                ),
                admin, "ADMIN",
            ),
        )
            .andExpect(status().isCreated())
        if (qualified) {
            credential(id, "ARCH_ENG", null)
        }
        return id
    }

    private fun credential(emp: UUID, type: String, expiresOn: LocalDate?): UUID {
        val r = mvc.perform(
            `as`(
                postJson(
                    "/api/v1/hrq/employees/" + emp + "/credentials",
                    """{"typeCode":"%s","certNo":"SYN-%d","acquiredOn":"2019-01-01"%s}""".format(
                        type,
                        SEQ.incrementAndGet(), if (expiresOn == null) "" else ",\"expiresOn\":\"" + expiresOn + "\"",
                    ),
                ),
                emp, "ENG",
            ),
        )
            .andExpect(status().isCreated()).andReturn()
        val credId = UUID.fromString(json(r).get("id").asText())
        mvc.perform(`as`(postJson("/api/v1/hrq/credentials/" + credId + ":approve", "{}"), admin, "ADMIN"))
            .andExpect(status().isOk())
        return credId
    }

    private fun coreProject(): UUID {
        val client = createClient(actor(), "합성발주처-dem-" + UUID.randomUUID())
        val r = mvc.perform(
            `as`(
                postJson(
                    "/api/v1/core/projects",
                    "{\"name\":\"합성 해체감리 프로젝트\",\"serviceType\":" +
                        "\"PRECISE_DIAG\",\"clientId\":\"" + client + "\"}",
                ),
                pm, "PM",
            ),
        ).andExpect(status().isCreated()).andReturn()
        return UUID.fromString(json(r).get("id").asText())
    }

    /** 합성 해체 대상 건축물(ACTIVE) + 진행 중 점검 도래 1건 */
    private fun building(): UUID {
        val site = UUID.randomUUID()
        val b = UUID.randomUUID()
        val by = UUID.randomUUID()
        jdbc.update("INSERT INTO fac.site(id, name, created_by, updated_by) VALUES (?, '합성 해체 단지', ?, ?)", site, by, by)
        jdbc.update(
            "INSERT INTO fac.building(id, site_id, name, status, data_source, created_by, updated_by) " +
                "VALUES (?, ?, '합성 해체 대상 동', 'ACTIVE', 'MANUAL', ?, ?)",
            b, site, by, by,
        )
        val rule = jdbc.queryForObject("SELECT id FROM fac.inspection_cycle_rule ORDER BY id LIMIT 1", UUID::class.java)
        jdbc.update(
            "INSERT INTO fac.inspection_due(id, building_id, inspection_type, due_date, rule_id, calc_trace) " +
                "VALUES (?, ?, 'REGULAR', ?, ?, '{}'::jsonb)",
            UUID.randomUUID(), b, java.sql.Date.valueOf(today().plusYears(1)),
            rule,
        )
        return b
    }

    @JvmRecord
    data class Fixture(val projectId: UUID, val buildingId: UUID, val supervisionWp: UUID, val designWp: UUID)

    /** 프로젝트 투입 인원(core.employee + project_member PART) — DEM-02: PM · ENG 의 DEM 권한은 PROJECT 범위 */
    private fun member(project: UUID): UUID {
        val id = actor()
        jdbc.update(
            "INSERT INTO core.employee(id, emp_no, name, hire_date, created_by, updated_by) " +
                "VALUES (?, ?, '합성투입자', DATE '2020-01-01', ?, ?)",
            id, "DM-" + SEQ.incrementAndGet(), id, id,
        )
        join(project, id)
        return id
    }

    private fun join(project: UUID, employee: UUID) {
        jdbc.update(
            "INSERT INTO core.project_member(project_id, employee_id, role_in_project, from_date, to_date) " +
                "VALUES (?, ?, 'PART', DATE '2020-01-01', DATE '2099-12-31')",
            project, employee,
        )
    }

    private fun demProject(): Fixture {
        val project = coreProject()
        // 담당 PM 투입(RESP) — 일지 열람은 PROJECT 범위(보안 검토 2026-10-19)
        jdbc.update(
            "INSERT INTO core.employee(id, emp_no, name, hire_date, created_by, updated_by) " +
                "VALUES (?, ?, '합성PM', DATE '2020-01-01', ?, ?) ON CONFLICT (id) DO NOTHING",
            pm,
            "DPM-" + SEQ.incrementAndGet(), pm, pm,
        )
        jdbc.update(
            "INSERT INTO core.project_member(project_id, employee_id, role_in_project, from_date, to_date) " +
                "VALUES (?, ?, 'RESP', DATE '2020-01-01', DATE '2099-12-31')",
            project, pm,
        )
        val building = building()
        val r = mvc.perform(
            `as`(
                postJson(
                    "/api/v1/dem/projects",
                    """
                        {"projectId":"%s","buildingId":"%s","packages":[{"packageType":"DEM_SUPERVISION"},
                         {"packageType":"STR_DESIGN","designCode":"KDS 41"}]}""".trimIndent().format(project, building),
                ),
                pm, "PM",
            ),
        )
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("DRAFT"))
            .andExpect(jsonPath("$.workPackages.length()").value(2)).andReturn()
        var sup: UUID? = null
        var design: UUID? = null
        for (w in json(r).get("workPackages")) {
            if (w.get("packageType").asText() == "DEM_SUPERVISION") {
                sup = UUID.fromString(w.get("id").asText())
            } else {
                design = UUID.fromString(w.get("id").asText())
            }
        }
        assertThat(events("dem.work-package.created", sup!!)).isEqualTo(1)
        return Fixture(project, building, sup, design!!)
    }

    private fun assign(wp: UUID, emp: UUID, role: String, from: LocalDate, to: LocalDate?, expect: Int): JsonNode {
        val r = mvc.perform(
            `as`(
                postJson(
                    "/api/v1/dem/work-packages/" + wp + "/supervisors",
                    """{"employeeId":"%s","role":"%s","validFrom":"%s"%s}""".format(
                        emp, role, from,
                        if (to == null) "" else ",\"validTo\":\"" + to + "\"",
                    ),
                ),
                pm, "PM",
            ),
        )
            .andExpect(status().`is`(expect)).andReturn()
        return json(r)
    }

    private fun transition(project: UUID, to: String, expect: Int) {
        mvc.perform(`as`(postJson("/api/v1/dem/projects/" + project + ":transition", "{\"to\":\"" + to + "\"}"), pm, "PM"))
            .andExpect(status().`is`(expect))
    }

    private fun toPermitPending(project: UUID) {
        transition(project, "PLANNING", 200)
        transition(project, "REVIEWING", 200)
        transition(project, "PERMIT_PENDING", 200)
    }

    // ------------------------------------------------------------------ 감리자 지정

    @Test
    @DisplayName(
        "TC-DEM-001 + hrq.credential.expired 구독: 만료 이벤트를 받은 자격만 가진 직원 → 422 DEM-422-002(CREDENTIAL_EXPIRED) · 저장 0, " +
            "현재 감리 중인 패키지는 공백 경고 + 일지 차단, 자격 없음 → NO_VALID_QUALIFICATION",
    )
    fun tcDem001_credentialExpiredBlocksAssignment() {
        val f = demProject()
        val f2 = demProject()
        val emp = engineer(false)
        val cred = credential(emp, "SAFETY_DIAG_CERT", today().plusDays(200))
        val a = assign(f.supervisionWp, emp, "CHIEF", today(), null, 201)
        assertThat(a.get("status").asText()).isEqualTo("ACTIVE")
        assertThat(a.at("/hrqCheckSnapshot/qualified").asBoolean()).isTrue()
        assertThat(events("dem.supervisor.assigned", f.supervisionWp)).isEqualTo(1)

        // HRQ 가 자격 만료를 발행(대역: HRQ 정본 레코드 hrq::api HrqEvents.CredentialExpired) → Relay → DEM 구독
        tx.executeWithoutResult { outbox.publish(HrqEvents.CredentialExpired(emp, cred, "SAFETY_DIAG_CERT", today())) }
        drain()
        assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM dem.hrq_credential_block WHERE credential_id = ?",
                Int::class.java, cred,
            ),
        ).isEqualTo(1)
        assertThat(
            jdbc.queryForObject(
                "SELECT supervisor_gap FROM dem.work_package WHERE id = ?", Boolean::class.java,
                f.supervisionWp,
            ),
        ).isTrue()
        assertThat(
            jdbc.queryForObject(
                "SELECT kind FROM dem.supervisor_alert WHERE work_package_id = ?", String::class.java,
                f.supervisionWp,
            ),
        ).isEqualTo("CREDENTIAL_EXPIRED")
        assertThat(events("dem.supervisor-gap.detected", f.supervisionWp)).isEqualTo(1)

        // HRQ 상태는 아직 VALID 지만(만료 스캔 전) 이벤트로 받은 만료 자격은 무효 → 새 지정 거부, 행 0
        mvc.perform(
            `as`(
                postJson(
                    "/api/v1/dem/work-packages/" + f2.supervisionWp + "/supervisors",
                    """{"employeeId":"%s","role":"CHIEF","validFrom":"%s"}""".format(emp, today()),
                ),
                pm, "PM",
            ),
        )
            .andExpect(status().`is`(422))
            .andExpect(jsonPath("$.code").value("DEM-422-002"))
            .andExpect(jsonPath("$.reason").value("DEM_SUPERVISOR_NOT_QUALIFIED"))
            .andExpect(jsonPath("$.reasons[0]").value("CREDENTIAL_EXPIRED"))
        assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM dem.supervisor_assignment WHERE work_package_id = ?",
                Int::class.java, f2.supervisionWp,
            ),
        ).isZero()
        // 공백 패키지의 일지 작성 차단(A8)
        mvc.perform(
            `as`(
                putJson(
                    "/api/v1/dem/daily-logs/" + f.supervisionWp + "/" + today(),
                    logBody(UUID.randomUUID(), "[]", false),
                ),
                emp, "ENG",
            ),
        )
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DEM-409-006"))
        // 같은 이벤트 재배달 → 멱등(경고 1건 유지)
        drain()
        assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM dem.supervisor_alert WHERE work_package_id = ?",
                Int::class.java, f.supervisionWp,
            ),
        ).isEqualTo(1)

        // 자격 갱신(새 자격) → 다시 지정 가능, 대체 책임감리자 지정은 공백 해소
        credential(emp, "ARCH_ENG", null)
        assign(f2.supervisionWp, emp, "CHIEF", today(), null, 201)
        val replacement = engineer(true)
        assign(f.supervisionWp, replacement, "CHIEF", today().plusDays(1), null, 409) // 기존 책임 기간과 겹침
        mvc.perform(
            `as`(
                postJson(
                    "/api/v1/dem/supervisors/" + a.get("id").asText() + ":release",
                    "{\"releasedOn\":\"" + today() + "\"}",
                ),
                pm, "PM",
            ),
        ).andExpect(status().isOk())
        assign(f.supervisionWp, replacement, "CHIEF", today().plusDays(1), null, 201)
        assertThat(
            jdbc.queryForObject(
                "SELECT supervisor_gap FROM dem.work_package WHERE id = ?", Boolean::class.java,
                f.supervisionWp,
            ),
        ).isFalse()

        // 자격이 아예 없는 직원
        val nobody = engineer(false)
        mvc.perform(
            `as`(
                postJson(
                    "/api/v1/dem/work-packages/" + f2.designWp + "/supervisors",
                    """{"employeeId":"%s","role":"ASSISTANT","validFrom":"%s"}""".format(nobody, today()),
                ),
                pm, "PM",
            ),
        )
            .andExpect(status().`is`(422)).andExpect(jsonPath("$.reasons[0]").value("NO_VALID_QUALIFICATION"))
    }

    @Test
    @DisplayName("TC-DEM-002 · 003: 동시 감리 한도(예시 3) 도달 감리자 추가 지정 → 422 DEM-422-003, 책임감리자 기간 중복 → 409 DEM-409-003")
    fun tcDem002_003_limitAndOverlap() {
        val emp = engineer(true)
        repeat(3) {
            assign(demProject().supervisionWp, emp, "CHIEF", today(), today().plusMonths(6), 201)
        }
        val fourth = demProject()
        mvc.perform(
            `as`(
                postJson(
                    "/api/v1/dem/work-packages/" + fourth.supervisionWp + "/supervisors",
                    """{"employeeId":"%s","role":"CHIEF","validFrom":"%s"}""".format(emp, today().plusDays(10)),
                ),
                pm, "PM",
            ),
        )
            .andExpect(status().`is`(422))
            .andExpect(jsonPath("$.code").value("DEM-422-003"))
            .andExpect(jsonPath("$.activeCount").value(3)).andExpect(jsonPath("$.limit").value(3))
        // 한도 기간이 끝난 뒤(6개월 후)는 허용, 보조감리자는 한도 대상 아님
        assign(fourth.supervisionWp, emp, "ASSISTANT", today(), null, 201)
        // TC-DEM-003: 같은 패키지 책임감리자 기간 중복
        val other = engineer(true)
        assign(fourth.supervisionWp, other, "CHIEF", today(), today().plusMonths(1), 201)
        val third = engineer(true) // 한도와 무관한 감리자로 기간 중복만 검증
        mvc.perform(
            `as`(
                postJson(
                    "/api/v1/dem/work-packages/" + fourth.supervisionWp + "/supervisors",
                    """{"employeeId":"%s","role":"CHIEF","validFrom":"%s"}""".format(third, today().plusDays(15)),
                ),
                pm, "PM",
            ),
        )
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DEM-409-003"))
            .andExpect(jsonPath("$.reason").value("DEM_CHIEF_PERIOD_OVERLAP"))
        assign(fourth.supervisionWp, emp, "CHIEF", today().plusMonths(7), null, 201)
    }

    @Test
    @DisplayName("hrq.employee.terminated 구독: 퇴사 확정 → 진행 중 지정 해제(valid_to = 퇴사일) · 공백 경고 · 이후 지정 422(EMPLOYEE_TERMINATED)")
    fun employeeTerminatedReleasesSupervisor() {
        val f = demProject()
        val emp = engineer(true)
        val aid = UUID.fromString(
            assign(f.supervisionWp, emp, "CHIEF", today().minusDays(5), null, 201)
                .get("id").asText(),
        )
        val resigned = today()
        mvc.perform(
            `as`(
                postJson(
                    "/api/v1/hrq/employees/" + emp + ":terminate",
                    "{\"resignedOn\":\"" + resigned + "\",\"source\":\"MANUAL\"}",
                ),
                admin, "ADMIN",
            ),
        ).andExpect(status().isOk())
        drain()
        assertThat(
            jdbc.queryForMap(
                "SELECT status, valid_to, release_reason FROM dem.supervisor_assignment WHERE id = ?",
                aid,
            ),
        ).containsEntry("status", "RELEASED").containsEntry("release_reason", "HRQ_TERMINATED")
            .containsEntry("valid_to", java.sql.Date.valueOf(resigned))
        assertThat(
            jdbc.queryForObject(
                "SELECT supervisor_gap FROM dem.work_package WHERE id = ?", Boolean::class.java,
                f.supervisionWp,
            ),
        ).isTrue()
        assertThat(events("dem.supervisor.released", f.supervisionWp)).isEqualTo(1)
        assertThat(lastEvent("dem.supervisor-gap.detected", f.supervisionWp).get("kind").asText())
            .isEqualTo("EMPLOYEE_TERMINATED")
        mvc.perform(
            `as`(
                postJson(
                    "/api/v1/dem/work-packages/" + demProject().supervisionWp + "/supervisors",
                    """{"employeeId":"%s","role":"CHIEF","validFrom":"%s"}""".format(emp, today().plusDays(1)),
                ),
                pm, "PM",
            ),
        )
            .andExpect(status().`is`(422)).andExpect(jsonPath("$.reasons[0]").value("EMPLOYEE_TERMINATED"))
        mvc.perform(`as`(get("/api/v1/dem/work-packages/" + f.supervisionWp + "/supervisors"), pm, "PM"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.alerts[0].kind").value("EMPLOYEE_TERMINATED"))
    }

    // ------------------------------------------------------------------ 감리일지 · 증거 사진

    /**
     * core 첨부 파이프라인(presign → PUT → :complete)으로 합성 사진 업로드 → {attachmentId, objectKey, sha256}.
     * 보안 검토 CORE-01(a): 체인 범위(chainScope)는 실제 업무 패키지 · 올리는 사람은 투입 인원 또는 그 패키지 활성 감리자.
     */
    private fun upload(eng: UUID, wp: UUID, i: Int): JsonNode {
        val photo = syntheticPhoto(i)
        val sha = HashChain.sha256(ByteArrayInputStream(photo))
        val p = json(
            mvc.perform(
                `as`(
                    postJson(
                        "/api/v1/core/attachments:presign",
                        """
                        {"fileName":"DEM_%04d.png","mimeType":"image/png","sizeBytes":%d,"sha256":"%s","capturedAt":"%s",
                         "ownerModule":"DEM","ownerType":"EvidencePhoto","ownerId":"%s","chainScope":"%s"}""".trimIndent()
                            .format(i, photo.size, sha, Instant.now(), UUID.randomUUID(), wp),
                    ),
                    eng, "ENG",
                )
                    .header("X-Client-Id", "field-app").header("Idempotency-Key", UUID.randomUUID().toString()),
            )
                .andExpect(status().isCreated()).andReturn(),
        )
        storage.put(Buckets.TEMP_UPLOAD, p.get("tempKey").asText(), ByteArrayInputStream(photo), "image/png")
        val stored = json(
            mvc.perform(
                `as`(
                    postJson(
                        "/api/v1/core/attachments/uploads/" + p.get("uploadId").asText() +
                            ":complete",
                        "{}",
                    ),
                    eng, "ENG",
                ).header("X-Client-Id", "field-app")
                    .header("Idempotency-Key", UUID.randomUUID().toString()),
            )
                .andExpect(status().isCreated()).andReturn(),
        )
        (stored as com.fasterxml.jackson.databind.node.ObjectNode).put("sha256", sha)
        return stored
    }

    private fun registerPhoto(eng: UUID, wp: UUID, att: JsonNode, expect: Int): UUID {
        val r = mvc.perform(
            `as`(
                postJson(
                    "/api/v1/dem/evidence/photos",
                    """
                        {"attachmentId":"%s","sha256":"%s","workPackageId":"%s","capturedAt":"%s","lat":37.539,"lng":127.214,
                         "deviceId":"SYN-TABLET-01"}""".trimIndent().format(
                        att.get("attachmentId").asText(), att.get("sha256").asText(),
                        wp, Instant.now(),
                    ),
                ),
                eng, "ENG",
            ).header("Idempotency-Key", UUID.randomUUID().toString()),
        )
            .andExpect(status().`is`(expect)).andReturn()
        return UUID.fromString(json(r).get("id").asText())
    }

    private fun logPut(wp: UUID, date: LocalDate, body: String, eng: UUID): MockHttpServletRequestBuilder {
        return `as`(putJson("/api/v1/dem/daily-logs/" + wp + "/" + date, body), eng, "ENG").header("X-Client-Id", "field-app")
    }

    @Test
    @DisplayName(
        "TC-DEM-004 · 오프라인 동기화 · 증거 사진: 사진 필수 항목 사진 없이 PASS → 422 DEM-422-004, 같은 clientOpId 재전송 → " +
            "같은 응답(Idempotent-Replayed, 재처리 0), FAIL → 시정지시(CRITICAL 작업중지), 미지정 ENG 403, If-Match 불일치 412, " +
            "사진 해시 위조 409 + 보안 감사, TC-DEM-009 원본 변조 → verify MISMATCH",
    )
    fun tcDem004_dailyLogOfflineSyncAndEvidence() {
        val f = demProject()
        val eng = engineer(true)
        assign(f.supervisionWp, eng, "CHIEF", today().minusDays(3), null, 201)
        join(f.projectId, eng) // DEM-02: 설계 패키지 등록 시도(409)도 범위 안에서 — 투입 인원

        // 사진 먼저 동기화(core 첨부 → DEM 증거 등록)
        val att1 = upload(eng, f.supervisionWp, 1)
        val att2 = upload(eng, f.supervisionWp, 2)
        val p1 = registerPhoto(eng, f.supervisionWp, att1, 201)
        val p2 = registerPhoto(eng, f.supervisionWp, att2, 201)
        assertThat(registerPhoto(eng, f.supervisionWp, att1, 200)).isEqualTo(p1) // 재등록 = 기존 id(멱등)
        // 보안 검토 2026-10-19: 다른 패키지로 같은 사진 등록 → 409(그 패키지 사진 정보 비노출),
        // 남이 올린 첨부 · DEM 외 모듈 첨부는 422
        mvc.perform(
            `as`(
                postJson(
                    "/api/v1/dem/evidence/photos",
                    """{"attachmentId":"%s","sha256":"%s","workPackageId":"%s"}""".format(
                        att1.get("attachmentId").asText(), att1.get("sha256").asText(), f.designWp,
                    ),
                ),
                eng, "ENG",
            ),
        )
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DEM-409-008"))
            .andExpect(jsonPath("$.id").doesNotExist())
        val attOther = upload(eng, f.supervisionWp, 7)
        mvc.perform(
            `as`(
                postJson(
                    "/api/v1/dem/evidence/photos",
                    """{"attachmentId":"%s","sha256":"%s","workPackageId":"%s"}""".format(
                        attOther.get("attachmentId").asText(), attOther.get("sha256").asText(), f.supervisionWp,
                    ),
                ),
                member(f.projectId), "ENG",
            ),
        )
            .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("DEM-422-001"))
        jdbc.update("UPDATE core.attachment SET owner_module = 'FLD' WHERE id = ?::uuid", attOther.get("attachmentId").asText())
        mvc.perform(
            `as`(
                postJson(
                    "/api/v1/dem/evidence/photos",
                    """{"attachmentId":"%s","sha256":"%s","workPackageId":"%s"}""".format(
                        attOther.get("attachmentId").asText(), attOther.get("sha256").asText(), f.supervisionWp,
                    ),
                ),
                eng, "ENG",
            ),
        )
            .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("DEM-422-001"))
        assertThat(events("dem.evidence-photo.registered", p1)).isEqualTo(1)
        // 보안 검토 CORE-01(a): 감리자도 투입 인원도 아닌 업무 패키지 체인으로는 첨부를 올릴 수 없고(422 CORE-422-013),
        // 감리 패키지 체인으로 올린 첨부를 다른 패키지 증거로 등록하면 422
        val foreign = syntheticPhoto(40)
        mvc.perform(
            `as`(
                postJson(
                    "/api/v1/core/attachments:presign",
                    """
                        {"fileName":"X.png","mimeType":"image/png","sizeBytes":%d,"sha256":"%s",
                         "ownerModule":"DEM","ownerType":"EvidencePhoto","ownerId":"%s","chainScope":"%s"}""".trimIndent()
                        .format(
                            foreign.size, HashChain.sha256(ByteArrayInputStream(foreign)), UUID.randomUUID(),
                            demProject().supervisionWp,
                        ),
                ),
                eng, "ENG",
            ),
        )
            .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("CORE-422-013"))
        val attMoved = upload(eng, f.supervisionWp, 41)
        mvc.perform(
            `as`(
                postJson(
                    "/api/v1/dem/evidence/photos",
                    """{"attachmentId":"%s","sha256":"%s","workPackageId":"%s"}""".format(
                        attMoved.get("attachmentId").asText(), attMoved.get("sha256").asText(), f.designWp,
                    ),
                ),
                eng, "ENG",
            ),
        )
            .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("DEM-422-001"))
        assertThat(lastEvent("dem.evidence-photo.registered", p1).get("sha256").asText())
            .isEqualTo(att1.get("sha256").asText())

        // 해시 위조(기기 해시 ≠ 서버 해시) → 409 + 보안 감사(롤백돼도 남음)
        val att3 = upload(eng, f.supervisionWp, 3)
        mvc.perform(
            `as`(
                postJson(
                    "/api/v1/dem/evidence/photos",
                    """{"attachmentId":"%s","sha256":"%s","workPackageId":"%s"}""".format(
                        att3.get("attachmentId").asText(), "f".repeat(64), f.supervisionWp,
                    ),
                ),
                eng, "ENG",
            ),
        )
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DEM-409-007"))
        assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM core.audit_log WHERE module = 'DEM' AND target_id = ?::uuid " +
                    "AND after_json::text LIKE '%EVIDENCE_HASH_MISMATCH%'",
                Int::class.java, att3.get("attachmentId").asText(),
            ),
        )
            .isEqualTo(1)

        val d = today()
        // TC-DEM-004: 사진 필수 항목(안전난간)을 사진 없이 PASS
        val noPhoto = "[{\"templateItemId\":\"%s\",\"result\":\"PASS\"},{\"templateItemId\":\"%s\",\"result\":\"PASS\"}]"
            .format(ITEM_GUARDRAIL, ITEM_SEQUENCE)
        mvc.perform(logPut(f.supervisionWp, d, logBody(UUID.randomUUID(), noPhoto, false), eng))
            .andExpect(status().`is`(422))
            .andExpect(jsonPath("$.code").value("DEM-422-004"))
            .andExpect(jsonPath("$.reason").value("DEM_PHOTO_REQUIRED"))
            .andExpect(jsonPath("$.invalidItems[0]").value(ITEM_GUARDRAIL))
        assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM dem.daily_log WHERE work_package_id = ?", Int::class.java,
                f.supervisionWp,
            ),
        ).isZero()

        // 정상: 사진 첨부 PASS + CRITICAL FAIL(잔재물 적재 높이)
        val checklist = """
                [{"templateItemId":"%s","result":"PASS","photoIds":["%s"]},
                 {"templateItemId":"%s","result":"FAIL","note":"합성: 잔재물 적재높이 1.8m(기준 1.0m 초과)","photoIds":["%s"]},
                 {"templateItemId":"%s","result":"PASS"}]""".trimIndent().format(ITEM_GUARDRAIL, p1, ITEM_DEBRIS, p2, ITEM_SEQUENCE)
        val op = UUID.randomUUID()
        val first = mvc.perform(logPut(f.supervisionWp, d, logBody(op, checklist, true), eng))
            .andExpect(status().isOk())
            .andExpect(header().string("ETag", "\"v0\""))
            .andExpect(jsonPath("$.status").value("SUBMITTED"))
            .andExpect(jsonPath("$.correctiveOrders.length()").value(1))
            .andExpect(jsonPath("$.correctiveOrders[0].severity").value("CRITICAL"))
            .andExpect(jsonPath("$.correctiveOrders[0].stopWorkRequested").value(true))
            .andExpect(jsonPath("$.replayed").value(false)).andReturn()
        val body = json(first)
        val logId = UUID.fromString(body.get("id").asText())
        assertThat(body.at("/correctiveOrders/0/orderNo").asText()).matches("CO-\\d{4}-\\d{4}")
        assertThat(events("dem.daily-log.submitted", logId)).isEqualTo(1)
        assertThat(lastEvent("dem.daily-log.submitted", logId).get("failCount").asInt()).isEqualTo(1)

        // 오프라인 재전송(같은 clientOpId) → 저장된 같은 응답, 시정지시 · 이벤트 · 버전 변화 0
        mvc.perform(logPut(f.supervisionWp, d, logBody(op, checklist, true), eng))
            .andExpect(status().isOk())
            .andExpect(header().string("Idempotent-Replayed", "true"))
            .andExpect(jsonPath("$.replayed").value(true))
            .andExpect(jsonPath("$.correctiveOrders[0].orderNo").value(body.at("/correctiveOrders/0/orderNo").asText()))
        assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM dem.corrective_order co JOIN dem.checklist_result cr " +
                    "ON cr.id = co.checklist_result_id WHERE cr.daily_log_id = ?",
                Int::class.java, logId,
            ),
        ).isEqualTo(1)
        assertThat(events("dem.daily-log.submitted", logId)).isEqualTo(1)
        assertThat(jdbc.queryForObject("SELECT version FROM dem.daily_log WHERE id = ?", Long::class.java, logId)).isZero()

        // 새 작업 + 낡은 If-Match → 412, 맞는 If-Match → 200 v1
        mvc.perform(logPut(f.supervisionWp, d, logBody(UUID.randomUUID(), checklist, true), eng).header("If-Match", "\"v7\""))
            .andExpect(status().`is`(412)).andExpect(jsonPath("$.code").value("CORE-412-001"))
        mvc.perform(logPut(f.supervisionWp, d, logBody(UUID.randomUUID(), checklist, true), eng).header("If-Match", "\"v0\""))
            .andExpect(status().isOk()).andExpect(header().string("ETag", "\"v1\""))
        // 지정되지 않은 기술자 → 403
        val stranger = engineer(true)
        mvc.perform(logPut(f.supervisionWp, d, logBody(UUID.randomUUID(), checklist, false), stranger))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("DEM-403-001"))
        mvc.perform(`as`(get("/api/v1/dem/daily-logs/" + logId), pm, "PM")).andExpect(status().isOk())
            .andExpect(jsonPath("$.checklist.length()").value(3))
            .andExpect(jsonPath("$.checklist[0].photoIds[0]").value(p1.toString()))
        // 보안 검토 2026-10-19: 일지 열람 범위 — 투입 안 된 PM · ENG 403, 지정 감리자(작성자) 200,
        // 다른 고객사 CUSTOMER 403, 발주 고객사 CUSTOMER 도 403(PTL-01: 포털 계정은 /api/v1/ptl 만 — 내부 DEM API 불가)
        mvc.perform(`as`(get("/api/v1/dem/daily-logs/" + logId), actor(), "PM"))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CORE-403-002"))
        mvc.perform(`as`(get("/api/v1/dem/daily-logs/" + logId), stranger, "ENG")).andExpect(status().isForbidden())
        mvc.perform(`as`(get("/api/v1/dem/daily-logs/" + logId), eng, "ENG")).andExpect(status().isOk())
        val owner = jdbc.queryForObject("SELECT client_id FROM core.project WHERE id = ?", UUID::class.java, f.projectId)!!
        mvc.perform(
            `as`(get("/api/v1/dem/daily-logs/" + logId), UUID.randomUUID(), "CUSTOMER")
                .header("X-Client-Org-Id", UUID.randomUUID().toString()),
        )
            .andExpect(status().isForbidden())
        mvc.perform(
            `as`(get("/api/v1/dem/daily-logs/" + logId), UUID.randomUUID(), "CUSTOMER")
                .header("X-Client-Org-Id", owner.toString()),
        )
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CORE-403-010"))

        // TC-DEM-009: 업로드 후 원본 1바이트 변조(로컬 WORM 모사를 우회) → verify MISMATCH
        mvc.perform(`as`(get("/api/v1/dem/evidence/photos/" + p2 + "/verify"), pm, "PM"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.result").value("MATCH"))
        val bucket = jdbc.queryForObject(
            "SELECT bucket FROM core.attachment WHERE id = ?::uuid", String::class.java,
            att2.get("attachmentId").asText(),
        )!!
        val original: Path = EVIDENCE_ROOT.resolve(bucket).resolve(att2.get("objectKey").asText())
        val bytes = Files.readAllBytes(original)
        bytes[bytes.size - 1] = (bytes[bytes.size - 1].toInt() xor 0x01).toByte()
        Files.write(original, bytes)
        mvc.perform(`as`(get("/api/v1/dem/evidence/photos/" + p2 + "/verify"), pm, "QA"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.result").value("MISMATCH"))
            .andExpect(jsonPath("$.includedInEvidencePackage").value(false))
        assertThat(jdbc.queryForObject("SELECT last_verify FROM dem.evidence_photo WHERE id = ?", String::class.java, p2))
            .isEqualTo("MISMATCH")
    }

    @Test
    @DisplayName("TC-DEM-005 · BR-DEM-006: 자정 경과 → 자동 잠금(정규화 해시), 잠금 후 동기화 → 202 Amendment 초안 · 원문 해시 불변, PM 정정은 append-only 유효 뷰")
    fun tcDem005_lockAndAmendment() {
        val f = demProject()
        val eng = engineer(true)
        assign(f.supervisionWp, eng, "CHIEF", today().minusDays(3), null, 201)
        val d = today()
        val checklist = "[{\"templateItemId\":\"%s\",\"result\":\"PASS\"}]".format(ITEM_SEQUENCE)
        val logId = UUID.fromString(
            json(
                mvc.perform(
                    logPut(
                        f.supervisionWp, d,
                        logBody(
                            UUID.randomUUID(), checklist,
                            true,
                        ),
                        eng,
                    ),
                ).andExpect(status().isOk()).andReturn(),
            ).get("id").asText(),
        )

        clock.advance(Duration.ofDays(1).plusHours(1)) // 다음 날 01:00 이후
        val lock = mvc.perform(`as`(postJson("/api/v1/dem/daily-logs:lock-due", "{}"), admin, "ADMIN"))
            .andExpect(status().isOk()).andReturn()
        assertThat(json(lock).get("locked").asInt()).isGreaterThanOrEqualTo(1)
        val locked = jdbc.queryForMap("SELECT status, content_sha256 FROM dem.daily_log WHERE id = ?", logId)
        assertThat(locked).containsEntry("status", "LOCKED")
        val sha = locked["content_sha256"] as String
        assertThat(sha).hasSize(64)
        assertThat(lastEvent("dem.daily-log.locked", logId).get("contentSha256").asText()).isEqualTo(sha)

        // 잠금 후 도착한 오프라인 동기화 → Amendment 초안(PENDING), 원문 · 해시 불변
        val late = UUID.randomUUID()
        val changed = logBody(late, checklist, true).replace("\"progressPct\":45", "\"progressPct\":60")
        mvc.perform(logPut(f.supervisionWp, d, changed, eng))
            .andExpect(status().isAccepted())
            .andExpect(jsonPath("$.amendmentPending").value(true))
            .andExpect(jsonPath("$.contentSha256").value(sha))
        mvc.perform(logPut(f.supervisionWp, d, changed, eng)) // 재전송도 같은 202
            .andExpect(status().isAccepted()).andExpect(header().string("Idempotent-Replayed", "true"))
        assertThat(jdbc.queryForMap("SELECT progress_pct, content_sha256 FROM dem.daily_log WHERE id = ?", logId))
            .containsEntry("progress_pct", 45).containsEntry("content_sha256", sha)
        assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM dem.log_amendment WHERE daily_log_id = ? AND status = 'PENDING'",
                Int::class.java, logId,
            ),
        ).isEqualTo(1)

        // PM 정정 → 원문 그대로, 유효 뷰에만 반영 · 정정 이력 노출
        mvc.perform(
            `as`(
                postJson(
                    "/api/v1/dem/daily-logs/" + logId + "/amendments",
                    "{\"fieldPath\":\"remarks\",\"newValue\":\"합성: 살수 3회로 정정\",\"reason\":\"현장 기록 대조 결과 정정\"}",
                ),
                pm, "PM",
            ),
        )
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.remarks").value("합성: 오후 강풍 예보로 살수 2회 추가"))
            .andExpect(jsonPath("$.effective.remarks").value("합성: 살수 3회로 정정"))
            .andExpect(jsonPath("$.amendments.length()").value(2))
        assertThat(jdbc.queryForObject("SELECT content_sha256 FROM dem.daily_log WHERE id = ?", String::class.java, logId))
            .isEqualTo(sha)
        // 잠금 일지 직접 수정 · 삭제는 DB 가 거부(TC-DEM-014 와 같은 트리거)
        org.assertj.core.api.Assertions.assertThatThrownBy {
            jdbc.update("UPDATE dem.daily_log SET remarks = 'x' WHERE id = ?", logId)
        }
            .hasMessageContaining("DEM_IMMUTABLE")
    }

    // ------------------------------------------------------------------ 도서 · Transmittal · 검토의견

    private fun fileAttachment(): UUID {
        val id = UUID.randomUUID()
        val n = SEQ.incrementAndGet()
        jdbc.update(
            "INSERT INTO core.attachment(id, bucket, object_key, file_name, mime_type, size_bytes, sha256, chain_hash, " +
                "owner_module, owner_type, owner_id, chain_scope, created_by) VALUES (?, 'drawings', ?, ?, 'application/pdf', " +
                "10, ?, ?, 'DEM', 'Revision', ?, ?, ?)",
            id, "dem/it-" + n + ".pdf", "it-" + n + ".pdf",
            "%064x".format(n), "%064x".format(n + 7), id, UUID.randomUUID(), id,
        )
        return id
    }

    private fun newApprovedRevision(project: UUID, doc: UUID, model: UUID?): UUID {
        val r = json(
            mvc.perform(
                `as`(
                    postJson(
                        "/api/v1/dem/documents/" + doc + "/revisions",
                        """{"fileAttachmentId":"%s","changeSummary":"합성 변경"%s}""".format(
                            fileAttachment(),
                            if (model == null) "" else ",\"modelVersionId\":\"" + model + "\"",
                        ),
                    ),
                    member(project), "ENG",
                ),
            )
                .andExpect(status().isCreated()).andReturn(),
        )
        val rev = UUID.fromString(r.get("id").asText())
        mvc.perform(`as`(postJson("/api/v1/dem/revisions/" + rev + ":request-review", "{}"), member(project), "ENG"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("INTERNAL_REVIEW"))
        mvc.perform(`as`(postJson("/api/v1/dem/revisions/" + rev + ":approve", "{}"), pm, "PM"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("APPROVED"))
        return rev
    }

    private fun issue(wp: UUID, purpose: String, rev: UUID): org.springframework.test.web.servlet.ResultActions {
        return mvc.perform(
            `as`(
                postJson(
                    "/api/v1/dem/transmittals",
                    """{"workPackageId":"%s","purpose":"%s","revisionIds":["%s"],"recipientName":"합성 발주처"}"""
                        .format(wp, purpose, rev),
                ),
                pm, "PM",
            ),
        )
    }

    private fun reply(comment: UUID, status: String, who: UUID, role: String) {
        mvc.perform(
            `as`(
                postJson(
                    "/api/v1/dem/comments/" + comment + "/replies",
                    "{\"body\":\"합성 회신 " + status + "\",\"resultingStatus\":\"" + status + "\"}",
                ),
                who, role,
            ),
        )
            .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value(status))
    }

    @Test
    @DisplayName(
        "TC-DEM-007 · 008 · BR-DEM-009: 미결 의견 OPEN · RESPONDED · REJECTED 각각 → FOR_CONSTRUCTION 409 DEM-409-002, FOR_REVIEW 는 허용, " +
            "의견 종결 후 최종 발행 · 이전 판 SUPERSEDED · 해석모델 동결, ISSUED 파일 교체 409 DEM-409-001",
    )
    fun tcDem007_transmittalAndComments() {
        val f = demProject()
        val wp = f.designWp
        val designer = member(f.projectId) // DEM-02: 설계 ENG 는 투입 인원
        val qa = actor() // 검토의견 작성자(QA, ALL 범위) — DEM-03(d) 수용 · 종결은 작성자만
        val doc = UUID.fromString(
            json(
                mvc.perform(
                    `as`(
                        postJson(
                            "/api/v1/dem/work-packages/" + wp + "/documents",
                            "{\"docNo\":\"S-201\",\"title\":\"합성 2F 골조 평면도\"}",
                        ),
                        designer, "ENG",
                    ),
                )
                    .andExpect(status().isCreated()).andReturn(),
            ).get("id").asText(),
        )
        val model = UUID.fromString(
            json(
                mvc.perform(
                    `as`(
                        postJson(
                            "/api/v1/dem/work-packages/" + wp + "/model-versions",
                            """
                        {"software":"MIDAS Gen (합성)","fileAttachmentId":"%s","designCode":"KDS 41","changeSummary":"최초 모델",
                         "loadCombinations":{"LC1":"1.2D+1.6L"}}""".trimIndent().format(fileAttachment()),
                        ),
                        designer, "ENG",
                    ),
                )
                    .andExpect(status().isCreated()).andReturn(),
            ).get("id").asText(),
        )

        // Rev.A → 승인 → FOR_REVIEW 발행(Rev.0)
        val revA = newApprovedRevision(f.projectId, doc, null)
        issue(wp, "FOR_REVIEW", revA).andExpect(status().isCreated())
            .andExpect(jsonPath("$.transmittalNo").value(org.hamcrest.Matchers.matchesPattern("TR-\\d{4}-\\d{4}")))
            .andExpect(jsonPath("$.revisions[0].issuedRev").value("0"))
        // TC-DEM-008: 발행본 파일 교체 → 409
        mvc.perform(
            `as`(
                postJson(
                    "/api/v1/dem/revisions/" + revA + ":replace-file",
                    "{\"fileAttachmentId\":\"" + fileAttachment() + "\"}",
                ),
                designer, "ENG",
            ),
        )
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DEM-409-001"))
            .andExpect(jsonPath("$.reason").value("DEM_IMMUTABLE"))

        // 발주처 지적 1건(OPEN)
        val comment = UUID.fromString(
            json(
                mvc.perform(
                    `as`(
                        postJson(
                            "/api/v1/dem/revisions/" + revA + "/comments",
                            "{\"source\":\"CLIENT\",\"severity\":\"MAJOR\",\"body\":\"합성: 보 B3 단면 검토 필요\"}",
                        ),
                        qa, "QA",
                    ),
                )
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.commentNo").value("C-001"))
                    .andReturn(),
            ).get("id").asText(),
        )
        val revB = newApprovedRevision(f.projectId, doc, model)
        // TC-DEM-007: OPEN · RESPONDED · REJECTED 각각 최종 발행 409
        issue(wp, "FOR_CONSTRUCTION", revB).andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("DEM-409-002")).andExpect(jsonPath("$.byStatus.OPEN").value(1))
        reply(comment, "RESPONDED", designer, "ENG")
        issue(wp, "FOR_CONSTRUCTION", revB).andExpect(status().isConflict())
            .andExpect(jsonPath("$.byStatus.RESPONDED").value(1))
        reply(comment, "REJECTED", qa, "QA")
        issue(wp, "FOR_CONSTRUCTION", revB).andExpect(status().isConflict())
            .andExpect(jsonPath("$.reason").value("DEM_OPEN_COMMENTS_EXIST"))
            .andExpect(jsonPath("$.byStatus.REJECTED").value(1))
        // 표에 없는 전이(REJECTED → CLOSED) 409
        mvc.perform(
            `as`(
                postJson(
                    "/api/v1/dem/comments/" + comment + "/replies",
                    "{\"body\":\"닫기\",\"resultingStatus\":\"CLOSED\"}",
                ),
                qa, "QA",
            ),
        )
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DEM-409-004"))
        // FOR_REVIEW 는 미결 의견이 있어도 발행 허용 → Rev.B = 1, Rev.A SUPERSEDED, 참조 모델 동결
        issue(wp, "FOR_REVIEW", revB).andExpect(status().isCreated()).andExpect(jsonPath("$.revisions[0].issuedRev").value("1"))
        assertThat(jdbc.queryForObject("SELECT status FROM dem.document_revision WHERE id = ?", String::class.java, revA))
            .isEqualTo("SUPERSEDED")
        assertThat(jdbc.queryForObject("SELECT frozen FROM dem.analysis_model_version WHERE id = ?", Boolean::class.java, model))
            .isTrue()

        // 재회신 → 수용 → 종결 → Rev.C 최종 발행(For Construction)
        reply(comment, "RESPONDED", designer, "ENG")
        reply(comment, "ACCEPTED", qa, "QA")
        reply(comment, "CLOSED", qa, "QA")
        assertThat(events("dem.comment.closed", comment)).isEqualTo(1)
        val revC = newApprovedRevision(f.projectId, doc, null)
        val tr = json(
            issue(wp, "FOR_CONSTRUCTION", revC).andExpect(status().isCreated())
                .andExpect(jsonPath("$.revisions[0].issuedRev").value("2")).andReturn(),
        )
        val trId = UUID.fromString(tr.get("id").asText())
        assertThat(lastEvent("dem.revision.issued", trId).get("purpose").asText()).isEqualTo("FOR_CONSTRUCTION")
        assertThat(
            jdbc.queryForList(
                "SELECT status FROM dem.document_revision WHERE document_id = ? ORDER BY rev_code",
                String::class.java, doc,
            ),
        ).containsExactly("SUPERSEDED", "SUPERSEDED", "ISSUED")
        mvc.perform(`as`(get("/api/v1/dem/documents/" + doc), pm, "PM")).andExpect(status().isOk())
            .andExpect(jsonPath("$.unresolvedComments").value(0))
            .andExpect(jsonPath("$.revisions.length()").value(3))
        // 승인 전(WIP) 리비전 발행 → 409
        val wip = UUID.fromString(
            json(
                mvc.perform(
                    `as`(
                        postJson(
                            "/api/v1/dem/documents/" + doc + "/revisions",
                            "{\"fileAttachmentId\":\"" + fileAttachment() + "\"}",
                        ),
                        designer, "ENG",
                    ),
                )
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.revCode").value("D")).andReturn(),
            ).get("id").asText(),
        )
        issue(wp, "FOR_REVIEW", wip).andExpect(status().isConflict())
            .andExpect(jsonPath("$.reason").value("DEM_REVISION_NOT_APPROVED"))
    }

    // ------------------------------------------------------------------ 해체 완료 → FAC · 종료

    @Test
    @DisplayName(
        "BR-DEM-001 · v0.3: 책임감리자 없이 착공 409 → 지정 후 착공 → 해체 완료 신고 → dem.demolition.completed(buildingId) → " +
            "FAC 시설물 DEMOLISHED · 점검 도래 CANCELLED(실제 Relay 흐름, 멱등) → 종료 dem.project.closed",
    )
    fun demolitionCompletedUpdatesFacility() {
        val f = demProject()
        toPermitPending(f.projectId)
        mvc.perform(`as`(postJson("/api/v1/dem/projects/" + f.projectId + ":transition", "{\"to\":\"IN_PROGRESS\"}"), pm, "PM"))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DEM-409-005"))
            .andExpect(jsonPath("$.workPackageIds[0]").value(f.supervisionWp.toString()))
        transition(f.projectId, "COMPLETING", 422) // 완료는 전용 명령만
        val chief = engineer(true)
        assign(f.supervisionWp, chief, "CHIEF", today(), null, 201)
        transition(f.projectId, "IN_PROGRESS", 200)

        val sub = json(
            mvc.perform(
                `as`(
                    postJson(
                        "/api/v1/dem/projects/" + f.projectId + "/submissions",
                        """{"authorityName":"합성시청 건축과","submissionType":"COMPLETION","receiptNo":"SYN-2026-0001"}""",
                    ),
                    pm, "PM",
                ),
            ).andExpect(status().isCreated()).andExpect(jsonPath("$.seq").value(1)).andReturn(),
        )
        mvc.perform(
            `as`(
                postJson(
                    "/api/v1/dem/projects/" + f.projectId + ":complete-demolition",
                    """{"completedOn":"%s","submissionId":"%s"}""".format(today(), sub.get("id").asText()),
                ),
                pm, "PM",
            ),
        )
            .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("COMPLETING"))
        val ev = lastEvent("dem.demolition.completed", f.projectId)
        assertThat(ev.get("buildingId").asText()).isEqualTo(f.buildingId.toString())
        assertThat(ev.get("workPackageId").asText()).isEqualTo(f.supervisionWp.toString())
        assertThat(ev.get("submissionId").asText()).isEqualTo(sub.get("id").asText())

        drain()
        assertThat(jdbc.queryForObject("SELECT status FROM fac.building WHERE id = ?", String::class.java, f.buildingId))
            .isEqualTo("DEMOLISHED")
        assertThat(
            jdbc.queryForList(
                "SELECT status FROM fac.inspection_due WHERE building_id = ?", String::class.java,
                f.buildingId,
            ),
        ).containsOnly("CANCELLED")
        assertThat(events("fac.building.demolished", f.buildingId)).isEqualTo(1)
        // 같은 이벤트 재배달(Relay 재시도 모사) → 멱등: 처리 1회
        val eventId = jdbc.queryForObject(
            "SELECT id FROM core.outbox_event WHERE event_type = 'dem.demolition.completed' " +
                "AND aggregate_id = ?",
            UUID::class.java, f.projectId,
        )
        jdbc.update("UPDATE core.outbox_event SET published_at = NULL, next_attempt_at = now() WHERE id = ?", eventId)
        drain()
        assertThat(events("fac.building.demolished", f.buildingId)).isEqualTo(1)
        assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM core.processed_event WHERE consumer = 'fac.demolition-recorder' " +
                    "AND event_id = ?",
                Int::class.java, eventId,
            ),
        ).isEqualTo(1)

        mvc.perform(`as`(postJson("/api/v1/dem/projects/" + f.projectId + ":close", "{}"), pm, "PM"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CLOSED"))
        assertThat(lastEvent("dem.project.closed", f.projectId).get("buildingId").asText())
            .isEqualTo(f.buildingId.toString())
        transition(f.projectId, "PLANNING", 409) // CLOSED 이후 전이 없음
    }

    @Test
    @DisplayName("FR-DEM-018: 인접건축물 사전/사후 조사 비교 저장(진전 · 신규 · 동일 · 보수/미확인, 결과 SHA-256 · 규칙 고정), 도면 버전 불일치 422")
    fun adjacentComparison() {
        val f = demProject()
        val surveyor = member(f.projectId) // DEM-02: 조사 ENG 는 투입 인원
        val pre = """
                {"adjacentName":"합성 인접 상가","phase":"PRE","surveyedOn":"%s","drawingVersion":"A-01","defects":[
                 {"defectNo":"P-1","floor":"1F","memberRef":"W1","defectType":"CRACK","x":1.0,"y":1.0,"crackWidthMm":0.20,"lengthMm":500},
                 {"defectNo":"P-2","floor":"1F","memberRef":"W1","defectType":"CRACK","x":3.0,"y":1.0,"crackWidthMm":0.30,"lengthMm":800},
                 {"defectNo":"P-3","floor":"2F","memberRef":"C1","defectType":"LEAK","x":2.0,"y":2.0}]}""".trimIndent()
            .format(today().minusDays(60))
        val post = """
                {"adjacentName":"합성 인접 상가","phase":"POST","surveyedOn":"%s","drawingVersion":"A-01","defects":[
                 {"defectNo":"Q-1","floor":"1F","memberRef":"W1","defectType":"CRACK","x":1.1,"y":1.0,"crackWidthMm":0.22,"lengthMm":510},
                 {"defectNo":"Q-2","floor":"1F","memberRef":"W1","defectType":"CRACK","x":3.0,"y":1.1,"crackWidthMm":0.45,"lengthMm":800},
                 {"defectNo":"Q-3","floor":"1F","memberRef":"W1","defectType":"CRACK","x":8.0,"y":1.0,"crackWidthMm":0.10,"lengthMm":100}]}""".trimIndent()
            .format(today())
        val preId = UUID.fromString(
            json(
                mvc.perform(
                    `as`(
                        postJson(
                            "/api/v1/dem/projects/" + f.projectId +
                                "/adjacent-surveys",
                            pre,
                        ),
                        surveyor, "ENG",
                    ),
                ).andExpect(status().isCreated()).andReturn(),
            ).get("id").asText(),
        )
        val postId = UUID.fromString(
            json(
                mvc.perform(
                    `as`(
                        postJson(
                            "/api/v1/dem/projects/" + f.projectId +
                                "/adjacent-surveys",
                            post,
                        ),
                        surveyor, "ENG",
                    ),
                ).andExpect(status().isCreated()).andReturn(),
            ).get("id").asText(),
        )
        mvc.perform(
            `as`(
                postJson(
                    "/api/v1/dem/projects/" + f.projectId + "/adjacent-comparisons",
                    "{\"preSurveyId\":\"%s\",\"postSurveyId\":\"%s\"}".format(preId, postId),
                ),
                surveyor, "ENG",
            ),
        )
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.summary.SAME").value(1))
            .andExpect(jsonPath("$.summary.PROGRESSED").value(1))
            .andExpect(jsonPath("$.summary.NEW").value(1))
            .andExpect(jsonPath("$.summary.REPAIRED_OR_UNCONFIRMED").value(1))
            .andExpect(jsonPath("$.thresholds.widthGrowthMm").value(0.1))
            .andExpect(jsonPath("$.resultSha256").value(org.hamcrest.Matchers.matchesPattern("[0-9a-f]{64}")))
        val otherDrawing = UUID.fromString(
            json(
                mvc.perform(
                    `as`(
                        postJson(
                            "/api/v1/dem/projects/" + f.projectId +
                                "/adjacent-surveys",
                            post.replace("A-01", "A-02"),
                        ),
                        surveyor, "ENG",
                    ),
                )
                    .andExpect(status().isCreated()).andReturn(),
            ).get("id").asText(),
        )
        mvc.perform(
            `as`(
                postJson(
                    "/api/v1/dem/projects/" + f.projectId + "/adjacent-comparisons",
                    "{\"preSurveyId\":\"%s\",\"postSurveyId\":\"%s\"}".format(preId, otherDrawing),
                ),
                surveyor, "ENG",
            ),
        )
            .andExpect(status().`is`(422)).andExpect(jsonPath("$.reason").value("DEM_DRAWING_VERSION_MISMATCH"))
    }

    // ------------------------------------------------------------------ 보안 검토 2026-10-19 정책 결정 DEM-02 · DEM-03

    private fun post(url: String, body: String, who: UUID, role: String, expect: Int): JsonNode? {
        val r = mvc.perform(`as`(postJson(url, body), who, role)).andExpect(status().`is`(expect)).andReturn()
        val b = r.response.contentAsByteArray
        return if (b.isEmpty()) null else objectMapper.readTree(b)
    }

    @Test
    @DisplayName(
        "DEM-02: PM · ENG 의 DEM 권한은 PROJECT 범위 — 투입 안 된 PM 의 전이 · 종료 · 감리자 지정 · 해제 · 일지 정정 · 리비전 승인 · " +
            "도서 작성 403 CORE-403-002, 목록에서 제외, EXEC · QA 는 ALL 유지",
    )
    fun dem02_projectScope() {
        val f = demProject()
        val outsider = actor() // 다른 프로젝트 PM(투입 아님)
        post("/api/v1/dem/projects/" + f.projectId + ":transition", "{\"to\":\"PLANNING\"}", outsider, "PM", 403)
        post("/api/v1/dem/projects/" + f.projectId + ":close", "{}", outsider, "PM", 403)
        val eng = engineer(true)
        val denied = post(
            "/api/v1/dem/work-packages/" + f.supervisionWp + "/supervisors",
            """{"employeeId":"%s","role":"CHIEF","validFrom":"%s"}""".format(eng, today()), outsider, "PM", 403,
        )
        assertThat(denied!!.get("code").asText()).isEqualTo("CORE-403-002")
        val aid = UUID.fromString(
            assign(f.supervisionWp, eng, "CHIEF", today().minusDays(2), null, 201)
                .get("id").asText(),
        )
        post("/api/v1/dem/supervisors/" + aid + ":release", "{\"releasedOn\":\"" + today() + "\"}", outsider, "PM", 403)
        mvc.perform(`as`(get("/api/v1/dem/work-packages/" + f.supervisionWp + "/supervisors"), outsider, "PM"))
            .andExpect(status().isForbidden())
        mvc.perform(`as`(get("/api/v1/dem/work-packages/" + f.supervisionWp + "/supervisors"), eng, "ENG"))
            .andExpect(status().isOk()) // 그 패키지 감리자는 투입 인원이 아니어도 조회
        mvc.perform(`as`(get("/api/v1/dem/projects/" + f.projectId), outsider, "PM")).andExpect(status().isForbidden())
        mvc.perform(`as`(get("/api/v1/dem/projects/" + f.projectId), UUID.randomUUID(), "EXEC")).andExpect(status().isOk())
        val list = json(mvc.perform(`as`(get("/api/v1/dem/projects"), outsider, "PM")).andExpect(status().isOk()).andReturn())
        list.forEach { pj -> assertThat(pj.get("projectId").asText()).isNotEqualTo(f.projectId.toString()) }
        val mine = json(mvc.perform(`as`(get("/api/v1/dem/projects"), pm, "PM")).andExpect(status().isOk()).andReturn())
        assertThat(mine.findValuesAsText("projectId")).contains(f.projectId.toString())

        // 감리일지 정정(잠금 일지)
        val checklist = "[{\"templateItemId\":\"%s\",\"result\":\"PASS\"}]".format(ITEM_SEQUENCE)
        val logId = UUID.fromString(
            json(
                mvc.perform(
                    logPut(
                        f.supervisionWp, today(),
                        logBody(
                            UUID.randomUUID(),
                            checklist, true,
                        ),
                        eng,
                    ),
                ).andExpect(status().isOk()).andReturn(),
            ).get("id").asText(),
        )
        clock.advance(Duration.ofDays(1).plusHours(1))
        post("/api/v1/dem/daily-logs:lock-due", "{}", admin, "ADMIN", 200)
        post(
            "/api/v1/dem/daily-logs/" + logId + "/amendments",
            "{\"fieldPath\":\"remarks\",\"newValue\":\"x\",\"reason\":\"범위 밖 정정\"}", outsider, "PM", 403,
        )

        // 도서 · 리비전 승인
        post(
            "/api/v1/dem/work-packages/" + f.designWp + "/documents", "{\"docNo\":\"S-901\",\"title\":\"합성\"}",
            outsider, "ENG", 403,
        )
        val designer = member(f.projectId)
        val doc = UUID.fromString(
            post(
                "/api/v1/dem/work-packages/" + f.designWp + "/documents",
                "{\"docNo\":\"S-901\",\"title\":\"합성\"}", designer, "ENG", 201,
            )!!.get("id").asText(),
        )
        val rev = UUID.fromString(
            post(
                "/api/v1/dem/documents/" + doc + "/revisions",
                "{\"fileAttachmentId\":\"" + fileAttachment() + "\"}", designer, "ENG", 201,
            )!!.get("id").asText(),
        )
        post("/api/v1/dem/revisions/" + rev + ":request-review", "{}", designer, "ENG", 200)
        post("/api/v1/dem/revisions/" + rev + ":approve", "{}", outsider, "PM", 403)
        mvc.perform(`as`(get("/api/v1/dem/documents/" + doc), outsider, "PM")).andExpect(status().isForbidden())
        mvc.perform(`as`(get("/api/v1/dem/documents/" + doc), UUID.randomUUID(), "QA")).andExpect(status().isOk())
        assertThat(post("/api/v1/dem/revisions/" + rev + ":approve", "{}", pm, "PM", 200)!!.get("status").asText())
            .isEqualTo("APPROVED")
    }

    @Test
    @DisplayName(
        "DEM-03: 직무 분리 — (a) PM 자기 감리자 지정 403 DEM-403-002, (b) 본인 일지 정정은 요청(PENDING) → 다른 사람 승인 후 유효 뷰 반영 · " +
            "본인 승인 403 DEM-403-003 · 감리자의 남 일지 정정 403 DEM-403-005, (c) 리비전 작성 · 검토 요청자 승인 403 DEM-403-003, " +
            "(d) 리비전 작성자 · 제3자의 의견 수용 · 종결 403 DEM-403-004, 의견 작성자 · 검토자는 가능",
    )
    fun dem03_segregationOfDuties() {
        val f = demProject()
        // (a) PM 이 자기 자신을 감리자로 지정
        val self = post(
            "/api/v1/dem/work-packages/" + f.supervisionWp + "/supervisors",
            """{"employeeId":"%s","role":"CHIEF","validFrom":"%s"}""".format(pm, today()), pm, "PM", 403,
        )
        assertThat(self!!.get("code").asText()).isEqualTo("DEM-403-002")
        assertThat(self.get("reason").asText()).isEqualTo("DEM_SELF_SUPERVISOR")

        // (b) 감리일지 정정 요청
        val eng = engineer(true)
        val pm2 = engineer(true) // 보조 감리자를 겸하는 두 번째 PM(투입 PART)
        join(f.projectId, pm2)
        assign(f.supervisionWp, eng, "CHIEF", today().minusDays(3), null, 201)
        assign(f.supervisionWp, pm2, "ASSISTANT", today().minusDays(3), null, 201)
        val checklist = "[{\"templateItemId\":\"%s\",\"result\":\"PASS\"}]".format(ITEM_SEQUENCE)
        val engLog = UUID.fromString(
            json(
                mvc.perform(
                    logPut(
                        f.supervisionWp, today(),
                        logBody(
                            UUID.randomUUID(),
                            checklist, true,
                        ),
                        eng,
                    ),
                ).andExpect(status().isOk()).andReturn(),
            ).get("id").asText(),
        )
        val pm2Log = UUID.fromString(
            json(
                mvc.perform(
                    `as`(
                        putJson(
                            "/api/v1/dem/daily-logs/" + f.supervisionWp + "/" +
                                today(),
                            logBody(UUID.randomUUID(), checklist, true),
                        ),
                        pm2, "PM",
                    ),
                ).andExpect(status().isOk())
                    .andReturn(),
            ).get("id").asText(),
        )
        clock.advance(Duration.ofDays(1).plusHours(1))
        post("/api/v1/dem/daily-logs:lock-due", "{}", admin, "ADMIN", 200)

        val req = post(
            "/api/v1/dem/daily-logs/" + engLog + "/amendments",
            "{\"fieldPath\":\"remarks\",\"newValue\":\"합성: 살수 3회로 정정\",\"reason\":\"본인 기록 정정\"}", eng, "ENG", 201,
        )
        assertThat(req!!.get("amendmentStatus").asText()).isEqualTo("PENDING")
        assertThat(req.at("/effective/remarks").asText()).isEqualTo("합성: 오후 강풍 예보로 살수 2회 추가") // 아직 미반영
        val amendmentId = UUID.fromString(req.get("amendmentId").asText())
        val summary = json(
            mvc.perform(
                `as`(
                    get("/api/v1/dem/work-packages/" + f.supervisionWp + "/daily-logs"),
                    pm, "PM",
                ),
            ).andExpect(status().isOk()).andReturn(),
        )
        for (l in summary) {
            if (l.get("id").asText() == engLog.toString()) {
                assertThat(l.get("pendingAmendments").asInt()).isEqualTo(1)
            }
        }
        // 감리자(ENG)는 남의 일지를 정정할 수 없다(투입 인원이어도 — 투입 밖이면 범위에서 먼저 403)
        post(
            "/api/v1/dem/daily-logs/" + pm2Log + "/amendments",
            "{\"fieldPath\":\"remarks\",\"newValue\":\"x\",\"reason\":\"남의 일지\"}", eng, "ENG", 403,
        )
        join(f.projectId, eng)
        val other = post(
            "/api/v1/dem/daily-logs/" + pm2Log + "/amendments",
            "{\"fieldPath\":\"remarks\",\"newValue\":\"x\",\"reason\":\"남의 일지\"}", eng, "ENG", 403,
        )
        assertThat(other!!.get("code").asText()).isEqualTo("DEM-403-005")
        // PM 본인 일지 정정도 요청 → 본인 승인 403
        val own = post(
            "/api/v1/dem/daily-logs/" + pm2Log + "/amendments",
            "{\"fieldPath\":\"workersCount\",\"newValue\":15,\"reason\":\"인원 오기\"}", pm2, "PM", 201,
        )
        assertThat(own!!.get("amendmentStatus").asText()).isEqualTo("PENDING")
        val selfApprove = post(
            "/api/v1/dem/daily-logs/" + pm2Log + "/amendments/" + own.get("amendmentId").asText() +
                ":approve",
            "{}", pm2, "PM", 403,
        )
        assertThat(selfApprove!!.get("code").asText()).isEqualTo("DEM-403-003")
        // 다른 사람(PM2)이 ENG 의 요청을 승인 → 유효 뷰 반영, 같은 요청 재결정 409, 반려는 사유 필수
        val approved = post(
            "/api/v1/dem/daily-logs/" + engLog + "/amendments/" + amendmentId + ":approve",
            "{\"note\":\"현장 사진 대조 확인\"}", pm2, "PM", 200,
        )
        assertThat(approved!!.at("/effective/remarks").asText()).isEqualTo("합성: 살수 3회로 정정")
        assertThat(approved.at("/amendments/0/status").asText()).isEqualTo("APPLIED")
        assertThat(approved.at("/amendments/0/decidedBy").asText()).isEqualTo(pm2.toString())
        assertThat(
            post("/api/v1/dem/daily-logs/" + engLog + "/amendments/" + amendmentId + ":approve", "{}", pm, "PM", 409)!!
                .get("code").asText(),
        ).isEqualTo("DEM-409-009")
        post(
            "/api/v1/dem/daily-logs/" + pm2Log + "/amendments/" + own.get("amendmentId").asText() + ":reject", "{}",
            pm, "PM", 422,
        )
        val rejected = post(
            "/api/v1/dem/daily-logs/" + pm2Log + "/amendments/" + own.get("amendmentId").asText() +
                ":reject",
            "{\"note\":\"근거 부족\"}", pm, "PM", 200,
        )
        assertThat(rejected!!.at("/amendments/0/status").asText()).isEqualTo("REJECTED")
        assertThat(rejected.at("/effective/workersCount").asInt()).isEqualTo(14)
        // 남(PM)이 하는 정정은 종전처럼 즉시 적용
        assertThat(
            post(
                "/api/v1/dem/daily-logs/" + engLog + "/amendments",
                "{\"fieldPath\":\"progressPct\",\"newValue\":50,\"reason\":\"PM 확인 정정\"}", pm, "PM", 201,
            )!!
                .get("amendmentStatus").asText(),
        ).isEqualTo("APPLIED")

        // (c) 리비전: 작성 · 검토 요청한 PM 은 승인 불가
        val authorPm = member(f.projectId)
        val doc = UUID.fromString(
            post(
                "/api/v1/dem/work-packages/" + f.designWp + "/documents",
                "{\"docNo\":\"S-902\",\"title\":\"합성\"}", authorPm, "PM", 201,
            )!!.get("id").asText(),
        )
        val rev = UUID.fromString(
            post(
                "/api/v1/dem/documents/" + doc + "/revisions",
                "{\"fileAttachmentId\":\"" + fileAttachment() + "\"}", authorPm, "PM", 201,
            )!!.get("id").asText(),
        )
        post("/api/v1/dem/revisions/" + rev + ":request-review", "{}", pm2, "PM", 200)
        assertThat(post("/api/v1/dem/revisions/" + rev + ":approve", "{}", authorPm, "PM", 403)!!.get("code").asText())
            .isEqualTo("DEM-403-003")
        assertThat(post("/api/v1/dem/revisions/" + rev + ":approve", "{}", pm2, "PM", 403)!!.get("reason").asText())
            .isEqualTo("DEM_SOD_VIOLATION") // 검토 요청자
        val ok = post("/api/v1/dem/revisions/" + rev + ":approve", "{}", pm, "PM", 200)
        assertThat(ok!!.get("approvedBy").asText()).isEqualTo(pm.toString())
        assertThat(ok.get("reviewRequestedBy").asText()).isEqualTo(pm2.toString())

        // (d) 의견: 리비전 작성자 · 제3자 ENG 는 수용 · 종결 불가, 의견 작성자(QA) · 검토자(PM) 는 가능
        val qa = actor()
        val c = UUID.fromString(
            post(
                "/api/v1/dem/revisions/" + rev + "/comments",
                "{\"severity\":\"MINOR\",\"body\":\"합성: 범례 오탈자\"}", qa, "QA", 201,
            )!!.get("id").asText(),
        )
        post(
            "/api/v1/dem/comments/" + c + "/replies", "{\"body\":\"수정 반영\",\"resultingStatus\":\"RESPONDED\"}",
            authorPm, "PM", 201,
        )
        assertThat(
            post(
                "/api/v1/dem/comments/" + c + "/replies", "{\"body\":\"자기 수용\",\"resultingStatus\":\"ACCEPTED\"}",
                authorPm, "PM", 403,
            )!!.get("code").asText(),
        ).isEqualTo("DEM-403-004")
        post(
            "/api/v1/dem/comments/" + c + "/replies", "{\"body\":\"제3자 수용\",\"resultingStatus\":\"ACCEPTED\"}",
            member(f.projectId), "ENG", 403,
        )
        post("/api/v1/dem/comments/" + c + "/replies", "{\"body\":\"확인\",\"resultingStatus\":\"ACCEPTED\"}", qa, "QA", 201)
        assertThat(
            post(
                "/api/v1/dem/comments/" + c + "/replies", "{\"body\":\"종결\",\"resultingStatus\":\"CLOSED\"}",
                pm, "PM", 201,
            )!!.get("status").asText(),
        ).isEqualTo("CLOSED")
    }

    companion object {
        private val SEQ = AtomicInteger((System.nanoTime() % 100_000).toInt())
        private val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")
        const val ITEM_GUARDRAIL = "0192d000-0000-7000-8000-000000001031" // 사진 필수 · HIGH
        const val ITEM_DEBRIS = "0192d000-0000-7000-8000-000000001033" // 사진 필수 · CRITICAL
        const val ITEM_SEQUENCE = "0192d000-0000-7000-8000-000000001035" // 사진 선택

        private fun syntheticPhoto(i: Int): ByteArray {
            val img = BufferedImage(160, 120, BufferedImage.TYPE_INT_RGB)
            val g: Graphics2D = img.createGraphics()
            g.color = Color((30 + i * 17) % 256, 90, 140)
            g.fillRect(0, 0, 160, 120)
            g.color = Color.DARK_GRAY
            g.drawLine(5 + i, 5, 150, 110 - i) // 합성 "잔재물"
            g.dispose()
            val out = ByteArrayOutputStream()
            ImageIO.write(img, "png", out)
            return out.toByteArray()
        }

        private fun logBody(clientOpId: UUID, checklist: String, submit: Boolean): String {
            return """
                {"clientOpId":"%s","phaseCode":"UPPER_DEMOLITION","progressPct":45,"workersCount":14,
                 "weather":{"sky":"CLEAR","tempC":18,"windMs":3.0,"source":"SYNTHETIC"},
                 "equipment":[{"code":"CRUSHER_30T","qty":1},{"code":"EXCAVATOR_06W","qty":2}],
                 "checklist":%s,"remarks":"합성: 오후 강풍 예보로 살수 2회 추가","deviceSignedAt":"2026-10-15T08:42:10Z",
                 "submit":%s}""".trimIndent().format(clientOpId, checklist, submit)
        }
    }
}
