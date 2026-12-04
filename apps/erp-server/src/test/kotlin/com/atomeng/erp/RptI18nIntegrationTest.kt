package com.atomeng.erp

import com.atomeng.common.events.OutboxRelay
import com.atomeng.erp.rpt.domain.hwpx.HwpxPackage
import com.atomeng.erp.rpt.domain.hwpx.HwpxValidator
import com.atomeng.erp.support.IntegrationTestBase
import com.atomeng.erp.support.RptFlow
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

/**
 * RPT 다국어 보고서 (Notion 설계 아이디어 H "해외 · 다국어 지원", 2026-12-03, V0066) — 용어집 · 리비전 언어 · 언어 템플릿 렌더 ·
 * 미리보기 · 발행본 언어 불변 · 정정본 언어 상속. 한국어 기본 흐름은 RptIntegrationTest 가 그대로 지킨다. 합성 데이터만.
 */
class RptI18nIntegrationTest : IntegrationTestBase() {

    @Autowired
    lateinit var relay: OutboxRelay

    lateinit var flow: RptFlow
    lateinit var pm: UUID
    lateinit var project: UUID

    @BeforeEach
    fun setUp() {
        clock.reset()
        flow = RptFlow(mvc, jdbc, objectMapper, relay)
        pm = flow.employee("RPT-I18N-PM")
        project = flow.project(pm)
    }

    private fun today(): LocalDate = LocalDate.now(clock.withZone(ZoneId.of("Asia/Seoul")))

    private fun frozen(): Array<UUID> {
        val building = flow.ownedBuilding(project)
        val r = flow.createReport(pm, project, building, "RT_PRC", today().minusDays(20))
        val reportId = UUID.fromString(r.get("id").asText())
        val rev = UUID.fromString(r.get("currentRevisionId").asText())
        flow.freeze(pm, reportId, RptFlow.snapshotBody(building, "C", null))
        return arrayOf(reportId, rev)
    }

    private fun setLanguage(rev: UUID, lang: String, expect: Int) =
        flow.call(put("/api/v1/rpt/revisions/$rev/language").header("If-Match", flow.etag(pm, rev)!!)
            .contentType(MediaType.APPLICATION_JSON).content("{\"language\":\"$lang\"}"), pm, "PM", expect)

    @Test
    @DisplayName("i18n: 용어집 4개(ko 기준 · en/vi 검수 필요 · ru 틀만) 조회, ru 빈 키는 en 으로 채운다")
    fun glossaries() {
        val list = flow.call(get("/api/v1/rpt/glossaries"), pm, "PM", 200)
        assertThat(list.map { it.get("language").asText() }).containsExactly("ko", "en", "vi", "ru")
        assertThat(list.map { it.get("reviewStatus").asText() }).containsExactly("SOURCE", "NEEDS_REVIEW", "NEEDS_REVIEW", "SKELETON")
        val ru = flow.call(get("/api/v1/rpt/glossaries/ru"), pm, "PM", 200)
        assertThat(ru.at("/sections/ch1.overview").asText()).isEqualTo("1. Overview")
        assertThat(ru.get("missingKeys").size()).isGreaterThan(40)
        flow.call(get("/api/v1/rpt/glossaries/fr"), pm, "PM", 422)
    }

    @Test
    @DisplayName("i18n: 한국어 리비전을 en 으로 미리보기(저장 안 함) — 영문 템플릿 · 용어, HWPX 유효, 저장된 본문은 그대로 한국어")
    fun previewOtherLanguage() {
        val (_, rev) = frozen()
        flow.compose(pm, rev)
        val before = flow.call(get("/api/v1/rpt/revisions/$rev/sections"), pm, "PM", 200)
        val p = flow.call(get("/api/v1/rpt/revisions/$rev/preview").param("language", "en"), pm, "PM", 200)
        assertThat(p.get("source").asText()).isEqualTo("PREVIEW_COMPOSE")
        assertThat(p.at("/hwpx/valid").asBoolean()).isTrue()
        assertThat(p.at("/template/packageRef").asText()).endsWith("2026.1.0-en")
        val lines = p.get("lines").map { it.asText() }
        assertThat(lines).contains("1. Overview", "4. Defect Quantity Table", "Applied criteria (rule table)")
        assertThat(lines.joinToString("\n")).contains("Column").contains("Crack").contains("Computed grade: C (Fair")
        assertThat(p.get("warnings").toString()).contains("NEEDS_REVIEW")
        // 저장 본문 변화 없음
        assertThat(flow.call(get("/api/v1/rpt/revisions/$rev/sections"), pm, "PM", 200)).isEqualTo(before)
        assertThat(before.get(0).get("title").asText()).isEqualTo("1. 개요")
        // 같은 언어 미리보기 = 저장 본문
        val ko = flow.call(get("/api/v1/rpt/revisions/$rev/preview"), pm, "PM", 200)
        assertThat(ko.get("source").asText()).isEqualTo("STORED")
        val koLines = ko.get("lines").map { it.asText() }
        assertThat(koLines).contains("1. 개요", "4. 결함물량표")
        assertThat(koLines.any { it.startsWith("시설물: ") }).isTrue()
    }

    @Test
    @DisplayName("i18n: COMPOSING 리비전을 vi 로 지정 → 다시 compose(제목 · 용어 vi) → 렌더 HWPX 는 vi 템플릿 · opf:language vi")
    fun setLanguageRecomposeAndRender() {
        val (_, rev) = frozen()
        flow.compose(pm, rev)
        val v = setLanguage(rev, "vi", 200)
        assertThat(v.get("language").asText()).isEqualTo("vi")
        assertThat(v.get("recomposed").asBoolean()).isTrue()
        assertThat(v.get("languageTemplateVersionId").asText()).isEqualTo("0192e000-0000-7000-8000-000000022026")
        val sections = flow.call(get("/api/v1/rpt/revisions/$rev/sections"), pm, "PM", 200)
        assertThat(sections.map { it.get("title").asText() }).containsExactly("1. Tổng quan", "4. Bảng khối lượng khuyết tật",
            "5. Sơ đồ khảo sát khuyết tật", "6. Đánh giá tình trạng và cấp an toàn", "7. Ý kiến tổng hợp")
        // 보이는 칸(columns · rows · text)은 vi 용어, 코드는 QAR 비교용 data.rowCodes 에만(묶음 W)
        val qblock = sections.get(1).get("blocks").get(0)
        assertThat(qblock.get("text").asText() + qblock.get("data").get("rows").toString()).contains("Cột").contains("Vết nứt")
            .doesNotContain("COLUMN")
        assertThat(qblock.get("data").get("rowCodes").map { it.toString() })
            .containsExactly("[\"B01\",\"1F\",\"COLUMN\",\"CRACK\"]", "[\"B01\",\"2F\",\"COLUMN\",\"CRACK\"]")
        flow.decide(pm, rev, "C", null, null, 200)
        val job = flow.render(pm, rev)
        assertThat(job.get("status").asText()).isEqualTo("DONE")
        val hwpx = mvc.perform(RptFlow.`as`(get("/api/v1/rpt/revisions/$rev/files/report.hwpx"), pm, "PM"))
            .andExpect(status().isOk()).andReturn().response.contentAsByteArray
        assertThat(HwpxValidator.validate(hwpx).errors).isEmpty()
        val pkg = HwpxPackage.read(hwpx)
        assertThat(pkg.text(HwpxPackage.SECTION0)).contains("Công trình: ").contains("Cấp tính toán: C (Trung bình")
            .contains("Bảng thuật ngữ vi 2026.1").doesNotContain("{{")
        assertThat(pkg.text(HwpxPackage.CONTENT_HPF)).contains("<opf:language>vi</opf:language>")
        // If-Match 불일치 412 · 지원 안 하는 언어 422(요청 검증)
        flow.call(put("/api/v1/rpt/revisions/$rev/language").header("If-Match", "\"v0\"")
            .contentType(MediaType.APPLICATION_JSON).content("{\"language\":\"en\"}"), pm, "PM", 412)
        flow.call(put("/api/v1/rpt/revisions/$rev/language").header("If-Match", flow.etag(pm, rev)!!)
            .contentType(MediaType.APPLICATION_JSON).content("{\"language\":\"fr\"}"), pm, "PM", 422)
    }

    @Test
    @DisplayName("i18n: 발행본은 언어를 바꿀 수 없다(API 409 · DB 트리거 RPT-409-010), 정정본은 이전 판 언어를 잇는다")
    fun publishedLanguageImmutableAndCorrectionInherits() {
        val (reportId, rev) = frozen()
        setLanguage(rev, "en", 200)
        flow.composeToPublish(pm, rev)
        setLanguage(rev, "ko", 409)
        assertThatThrownBy { jdbc.update("UPDATE rpt.report_revision SET language = 'ko' WHERE id = ?", rev) }
            .hasMessageContaining("RPT-409-010")
        val corr = flow.call(RptFlow.postJson("/api/v1/rpt/reports/$reportId/revisions",
            "{\"changeNote\":\"합성 정정 사유\",\"reuseSnapshot\":true}"), pm, "PM", 201)
        assertThat(corr.get("language").asText()).isEqualTo("en")
        assertThat(corr.get("languageTemplateVersionId").asText()).isEqualTo("0192e000-0000-7000-8000-000000012026")
        val corrVi = flow.call(RptFlow.postJson("/api/v1/rpt/reports/$reportId/revisions",
            "{\"changeNote\":\"합성 정정 사유 2\",\"reuseSnapshot\":true,\"language\":\"vi\"}"), pm, "PM", 409)
        assertThat(corrVi.get("code").asText()).isEqualTo("RPT-409-006")   // 현재 리비전(Rev.2)이 아직 발행 전
    }

    @Test
    @DisplayName("i18n: locale=en 으로 만든 보고서는 영문 템플릿을 고정하고 Rev.1 언어도 en")
    fun createWithLocale() {
        val building = flow.ownedBuilding(project)
        val r = flow.call(RptFlow.postJson("/api/v1/rpt/reports", """
            {"projectId":"$project","facilityId":"$building","reportType":"RT_PRC","title":"Synthetic overseas report",
             "inspectionDate":"${today().minusDays(10)}","locale":"en"}
            """.trimIndent()), pm, "PM", 201)
        assertThat(r.get("locale").asText()).isEqualTo("en")
        assertThat(r.at("/templateVersion/id").asText()).isEqualTo("0192e000-0000-7000-8000-000000012026")
        assertThat(r.at("/revisions/0/language").asText()).isEqualTo("en")
        val rev = UUID.fromString(r.get("currentRevisionId").asText())
        val v = flow.call(get("/api/v1/rpt/revisions/$rev"), pm, "PM", 200)
        assertThat(v.get("language").asText()).isEqualTo("en")
        assertThat(v.get("languageTemplateVersionId").isNull).isTrue()
    }
}
