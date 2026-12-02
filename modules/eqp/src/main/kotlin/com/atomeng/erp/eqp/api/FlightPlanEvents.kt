package com.atomeng.erp.eqp.api

import com.atomeng.common.events.DomainEvent
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

/**
 * EQP 드론 비행계획 이벤트 (V0064, Notion 설계 아이디어 G). payload = 레코드 컴포넌트.
 * `eqp.flight-plan.completed` 는 AIP 드론 영상 파이프라인이 구독해 프레임 위치(GPS · 고도)를 계산할 비행 경로 읽기 모델을 만든다.
 * 필드는 aip 구독 계약(`DroneFlightCompleted`)과 같아야 한다 — erp-server DronePipelineIntegrationTest 가 JSON 왕복으로 확인.
 */
class FlightPlanEvents private constructor() {

    /**
     * eqp.flight-plan.completed — 승인된 계획의 실제 비행 기록(eqp.flight_log)을 남겨 COMPLETED 가 됨.
     * track = [[lng, lat, alt_m], …](비행 기록 원본, 시간 균등 표본으로 본다), 시각은 UTC.
     */
    @JvmRecord
    data class FlightPlanCompleted(
        val planId: UUID?,
        val flightLogId: UUID?,
        val projectId: UUID?,
        val equipmentId: UUID?,
        val pilotId: UUID?,
        val siteName: String?,
        val facilityName: String?,
        val startedAt: Instant?,
        val endedAt: Instant?,
        val maxAltM: BigDecimal?,
        val track: List<DoubleArray>?,
    ) : DomainEvent {
        override fun eventType(): String = TYPE
        override fun aggregateType(): String = "FlightPlan"
        override fun aggregateId(): UUID? = planId

        companion object {
            const val TYPE = "eqp.flight-plan.completed"
        }
    }
}
