package com.atomeng.erp.hrq.api

import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

/**
 * 드론 조종자 자격 조회 (BR-EQP-007 · TC-EQP-011, 04-IMPL Step 11 — 2026-12-03 HRQ 실제 구현).
 * 자격 종별 판정(최대이륙중량 MTOW 구간 → 필요한 조종자 증명 종)은 HRQ 규칙 표 `hrq.pilot_class_rule`(V0071, 시행일 · 근거 · verified)이 맡는다.
 * 소비자: EQP 비행로그 등록(`eqp` 의 HRQ 어댑터가 이 조회만 부른다). 조회 장애는 예외로 알린다 → EQP 가 Fail-closed(422).
 */
interface PilotQualificationQuery {

    /**
     * 기준일([on], null 이면 오늘 KST) 에 조종자([pilotId] = 직원 id)가 MTOW [mtowKg] 기체를 조종할 자격이 있는가.
     * MTOW 가 null 이면 가장 높은 종을 요구한다(보수적). 판정할 규칙 행이 없으면 불가(NO_RULE).
     */
    fun check(pilotId: UUID?, mtowKg: BigDecimal?, on: LocalDate?): PilotCheck

    /**
     * 판정 결과.
     * @param reason VALID_CREDENTIAL · NOT_REQUIRED(증명 불필요 구간) · NO_CREDENTIAL · NOT_EMPLOYEE · RESIGNED · OUT_OF_RANGE · NO_RULE
     * @param requiredType 필요한 최소 종의 자격 코드(예: DRONE_PILOT_2), 불필요 · 판정 불가면 null
     * @param credentialId 근거 자격 기록 id(유효일 때)
     * @param ruleVerified 판정에 쓴 규칙 행이 법령 원문 대조를 마쳤는가(false 면 화면 · 로그에 "⚠️ 확인 필요")
     */
    @JvmRecord
    data class PilotCheck(
        val valid: Boolean,
        val reason: String,
        val requiredType: String?,
        val credentialId: UUID?,
        val ruleVerified: Boolean,
        val detail: String,
    )
}
