package com.atomeng.erp.eqp.api

import com.atomeng.common.events.DomainEvent
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/**
 * EQP 발행 이벤트 (설계 04 B6). payload = 레코드 컴포넌트.
 * `eqp.equipment.returned` 의 필드는 08 CST 구독 계약(cst::api CstSubscriptionContracts.EqpEquipmentReturned)과
 * 같아야 한다 — 계약 테스트(apps EqpCstContractTest)가 JSON 왕복(알 수 없는 필드 = 실패)으로 확인한다.
 */
class EqpEvents private constructor() {

    /** eqp.equipment.registered — 대장 등록 */
    @JvmRecord
    data class EquipmentRegistered(
        val equipmentId: UUID?,
        val code: String?,
        val typeCode: String?,
        val acquisitionCost: BigDecimal?,
    ) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Equipment"
        override fun aggregateId(): UUID? = equipmentId

        companion object {
            const val TYPE = "eqp.equipment.registered"
        }
    }

    /** eqp.calibration.recorded — 검교정 등록(PASS · LIMITED · FAIL 모두) */
    @JvmRecord
    data class CalibrationRecorded(
        val equipmentId: UUID?,
        val calibrationId: UUID?,
        val result: String?,
        val calibratedOn: LocalDate?,
        val nextDueOn: LocalDate?,
        val nextDueEstimated: Boolean,
    ) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Equipment"
        override fun aggregateId(): UUID? = equipmentId

        companion object {
            const val TYPE = "eqp.calibration.recorded"
        }
    }

    /**
     * eqp.calibration.due-soon — 일 배치 D-60/30/7/0. 멱등키 (equipmentId, nextDueOn, thresholdDays):
     * 남은 일수 이하인 가장 작은 기준 1개만(배치를 건너뛴 날이 있어도 누락 0, 같은 기준 재발행 0).
     */
    @JvmRecord
    data class CalibrationDueSoon(
        val equipmentId: UUID?,
        val equipmentCode: String?,
        val nextDueOn: LocalDate?,
        val daysLeft: Int,
        val thresholdDays: Int,
    ) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Equipment"
        override fun aggregateId(): UUID? = equipmentId

        companion object {
            const val TYPE = "eqp.calibration.due-soon"
        }
    }

    /**
     * eqp.calibration.expired (v0.2) — 유효 교정 · Override 가 없어진 장비(상태 CAL_DUE 전이와 같은 트랜잭션).
     * expiredOn = 마지막 유효 next_due_on 의 다음 날(처음으로 무효가 된 날). 멱등키 (equipmentId, expiredOn).
     * 구독: QAR(AUTO-CHECK 재실행) · FLD(측정 확정 차단 캐시) · 알림.
     */
    @JvmRecord
    data class CalibrationExpired(
        val equipmentId: UUID?,
        val equipmentCode: String?,
        val expiredOn: LocalDate?,
        val activeCheckoutIds: List<UUID>?,
        val activeReservationIds: List<UUID>?,
    ) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Equipment"
        override fun aggregateId(): UUID? = equipmentId

        companion object {
            const val TYPE = "eqp.calibration.expired"
        }
    }

    /** eqp.equipment.checked-out — 반출(FLD 장비 후보 캐시) */
    @JvmRecord
    data class EquipmentCheckedOut(
        val checkoutId: UUID?,
        val equipmentId: UUID?,
        val projectId: UUID?,
        val engineerId: UUID?,
        val outAt: Instant?,
    ) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Equipment"
        override fun aggregateId(): UUID? = equipmentId

        companion object {
            const val TYPE = "eqp.equipment.checked-out"
        }
    }

    /** eqp.checkout.conflicted — 오프라인 반출 충돌 기록(A8-1) → PM 해결 태스크 */
    @JvmRecord
    data class CheckoutConflicted(
        val checkoutId: UUID?,
        val equipmentId: UUID?,
        val projectId: UUID?,
        val activeCheckoutId: UUID?,
    ) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Equipment"
        override fun aggregateId(): UUID? = equipmentId

        companion object {
            const val TYPE = "eqp.checkout.conflicted"
        }
    }

    /**
     * eqp.equipment.returned — 반납 확정 1회(CST 장비 원가, 멱등 source_id = rentalId = checkoutId).
     * 필드는 CST 구독 계약(rentalId · equipmentId · equipmentCode · projectId · days · returnedOn)과 정확히 같다.
     * days = 반출일 ~ 반납일(KST, 양 끝 포함) 사용 일수 ≥ 1. 단가는 CST rate_table(EQUIP_DAILY, equipmentCode).
     */
    @JvmRecord
    data class EquipmentReturned(
        val rentalId: UUID?,
        val equipmentId: UUID?,
        val equipmentCode: String?,
        val projectId: UUID?,
        val days: Int,
        val returnedOn: LocalDate?,
    ) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Equipment"
        override fun aggregateId(): UUID? = equipmentId

        companion object {
            const val TYPE = "eqp.equipment.returned"
        }
    }

    /** eqp.fault.reported — 반납 사후 점검 이상 → 고장 신고 */
    @JvmRecord
    data class FaultReported(
        val faultId: UUID?,
        val equipmentId: UUID?,
        val checkoutId: UUID?,
    ) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "Equipment"
        override fun aggregateId(): UUID? = equipmentId

        companion object {
            const val TYPE = "eqp.fault.reported"
        }
    }

    /** eqp.flight.logged — 비행로그 등록(AIP 영상 파이프라인 트리거, QAR: outOfArea) */
    @JvmRecord
    data class FlightLogged(
        val flightLogId: UUID?,
        val equipmentId: UUID?,
        val projectId: UUID?,
        val pilotId: UUID?,
        val outOfArea: Boolean,
        val outsideApprovalPeriod: Boolean,
    ) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "FlightLog"
        override fun aggregateId(): UUID? = flightLogId

        companion object {
            const val TYPE = "eqp.flight.logged"
        }
    }
}
