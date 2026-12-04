package com.atomeng.erp.cst.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.erp.cst.adapter.out.persistence.CstJdbc
import com.atomeng.erp.cst.api.CstEvents
import com.atomeng.erp.cst.domain.shared.PeriodYm
import com.atomeng.common.core.text.isBlankJava as jIsBlank
import org.springframework.beans.factory.ObjectProvider
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

/**
 * 회계기간 (BR-CST-012, FR-CST-018 일부). 귀속월 결정: 요청 월이 CLOSED 면 다음 OPEN(또는 REOPENED) 월.
 * 마감 체크리스트(이번 단계): HRQ 월 마감 수신 + 인·일 대사 MATCHED. 경비·입금 항목은 Step 7·10 이후.
 * 외화 환율 관문(묶음 V): 체크리스트를 통과한 뒤, 외화 계약 프로젝트 통화에 말일 유효 환율이 없으면 409 CST-409-041(빠진 통화 · 프로젝트 목록).
 */
@Service
class PeriodService(
    private val jdbc: CstJdbc,
    private val outbox: OutboxPublisher,
    private val audit: AuditLog,
    private val actor: CurrentActor,
    /** 월 마감 외화환산 평가(V0073) — FxRevaluationService → CostLedgerService → PeriodService 순환을 피하려고 늦게 꺼낸다 */
    private val fxRevaluation: ObjectProvider<FxRevaluationService>,
) {

    /** fxRevaluations = 마감 때 그 달 말일로 평가한 외화 계약 프로젝트 결과(V0073, 마감 못 하면 빈 목록) */
    @JvmRecord
    data class CloseResult(val periodYm: String, val closed: Boolean, val blockers: List<String>,
                           val fxRevaluations: List<Map<String, Any?>> = java.util.List.of())

    /** 귀속월: requested 부터 CLOSED 가 아닌 첫 월 (월 파티션·기간 행 보장 포함) */
    @Transactional(propagation = Propagation.MANDATORY)
    fun attribution(requested: PeriodYm): PeriodYm {
        var p = requested
        repeat(120) {
            jdbc.ensurePartition(p.value())
            if ("CLOSED" != jdbc.periodStatus(p.value()).orElse("OPEN")) {
                return p
            }
            p = p.next()
        }
        throw DomainException(CstErrors.PERIOD_STATE, "열린 회계월을 찾을 수 없습니다: $requested")
    }

    @Transactional
    fun close(ym: String?): CloseResult {
        val p = CstErrors.period(ym)
        jdbc.ensurePartition(p.value())
        val status = jdbc.lockPeriod(p.value()).orElse("OPEN")
        if ("CLOSED" == status) {
            throw DomainException(CstErrors.PERIOD_STATE, "$ym 은 이미 마감되었습니다")
        }
        val blockers = ArrayList<String>()
        val period = jdbc.period(p.value()).orElseThrow()
        if (period.hrqClosedAt == null) {
            blockers.add("HRQ_MONTH_NOT_CLOSED")
        }
        val recon: String? = jdbc.latestReconciliation(p.value()).map { r -> r["status"] as String? }.orElse(null)
        if ("MATCHED" != recon) {
            blockers.add(if (recon == null) "MANDAY_NOT_RECONCILED" else "MANDAY_RECONCILIATION_MISMATCH")
        }
        if (blockers.isNotEmpty()) {
            return CloseResult(p.value(), false, java.util.List.copyOf(blockers))
        }
        val fxSvc = fxRevaluation.getIfAvailable()
        // 묶음 V(2026-12-04, 사용자 결정): 외화 계약 프로젝트 통화에 평가일(그 달 말일) 유효 환율이 없으면 마감하지 않는다(409).
        // 예전에는 SKIPPED_NO_RATE 로 남기고 통과시켜, 환산손익이 빠진 채 달이 닫혔다
        if (fxSvc != null) {
            val missing = fxSvc.missingRatesForPeriodClose(p)
            if (missing.isNotEmpty()) {
                val names = missing.joinToString(", ") { m ->
                    "${m["currency"]}(" + (m["projects"] as List<*>).joinToString(" · ") { x -> "${(x as Map<*, *>)["projectNo"]}" } + ")"
                }
                throw DomainException(CstErrors.FX_CLOSE_RATE_MISSING,
                    "$ym 말일(${p.lastDay()}) 유효 환율이 없는 외화 통화가 있어 마감할 수 없습니다: $names — " +
                        "말일 전 ${fxSvc.closeRateMaxAgeDays()}일 안의 환율을 먼저 넣으세요")
                    .with("periodYm", p.value()).with("valuationDate", p.lastDay().toString())
                    .with("maxAgeDays", fxSvc.closeRateMaxAgeDays()).with("missingRates", missing)
            }
        }
        // V0073: 마감 직전(아직 OPEN) 그 달 말일 기준 외화환산손익을 그 달에 기록한다
        val fxResults: List<Map<String, Any?>> = fxSvc?.revalueForPeriodClose(p) ?: java.util.List.of()
        jdbc.closePeriod(p.value(), actor.actorIdOrSystem())
        jdbc.ensurePartition(p.next().value())
        outbox.publish(CstEvents.PeriodClosed(p.value()))
        val after = LinkedHashMap<String, Any?>()
        after["periodYm"] = p.value()
        after["status"] = "CLOSED"
        audit.append("CST", AuditLog.Action.APPROVE, "AccountingPeriod", null, java.util.Map.of("status", status), after)
        return CloseResult(p.value(), true, java.util.List.of(), fxResults)
    }

    @Transactional
    fun reopen(ym: String?, reason: String?) {
        val p = CstErrors.period(ym)
        if (reason == null || reason.jIsBlank()) {
            throw DomainException(CstErrors.INVALID, "재오픈 사유 필수")
        }
        val status = jdbc.lockPeriod(p.value()).orElse("OPEN")
        if ("CLOSED" != status) {
            throw DomainException(CstErrors.PERIOD_STATE, "$ym 은 마감 상태가 아닙니다($status)")
        }
        jdbc.reopenPeriod(p.value(), reason, actor.actorIdOrSystem())
        audit.append("CST", AuditLog.Action.UPDATE, "AccountingPeriod", null, java.util.Map.of("status", "CLOSED"),
            java.util.Map.of("periodYm", p.value(), "status", "REOPENED", "reason", reason))
    }
}
