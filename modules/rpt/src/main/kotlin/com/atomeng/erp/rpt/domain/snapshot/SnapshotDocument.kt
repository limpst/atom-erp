package com.atomeng.erp.rpt.domain.snapshot

import com.fasterxml.jackson.annotation.JsonCreator
import com.fasterxml.jackson.annotation.JsonProperty
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

/**
 * 동결 스냅샷 문서 v1 (설계 06 A3-2, 06-IMPL Step 3) — FLD 결함 · 부재 그룹(동·층·부재유형·부재 수) · 동(연면적) ·
 * 측정 장비. 사진 바이너리는 넣지 않는다. FLD 공개 API 가 없어 이번 단계는 요청 본문(합성 FLD export)으로 받는다.
 *
 * Kotlin 전환: Java compact constructor(null → 빈 목록, List.copyOf)는 JSON 생성자 [of] 가 맡는다
 * (@JvmRecord 는 생성자 인자를 바꿀 수 없다). 코드에서 직접 만들 때는 null 이 아닌 목록을 넘긴다.
 */
@JvmRecord
data class SnapshotDocument(
    val schemaVersion: String?,
    val meta: Meta?,
    val buildings: List<Building>,
    val memberGroups: List<MemberGroup>,
    val defects: List<Defect>,
) {

    /** 보고서 메타(서버가 채움): 시설물 분류는 rule table 선택, 점검일은 rule 고정 기준일 */
    @JvmRecord
    data class Meta(
        val reportId: UUID?,
        val reportType: String?,
        val facilityName: String?,
        val facilityClass: String?,
        val inspectionDate: LocalDate?,
    )

    /** 동: code(보고서 내 동 코드) · buildingId(fac.building) · 연면적(시설물 점수 가중) */
    @JvmRecord
    data class Building(val code: String?, val name: String?, val buildingId: UUID?, val grossAreaM2: BigDecimal?)

    /** 부재 그룹 = (동, 층, 부재유형) + 부재 수 — 상태평가 단위 */
    @JvmRecord
    data class MemberGroup(val buildingCode: String?, val floorCode: String?, val memberType: String?, val memberCount: Int) {
        /** Java record 표기 그대로(오류 메시지 "부재 수는 1 이상: MemberGroup[…]") */
        override fun toString(): String =
            "MemberGroup[buildingCode=$buildingCode, floorCode=$floorCode, memberType=$memberType, memberCount=$memberCount]"
    }

    /**
     * 결함. defectType: CRACK · SPALL · REBAR_EXPOSURE · EFFLORESCENCE · LEAK. polyline = 도면 좌표(mm) 점 목록.
     * equipmentId · measuredOn = 측정 장비(검교정 유효성 BR-RPT-003).
     */
    @JvmRecord
    data class Defect(
        val id: String?,
        val buildingCode: String?,
        val floorCode: String?,
        val memberType: String?,
        val memberId: String?,
        val defectType: String?,
        val widthMm: BigDecimal?,
        val lengthM: BigDecimal?,
        val areaM2: BigDecimal?,
        val equipmentId: UUID?,
        val measuredOn: LocalDate?,
        val polyline: List<List<BigDecimal?>?>?,
        val note: String?,
    ) {

        fun inGroup(g: MemberGroup): Boolean =
            g.buildingCode!! == buildingCode && g.floorCode!! == floorCode && g.memberType!! == memberType
    }

    /** 메타 지정 + 배열 안정 정렬(동 코드 · 그룹 키 · 결함 번호) — 입력 순서가 달라도 같은 해시(06-IMPL Step 3) */
    fun withMeta(m: Meta?): SnapshotDocument = SnapshotDocument(
        schemaVersion ?: "1", m,
        buildings.sortedWith(compareBy(nullsFirst<String>()) { b: Building -> b.code }),
        memberGroups.sortedWith(compareBy<MemberGroup>({ it.buildingCode!! }, { it.floorCode!! }, { it.memberType!! })),
        defects.sortedWith(compareBy(nullsFirst<String>()) { d: Defect -> d.id }),
    )

    companion object {
        /** JSON 생성자 — Java compact constructor 와 같은 정규화(null → 빈 목록, 불변 복사) */
        @JvmStatic
        @JsonCreator
        fun of(
            @JsonProperty("schemaVersion") schemaVersion: String?,
            @JsonProperty("meta") meta: Meta?,
            @JsonProperty("buildings") buildings: List<Building>?,
            @JsonProperty("memberGroups") memberGroups: List<MemberGroup>?,
            @JsonProperty("defects") defects: List<Defect>?,
        ): SnapshotDocument = SnapshotDocument(
            schemaVersion, meta,
            if (buildings == null) java.util.List.of() else java.util.List.copyOf(buildings),
            if (memberGroups == null) java.util.List.of() else java.util.List.copyOf(memberGroups),
            if (defects == null) java.util.List.of() else java.util.List.copyOf(defects),
        )
    }
}
