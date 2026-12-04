package com.atomeng.erp.ptl.application

import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.fac.api.FacQueryApi
import com.atomeng.erp.ptl.domain.InspectionSeverity
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.util.Comparator
import java.util.UUID
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 시설물 포트폴리오 · 등급 이력 · 법정점검 일정 (FR-PTL-003·004·005, 09-IMPL Step 5) — fac::api [FacQueryApi] 실시간 조회.
 * 고객 범위 = 시설물 소유 고객사(fac.site.owner_client_id) = 토큰 cid. 다른 고객사 시설물은 존재를 숨기고 404 + DENIED 기록.
 */
@Service
class PortalFacilityService(
    private val fac: FacQueryApi,
    private val accessLog: PortalAccessLog,
    private val clock: Clock,
) {

    @Transactional(readOnly = true)
    fun buildings(c: PortalAccess.Customer): List<Map<String, Any?>> {
        val today = today()
        val out = mutableListOf<Map<String, Any?>>()
        for (b in fac.buildingsOwnedBy(c.customerId)) {
            val v = summary(b)
            fac.openDues(b.buildingId).stream().min(Comparator.comparing { d: FacQueryApi.InspectionDue -> d.dueDate })
                .ifPresent { d -> v["nextInspection"] = due(d, b, today) }
            out.add(v)
        }
        return out
    }

    @Transactional(readOnly = true)
    fun building(c: PortalAccess.Customer, buildingId: UUID): Map<String, Any?> {
        val b = owned(c, buildingId)
        val v = summary(b)
        v["grades"] = grades(b)
        v["inspectionSchedule"] = schedule(b, today())
        return v
    }

    @Transactional(readOnly = true)
    fun grades(c: PortalAccess.Customer, buildingId: UUID): List<Map<String, Any?>> = grades(owned(c, buildingId))

    @Transactional(readOnly = true)
    fun schedule(c: PortalAccess.Customer, buildingId: UUID): List<Map<String, Any?>> =
        schedule(owned(c, buildingId), today())

    /** 내 시설물 전체 법정점검 일정(도래일 순) — 대시보드 "차기 법정점검 임박" · 캘린더 */
    @Transactional(readOnly = true)
    fun scheduleAll(c: PortalAccess.Customer): List<Map<String, Any?>> {
        val today = today()
        val all = mutableListOf<Map<String, Any?>>()
        for (b in fac.buildingsOwnedBy(c.customerId)) {
            all.addAll(schedule(b, today))
        }
        all.sortWith(Comparator.comparing { m: Map<String, Any?> -> m["dueDate"] as LocalDate })
        return all
    }

    /** 고객 소유 시설물인지(서비스 요청 등 다른 경로에서 재사용) — 아니면 404 + DENIED */
    fun owned(c: PortalAccess.Customer, buildingId: UUID): FacQueryApi.BuildingSummary {
        val b = fac.building(buildingId).orElse(null)
        if (b == null || c.customerId != b.ownerClientId || "MERGED" == b.status) {
            accessLog.denied(c, "Building", buildingId, if (b == null) "NOT_FOUND" else "NOT_OWNER_OR_MERGED")
            throw DomainException(PtlErrors.NOT_FOUND, "시설물 없음: $buildingId")
        }
        return b
    }

    private fun grades(b: FacQueryApi.BuildingSummary): List<Map<String, Any?>> =
        fac.gradeHistory(b.buildingId).map { g ->
            val m = mutableMapOf<String, Any?>()
            m["grade"] = g.grade
            m["inspectionType"] = g.inspectionType
            m["performedOn"] = g.performedOn
            m["reportId"] = g.reportId
            m["correction"] = g.correction
            m
        }

    private fun schedule(b: FacQueryApi.BuildingSummary, today: LocalDate): List<Map<String, Any?>> =
        fac.openDues(b.buildingId).map { d -> due(d, b, today) }

    private fun today(): LocalDate = LocalDate.now(clock.withZone(SEOUL))

    private companion object {
        val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")

        fun due(d: FacQueryApi.InspectionDue, b: FacQueryApi.BuildingSummary, today: LocalDate): Map<String, Any?> {
            val m = mutableMapOf<String, Any?>()
            m["buildingId"] = b.buildingId
            m["buildingName"] = b.name
            m["inspectionType"] = d.inspectionType
            m["dueDate"] = d.dueDate
            m["dDay"] = InspectionSeverity.dDay(d.dueDate, today)
            m["severity"] = InspectionSeverity.of(d.dueDate, today).name
            m["facStatus"] = d.status
            return m
        }

        fun summary(b: FacQueryApi.BuildingSummary): MutableMap<String, Any?> {
            val m = mutableMapOf<String, Any?>()
            m["id"] = b.buildingId
            m["name"] = b.name
            m["dongName"] = b.dongName
            m["roadAddress"] = b.roadAddress
            m["structure"] = b.structureNm
            m["grossFloorArea"] = b.grossFloorArea
            m["floorsAbove"] = b.floorsAbove
            m["floorsBelow"] = b.floorsBelow
            m["approvalDate"] = b.approvalDate
            m["status"] = b.status
            m["currentGrade"] = b.currentGrade
            m["gradePerformedOn"] = b.gradePerformedOn
            return m
        }
    }
}
