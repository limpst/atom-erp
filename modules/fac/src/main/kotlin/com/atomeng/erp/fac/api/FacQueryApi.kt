package com.atomeng.erp.fac.api

import java.math.BigDecimal
import java.time.LocalDate
import java.util.Optional
import java.util.UUID

/**
 * FAC 공개 조회 (09 PTL 고객 포털 · 09-IMPL 0.5 "FacQueryApi.facilitiesOfClient()"). 다른 모듈은 fac 테이블을 읽지 않고
 * 이 인터페이스만 호출한다. 소유 고객사 = `fac.site.owner_client_id`. 권한 검사는 호출 모듈의 웹 경계 책임.
 * 차기 점검일은 FAC 점검주기 엔진이 계산한 값만 돌려준다(PTL 은 재계산하지 않음 — ⚠️ 법령 최신본 확인 필요).
 */
interface FacQueryApi {

    /**
     * 시설물 요약. currentGrade = 최신 등급 이력(수행일 · 기록 시각 역순 첫 행), 없으면 null.
     * status = FAC A6 상태(MERGED 이면 mergedIntoId 가 정본).
     */
    @JvmRecord
    data class BuildingSummary(
        val buildingId: UUID?,
        val ownerClientId: UUID?,
        val name: String?,
        val dongName: String?,
        val roadAddress: String?,
        val structureNm: String?,
        val grossFloorArea: BigDecimal?,
        val floorsAbove: Int?,
        val floorsBelow: Int?,
        val approvalDate: LocalDate?,
        val status: String?,
        val mergedIntoId: UUID?,
        val currentGrade: String?,
        val gradePerformedOn: LocalDate?,
    )

    @JvmRecord
    data class GradeEntry(
        val grade: String?,
        val inspectionType: String?,
        val performedOn: LocalDate?,
        val reportId: UUID?,
        val correction: Boolean,
    )

    /** 진행 중 점검 도래(DONE · LOST · CANCELLED 제외) */
    @JvmRecord
    data class InspectionDue(
        val buildingId: UUID?,
        val inspectionType: String?,
        val dueDate: LocalDate?,
        val status: String?,
    )

    /**
     * 위치 계층 노드(05 FLD 결함 위치 참조 · 06 RPT 부재 그룹). floorCode = 가장 가까운 FLOOR 조상(자기 자신 포함) 코드,
     * memberType = FAC 부재 유형(COL · GIR · BEAM · SLAB · WALL · FDN · STAIR · ETC, 노드가 MEMBER 일 때), deleted = 논리 삭제됨,
     * replacedById = 삭제 시 지정된 대체 노드.
     */
    @JvmRecord
    data class LocationNode(
        val nodeId: UUID?,
        val buildingId: UUID?,
        val parentId: UUID?,
        val nodeType: String?,
        val memberType: String?,
        val code: String?,
        val name: String?,
        val floorLevel: Int?,
        val floorCode: String?,
        val deleted: Boolean,
        val replacedById: UUID?,
    )

    /** 위치 노드(삭제된 노드도 deleted=true 로 돌려준다 — 호출자가 거부 판단) */
    fun locationNode(nodeId: UUID?): Optional<LocationNode>

    /** 고객사가 소유한 시설물(병합 · 삭제 제외), 이름순 */
    fun buildingsOwnedBy(clientId: UUID?): List<BuildingSummary>

    fun building(buildingId: UUID?): Optional<BuildingSummary>

    /** 등급 이력 — 수행일 역순 */
    fun gradeHistory(buildingId: UUID?): List<GradeEntry>

    /** 진행 중 점검 도래 — 도래일 순 */
    fun openDues(buildingId: UUID?): List<InspectionDue>
}
