package com.atomeng.erp.aip.api

import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

/**
 * AIP 구독 계약 — aip 는 다른 업무 모듈을 참조하지 않으므로(allowedDependencies = core::api) 받는 payload 를 여기 고정한다.
 * 보내는 쪽 이벤트와 필드가 같아야 한다 — erp-server DronePipelineIntegrationTest 가 JSON 왕복(알 수 없는 필드 = 실패)으로 확인.
 */
class AipSubscriptionContracts private constructor() {

    /** eqp.flight-plan.completed (V0064) — 드론 영상 프레임 위치 보간용 비행 경로(track = [[lng, lat, alt_m], …]) */
    @JvmRecord
    data class EqpFlightPlanCompleted(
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
    ) {
        companion object {
            const val TYPE: String = "eqp.flight-plan.completed"
        }
    }
}
