package com.atomeng.erp.eqp.adapter.out.hrq

import com.atomeng.erp.eqp.application.port.PilotQualificationPort
import com.atomeng.erp.eqp.application.port.PilotQualificationPort.Result
import com.atomeng.erp.eqp.application.port.PilotQualificationPort.Status
import com.atomeng.erp.hrq.api.PilotQualificationQuery
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Component

/**
 * 조종자 자격 실제 어댑터 (BR-EQP-007 · TC-EQP-011, 04 prompt bible P4-5 "어댑터는 hrq::api 만 부른다", 2026-12-03).
 * 판정(자격 종 · MTOW 구간 · 유효기간)은 HRQ([PilotQualificationQuery], 규칙 표 hrq.pilot_class_rule)가 한다. 이 어댑터는 결과만 옮긴다.
 * HRQ 조회 예외는 그대로 올린다 → DroneService 가 Fail-closed(422 EQP 조종자 확인 불가).
 *
 * 기본으로 켜진다(`atom.hrq.ports=hrq`, 생략 시). `atom.hrq.ports=stub` 이면 이 빈 대신 [StubPilotQualificationAdapter](운영 금지).
 */
@Component
@ConditionalOnProperty(prefix = "atom.hrq", name = ["ports"], havingValue = "hrq", matchIfMissing = true)
class HrqPilotQualificationAdapter(private val hrq: PilotQualificationQuery) : PilotQualificationPort {

    override fun check(pilotId: UUID?, mtowKg: BigDecimal?, on: LocalDate?): Result {
        val r = hrq.check(pilotId, mtowKg, on)
        return Result(if (r.valid) Status.VALID else Status.INVALID, r.reason + ": " + r.detail)
    }
}
