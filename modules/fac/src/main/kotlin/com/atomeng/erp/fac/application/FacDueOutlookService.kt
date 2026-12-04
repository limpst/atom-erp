package com.atomeng.erp.fac.application

import com.atomeng.erp.fac.api.FacDueOutlookApi
import com.atomeng.erp.fac.api.FacDueOutlookApi.DueOutlook
import java.sql.Date
import java.sql.ResultSet
import java.time.LocalDate
import java.util.UUID
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * [FacDueOutlookApi] 구현 — `fac.inspection_due`(주기 엔진 계산값) + 적용 규칙 + 최신 등급 + 자사 수행 실적 읽기 전용 조회.
 * 등급 이력은 FacJdbc.latestGrade · lastPerformed 와 같게 정정된 원본 행(다른 행이 correction_of 로 가리킴)을 뺀다.
 * 계산 근거(basisFrom · dueBasis)는 도래 행의 calc_trace 에서 읽는다(CycleRecomputeService 가 저장).
 */
@Service
internal class FacDueOutlookService(private val jdbc: JdbcTemplate) : FacDueOutlookApi {

    @Transactional(readOnly = true)
    override fun duesBetween(from: LocalDate?, to: LocalDate?): List<DueOutlook> {
        if (from == null || to == null || to.isBefore(from)) {
            return listOf()
        }
        return jdbc.query("$SELECT WHERE d.due_date BETWEEN ? AND ? $ORDER", MAPPER, Date.valueOf(from), Date.valueOf(to))
    }

    @Transactional(readOnly = true)
    override fun dueOutlookOf(buildingId: UUID?): List<DueOutlook> =
        if (buildingId == null) listOf() else jdbc.query("$SELECT WHERE d.building_id = ? $ORDER", MAPPER, buildingId)

    private companion object {
        val SELECT: String = """
                SELECT d.id AS due_id, d.building_id, b.name, b.dong_name, b.road_address, s.owner_client_id,
                       d.inspection_type, d.due_date, d.status, d.base_date,
                       d.calc_trace->>'basisFrom' AS basis_from, d.calc_trace->>'dueBasis' AS due_basis,
                       r.law_code, r.facility_class, r.rule_code, r.cycle_months, r.legal_reference,
                       r.verified AS rule_verified, r.source_url AS rule_source_url,
                       g.grade, g.performed_on AS grade_on,
                       g.inspection_type AS last_type, g.performed_on AS last_on,
                       coalesce(a.cnt, 0) AS atom_cnt, a.last_on AS atom_last_on
                  FROM fac.inspection_due d
                  JOIN fac.building b ON b.id = d.building_id
                  JOIN fac.site s ON s.id = b.site_id
                  JOIN fac.inspection_cycle_rule r ON r.id = d.rule_id
                  LEFT JOIN LATERAL (SELECT gh.grade, gh.inspection_type, gh.performed_on FROM fac.grade_history gh
                                      WHERE gh.building_id = b.id
                                        AND NOT EXISTS (SELECT 1 FROM fac.grade_history c WHERE c.correction_of = gh.id)
                                      ORDER BY gh.performed_on DESC, gh.recorded_at DESC, gh.id DESC LIMIT 1) g ON true
                  LEFT JOIN LATERAL (SELECT count(*)::int AS cnt, max(gh.performed_on) AS last_on FROM fac.grade_history gh
                                      WHERE gh.building_id = b.id AND gh.performer = 'ATOM'
                                        AND NOT EXISTS (SELECT 1 FROM fac.grade_history c WHERE c.correction_of = gh.id)) a
                         ON true
                """.trimIndent() + "\n"

        val ORDER: String = """
                   AND d.status NOT IN ('DONE','LOST','CANCELLED')
                   AND b.deleted_at IS NULL AND s.deleted_at IS NULL
                   AND b.status NOT IN ('MERGED','DEMOLISHED','INACTIVE')
                 ORDER BY d.due_date, b.name, b.dong_name, d.inspection_type, d.id""".trimIndent()

        val MAPPER: RowMapper<DueOutlook> = RowMapper { rs, _ ->
            DueOutlook(rs.getObject("due_id", UUID::class.java), rs.getObject("building_id", UUID::class.java),
                rs.getString("name"), rs.getString("dong_name"), rs.getString("road_address"),
                rs.getObject("owner_client_id", UUID::class.java), rs.getString("inspection_type"),
                date(rs, "due_date"), rs.getString("status"), date(rs, "base_date"), rs.getString("basis_from"),
                rs.getString("due_basis"), rs.getString("law_code"), rs.getString("facility_class"),
                rs.getString("rule_code"), intOrNull(rs, "cycle_months"), rs.getString("legal_reference"),
                rs.getString("grade"), date(rs, "grade_on"), date(rs, "last_on"), rs.getString("last_type"),
                rs.getInt("atom_cnt"), date(rs, "atom_last_on"), rs.getBoolean("rule_verified"),
                rs.getString("rule_source_url"))
        }

        fun intOrNull(rs: ResultSet, col: String): Int? {
            val v = rs.getInt(col)
            return if (rs.wasNull()) null else v
        }

        fun date(rs: ResultSet, col: String): LocalDate? = rs.getDate(col)?.toLocalDate()
    }
}
