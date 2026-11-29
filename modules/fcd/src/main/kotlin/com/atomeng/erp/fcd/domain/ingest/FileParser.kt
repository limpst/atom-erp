package com.atomeng.erp.fcd.domain.ingest

import com.atomeng.erp.fcd.domain.ingest.HeaderDetector.HeaderMatch
import com.atomeng.erp.fcd.domain.ingest.HeaderDetector.MappingProfile
import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.SerializationFeature
import java.math.BigDecimal
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.NoSuchAlgorithmException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.HexFormat
import java.util.Locale
import java.util.TreeMap
import java.util.UUID
import java.util.regex.Pattern

/**
 * CSV · Excel 파일 수집(설계 B7.1, 12-IMPL Step 2) — 감지 → 매핑 → 행 검증 → 표준 레코드.
 * Python `fraud/ingest/fileimport.py parse_file` 이식. 행 오류는 행번호 · 컬럼 · 코드 · 원문(PAN 마스킹) · 메시지로 모은다.
 */
class FileParser private constructor() {

    /** 카드 식별(마스킹 번호 앞6 · 뒤4 · 별칭 · 드물게 전체 PAN → 즉시 토큰) */
    fun interface CardResolver {
        @Throws(CardLookupException::class)
        fun resolve(ref: String, cardCompany: String?, alias: String?): UUID?
    }

    class CardLookupException(private val code: String, message: String?) : Exception(message) {

        fun code(): String = code

        private companion object {
            private const val serialVersionUID: Long = 1L
        }
    }

    @JvmRecord
    data class RowError(val rowNo: Int, val column: String?, val code: String?, val rawValue: String?, val message: String?)

    @JvmRecord
    data class ParseResult(val fileSha256: String, val fileKind: String, val channel: String, val encoding: String?,
                           val delimiter: String?, val headerRow: Int?, val headerRows: Int, val profile: MappingProfile?,
                           val profileScore: Double, val needsMapping: Boolean, val rows: List<CanonicalRow>,
                           val errors: List<RowError>, val warnings: List<String>, val detectedHeaders: List<String>,
                           val rowsTotal: Int) {
        fun rowsError(): Int = errors.stream().map { it.rowNo }.distinct().count().toInt()
    }

    companion object {
        private val JSON: ObjectMapper = ObjectMapper().configure(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS, true)

        @JvmStatic
        fun sha256(data: ByteArray): String {
            try {
                return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data))
            } catch (e: NoSuchAlgorithmException) {
                throw IllegalStateException(e)
            }
        }

        /** sort_keys JSON 의 SHA-256 (채널 내 동일 행 재수신 멱등키) */
        @JvmStatic
        fun rawHash(raw: Map<String, Any?>): String {
            try {
                return sha256(JSON.writeValueAsString(TreeMap<String, Any?>(raw)).toByteArray(StandardCharsets.UTF_8))
            } catch (e: JsonProcessingException) {
                throw IllegalStateException(e)
            }
        }

        private fun cell(row: List<Any?>, i: Int?): Any? {
            if (i == null || i >= row.size) {
                return null
            }
            val v = row[i]
            if (v is String) {
                val s = v.trim { Character.isWhitespace(it) }
                return if (s.isEmpty()) null else s
            }
            return v
        }

        private fun str(o: Any?): String? = o?.toString()

        @JvmStatic
        fun parse(data: ByteArray, cards: CardResolver, profiles: List<MappingProfile>?, forced: MappingProfile?): ParseResult {
            val sha = sha256(data)
            val src = RowSource.read(data)
            val channel = if (src.kind == "CSV") "CSV" else "EXCEL"
            val warnings: MutableList<String> = ArrayList(src.warnings)
            val hm: HeaderMatch
            try {
                val known: MutableList<MappingProfile> = ArrayList(profiles ?: java.util.List.of())
                if (forced != null) {
                    known.add(forced)
                }
                hm = HeaderDetector(known).detect(src.rows.subList(0, Math.min(30, src.rows.size)))
            } catch (e: HeaderDetector.HeaderNotFound) {
                return ParseResult(sha, src.kind, channel, src.encoding, src.delimiter, null, 1, null, 0.0, true,
                    java.util.List.of(), java.util.List.of(), warnings, java.util.List.of(), 0)
            }
            var profile: MappingProfile? = forced
            var score = 1.0
            if (profile == null) {
                val pick = HeaderDetector.pickProfile(hm, profiles!!, 0.8)
                score = pick.score
                profile = pick.profile.orElse(null)
            }
            if (profile == null) {
                return ParseResult(sha, src.kind, channel, src.encoding, src.delimiter, hm.headerRow, hm.nRows,
                    null, score, true, java.util.List.of(), java.util.List.of(), warnings, hm.headers, 0)
            }
            val col = profile.columnIndex(hm)
            for (f in java.util.List.of("approved_date", "amount", "merchant_name", "card_ref")) {
                if (!col.containsKey(f)) {
                    warnings.add("필수 필드 매핑 누락: $f")
                    return ParseResult(sha, src.kind, channel, src.encoding, src.delimiter, hm.headerRow,
                        hm.nRows, profile, score, true, java.util.List.of(), java.util.List.of(), warnings, hm.headers, 0)
                }
            }
            val footerPat = profile.footerStopPattern
            val footer: Pattern? = if (footerPat == null || footerPat.isEmpty()) null else Pattern.compile(footerPat)
            val headers = hm.headers
            val occ: MutableMap<String, Int> = HashMap()
            val out: MutableList<CanonicalRow> = ArrayList()
            val errors: MutableList<RowError> = ArrayList()
            var rowsTotal = 0
            for (idx in hm.dataStart() until src.rows.size) {
                val row = src.rows[idx]
                val rowNo = idx + 1
                if (row.all { c -> c == null || "" == c }) {
                    continue
                }
                val first = (cell(row, 0) ?: "").toString()
                if (footer != null && footer.matcher(first.trim { Character.isWhitespace(it) }).matches()) {
                    break
                }
                rowsTotal++
                val raw: MutableMap<String, Any?> = HashMap()
                var i = 0
                while (i < row.size && i < headers.size) {
                    val v = row[i]
                    if (v == null || "" == v) {
                        i++
                        continue
                    }
                    var key = HeaderDetector.normHeader(headers[i])
                    if (key.isEmpty()) {
                        key = "col$i"
                    }
                    raw[key] = if (v is LocalDateTime) v.toString() else PanTools.maskPans(v.toString())
                    i++
                }
                val errs: MutableList<RowError> = ArrayList()
                // 카드
                val cardRaw = cell(row, col["card_ref"])
                var cardId: UUID? = null
                try {
                    cardId = cards.resolve(cardRaw?.toString() ?: "", profile.cardCompany,
                        str(cell(row, col["card_alias"])))
                } catch (e: CardLookupException) {
                    errs.add(err(rowNo, "card_ref", e.code(), cardRaw, e.message))
                }
                // 일시
                val dRaw = cell(row, col["approved_date"])
                var whenAt: LocalDateTime? = null
                var prec = "DATE"
                try {
                    if (col.containsKey("approved_time")) {
                        val d: LocalDate = Values.parseDate(dRaw, profile.dateFormat)
                        val t = Values.parseTime(cell(row, col["approved_time"]))
                        prec = t[1] as String
                        whenAt = d.atTime(if (t[0] == null) LocalTime.MIDNIGHT else t[0] as LocalTime)
                    } else {
                        val t = Values.parseDatetime(dRaw, profile.dateFormat)
                        whenAt = t.at
                        prec = t.precision
                    }
                } catch (e: Values.ValueParseException) {
                    errs.add(err(rowNo, "approved_date", e.code(), dRaw, "날짜/시간 형식 오류"))
                }
                // 금액
                val aRaw = cell(row, col["amount"])
                var amount: BigDecimal? = null
                try {
                    amount = Values.parseAmount(aRaw)
                } catch (e: Values.ValueParseException) {
                    errs.add(err(rowNo, "amount", e.code(), aRaw, "금액 형식 오류"))
                }
                val merchant = cell(row, col["merchant_name"])
                if (merchant == null) {
                    errs.add(err(rowNo, "merchant_name", "E-REQUIRED", null, "가맹점명 누락"))
                }
                if (errs.isNotEmpty()) {
                    errors.addAll(errs)
                    continue
                }
                val bizno = str(cell(row, col["biz_reg_no"]))
                if (bizno != null && !MerchantText.validBizNo(bizno)) {
                    warnings.add("W-BIZNO row $rowNo")
                }
                val status = (str(cell(row, col["status"])) ?: "").trim { Character.isWhitespace(it) }
                val note = str(cell(row, col["note"])) ?: ""
                var kind: String = profile.kind
                var cancelAmount: Long? = null
                var partial: Boolean? = null
                var cancelAt: LocalDateTime? = null
                val amt = amount!!.toLong()   // Python int(Decimal) — 0 쪽 절사
                if ("NEGATIVE_AMOUNT" == profile.cancelMode && amt < 0) {
                    kind = "CANCEL"
                    cancelAmount = -amt
                    cancelAt = whenAt
                    partial = if (note.contains("부분")) true else null
                } else if ("STATUS_COLUMN" == profile.cancelMode && (profile.cancelValues.contains(status)
                        || profile.partialCancelValues.contains(status))) {
                    kind = "CANCEL"
                    cancelAmount = Math.abs(amt)
                    cancelAt = whenAt
                    partial = profile.partialCancelValues.contains(status)
                } else if ("SEPARATE_ROW_FLAG" == profile.cancelMode && profile.cancelValues.contains(status)) {
                    kind = "CANCEL"
                    cancelAmount = Math.abs(amt)
                    val pon = cell(row, col["purchased_on"])
                    cancelAt = try {
                        if (pon != null) Values.parseDate(pon, null).atStartOfDay() else whenAt
                    } catch (e: Values.ValueParseException) {
                        whenAt
                    }
                } else if (amt < 0) {
                    errors.add(RowError(rowNo, "amount", "E-AMOUNT-NEGATIVE", PanTools.maskPans(aRaw.toString()),
                        "취소 표현 방식과 맞지 않는 음수 금액"))
                    continue
                }
                val cur = (str(cell(row, col["currency"])) ?: "KRW").uppercase(Locale.ROOT)
                val fxForeign = cell(row, col["amount_foreign"])
                val foreign: Double? = if (fxForeign != null) {
                    try {
                        Values.parseAmount(fxForeign).toDouble()
                    } catch (e: Values.ValueParseException) {
                        null
                    }
                } else {
                    null
                }
                val fxRaw = cell(row, col["fx_rate"])
                val fxRate: Double? = if (fxRaw != null) {
                    try {
                        java.lang.Double.parseDouble(fxRaw.toString().replace(",", ""))
                    } catch (e: NumberFormatException) {
                        null
                    }
                } else {
                    null
                }
                var appr = str(cell(row, col["approval_no"]))
                appr = appr?.trim { Character.isWhitespace(it) }
                val cat = str(cell(row, col["category"]))
                // 일시 오류가 없으면 whenAt 은 위 try 에서 반드시 채워진다(Java 원본도 null 이 될 수 없는 경로)
                val cr = CanonicalRow(channel, kind, cardId, appr, whenAt!!, prec,
                    if ("CANCEL" != kind) Math.abs(amt) else 0L, PanTools.maskPans(merchant.toString()), bizno,
                    PanTools.maskPans(cat),
                    if (cur.isEmpty()) "KRW" else cur, foreign, fxRate, cancelAmount, partial, cancelAt, null, null, rowNo,
                    raw, "")
                val baseMap: MutableMap<String, Any?> = HashMap(raw)
                baseMap["file_kind"] = profile.kind
                val base = rawHash(baseMap)
                val k = (occ[base] ?: 0) + 1   // 같은 파일 안 동일 행 k번째 등장(TC-FCD-011: 별개 거래) — Map.merge(…, Integer::sum) 와 같음
                occ[base] = k
                out.add(cr.withRawHash(rawHash(java.util.Map.of<String, Any?>("h", base, "occ", k))))
            }
            return ParseResult(sha, src.kind, channel, src.encoding, src.delimiter, hm.headerRow, hm.nRows,
                profile, score, false, out, errors, warnings, headers, rowsTotal)
        }

        private fun err(rowNo: Int, column: String, code: String?, value: Any?, msg: String?): RowError =
            RowError(rowNo, column, code, if (value == null) "" else PanTools.maskPans(value.toString()), msg)

        /** 행별 오류 리포트(UTF-8 BOM — Excel 에서 바로 열림) */
        @JvmStatic
        fun errorsCsv(errors: List<RowError>): ByteArray {
            val sb = StringBuilder("﻿")
            sb.append("행번호,컬럼,오류코드,원문값,메시지\r\n")
            for (e in errors) {
                sb.append(e.rowNo).append(',').append(q(e.column)).append(',').append(q(e.code)).append(',')
                    .append(q(e.rawValue)).append(',').append(q(e.message)).append("\r\n")
            }
            return sb.toString().toByteArray(StandardCharsets.UTF_8)
        }

        /**
         * CSV 셀 인용 + 수식 주입 무력화(SEC-FCD-009). 카드사 파일 원문값(가맹점명 등 외부 통제 문자열)이
         * `=HYPERLINK(...)` 처럼 = + - @ 탭 CR 로 시작하면 Excel 이 수식으로 실행하므로 앞에 ' 를 붙인다.
         */
        @JvmStatic
        internal fun q(s0: String?): String {
            if (s0 == null) {
                return ""
            }
            var s: String = s0
            if (s.isNotEmpty() && "=+-@\t\r".indexOf(s[0]) >= 0) {
                s = "'$s"
            }
            if (s.contains(",") || s.contains("\"") || s.contains("\n") || s.contains("\r")) {
                return "\"" + s.replace("\"", "\"\"") + "\""
            }
            return s
        }
    }
}
