package com.atomeng.erp.sal.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID

/**
 * 점검 주기 기반 자동 영업 판정 (Notion 설계 차별화 C, V0062). 순수 도메인 — 프레임워크 · DB 의존 없음.
 *
 * 판정 순서(앞에서 걸리면 끝):
 *  1. 대상 점검 종류가 아님 → [Decision.SKIP_TYPE]
 *  2. 같은 업무 키({buildingId}:{type}:{dueDate})의 점검 도래 리드가 이미 있음 → 근거 없으면 [Decision.ENRICH], 있으면 [Decision.SKIP_DUPLICATE]
 *  3. 수주 진행 중(FAC 도래 상태 CONTRACTED · 같은 시설물 WON 기회 · 진행 중 계약) → [Decision.SKIP_CONTRACTED]
 *  4. 같은 시설물에 진행 중 영업기회 → [Decision.SKIP_OPEN]
 *  5. 그 밖 → [Decision.CREATE]
 */
class DueLeadPolicy private constructor() {

    enum class Decision { CREATE, ENRICH, SKIP_TYPE, SKIP_DUPLICATE, SKIP_CONTRACTED, SKIP_OPEN }

    /** 판정 입력. existingLead = 같은 키의 DUE_SOON 리드, existingHasEvidence = 그 리드에 근거 행이 있음 */
    @JvmRecord
    data class Facts(
        val inspectionType: String?,
        val dueStatus: String?,
        val allowedTypes: Set<String>,
        val existingLead: Boolean,
        val existingHasEvidence: Boolean,
        val wonOrActiveContract: Boolean,
        val openOpportunity: Boolean,
    )

    /** 사유 문장 입력(근거) */
    @JvmRecord
    data class Basis(
        val inspectionType: String?,
        val dueDate: LocalDate,
        val daysLeft: Long,
        val lastInspectedOn: LocalDate?,
        val lastInspectionType: String?,
        val grade: String?,
        val cycleMonths: Int?,
        val lawCode: String?,
        val facilityClass: String?,
        val ruleCode: String?,
        val dueBasis: String?,
        val atomPerformedCount: Int,
        val pastContracts: Int,
        /** 적용 주기 규칙이 법령 원문과 대조된 행인가(FAC V0075). null = 정보 없음(문장에 넣지 않음) */
        val ruleVerified: Boolean? = null,
    )

    companion object {
        /** 법정 점검 종류(FAC InspectionType 중 주기 대상) */
        @JvmField
        val INSPECTION_TYPES: List<String> = listOf("REGULAR", "DETAILED", "PRECISION_DIAG", "BMA_CHECK")

        const val MIN_MONTHS = 1
        const val MAX_MONTHS = 24
        const val DEFAULT_MONTHS = 6

        private val TYPE_LABEL: Map<String, String> = mapOf("REGULAR" to "정기안전점검", "DETAILED" to "정밀안전점검",
            "PRECISION_DIAG" to "정밀안전진단", "BMA_CHECK" to "건축물관리 점검", "EMERGENCY" to "긴급안전점검")

        @JvmStatic
        fun decide(f: Facts): Decision {
            if (f.inspectionType == null || !f.allowedTypes.contains(f.inspectionType)) {
                return Decision.SKIP_TYPE
            }
            if (f.existingLead) {
                return if (f.existingHasEvidence) Decision.SKIP_DUPLICATE else Decision.ENRICH
            }
            if ("CONTRACTED" == f.dueStatus || f.wonOrActiveContract) {
                return Decision.SKIP_CONTRACTED
            }
            if (f.openOpportunity) {
                return Decision.SKIP_OPEN
            }
            return Decision.CREATE
        }

        /** 미리보기 구간 [today, today + months 개월] (월 말일 보정은 LocalDate.plusMonths 와 같음) */
        @JvmStatic
        fun windowEnd(today: LocalDate, months: Int): LocalDate {
            require(months in MIN_MONTHS..MAX_MONTHS) { "lookaheadMonths 는 $MIN_MONTHS–$MAX_MONTHS" }
            return today.plusMonths(months.toLong())
        }

        @JvmStatic
        fun daysLeft(today: LocalDate, dueDate: LocalDate): Long = ChronoUnit.DAYS.between(today, dueDate)

        /** 멱등 키 = 기존 ux_opp_due 업무 키와 같은 조합 */
        @JvmStatic
        fun idempotencyKey(buildingId: UUID?, inspectionType: String?, dueDate: LocalDate?): String =
            "%s:%s:%s".format(buildingId, inspectionType, dueDate)

        /** FAC 점검 종류 → SAL 용역 종류(대가 규칙 serviceType). ⚠️ 코드표 확정 전 매핑 */
        @JvmStatic
        fun serviceTypeOf(inspectionType: String?): String = when (inspectionType) {
            "DETAILED" -> "PRECISE_INSP"
            "PRECISION_DIAG" -> "PRECISE_DIAG"
            "REGULAR" -> "REGULAR_INSP"
            "BMA_CHECK" -> "BMA_CHECK"
            null -> "INSPECTION"
            else -> if (inspectionType.length <= 30) inspectionType else inspectionType.substring(0, 30)
        }

        /** 자사 수행 이력 · 과거 계약이 있으면 재영업(REPEAT), 없으면 신규(NEW) */
        @JvmStatic
        fun relation(atomPerformedCount: Int, pastContracts: Int): String =
            if (atomPerformedCount > 0 || pastContracts > 0) "REPEAT" else "NEW"

        @JvmStatic
        fun typeLabel(type: String?): String = TYPE_LABEL[type] ?: (type ?: "점검")

        /** 등록 사유 한 문장(근거 화면 · 단계 이력 메모) */
        @JvmStatic
        fun reason(b: Basis): String {
            val sb = StringBuilder()
            sb.append(typeLabel(b.inspectionType)).append(" 도래 ").append(b.dueDate).append(" (D-").append(b.daysLeft)
                .append(")")
            if (b.lastInspectedOn != null) {
                sb.append(" — 마지막 점검 ").append(b.lastInspectedOn)
                if (b.lastInspectionType != null) {
                    sb.append("(").append(typeLabel(b.lastInspectionType)).append(")")
                }
            } else {
                sb.append(" — 점검 이력 없음")
                if ("APPROVAL_DATE" == b.dueBasis) {
                    sb.append("(사용승인일 기준 최초 도래)")
                }
            }
            sb.append(" · 안전등급 ").append(b.grade ?: "미정")
            if (b.cycleMonths != null) {
                sb.append(" · 주기 ").append(b.cycleMonths).append("개월")
                val rule = listOfNotNull(b.lawCode, b.facilityClass, b.ruleCode).joinToString(" ")
                if (rule.isNotEmpty()) {
                    sb.append("(").append(rule).append(")")
                }
            }
            sb.append(" · 자사 수행 ").append(b.atomPerformedCount).append("건 · 과거 계약 ").append(b.pastContracts).append("건")
            when (b.ruleVerified) {
                true -> sb.append(" · 주기 규칙 법령 원문 대조됨")
                false -> sb.append(" · ⚠️ 주기 규칙 확인 필요")
                null -> {}
            }
            return sb.toString()
        }
    }
}
