package com.atomeng.erp.eqp.domain

import java.util.EnumSet

/**
 * 장비 상태와 허용 전이 (설계 A6.1 = 04-IMPL Step 2 전이표). 상태를 직접 UPDATE 하지 않고 이 표로만 바꾼다.
 * 편차 1건: CAL_DUE → CHECKED_OUT — QA Override(BR-EQP-003)가 유효한 동안에만 반출 서비스가 쓴다
 * (설계 표대로면 일일 스캔이 CAL_DUE 로 바꾼 뒤에는 Override 를 받아도 반출할 길이 없다).
 */
enum class EquipmentStatus {
    REGISTERED, AVAILABLE, RESERVED, CHECKED_OUT, CAL_DUE, IN_CALIBRATION, BROKEN, IN_REPAIR, LOST, DISPOSED;

    fun canTransitionTo(target: EquipmentStatus?): Boolean =
        ALLOWED.getOrDefault(this, setOf()).contains(target)

    /** 현장 투입(예약 · 반출) 자체가 불가능한 상태 — 판정 사유 EQP_NOT_USABLE (FR-EQP-011 수리 중 예약 불가 포함) */
    fun isUnusable(): Boolean = this == DISPOSED || this == LOST || this == BROKEN || this == IN_REPAIR

    private companion object {
        // enum 상수가 모두 만들어진 뒤 초기화된다(Java 의 static 필드와 같은 순서).
        val ALLOWED: Map<EquipmentStatus, Set<EquipmentStatus>> = mapOf(
            REGISTERED to EnumSet.of(AVAILABLE, IN_CALIBRATION),
            AVAILABLE to EnumSet.of(RESERVED, CHECKED_OUT, CAL_DUE, DISPOSED),
            RESERVED to EnumSet.of(AVAILABLE, CHECKED_OUT, CAL_DUE),
            CHECKED_OUT to EnumSet.of(AVAILABLE, BROKEN, LOST),
            CAL_DUE to EnumSet.of(IN_CALIBRATION, CHECKED_OUT),
            IN_CALIBRATION to EnumSet.of(AVAILABLE, BROKEN),
            BROKEN to EnumSet.of(IN_REPAIR),
            IN_REPAIR to EnumSet.of(CAL_DUE, AVAILABLE, DISPOSED),
            LOST to EnumSet.of(AVAILABLE, DISPOSED),
            DISPOSED to EnumSet.noneOf(EquipmentStatus::class.java),
        )
    }
}
