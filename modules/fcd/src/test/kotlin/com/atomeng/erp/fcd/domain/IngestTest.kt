package com.atomeng.erp.fcd.domain

import com.atomeng.erp.fcd.domain.ingest.CanonicalRow
import com.atomeng.erp.fcd.domain.ingest.FileParser
import com.atomeng.erp.fcd.domain.ingest.FileParser.ParseResult
import com.atomeng.erp.fcd.domain.ingest.HeaderDetector.MappingProfile
import com.atomeng.erp.fcd.domain.ingest.MerchantText
import com.atomeng.erp.fcd.domain.ingest.PanTools
import com.atomeng.erp.fcd.domain.ingest.RowSource
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import java.time.LocalDateTime
import java.util.Objects
import java.util.UUID
import java.util.regex.Pattern
import org.apache.poi.hssf.usermodel.HSSFWorkbook
import org.apache.poi.ss.usermodel.Workbook
import org.apache.poi.ss.util.CellRangeAddress
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/**
 * 파일 수집(설계 B7.1 · 12-IMPL Step 2) — TC-FCD-001 · 002 · 003 · 004 · 005 · 006 · 007(파싱) · 015 · 030 +
 * 프로토타입 parse_file 과의 수집 패리티(카드사 양식 3종). 모든 파일 · 카드번호는 합성(가상 BIN 999999).
 */
class IngestTest {

    companion object {
        val CP949: Charset = Charset.forName("x-windows-949")
        val CARD_A: UUID = UUID.nameUUIDFromBytes("card-a".toByteArray(StandardCharsets.UTF_8))

        /** 기본 프로파일 3종(V0034 시드와 같은 값) */
        fun profiles(): List<MappingProfile> = listOf(
            MappingProfile(
                "P-ACARD-APPROVAL-CSV-1", "ACARD", "CSV", "APPROVAL", "(가상)에이카드",
                listOf("이용일자", "이용시간", "카드번호", "승인번호", "가맹점명", "사업자번호", "업종", "이용금액", "통화", "현지금액", "비고"),
                mapOf(
                    "approved_date" to "이용일자", "approved_time" to "이용시간",
                    "card_ref" to "카드번호", "approval_no" to "승인번호",
                    "merchant_name" to "가맹점명", "biz_reg_no" to "사업자번호",
                    "category" to "업종", "amount" to "이용금액", "currency" to "통화",
                    "amount_foreign" to "현지금액", "note" to "비고",
                ),
                "%Y.%m.%d", "NEGATIVE_AMOUNT", listOf("취소", "승인취소", "매입취소"), listOf("부분취소"), "합계|소계|총계", true,
            ),
            MappingProfile(
                "P-BCARD-USAGE-CSV-1", "BCARD", "CSV", "APPROVAL", "(가상)비카드",
                listOf(
                    "거래일시", "카드번호", "카드별칭", "승인번호", "이용가맹점", "가맹점사업자번호", "MCC", "승인금액", "승인구분", "통화",
                    "현지금액", "원화환산금액", "적용환율", "메모",
                ),
                mapOf(
                    "approved_date" to "거래일시", "card_ref" to "카드번호",
                    "card_alias" to "카드별칭", "approval_no" to "승인번호",
                    "merchant_name" to "이용가맹점", "biz_reg_no" to "가맹점사업자번호",
                    "category" to "MCC", "amount" to "승인금액", "status" to "승인구분",
                    "currency" to "통화", "amount_foreign" to "현지금액",
                    "amount_krw_fx" to "원화환산금액", "fx_rate" to "적용환율", "note" to "메모",
                ),
                "%Y-%m-%d", "STATUS_COLUMN", listOf("승인취소", "취소"), listOf("부분취소"), "합계|소계|총계", true,
            ),
            MappingProfile(
                "P-CCARD-PURCHASE-XLSX-1", "CCARD", "XLSX", "PURCHASE", "(가상)씨카드",
                listOf("이용일", "카드번호", "승인번호", "가맹점명", "이용금액_원화", "이용금액_현지", "통화", "매입일", "취소여부"),
                mapOf(
                    "approved_date" to "이용일", "card_ref" to "카드번호",
                    "approval_no" to "승인번호", "merchant_name" to "가맹점명",
                    "amount" to "이용금액_원화", "amount_foreign" to "이용금액_현지",
                    "currency" to "통화", "purchased_on" to "매입일", "status" to "취소여부",
                ),
                null, "SEPARATE_ROW_FLAG", listOf("Y"), listOf("부분취소"), "합계|소계|총계", true,
            ),
        )

        private val ONE_CARD_REF: Regex = Regex("999999\\*{6}0001")

        /** 합성 카드 1장(999999******0001) 만 아는 해석기 */
        val ONE_CARD: FileParser.CardResolver = FileParser.CardResolver { ref, _, _ ->
            if (ONE_CARD_REF.matches(ref.replace(" ", ""))) {
                return@CardResolver CARD_A
            }
            throw FileParser.CardLookupException("E-CARD-UNKNOWN", "등록되지 않은 카드")
        }

        fun resource(path: String): ByteArray {
            try {
                Objects.requireNonNull(IngestTest::class.java.getResourceAsStream(path), path).use { inp ->
                    return inp.readAllBytes()
                }
            } catch (e: IOException) {
                throw IllegalStateException(e)
            }
        }

        fun twoLevelHeaderWorkbook(wb: Workbook): ByteArray {
            val ws = wb.createSheet("매입내역")
            val h1 = ws.createRow(0)
            val top = arrayOf<String?>("이용일", "카드번호", "승인번호", "가맹점명", "이용금액", null, "통화", "매입일", "취소여부")
            for (i in top.indices) {
                val v = top[i]
                if (v != null) {
                    h1.createCell(i).setCellValue(v)
                }
            }
            val h2 = ws.createRow(1)
            h2.createCell(4).setCellValue("원화")
            h2.createCell(5).setCellValue("현지")
            ws.addMergedRegion(CellRangeAddress(0, 0, 4, 5))
            val date = wb.createCellStyle()
            date.dataFormat = wb.createDataFormat().getFormat("yyyy-mm-dd")
            val zeros = wb.createCellStyle()
            zeros.dataFormat = wb.createDataFormat().getFormat("00000000")
            val rows: Array<Array<Any>> = arrayOf(
                arrayOf(LocalDateTime.of(2026, 9, 1, 0, 0), "999999******0001", 123456.0, "(예시)비즈호텔", 132000.0, "KRW", "N"),
                arrayOf(LocalDateTime.of(2026, 9, 2, 0, 0), "999999******0001", 99631548.0, "(예시)현장주유소", 88000.0, "KRW", "N"),
                arrayOf(LocalDateTime.of(2026, 9, 3, 0, 0), "999999******0001", 99631548.0, "(예시)현장주유소", 88000.0, "KRW", "Y"),
            )
            for (r in rows.indices) {
                val x = ws.createRow(2 + r)
                val c0 = x.createCell(0)
                c0.setCellValue(rows[r][0] as LocalDateTime)
                c0.cellStyle = date
                x.createCell(1).setCellValue(rows[r][1] as String)
                val c2 = x.createCell(2)
                c2.setCellValue(rows[r][2] as Double)
                c2.cellStyle = zeros
                x.createCell(3).setCellValue(rows[r][3] as String)
                x.createCell(4).setCellValue(rows[r][4] as Double)
                x.createCell(6).setCellValue(rows[r][5] as String)
                val c7 = x.createCell(7)
                c7.setCellValue((rows[r][0] as LocalDateTime).plusDays(2))
                c7.cellStyle = date
                x.createCell(8).setCellValue(rows[r][6] as String)
            }
            val out = ByteArrayOutputStream()
            wb.write(out)
            wb.close()
            return out.toByteArray()
        }
    }

    @Test
    @DisplayName("TC-FCD-001·030: PAN 토큰(HMAC) · Luhn · 마스킹 · 스캐너 — 소수(환율)는 PAN 으로 보지 않음, 호출자 버퍼 소거")
    fun panProtection() {
        val pan = PanTools.luhnComplete("999999123456789")
        val buf = pan.toCharArray()
        val t = PanTools.tokenize(buf, "dev-only-not-a-secret-v1".toByteArray(StandardCharsets.UTF_8), 1)
        assertThat(t.token).hasSize(64).doesNotContain(pan)
        assertThat(t.masked()).isEqualTo("999999******" + pan.substring(12))
        assertThat(String(buf)).isEqualTo("\u0000".repeat(16))
        assertThat(PanTools.maskPans("카드 " + pan + " 환율 1385.123456789012345")).doesNotContain(pan)
            .contains("1385.123456789012345")
        assertThat(PanTools.scanPans("ok 999999******0001 / " + pan)).containsExactly("999999******" + pan.substring(12))
        assertThatThrownBy { PanTools.tokenize("4111".toCharArray(), byteArrayOf(1), 1) }
            .isInstanceOf(IllegalArgumentException::class.java)
        assertThat(MerchantText.validBizNo("123-45-67891")).isTrue()
        assertThat(MerchantText.validBizNo("123-45-67890")).isFalse()
        assertThat(MerchantText.normalize("(주)(예시)한강설렁탕 하남점", true)).isEqualTo("한강설렁탕")
    }

    @Test
    @DisplayName("TC-FCD-002: CP949 · 쉼표 · 헤더 3행째 · 합계 행 → 인코딩 CP949, 헤더 행 2(0기준), 합계 이후 중단")
    fun cp949WithTitleRowsAndFooter() {
        val sb = StringBuilder("(예시)카드사A 법인카드 이용내역\r\n조회기간,2026.09.01~2026.09.30\r\n")
        sb.append("이용일자,이용시간,카드번호,승인번호,가맹점명,사업자번호,업종,이용금액,통화,현지금액,비고\r\n")
        for (i in 0 until 25) {
            sb.append(
                "2026.09.%02d,12:%02d,999999******0001,%08d,(예시)한강설렁탕 하남점,999-81-00001,한식,\"12,000\",KRW,,\r\n"
                    .format(1 + i % 28, i, 10_000_000 + i),
            )
        }
        sb.append("합계,,,,,,,\"300,000\",,,\r\n")
        val r = FileParser.parse(sb.toString().toByteArray(CP949), ONE_CARD, profiles(), null)
        assertThat(r.encoding).isEqualTo("CP949")
        assertThat(r.headerRow).isEqualTo(2)
        assertThat(r.profile!!.profileCode).isEqualTo("P-ACARD-APPROVAL-CSV-1")
        assertThat(r.rows).hasSize(25)
        assertThat(r.errors).isEmpty()
        assertThat(r.rows[0].amountKrw).isEqualTo(12_000L)
        assertThat(r.rows[0].precision).isEqualTo("MINUTE")
    }

    @Test
    @DisplayName("TC-FCD-003: UTF-8 BOM · 탭 구분 · 따옴표 안 줄바꿈 → BOM 제거, 탭 감지, 줄바꿈 필드 1개 셀")
    fun utf8BomTabQuotedNewline() {
        val body = "﻿거래일시\t카드번호\t카드별칭\t승인번호\t이용가맹점\t가맹점사업자번호\tMCC\t승인금액\t승인구분\t통화\t현지금액\t원화환산금액\t적용환율\t메모\r\n" +
            "2026-09-01 00:01\t999999******0001\t영업팀-0001\t23983605\t(예시)시티택시 송파점\t999-88-43691\t4121\t27,500\t승인\tKRW\t\t\t\t\"현장 이동\n(2건 중 1)\"\r\n" +
            "2026-09-01 09:10\t999999******0001\t영업팀-0001\t23983606\t(예시)시티택시 송파점\t999-88-43691\t4121\t27,500\t승인취소\tKRW\t\t\t\t\r\n"
        val r = FileParser.parse(body.toByteArray(StandardCharsets.UTF_8), ONE_CARD, profiles(), null)
        assertThat(r.encoding).isEqualTo("UTF-8-BOM")
        assertThat(r.delimiter).isEqualTo("\t")
        assertThat(r.rows).hasSize(2)
        assertThat(r.rows[0].raw["메모"]).isEqualTo("현장 이동\n(2건 중 1)")
        // TC-FCD-007(상태 컬럼): '승인취소' → CANCEL 행
        assertThat(r.rows[1].kind).isEqualTo("CANCEL")
        assertThat(r.rows[1].cancelAmount).isEqualTo(27_500L)
    }

    @Test
    @DisplayName(
        "TC-FCD-004: XLSX 2단 병합 헤더 · Excel 날짜 셀 · 승인번호 숫자 셀 선행 0 → '00123456' 보존 (SAX 스트리밍) / " +
            "TC-FCD-007(별도 취소행 Y)",
    )
    fun xlsxTwoLevelHeader() {
        val r = FileParser.parse(twoLevelHeaderWorkbook(XSSFWorkbook()), ONE_CARD, profiles(), null)
        assertThat(r.fileKind).isEqualTo("XLSX")
        assertThat(r.headerRows).isEqualTo(2)
        assertThat(r.profile!!.profileCode).isEqualTo("P-CCARD-PURCHASE-XLSX-1")
        assertThat(r.rows).hasSize(3)
        val first: CanonicalRow = r.rows[0]
        assertThat(first.approvalNo).isEqualTo("00123456")
        assertThat(first.approvedAt).isEqualTo(LocalDateTime.of(2026, 9, 1, 0, 0))
        assertThat(first.precision).isEqualTo("DATE")
        assertThat(first.amountKrw).isEqualTo(132_000L)
        assertThat(first.kind).isEqualTo("PURCHASE")
        assertThat(r.rows[2].kind).isEqualTo("CANCEL")
        assertThat(r.rows[2].cancelAt).isEqualTo(LocalDateTime.of(2026, 9, 5, 0, 0))
    }

    @Test
    @DisplayName("TC-FCD-005: 레거시 XLS(BIFF8) → POI HSSF 로 XLSX 와 같은 표준 레코드")
    fun legacyXls() {
        val xls = FileParser.parse(twoLevelHeaderWorkbook(HSSFWorkbook()), ONE_CARD, profiles(), null)
        val xlsx = FileParser.parse(twoLevelHeaderWorkbook(XSSFWorkbook()), ONE_CARD, profiles(), null)
        assertThat(xls.fileKind).isEqualTo("XLS")
        assertThat(xls.rows).hasSize(3)
        for (i in 0 until 3) {
            val a = xls.rows[i]
            val b = xlsx.rows[i]
            assertThat(listOf(a.kind, a.approvalNo, a.approvedAt, a.amountKrw, a.merchantName))
                .isEqualTo(listOf(b.kind, b.approvalNo, b.approvedAt, b.amountKrw, b.merchantName))
        }
    }

    @Test
    @DisplayName(
        "TC-FCD-006: HTML 을 .xls 로 저장한 파일 → W-HTML-XLS 경고, HTML 표 파서 경로, 같은 결과 / " +
            "TC-FCD-007(음수 금액 취소 · 부분취소 비고)",
    )
    fun htmlAsXls() {
        val html = "<html><body><table>" +
            "<tr><th>이용일자</th><th>이용시간</th><th>카드번호</th><th>승인번호</th><th>가맹점명</th><th>사업자번호</th>" +
            "<th>업종</th><th>이용금액</th><th>통화</th><th>현지금액</th><th>비고</th></tr>" +
            "<tr><td>2026.09.01</td><td>12:05</td><td>999999******0001</td><td>00001234</td><td>(예시)르방도주점</td>" +
            "<td>999-81-00005</td><td>일반주점</td><td>88,000</td><td>KRW</td><td></td><td></td></tr>" +
            "<tr><td>2026.09.02</td><td>09:00</td><td>999999******0001</td><td>00001234</td><td>(예시)르방도주점</td>" +
            "<td>999-81-00005</td><td>일반주점</td><td>-8,000</td><td>KRW</td><td></td><td>부분취소</td></tr>" +
            "</table></body></html>"
        val r = FileParser.parse(html.toByteArray(StandardCharsets.UTF_8), ONE_CARD, profiles(), null)
        assertThat(r.fileKind).isEqualTo("HTML_AS_XLS")
        assertThat(r.warnings).contains("W-HTML-XLS")
        assertThat(r.rows).hasSize(2)
        assertThat(r.rows[0].approvalNo).isEqualTo("00001234")
        assertThat(r.rows[1].kind).isEqualTo("CANCEL")
        assertThat(r.rows[1].cancelAmount).isEqualTo(8_000L)
        assertThat(r.rows[1].partial).isTrue()
    }

    @Test
    @DisplayName("TC-FCD-015: 행 오류 혼재(금액 '1,2a0' · 날짜 '2026-13-01' · 미등록 카드) → 오류 3행 리포트(BOM CSV), 나머지 정상")
    fun rowErrorsReport() {
        val csv = "이용일자,이용시간,카드번호,승인번호,가맹점명,사업자번호,업종,이용금액,통화,현지금액,비고\n" +
            "2026.09.01,10:00,999999******0001,11111111,(예시)A,,한식,\"1,2a0\",KRW,,\n" +
            "2026.13.01,10:00,999999******0001,22222222,(예시)B,,한식,\"12,000\",KRW,,\n" +
            "2026.09.02,10:00,999999******9999,33333333,(예시)C,,한식,\"12,000\",KRW,,\n" +
            "2026.09.03,10:00,999999******0001,44444444,(예시)D,,한식,\"12,000\",KRW,,\n"
        val r = FileParser.parse(csv.toByteArray(StandardCharsets.UTF_8), ONE_CARD, profiles(), null)
        assertThat(r.rows).hasSize(1)
        assertThat(r.rowsError()).isEqualTo(3)
        assertThat(r.errors.map { it.code })
            .containsExactlyInAnyOrder("E-AMOUNT", "E-DATE", "E-CARD-UNKNOWN")
        val report = FileParser.errorsCsv(r.errors)
        assertThat(report[0].toInt() and 0xff).isEqualTo(0xef) // UTF-8 BOM — Excel 에서 바로 열림
        assertThat(String(report, StandardCharsets.UTF_8)).contains("행번호,컬럼,오류코드,원문값,메시지")
    }

    @Test
    @DisplayName("헤더를 못 찾으면 매핑 화면(needsMapping) · 인코딩 판별 실패는 E-ENCODING")
    fun needsMappingAndEncoding() {
        val r = FileParser.parse("a,b,c\n1,2,3\n".toByteArray(StandardCharsets.UTF_8), ONE_CARD, profiles(), null)
        assertThat(r.needsMapping).isTrue()
        assertThatThrownBy { RowSource.detectEncoding(byteArrayOf(0xff.toByte(), 0xff.toByte(), 0xff.toByte())) }
            .isInstanceOf(RowSource.FormatException::class.java)
    }

    @Suppress("UNCHECKED_CAST")
    @Test
    @DisplayName("수집 패리티: 프로토타입 합성 명세서 3종(CP949 CSV · BOM 탭 CSV · 2단 헤더 XLSX, 3,152행) → Java 표준 레코드 = Python parse_file")
    fun ingestParityWithPrototype() {
        val fx = Fixtures.json("/fcd/parity/fcd-parity-ingest.json")
        val byMask: MutableMap<String, MutableList<UUID>> = HashMap()
        val byAlias: MutableMap<String, UUID> = HashMap()
        val back: MutableMap<UUID?, String> = HashMap()
        for (o in fx["cards"] as List<Any?>) {
            val c = o as Map<String, Any?>
            val id = UUID.nameUUIDFromBytes((c["card_id"] as String).toByteArray(StandardCharsets.UTF_8))
            back[id] = c["card_id"] as String
            byMask.computeIfAbsent("${c["card_company"]}|${c["first6"]}|${c["last4"]}") { ArrayList() }.add(id)
            if (c["alias"] != null) {
                byAlias[c["alias"] as String] = id
            }
        }
        val maskRe = Pattern.compile("^\\s*(\\d{4})[- ]?(\\d{2})[*xX\\- ]+.*?(\\d{4})\\s*$")
        val resolver = FileParser.CardResolver { ref, company, alias ->
            val m = maskRe.matcher(ref)
            if (!m.matches()) {
                throw FileParser.CardLookupException("E-CARD-FORMAT", "형식")
            }
            val key = company + "|" + m.group(1) + m.group(2) + "|" + m.group(3)
            val ids: List<UUID> = byMask[key] ?: listOf()
            if (ids.size == 1) {
                return@CardResolver ids[0]
            }
            if (ids.size > 1 && alias != null && byAlias.containsKey(alias)) {
                return@CardResolver byAlias.getValue(alias)
            }
            throw FileParser.CardLookupException(if (ids.size > 1) "E-CARD-AMBIGUOUS" else "E-CARD-UNKNOWN", "카드")
        }
        var total = 0
        for (o in fx["files"] as List<Any?>) {
            val f = o as Map<String, Any?>
            val name = f["file"] as String
            val s = f["summary"] as Map<String, Any?>
            val r: ParseResult = FileParser.parse(resource("/fcd/samples/$name"), resolver, profiles(), null)
            assertThat(r.profile!!.profileCode).`as`(name).isEqualTo(s["profile"])
            assertThat(r.headerRow!!.toLong()).`as`(name).isEqualTo(s["header_row"])
            assertThat(r.headerRows.toLong()).`as`(name).isEqualTo(s["header_rows"])
            assertThat(r.rowsTotal.toLong()).`as`(name).isEqualTo(s["rows_total"])
            assertThat(r.rowsError().toLong()).`as`(name).isEqualTo(s["rows_error"])
            assertThat(r.delimiter).`as`(name).isEqualTo(s["delimiter"])
            assertThat(r.warnings).`as`(name).isEqualTo(s["warnings"])
            val exp = f["rows"] as List<Any?>
            assertThat(r.rows).`as`(name).hasSize(exp.size)
            for (i in exp.indices) {
                val e = exp[i] as Map<String, Any?>
                val a = r.rows[i]
                val at = name + " row " + e["row_no"]
                assertThat(back[a.cardId]).`as`(at).isEqualTo(e["card_id"])
                assertThat(a.kind).`as`(at).isEqualTo(e["kind"])
                assertThat(a.channel).`as`(at).isEqualTo(e["channel"])
                assertThat(a.approvalNo).`as`(at).isEqualTo(e["approval_no"])
                assertThat(a.approvedAt.toString()).`as`(at).isEqualTo(
                    LocalDateTime.parse(e["approved_at"] as String).toString(),
                )
                assertThat(a.precision).`as`(at).isEqualTo(e["precision"])
                assertThat(a.amountKrw).`as`(at).isEqualTo(e["amount_krw"])
                assertThat(a.merchantName).`as`(at).isEqualTo(e["merchant_name"])
                assertThat(a.bizRegNo).`as`(at).isEqualTo(e["biz_reg_no"])
                assertThat(a.categoryHint).`as`(at).isEqualTo(e["category_hint"])
                assertThat(a.currency).`as`(at).isEqualTo(e["currency"])
                // 박싱 형(Long? · Boolean?)으로 받아 assertThat(Long)/assertThat(Boolean) 객체 단언을 고른다(null 허용, Java 와 같음)
                val cancelAmount: Long? = a.cancelAmount
                val partial: Boolean? = a.partial
                assertThat(cancelAmount).`as`(at).isEqualTo(e["cancel_amount"])
                assertThat(partial).`as`(at).isEqualTo(e["partial"])
                assertThat(a.cancelAt?.toString()).`as`(at).isEqualTo(
                    if (e["cancel_at"] == null) null else LocalDateTime.parse(e["cancel_at"] as String).toString(),
                )
                assertThat(a.rowNo!!.toLong()).`as`(at).isEqualTo(e["row_no"])
            }
            total += exp.size
        }
        assertThat(total).isGreaterThan(3000)
    }
}
