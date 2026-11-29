package com.atomeng.erp.rpt.adapter.out.pdf

import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.rpt.application.port.PdfConverterPort
import com.atomeng.erp.rpt.application.port.PdfConverterPort.Result
import com.atomeng.erp.rpt.domain.RptCodes
import java.nio.charset.StandardCharsets
import java.time.Duration
import java.util.regex.Pattern
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.core.io.ByteArrayResource
import org.springframework.http.MediaType
import org.springframework.http.client.SimpleClientHttpRequestFactory
import org.springframework.util.LinkedMultiValueMap
import org.springframework.util.MultiValueMap
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException

/**
 * Gotenberg 어댑터 (설계 06 B8: HTTP multipart `POST /forms/libreoffice/convert`, 06-IMPL Step 9).
 * Gotenberg 커스텀 이미지(LibreOffice + H2Orestart HWPX import + 한글 폰트)를 전제로 한다.
 * PDF/A-2b(`pdfa`) · 섹션 병렬 변환 · 품질 검사(폰트 임베딩)는 렌더 워커 단계에서 추가한다.
 */
class GotenbergPdfConverter(baseUrl: String, timeout: Duration) : PdfConverterPort {

    private val client: RestClient

    init {
        val f = SimpleClientHttpRequestFactory()
        f.setConnectTimeout(Math.min(Int.MAX_VALUE.toLong(), Duration.ofSeconds(10).toMillis()).toInt())
        f.setReadTimeout(Math.min(Int.MAX_VALUE.toLong(), timeout.toMillis()).toInt())
        this.client = RestClient.builder().baseUrl(baseUrl).requestFactory(f).build()
    }

    override fun convert(fileName: String, hwpx: ByteArray, expectedPages: Int): Result {
        val form: MultiValueMap<String, Any> = LinkedMultiValueMap()
        form.add("files", object : ByteArrayResource(hwpx) {
            override fun getFilename(): String = fileName
        })
        val pdf: ByteArray?
        try {
            pdf = client.post().uri("/forms/libreoffice/convert")
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(form)
                .retrieve()
                .body(ByteArray::class.java)
        } catch (e: RestClientException) {
            log.warn("Gotenberg 변환 실패: {}", e.message)
            throw DomainException(RptCodes.PDF_UNAVAILABLE, "PDF 변환기(Gotenberg) 오류: " + e.message)
        }
        if (pdf == null || pdf.size < 5 || String(pdf, 0, 5, StandardCharsets.US_ASCII) != "%PDF-") {
            throw DomainException(RptCodes.PDF_UNAVAILABLE, "PDF 변환 결과가 PDF 가 아님")
        }
        val m = PAGE.matcher(String(pdf, StandardCharsets.ISO_8859_1))
        var pages = 0
        while (m.find()) {
            pages++
        }
        return Result(pdf, "GOTENBERG", if (pages == 0) -1 else pages)
    }

    private companion object {
        val log: Logger = LoggerFactory.getLogger(GotenbergPdfConverter::class.java)
        val PAGE: Pattern = Pattern.compile("/Type\\s*/Page[^s]")
    }
}
