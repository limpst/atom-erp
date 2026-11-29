package com.atomeng.erp.fcd.application.port

import java.time.LocalDateTime
import java.util.UUID

/**
 * L2 맥락 · L3 이상점수 포트 — Python 서비스(atomeng_aip.fraud, 설계 B7.5.5 /v1/fraud/score, 800ms 타임아웃)를 호출한다.
 * 운영 어댑터: `HttpFraudServiceAdapter`(atom.fcd.aip.base-url 설정 시). 기본 · 테스트: 스텁(맥락 없음 · L3 DISABLED).
 *
 * 맥락이 없으면 L2 규칙은 '판정 보류'(위험 가산 없음) — 12-IMPL 리스크 표 "데이터 없음은 판정 보류".
 */
interface FraudServicePort {

    /** 채점 대상 거래(원천 값만 — 임직원 실명 · PAN 없음) */
    @JvmRecord
    data class TxnRef(
        val txnId: UUID?, val employeeId: UUID?, val cardId: UUID?, val approvedAt: LocalDateTime?, val merchantName: String?,
        val merchantId: UUID?, val amount: Double,
    )

    /** L2 맥락(ctx.* — 휴가 · 일정 · 출장 · 사전결재 · 정산 입력 등). 키는 룰셋 YAML 의 ctx 네임스페이스 이름 그대로 */
    fun context(txns: List<TxnRef>): Map<UUID, Map<String, Any?>>

    /** L3 결과 */
    @JvmRecord
    data class L3Result(val l3: Map<String, Any?>?, val status: String?, val modelVersion: String?) {
        companion object {
            @JvmField
            val DISABLED: L3Result = L3Result(java.util.Map.of(), "DISABLED", null)
        }
    }

    /** L3 이상점수(l3.* — s3 · rz · top …). tx 특징을 함께 보낸다(Python 서비스가 L1 특징을 재계산하지 않도록) */
    fun anomaly(txns: List<TxnRef>, txFeatures: Map<UUID, Map<String, Any?>>?): Map<UUID, L3Result>
}
