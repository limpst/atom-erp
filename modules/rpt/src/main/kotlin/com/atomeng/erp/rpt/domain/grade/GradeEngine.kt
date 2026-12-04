package com.atomeng.erp.rpt.domain.grade

import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.rpt.domain.RptCodes
import com.atomeng.erp.rpt.domain.grade.GradeResult.BuildingScore
import com.atomeng.erp.rpt.domain.grade.GradeResult.Evidence
import com.atomeng.erp.rpt.domain.grade.GradeResult.FloorScore
import com.atomeng.erp.rpt.domain.grade.GradeResult.MemberRating
import com.atomeng.erp.rpt.domain.snapshot.SnapshotDocument
import com.atomeng.erp.rpt.domain.snapshot.SnapshotDocument.Defect
import com.atomeng.erp.rpt.domain.snapshot.SnapshotDocument.MemberGroup
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Comparator
import java.util.TreeMap

/**
 * 부재 상태평가 → 시설물 안전등급 산정 (설계 06 B7.1, 06-IMPL Step 6). 부작용 없는 순수 함수 — 같은 입력 = 같은 결과.
 * - 지표: crack_width_mm(균열 최대폭) · spall_m2_per_member(Σ박리면적/부재 수, 4자리) ·
 *   rebar_exposure_ratio(철근노출 부재/부재 수, 4자리). 규칙(COND_RATING)에 "{부재}.{지표}" 항목이 있는 지표만 평가
 * - 분포 보정: 결함 부재 비율(4자리) &lt; extent.lt 이고 등급이 floor 보다 나쁘면 max(등급+delta, floor)
 * - 부재 등급 = 지표 중 최악. 층 = Σ(점수×가중치)/Σ가중치(존재 부재만, 6자리) · 동 = AVG 또는 AVG_WORST_BLEND(6자리)
 *   · 시설물 = 동 연면적 가중(3자리) → GRADE_BAND → 하한 규칙
 *
 * 기대값은 tools/rpt_golden_gen.py(Python Decimal 독립 구현)와 일치해야 한다(TC-RPT-001 골든).
 */
class GradeEngine {

    fun compute(doc: SnapshotDocument, rules: RuleTables): GradeResult {
        val groups: List<MemberGroup> = doc.memberGroups.stream().sorted(GROUP_ORDER).toList()
        if (groups.isEmpty()) {
            throw DomainException(RptCodes.INVALID, "부재 그룹이 없어 상태평가를 할 수 없습니다")
        }
        val ratings = ArrayList<MemberRating>()
        for (g in groups) {
            ratings.add(rate(g, doc.defects.stream().filter { d -> d.inGroup(g) }.toList(), rules))
        }
        // 층: 존재 부재 가중치 재정규화
        val byFloor: MutableMap<String, MutableMap<String, MutableList<MemberRating>>> = TreeMap()
        for (r in ratings) {
            byFloor.computeIfAbsent(r.buildingCode!!) { TreeMap() }
                .computeIfAbsent(r.floorCode!!) { ArrayList() }.add(r)
        }
        val floorScores = ArrayList<FloorScore>()
        val buildingScores = ArrayList<BuildingScore>()
        val areas = HashMap<String?, BigDecimal?>()
        doc.buildings.forEach { b -> areas[b.code] = b.grossAreaM2 }
        var weightedSum = BigDecimal.ZERO
        var areaSum = BigDecimal.ZERO
        for (be in byFloor.entries) {
            val fs = ArrayList<BigDecimal>()
            for (fe in be.value.entries) {
                var wsum = BigDecimal.ZERO
                var sum = BigDecimal.ZERO
                for (r in fe.value) {
                    wsum = wsum.add(r.weight)
                    sum = sum.add(r.score!!.multiply(r.weight))
                }
                val score = sum.divide(wsum, 6, RoundingMode.HALF_UP)
                fs.add(score)
                floorScores.add(FloorScore(be.key, fe.key, score))
            }
            val avg = fs.fold(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(fs.size.toLong()), 6, RoundingMode.HALF_UP)
            var bscore = avg
            if (rules.floorAgg.mode == "AVG_WORST_BLEND") {
                val w = rules.floorAgg.worstWeight!!
                val worst = fs.maxWith(Comparator.naturalOrder())
                bscore = BigDecimal.ONE.subtract(w).multiply(avg).add(w.multiply(worst)).setScale(6, RoundingMode.HALF_UP)
            }
            buildingScores.add(BuildingScore(be.key, bscore))
            val area = areas[be.key]
            if (area == null || area.signum() <= 0) {
                throw DomainException(RptCodes.INVALID, "동 연면적 없음(시설물 점수 가중): " + be.key)
            }
            weightedSum = weightedSum.add(bscore.multiply(area))
            areaSum = areaSum.add(area)
        }
        val facility = weightedSum.divide(areaSum, 3, RoundingMode.HALF_UP)
        var grade = rules.gradeOf(facility)
        val applied = ArrayList<String>()
        for (fr in rules.floorRules) {
            val hit = ratings.stream().anyMatch { r ->
                fr.memberTypes.contains(r.memberType) && Rating.of(r.rating).ordinal >= fr.rating.ordinal
            }
            if (hit && fr.minGrade.ordinal > grade.ordinal) {
                grade = fr.minGrade
                applied.add(fr.id)
            }
        }
        return GradeResult(rules.pinned(), java.util.List.copyOf(ratings), java.util.List.copyOf(floorScores),
            java.util.List.copyOf(buildingScores), facility, grade.name, java.util.List.copyOf(applied))
    }

    private fun rate(g: MemberGroup, ds: List<Defect>, rules: RuleTables): MemberRating {
        if (g.memberCount <= 0) {
            throw DomainException(RptCodes.INVALID, "부재 수는 1 이상: $g")
        }
        val n = BigDecimal.valueOf(g.memberCount.toLong())
        val affected = BigDecimal.valueOf(ds.mapNotNull { it.memberId }.distinct().size.toLong())
            .divide(n, 4, RoundingMode.HALF_UP)
        var worst = Rating.A
        val evidence = ArrayList<Evidence>()
        for (ind in INDICATORS) {
            val item = rules.item(g.memberType + "." + ind)
                ?: continue   // 이 부재유형에 적용하지 않는 지표
            val src: List<Defect>
            val value: BigDecimal
            when (ind) {
                "crack_width_mm" -> {
                    src = ofType(ds, "CRACK")
                    value = src.mapNotNull { it.widthMm }.maxWithOrNull(Comparator.naturalOrder()) ?: BigDecimal.ZERO
                }
                "spall_m2_per_member" -> {
                    src = ofType(ds, "SPALL")
                    value = src.mapNotNull { it.areaM2 }.fold(BigDecimal.ZERO, BigDecimal::add)
                        .divide(n, 4, RoundingMode.HALF_UP)
                }
                else -> {
                    src = ofType(ds, "REBAR_EXPOSURE")
                    value = BigDecimal.valueOf(src.mapNotNull { it.memberId }.distinct().size.toLong())
                        .divide(n, 4, RoundingMode.HALF_UP)
                }
            }
            val band = item.rate(value)
            var r = band.rating
            val ex = rules.extent
            if (ex != null && affected.compareTo(ex.lt) < 0 && r.ordinal > ex.floor.ordinal) {
                r = Rating.worse(r.shift(ex.delta), ex.floor)
            }
            worst = Rating.worse(worst, r)
            evidence.add(Evidence(ind, value, item.unit, r.code(), band.lt,
                src.stream().map { it.id }.sorted().toList()))
        }
        return MemberRating(g.buildingCode, g.floorCode, g.memberType, g.memberCount, worst.code(),
            rules.scores[worst], rules.weightOf(g.memberType), affected, java.util.List.copyOf(evidence))
    }

    companion object {
        @JvmField
        val INDICATORS: List<String> = java.util.List.of("crack_width_mm", "spall_m2_per_member", "rebar_exposure_ratio")

        private val GROUP_ORDER: Comparator<MemberGroup> =
            compareBy<MemberGroup>({ it.buildingCode!! }, { it.floorCode!! }, { it.memberType!! })

        private fun ofType(ds: List<Defect>, type: String): List<Defect> =
            ds.stream().filter { d -> type == d.defectType }.toList()
    }
}
