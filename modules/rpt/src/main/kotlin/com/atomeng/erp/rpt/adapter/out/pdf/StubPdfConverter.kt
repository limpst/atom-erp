package com.atomeng.erp.rpt.adapter.out.pdf

import com.atomeng.common.core.util.Hashing
import com.atomeng.erp.rpt.application.port.PdfConverterPort
import com.atomeng.erp.rpt.application.port.PdfConverterPort.Result
import com.atomeng.common.core.text.stripJava as jstrip
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

/**
 * 스텁 PDF 변환기 — Gotenberg 가 없는 개발 PC · 테스트용. HWPX 를 실제로 그리지 않고, 레이아웃 추정 쪽수만큼
 * 빈 A4 쪽에 "STUB" 표식과 HWPX 해시를 적은 **구조상 유효한 PDF 1.4**(xref 오프셋 정확)를 만든다.
 * 운영에서는 atom.rpt.pdf.gotenberg-url 을 설정해 [GotenbergPdfConverter] 를 쓴다.
 */
class StubPdfConverter : PdfConverterPort {

    override fun convert(fileName: String, hwpx: ByteArray, expectedPages: Int): Result {
        val pages = Math.max(1, expectedPages)
        val sha = Hashing.sha256Hex(hwpx)
        val out = ByteArrayOutputStream()
        val offsets = ArrayList<Int>()
        write(out, "%PDF-1.4\n%âãÏÓ\n")
        val fontObj = 3
        val firstPage = 4
        // 1 catalog
        offsets.add(out.size())
        write(out, "1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")
        // 2 pages
        val kids = StringBuilder()
        for (i in 0 until pages) {
            kids.append(firstPage + i * 2).append(" 0 R ")
        }
        offsets.add(out.size())
        write(out, "2 0 obj\n<< /Type /Pages /Kids [" + kids.toString().jstrip() + "] /Count " + pages + " >>\nendobj\n")
        // 3 font
        offsets.add(out.size())
        write(out, "$fontObj 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>\nendobj\n")
        for (i in 0 until pages) {
            val pageObj = firstPage + i * 2
            val contentObj = pageObj + 1
            offsets.add(out.size())
            write(out, "$pageObj 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 "
                + fontObj + " 0 R >> >> /Contents " + contentObj + " 0 R >>\nendobj\n")
            val text = "BT /F1 10 Tf 56 800 Td (ATOM-ERP RPT STUB PDF page " + (i + 1) + "/" + pages + ") Tj ET\n" +
                "BT /F1 7 Tf 56 786 Td (" + sanitize(fileName) + " sha256 " + sha + ") Tj ET\n"
            val stream = text.toByteArray(StandardCharsets.US_ASCII)
            offsets.add(out.size())
            write(out, "$contentObj 0 obj\n<< /Length " + stream.size + " >>\nstream\n")
            out.writeBytes(stream)
            write(out, "endstream\nendobj\n")
        }
        val xref = out.size()
        val count = offsets.size + 1
        val x = StringBuilder("xref\n0 $count\n0000000000 65535 f \n")
        for (off in offsets) {
            x.append(String.format("%010d 00000 n \n", off))
        }
        x.append("trailer\n<< /Size ").append(count).append(" /Root 1 0 R >>\nstartxref\n").append(xref)
            .append("\n%%EOF\n")
        write(out, x.toString())
        return Result(out.toByteArray(), "STUB", pages)
    }

    private companion object {
        val UNSAFE = Regex("[^A-Za-z0-9._-]")

        fun sanitize(s: String?): String = if (s == null) "" else UNSAFE.replace(s, "_")

        fun write(out: ByteArrayOutputStream, s: String) {
            out.writeBytes(s.toByteArray(StandardCharsets.ISO_8859_1))
        }
    }
}
