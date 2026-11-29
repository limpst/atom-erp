package com.atomeng.erp.fac.adapter.out.persistence

import com.atomeng.common.core.UuidV7
import java.sql.ResultSet
import java.util.Optional
import java.util.UUID
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.ParameterizedPreparedStatementSetter
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Repository

/** fac.location_node (ltree) JDBC 저장소 — 트리 1쿼리 조회, 배치 삽입, 서브트리 이동 */
@Repository
class NodeJdbc(private val jdbc: JdbcTemplate) {

    @JvmRecord
    data class Node(
        val id: UUID?,
        val buildingId: UUID?,
        val parentId: UUID?,
        val nodeType: String?,
        val memberType: String?,
        val code: String?,
        val name: String?,
        val floorLevel: Short?,
        val gridRef: String?,
        val path: String?,
        val depth: Int,
        val sortOrder: Int,
        val replacedById: UUID?,
        val deleted: Boolean,
    )

    @JvmRecord
    data class NewNode(
        val id: UUID?,
        val buildingId: UUID?,
        val parentId: UUID?,
        val nodeType: String?,
        val memberType: String?,
        val code: String?,
        val name: String?,
        val floorLevel: Short?,
        val gridRef: String?,
        val path: String?,
        val sortOrder: Int,
    ) {
        companion object {
            @JvmStatic
            fun of(buildingId: UUID?, parentId: UUID?, nodeType: String?, memberType: String?, code: String?,
                   name: String?, floorLevel: Short?, gridRef: String?, path: String?, sortOrder: Int): NewNode =
                NewNode(UuidV7.next(), buildingId, parentId, nodeType, memberType, code, name, floorLevel,
                    gridRef, path, sortOrder)
        }
    }

    fun tree(buildingId: UUID?, maxDepth: Int?): List<Node> =
        jdbc.query("SELECT " + COLS + " FROM fac.location_node WHERE building_id = ? AND deleted_at IS NULL"
            + (if (maxDepth == null) "" else " AND nlevel(path) <= " + (maxDepth + 1))
            + " ORDER BY floor_level NULLS LAST, path, sort_order", RowMapper { rs, _ -> map(rs) }, buildingId)

    fun find(id: UUID?): Optional<Node> =
        jdbc.query("SELECT " + COLS + " FROM fac.location_node WHERE id = ?", RowMapper { rs, _ -> map(rs) }, id)
            .stream().findFirst()

    fun findFloor(buildingId: UUID?, level: Int): Optional<Node> =
        jdbc.query("SELECT " + COLS + " FROM fac.location_node WHERE building_id = ? AND node_type = 'FLOOR' "
            + "AND floor_level = ? AND deleted_at IS NULL", RowMapper { rs, _ -> map(rs) }, buildingId, level)
            .stream().findFirst()

    fun insertAll(rows: List<NewNode>, actor: UUID?): Int {
        val r = jdbc.batchUpdate("""
                INSERT INTO fac.location_node(id, building_id, parent_id, node_type, member_type, code, name, floor_level,
                                              grid_ref, path, sort_order, created_by, updated_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?::public.ltree, ?, ?, ?)""".trimIndent(), rows, 500,
            ParameterizedPreparedStatementSetter<NewNode> { ps, n ->
                ps.setObject(1, n.id)
                ps.setObject(2, n.buildingId)
                ps.setObject(3, n.parentId)
                ps.setString(4, n.nodeType)
                ps.setString(5, n.memberType)
                ps.setString(6, n.code)
                ps.setString(7, n.name)
                ps.setObject(8, n.floorLevel)
                ps.setString(9, n.gridRef)
                ps.setString(10, n.path)
                ps.setInt(11, n.sortOrder)
                ps.setObject(12, actor)
                ps.setObject(13, actor)
            })
        var total = 0
        for (batch in r) {
            total += batch.size
        }
        return total
    }

    fun activeChildren(nodeId: UUID?): Int =
        jdbc.queryForObject("SELECT count(*) FROM fac.location_node WHERE parent_id = ? AND deleted_at IS NULL",
            Int::class.javaObjectType, nodeId)!!

    fun defectRefs(nodeId: UUID?): Int =
        jdbc.queryForObject("SELECT count(*) FROM fac.node_defect_ref WHERE node_id = ?", Int::class.javaObjectType,
            nodeId)!!

    /** 결함 참조 읽기 모델 갱신 (fld 이벤트) */
    fun upsertDefectRef(nodeId: UUID?, defectId: UUID?) {
        jdbc.update("""
                INSERT INTO fac.node_defect_ref(node_id, defect_id) VALUES (?, ?)
                ON CONFLICT (node_id, defect_id) DO UPDATE SET updated_at = now()""".trimIndent(), nodeId, defectId)
    }

    fun moveDefectRefs(fromNode: UUID?, toNode: UUID?) {
        jdbc.update("""
                INSERT INTO fac.node_defect_ref(node_id, defect_id)
                SELECT ?, defect_id FROM fac.node_defect_ref WHERE node_id = ? ON CONFLICT DO NOTHING""".trimIndent(),
            toNode, fromNode)
        jdbc.update("DELETE FROM fac.node_defect_ref WHERE node_id = ?", fromNode)
    }

    fun softDelete(nodeId: UUID?, replacedById: UUID?, actor: UUID?) {
        jdbc.update("""
                UPDATE fac.location_node SET deleted_at = now(), replaced_by_id = ?, updated_at = now(), updated_by = ?,
                       version = version + 1 WHERE id = ?""".trimIndent(), replacedById, actor, nodeId)
    }

    /** 서브트리 이동: 새 부모 경로 || 기존 경로의 자기 라벨 이후 */
    fun moveSubtree(nodeId: UUID?, newParentId: UUID?, oldPath: String?, newParentPath: String?, actor: UUID?): Int {
        val n = jdbc.update("""
                UPDATE fac.location_node
                   SET path = ?::public.ltree || subpath(path, nlevel(?::public.ltree) - 1),
                       updated_at = now(), updated_by = ?, version = version + 1
                 WHERE path <@ ?::public.ltree AND building_id = (SELECT building_id FROM fac.location_node WHERE id = ?)""".trimIndent(),
            newParentPath, oldPath, actor, oldPath, nodeId)
        jdbc.update("UPDATE fac.location_node SET parent_id = ? WHERE id = ?", newParentId, nodeId)
        return n
    }

    // --------------------------------------------------------------- 병합 (Step 5)
    /** source 노드를 target 으로: 코드 충돌 시 "-M1" 접미사, 경로 루트 라벨 교체 */
    fun reparentForMerge(sourceId: UUID?, targetId: UUID?, targetLabel: String?, actor: UUID?): Int {
        jdbc.update("""
                UPDATE fac.location_node s
                   SET code = s.code || '-M1',
                       path = subpath(s.path, 0, nlevel(s.path) - 1)
                              || text2ltree(ltree2text(subpath(s.path, nlevel(s.path) - 1)) || '_m1')
                 WHERE s.building_id = ? AND s.deleted_at IS NULL
                   AND EXISTS (SELECT 1 FROM fac.location_node t
                                WHERE t.building_id = ? AND t.code = s.code AND t.deleted_at IS NULL)""".trimIndent(),
            sourceId, targetId)
        return jdbc.update("""
                UPDATE fac.location_node
                   SET building_id = ?, path = text2ltree(?) || subpath(path, 1),
                       updated_at = now(), updated_by = ?, version = version + 1
                 WHERE building_id = ?""".trimIndent(), targetId, targetLabel, actor, sourceId)
    }

    private fun map(rs: ResultSet): Node {
        val fl = rs.getObject("floor_level")
        return Node(rs.getObject("id", UUID::class.java), rs.getObject("building_id", UUID::class.java),
            rs.getObject("parent_id", UUID::class.java), rs.getString("node_type"), rs.getString("member_type"),
            rs.getString("code"), rs.getString("name"), if (fl == null) null else (fl as Number).toShort(),
            rs.getString("grid_ref"), rs.getString("path"), rs.getInt("depth"), rs.getInt("sort_order"),
            rs.getObject("replaced_by_id", UUID::class.java), rs.getTimestamp("deleted_at") != null)
    }

    private companion object {
        const val COLS = "id, building_id, parent_id, node_type, member_type, code, name, floor_level, " +
            "grid_ref, path::text AS path, nlevel(path) AS depth, sort_order, replaced_by_id, deleted_at"
    }
}
