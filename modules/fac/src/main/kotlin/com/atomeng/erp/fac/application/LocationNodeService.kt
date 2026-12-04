package com.atomeng.erp.fac.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.fac.adapter.out.persistence.BuildingRepository
import com.atomeng.erp.fac.adapter.out.persistence.NodeJdbc
import com.atomeng.erp.fac.adapter.out.persistence.NodeJdbc.NewNode
import com.atomeng.erp.fac.adapter.out.persistence.NodeJdbc.Node
import com.atomeng.common.core.text.isBlankJava
import com.atomeng.erp.fac.domain.location.MemberCode
import com.atomeng.erp.fac.domain.location.MemberCode.MemberType
import java.util.EnumSet
import java.util.UUID
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 위치 계층 site→building→floor→zone→member (02-IMPL Step 7, FR-FAC-005·006, BR-FAC-010).
 * 경로는 ltree: b_{building}.f_{층}.z_{구역}.m_{부재코드}
 */
@Service
class LocationNodeService(
    private val nodes: NodeJdbc,
    private val buildings: BuildingRepository,
    private val audit: AuditLog,
    private val actor: CurrentActor,
) {

    /**
     * 그리드 템플릿 (설계 B7.3). 층마다 FLOOR(없으면 생성) → ZONE 1개(전체 그리드, 3×3 베이 분할은 후속) →
     * 교차점 COL, 인접 교차점 사이 GIR(X·Y 방향), 베이마다 SLAB.
     */
    @JvmRecord
    data class GridTemplate(
        val floorFrom: Int,
        val floorTo: Int,
        val xGrid: List<String>?,
        val yGrid: List<String>?,
        val memberTypes: Set<MemberType>?,
    )

    @JvmRecord
    data class NodeCommand(
        val parentId: UUID?,
        val nodeType: String?,
        val memberType: MemberType?,
        val floorLevel: Short?,
        val code: String?,
        val name: String?,
        val gridRef: String?,
    )

    @Transactional(readOnly = true)
    fun tree(buildingId: UUID, depth: Int?): List<Node> {
        ensureBuilding(buildingId)
        return nodes.tree(buildingId, depth)
    }

    /** 건축물대장 층수로 FLOOR 노드 생성 (등록 시, 02-IMPL Step 4) */
    @Transactional
    fun createFloors(buildingId: UUID?, floorsBelow: Short?, floorsAbove: Short?): Int {
        val rows = mutableListOf<NewNode>()
        val below = floorsBelow?.toInt() ?: 0
        val above = floorsAbove?.toInt() ?: 0
        var order = 0
        for (lvl in -below..above) {
            if (lvl == 0 || nodes.findFloor(buildingId, lvl).isPresent) {
                continue
            }
            rows.add(floorRow(buildingId, lvl, order++))
        }
        return if (rows.isEmpty()) 0 else nodes.insertAll(rows, actor.actorIdOrSystem())
    }

    @Transactional
    fun generate(buildingId: UUID, t: GridTemplate): Int {
        ensureBuilding(buildingId)
        if (t.xGrid == null || t.xGrid.size < 2 || t.yGrid == null || t.yGrid.size < 2) {
            throw DomainException(NODE_INVALID, "X·Y 그리드는 각각 2개 이상")
        }
        val types: Set<MemberType> = if (t.memberTypes == null || t.memberTypes.isEmpty())
            EnumSet.of(MemberType.COL, MemberType.GIR, MemberType.SLAB) else t.memberTypes
        val by = actor.actorIdOrSystem()
        val rows = mutableListOf<NewNode>()
        val lo = Math.min(t.floorFrom, t.floorTo)
        val hi = Math.max(t.floorFrom, t.floorTo)
        checkGenerateBounds(lo, hi, t.xGrid.size, t.yGrid.size)
        for (lvl in lo..hi) {
            if (lvl == 0) {
                continue
            }
            val floorId: UUID?
            val floorPath: String?
            val floor = nodes.findFloor(buildingId, lvl)
            if (floor.isPresent) {
                floorId = floor.get().id
                floorPath = floor.get().path
            } else {
                val f = floorRow(buildingId, lvl, lvl)
                rows.add(f)
                floorId = f.id
                floorPath = f.path
            }
            val fl = MemberCode.floor(lvl)
            val zoneCode = "$fl-Z1"
            val zonePath = "$floorPath.z_1"
            val zone = NewNode.of(buildingId, floorId, "ZONE", null, zoneCode,
                "%s %s~%s / %s~%s".format(fl, first(t.xGrid), last(t.xGrid), first(t.yGrid),
                    last(t.yGrid)), lvl.toShort(), null, zonePath, 0)
            rows.add(zone)
            var order = 0
            val xs = t.xGrid
            val ys = t.yGrid
            for (i in xs.indices) {
                for (j in ys.indices) {
                    val x = xs[i]
                    val y = ys[j]
                    if (types.contains(MemberType.COL)) {
                        rows.add(member(buildingId, zone, MemberType.COL, MemberCode.column(lvl, x, y), x + y, lvl, order++))
                    }
                    if (types.contains(MemberType.GIR) && i + 1 < xs.size) {
                        rows.add(member(buildingId, zone, MemberType.GIR,
                            MemberCode.girder(lvl, x, y, xs[i + 1], y), x + y + "-" + xs[i + 1] + y, lvl, order++))
                    }
                    if (types.contains(MemberType.GIR) && j + 1 < ys.size) {
                        rows.add(member(buildingId, zone, MemberType.GIR,
                            MemberCode.girder(lvl, x, y, x, ys[j + 1]), x + y + "-" + x + ys[j + 1], lvl, order++))
                    }
                    if (types.contains(MemberType.SLAB) && i + 1 < xs.size && j + 1 < ys.size) {
                        rows.add(member(buildingId, zone, MemberType.SLAB,
                            MemberCode.slab(lvl, x, y, xs[i + 1], ys[j + 1]),
                            x + y + "-" + xs[i + 1] + ys[j + 1], lvl, order++))
                    }
                }
            }
        }
        val n = nodes.insertAll(rows, by)
        audit.append("FAC", AuditLog.Action.CREATE, "LocationNodeTemplate", buildingId, null,
            java.util.Map.of("rows", n, "floors", "$lo..$hi", "x", t.xGrid, "y", t.yGrid))
        return n
    }

    @Transactional
    fun create(buildingId: UUID, c: NodeCommand): Node {
        ensureBuilding(buildingId)
        val by = actor.actorIdOrSystem()
        val row: NewNode = when (c.nodeType!!) {
            "FLOOR" -> {
                if (c.floorLevel == null) {
                    throw DomainException(NODE_INVALID, "FLOOR 는 floorLevel 필요")
                }
                floorRow(buildingId, c.floorLevel.toInt(), c.floorLevel.toInt())
            }
            "ZONE", "MEMBER" -> {
                val parent = parentOf(buildingId, c.parentId)
                val zone = "ZONE" == c.nodeType
                if (zone && "FLOOR" != parent.nodeType
                    || !zone && !java.util.Set.of("FLOOR", "ZONE").contains(parent.nodeType)) {
                    throw DomainException(NODE_INVALID, c.nodeType + " 의 부모로 " + parent.nodeType + " 불가")
                }
                if (c.code == null || c.code.isBlankJava()) {
                    throw DomainException(NODE_INVALID, "code 필요")
                }
                val path = parent.path + "." + MemberCode.label(if (zone) "z" else "m", c.code)
                NewNode.of(buildingId, parent.id, c.nodeType,
                    if (zone) null else (c.memberType ?: MemberType.ETC).name, c.code,
                    c.name, parent.floorLevel, c.gridRef, path, 0)
            }
            else -> throw DomainException(NODE_INVALID, "nodeType: FLOOR|ZONE|MEMBER")
        }
        nodes.insertAll(listOf(row), by)
        return nodes.find(row.id).orElseThrow()
    }

    /** 서브트리 이동 (부모 변경) */
    @Transactional
    fun move(buildingId: UUID, nodeId: UUID, newParentId: UUID?): Node {
        val n = nodeOf(buildingId, nodeId)
        val p = parentOf(buildingId, newParentId)
        if (p.path!! == n.path || p.path.startsWith(n.path + ".")) {
            throw DomainException(NODE_INVALID, "자기 하위로 이동할 수 없습니다")
        }
        nodes.moveSubtree(nodeId, p.id, n.path, p.path, actor.actorIdOrSystem())
        return nodes.find(nodeId).orElseThrow()
    }

    /**
     * 논리삭제 (BR-FAC-010, TC-FAC-008). 결함 참조가 있으면 대체 member(replacedById) 필수 → 없으면 422 FAC-422-002.
     * 대체 지정 시 결함 참조 읽기 모델을 대체 노드로 옮긴다(FLD 는 fac 이벤트로 스스로 재매핑 — 후속).
     */
    @Transactional
    fun delete(buildingId: UUID, nodeId: UUID, replacedById: UUID?) {
        val n = nodeOf(buildingId, nodeId)
        if (nodes.activeChildren(nodeId) > 0) {
            throw DomainException(NODE_INVALID, "하위 노드가 있는 노드는 삭제할 수 없습니다")
        }
        val refs = nodes.defectRefs(nodeId)
        if (refs > 0 && replacedById == null) {
            throw DomainException(REPLACEMENT_REQUIRED,
                "결함 %d건이 참조하는 부재입니다. 대체 부재(replacedById)를 지정하세요".format(refs))
                .with("defectRefs", refs)
        }
        if (replacedById != null) {
            val r = nodeOf(buildingId, replacedById)
            if (r.id!! == nodeId) {
                throw DomainException(NODE_INVALID, "자기 자신으로 대체할 수 없습니다")
            }
            nodes.moveDefectRefs(nodeId, r.id)
        }
        nodes.softDelete(nodeId, replacedById, actor.actorIdOrSystem())
        audit.append("FAC", AuditLog.Action.DELETE, "LocationNode", nodeId,
            java.util.Map.of("code", n.code, "path", n.path),
            if (replacedById == null) null else java.util.Map.of("replacedById", replacedById.toString(), "defectRefs", refs))
    }

    private fun ensureBuilding(buildingId: UUID) {
        if (!buildings.existsById(buildingId)) {
            throw DomainException(BuildingService.NOT_FOUND, "시설물 없음: $buildingId")
        }
    }

    private fun nodeOf(buildingId: UUID, nodeId: UUID): Node =
        nodes.find(nodeId).filter { n -> n.buildingId!! == buildingId && !n.deleted }
            .orElseThrow { DomainException(NODE_NOT_FOUND, "위치 노드 없음: $nodeId") }

    private fun parentOf(buildingId: UUID, parentId: UUID?): Node {
        if (parentId == null) {
            throw DomainException(NODE_INVALID, "parentId 필요")
        }
        return nodeOf(buildingId, parentId)
    }

    companion object {
        const val REPLACEMENT_REQUIRED: String = "FAC-422-002"
        const val NODE_NOT_FOUND: String = "FAC-404-002"
        const val NODE_INVALID: String = "FAC-422-003"

        /** 그리드 생성 층 범위 (SEC-FAC-001: floorTo=Integer.MAX_VALUE 이면 lvl++ 오버플로로 무한 루프 · OOM) */
        const val MIN_FLOOR: Int = -20
        const val MAX_FLOOR: Int = 300

        /** 한 번의 generate 로 만드는 노드 수 상한 */
        const val MAX_GENERATED_NODES: Long = 200_000

        @JvmStatic
        fun checkGenerateBounds(lo: Int, hi: Int, xCount: Int, yCount: Int) {
            if (lo < MIN_FLOOR || hi > MAX_FLOOR) {
                throw DomainException(NODE_INVALID, "층 범위는 %d ~ %d: %d ~ %d".format(MIN_FLOOR, MAX_FLOOR, lo, hi))
            }
            val floors = hi.toLong() - lo + 1
            val x = xCount.toLong()
            val y = yCount.toLong()
            val perFloor = 2 + x * y + x * (y - 1) + y * (x - 1) + (x - 1) * (y - 1)
            if (floors * perFloor > MAX_GENERATED_NODES) {
                throw DomainException(NODE_INVALID, "한 번에 만들 노드가 너무 많습니다(상한 %d): 층 %d × 그리드 %d×%d"
                    .format(MAX_GENERATED_NODES, floors, xCount, yCount))
            }
        }

        private fun floorRow(buildingId: UUID?, lvl: Int, order: Int): NewNode =
            NewNode.of(buildingId, null, "FLOOR", null, MemberCode.floor(lvl), MemberCode.floor(lvl), lvl.toShort(),
                null, MemberCode.buildingLabel(buildingId!!) + "." + MemberCode.floorLabel(lvl), order)

        private fun member(buildingId: UUID?, zone: NewNode, type: MemberType, code: String, grid: String, lvl: Int,
                           order: Int): NewNode =
            NewNode.of(buildingId, zone.id, "MEMBER", type.name, code, null, lvl.toShort(), grid,
                zone.path + "." + MemberCode.label("m", code), order)

        private fun first(l: List<String>): String = l[0]

        private fun last(l: List<String>): String = l[l.size - 1]
    }
}
