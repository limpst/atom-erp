package com.atomeng.erp

import com.atomeng.common.events.OutboxRelay
import com.atomeng.erp.support.IntegrationTestBase
import com.atomeng.erp.support.RptFlow
import com.fasterxml.jackson.databind.JsonNode
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.ContentDisposition
import org.springframework.http.HttpHeaders
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get

/** 보안 검토 2026-10-19 회귀 시험 — RPT (SEC-RPT-02 · 03 · 04, 정책 결정 RPT-02b · RPT-07). 모든 데이터는 합성값. */
class RptSecurityRegressionTest : IntegrationTestBase() {

    @Autowired
    lateinit var relay: OutboxRelay

    lateinit var flow: RptFlow

    @BeforeEach
    fun setUp() {
        clock.reset()
        flow = RptFlow(mvc, jdbc, objectMapper, relay)
    }

    private fun today(): LocalDate {
        return LocalDate.now(clock.withZone(SEOUL))
    }

    private fun clientOf(project: UUID): UUID {
        return jdbc.queryForObject("SELECT client_id FROM core.project WHERE id = ?", UUID::class.java, project)!!
    }

    private fun ownedBuilding(clientId: UUID?): UUID {
        val site = UUID.randomUUID()
        val b = UUID.randomUUID()
        val by = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO fac.site(id, name, owner_client_id, created_by, updated_by) VALUES (?, ?, ?, ?, ?)",
            site, "합성 단지 SEC", clientId, by, by,
        )
        jdbc.update(
            "INSERT INTO fac.building(id, site_id, name, road_address, structure_nm, status, data_source, " +
                "created_by, updated_by) VALUES (?, ?, '합성 타사 건물', '서울 합성구 보안로 1', '철근콘크리트구조', 'ACTIVE', " +
                "'MANUAL', ?, ?)",
            b, site, by, by,
        )
        return b
    }

    @Test
    @DisplayName(
        "SEC-RPT-02 · PTL-01: CUSTOMER 는 내부 RPT API 를 전혀 쓸 수 없다 — 미발행 리비전 · 초안 · 섹션 · 등급 · 원본 PDF, " +
            "발행본까지 403 CORE-403-010(발행본은 포털 /api/v1/ptl 의 워터마크 다운로드로만)",
    )
    fun customerSeesOnlyPublished() {
        val pm = flow.employee("SEC-PM")
        val project = flow.project(pm)
        val building = flow.ownedBuilding(project) // RPT-02b: 발주처 소유 FAC 시설물
        val report = flow.createReport(pm, project, building, "RT_PRC", today().minusDays(10))
        val reportId = UUID.fromString(report.get("id").asText())
        val rev = UUID.fromString(report.get("currentRevisionId").asText())
        flow.freeze(pm, reportId, RptFlow.snapshotBody(building, "C", null))
        val org = clientOf(project)
        val cust = UUID.randomUUID()

        for (url in java.util.List.of(
            "/api/v1/rpt/reports?projectId=$project", "/api/v1/rpt/reports/$reportId",
            "/api/v1/rpt/revisions/$rev", "/api/v1/rpt/revisions/$rev/sections",
            "/api/v1/rpt/revisions/$rev/grade", "/api/v1/rpt/revisions/$rev/files/report.pdf",
            "/api/v1/rpt/revisions/$rev/section-editors",
        )) {
            assertThat(flow.call(customer(get(url), org), cust, "CUSTOMER", 403).get("code").asText()).`as`(url)
                .isEqualTo("CORE-403-010")
        }
        // 내부 PM 은 그대로 조회
        flow.call(get("/api/v1/rpt/revisions/$rev"), pm, "PM", 200)

        // 발행본도 내부 API 로는 받을 수 없다(워터마크 · 다운로드 감사 없는 원본 경로 차단, PTL-01)
        val pub: RptFlow.Published = flow.publishGrade(UUID.randomUUID(), "B", "REGULAR", today().minusDays(5))
        val org2 = clientOf(pub.projectId)
        flow.call(customer(get("/api/v1/rpt/revisions/" + pub.revisionId), org2), cust, "CUSTOMER", 403)
        flow.call(
            customer(get("/api/v1/rpt/revisions/" + pub.revisionId + "/files/report.pdf"), org2), cust,
            "CUSTOMER", 403,
        )
        flow.call(customer(get("/api/v1/rpt/reports?projectId=" + pub.projectId), org2), cust, "CUSTOMER", 403)

        // SEC-RPT-03: DXF Content-Disposition 은 RFC 6266 형식(ContentDisposition 으로 파싱 가능)
        val res = mvc.perform(
            RptFlow.`as`(
                get("/api/v1/rpt/revisions/" + pub.revisionId + "/drawings/B01/1F.dxf"),
                pub.pm, "PM",
            ),
        ).andReturn().response
        assertThat(res.status).isEqualTo(200)
        val cd = ContentDisposition.parse(res.getHeader(HttpHeaders.CONTENT_DISPOSITION)!!)
        assertThat(cd.isAttachment).isTrue()
        assertThat(cd.filename).isEqualTo("B01-1F.dxf")
    }

    @Test
    @DisplayName("SEC-RPT-04: 다른 고객사 소유 시설물로 보고서 생성 · 스냅샷 동결 → 422 (발행 시 타사 건물 등급 기록 차단)")
    fun foreignBuildingRejected() {
        val pm = flow.employee("SEC-PM")
        val project = flow.project(pm)
        val otherClient = UUID.fromString(
            flow.call(
                RptFlow.postJson(
                    "/api/v1/core/clients",
                    "{\"name\":\"합성타사-" + UUID.randomUUID() + "\",\"clientType\":\"PRIVATE\"}",
                ),
                UUID.randomUUID(), "SALES", 201,
            )
                .get("id").asText(),
        )
        val foreign = ownedBuilding(otherClient)
        val own = ownedBuilding(clientOf(project))

        val denied = flow.call(
            RptFlow.postJson(
                "/api/v1/rpt/reports",
                """
                {"projectId":"%s","facilityId":"%s","reportType":"RT_PRC","title":"합성","inspectionDate":"%s"}""".trimIndent()
                    .format(project, foreign, today().minusDays(3)),
            ),
            pm, "PM", 422,
        )
        assertThat(denied.get("code").asText()).isEqualTo("RPT-422-001")

        val report = flow.createReport(pm, project, own, "RT_PRC", today().minusDays(3))
        val reportId = UUID.fromString(report.get("id").asText())
        flow.call(
            RptFlow.postJson(
                "/api/v1/rpt/reports/$reportId/snapshots",
                RptFlow.snapshotBody(foreign, "C", null),
            ),
            pm, "PM", 422,
        )
        // 자기 발주처 시설물은 정상
        assertThat(flow.freeze(pm, reportId, RptFlow.snapshotBody(own, "C", null)).get("snapshotVer").asInt()).isEqualTo(1)
    }

    @Test
    @DisplayName(
        "RPT-02b: 스냅샷 동은 프로젝트에 연결된(발주처 소유) FAC 시설물만 — FAC 에 없는 건물 · 소유 고객사 없는 건물 422 RPT-422-001, " +
            "FAC 동 없는 스냅샷 발행은 연결 안 된 보고서 시설물에 등급을 남기지 않음",
    )
    fun rpt02b_snapshotBuildingMustBeLinked() {
        val pm = flow.employee("SEC-PM")
        val project = flow.project(pm)
        val own = ownedBuilding(clientOf(project))
        val report = flow.createReport(pm, project, own, "RT_PRC", today().minusDays(3))
        val reportId = UUID.fromString(report.get("id").asText())
        val url = "/api/v1/rpt/reports/$reportId/snapshots"
        val notInFac = flow.call(RptFlow.postJson(url, RptFlow.snapshotBody(UUID.randomUUID(), "C", null)), pm, "PM", 422)
        assertThat(notInFac.get("code").asText()).isEqualTo("RPT-422-001")
        assertThat(notInFac.get("reason").asText()).isEqualTo("FACILITY_NOT_IN_FAC")
        val noOwner = flow.call(RptFlow.postJson(url, RptFlow.snapshotBody(ownedBuilding(null), "C", null)), pm, "PM", 422)
        assertThat(noOwner.get("reason").asText()).isEqualTo("FACILITY_OWNER_UNKNOWN")
        assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM rpt.snapshot s JOIN rpt.report_revision r ON r.id = s.revision_id " +
                    "WHERE r.report_id = ?",
                Int::class.java, reportId,
            ),
        ).isZero()
        assertThat(flow.freeze(pm, reportId, RptFlow.snapshotBody(own, "C", null)).get("snapshotVer").asInt()).isEqualTo(1)

        // FAC 동 없는 스냅샷 + FAC 미등록 보고서 시설물 → 발행은 되지만 등급 이력 대상(buildingIds)에 넣지 않는다
        val unknownFacility = UUID.randomUUID()
        val r2 = flow.createReport(pm, project, unknownFacility, "RT_PRC", today().minusDays(3))
        val rev2 = UUID.fromString(r2.get("currentRevisionId").asText())
        flow.freeze(
            pm, UUID.fromString(r2.get("id").asText()),
            RptFlow.snapshotBody(unknownFacility, "C", null).replace("\"buildingId\":\"$unknownFacility\",", ""),
        )
        flow.composeToPublish(pm, rev2)
        val published: JsonNode = objectMapper.readTree(
            jdbc.queryForObject(
                "SELECT payload::text FROM core.outbox_event " +
                    "WHERE event_type = 'rpt.report.published' AND aggregate_id = ?::uuid",
                String::class.java, r2.get("id").asText(),
            ),
        )
        assertThat(published.get("buildingIds")).isEmpty()
    }

    @Test
    @DisplayName(
        "RPT-07: 등급 결정 · 변경은 프로젝트 지정 책임기술자(RESP)만 — 참여(PART) PM 403 RPT-403-001, " +
            "자격(HRQ) 무효 RESP 403 RPT-403-002, 유효 자격 RESP 200",
    )
    fun rpt07_gradeDecisionByResponsibleEngineer() {
        val pm = flow.employee("SEC-PM")
        val project = flow.project(pm)
        val part = flow.employee("SEC-PART")
        flow.member(project, part, "PART")
        flow.qualify(part) // 자격이 있어도 RESP 가 아니면 불가
        val building = flow.ownedBuilding(project)
        val report = flow.createReport(pm, project, building, "RT_PRC", today().minusDays(3))
        val reportId = UUID.fromString(report.get("id").asText())
        val rev = UUID.fromString(report.get("currentRevisionId").asText())
        flow.freeze(pm, reportId, RptFlow.snapshotBody(building, "C", null))
        val computed = flow.compose(pm, rev).get("computedGrade").asText()

        val notResp = flow.decide(part, rev, computed, null, null, 403)
        assertThat(notResp.get("code").asText()).isEqualTo("RPT-403-001")
        assertThat(notResp.get("reason").asText()).isEqualTo("NOT_RESPONSIBLE_ENGINEER")
        jdbc.update("UPDATE hrq.credential SET status = 'EXPIRED' WHERE employee_id = ?", pm)
        try {
            val unqualified = flow.decide(pm, rev, computed, null, null, 403)
            assertThat(unqualified.get("code").asText()).isEqualTo("RPT-403-002")
            assertThat(unqualified.get("basis").asText()).isEqualTo("NO_VALID_QUALIFICATION")
        } finally {
            jdbc.update("UPDATE hrq.credential SET status = 'VALID' WHERE employee_id = ?", pm)
        }
        assertThat(jdbc.queryForObject("SELECT final_grade FROM rpt.grade_result WHERE revision_id = ?", String::class.java, rev))
            .isNull()
        val ok = flow.decide(pm, rev, computed, null, null, 200)
        assertThat(ok.get("finalGrade").asText()).isEqualTo(computed)
        assertThat(ok.get("decidedBy").asText()).isEqualTo(pm.toString())
    }

    companion object {
        private val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")

        private fun customer(b: MockHttpServletRequestBuilder, org: UUID): MockHttpServletRequestBuilder {
            return b.header("X-Client-Org-Id", org.toString())
        }
    }
}
