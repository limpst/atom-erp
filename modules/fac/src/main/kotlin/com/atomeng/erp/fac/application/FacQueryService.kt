package com.atomeng.erp.fac.application

import com.atomeng.erp.fac.api.FacQueryApi
import com.atomeng.erp.fac.api.FacQueryApi.BuildingSummary
import com.atomeng.erp.fac.api.FacQueryApi.GradeEntry
import com.atomeng.erp.fac.api.FacQueryApi.InspectionDue
import com.atomeng.erp.fac.api.FacQueryApi.LocationNode
import java.math.BigDecimal
import java.sql.ResultSet
import java.time.LocalDate
import java.util.Optional
import java.util.UUID
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/** [FacQueryApi] 구현 — 시설물 · 최신 등급 · 진행 중 점검 도래 읽기 전용 조회 */
@Service
internal class FacQueryService(private val jdbc: JdbcTemplate) : FacQueryApi {

    @Transactional(readOnly = true)
    override fun buildingsOwnedBy(clientId: UUID?): List<BuildingSummary> =
        jdbc.query(SUMMARY + """
                 WHERE s.owner_client_id = ? AND b.deleted_at IS NULL AND s.deleted_at IS NULL AND b.status <> 'MERGED'
                 ORDER BY b.name, b.dong_name, b.id""".trimIndent(), RowMapper { rs, _ -> summary(rs) }, clientId)

    @Transactional(readOnly = true)
    override fun building(buildingId: UUID?): Optional<BuildingSummary> =
        jdbc.query(SUMMARY + " WHERE b.id = ? AND b.deleted_at IS NULL", RowMapper { rs, _ -> summary(rs) }, buildingId)
            .stream().findFirst()

    @Transactional(readOnly = true)
    override fun gradeHistory(buildingId: UUID?): List<GradeEntry> =
        jdbc.query("""
                SELECT grade, inspection_type, performed_on, report_id, correction_of IS NOT NULL AS correction
                  FROM fac.grade_history WHERE building_id = ? ORDER BY performed_on DESC, recorded_at DESC""".trimIndent(),
            RowMapper { rs, _ ->
                GradeEntry(rs.getString("grade"), rs.getString("inspection_type"),
                    date(rs, "performed_on"), rs.getObject("report_id", UUID::class.java), rs.getBoolean("correction"))
            },
            buildingId)

    @Transactional(readOnly = true)
    override fun openDues(buildingId: UUID?): List<InspectionDue> =
        jdbc.query("""
                SELECT building_id, inspection_type, due_date, status FROM fac.inspection_due
                 WHERE building_id = ? AND status NOT IN ('DONE','LOST','CANCELLED')
                 ORDER BY due_date, inspection_type""".trimIndent(),
            RowMapper { rs, _ ->
                InspectionDue(rs.getObject("building_id", UUID::class.java), rs.getString("inspection_type"),
                    date(rs, "due_date"), rs.getString("status"))
            }, buildingId)

    @Transactional(readOnly = true)
    override fun locationNode(nodeId: UUID?): Optional<LocationNode> =
        jdbc.query("""
                WITH RECURSIVE up AS (
                    SELECT id, parent_id, node_type, code, 0 AS depth FROM fac.location_node WHERE id = ?
                    UNION ALL
                    SELECT p.id, p.parent_id, p.node_type, p.code, up.depth + 1
                      FROM fac.location_node p JOIN up ON p.id = up.parent_id WHERE up.depth < 20)
                SELECT n.id, n.building_id, n.parent_id, n.node_type, n.member_type, n.code, n.name, n.floor_level,
                       n.deleted_at IS NOT NULL AS deleted, n.replaced_by_id,
                       (SELECT code FROM up WHERE node_type = 'FLOOR' ORDER BY depth LIMIT 1) AS floor_code
                  FROM fac.location_node n WHERE n.id = ?""".trimIndent(),
            RowMapper { rs, _ ->
                LocationNode(rs.getObject("id", UUID::class.java), rs.getObject("building_id", UUID::class.java),
                    rs.getObject("parent_id", UUID::class.java), rs.getString("node_type"), rs.getString("member_type"),
                    rs.getString("code"), rs.getString("name"), intOrNull(rs, "floor_level"),
                    rs.getString("floor_code"), rs.getBoolean("deleted"), rs.getObject("replaced_by_id", UUID::class.java))
            },
            nodeId, nodeId).stream().findFirst()

    private companion object {
        val SUMMARY: String = """
                SELECT b.id, s.owner_client_id, b.name, b.dong_name, b.road_address, b.structure_nm, b.gross_floor_area,
                       b.floors_above, b.floors_below, b.approval_date, b.status, b.merged_into_id,
                       g.grade, g.performed_on
                  FROM fac.building b
                  JOIN fac.site s ON s.id = b.site_id
                  LEFT JOIN LATERAL (SELECT gh.grade, gh.performed_on FROM fac.grade_history gh
                                      WHERE gh.building_id = b.id
                                      ORDER BY gh.performed_on DESC, gh.recorded_at DESC LIMIT 1) g ON true
                """.trimIndent() + "\n"

        fun summary(rs: ResultSet): BuildingSummary =
            BuildingSummary(rs.getObject("id", UUID::class.java), rs.getObject("owner_client_id", UUID::class.java),
                rs.getString("name"), rs.getString("dong_name"), rs.getString("road_address"), rs.getString("structure_nm"),
                rs.getObject("gross_floor_area", BigDecimal::class.java), intOrNull(rs, "floors_above"),
                intOrNull(rs, "floors_below"), date(rs, "approval_date"), rs.getString("status"),
                rs.getObject("merged_into_id", UUID::class.java), rs.getString("grade"), date(rs, "performed_on"))

        fun intOrNull(rs: ResultSet, col: String): Int? {
            val v = rs.getInt(col)
            return if (rs.wasNull()) null else v
        }

        fun date(rs: ResultSet, col: String): LocalDate? = rs.getDate(col)?.toLocalDate()
    }
}
