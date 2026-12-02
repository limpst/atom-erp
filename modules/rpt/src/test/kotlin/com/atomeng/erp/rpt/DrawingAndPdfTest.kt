package com.atomeng.erp.rpt

import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.rpt.adapter.out.pdf.GotenbergPdfConverter
import com.atomeng.erp.rpt.adapter.out.pdf.StubPdfConverter
import com.atomeng.erp.rpt.domain.ReportStatus
import com.atomeng.erp.rpt.domain.RptJson
import com.atomeng.erp.rpt.domain.drawing.DxfR12Writer
import com.atomeng.erp.rpt.domain.hwpx.RenderModel
import com.atomeng.erp.rpt.domain.layout.AnchorLayout
import com.atomeng.erp.rpt.domain.snapshot.SnapshotDocument
import com.github.tomakehurst.wiremock.WireMockServer
import com.github.tomakehurst.wiremock.client.WireMock
import com.github.tomakehurst.wiremock.client.WireMock.aMultipart
import com.github.tomakehurst.wiremock.client.WireMock.aResponse
import com.github.tomakehurst.wiremock.client.WireMock.equalTo
import com.github.tomakehurst.wiremock.client.WireMock.post
import com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor
import com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo
import com.github.tomakehurst.wiremock.core.WireMockConfiguration
import com.atomeng.common.core.text.stripJava as jstrip
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.time.Duration
import java.util.UUID
import java.util.regex.Pattern
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.assertj.core.api.Assertions.catchThrowable
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/** 망도 DXF(R12) · anchors 레이아웃 · PDF 변환 포트(스텁 · Gotenberg WireMock) · 상태 머신 단위 테스트 */
class DrawingAndPdfTest {

    @Test
    @DisplayName("FR-RPT-004: 외관조사망도 DXF R12 — 섹션 구조 · AC1009 · 레이어 표 · 균열 폴리라인 정점 수 · 엔티티 레이어 정의 · 지수 표기 없음")
    fun dxfR12Structure() {
        val doc = golden("GOLD-04")
        val floor = doc.defects.filter { d -> d.buildingCode == "B01" && d.floorCode == "1F" }
        assertThat(floor).isNotEmpty()
        val sheet = DxfR12Writer.write("B01", "1F", floor)
        val dxf = sheet.dxf
        val p = pairs(dxf)
        assertThat(dxf.split("\r\n").size % 2).isEqualTo(1)   // 쌍 단위 + 마지막 개행
        assertThat(p[p.size - 1]).containsExactly("0", "EOF")
        // 섹션 순서 · 짝
        val sections = ArrayList<String>()
        var open = 0
        for (i in p.indices) {
            if (p[i][0] == "0" && p[i][1] == "SECTION") {
                open++
                sections.add(p[i + 1][1])
            } else if (p[i][0] == "0" && p[i][1] == "ENDSEC") {
                open--
            }
            assertThat(open).isBetween(0, 1)
        }
        assertThat(sections).containsExactly("HEADER", "TABLES", "BLOCKS", "ENTITIES")
        assertThat(dxf).contains("\$ACADVER\r\n  1\r\nAC1009")
        // 레이어 표
        val layers = HashSet<String>()
        for (i in 0 until p.size - 1) {
            if (p[i][0] == "0" && p[i][1] == "LAYER") {
                layers.add(p[i + 1][1])
            }
        }
        assertThat(layers).containsExactlyInAnyOrderElementsOf(DxfR12Writer.LAYERS)
        // 엔티티: 레이어 정의 · 균열 정점 수
        val entStart = indexOf(p, "ENTITIES")
        val byLayer = HashMap<String, Int>()
        val crackVertices = ArrayList<Int>()
        var current: String? = null
        var vertices = 0
        for (i in entStart until p.size) {
            val x = p[i]
            if (x[0] == "0") {
                if ("POLYLINE" == current && x[1] == "SEQEND") {
                    crackVertices.add(vertices)
                }
                if (x[1] == "POLYLINE") {
                    vertices = 0
                }
                if (x[1] == "VERTEX") {
                    vertices++
                }
                if (x[1] != "VERTEX" && x[1] != "SEQEND") {
                    current = x[1]
                }
            }
            if (x[0] == "8") {
                assertThat(layers).`as`("엔티티 레이어 정의됨").contains(x[1])
                byLayer.merge(x[1], 1) { a, b -> a + b }
            }
            if (x[0] == "10" || x[0] == "20" || x[0] == "40") {
                assertThat(x[1]).matches("-?\\d+(\\.\\d+)?")
            }
        }
        val cracks = floor.stream().filter { d -> d.defectType == "CRACK" }.count()
        assertThat(count(p, "POLYLINE")).isGreaterThanOrEqualTo(cracks + 1)   // 외곽 + 균열 + 박리 · 철근노출
        assertThat(count(p, "TEXT")).isEqualTo(floor.size + 2L)             // 결함 라벨 + 범례 2줄
        assertThat(count(p, "SEQEND")).isEqualTo(count(p, "POLYLINE"))
        val expected = floor.filter { d -> d.defectType == "CRACK" }
            .sortedWith(compareBy { d: SnapshotDocument.Defect -> d.id!! })
            .map { d -> Math.max(2, d.polyline!!.size) }
        assertThat(crackVertices).containsSubsequence(expected)
        assertThat(sheet.defectCount).isEqualTo(floor.size)
        assertThat(DxfR12Writer.write("B01", "1F", floor).dxf).isEqualTo(dxf)   // 결정적
    }

    @Test
    @DisplayName("anchors 레이아웃: 블록마다 페이지 · rect(mm) · 텍스트 해시, 긴 표는 쪽마다 rect, 결정적")
    fun anchorLayout() {
        val rows = ArrayList<List<String>>()
        for (i in 0 until 60) {
            rows.add(java.util.List.of("B01", "1F", "COLUMN", "CRACK", i.toString()))
        }
        val t = UUID.randomUUID()
        val p = UUID.randomUUID()
        val model = RenderModel(java.util.Map.of(), java.util.Map.of(), java.util.List.of(
            RenderModel.Section("ch4.quantities", "4", java.util.List.of(
                RenderModel.Block(t, "TABLE", "표", java.util.List.of("a"), rows, null),
                RenderModel.Block(p, "PARAGRAPH", "가".repeat(100),
                    java.util.List.of(), java.util.List.of(), null)))), java.util.Map.of())
        val a = AnchorLayout.layout(UUID.randomUUID(), model)
        assertThat(a.anchors).hasSize(2)
        assertThat(a.anchors[0].page).isEqualTo(2)
        assertThat(a.anchors[0].rects).hasSizeGreaterThanOrEqualTo(2)   // 60행 → 쪽 넘김
        assertThat(a.anchors[1].textHash).isEqualTo(RptJson.textHash("가".repeat(100)))
        assertThat(a.anchors[1].rects[0].h).isEqualByComparingTo("24")   // ceil(100/40)=3줄 → 3×7+3
        assertThat(a.pageCount).isGreaterThanOrEqualTo(3)
        assertThat(AnchorLayout.layout(a.revisionId, model).sha256()).isEqualTo(a.sha256())
    }

    @Test
    @DisplayName("PDF 스텁: 추정 쪽수만큼 페이지 · xref 오프셋이 실제 객체 위치와 일치 · %%EOF")
    fun stubPdf() {
        val r = StubPdfConverter().convert("report.hwpx", "hwpx".toByteArray(StandardCharsets.UTF_8), 3)
        val pdf = String(r.pdf, StandardCharsets.ISO_8859_1)
        assertThat(pdf).startsWith("%PDF-1.4").endsWith("%%EOF\n").contains("/Count 3")
        assertThat(r.pageCount).isEqualTo(3)
        assertThat(r.converter).isEqualTo("STUB")
        val xref = pdf.substring(pdf.lastIndexOf("startxref") + 10, pdf.lastIndexOf("\n%%EOF")).jstrip().toInt()
        assertThat(pdf.substring(xref)).startsWith("xref")
        val m = Pattern.compile("(\\d{10}) 00000 n").matcher(pdf.substring(xref))
        var obj = 1
        while (m.find()) {
            val off = m.group(1).toInt()
            assertThat(pdf.substring(off)).startsWith("$obj 0 obj")
            obj++
        }
        assertThat(obj - 1).isEqualTo(3 + 3 * 2)   // catalog · pages · font + (page + content) × 3
    }

    @Test
    @DisplayName("B8 Gotenberg 어댑터(WireMock): multipart files=report.hwpx 로 /forms/libreoffice/convert 호출 · 쪽수 계산 · 5xx → RPT-503-001")
    fun gotenbergAdapter() {
        val pdf = StubPdfConverter().convert("x.hwpx", byteArrayOf(1, 2, 3), 2).pdf
        gotenberg.stubFor(post(urlEqualTo("/forms/libreoffice/convert"))
            .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/pdf").withBody(pdf)))
        val c = GotenbergPdfConverter(gotenberg.baseUrl(), Duration.ofSeconds(5))
        val r = c.convert("report.hwpx", "PK-synthetic".toByteArray(StandardCharsets.US_ASCII), 9)
        assertThat(r.converter).isEqualTo("GOTENBERG")
        assertThat(r.pageCount).isEqualTo(2)
        assertThat(r.pdf).isEqualTo(pdf)
        gotenberg.verify(postRequestedFor(urlEqualTo("/forms/libreoffice/convert"))
            .withRequestBodyPart(aMultipart().withName("files").withHeader("Content-Disposition",
                WireMock.containing("filename=\"report.hwpx\""))
                .withBody(equalTo("PK-synthetic")).build()))

        gotenberg.resetAll()
        gotenberg.stubFor(post(urlEqualTo("/forms/libreoffice/convert")).willReturn(aResponse().withStatus(503)))
        val unavailable = catchThrowable { c.convert("report.hwpx", byteArrayOf(1), 1) }
        assertThat(unavailable).isInstanceOf(DomainException::class.java)
        assertThat((unavailable as DomainException).code()).isEqualTo("RPT-503-001")
        gotenberg.resetAll()
        gotenberg.stubFor(post(urlEqualTo("/forms/libreoffice/convert")).willReturn(aResponse().withStatus(200)
            .withBody("<html>not pdf</html>")))
        assertThatThrownBy { c.convert("report.hwpx", byteArrayOf(1), 1) }.hasMessageContaining("PDF 가 아님")
    }

    @Test
    @DisplayName("A6 상태 머신: 허용 전이만 통과(81 조합), 발행 이후 동결")
    fun stateMachine() {
        var allowed = 0
        for (a in ReportStatus.entries) {
            for (b in ReportStatus.entries) {
                if (a.canMoveTo(b)) {
                    allowed++
                } else {
                    assertThatThrownBy { a.transitionTo(b) }.isInstanceOf(DomainException::class.java)
                        .hasMessageContaining("$a → $b")
                }
            }
        }
        assertThat(allowed).isEqualTo(13)
        assertThat(ReportStatus.PUBLISHED.isFrozen()).isTrue()
        assertThat(ReportStatus.APPROVED.isFrozen()).isFalse()
        assertThat(ReportStatus.SUPERSEDED.canMoveTo(ReportStatus.PUBLISHED)).isFalse()
    }

    companion object {
        lateinit var gotenberg: WireMockServer

        @BeforeAll
        @JvmStatic
        fun start() {
            gotenberg = WireMockServer(WireMockConfiguration.options().dynamicPort())
            gotenberg.start()
        }

        @AfterAll
        @JvmStatic
        fun stop() {
            gotenberg.stop()
        }

        @JvmStatic
        fun golden(id: String): SnapshotDocument {
            try {
                DrawingAndPdfTest::class.java.getResourceAsStream("/golden/cases/$id.json").use { input ->
                    return RptJson.MAPPER.treeToValue(RptJson.MAPPER.readTree(input).get("snapshot"),
                        SnapshotDocument::class.java)
                }
            } catch (e: IOException) {
                throw IllegalStateException(e)
            }
        }

        /** DXF 그룹코드/값 쌍 파서(테스트용 최소 리더) */
        @JvmStatic
        fun pairs(dxf: String): List<Array<String>> {
            val lines = dxf.split("\r\n")
            val out = ArrayList<Array<String>>()
            var i = 0
            while (i + 1 < lines.size) {
                out.add(arrayOf(lines[i].jstrip(), lines[i + 1]))
                i += 2
            }
            return out
        }

        private fun indexOf(p: List<Array<String>>, section: String): Int {
            for (i in 0 until p.size - 1) {
                if (p[i][1] == "SECTION" && p[i + 1][1] == section) {
                    return i
                }
            }
            throw AssertionError(section)
        }

        private fun count(p: List<Array<String>>, entity: String): Long =
            p.stream().filter { x -> x[0] == "0" && x[1] == entity }.count()
    }
}
