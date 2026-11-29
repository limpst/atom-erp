package com.atomeng.erp.fac.adapter.`in`.web

import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.erp.fac.adapter.out.persistence.NodeJdbc
import com.atomeng.erp.fac.application.BuildingService
import com.atomeng.erp.fac.application.LocationNodeService
import com.atomeng.erp.fac.domain.location.MemberCode.MemberType
import jakarta.validation.Valid
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import java.util.LinkedHashMap
import java.util.UUID
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

/**
 * 위치 계층 API (설계 02 B4: GET/POST /buildings/{id}/nodes, POST /nodes:generate) + 건축물대장 조회.
 */
@RestController
@RequestMapping("/api/v1/fac")
internal class LocationNodeController(
    private val nodes: LocationNodeService,
    private val buildings: BuildingService,
) {

    @JvmRecord
    data class GenerateRequest(
        val floorFrom: Int,
        val floorTo: Int,
        @field:NotNull @field:Size(min = 2, max = 60)
        val xGrid: List<@Pattern(regexp = "^[A-Za-z]{1,2}\\d{1,3}$") String>?,
        @field:NotNull @field:Size(min = 2, max = 60)
        val yGrid: List<@Pattern(regexp = "^[A-Za-z]{1,2}\\d{1,3}$") String>?,
        val memberTypes: Set<MemberType>?,
    ) {
        /*
         * Kotlin 전환(2026-11-29): Java record 는 원소 제약(List<@Pattern String>)을 field 형에 남겨 Hibernate Validator 가
         * "xGrid[i].<list element>" 로 검사했다. Kotlin 은 field 형에 type-use 주석을 남기지 않고(accessor xGrid() 에만 남김),
         * HV 8 은 record accessor 를 getter 로 보지 않는다. 그래서 HV 가 읽는 getter(getxGrid → property "xGrid")에 같은 원소
         * 제약을 둔다. 검사 대상 · property 경로 · 메시지는 Java 원본과 같다. 직접 부르지 않는다.
         */
        @Suppress("FunctionName", "unused")
        fun getxGrid(): List<@Pattern(regexp = "^[A-Za-z]{1,2}\\d{1,3}$") String>? = xGrid

        @Suppress("FunctionName", "unused")
        fun getyGrid(): List<@Pattern(regexp = "^[A-Za-z]{1,2}\\d{1,3}$") String>? = yGrid
    }

    @JvmRecord
    data class NodeRequest(
        val parentId: UUID?,
        @field:NotNull @field:Pattern(regexp = "FLOOR|ZONE|MEMBER") val nodeType: String?,
        val memberType: MemberType?,
        val floorLevel: Short?,
        @field:Size(max = 60) val code: String?,
        @field:Size(max = 200) val name: String?,
        @field:Size(max = 40) val gridRef: String?,
    )

    @JvmRecord
    data class MoveRequest(@field:NotNull val newParentId: UUID?)

    /** 트리 응답 노드 */
    @JvmRecord
    data class TreeNode(
        val id: UUID?,
        val nodeType: String?,
        val memberType: String?,
        val code: String?,
        val name: String?,
        val floorLevel: Short?,
        val gridRef: String?,
        val path: String?,
        val children: MutableList<TreeNode>,
    )

    /** 등록 마법사 1~2단계: 주소 정규화 + 건축물대장 표제부 목록 (장애 시 failureReason → 수기 입력) */
    @GetMapping("/register-lookup")
    @RequirePermission("fac:building:create")
    fun lookup(@RequestParam address: String): BuildingService.LookupView = buildings.lookup(address)

    /** ltree 1쿼리 조회 → 트리 조립. depth=1 이면 층까지 */
    @GetMapping("/buildings/{id}/nodes")
    @RequirePermission("fac:node:read")
    fun tree(@PathVariable id: UUID, @RequestParam(required = false) depth: Int?): List<TreeNode> {
        val flat = nodes.tree(id, depth)
        val byId = LinkedHashMap<UUID?, TreeNode>()
        val roots = ArrayList<TreeNode>()
        for (n in flat) { // 1차: 노드 생성 (층 순서 → 경로 순서)
            byId[n.id] = TreeNode(n.id, n.nodeType, n.memberType, n.code, n.name, n.floorLevel,
                n.gridRef, n.path, ArrayList())
        }
        for (n in flat) { // 2차: 부모 연결 (이동된 노드도 안전)
            val t = byId[n.id]!!
            val parent = if (n.parentId == null) null else byId[n.parentId]
            if (parent == null) {
                roots.add(t)
            } else {
                parent.children.add(t)
            }
        }
        return roots
    }

    @PostMapping("/buildings/{id}/nodes")
    @ResponseStatus(HttpStatus.CREATED)
    @RequirePermission("fac:node:write")
    fun create(@PathVariable id: UUID, @Valid @RequestBody r: NodeRequest): NodeJdbc.Node =
        nodes.create(id, LocationNodeService.NodeCommand(r.parentId, r.nodeType, r.memberType,
            r.floorLevel, r.code, r.name, r.gridRef))

    @PostMapping("/buildings/{id}/nodes:generate")
    @ResponseStatus(HttpStatus.CREATED)
    @RequirePermission("fac:node:write")
    fun generate(@PathVariable id: UUID, @Valid @RequestBody r: GenerateRequest): Map<String, Int> {
        val n = nodes.generate(id, LocationNodeService.GridTemplate(r.floorFrom, r.floorTo, r.xGrid,
            r.yGrid, r.memberTypes))
        return java.util.Map.of("created", n)
    }

    @PostMapping("/buildings/{id}/nodes/{nodeId}:move")
    @RequirePermission("fac:node:write")
    fun move(@PathVariable id: UUID, @PathVariable nodeId: UUID, @Valid @RequestBody r: MoveRequest): NodeJdbc.Node =
        nodes.move(id, nodeId, r.newParentId)

    /** 논리삭제 — 결함 참조가 있으면 replacedById 필수 (BR-FAC-010, TC-FAC-008) */
    @DeleteMapping("/buildings/{id}/nodes/{nodeId}")
    @RequirePermission("fac:node:write")
    fun delete(@PathVariable id: UUID, @PathVariable nodeId: UUID,
               @RequestParam(required = false) replacedById: UUID?): ResponseEntity<Void> {
        nodes.delete(id, nodeId, replacedById)
        return ResponseEntity.noContent().build()
    }
}
