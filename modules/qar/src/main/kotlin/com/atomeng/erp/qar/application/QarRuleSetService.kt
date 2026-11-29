package com.atomeng.erp.qar.application

import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.qar.adapter.out.persistence.QarJdbc
import com.atomeng.erp.qar.domain.QarCodes
import com.atomeng.erp.qar.domain.Severity
import com.atomeng.erp.qar.domain.autocheck.AutoCheckEngine.RuleDef
import com.atomeng.erp.qar.domain.autocheck.RuleParams
import java.sql.SQLException
import java.time.LocalDate
import java.util.UUID
import org.springframework.stereotype.Service

/**
 * 유효기간 규칙 해석 (BR-QAR-007): 기준일에 DEPLOYED 인 AUTO-CHECK 규칙 세트 · 체크리스트 템플릿(유형별, 없으면 RT_COMMON).
 * 라운드는 제출 시점 버전을 rule_versions 에 고정하고, 이후 해석은 고정 버전으로 한다.
 */
@Service
class QarRuleSetService(private val qar: QarJdbc) {

    @JvmRecord
    data class RuleSet(val id: UUID?, val version: String?, val defs: List<RuleDef>)

    @JvmRecord
    data class Template(val id: UUID?, val reportType: String?, val version: String?) {
        fun label(): String = "$reportType@$version"
    }

    fun ruleSetAsOf(asOf: LocalDate): RuleSet {
        val rows: List<Map<String, Any?>> = qar.jdbc().queryForList("""
                SELECT id, version FROM qar.autocheck_rule_set
                 WHERE status = 'DEPLOYED' AND effective_from <= ? AND (effective_to IS NULL OR effective_to > ?)""".trimIndent(),
            QarJdbc.d(asOf), QarJdbc.d(asOf))
        if (rows.isEmpty()) {
            throw DomainException(QarCodes.RULE_NOT_FOUND, "기준일($asOf)에 배포된 AUTO-CHECK 규칙 세트가 없습니다")
        }
        return load(QarJdbc.uuid(rows[0], "id"), QarJdbc.str(rows[0], "version"))
    }

    fun ruleSetByVersion(version: String?): RuleSet {
        val r: Map<String, Any?> = qar.jdbc().queryForList("SELECT id, version FROM qar.autocheck_rule_set WHERE version = ?",
            version).stream().findFirst().orElseThrow {
            DomainException(QarCodes.RULE_NOT_FOUND, "AUTO-CHECK 규칙 세트 없음: $version")
        }
        return load(QarJdbc.uuid(r, "id"), version)
    }

    private fun load(id: UUID?, version: String?): RuleSet {
        val defs = ArrayList<RuleDef>()
        for (d in qar.jdbc().queryForList("""
                SELECT rule_id, default_severity, params::text AS params, enabled, applies_to
                  FROM qar.autocheck_rule_def WHERE rule_set_id = ? ORDER BY rule_id""".trimIndent(), id)) {
            defs.add(RuleDef(QarJdbc.str(d, "rule_id")!!, Severity.valueOf(QarJdbc.str(d, "default_severity")!!),
                RuleParams.of(QarJdbc.tree(d["params"])), d["enabled"] == true, strings(d["applies_to"])))
        }
        return RuleSet(id, version, defs.toList())
    }

    fun templateAsOf(reportType: String?, asOf: LocalDate): Template {
        for (type in listOf(reportType, "RT_COMMON")) {
            val rows: List<Map<String, Any?>> = qar.jdbc().queryForList("""
                    SELECT id, report_type, version FROM qar.checklist_template
                     WHERE report_type = ? AND status = 'DEPLOYED' AND effective_from <= ?
                       AND (effective_to IS NULL OR effective_to > ?)""".trimIndent(), type, QarJdbc.d(asOf), QarJdbc.d(asOf))
            if (rows.isNotEmpty()) {
                return template(rows[0])
            }
        }
        throw DomainException(QarCodes.RULE_NOT_FOUND, "기준일($asOf)에 배포된 체크리스트가 없습니다: $reportType")
    }

    fun templateByLabel(label: String): Template {
        val p = label.split("@", limit = 2)
        return qar.jdbc().queryForList("SELECT id, report_type, version FROM qar.checklist_template " +
            "WHERE report_type = ? AND version = ?", p[0], p[1]).stream().findFirst().map { template(it) }
            .orElseThrow { DomainException(QarCodes.RULE_NOT_FOUND, "체크리스트 없음: $label") }
    }

    private fun template(r: Map<String, Any?>): Template =
        Template(QarJdbc.uuid(r, "id"), QarJdbc.str(r, "report_type"), QarJdbc.str(r, "version"))

    /** 라운드의 고정 버전(제출 후) 또는 기준일 버전(자체검토 중) */
    fun versionsFor(round: Map<String, Any?>, reportType: String?, asOf: LocalDate): Map<String, String?> {
        val fixed = QarJdbc.map(round["rule_versions"])
        if (fixed != null) {
            val m = LinkedHashMap<String, String?>()
            fixed.forEach { (k, v) -> m[k] = v.toString() }
            return m
        }
        val m = LinkedHashMap<String, String?>()
        m["AUTOCHECK"] = ruleSetAsOf(asOf).version
        m["CHECKLIST"] = templateAsOf(reportType, asOf).label()
        return m
    }

    private companion object {
        fun strings(pgArray: Any?): List<String> {
            val out = ArrayList<String>()
            if (pgArray is java.sql.Array) {
                try {
                    for (o in pgArray.array as Array<*>) {
                        out.add(o.toString())
                    }
                } catch (e: SQLException) {
                    throw IllegalStateException(e)
                }
            }
            return out
        }
    }
}
