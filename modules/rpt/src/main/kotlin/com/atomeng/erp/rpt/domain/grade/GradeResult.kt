package com.atomeng.erp.rpt.domain.grade

import com.atomeng.erp.rpt.domain.RptJson
import java.math.BigDecimal

/**
 * 상태평가 · 안전등급 산정 결과(초안) — 부재 등급(근거 포함) → 층 → 동 → 시설물 점수 → 등급 (설계 06 B7.1).
 * [sha256] = 정규 JSON 해시: 같은 스냅샷 + 같은 rule 버전 → 항상 같은 값(TC-RPT-002, NFR-RPT-03).
 */
@JvmRecord
data class GradeResult(
    val ruleVersions: Map<String, String>,
    val memberRatings: List<MemberRating>,
    val floorScores: List<FloorScore>,
    val buildingScores: List<BuildingScore>,
    val facilityScore: BigDecimal,
    val computedGrade: String,
    val appliedFloorRules: List<String>,
) {

    /** 지표 근거: 지표 · 값 · 단위 · 판정 등급 · 적용 구간 상한(else 면 null) · 결함 표시번호 */
    @JvmRecord
    data class Evidence(
        val indicator: String,
        val value: BigDecimal,
        val unit: String,
        val rating: String,
        val threshold: BigDecimal?,
        val defectIds: List<String?>,
    )

    @JvmRecord
    data class MemberRating(
        val buildingCode: String?,
        val floorCode: String?,
        val memberType: String?,
        val memberCount: Int,
        val rating: String,
        val score: BigDecimal?,
        val weight: BigDecimal,
        val affectedRatio: BigDecimal,
        val evidence: List<Evidence>,
    )

    @JvmRecord
    data class FloorScore(val buildingCode: String?, val floorCode: String?, val score: BigDecimal)

    @JvmRecord
    data class BuildingScore(val buildingCode: String?, val score: BigDecimal)

    fun sha256(): String = RptJson.sha256(this)
}
