package com.atomeng.erp.fac.adapter.out.persistence

import com.atomeng.common.core.UuidV7
import com.atomeng.erp.fac.domain.cycle.InspectionCycleEngine.CycleRule
import com.atomeng.erp.fac.domain.cycle.InspectionCycleEngine.RuleSource
import com.atomeng.common.core.text.trimJava
import com.atomeng.erp.fac.domain.model.FacTypes.DueStatus
import com.atomeng.erp.fac.domain.model.FacTypes.Grade
import com.atomeng.erp.fac.domain.model.FacTypes.InspectionType
import com.atomeng.erp.fac.domain.model.FacTypes.SitbeopClass
import com.fasterxml.jackson.databind.ObjectMapper
import java.sql.Date
import java.sql.ResultSet
import java.time.LocalDate
import java.util.EnumMap
import java.util.Optional
import java.util.UUID
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowCallbackHandler
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Repository

/**
 * FAC JDBC 저장소: 등급 이력(append-only), 점검주기 규칙(RuleSource), 도래, 분류, 도래 알림 멱등키.
 * (불변·시계열 테이블은 JPA 대신 JDBC — 엔티티 dirty checking 으로 UPDATE 가 나갈 여지를 없앤다)
 */
@Repository
class FacJdbc(private val jdbc: JdbcTemplate, private val om: ObjectMapper) : RuleSource {

    @JvmRecord
    data class GradeRow(
        val id: UUID?,
        val buildingId: UUID?,
        val grade: String?,
        val inspectionType: String?,
        val performedOn: LocalDate?,
        val reportId: UUID?,
        val performer: String?,
        val source: String?,
        val correctionOf: UUID?,
        val recordedBy: UUID?,
    )

    @JvmRecord
    data class DueRow(
        val id: UUID?,
        val buildingId: UUID?,
        val inspectionType: String?,
        val baseDate: LocalDate?,
        val dueDate: LocalDate?,
        val ruleId: UUID?,
        val status: String?,
        val calcTrace: String?,
    )

    @JvmRecord
    data class Classification(val sitbeopClass: SitbeopClass?, val bmaTarget: Boolean)

    /** 도래 목록(웹 점검 도래 화면) — 시설물 이름 · 주소를 함께 */
    @JvmRecord
    data class DueListRow(
        val id: UUID?,
        val buildingId: UUID?,
        val buildingName: String?,
        val dongName: String?,
        val roadAddress: String?,
        val inspectionType: String?,
        val baseDate: LocalDate?,
        val dueDate: LocalDate?,
        val status: String?,
    )

    // ------------------------------------------------------------ 등급 이력
    fun insertGrade(buildingId: UUID?, grade: Grade, type: InspectionType, performedOn: LocalDate?, reportId: UUID?,
                    source: String?, recordedBy: UUID?): UUID =
        insertGrade(buildingId, grade, type, performedOn, reportId, source, recordedBy, null)

    /** correctionOf = 같은 보고서의 이전 발행본(정정 전) 등급 행 — RPT 정정본(Rev.N) 발행 시 (ux_grade_report_building 대상 외) */
    fun insertGrade(buildingId: UUID?, grade: Grade, type: InspectionType, performedOn: LocalDate?, reportId: UUID?,
                    source: String?, recordedBy: UUID?, correctionOf: UUID?): UUID {
        val id = UuidV7.next()
        jdbc.update("""
                INSERT INTO fac.grade_history(id, building_id, grade, inspection_type, performed_on, report_id,
                                              performer, source, recorded_by, correction_of, note)
                VALUES (?, ?, ?, ?, ?, ?, 'ATOM', ?, ?, ?, ?)""".trimIndent(),
            id, buildingId, grade.name, type.name, Date.valueOf(performedOn), reportId, source, recordedBy,
            correctionOf, if (correctionOf == null) null else "RPT 정정본 발행")
        return id
    }

    /** 같은 보고서 · 동의 가장 최근 등급 행(정정 체인의 끝) */
    fun latestGradeRowOfReport(reportId: UUID?, buildingId: UUID?): Optional<UUID> =
        jdbc.queryForList("""
                SELECT id FROM fac.grade_history WHERE report_id = ? AND building_id = ?
                 ORDER BY recorded_at DESC, id DESC LIMIT 1""".trimIndent(), UUID::class.java, reportId, buildingId)
            .stream().findFirst()

    fun grades(buildingId: UUID?): List<GradeRow> =
        jdbc.query("""
                SELECT * FROM fac.grade_history WHERE building_id = ?
                 ORDER BY performed_on DESC, recorded_at DESC, id DESC""".trimIndent(), RowMapper { rs, _ ->
            GradeRow(
                rs.getObject("id", UUID::class.java), rs.getObject("building_id", UUID::class.java), rs.getString("grade"),
                rs.getString("inspection_type"), rs.getDate("performed_on").toLocalDate(),
                rs.getObject("report_id", UUID::class.java), rs.getString("performer"), rs.getString("source"),
                rs.getObject("correction_of", UUID::class.java), rs.getObject("recorded_by", UUID::class.java))
        }, buildingId)

    /** 정정된(다른 행의 correction_of 로 참조된) 원본은 제외한 최신 등급 */
    fun latestGrade(buildingId: UUID?): Optional<Grade> =
        jdbc.queryForList("""
                SELECT g.grade FROM fac.grade_history g
                 WHERE g.building_id = ?
                   AND NOT EXISTS (SELECT 1 FROM fac.grade_history c WHERE c.correction_of = g.id)
                 ORDER BY g.performed_on DESC, g.recorded_at DESC, g.id DESC LIMIT 1""".trimIndent(),
            String::class.java, buildingId)
            .stream().findFirst().map { Grade.valueOf(it) }

    fun lastPerformed(buildingId: UUID?): Map<InspectionType, LocalDate> {
        val m: MutableMap<InspectionType, LocalDate> = EnumMap(InspectionType::class.java)
        jdbc.query("""
                SELECT g.inspection_type, max(g.performed_on) AS last FROM fac.grade_history g
                 WHERE g.building_id = ?
                   AND NOT EXISTS (SELECT 1 FROM fac.grade_history c WHERE c.correction_of = g.id)
                 GROUP BY g.inspection_type""".trimIndent(), RowCallbackHandler { rs ->
            m[InspectionType.valueOf(rs.getString(1))] = rs.getDate(2).toLocalDate()
        }, buildingId)
        return m
    }

    // ------------------------------------------------------------ 분류
    fun currentClassification(buildingId: UUID?): Optional<Classification> =
        jdbc.query("""
                SELECT sitbeop_class, bma_target FROM fac.legal_classification
                 WHERE building_id = ? AND is_current""".trimIndent(),
            RowMapper { rs, _ ->
                Classification(if (rs.getString(1) == null) SitbeopClass.NONE
                else SitbeopClass.valueOf(rs.getString(1)), rs.getBoolean(2))
            }, buildingId)
            .stream().findFirst()

    fun confirmClassification(buildingId: UUID?, cls: SitbeopClass, bma: Boolean, ruleIds: List<UUID>?,
                              evidence: Map<String, Any?>?, by: UUID?): UUID {
        jdbc.update("UPDATE fac.legal_classification SET is_current = false WHERE building_id = ? AND is_current",
            buildingId)
        val id = UuidV7.next()
        jdbc.update("""
                INSERT INTO fac.legal_classification(id, building_id, sitbeop_class, bma_target, rule_ids, evidence,
                                                     confirmed_by)
                VALUES (?, ?, ?, ?, ?::uuid[], ?::jsonb, ?)""".trimIndent(),
            id, buildingId, cls.name, bma, toPgArray(ruleIds), json(evidence), by)
        return id
    }

    // ------------------------------------------------------------ 규칙 (RuleSource)
    override fun findEffective(lawCode: String, facilityClass: String, grade: Grade?, type: InspectionType,
                               asOf: LocalDate): Optional<CycleRule> =
        jdbc.query("""
                SELECT * FROM fac.inspection_cycle_rule
                 WHERE law_code = ? AND facility_class = ? AND inspection_type = ?
                   AND retired_at IS NULL
                   AND grade IS NOT DISTINCT FROM CAST(? AS char(1))
                   AND effective_from <= ? AND (effective_to IS NULL OR effective_to > ?)
                 ORDER BY effective_from DESC LIMIT 1""".trimIndent(), RowMapper { rs, _ -> rule(rs) },
            lawCode, facilityClass, type.name, grade?.name, Date.valueOf(asOf),
            Date.valueOf(asOf)).stream().findFirst()

    private fun rule(rs: ResultSet): CycleRule {
        val subs = rs.getArray("substitutes")
        val substitutes: List<InspectionType> = if (subs == null) listOf()
        else (subs.array as Array<*>).map { o -> InspectionType.valueOf(o!!.toString()) }
        val to = rs.getDate("effective_to")
        val fdm = rs.getObject("first_due_months")
        val g = rs.getString("grade")
        return CycleRule(rs.getObject("id", UUID::class.java), rs.getString("rule_code"), rs.getString("law_code"),
            rs.getString("facility_class"), if (g == null) null else Grade.valueOf(g.trimJava()),
            InspectionType.valueOf(rs.getString("inspection_type")), rs.getInt("cycle_months"),
            rs.getString("first_due_basis"), if (fdm == null) null else (fdm as Number).toInt(), substitutes,
            rs.getDate("effective_from").toLocalDate(), to?.toLocalDate(),
            rs.getString("legal_reference"), rs.getBoolean("basis_month_end"), rs.getInt("due_offset_days"),
            rs.getBoolean("verified"), rs.getString("source_url"))
    }

    fun activeDues(buildingId: UUID?): List<DueRow> =
        jdbc.query("SELECT * FROM fac.inspection_due WHERE building_id = ? AND " + ACTIVE
            + " ORDER BY due_date", RowMapper { rs, _ -> due(rs) }, buildingId)

    /**
     * 진행 중 도래가 폐기된 규칙(retired_at, V0075 원문 대조로 대체)을 가리키는 시설물 — 다시 계산할 대상.
     * 삭제 · 병합 · 해체 시설물은 뺀다. 시설물 id 순, 최대 limit 건.
     */
    fun buildingsOnRetiredRules(limit: Int): List<UUID> =
        jdbc.queryForList("""
                SELECT DISTINCT d.building_id FROM fac.inspection_due d
                  JOIN fac.inspection_cycle_rule r ON r.id = d.rule_id
                  JOIN fac.building b ON b.id = d.building_id
                 WHERE r.retired_at IS NOT NULL AND d.status NOT IN ('DONE','LOST','CANCELLED')
                   AND b.deleted_at IS NULL AND b.status NOT IN ('MERGED','DEMOLISHED')
                 ORDER BY d.building_id LIMIT ?""".trimIndent(), UUID::class.java, limit)

    fun allActiveDues(): List<DueRow> =
        jdbc.query("SELECT * FROM fac.inspection_due WHERE " + ACTIVE
            + " AND status NOT IN ('CONTRACTED') ORDER BY due_date", RowMapper { rs, _ -> due(rs) })

    /** 활성 도래(종료 · 계약 제외 안 함) — dueBefore 이전(포함) 도래만, 삭제 · 병합된 시설물 제외. 도래일 오름차순 */
    fun dueList(dueBefore: LocalDate?, limit: Int): List<DueListRow> =
        jdbc.query("""
                SELECT d.id, d.building_id, b.name, b.dong_name, b.road_address, d.inspection_type, d.base_date,
                       d.due_date, d.status
                  FROM fac.inspection_due d JOIN fac.building b ON b.id = d.building_id
                 WHERE d.status NOT IN ('DONE','LOST','CANCELLED') AND b.deleted_at IS NULL
                   AND b.status NOT IN ('MERGED','DEMOLISHED')
                   AND (CAST(? AS date) IS NULL OR d.due_date <= CAST(? AS date))
                 ORDER BY d.due_date, b.name, d.id LIMIT ?""".trimIndent(), RowMapper { rs, _ ->
            val base = rs.getDate("base_date")
            DueListRow(rs.getObject("id", UUID::class.java), rs.getObject("building_id", UUID::class.java),
                rs.getString("name"), rs.getString("dong_name"), rs.getString("road_address"),
                rs.getString("inspection_type"), base?.toLocalDate(),
                rs.getDate("due_date").toLocalDate(), rs.getString("status"))
        }, if (dueBefore == null) null else Date.valueOf(dueBefore), if (dueBefore == null) null else Date.valueOf(dueBefore),
            limit)

    fun closeDue(dueId: UUID?, status: DueStatus) {
        jdbc.update("UPDATE fac.inspection_due SET status = ?, updated_at = now(), version = version + 1 WHERE id = ?",
            status.name, dueId)
    }

    fun insertDue(buildingId: UUID?, type: InspectionType, base: LocalDate?, due: LocalDate?, ruleId: UUID?,
                  trace: Map<String, Any?>?): UUID {
        val id = UuidV7.next()
        jdbc.update("""
                INSERT INTO fac.inspection_due(id, building_id, inspection_type, base_date, due_date, rule_id, calc_trace)
                VALUES (?, ?, ?, ?, ?, ?, ?::jsonb)""".trimIndent(),
            id, buildingId, type.name, if (base == null) null else Date.valueOf(base), Date.valueOf(due), ruleId,
            json(trace))
        return id
    }

    fun advanceDue(dueId: UUID?, status: DueStatus, threshold: Int) {
        jdbc.update("""
                UPDATE fac.inspection_due SET status = ?, last_notified_threshold = ?, updated_at = now(),
                       version = version + 1 WHERE id = ?""".trimIndent(), status.name, threshold, dueId)
    }

    /** BR-FAC-008: 멱등키 INSERT … ON CONFLICT DO NOTHING → 1행이면 최초 */
    fun insertNotificationIfAbsent(key: String?, dueId: UUID?, threshold: Int): Boolean =
        jdbc.update("""
                INSERT INTO fac.due_notification(idempotency_key, due_id, threshold_days) VALUES (?, ?, ?)
                ON CONFLICT (idempotency_key) DO NOTHING""".trimIndent(), key, dueId, threshold) == 1

    private fun due(rs: ResultSet): DueRow {
        val base = rs.getDate("base_date")
        return DueRow(rs.getObject("id", UUID::class.java), rs.getObject("building_id", UUID::class.java),
            rs.getString("inspection_type"), base?.toLocalDate(),
            rs.getDate("due_date").toLocalDate(), rs.getObject("rule_id", UUID::class.java), rs.getString("status"),
            rs.getString("calc_trace"))
    }

    private fun json(o: Any?): String {
        try {
            return om.writeValueAsString(o)
        } catch (e: Exception) {
            throw IllegalArgumentException(e)
        }
    }

    private companion object {
        // ------------------------------------------------------------ 도래
        const val ACTIVE = "status NOT IN ('DONE','LOST','CANCELLED')"

        fun toPgArray(ids: List<UUID>?): String {
            val s = mutableListOf<String>()
            (ids ?: listOf()).forEach { u -> s.add(u.toString()) }
            return "{" + s.joinToString(",") + "}"
        }
    }
}
