package com.atomeng.erp.fac.domain.cycle

import com.atomeng.erp.fac.domain.model.FacTypes.Grade
import com.atomeng.erp.fac.domain.model.FacTypes.InspectionType
import com.atomeng.erp.fac.domain.model.FacTypes.SitbeopClass
import java.time.LocalDate
import java.util.Comparator
import java.util.LinkedHashMap
import java.util.Optional
import java.util.UUID

/**
 * 법정 점검주기 계산 엔진 (설계 02 B7.1, 02-IMPL Step 10, BR-FAC-006·007).
 *
 * 규칙은 전부 [RuleSource](DB 의 시행일 기반 규칙 테이블)에서 온다 — 주기 숫자 하드코딩 금지.
 *  1. 기준일 = 해당 유형 마지막 수행일과, 그 유형을 갈음(substitutes)하는 상위 점검 수행일 중 늦은 날
 *  2. 규칙 선택 시점 = 기준일(없으면 today) — 그 시점에 유효한 규칙. 등급 일치 규칙 우선, 없으면 등급 무관 규칙
 *  3. 도래일 = 기준일 + 주기(개월). 이력이 없으면 first_due_basis(사용승인일) + first_due_months
 *  4. 최신 등급이 바뀌면 같은 기준일에 새 등급 규칙이 적용되어 즉시 단축·연장된다
 *
 * 순수 도메인 로직(Spring 의존 없음).
 */
class InspectionCycleEngine(private val rules: RuleSource) {

    /** 규칙 조회 포트 */
    fun interface RuleSource {
        /** law·종별·유형 일치, grade 일치(또는 grade=null 이면 등급 무관 규칙), asOf 에 유효한 규칙 */
        fun findEffective(lawCode: String, facilityClass: String, grade: Grade?, type: InspectionType,
                          asOf: LocalDate): Optional<CycleRule>
    }

    @JvmRecord
    data class CycleRule(
        val id: UUID?,
        val ruleCode: String?,
        val lawCode: String?,
        val facilityClass: String?,
        val grade: Grade?,
        val type: InspectionType,
        val cycleMonths: Int,
        val firstDueBasis: String?,
        val firstDueMonths: Int?,
        val substitutes: List<InspectionType>,
        val effectiveFrom: LocalDate,
        val effectiveTo: LocalDate?,
        val legalReference: String?,
    )

    /** 계산 입력 — 분류·최신 등급·유형별 마지막 수행일 */
    @JvmRecord
    data class BuildingSnapshot(
        val buildingId: UUID?,
        val sitbeopClass: SitbeopClass?,
        val bmaTarget: Boolean,
        val approvalDate: LocalDate?,
        val latestGrade: Grade?,
        val lastPerformed: Map<InspectionType, LocalDate?>,
    )

    @JvmRecord
    data class DueCalculation(
        val type: InspectionType,
        val baseDate: LocalDate?,
        val dueDate: LocalDate,
        val rule: CycleRule,
        val trace: Map<String, Any?>,
    )

    fun compute(b: BuildingSnapshot, today: LocalDate): List<DueCalculation> {
        val out = ArrayList<DueCalculation>()
        for (type in listOf(InspectionType.REGULAR, InspectionType.DETAILED, InspectionType.PRECISION_DIAG,
            InspectionType.BMA_CHECK)) {
            val law: String
            val cls: String
            if (type == InspectionType.BMA_CHECK) {
                if (!b.bmaTarget) {
                    continue
                }
                law = "BMA"
                cls = "BMA"
            } else {
                if (b.sitbeopClass == null || b.sitbeopClass == SitbeopClass.NONE) {
                    continue
                }
                law = "SITBEOP"
                cls = b.sitbeopClass.name
            }
            calc(b, today, law, cls, type).ifPresent { out.add(it) }
        }
        return out
    }

    private fun calc(b: BuildingSnapshot, today: LocalDate, law: String, cls: String,
                     type: InspectionType): Optional<DueCalculation> {
        // 1) 기준일: 자기 유형 + 갈음하는 상위 유형 수행일 중 최신
        val own: LocalDate? = b.lastPerformed[type]
        var basis: LocalDate? = own
        var basisFrom: InspectionType? = if (own == null) null else type
        for (e in b.lastPerformed.entries) {
            val performed = e.value
            if (e.key == type || performed == null) {
                continue
            }
            val upper = select(law, cls, b.latestGrade, e.key, performed)
            if (upper.isPresent && upper.get().substitutes.contains(type)
                && (basis == null || performed.isAfter(basis))) {
                basis = performed
                basisFrom = e.key
            }
        }
        // 2) 규칙: 기준일 시점 유효 규칙
        val ruleDate = basis ?: today
        val found = select(law, cls, b.latestGrade, type, ruleDate)
        if (found.isEmpty) {
            return Optional.empty() // 해당 유형 비대상
        }
        val rule = found.get()
        // 3) 도래일
        val due: LocalDate
        val dueBasis: String
        if (basis != null) {
            due = basis.plusMonths(rule.cycleMonths.toLong())
            dueBasis = "LAST_PERFORMED"
        } else if ("APPROVAL_DATE" == rule.firstDueBasis && b.approvalDate != null) {
            val months = rule.firstDueMonths ?: rule.cycleMonths
            due = b.approvalDate.plusMonths(months.toLong())
            dueBasis = "APPROVAL_DATE"
        } else {
            return Optional.empty() // 기준일 없음 → 수기 확인 필요(도래 미생성)
        }
        val trace = LinkedHashMap<String, Any?>()
        trace["lawCode"] = law
        trace["facilityClass"] = cls
        trace["grade"] = b.latestGrade?.name
        trace["ruleId"] = rule.id!!.toString()
        trace["ruleCode"] = rule.ruleCode
        trace["cycleMonths"] = rule.cycleMonths
        trace["ruleEffectiveFrom"] = rule.effectiveFrom.toString()
        trace["dueBasis"] = dueBasis
        trace["basis"] = basis?.toString() ?: b.approvalDate?.toString()
        trace["basisFrom"] = basisFrom?.name
        trace["legalRef"] = rule.legalReference
        return Optional.of(DueCalculation(type, basis, due, rule, trace))
    }

    private fun select(law: String, cls: String, grade: Grade?, type: InspectionType,
                       asOf: LocalDate): Optional<CycleRule> {
        if (grade != null) {
            val exact = rules.findEffective(law, cls, grade, type, asOf)
            if (exact.isPresent) {
                return exact
            }
        }
        return rules.findEffective(law, cls, null, type, asOf)
    }

    companion object {
        /** 인메모리 RuleSource (단위 테스트·시뮬레이션용) */
        @JvmStatic
        fun inMemory(all: List<CycleRule>): RuleSource = RuleSource { law, cls, grade, type, asOf ->
            all.stream()
                .filter { r -> r.lawCode!! == law && r.facilityClass!! == cls && r.type == type }
                .filter { r -> if (grade == null) r.grade == null else grade == r.grade }
                .filter { r -> !r.effectiveFrom.isAfter(asOf) && (r.effectiveTo == null || r.effectiveTo.isAfter(asOf)) }
                .max(Comparator.comparing<CycleRule, LocalDate> { it.effectiveFrom })
        }
    }
}
