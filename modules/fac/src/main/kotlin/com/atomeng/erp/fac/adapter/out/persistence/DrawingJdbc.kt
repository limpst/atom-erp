package com.atomeng.erp.fac.adapter.out.persistence

import com.atomeng.erp.fac.api.FacDrawingQuery.DrawingSheet
import java.sql.ResultSet
import java.sql.Timestamp
import java.time.Instant
import java.util.Optional
import java.util.UUID
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Repository

/**
 * 도면 시트(fac.drawing) · 판(fac.drawing_version) JDBC 저장소 (V0005 표 + V0058 열). 판은 지우지 않는다(BR-FAC-009) —
 * 새 판을 넣으면 이전 판의 is_current 만 내린다.
 */
@Repository
class DrawingJdbc(private val jdbc: JdbcTemplate) {

    /** 판 1행 */
    @JvmRecord
    data class VersionRow(
        val id: UUID,
        val drawingId: UUID,
        val versionNo: Int,
        val objectKey: String,
        val sha256: String,
        val mimeType: String?,
        val sizeBytes: Long?,
        val widthPx: Int?,
        val heightPx: Int?,
        val current: Boolean,
        val createdAt: Instant?,
    )

    fun sheet(id: UUID?): Optional<DrawingSheet> =
        jdbc.query("$SHEET WHERE d.id = ? AND d.deleted_at IS NULL", SHEET_ROW, id).stream().findFirst()

    fun sheetsOfBuilding(buildingId: UUID): List<DrawingSheet> =
        jdbc.query("$SHEET WHERE d.building_id = ? AND d.deleted_at IS NULL ORDER BY d.title, d.id", SHEET_ROW, buildingId)

    /** 같은 도면을 동시에 고치지 못하게 행 잠금 */
    fun lockDrawing(id: UUID) {
        jdbc.queryForList("SELECT id FROM fac.drawing WHERE id = ? FOR UPDATE", id)
    }

    fun insertDrawing(id: UUID, buildingId: UUID, floorNodeId: UUID?, kind: String, title: String, by: UUID) {
        jdbc.update(
            """
            INSERT INTO fac.drawing(id, building_id, floor_node_id, drawing_kind, title, created_by, updated_by)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            """.trimIndent(), id, buildingId, floorNodeId, kind, title, by, by,
        )
    }

    fun versions(drawingId: UUID): List<VersionRow> =
        jdbc.query("SELECT * FROM fac.drawing_version WHERE drawing_id = ? ORDER BY version_no DESC", VERSION_ROW, drawingId)

    fun version(drawingId: UUID, versionNo: Int?): Optional<VersionRow> =
        if (versionNo == null) {
            jdbc.query("SELECT * FROM fac.drawing_version WHERE drawing_id = ? AND is_current", VERSION_ROW, drawingId)
                .stream().findFirst()
        } else {
            jdbc.query("SELECT * FROM fac.drawing_version WHERE drawing_id = ? AND version_no = ?", VERSION_ROW,
                drawingId, versionNo).stream().findFirst()
        }

    fun versionBySha(drawingId: UUID, sha256: String): Optional<VersionRow> =
        jdbc.query("SELECT * FROM fac.drawing_version WHERE drawing_id = ? AND sha256 = ?", VERSION_ROW, drawingId, sha256)
            .stream().findFirst()

    fun nextVersionNo(drawingId: UUID): Int =
        jdbc.queryForObject("SELECT coalesce(max(version_no), 0) + 1 FROM fac.drawing_version WHERE drawing_id = ?",
            Int::class.javaObjectType, drawingId)!!

    /** 새 판을 현재 판으로(단일 이미지 모드: tile_status DONE · tile_prefix NULL) */
    fun insertCurrentVersion(
        id: UUID, drawingId: UUID, versionNo: Int, objectKey: String, sha256: String, mime: String, size: Long,
        width: Int, height: Int, by: UUID, now: Instant,
    ) {
        jdbc.update("UPDATE fac.drawing_version SET is_current = false WHERE drawing_id = ? AND is_current", drawingId)
        jdbc.update(
            """
            INSERT INTO fac.drawing_version(id, drawing_id, version_no, object_key, sha256, tile_status, width_px, height_px,
                                            mime_type, size_bytes, is_current, created_at, created_by)
            VALUES (?, ?, ?, ?, ?, 'DONE', ?, ?, ?, ?, true, ?, ?)
            """.trimIndent(), id, drawingId, versionNo, objectKey, sha256, width, height, mime, size,
            Timestamp.from(now), by,
        )
        jdbc.update("UPDATE fac.drawing SET updated_at = ?, updated_by = ?, version = version + 1 WHERE id = ?",
            Timestamp.from(now), by, drawingId)
    }

    companion object {
        private const val SHEET = """
            SELECT d.id, d.building_id, d.floor_node_id, d.drawing_kind, d.title,
                   v.id AS version_id, v.version_no, v.width_px, v.height_px, v.mime_type, v.sha256, v.size_bytes, v.tile_prefix
              FROM fac.drawing d LEFT JOIN fac.drawing_version v ON v.drawing_id = d.id AND v.is_current"""

        private fun int(rs: ResultSet, col: String): Int? {
            val v = rs.getInt(col)
            return if (rs.wasNull()) null else v
        }

        private fun long(rs: ResultSet, col: String): Long? {
            val v = rs.getLong(col)
            return if (rs.wasNull()) null else v
        }

        private val SHEET_ROW = RowMapper { rs, _ ->
            DrawingSheet(
                rs.getObject("id", UUID::class.java), rs.getObject("building_id", UUID::class.java),
                rs.getObject("floor_node_id", UUID::class.java), rs.getString("drawing_kind"), rs.getString("title"),
                rs.getObject("version_id", UUID::class.java), int(rs, "version_no"), int(rs, "width_px"),
                int(rs, "height_px"), rs.getString("mime_type"), rs.getString("sha256")?.trim(), long(rs, "size_bytes"),
                rs.getString("tile_prefix") != null,
            )
        }

        private val VERSION_ROW = RowMapper { rs, _ ->
            VersionRow(
                rs.getObject("id", UUID::class.java), rs.getObject("drawing_id", UUID::class.java), rs.getInt("version_no"),
                rs.getString("object_key"), rs.getString("sha256").trim(), rs.getString("mime_type"), long(rs, "size_bytes"),
                int(rs, "width_px"), int(rs, "height_px"), rs.getBoolean("is_current"),
                rs.getTimestamp("created_at")?.toInstant(),
            )
        }
    }
}
