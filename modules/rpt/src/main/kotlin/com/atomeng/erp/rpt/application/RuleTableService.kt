package com.atomeng.erp.rpt.application

import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.rpt.adapter.out.persistence.RptJdbc
import com.atomeng.erp.rpt.domain.RptCodes
import com.atomeng.erp.rpt.domain.RptJson
import com.atomeng.erp.rpt.domain.grade.RuleTables
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.node.ObjectNode
import java.time.LocalDate
import org.springframework.stereotype.Service

/**
 * rule table 해석 (06-IMPL Step 2 RuleResolver · PinnedRules, BR-RPT-002).
 * 기준일(점검 수행일)에 유효한 DEPLOYED 버전을 종류별로 찾아 고정하고, 고정 버전(BLD_RC@2026.1)으로 다시 불러온다.
 * DB 행(rule_set + rule_item)은 골든 픽스처와 같은 JSON 으로 조립한 뒤 [RuleTables.parse] 로 검증한다.
 */
@Service
class RuleTableService(private val rpt: RptJdbc) {

    /** 고정된 rule 세트 정보(보고서 "적용 기준" 표) */
    @JvmRecord
    data class RuleSetInfo(val kind: String, val facilityClass: String?, val version: String?, val effectiveFrom: LocalDate?,
                           val effectiveTo: LocalDate?, val legalBasis: String?)

    @JvmRecord
    data class Resolved(val tables: RuleTables, val sets: List<RuleSetInfo>, val json: JsonNode)

    fun resolve(facilityClass: String?, asOf: LocalDate?): Resolved {
        val sets = LinkedHashMap<String, Map<String, Any?>>()
        for (kind in RuleTables.KINDS) {
            val rows = rpt.jdbc().queryForList("""
                SELECT * FROM rpt.rule_set
                 WHERE rule_kind = ? AND facility_class = ? AND status = 'DEPLOYED'
                   AND effective_from <= ? AND (effective_to IS NULL OR effective_to > ?)
                """.trimIndent(),
                kind, facilityClass, RptJdbc.d(asOf), RptJdbc.d(asOf))
            if (rows.isEmpty()) {
                throw DomainException(RptCodes.RULE_NOT_FOUND,
                    "기준일 %s 에 유효한 %s/%s rule table 이 없습니다".format(asOf, kind, facilityClass))
            }
            sets[kind] = rows[0]
        }
        return assemble(facilityClass, sets)
    }

    /** 고정 버전 {"COND_RATING":"BLD_RC@2026.1", …} 으로 불러오기(발행 후 rule 이 바뀌어도 재계산 안 함) */
    fun load(pinned: JsonNode?): Resolved {
        val sets = LinkedHashMap<String, Map<String, Any?>>()
        var fc: String? = null
        for (kind in RuleTables.KINDS) {
            val ref: String? = pinned!!.path(kind).asText(null)
            if (ref == null || !ref.contains("@")) {
                throw DomainException(RptCodes.RULE_NOT_FOUND, "고정 rule 버전 없음: $kind")
            }
            fc = ref.substring(0, ref.indexOf('@'))
            val rows = rpt.jdbc().queryForList(
                "SELECT * FROM rpt.rule_set WHERE rule_kind = ? AND facility_class = ? AND version = ?",
                kind, fc, ref.substring(ref.indexOf('@') + 1))
            if (rows.isEmpty()) {
                throw DomainException(RptCodes.RULE_NOT_FOUND, "rule 버전 없음: $kind $ref")
            }
            sets[kind] = rows[0]
        }
        return assemble(fc, sets)
    }

    private fun assemble(facilityClass: String?, sets: Map<String, Map<String, Any?>>): Resolved {
        val root: ObjectNode = RptJson.MAPPER.createObjectNode()
        root.put("facilityClass", facilityClass)
        val versions = root.putObject("versions")
        val cond = root.putObject("condRating")
        val items = cond.putObject("items")
        val gw = root.putObject("gradeWeight")
        val gb = root.putObject("gradeBand")
        val infos = ArrayList<RuleSetInfo>()
        for (e in sets.entries) {
            val s = e.value
            versions.put(e.key, RptJdbc.str(s, "version"))
            infos.add(RuleSetInfo(e.key, facilityClass, RptJdbc.str(s, "version"),
                RptJdbc.localDate(s["effective_from"]), RptJdbc.localDate(s["effective_to"]),
                RptJdbc.str(s, "legal_basis")))
            val id = RptJdbc.uuid(s, "id")
            for (item in rpt.jdbc().queryForList(
                "SELECT item_key, expr::text AS expr FROM rpt.rule_item WHERE rule_set_id = ? ORDER BY item_key", id)) {
                val key = RptJdbc.str(item, "item_key")!!
                val expr = RptJdbc.tree(item["expr"])
                when (e.key) {
                    RuleTables.COND_RATING -> {
                        if (key == "_extent") {
                            cond.set<JsonNode>("extent", expr)
                        } else {
                            items.set<JsonNode>(key, expr)
                        }
                    }
                    RuleTables.GRADE_WEIGHT -> gw.set<JsonNode>(key, expr)
                    else -> gb.set<JsonNode>(key, expr)
                }
            }
        }
        return Resolved(RuleTables.parse(root), java.util.List.copyOf(infos), root)
    }
}
