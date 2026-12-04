package com.atomeng.erp.fac.adapter.out.external

import com.atomeng.common.core.text.isBlankJava
import com.atomeng.common.core.text.trimJava
import com.atomeng.erp.fac.domain.register.RegisterModels.BuildingCandidate
import com.fasterxml.jackson.databind.JsonNode
import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * 건축HUB 응답 → 내부 값 객체 (외부 스키마 격리). ⚠️ 필드명은 공공데이터포털 명세 최신본 확인 필요.
 * 함정(02-IMPL Step 3): 결과 1건이면 item 이 배열이 아니라 객체, 0건이면 items 가 빈 문자열.
 */
class RegisterTranslator private constructor() {

    companion object {
        private val YMD: DateTimeFormatter = DateTimeFormatter.BASIC_ISO_DATE
        private val EIGHT_DIGITS = Regex("\\d{8}")

        /** response.header.resultCode — "00" 정상 */
        @JvmStatic
        fun resultCode(root: JsonNode?): String =
            if (root == null) "" else root.path("response").path("header").path("resultCode").asText("")

        @JvmStatic
        fun items(root: JsonNode): List<JsonNode> {
            val item = root.path("response").path("body").path("items").path("item")
            val out = mutableListOf<JsonNode>()
            if (item.isArray) {
                item.forEach { out.add(it) }
            } else if (item.isObject) {
                out.add(item)
            }
            return out
        }

        @JvmStatic
        fun toCandidate(t: JsonNode): BuildingCandidate = BuildingCandidate(
            text(t, "mgmBldrgstPk"),
            t.path("bldNm").asText(""),
            t.path("dongNm").asText("").trimJava(),
            text(t, "mainPurpsCd"), text(t, "mainPurpsCdNm"),
            text(t, "strctCd"), text(t, "strctCdNm"),
            decimal(t, "totArea"),
            shortOrNull(t, "grndFlrCnt"), shortOrNull(t, "ugrndFlrCnt"),
            parseYmd(t.path("useAprDay").asText("")),
            t.toString())

        @JvmStatic
        internal fun parseYmd(s: String?): LocalDate? {
            if (s == null || s.isBlankJava() || !EIGHT_DIGITS.matches(s.trimJava()) || s.trimJava() == "00000000") {
                return null // 준공일 미상 — 오래된 건물에 흔함
            }
            return LocalDate.parse(s.trimJava(), YMD)
        }

        private fun text(t: JsonNode, f: String): String? {
            val v = t.path(f).asText("")
            return if (v.isBlankJava()) null else v.trimJava()
        }

        private fun decimal(t: JsonNode, f: String): BigDecimal? {
            val v = t.path(f).asText("")
            return try {
                if (v.isBlankJava()) null else BigDecimal(v.trimJava())
            } catch (e: NumberFormatException) {
                null
            }
        }

        private fun shortOrNull(t: JsonNode, f: String): Short? {
            val v = t.path(f).asText("")
            return if (v.isBlankJava()) null else v.trimJava().toShort() // = Short.valueOf(parseShort)
        }
    }
}
