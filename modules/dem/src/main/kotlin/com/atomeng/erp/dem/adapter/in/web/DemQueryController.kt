package com.atomeng.erp.dem.adapter.`in`.web

import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.erp.dem.application.DemQueryService
import java.util.UUID
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/** 웹 화면용 DEM 목록 조회 (읽기 전용). 단건 조회와 같은 권한을 쓴다. */
@RestController
@RequestMapping("/api/v1/dem")
internal class DemQueryController(private val query: DemQueryService) {

    @GetMapping("/projects")
    @RequirePermission(value = "dem:project:read", scopeCheckedInService = true)
    fun projects(): List<Map<String, Any?>> = query.projects()

    @GetMapping("/work-packages/{workPackageId}/daily-logs")
    @RequirePermission(value = "dem:supervision-log:read", scopeCheckedInService = true)
    fun dailyLogs(@PathVariable workPackageId: UUID): List<Map<String, Any?>> = query.dailyLogs(workPackageId)

    @GetMapping("/work-packages/{workPackageId}/documents")
    @RequirePermission(value = "dem:revision:read", scopeCheckedInService = true)
    fun documents(@PathVariable workPackageId: UUID): List<Map<String, Any?>> = query.documents(workPackageId)

    @GetMapping("/work-packages/{workPackageId}/transmittals")
    @RequirePermission(value = "dem:revision:read", scopeCheckedInService = true)
    fun transmittals(@PathVariable workPackageId: UUID): List<Map<String, Any?>> = query.transmittals(workPackageId)
}
