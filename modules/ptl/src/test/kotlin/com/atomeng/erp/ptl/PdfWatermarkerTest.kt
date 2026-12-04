package com.atomeng.erp.ptl

import com.atomeng.common.core.util.Hashing
import com.atomeng.erp.ptl.application.PdfWatermarker
import com.atomeng.erp.ptl.domain.WatermarkStamp
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.util.UUID
import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.font.PDType1Font
import org.apache.pdfbox.pdmodel.font.Standard14Fonts
import org.apache.pdfbox.text.PDFTextStripper
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/**
 * TC-PTL-04 (단위): 합성 스텁 PDF 3쪽에 워터마크 → 모든 쪽 보이는 문구에 download-id · 고객 id · 시각, Info · XMP 메타데이터,
 * 복사 금지 권한, 다운로드마다 다른 결과 해시. 실제 발행본 경로(rpt::api)는 apps PtlIntegrationTest.
 */
class PdfWatermarkerTest {

    @Test
    @DisplayName("TC-PTL-04: 모든 쪽 워터마크(download-id · customer · 시각) + Info/XMP 메타데이터 + 복사 금지 + 결과 해시")
    fun stampsEveryPageAndMetadata() {
        val src = stubPdf(3)
        val customer = UUID.randomUUID()
        val download = UUID.randomUUID()
        val stamp = WatermarkStamp(customer, download, Instant.parse("2026-10-19T01:02:03Z"))
        val r = PdfWatermarker().apply(src, stamp)

        assertThat(r.pageCount).isEqualTo(3)
        assertThat(r.sha256).isEqualTo(Hashing.sha256Hex(r.pdf)).isNotEqualTo(Hashing.sha256Hex(src))
        assertThat(stamp.timestamp()).isEqualTo("2026-10-19T10:02:03+09:00")
        Loader.loadPDF(r.pdf).use { doc ->
            assertThat(doc.isEncrypted).isTrue()
            assertThat(doc.currentAccessPermission.canExtractContent()).isFalse()
            assertThat(doc.currentAccessPermission.canModify()).isFalse()
            assertThat(doc.currentAccessPermission.canPrint()).isTrue()
            val stripper = PDFTextStripper()
            for (p in 1..3) {
                stripper.startPage = p
                stripper.endPage = p
                val text = stripper.getText(doc)
                assertThat(text).`as`("page %d", p).contains("download-id $download")
                    .contains("customer $customer").contains("2026-10-19T10:02:03+09:00")
                    .contains("Synthetic inspection report page $p")
            }
            val info = doc.documentInformation
            assertThat(info.getCustomMetadataValue("AtomCustomerId")).isEqualTo(customer.toString())
            assertThat(info.getCustomMetadataValue("AtomDownloadId")).isEqualTo(download.toString())
            assertThat(info.getCustomMetadataValue("AtomDownloadedAt")).isEqualTo("2026-10-19T10:02:03+09:00")
            val xmp = String(doc.documentCatalog.metadata.toByteArray(), StandardCharsets.UTF_8)
            assertThat(xmp).contains("<atom:downloadId>$download</atom:downloadId>")
                .contains("<atom:customerId>$customer</atom:customerId>")
        }
    }

    @Test
    @DisplayName("같은 원본 · 다른 다운로드 → 다른 download-id · 다른 결과 해시(유출본 역추적)")
    fun eachDownloadIsUnique() {
        val src = stubPdf(1)
        val customer = UUID.randomUUID()
        val at = Instant.parse("2026-10-19T00:00:00Z")
        val w = PdfWatermarker()
        val r1 = w.apply(src, WatermarkStamp(customer, UUID.randomUUID(), at))
        val r2 = w.apply(src, WatermarkStamp(customer, UUID.randomUUID(), at))
        assertThat(r1.sha256).isNotEqualTo(r2.sha256)
    }

    companion object {
        @JvmStatic
        fun stubPdf(pages: Int): ByteArray {
            PDDocument().use { doc ->
                ByteArrayOutputStream().use { out ->
                    for (i in 1..pages) {
                        val p = PDPage(PDRectangle.A4)
                        doc.addPage(p)
                        PDPageContentStream(doc, p).use { cs ->
                            cs.beginText()
                            cs.setFont(PDType1Font(Standard14Fonts.FontName.HELVETICA), 12f)
                            cs.newLineAtOffset(72f, 760f)
                            cs.showText("Synthetic inspection report page $i")
                            cs.endText()
                        }
                    }
                    doc.save(out)
                    return out.toByteArray()
                }
            }
        }
    }
}
