package com.atomeng.erp.ptl.adapter.`in`.web

import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.erp.ptl.application.PortalAccess
import com.atomeng.erp.ptl.application.PortalFacilityService
import com.atomeng.erp.ptl.application.PortalNotificationService
import com.atomeng.erp.ptl.application.PortalReportService
import com.atomeng.erp.ptl.application.ServiceRequestService
import jakarta.servlet.http.HttpServletRequest
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import java.net.URI
import java.util.UUID
import org.springframework.http.ContentDisposition
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

/**
 * 고객 포털 API /api/v1/ptl (설계 09 B4 의 외부 API 중 이번 단계 범위 — BFF 분리 전에는 erp-server 가 직접 제공).
 * 운영(OIDC)에서는 보안 체인이 /api/v1/ptl 하위 전부를 CUSTOMER 역할로만 열고, 모든 메서드가 [PortalAccess.require] 로
 * 포털 realm · cid 클레임을 다시 확인한다. 셀 권한은 8.2 표 ptl:share(CUSTOMER = CLIENT 범위).
 * 다른 고객사 자원은 403 이 아니라 404(존재 은닉, TC-PTL-01).
 */
@RestController
@RequestMapping("/api/v1/ptl")
internal class PortalController(
    private val access: PortalAccess,
    private val facilities: PortalFacilityService,
    private val reports: PortalReportService,
    private val requests: ServiceRequestService,
    private val notifications: PortalNotificationService,
) {

    @JvmRecord
    data class ServiceRequestBody(
        @field:NotNull @field:Pattern(regexp = "QUOTE|EMERGENCY|REINSPECTION|VERIFY_REPAIR") val kind: String?,
        val facilityId: UUID?,
        @field:Size(max = 30) @field:Pattern(regexp = "[A-Z][A-Z0-9_]*") val serviceType: String?,
        @field:Pattern(regexp = "EARTHQUAKE|FIRE|CRACK_GROWTH|LEAK|OTHER") val reasonCode: String?,
        @field:NotBlank @field:Size(max = 4000) val description: String?,
        @field:Size(max = 50) val contactName: String?,
    )

    @GetMapping("/me")
    @RequirePermission(value = "ptl:share:read", scopeCheckedInService = true)
    fun me(): Map<String, Any?> {
        val c = access.require()
        val m = LinkedHashMap<String, Any?>()
        m["customerId"] = c.customerId
        m["actorId"] = c.actorId
        return m
    }

    // ------------------------------------------------------------------ 시설물 · 점검 일정 (fac::api)

    @GetMapping("/buildings")
    @RequirePermission(value = "ptl:share:read", scopeCheckedInService = true)
    fun buildings(): List<Map<String, Any?>> = facilities.buildings(access.require())

    @GetMapping("/buildings/{id}")
    @RequirePermission(value = "ptl:share:read", scopeCheckedInService = true)
    fun building(@PathVariable id: UUID): Map<String, Any?> = facilities.building(access.require(), id)

    @GetMapping("/buildings/{id}/grades")
    @RequirePermission(value = "ptl:share:read", scopeCheckedInService = true)
    fun grades(@PathVariable id: UUID): List<Map<String, Any?>> = facilities.grades(access.require(), id)

    @GetMapping("/buildings/{id}/inspection-schedule")
    @RequirePermission(value = "ptl:share:read", scopeCheckedInService = true)
    fun buildingSchedule(@PathVariable id: UUID): List<Map<String, Any?>> = facilities.schedule(access.require(), id)

    @GetMapping("/inspection-schedule")
    @RequirePermission(value = "ptl:share:read", scopeCheckedInService = true)
    fun schedule(): List<Map<String, Any?>> = facilities.scheduleAll(access.require())

    // ------------------------------------------------------------------ 납품 보고서 (rpt::api)

    @GetMapping("/reports")
    @RequirePermission(value = "ptl:share:read", scopeCheckedInService = true)
    fun reports(): List<Map<String, Any?>> = reports.list(access.require())

    @GetMapping("/reports/{id}")
    @RequirePermission(value = "ptl:share:read", scopeCheckedInService = true)
    fun report(@PathVariable id: UUID): Map<String, Any?> = reports.get(access.require(), id)

    /** 다운로드마다 워터마크(고객 id · 시각 · 다운로드 id) — 이번 단계는 동기 200(설계 202 Job 은 후속) */
    @PostMapping("/reports/{id}:download")
    @RequirePermission(value = "ptl:share:read", scopeCheckedInService = true)
    fun download(@PathVariable id: UUID, request: HttpServletRequest): ResponseEntity<ByteArray> {
        val d = reports.download(access.require(), id, request.remoteAddr)
        return ResponseEntity.ok()
            .contentType(MediaType.APPLICATION_PDF)
            .header("Content-Disposition", ContentDisposition.attachment().filename(d.fileName).build().toString())
            .header("X-Download-Id", d.downloadId.toString())
            .header("X-Content-SHA256", d.sha256)
            .header("Cache-Control", "no-store")
            .body(d.pdf)
    }

    @GetMapping("/downloads")
    @RequirePermission(value = "ptl:share:read", scopeCheckedInService = true)
    fun downloads(): List<Map<String, Any?>> = reports.downloads(access.require())

    // ------------------------------------------------------------------ 서비스 요청 (→ SAL)

    @PostMapping("/service-requests")
    @RequirePermission(value = "ptl:share:create", scopeCheckedInService = true)
    fun submit(@Valid @RequestBody b: ServiceRequestBody): ResponseEntity<Map<String, Any?>> {
        val v = requests.submit(access.require(), ServiceRequestService.Submit(b.kind,
            b.facilityId, b.serviceType, b.reasonCode, b.description, b.contactName))
        return ResponseEntity.created(URI.create("/api/v1/ptl/service-requests/" + v["id"])).body(v)
    }

    @GetMapping("/service-requests")
    @RequirePermission(value = "ptl:share:read", scopeCheckedInService = true)
    fun serviceRequests(): List<Map<String, Any?>> = requests.list(access.require())

    @GetMapping("/service-requests/{id}")
    @RequirePermission(value = "ptl:share:read", scopeCheckedInService = true)
    fun serviceRequest(@PathVariable id: UUID): Map<String, Any?> = requests.get(access.require(), id)

    // ------------------------------------------------------------------ 알림 · 공유 영업 문서

    @GetMapping("/notifications")
    @RequirePermission(value = "ptl:share:read", scopeCheckedInService = true)
    fun notifications(@RequestParam(defaultValue = "false") unread: Boolean): List<Map<String, Any?>> =
        notifications.list(access.require(), unread)

    @PostMapping("/notifications/{id}:read")
    @RequirePermission(value = "ptl:share:update", scopeCheckedInService = true)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun markRead(@PathVariable id: UUID) {
        notifications.markRead(access.require(), id)
    }

    @GetMapping("/sales-documents")
    @RequirePermission(value = "ptl:share:read", scopeCheckedInService = true)
    fun salesDocuments(): List<Map<String, Any?>> = notifications.salesDocuments(access.require())
}
