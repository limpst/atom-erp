package com.atomeng.erp.eqp.application

import com.atomeng.erp.eqp.adapter.out.persistence.EqpJdbc
import java.math.BigDecimal
import java.sql.Date
import java.time.LocalDate
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 드론 비행 법령 기준값 조회 (V0076 `eqp.flight_rule`, 묶음 M 2026-12-03).
 * 규칙은 시행일별 행이다. 날짜에 유효한 행 하나를 고른다(기간 겹침은 DB EXCLUDE 가 막는다).
 * 원문 · 조문 · 확인일은 행에 있다(docs/DRONE_FLIGHT_RULES.md). 최종 확인은 사람이 한다.
 */
@Service
class FlightRuleService(private val eqp: EqpJdbc) {

    /** 규칙 1행 — verified=false 면 화면 · 검사 문구에 "⚠️ 확인 필요" */
    @JvmRecord
    data class Rule(
        val ruleCode: String,
        val valueNum: BigDecimal?,
        val unit: String?,
        val checkCode: String?,
        val description: String,
        val sourceText: String?,
        val sourceUrl: String?,
        val sourceArticle: String?,
        val sourceEffectiveOn: LocalDate?,
        val effectiveFrom: LocalDate,
        val effectiveTo: LocalDate?,
        val verified: Boolean,
        val verifiedOn: LocalDate?,
    )

    /** [on] 에 유효한 규칙 전부(rule_code 순) */
    @Transactional(readOnly = true)
    fun effective(on: LocalDate): List<Rule> =
        eqp.jdbc().query("""
                SELECT * FROM eqp.flight_rule
                 WHERE effective_from <= ? AND (effective_to IS NULL OR effective_to > ?)
                 ORDER BY rule_code""".trimIndent(), { rs, _ ->
            Rule(rs.getString("rule_code"), rs.getBigDecimal("value_num"), rs.getString("unit"), rs.getString("check_code"),
                rs.getString("description"), rs.getString("source_text"), rs.getString("source_url"),
                rs.getString("source_article"), rs.getDate("source_effective_on")?.toLocalDate(),
                rs.getDate("effective_from").toLocalDate(), rs.getDate("effective_to")?.toLocalDate(),
                rs.getBoolean("verified"), rs.getDate("verified_on")?.toLocalDate())
        }, Date.valueOf(on), Date.valueOf(on))

    /** [on] 에 유효한 규칙 하나. 없으면 null(검사는 Fail-closed) */
    @Transactional(readOnly = true)
    fun find(code: String, on: LocalDate): Rule? = effective(on).firstOrNull { it.ruleCode == code }

    companion object {
        /** 비행승인 고도 기준(항공안전법 제127조제3항제1호 · 시행규칙 제308조제5항) */
        const val ALTITUDE_APPROVAL_M = "ALTITUDE_APPROVAL_M"
    }
}
