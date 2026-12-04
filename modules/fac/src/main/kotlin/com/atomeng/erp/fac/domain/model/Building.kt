package com.atomeng.erp.fac.domain.model

import com.atomeng.common.core.error.DomainException
import com.atomeng.common.core.jpa.BaseEntity
import com.atomeng.common.core.text.trimJava
import com.atomeng.erp.fac.domain.model.FacTypes.BuildingStatus
import com.atomeng.erp.fac.domain.model.FacTypes.DataSource
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Table
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.util.EnumSet
import java.util.UUID
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.annotations.SQLRestriction
import org.hibernate.type.SqlTypes

/**
 * 건축물(동) — 시설물 정본 (설계 02 B2·B3). 상태 전이(A6.1)를 엔티티 메서드로 캡슐화(02-IMPL Step 2).
 * 공간 좌표(location)는 PostGIS 프로필 마이그레이션 컬럼이라 엔티티에 매핑하지 않는다.
 */
@Entity
@Table(schema = "fac", name = "building")
@SQLRestriction("deleted_at IS NULL")
class Building protected constructor() : BaseEntity() {

    @field:Column(name = "site_id", nullable = false, columnDefinition = "uuid")
    var siteId: UUID? = null
        protected set

    @field:Column(nullable = false, length = 200)
    var name: String? = null
        protected set

    @field:Column(name = "dong_name", nullable = false, length = 100)
    var dongName: String? = ""
        protected set

    @field:JdbcTypeCode(SqlTypes.CHAR)
    @field:Column(length = 19)
    var pnu: String? = null
        protected set

    @field:Column(name = "road_address", length = 300)
    var roadAddress: String? = null
        protected set

    @field:Column(name = "jibun_address", length = 300)
    var jibunAddress: String? = null
        protected set

    @field:Column(name = "main_purpose_nm", length = 100)
    var mainPurposeNm: String? = null
        protected set

    @field:Column(name = "structure_nm", length = 100)
    var structureNm: String? = null
        protected set

    @field:Column(name = "gross_floor_area", precision = 14, scale = 2)
    var grossFloorArea: BigDecimal? = null
        protected set

    @field:Column(name = "floors_above")
    var floorsAbove: Short? = null
        protected set

    @field:Column(name = "floors_below")
    var floorsBelow: Short? = null
        protected set

    @field:Column(name = "approval_date")
    var approvalDate: LocalDate? = null
        protected set

    @field:Enumerated(EnumType.STRING)
    @field:Column(nullable = false, length = 30)
    var status: BuildingStatus = BuildingStatus.DRAFT
        protected set

    @field:Enumerated(EnumType.STRING)
    @field:Column(name = "data_source", nullable = false, length = 20)
    var dataSource: DataSource = DataSource.REGISTER
        protected set

    @field:Column(name = "merged_into_id", columnDefinition = "uuid")
    var mergedIntoId: UUID? = null
        protected set

    @field:Column(name = "use_restriction_flag", nullable = false)
    private var useRestrictionFlag: Boolean = false

    @field:JdbcTypeCode(SqlTypes.JSON)
    @field:Column(name = "register_snapshot", columnDefinition = "jsonb")
    var registerSnapshot: String? = null
        protected set

    @field:Column(name = "register_synced_at")
    private var registerSyncedAt: Instant? = null

    @JvmRecord
    data class Spec(
        val name: String?,
        val dongName: String?,
        val pnu: String?,
        val roadAddress: String?,
        val jibunAddress: String?,
        val mainPurposeNm: String?,
        val structureNm: String?,
        val grossFloorArea: BigDecimal?,
        val floorsAbove: Short?,
        val floorsBelow: Short?,
        val approvalDate: LocalDate?,
        val dataSource: DataSource?,
    )

    /** PATCH — null 은 변경 없음 */
    fun change(s: Spec) {
        if (status == BuildingStatus.MERGED || status == BuildingStatus.DEMOLISHED) {
            throw DomainException(INVALID_TRANSITION, "병합·해체된 시설물은 수정할 수 없습니다($status)")
        }
        apply(s)
    }

    private fun apply(s: Spec) {
        if (s.name != null) {
            name = s.name.trimJava()
        }
        if (s.dongName != null) {
            dongName = s.dongName.trimJava()
        }
        if (s.pnu != null) {
            pnu = s.pnu
        }
        if (s.roadAddress != null) {
            roadAddress = s.roadAddress
        }
        if (s.jibunAddress != null) {
            jibunAddress = s.jibunAddress
        }
        if (s.mainPurposeNm != null) {
            mainPurposeNm = s.mainPurposeNm
        }
        if (s.structureNm != null) {
            structureNm = s.structureNm
        }
        if (s.grossFloorArea != null) {
            grossFloorArea = s.grossFloorArea
        }
        if (s.floorsAbove != null) {
            floorsAbove = s.floorsAbove
        }
        if (s.floorsBelow != null) {
            floorsBelow = s.floorsBelow
        }
        if (s.approvalDate != null) {
            approvalDate = s.approvalDate
        }
    }

    /** 건축물대장 원본 스냅샷 보존 (FR-FAC-002) */
    fun attachRegisterSnapshot(json: String?, syncedAt: Instant?) {
        this.registerSnapshot = json
        this.registerSyncedAt = syncedAt
        this.dataSource = DataSource.REGISTER
    }

    // --- 상태 전이 (설계 A6.1) ---
    fun verify() {
        transition(EnumSet.of(BuildingStatus.DRAFT), BuildingStatus.VERIFIED)
    }

    /** PM 분류 확정. 이미 ACTIVE 면 상태 유지(재분류) */
    fun classify() {
        if (status == BuildingStatus.ACTIVE) {
            return
        }
        transition(EnumSet.of(BuildingStatus.DRAFT, BuildingStatus.VERIFIED, BuildingStatus.RECLASSIFY_REQUIRED,
            BuildingStatus.CLASSIFIED), BuildingStatus.CLASSIFIED)
    }

    fun activate() {
        transition(EnumSet.of(BuildingStatus.CLASSIFIED), BuildingStatus.ACTIVE)
    }

    fun markMerged(targetId: UUID?) {
        transition(EnumSet.of(BuildingStatus.DRAFT, BuildingStatus.VERIFIED, BuildingStatus.CLASSIFIED,
            BuildingStatus.ACTIVE), BuildingStatus.MERGED)
        mergedIntoId = targetId
    }

    fun markDemolished() {
        transition(EnumSet.of(BuildingStatus.ACTIVE, BuildingStatus.CLASSIFIED), BuildingStatus.DEMOLISHED)
    }

    /**
     * DEM 해체 완료 신고(dem.demolition.completed) 반영 — 물리적 멸실은 사실이므로 병합 · 이미 멸실 외 모든 상태에서 허용
     * (사람이 시작하는 [markDemolished] 는 A6.1 대로 ACTIVE · CLASSIFIED 만).
     */
    fun recordDemolition() {
        transition(EnumSet.of(BuildingStatus.DRAFT, BuildingStatus.VERIFIED, BuildingStatus.CLASSIFIED,
            BuildingStatus.ACTIVE, BuildingStatus.RECLASSIFY_REQUIRED, BuildingStatus.INACTIVE),
            BuildingStatus.DEMOLISHED)
    }

    /** BR-FAC-011 */
    fun flagUseRestriction() {
        useRestrictionFlag = true
    }

    private fun transition(from: EnumSet<BuildingStatus>, to: BuildingStatus) {
        if (!from.contains(status)) {
            throw DomainException(INVALID_TRANSITION, "시설물 상태 전이 불가: %s → %s".format(status, to))
        }
        status = to
    }

    fun isUseRestrictionFlag(): Boolean = useRestrictionFlag

    companion object {
        const val INVALID_TRANSITION: String = "FAC-409-002"

        @JvmStatic
        fun register(siteId: UUID?, s: Spec): Building {
            val b = Building()
            b.siteId = siteId
            b.apply(s)
            b.dataSource = s.dataSource ?: DataSource.MANUAL
            return b
        }
    }
}
