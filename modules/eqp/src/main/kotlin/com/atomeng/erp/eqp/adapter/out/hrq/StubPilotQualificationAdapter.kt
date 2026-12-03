package com.atomeng.erp.eqp.adapter.out.hrq

import com.atomeng.common.identity.ProductionGuards
import com.atomeng.erp.eqp.application.port.PilotQualificationPort
import com.atomeng.erp.eqp.application.port.PilotQualificationPort.Result
import com.atomeng.erp.eqp.application.port.PilotQualificationPort.Status
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.core.env.Environment
import org.springframework.stereotype.Component

/**
 * HRQ 연동 전 스텁 (04-IMPL 0.3: "Stub 구현(항상 VALID) + Feature flag eqp.drone.hrq-check=false").
 * `atom.eqp.drone.hrq-check=true` 인데 실제 HRQ 어댑터가 없으면 조회 불가 → EQP 가 Fail-closed(422) 로 처리한다.
 * EQP 는 hrq 모듈 타입에 의존하지 않는다(allowedDependencies = core::api). 실제 연동은 hrq::api 조회 포트 공개 후 어댑터 교체.
 *
 * 보안 검토 EQP-03 · SAL-08: 운영 프로필(prod · production)에서 이 스텁이 만들어지면 기동 실패(조종 자격 미검증 방지).
 */
@Component
@ConditionalOnProperty(prefix = "atom.hrq", name = ["ports"], havingValue = "stub") // 2026-12-03: 기본은 HrqPilotQualificationAdapter
class StubPilotQualificationAdapter(
    @Value("\${atom.eqp.drone.hrq-check:false}") hrqCheck: Boolean,
    env: Environment,
) : PilotQualificationPort {

    private val hrqCheck: Boolean

    init {
        if (ProductionGuards.isProd(env)) {
            throw IllegalStateException("운영 프로필(" + env.activeProfiles.joinToString(",") +
                ")에서 조종자 자격 확인 스텁(StubPilotQualificationAdapter)은 허용되지 않습니다 — " +
                "실제 HRQ 자격 조회 어댑터가 필요합니다(EQP-03 · SAL-08)")
        }
        this.hrqCheck = hrqCheck
    }

    override fun check(pilotId: UUID?, mtowKg: BigDecimal?, on: LocalDate?): Result {
        if (hrqCheck) {
            throw IllegalStateException("HRQ 조종자 자격 조회 어댑터 미연동")
        }
        return Result(Status.VALID, "STUB(hrq-check=false)")
    }
}
