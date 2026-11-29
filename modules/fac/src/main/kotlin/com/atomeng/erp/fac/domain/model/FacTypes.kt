package com.atomeng.erp.fac.domain.model

import java.util.EnumSet

/** FAC 값 타입 (설계 02 B3 CHECK 제약과 동일) */
class FacTypes private constructor() {

    enum class BuildingStatus { DRAFT, VERIFIED, CLASSIFIED, ACTIVE, RECLASSIFY_REQUIRED, MERGED, DEMOLISHED, INACTIVE }

    enum class DataSource { REGISTER, MANUAL, MIGRATION }

    enum class Grade {
        A, B, C, D, E;

        /** BR-FAC-011: D 이하 즉시 알림·사용제한 권고 */
        fun isCritical(): Boolean = this == D || this == E
    }

    enum class InspectionType {
        REGULAR, DETAILED, PRECISION_DIAG, EMERGENCY, BMA_CHECK;

        companion object {
            /** 주기 계산 대상 (긴급점검 제외) */
            @JvmStatic
            fun periodic(): Set<InspectionType> = EnumSet.of(REGULAR, DETAILED, PRECISION_DIAG, BMA_CHECK)
        }
    }

    /** 시특법 종별 */
    enum class SitbeopClass { CLASS1, CLASS2, CLASS3, NONE }

    enum class DueStatus {
        SCHEDULED, APPROACHING_180, APPROACHING_90, APPROACHING_30, OVERDUE, CONTRACTED, DONE, LOST, CANCELLED;

        /** 진행 순서(퇴행 방지) */
        fun rank(): Int = when (this) {
            SCHEDULED -> 0
            APPROACHING_180 -> 1
            APPROACHING_90 -> 2
            APPROACHING_30 -> 3
            OVERDUE -> 4
            else -> 9
        }

        companion object {
            @JvmStatic
            fun approaching(threshold: Int): DueStatus = when (threshold) {
                180 -> APPROACHING_180
                90 -> APPROACHING_90
                30 -> APPROACHING_30
                else -> throw IllegalArgumentException("threshold $threshold")
            }
        }
    }
}
