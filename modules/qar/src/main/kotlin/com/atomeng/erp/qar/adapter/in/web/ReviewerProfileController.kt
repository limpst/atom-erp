package com.atomeng.erp.qar.adapter.`in`.web

import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.common.web.http.IfMatch
import com.atomeng.erp.qar.application.ReviewerProfileService
import com.atomeng.erp.qar.application.ReviewerProfileService.Profile
import jakarta.validation.Valid
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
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
 * /api/v1/qar/reviewer-profiles — QA 검토자 프로필 관리(ADMIN 전용, V0037). 수정 · 비활성화는 If-Match.
 * Kotlin 전환: 요청 record 의 검증 제약은 Java record 처럼 필드에 붙도록 `@field:` 로 둔다(Bean Validation 이 필드를 본다).
 */
@RestController
@RequestMapping("/api/v1/qar/reviewer-profiles")
internal class ReviewerProfileController(private val service: ReviewerProfileService) {

    @JvmRecord
    data class CreateRequest(
        @field:NotNull val employeeId: UUID?,
        val stepCode: String?,
        @field:Min(1) @field:Max(50) val maxOpen: Int?,
        val expertise: Map<String, Int?>?,
        @field:Size(max = 20) val qualifications: List<String?>?,
        @field:Size(max = 200) val note: String?,
        val active: Boolean?,
    )

    @JvmRecord
    data class UpdateRequest(
        val stepCode: String?,
        @field:Min(1) @field:Max(50) val maxOpen: Int?,
        val expertise: Map<String, Int?>?,
        @field:Size(max = 20) val qualifications: List<String?>?,
        @field:Size(max = 200) val note: String?,
        val active: Boolean?,
    )

    @GetMapping
    @RequirePermission("qar:reviewer-profile:read")
    fun list(): List<Profile> = service.list()

    @GetMapping("/{employeeId}")
    @RequirePermission("qar:reviewer-profile:read")
    fun get(@PathVariable employeeId: UUID): ResponseEntity<Profile> = etag(service.get(employeeId), HttpStatus.OK)

    @PostMapping
    @RequirePermission("qar:reviewer-profile:write")
    fun create(@Valid @RequestBody r: CreateRequest): ResponseEntity<Profile> =
        etag(service.create(r.employeeId, ReviewerProfileService.Upsert(r.stepCode, r.maxOpen,
            r.expertise, r.qualifications, r.note, r.active)), HttpStatus.CREATED)

    @PatchMapping("/{employeeId}")
    @RequirePermission("qar:reviewer-profile:write")
    fun update(@PathVariable employeeId: UUID, @Valid @RequestBody r: UpdateRequest,
               @RequestHeader(value = "If-Match", required = false) ifMatch: String?): ResponseEntity<Profile> =
        etag(service.update(employeeId, IfMatch.require(ifMatch), ReviewerProfileService.Upsert(
            r.stepCode, r.maxOpen, r.expertise, r.qualifications, r.note, r.active)), HttpStatus.OK)

    private companion object {
        fun etag(p: Profile, status: HttpStatus): ResponseEntity<Profile> =
            ResponseEntity.status(status).eTag(IfMatch.etagOf(p.version)).body(p)
    }
}
