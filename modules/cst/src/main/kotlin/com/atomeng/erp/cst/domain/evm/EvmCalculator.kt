package com.atomeng.erp.cst.domain.evm

import com.atomeng.erp.cst.domain.evm.EvmModels.AlertLevel
import com.atomeng.erp.cst.domain.evm.EvmModels.AlertPolicy
import com.atomeng.erp.cst.domain.evm.EvmModels.Assessment
import com.atomeng.erp.cst.domain.evm.EvmModels.EacMethod
import com.atomeng.erp.cst.domain.evm.EvmModels.EvmAlert
import com.atomeng.erp.cst.domain.evm.EvmModels.EvmInput
import com.atomeng.erp.cst.domain.evm.EvmModels.EvmResult
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * EVM 엔진 (설계 B7.2, 08-IMPL Step 11) - 순수 도메인, BigDecimal 전용(NFR-CST-02).
 * - PV = sum(line.amount x F(asOf)), EV = sum(wbs.budget x pct/100), AC = 원장 합(입력)
 * - CPI = EV/AC, SPI = EV/PV (분모 0 이면 1), 표시값은 소수 3자리 HALF_UP
 * - EAC: 진척(EV/BAC) 20% 미만 -> AC + (BAC - EV) / 3주 CPI 기울기 < -0.02 -> AC + (BAC - EV)/(CPI x SPI)
 *   / 그 외 BAC/CPI. EAC 계산에는 반올림 전 CPI·SPI 를 쓴다(중간 반올림 누적 방지)
 * - TCPI = (BAC - EV)/(BAC - AC), BAC = AC 이면 정의되지 않음(null)
 */
class EvmCalculator {

    fun compute(input: EvmInput): EvmResult {
        val bac = input.bac
        var pv = BigDecimal.ZERO
        for (l in input.lines) {
            val start = l.plannedStart
            val end = l.plannedEnd
            if (start == null || end == null) {
                continue
            }
            pv = pv.add(l.amount.multiply(l.distribution.cdf(start, end, input.asOf), MC))
        }
        var ev = BigDecimal.ZERO
        for (w in input.wbs) {
            ev = ev.add(w.budget.multiply(w.pctComplete, MC).divide(HUNDRED, MC))
        }
        val ac = input.actualCost

        val cpiRaw = if (ac.signum() == 0) BigDecimal.ONE else ev.divide(ac, MC)
        val spiRaw = if (pv.signum() == 0) BigDecimal.ONE else ev.divide(pv, MC)
        val pct = if (bac.signum() == 0) BigDecimal.ZERO else ev.divide(bac, MC)

        val eac: BigDecimal
        val method: EacMethod
        if (pct.compareTo(EARLY) < 0 || cpiRaw.signum() == 0) {
            eac = ac.add(bac.subtract(ev))
            method = EacMethod.EARLY_REMAINING_AS_PLANNED
        } else if (input.cpiSlope3w.compareTo(SLOPE_DETERIORATING) < 0 && spiRaw.signum() != 0) {
            eac = ac.add(bac.subtract(ev).divide(cpiRaw.multiply(spiRaw, MC), MC))
            method = EacMethod.CPI_SPI_COMPOSITE
        } else {
            eac = bac.divide(cpiRaw, MC)
            method = EacMethod.BAC_OVER_CPI
        }
        val tcpi: BigDecimal? = if (bac.compareTo(ac) == 0) null
        else bac.subtract(ev).divide(bac.subtract(ac), 3, RoundingMode.HALF_UP)
        val bac0 = won(bac)
        val pv0 = won(pv)
        val ev0 = won(ev)
        val ac0 = won(ac)
        val eac0 = won(eac)
        return EvmResult(bac0, pv0, ev0, ac0, ev0.subtract(ac0), ev0.subtract(pv0),
            index(cpiRaw), index(spiRaw), eac0, eac0.subtract(ac0), bac0.subtract(eac0), tcpi, method)
    }

    /** 경보 판정: 지수·EAC 임계(B7.2) + 소진율-진척률 격차(A3.2-8) + WBS 예산 초과(B4 예시 WBS_OVERRUN). 최고 등급 채택 */
    fun assess(r: EvmResult, input: EvmInput, p: AlertPolicy): Assessment {
        val alerts = ArrayList<EvmAlert>()
        val contract = input.contractAmount
        if (r.cpi.compareTo(p.redCpi) < 0) {
            alerts.add(EvmAlert("CPI_LOW", AlertLevel.RED, null, "CPI " + r.cpi + " < " + p.redCpi, true))
        } else if (r.cpi.compareTo(p.yellowCpi) < 0) {
            alerts.add(EvmAlert("CPI_LOW", AlertLevel.YELLOW, null, "CPI " + r.cpi + " < " + p.yellowCpi, false))
        }
        if (r.spi.compareTo(p.redSpi) < 0) {
            alerts.add(EvmAlert("SPI_LOW", AlertLevel.RED, null, "SPI " + r.spi + " < " + p.redSpi, true))
        } else if (r.spi.compareTo(p.yellowSpi) < 0) {
            alerts.add(EvmAlert("SPI_LOW", AlertLevel.YELLOW, null, "SPI " + r.spi + " < " + p.yellowSpi, false))
        }
        if (contract.signum() > 0) {
            if (r.eac.compareTo(contract) > 0) {
                alerts.add(EvmAlert("EAC_OVER_CONTRACT", AlertLevel.RED, null, "EAC 가 계약금액 초과", true))
            } else if (r.eac.compareTo(contract.multiply(p.yellowEacRatio, MC)) > 0) {
                alerts.add(EvmAlert("EAC_NEAR_CONTRACT", AlertLevel.YELLOW, null,
                    "EAC 가 계약금액의 " + p.yellowEacRatio.multiply(HUNDRED).stripTrailingZeros().toPlainString()
                        + "% 초과", false))
            }
        }
        if (r.bac.signum() > 0) {
            val burnPct = r.ac.multiply(HUNDRED).divide(r.bac, MC)
            val progressPct = r.ev.multiply(HUNDRED).divide(r.bac, MC)
            if (burnPct.subtract(progressPct).compareTo(p.burnGapPctPoint) > 0) {
                alerts.add(EvmAlert("BURN_PROGRESS_GAP", AlertLevel.YELLOW, null,
                    "예산 소진율이 진척률보다 " + p.burnGapPctPoint + "%p 넘게 높음", true))
            }
        }
        for (w in input.wbs) {
            if (w.budget.signum() > 0 && w.actualCost.compareTo(w.budget.multiply(p.wbsOverrunRatio, MC)) > 0) {
                val ratio = w.actualCost.multiply(HUNDRED).divide(w.budget, 0, RoundingMode.HALF_UP)
                alerts.add(EvmAlert("WBS_OVERRUN", AlertLevel.YELLOW, w.wbsCode,
                    w.wbsCode + " 예산 대비 실적 " + ratio + "% (" + ratio.subtract(HUNDRED) + "% 초과)", true))
            }
        }
        var level = AlertLevel.GREEN
        for (a in alerts) {
            level = level.max(a.level)
        }
        return Assessment(level, java.util.List.copyOf(alerts))
    }

    companion object {
        private val MC = MathContext(20, RoundingMode.HALF_UP)
        private val HUNDRED: BigDecimal = BigDecimal.valueOf(100)
        private val EARLY = BigDecimal("0.20")
        private val SLOPE_DETERIORATING = BigDecimal("-0.02")

        /** 주당 CPI 기울기(최소제곱). days = 기준점으로부터 경과 일수, 2점 미만이면 0 */
        @JvmStatic
        fun slopePerWeek(days: List<Long>, cpis: List<BigDecimal>): BigDecimal {
            val n = Math.min(days.size, cpis.size)
            if (n < 2) {
                return BigDecimal.ZERO
            }
            var sx = BigDecimal.ZERO
            var sy = BigDecimal.ZERO
            for (i in 0 until n) {
                sx = sx.add(BigDecimal.valueOf(days[i]))
                sy = sy.add(cpis[i])
            }
            val nn = BigDecimal.valueOf(n.toLong())
            val mx = sx.divide(nn, MC)
            val my = sy.divide(nn, MC)
            var num = BigDecimal.ZERO
            var den = BigDecimal.ZERO
            for (i in 0 until n) {
                val dx = BigDecimal.valueOf(days[i]).subtract(mx)
                num = num.add(dx.multiply(cpis[i].subtract(my), MC))
                den = den.add(dx.multiply(dx, MC))
            }
            if (den.signum() == 0) {
                return BigDecimal.ZERO
            }
            return num.divide(den, MC).multiply(BigDecimal.valueOf(7)).setScale(4, RoundingMode.HALF_UP)
        }

        private fun won(v: BigDecimal): BigDecimal = v.setScale(0, RoundingMode.HALF_UP)

        private fun index(v: BigDecimal): BigDecimal = v.setScale(3, RoundingMode.HALF_UP)
    }
}
