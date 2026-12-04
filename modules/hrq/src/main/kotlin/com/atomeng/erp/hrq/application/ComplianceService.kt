package com.atomeng.erp.hrq.application

import com.atomeng.erp.hrq.adapter.out.persistence.HrqJdbc
import com.atomeng.erp.hrq.domain.compliance.ComplianceEngine
import com.atomeng.erp.hrq.domain.compliance.ComplianceEngine.FieldResult
import java.time.Clock
import java.time.LocalDate
import java.util.LinkedHashMap
import java.util.TreeSet
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 등록요건 평가·예측 (03-IMPL Step 7, FR-HRQ-007). 규칙은 hrq.registration_rule(시행일 기반, ⚠️ 예시 시드).
 * forecast 는 실제 데이터(퇴사 예정·자격 만료·규칙 시행일) 변화점만 평가해 최초 미달일을 찾는다
 * (가상 이벤트 what-if 시나리오 저장은 Step 8).
 */
@Service
class ComplianceService(private val jdbc: HrqJdbc, private val clock: Clock) {

    @JvmRecord
    data class Evaluation(val date: LocalDate, val allSatisfied: Boolean, val fields: List<FieldResult>)

    @JvmRecord
    data class Forecast(
        val from: LocalDate,
        val to: LocalDate,
        val firstShortfall: LocalDate?,
        val shortage: Map<String, Int>,
        val series: List<Evaluation>,
    )

    @Transactional(readOnly = true)
    fun evaluate(date: LocalDate?): Evaluation {
        val d = date ?: HrqErrors.today(clock)
        val fields = ComplianceEngine.evaluateAll(jdbc.staffAt(d), jdbc.registrationRules(d))
        return Evaluation(d, fields.all { it.satisfied }, fields)
    }

    @Transactional(readOnly = true)
    fun forecast(from: LocalDate?, to: LocalDate?): Forecast {
        val f = from ?: HrqErrors.today(clock)
        val t = to ?: f.plusDays(365)
        val points = TreeSet<LocalDate>()
        points.add(f)
        points.addAll(jdbc.changePoints(f, t))
        val series = ArrayList<Evaluation>()
        var firstFail: Evaluation? = null
        for (d in points) {
            val e = evaluate(d)
            series.add(e)
            if (firstFail == null && !e.allSatisfied) {
                firstFail = e
            }
        }
        val shortage = LinkedHashMap<String, Int>()
        if (firstFail != null) {
            firstFail.fields.filter { x -> !x.satisfied }.forEach { x ->
                for ((g, n) in x.shortageByGrade()) {
                    shortage.merge(x.field + ":" + g, n) { a, b -> a + b }
                }
            }
        }
        return Forecast(f, t, firstFail?.date, shortage, series)
    }
}
