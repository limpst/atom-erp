package com.atomeng.erp.sal.application

import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.sal.adapter.out.persistence.SalJdbc
import com.atomeng.erp.sal.domain.SalCodes
import com.atomeng.erp.sal.domain.fee.FeeEngine
import com.atomeng.erp.sal.domain.fee.FeeModels.FacilityProfile
import com.atomeng.erp.sal.domain.fee.FeeModels.FeeCalcCommand
import com.atomeng.erp.sal.domain.fee.FeeModels.FeeCalcResult
import com.atomeng.erp.sal.domain.fee.FeeModels.FeeLine
import com.atomeng.erp.sal.domain.fee.FeeRuleSet
import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import java.time.LocalDate
import java.util.UUID
import org.springframework.stereotype.Service

/**
 * 대가 산정 유스케이스 (FR-SAL-009·010, BR-SAL-002, 01-IMPL Step 4·5).
 * 기준일(asOf)에 ACTIVE 인 sal.fee_rule_set 1행만 사용(기간 겹침은 DB EXCLUDE), 없으면 SAL-422-004(A8-5).
 */
@Service
class FeeService(private val sal: SalJdbc, private val engine: FeeEngine, private val om: ObjectMapper) {

    /** 규칙 해석 결과 — 견적 스냅샷(rule_snapshot)에 body 원문을 그대로 저장한다 */
    @JvmRecord
    data class ResolvedRule(val id: UUID?, val ruleVersion: String?, val body: JsonNode, val rule: FeeRuleSet,
                            val verifiedBy: UUID?, val verifiedAt: Any?)

    fun resolve(asOf: LocalDate?): ResolvedRule {
        if (asOf == null) {
            throw DomainException(SalCodes.INVALID, "기준일(asOfDate)은 필수입니다(BR-SAL-002)")
        }
        val rows: List<Map<String, Any?>> = sal.jdbc().queryForList("""
                SELECT id, rule_version, body::text AS body, verified_by, verified_at FROM sal.fee_rule_set
                 WHERE status = 'ACTIVE' AND valid_from <= ? AND (valid_to IS NULL OR valid_to >= ?)""".trimIndent(),
            SalJdbc.d(asOf), SalJdbc.d(asOf))
        if (rows.isEmpty()) {
            throw DomainException(SalCodes.RULE_NOT_FOUND, "기준일 %s 에 ACTIVE 대가 규칙이 없습니다 — 산정 차단(A8-5)"
                .format(asOf))
        }
        val r = rows[0]
        val id = SalJdbc.uuid(r, "id")
        val body: JsonNode = try {
            om.readTree(SalJdbc.str(r, "body"))
        } catch (e: JsonProcessingException) {
            throw DomainException(SalCodes.RULE_INVALID, "규칙 본문 JSON 오류: $id")
        }
        return ResolvedRule(id, SalJdbc.str(r, "rule_version"), body, FeeRuleSet.parse(id, body),
            SalJdbc.uuid(r, "verified_by"), r["verified_at"])
    }

    fun calculate(cmd: FeeCalcCommand, fac: FacilityProfile?): FeeCalcResult =
        engine.calculate(cmd, resolve(cmd.asOfDate).rule, fac)

    /** POST /fee-calculations 응답 (설계 B4.1 + 01-IMPL Step 7 ruleRanges · verifiedBy 추가) */
    fun calculateView(cmd: FeeCalcCommand, fac: FacilityProfile?): MutableMap<String, Any?> {
        val rr = resolve(cmd.asOfDate)
        val r = engine.calculate(cmd, rr.rule, fac)
        val m = view(r)
        m["verifiedBy"] = rr.verifiedBy
        m["verifiedAt"] = rr.verifiedAt
        return m
    }

    fun rules(): List<Map<String, Any?>> =
        sal.jdbc().queryForList("""
                SELECT id, rule_version AS "ruleVersion", valid_from AS "validFrom", valid_to AS "validTo", status,
                       legal_basis AS "legalBasis", verified_by AS "verifiedBy", verified_at AS "verifiedAt"
                  FROM sal.fee_rule_set ORDER BY valid_from""".trimIndent())

    companion object {
        @JvmStatic
        fun view(r: FeeCalcResult): MutableMap<String, Any?> {
            val m = LinkedHashMap<String, Any?>()
            m["ruleSetId"] = r.ruleSetId
            m["ruleVersion"] = r.ruleVersion
            m["legalBasis"] = r.legalBasis
            m["lines"] = r.lines.stream().map { lineView(it) }.toList()
            m["directLabor"] = r.directLabor
            m["directExpense"] = r.directExpense
            m["overheadRate"] = r.overheadRate
            m["overhead"] = r.overhead
            m["techFeeRate"] = r.techFeeRate
            m["techFee"] = r.techFee
            m["subtotal"] = r.subtotal
            m["vat"] = r.vat
            m["explanations"] = r.explanations
            m["warnings"] = r.warnings
            m["ruleRanges"] = java.util.Map.of(
                "overhead", java.util.Map.of("min", r.overheadRange.min, "max", r.overheadRange.max),
                "techFee", java.util.Map.of("min", r.techFeeRange.min, "max", r.techFeeRange.max))
            return m
        }

        @JvmStatic
        internal fun lineView(l: FeeLine): Map<String, Any?> {
            val m = LinkedHashMap<String, Any?>()
            m["lineType"] = l.lineType
            m["workItem"] = l.workItem
            m["grade"] = l.grade
            m["baseManDays"] = l.baseManDays
            m["adjFactor"] = l.adjFactor
            m["manDays"] = l.manDays
            m["unitPrice"] = l.unitPrice
            m["quantity"] = l.quantity
            m["amount"] = l.amount
            return m
        }
    }
}
