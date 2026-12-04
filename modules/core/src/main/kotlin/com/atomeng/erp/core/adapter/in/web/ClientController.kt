package com.atomeng.erp.core.adapter.`in`.web

import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.common.web.http.IfMatch
import com.atomeng.erp.core.application.ClientService
import com.atomeng.erp.core.domain.model.Client
import com.atomeng.erp.core.domain.model.ClientType
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import java.net.URI
import java.util.UUID
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/** /api/v1/core/clients (설계 9.1: 케밥 복수형, ETag/If-Match, Idempotency-Key 는 필터가 처리) */
@RestController
@RequestMapping("/api/v1/core/clients")
internal class ClientController(private val service: ClientService) {

    @JvmRecord
    data class CreateClientRequest(
        @field:NotBlank @field:Size(max = 200) val name: String?,
        @field:NotNull val clientType: ClientType?,
        @field:Pattern(regexp = "^\\d{3}-\\d{2}-\\d{5}$", message = "사업자번호 형식 000-00-00000") val bizRegNo: String?,
        @field:Size(max = 300) val address: String?,
    )

    @JvmRecord
    data class ChangeClientRequest(
        @field:Size(min = 1, max = 200) val name: String?,
        val clientType: ClientType?,
        @field:Pattern(regexp = "^\\d{3}-\\d{2}-\\d{5}$", message = "사업자번호 형식 000-00-00000") val bizRegNo: String?,
        @field:Size(max = 300) val address: String?,
        val note: String?,
    )

    @JvmRecord
    data class ClientResponse(
        val id: UUID,
        val clientNo: String?,
        val name: String?,
        val clientType: ClientType?,
        val bizRegNo: String?,
        val address: String?,
        val version: Long,
    ) {
        companion object {
            @JvmStatic
            fun of(c: Client): ClientResponse =
                ClientResponse(c.id, c.clientNo, c.name, c.clientType, c.bizRegNo, c.address, c.version)
        }
    }

    @PostMapping
    @RequirePermission("core:client:create")
    fun create(@Valid @RequestBody req: CreateClientRequest): ResponseEntity<ClientResponse> {
        val c = service.create(ClientService.CreateClient(req.name, req.clientType, req.bizRegNo, req.address))
        return ResponseEntity.created(URI.create("/api/v1/core/clients/" + c.id))
            .eTag(IfMatch.etagOf(c.version))
            .body(ClientResponse.of(c))
    }

    /** 목록(웹 고객 선택용) — core:client:read 는 보유 역할 모두 ALL 범위 */
    @GetMapping
    @RequirePermission("core:client:read")
    fun list(): List<ClientResponse> = service.list().map { ClientResponse.of(it) }

    @GetMapping("/{id}")
    @RequirePermission("core:client:read")
    fun get(@PathVariable id: UUID): ResponseEntity<ClientResponse> {
        val c = service.get(id)
        return ResponseEntity.ok().eTag(IfMatch.etagOf(c.version)).body(ClientResponse.of(c))
    }

    @PatchMapping("/{id}")
    @RequirePermission("core:client:update")
    fun change(
        @PathVariable id: UUID,
        @RequestHeader(value = "If-Match", required = false) ifMatch: String?,
        @Valid @RequestBody req: ChangeClientRequest,
    ): ResponseEntity<ClientResponse> {
        val expected = IfMatch.require(ifMatch)
        val c = service.change(
            id, expected,
            ClientService.ChangeClient(req.name, req.clientType, req.bizRegNo, req.address, req.note),
        )
        return ResponseEntity.ok().eTag(IfMatch.etagOf(c.version)).body(ClientResponse.of(c))
    }
}
