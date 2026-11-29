package com.atomeng.erp.sal.adapter.`in`.web

import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.common.web.http.IfMatch
import com.atomeng.erp.sal.application.SalesGroupService
import com.atomeng.erp.sal.application.SalesGroupService.Member
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import java.util.UUID
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/**
 * /api/v1/sal/sales-group-members — 영업팀장(SALES_LEAD) 그룹 소속 관리(ADMIN 전용, V0036).
 * 수정 · 비활성화는 If-Match(ETag "v{version}").
 */
@RestController
@RequestMapping("/api/v1/sal/sales-group-members")
internal class SalesGroupController(private val service: SalesGroupService) {

    @JvmRecord
    data class AddRequest(@field:NotNull val employeeId: UUID?, @field:NotBlank val groupCode: String?,
                          @field:Size(max = 200) val note: String?)

    @JvmRecord
    data class UpdateRequest(val active: Boolean?, @field:Size(max = 200) val note: String?)

    @GetMapping
    @RequirePermission("sal:sales-group:read")
    fun list(): List<Member> = service.list()

    @GetMapping("/{employeeId}/{groupCode}")
    @RequirePermission("sal:sales-group:read")
    fun get(@PathVariable employeeId: UUID, @PathVariable groupCode: String): ResponseEntity<Member> =
        etag(service.get(employeeId, groupCode), HttpStatus.OK)

    @PostMapping
    @RequirePermission("sal:sales-group:write")
    fun add(@Valid @RequestBody r: AddRequest): ResponseEntity<Member> =
        etag(service.add(r.employeeId, r.groupCode, r.note), HttpStatus.CREATED)

    @PatchMapping("/{employeeId}/{groupCode}")
    @RequirePermission("sal:sales-group:write")
    fun update(@PathVariable employeeId: UUID, @PathVariable groupCode: String,
               @Valid @RequestBody r: UpdateRequest,
               @RequestHeader(value = "If-Match", required = false) ifMatch: String?): ResponseEntity<Member> =
        etag(service.update(employeeId, groupCode, IfMatch.require(ifMatch), r.active, r.note), HttpStatus.OK)

    private companion object {
        fun etag(m: Member, status: HttpStatus): ResponseEntity<Member> =
            ResponseEntity.status(status).eTag(IfMatch.etagOf(m.version)).body(m)
    }
}
