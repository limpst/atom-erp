package com.atomeng.erp.cst.application

import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.cst.adapter.out.persistence.CstJdbc
import com.atomeng.erp.cst.domain.evm.Distribution
import com.atomeng.erp.cst.domain.evm.EvmCalculator
import com.atomeng.erp.cst.domain.evm.EvmModels.AlertPolicy
import com.atomeng.erp.cst.domain.evm.EvmModels.Assessment
import com.atomeng.erp.cst.domain.evm.EvmModels.EvmInput
import com.atomeng.erp.cst.domain.evm.EvmModels.EvmResult
import com.atomeng.erp.cst.domain.evm.EvmModels.PlannedLine
import com.atomeng.erp.cst.domain.evm.EvmModels.WbsProgress
import com.atomeng.common.core.text.isBlankJava as jIsBlank
import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.databind.ObjectMapper
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * EVM 조회·스냅샷 (FR-CST-009·010·011, 08-IMPL Step 11 일부). 계산은 순수 도메인 [EvmCalculator].
 * 스냅샷은 실단가 AC 기준으로 저장하고, 실단가 열람 권한이 없는 사용자(PM 등)에는 표준단가 AC 로 다시 계산해 보여준다
 * (설계 A2 🔒, 08-IMPL Step 11 팁 "ac / ac_std 두 벌").
 */
@Service
class EvmService(
    private val jdbc: CstJdbc,
    private val om: ObjectMapper,
    private val actor: CurrentActor,
) {

    @JvmRecord
    data class EvmView(val projectId: UUID?, val asOf: LocalDate?, val acBasis: String, val result: EvmResult,
                       val assessment: Assessment, val budgetRevNo: Int,
                       /** V0073 외화환산손익(미실현) 누계 asOf 까지 — 이익(+) · 손실(−). AC · CV · EAC 계산에는 넣지 않는다 */
                       val fxRevaluationKrw: BigDecimal? = null)

    private val calc = EvmCalculator()

    @JvmRecord
    private data class Inputs(val real: EvmInput, val std: EvmInput, val revNo: Int)

    private fun inputs(projectId: UUID?, asOf: LocalDate): Inputs {
        val head = jdbc.approvedBudget(projectId).orElseThrow {
            DomainException(CstErrors.NOT_FOUND, "승인된 실행예산(Baseline)이 없습니다: $projectId")
        }
        val lines = jdbc.budgetLines(head.revisionId)
        val budgetByWbs = HashMap<UUID?, BigDecimal>()
        val planned = ArrayList<PlannedLine>()
        for (l in lines) {
            budgetByWbs.merge(l.wbsId, l.amount!!) { a, b -> a.add(b) }
            planned.add(PlannedLine(l.amount, l.plannedStart, l.plannedEnd, Distribution.valueOf(l.curve!!)))
        }
        val acByWbs = jdbc.actualCostByWbs(projectId, asOf)
        val wbsReal = ArrayList<WbsProgress>()
        val wbsStd = ArrayList<WbsProgress>()
        for (w in jdbc.wbsNodes(projectId)) {
            val budget = budgetByWbs[w.id] ?: continue   // 예산 없는 WBS(상위 노드 등)는 EV 에 기여하지 않음
            val pct = jdbc.latestProgress(w.id, asOf).orElse(BigDecimal.ZERO)
            val ac = acByWbs.getOrDefault(w.id, arrayOf(BigDecimal.ZERO, BigDecimal.ZERO))
            wbsReal.add(WbsProgress(w.code, budget, pct, ac[0]))
            wbsStd.add(WbsProgress(w.code, budget, pct, ac[1]))
        }
        val ac = jdbc.actualCost(projectId, asOf)
        val hist = jdbc.snapshotsBetween(projectId, asOf.minusDays(21), asOf)
        val slope = EvmCalculator.slopePerWeek(
            hist.stream().map { h -> ChronoUnit.DAYS.between(asOf.minusDays(21), h.asOf) }.toList(),
            hist.stream().map { it.cpi!! }.toList())
        val real = EvmInput(asOf, head.bacKrw, head.contractAmountKrw, planned, wbsReal, ac[0], slope)
        val std = EvmInput(asOf, head.bacKrw, head.contractAmountKrw, planned, wbsStd, ac[1], slope)
        return Inputs(real, std, head.revNo)
    }

    /** 계산 + 스냅샷 저장(실단가 기준, 같은 asOf 는 덮어씀) → 권한에 맞는 기준으로 응답 */
    @Transactional
    fun evaluate(projectId: UUID?, asOf: LocalDate, realCostVisible: Boolean): EvmView {
        val input = inputs(projectId, asOf)
        val real = calc.compute(input.real)
        val realA = calc.assess(real, input.real, AlertPolicy.defaults())
        val acStd = input.std.actualCost
        val v = HashMap<String, BigDecimal?>()
        v["bac"] = real.bac
        v["pv"] = real.pv
        v["ev"] = real.ev
        v["ac"] = real.ac
        v["cv"] = real.cv
        v["sv"] = real.sv
        v["cpi"] = real.cpi
        v["spi"] = real.spi
        v["eac"] = real.eac
        v["etc"] = real.etc
        v["vac"] = real.vac
        v["tcpi"] = real.tcpi
        jdbc.upsertSnapshot(projectId, asOf, v, acStd.setScale(0, RoundingMode.HALF_UP),
            realA.level.name, json(realA.alerts))
        if (realCostVisible) {
            return EvmView(projectId, asOf, "REAL", real, realA, input.revNo, jdbc.fxRevaluationTotal(projectId, asOf))
        }
        val std = calc.compute(input.std)
        return EvmView(projectId, asOf, "STANDARD", std, calc.assess(std, input.std, AlertPolicy.defaults()),
            input.revNo, jdbc.fxRevaluationTotal(projectId, asOf))
    }

    /**
     * 계산만(스냅샷 저장 없음) — 다통화 보기(MultiCurrencyService)용. 결과는 [evaluate] 의 응답과 같은 계산(KRW).
     * 호출자 트랜잭션 안에서 Baseline 없음(404)을 잡아 처리하므로 트랜잭션 annotation 을 두지 않는다.
     */
    fun calculate(projectId: UUID?, asOf: LocalDate, realCostVisible: Boolean): EvmView {
        val input = inputs(projectId, asOf)
        val basis = if (realCostVisible) input.real else input.std
        val r = calc.compute(basis)
        return EvmView(projectId, asOf, if (realCostVisible) "REAL" else "STANDARD", r,
            calc.assess(r, basis, AlertPolicy.defaults()), input.revNo, jdbc.fxRevaluationTotal(projectId, asOf))
    }

    /** 진척률 수동 보정 (FR-CST-009, BR-CST-013: 직전 대비 ±15%p 초과는 EXEC 만). 사유 필수 */
    @Transactional
    fun recordManualProgress(projectId: UUID?, wbsId: UUID?, asOf: LocalDate?, pct: BigDecimal?, reason: String?,
                             exec: Boolean): UUID {
        if (reason == null || reason.jIsBlank()) {
            throw DomainException(CstErrors.INVALID, "진척률 수동 보정 사유 필수")
        }
        if (pct == null || pct.signum() < 0 || pct.compareTo(BigDecimal.valueOf(100)) > 0) {
            throw DomainException(CstErrors.INVALID, "진척률 0~100")
        }
        val w = jdbc.wbs(wbsId).filter { x -> x.projectId!! == projectId }
            .orElseThrow { DomainException(CstErrors.NOT_FOUND, "프로젝트의 WBS 가 아닙니다: $wbsId") }
        val prev = jdbc.latestProgress(w.id, asOf).orElse(BigDecimal.ZERO)
        if (pct.subtract(prev).abs().compareTo(MANUAL_LIMIT_PCT_POINT) > 0 && !exec) {
            throw DomainException(CstErrors.PROGRESS_LIMIT,
                "직전 진척률(" + prev + "%) 대비 ±15%p 초과 보정은 EXEC 승인 필요(BR-CST-013)")
        }
        val id = UuidV7.next()
        jdbc.insertProgress(id, projectId, wbsId, asOf, pct, "MANUAL", null, reason, actor.actorIdOrSystem())
        return id
    }

    private fun json(o: Any): String =
        try {
            om.writeValueAsString(o)
        } catch (ex: JsonProcessingException) {
            throw IllegalStateException(ex)
        }

    companion object {
        @JvmField
        val MANUAL_LIMIT_PCT_POINT: BigDecimal = BigDecimal("15")
    }
}
