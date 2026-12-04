package com.atomeng.erp.ptl.application

import com.atomeng.common.core.util.Hashing
import com.atomeng.erp.ptl.domain.WatermarkStamp
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.HexFormat
import org.apache.pdfbox.Loader
import org.apache.pdfbox.io.MemoryUsageSetting
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDMetadata
import org.apache.pdfbox.pdmodel.encryption.AccessPermission
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import org.apache.pdfbox.pdmodel.font.PDFont
import org.apache.pdfbox.pdmodel.font.PDType1Font
import org.apache.pdfbox.pdmodel.font.Standard14Fonts
import org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import org.apache.pdfbox.util.Matrix
import org.springframework.stereotype.Component

/**
 * 다운로드마다 고객별 동적 워터마크 (설계 09 B7.1 · BR-PTL-003 · TC-PTL-04), PDFBox 3.
 * 1. 모든 쪽: 대각선 반투명 문구(고객사 · 시각) + 하단 2줄(download-id · 고객사 · 시각)
 * 2. 문서 Info 사용자 키 `AtomCustomerId · AtomDownloadId · AtomDownloadedAt` + Keywords + XMP 패킷(atom: 네임스페이스)
 * 3. 권한: 인쇄 허용, 수정 · 내용 복사 금지(접근성 추출은 허용), AES-256 소유자 암호(다운로드마다 무작위 — 보관하지 않음)
 *
 * 결과 SHA-256 은 다운로드 감사(ptl.report_download.output_sha256)에 남겨 유출본을 역추적한다.
 * 원본에 전자서명(PAdES)이 있으면 워터마크가 서명을 깨므로 고객 다운로드본은 "열람용 사본"(09-IMPL Step 7 함정).
 *
 * 보안 검토 PTL-03: 문서 스트림 캐시는 임시 파일(MemoryUsageSetting.setupTempFileOnly)이고, 호출 빈도는
 * [PortalDownloadRateLimiter](고객사별 분당 한도)가 제한한다.
 */
@Component
class PdfWatermarker {

    @JvmRecord
    @Suppress("ArrayInDataClass")   // Java record 와 같이 배열은 참조 비교
    data class Result(val pdf: ByteArray, val sha256: String, val pageCount: Int)

    fun apply(source: ByteArray, stamp: WatermarkStamp): Result {
        // PTL-03: 스트림 캐시를 임시 파일로(MemoryUsageSetting temp-file) — 페이지 스트림 · 폰트 등 해제한 객체가 힙에 쌓이지 않게
        try {
            Loader.loadPDF(source, "", null, null, MemoryUsageSetting.setupTempFileOnly().streamCache).use { doc ->
                val font: PDFont = PDType1Font(Standard14Fonts.FontName.HELVETICA)
                for (page in doc.pages) {
                    stampPage(doc, page, font, stamp)
                }
                val info = doc.documentInformation
                info.setCustomMetadataValue("AtomCustomerId", stamp.customerId.toString())
                info.setCustomMetadataValue("AtomDownloadId", stamp.downloadId.toString())
                info.setCustomMetadataValue("AtomDownloadedAt", stamp.timestamp())
                info.keywords = stamp.summary()
                val xmp = PDMetadata(doc)
                xmp.importXMPMetadata(xmpPacket(stamp).toByteArray(StandardCharsets.UTF_8))
                doc.documentCatalog.metadata = xmp

                val perm = AccessPermission()
                perm.setCanPrint(true)
                perm.setCanModify(false)
                perm.setCanExtractContent(false)
                perm.setCanExtractForAccessibility(true)   // 스크린리더 접근성(NFR-PTL-07)
                val owner = ByteArray(24)
                RANDOM.nextBytes(owner)
                val policy = StandardProtectionPolicy(HexFormat.of().formatHex(owner), "", perm)
                policy.encryptionKeyLength = 256
                doc.protect(policy)

                val out = ByteArrayOutputStream(source.size + 4096)
                doc.save(out)
                val pdf = out.toByteArray()
                return Result(pdf, Hashing.sha256Hex(pdf), doc.numberOfPages)
            }
        } catch (e: IOException) {
            throw IllegalStateException("워터마크 적용 실패: " + e.message, e)
        }
    }

    private companion object {
        val RANDOM = SecureRandom()

        fun stampPage(doc: PDDocument, page: PDPage, font: PDFont, stamp: WatermarkStamp) {
            val box = page.mediaBox
            PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                val faint = PDExtendedGraphicsState()
                faint.nonStrokingAlphaConstant = 0.12f
                cs.setGraphicsStateParameters(faint)
                cs.beginText()
                cs.setFont(font, 14f)
                cs.setTextMatrix(Matrix.getRotateInstance(Math.toRadians(35.0), box.width * 0.12f, box.height * 0.25f))
                cs.showText(stamp.diagonal())
                cs.endText()

                val solid = PDExtendedGraphicsState()
                solid.nonStrokingAlphaConstant = 0.85f
                cs.setGraphicsStateParameters(solid)
                val lines = stamp.footerLines()
                var y = 18f
                for (line in lines) {
                    cs.beginText()
                    cs.setFont(font, 6f)
                    cs.newLineAtOffset(20f, y)
                    cs.showText(line)
                    cs.endText()
                    y -= 8f
                }
            }
        }

        fun xmpPacket(s: WatermarkStamp): String = """
            <?xpacket begin="﻿" id="W5M0MpCehiHzreSzNTczkc9d"?>
            <x:xmpmeta xmlns:x="adobe:ns:meta/">
             <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
              <rdf:Description rdf:about="" xmlns:atom="https://atom-eng.co.kr/ns/portal/1.0/">
               <atom:customerId>%s</atom:customerId>
               <atom:downloadId>%s</atom:downloadId>
               <atom:downloadedAt>%s</atom:downloadedAt>
              </rdf:Description>
             </rdf:RDF>
            </x:xmpmeta>
            <?xpacket end="w"?>
            """.trimIndent().format(s.customerId, s.downloadId, s.timestamp())
    }
}
