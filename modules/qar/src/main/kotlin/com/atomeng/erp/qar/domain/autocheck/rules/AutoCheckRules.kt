package com.atomeng.erp.qar.domain.autocheck.rules

import com.atomeng.erp.qar.domain.autocheck.AutoCheckRule
import com.atomeng.erp.qar.domain.autocheck.Finding
import com.atomeng.erp.qar.domain.autocheck.NumberExtractor
import com.atomeng.erp.qar.domain.autocheck.NumberExtractor.Mention
import com.atomeng.erp.qar.domain.autocheck.ReviewContext
import com.atomeng.erp.qar.domain.autocheck.ReviewContext.Photo
import com.atomeng.erp.qar.domain.autocheck.ReviewContext.QuantityRow
import com.atomeng.erp.qar.domain.autocheck.RuleParams
import com.atomeng.common.core.text.isBlankJava
import com.atomeng.common.core.text.stripJava
import com.atomeng.erp.rpt.api.RptRevisionQuery.Block
import com.atomeng.erp.rpt.api.RptRevisionQuery.Defect
import com.atomeng.erp.rpt.api.RptRevisionQuery.Grade
import com.atomeng.erp.rpt.api.RptRevisionQuery.MemberRating
import com.atomeng.erp.rpt.api.RptRevisionQuery.Section
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.util.TreeMap
import java.util.TreeSet
import java.util.regex.Pattern

/**
 * AUTO-CHECK 규칙 15종 (설계 A4.1 · 07-IMPL Step 4 · 5). AC-HRQ-002(참여자 = 현장 출입 로그)는 FLD 출입 모듈이 없어 제외.
 * 원천이 다른 모듈(HRQ 자격 · FLD 사진 · FAC 이력 · 재료시험)인 규칙은 [ReviewContext.ExternalEvidence] 가 null 이면
 * INFO(원천 미연동 — 수동 확인)로 남기고, 값이 오면 설계 판정을 그대로 수행한다.
 */
class AutoCheckRules private constructor() {

    // ------------------------------------------------------------------ AC-NUM-001

    /** 본문 수치 vs 결함물량표 · 스냅샷 (TC-QAR-003, B7.3) */
    internal class AcNum001 : AutoCheckRule {
        override fun id(): String = "AC-NUM-001"

        override fun evaluate(ctx: ReviewContext, params: RuleParams): List<Finding> {
            val out = mutableListOf<Finding>()
            val rows = ctx.quantityRows()
            val totalDefects = ctx.defects().size
            val language = ctx.language()
            val ko = language == null || language.equals("ko", ignoreCase = true)
            for (b in ctx.blocks()) {
                // 1) 바인딩 문장: 스냅샷 경로 직접 대조(정확 일치 — 수동 변조 의심)
                if (b.boundValues.isNotEmpty()) {
                    // 번역 언어: rpt 가 실은 구조화 값(경로 · 값 · 위치)으로 비교 — 문구 틀(언어)과 무관(묶음 AD)
                    checkBoundValues(ctx, b, totalDefects, out)
                } else if (b.bound.contains("defects.length")) {
                    if (ko) {
                        val m = BOUND_COUNT.matcher(b.text)
                        if (m.find() && Integer.parseInt(m.group(1)) != totalDefects) {
                            out.add(Finding.of(ctx.textAnchor(b, m.start(), m.end()), mapOf("kind" to "snapshot",
                                "path" to "defects.length"), totalDefects.toString(), m.group(1),
                                "바인딩 값이 스냅샷과 다릅니다(수동 변조 의심)"))
                        }
                    } else {
                        out.add(Finding.info(ctx.blockAnchor(b),
                            "바인딩 수치의 구조화 값이 없어 자동 비교하지 못했습니다(언어 $language, 다시 compose 하면 생김) — 수동 확인"))
                    }
                }
                if (!narrative(b)) {
                    continue
                }
                // 2) 자유 텍스트 수치: 문맥(층 · 부재 · 결함유형) → 물량표 셀 → 비교. ko 는 예전 추출기 그대로, en · vi 는 언어별 낱말
                val mentions = NumberExtractor.extract(b.text, language)
                if (mentions == null) {
                    val text = b.text   // 다른 모듈 property 라 smart cast 불가 → 지역 변수
                    if (text != null && DIGIT.matcher(text).find()) {
                        out.add(Finding.info(ctx.blockAnchor(b),
                            "본문 수치 자동 비교를 지원하지 않는 언어입니다($language) — 수동 확인"))
                    }
                    continue
                }
                for (m in mentions) {
                    when (m.unit) {
                        NumberExtractor.Unit.COUNT -> checkCount(ctx, params, b, m, rows, totalDefects, out)
                        NumberExtractor.Unit.M -> checkLength(ctx, params, b, m, rows, out)
                        NumberExtractor.Unit.MM -> checkWidth(ctx, params, b, m, out)
                        else -> {}
                    }
                }
            }
            return out
        }

        private fun checkCount(ctx: ReviewContext, p: RuleParams, b: Block, m: Mention, rows: List<QuantityRow>,
                               total: Int, out: MutableList<Finding>) {
            val tol = p.decimal("countTolerance", BigDecimal.ZERO)
            if (m.total && (m.defectType == null || m.raw.endsWith("건"))) {
                if (!m.matches(BigDecimal.valueOf(total.toLong()), tol)) {
                    out.add(Finding.of(ctx.textAnchor(b, m.start, m.end), mapOf("kind" to "snapshot",
                        "path" to "defects.length"), total.toString() + "건", m.raw, "본문 결함 총수가 스냅샷과 다릅니다"))
                }
            } else if (m.hasLocation()) {
                val cells = rows.filter { r ->
                    r.floorCode == m.floor && r.memberType == m.member && r.defectType == m.defectType
                }
                if (cells.isEmpty()) {
                    out.add(Finding.of(ctx.textAnchor(b, m.start, m.end), mapOf("kind" to "quantityTable",
                        "key" to "*/" + m.floor + "/" + m.member + "/" + m.defectType), "0개소", m.raw,
                        "본문 수치에 해당하는 결함물량표 행이 없습니다(%s %s %s)".format(m.floor, m.member, m.defectType)))
                    return
                }
                val expected = cells.mapNotNull { r -> ReviewContext.num(r.count) }
                    .fold(BigDecimal.ZERO) { acc, x -> acc.add(x) }
                if (!m.matches(expected, tol)) {
                    out.add(Finding.of(ctx.textAnchor(b, m.start, m.end), ctx.quantityCellRef(cells[0], "count"),
                        plain(expected) + "개소", m.raw,
                        "본문 수치와 결함물량표가 다릅니다 (%s)".format(cells[0].key())))
                }
            } else {
                out.add(Finding.info(ctx.textAnchor(b, m.start, m.end), "근거 미확인 수치: " + m.raw))
            }
        }

        private fun checkLength(ctx: ReviewContext, p: RuleParams, b: Block, m: Mention, rows: List<QuantityRow>,
                                out: MutableList<Finding>) {
            if (!m.hasLocation()) {
                out.add(Finding.info(ctx.textAnchor(b, m.start, m.end), "근거 미확인 수치: " + m.raw))
                return
            }
            val cells = rows.filter { r ->
                r.floorCode == m.floor && r.memberType == m.member && r.defectType == m.defectType
            }
            val expected = cells.mapNotNull { r -> ReviewContext.num(r.lengthM) }
                .fold(BigDecimal.ZERO) { acc, x -> acc.add(x) }
            if (cells.isEmpty() || !m.matches(expected, p.decimal("lengthToleranceM", BigDecimal("0.01")))) {
                out.add(Finding.of(ctx.textAnchor(b, m.start, m.end),
                    if (cells.isEmpty()) mapOf("kind" to "quantityTable") else ctx.quantityCellRef(cells[0], "lengthM"),
                    plain(expected) + "m", m.raw, "본문 길이와 결함물량표가 다릅니다"))
            }
        }

        private fun checkWidth(ctx: ReviewContext, p: RuleParams, b: Block, m: Mention, out: MutableList<Finding>) {
            if (m.floor == null || m.member == null) {
                out.add(Finding.info(ctx.textAnchor(b, m.start, m.end), "근거 미확인 수치: " + m.raw))
                return
            }
            val tol = p.decimal("widthToleranceMm", BigDecimal.ZERO)
            val cands = ctx.defects().filter { d ->
                m.floor == d.floorCode && m.member == d.memberType && d.widthMm != null
            }
            val any = cands.any { d -> m.matches(d.widthMm, tol) }
            if (!any) {
                out.add(Finding.of(ctx.textAnchor(b, m.start, m.end), mapOf("kind" to "snapshot",
                    "path" to "defects[floor=%s,member=%s].widthMm".format(m.floor, m.member)),
                    cands.map { d -> plain(d.widthMm) + "mm" }.distinct().toString(), m.raw,
                    "본문 균열폭이 스냅샷 측정값에 없습니다"))
            }
        }

        /**
         * 구조화 바인딩 값: ① 본문의 그 위치 글자 = 값(다르면 잠금 본문이 바뀐 것 — 수동 변조 의심)
         * ② `defects.length` 값 = 스냅샷 결함 수. 둘 다 BLOCKING, 메시지 · 기대값 모양은 ko 바인딩 검사와 같다.
         */
        private fun checkBoundValues(ctx: ReviewContext, b: Block, totalDefects: Int, out: MutableList<Finding>) {
            val text = b.text ?: ""
            for (v in b.boundValues) {
                val inRange = v.start >= 0 && v.end <= text.length && v.start < v.end
                val anchor = if (inRange) ctx.textAnchor(b, v.start, v.end) else ctx.blockAnchor(b)
                val shown = if (inRange) text.substring(v.start, v.end) else null
                if (shown == null || shown != v.value) {
                    out.add(Finding.of(anchor, mapOf("kind" to "snapshot", "path" to v.path), v.value, shown ?: "위치 없음",
                        "바인딩 값 위치의 본문이 구조화 값과 다릅니다(수동 변조 의심)"))
                    continue
                }
                if ("defects.length" == v.path && v.value?.toIntOrNull() != totalDefects) {
                    out.add(Finding.of(anchor, mapOf("kind" to "snapshot", "path" to "defects.length"),
                        totalDefects.toString(), v.value, "바인딩 값이 스냅샷과 다릅니다(수동 변조 의심)"))
                }
            }
        }

        companion object {
            private val BOUND_COUNT: Pattern = Pattern.compile("결함\\s*(\\d+)\\s*건")
            private val DIGIT: Pattern = Pattern.compile("\\d")
        }
    }

    // ------------------------------------------------------------------ AC-NUM-002

    /** 결함물량표 = 스냅샷 결함 재집계(원 값 합산 후 반올림), 단위 열 일관성 */
    internal class AcNum002 : AutoCheckRule {
        override fun id(): String = "AC-NUM-002"

        override fun evaluate(ctx: ReviewContext, params: RuleParams): List<Finding> {
            val out = mutableListOf<Finding>()
            val table = ctx.quantityTable()
            if (table.isEmpty) {
                out.add(Finding.of(ctx.sectionAnchor(ReviewContext.QUANTITY_SECTION), null, "결함물량표", "없음",
                    "결함물량표가 없습니다"))
                return out
            }
            val t = table.get()
            // rpt Block.columns 원소는 nullable. Java 판 cols.get(i).contains(..) 는 null 이면 NPE → 같은 자리에서 !!
            val cols: List<String?> = t.columns
            if (cols.size < 7 || !cols[5]!!.contains("(m)") || !(cols[6]!!.contains("(m²)") || cols[6]!!.contains("(㎡)"))) {
                out.add(Finding.of(ctx.blockAnchor(t), null, "길이(m) · 면적(m²)", cols.joinToString(","),
                    "물량표 단위 열이 일관되지 않습니다"))
            }
            val scale = params.integer("scale", 2)
            val expected = TreeMap<String, Array<BigDecimal>>()
            for (d in ctx.defects()) {
                val key = d.buildingCode + "/" + d.floorCode + "/" + d.memberType + "/" + d.defectType
                val acc = expected.computeIfAbsent(key) { arrayOf(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO) }
                acc[0] = acc[0].add(BigDecimal.ONE)
                acc[1] = acc[1].add(d.lengthM ?: BigDecimal.ZERO)
                acc[2] = acc[2].add(d.areaM2 ?: BigDecimal.ZERO)
            }
            val seen = hashSetOf<String>()
            for (r in ctx.quantityRows()) {
                seen.add(r.key())
                val e = expected[r.key()]
                if (e == null) {
                    out.add(Finding.of(ctx.blockAnchor(t), ctx.quantityCellRef(r, "row"), "행 없음", r.key(),
                        "스냅샷에 없는 물량표 행입니다"))
                    continue
                }
                compare(ctx, out, t, r, "count", e[0].setScale(0, RoundingMode.HALF_UP), r.count)
                compare(ctx, out, t, r, "lengthM", e[1].setScale(scale, RoundingMode.HALF_UP), r.lengthM)
                compare(ctx, out, t, r, "areaM2", e[2].setScale(scale, RoundingMode.HALF_UP), r.areaM2)
            }
            for (k in expected.keys) {
                if (!seen.contains(k)) {
                    out.add(Finding.of(ctx.blockAnchor(t), mapOf("kind" to "quantityTable", "key" to k), k, "누락",
                        "스냅샷 결함이 물량표에 빠졌습니다"))
                }
            }
            return out
        }

        companion object {
            private fun compare(ctx: ReviewContext, out: MutableList<Finding>, t: Block, r: QuantityRow, field: String,
                                expected: BigDecimal, actual: String?) {
                val a = ReviewContext.num(actual)
                if (a == null || a.compareTo(expected) != 0) {
                    out.add(Finding.of(ctx.blockAnchor(t), ctx.quantityCellRef(r, field), plain(expected), actual,
                        "물량표 %s 재계산 값이 다릅니다 (%s)".format(field, r.key())))
                }
            }
        }
    }

    // ------------------------------------------------------------------ AC-GRD-001 · 002 · 003

    internal class AcGrd001 : AutoCheckRule {
        override fun id(): String = "AC-GRD-001"

        override fun evaluate(ctx: ReviewContext, params: RuleParams): List<Finding> {
            val out = mutableListOf<Finding>()
            val g: Grade? = ctx.content.grade
            val anchor = ctx.sectionAnchor("ch6.condition")
            if (g == null) {
                out.add(Finding.of(anchor, null, "상태평가 결과", "없음", "등급 산정(compose) 전입니다"))
                return out
            }
            val byKey = hashMapOf<String, MemberRating>()
            g.members.forEach { m -> byKey[m.buildingCode + "/" + m.floorCode + "/" + m.memberType] = m }
            for (grp in ctx.content.memberGroups) {
                val key = grp.buildingCode + "/" + grp.floorCode + "/" + grp.memberType
                if (!byKey.containsKey(key)) {
                    out.add(Finding.of(anchor, mapOf("kind" to "memberGroup", "key" to key), "상태평가(조사 완료)", "없음",
                        "부재 그룹 상태평가(결함 0건이면 조사 완료 표시)가 없습니다: " + key))
                }
            }
            for (m in g.members) {
                if ("a" != m.rating && (m.evidenceCount == 0 || m.evidenceDefectIds.isEmpty())) {
                    out.add(Finding.of(anchor, mapOf("kind" to "memberRating", "key" to m.buildingCode + "/" +
                        m.floorCode + "/" + m.memberType), "판정 근거(결함)", "없음",
                        "부재 등급 " + m.rating + " 의 판정 근거가 없습니다"))
                }
            }
            return out
        }
    }

    internal class AcGrd002 : AutoCheckRule {
        override fun id(): String = "AC-GRD-002"

        override fun evaluate(ctx: ReviewContext, params: RuleParams): List<Finding> {
            val out = mutableListOf<Finding>()
            val g: Grade? = ctx.content.grade
            val anchor = ctx.sectionAnchor("ch6.condition")
            if (g == null || g.finalGrade == null) {
                out.add(Finding.of(anchor, mapOf("kind" to "grade", "field" to "finalGrade"), "책임기술자 확정 등급", "미확정",
                    "최종 등급이 확정되지 않았습니다"))
                return out
            }
            // Java 판 g.finalGrade().equals(..) — null 이면 NPE(규칙 오류) → 같은 동작으로 !!
            if (!g.finalGrade!!.equals(g.computedGrade)) {
                val min = params.integer("minReasonChars", 100)
                val overrideReason = g.overrideReason   // 다른 모듈 property 라 smart cast 불가 → 지역 변수(같은 판정)
                val reason = if (overrideReason == null) "" else overrideReason.stripJava()
                if (reason.codePointCount(0, reason.length) < min || g.overrideEvidence.isEmpty()) {
                    out.add(Finding.of(anchor, mapOf("kind" to "grade", "field" to "overrideReason"),
                        "사유 " + min + "자 이상 + 근거 결함 1건 이상", reason.length.toString() + "자 · 근거 " +
                            g.overrideEvidence.size,
                        "산정(%s)과 다른 최종 등급(%s)의 override 근거가 부족합니다".format(g.computedGrade, g.finalGrade)))
                }
                val known = hashSetOf<String?>()
                ctx.defects().forEach { d -> known.add(d.id) }
                for (e in g.overrideEvidence) {
                    if (!known.contains(e)) {
                        out.add(Finding.of(anchor, ReviewContext.defectRef(e), "스냅샷 결함", e,
                            "override 근거 결함이 스냅샷에 없습니다: " + e))
                    }
                }
            }
            return out
        }
    }

    internal class AcGrd003 : AutoCheckRule {
        override fun id(): String = "AC-GRD-003"

        override fun evaluate(ctx: ReviewContext, params: RuleParams): List<Finding> {
            val h = ctx.evidence.gradeHistory ?: return listOf(Finding.unconnected("FAC 등급 이력"))
            val g: Grade? = ctx.content.grade
            // finalGrade 는 다른 모듈 property 라 smart cast 불가 → 지역 변수로 같은 null 판정
            val finalGrade = g?.finalGrade
            if (g == null || finalGrade == null || h.previousGrade == null) {
                return listOf()
            }
            if (finalGrade < h.previousGrade && h.repairsSince == 0) {
                return listOf(Finding.of(ctx.sectionAnchor("ch6.condition"), mapOf("kind" to "fac",
                    "field" to "gradeHistory"), "보수보강 이력 1건 이상", "0건",
                    "직전 회차(%s, %s) 대비 등급이 %s 로 개선되었으나 보수보강 이력이 없습니다".format(h.previousGrade,
                        h.previousOn, g.finalGrade)))
            }
            return listOf()
        }
    }

    // ------------------------------------------------------------------ AC-PHO-001 · 002

    internal class AcPho001 : AutoCheckRule {
        override fun id(): String = "AC-PHO-001"

        override fun evaluate(ctx: ReviewContext, params: RuleParams): List<Finding> {
            val photos: List<Photo> = ctx.evidence.photos ?: return listOf(Finding.unconnected("FLD 사진대지"))
            val out = mutableListOf<Finding>()
            val required = HashSet(params.strings("requiredDefectTypes"))
            val withPhoto = hashSetOf<String?>()
            photos.forEach { ph -> withPhoto.add(ph.defectId) }
            val defectIds = hashSetOf<String?>()
            for (d in ctx.defects()) {
                defectIds.add(d.id)
                if ((required.isEmpty() || required.contains(d.defectType)) && !withPhoto.contains(d.id)) {
                    out.add(Finding.of(null, ReviewContext.defectRef(d.id), "사진 1장 이상", "0장", "사진 없는 결함: " + d.id))
                }
            }
            for (ph in photos) {
                if (!defectIds.contains(ph.defectId)) {
                    out.add(Finding.of(null, mapOf("kind" to "photo", "photoNo" to ph.photoNo.toString()), "결함 번호",
                        ph.defectId.toString(), "사진대지 번호가 결함 번호와 맞지 않습니다: " + ph.photoNo))
                }
            }
            return out
        }
    }

    internal class AcPho002 : AutoCheckRule {
        override fun id(): String = "AC-PHO-002"

        override fun evaluate(ctx: ReviewContext, params: RuleParams): List<Finding> {
            val photos: List<Photo> = ctx.evidence.photos ?: return listOf(Finding.unconnected("FLD 사진 EXIF"))
            val out = mutableListOf<Finding>()
            // Java 판 ctx.content().revision().inspectionDate() 를 바로 역참조 — null 이면 같은 NPE
            val insp: LocalDate = ctx.content.revision!!.inspectionDate!!
            val from = insp.minusDays(params.integer("maxSurveyDays", 90).toLong())
            val bySha = mutableMapOf<String, MutableSet<String?>>()
            for (ph in photos) {
                val taken = ph.takenOn
                if (taken != null && (taken.isAfter(insp) || taken.isBefore(from))) {
                    out.add(Finding.of(null, mapOf("kind" to "photo", "photoNo" to ph.photoNo.toString()),
                        "$from ~ $insp", taken.toString(), "촬영일이 현장조사 기간 밖입니다(재사용 의심)"))
                }
                if (ph.sha256 != null) {
                    bySha.computeIfAbsent(ph.sha256) { TreeSet() }.add(ph.defectId)
                }
            }
            bySha.forEach { (sha, ids) ->
                if (ids.size > 1) {
                    out.add(Finding.of(null, mapOf("kind" to "photo", "sha256" to sha), "결함별 고유 사진", ids.toString(),
                        "같은 사진(해시)이 서로 다른 결함에 쓰였습니다"))
                }
            }
            return out
        }
    }

    // ------------------------------------------------------------------ AC-EQP-001 · AC-HRQ-001

    /** 측정 장비 검교정 — RPT 가 eqp::api 로 측정일 기준 재판정한 값(조회 시점 이력 반영, TC-QAR-004) */
    internal class AcEqp001 : AutoCheckRule {
        override fun id(): String = "AC-EQP-001"

        override fun evaluate(ctx: ReviewContext, params: RuleParams): List<Finding> {
            val out = mutableListOf<Finding>()
            for (d in ctx.defects()) {
                if (d.calibrationValid == false) {
                    val src = mutableMapOf<String, Any?>()
                    src["kind"] = "measurement"
                    src["defectId"] = d.id
                    src["module"] = "eqp"
                    src["equipmentId"] = d.equipmentId
                    out.add(Finding.of(ctx.sectionAnchor(ReviewContext.QUANTITY_SECTION), src,
                        "측정일(" + d.measuredOn + ") 유효 검교정", "무효(" + d.calibrationReason + ")",
                        "검교정 무효 장비로 측정된 값입니다: " + d.id))
                }
            }
            return out
        }
    }

    internal class AcHrq001 : AutoCheckRule {
        override fun id(): String = "AC-HRQ-001"

        override fun evaluate(ctx: ReviewContext, params: RuleParams): List<Finding> {
            val q = ctx.evidence.qualifications ?: return listOf(Finding.unconnected("HRQ 자격"))
            return q.filter { x -> !x.valid }.map { x ->
                Finding.of(ctx.sectionAnchor("ch1.overview"),
                    mapOf("kind" to "employee", "module" to "hrq", "id" to x.employeeId.toString()),
                    x.role + " 자격 유효", x.reason.toString(),
                    "참여 · 책임기술자 자격 요건 미충족(" + ctx.asOf + " 기준)")
            }
        }
    }

    // ------------------------------------------------------------------ AC-SEC-001 · 002

    internal class AcSec001 : AutoCheckRule {
        override fun id(): String = "AC-SEC-001"

        override fun evaluate(ctx: ReviewContext, params: RuleParams): List<Finding> {
            val out = mutableListOf<Finding>()
            for (key in params.strings("requiredSections")) {
                val s = ctx.section(key)
                if (s.isEmpty || s.get().blocks.all { b -> b.text.let { t -> t == null || t.isBlankJava() } }) {
                    out.add(Finding.of(ctx.sectionAnchor(key), mapOf("kind" to "manifest", "section" to key), "필수 섹션",
                        if (s.isEmpty) "없음" else "비어 있음", "필수 목차가 없거나 비어 있습니다: " + key))
                }
            }
            for (key in params.strings("requiredTables")) {
                val has = ctx.section(key).map<List<Block>> { s: Section -> s.blocks }.orElse(listOf())
                    .any { b -> "TABLE" == b.kind }
                if (!has) {
                    out.add(Finding.of(ctx.sectionAnchor(key), mapOf("kind" to "manifest", "table" to key), "필수 표", "없음",
                        "필수 표가 없습니다: " + key))
                }
            }
            return out
        }
    }

    internal class AcSec002 : AutoCheckRule {
        override fun id(): String = "AC-SEC-002"

        override fun evaluate(ctx: ReviewContext, params: RuleParams): List<Finding> {
            val tests = ctx.evidence.materialTests ?: return listOf(Finding.unconnected("FLD 재료시험"))
            val out = mutableListOf<Finding>()
            val min = params.get("minTests")
            min.fieldNames().forEachRemaining { kind ->
                val need = min.path(kind).asInt()
                val have = tests.getOrDefault(kind, 0)
                if (have < need) {
                    out.add(Finding.of(null, mapOf("kind" to "materialTest", "test" to kind), need.toString() + "회 이상",
                        have.toString() + "회", "재료시험 최소 수량 미달(⚠️ 예시 기준): " + kind))
                }
            }
            return out
        }
    }

    // ------------------------------------------------------------------ AC-TXT-001 · 002

    internal class AcTxt001 : AutoCheckRule {
        override fun id(): String = "AC-TXT-001"

        override fun evaluate(ctx: ReviewContext, params: RuleParams): List<Finding> =
            ctx.blocks().filter { b -> "AI" == b.source }.map { b ->
                Finding.of(ctx.blockAnchor(b), null, "작성자 수락(HUMAN)", "AI 초안", "AI 초안 문장이 수락되지 않았습니다")
            }
    }

    internal class AcTxt002 : AutoCheckRule {
        override fun id(): String = "AC-TXT-002"

        override fun evaluate(ctx: ReviewContext, params: RuleParams): List<Finding> {
            val out = mutableListOf<Finding>()
            val patterns = mutableListOf<Pattern>()
            val suggests = mutableListOf<String>()
            params.get("phrases").forEach { n ->
                patterns.add(Pattern.compile(n.path("pattern").asText()))
                suggests.add(n.path("suggest").asText())
            }
            for (b in ctx.blocks()) {
                if ("TABLE" == b.kind || "IMAGE" == b.kind) {
                    continue
                }
                for (i in patterns.indices) {
                    val m = patterns[i].matcher(b.text)
                    while (m.find()) {
                        out.add(Finding.of(ctx.textAnchor(b, m.start(), m.end()), mapOf("kind" to "phraseDictionary"),
                            suggests[i], m.group(), "단정적 안전 보장 표현입니다 — 대체 표현 권고"))
                    }
                }
            }
            return out
        }
    }

    // ------------------------------------------------------------------ AC-DRW-001 · AC-DATE-001

    internal class AcDrw001 : AutoCheckRule {
        override fun id(): String = "AC-DRW-001"

        override fun evaluate(ctx: ReviewContext, params: RuleParams): List<Finding> {
            val out = mutableListOf<Finding>()
            val perFloor = TreeMap<String, Int>()
            ctx.defects().forEach { d -> perFloor.merge(d.buildingCode + " " + d.floorCode, 1) { a, b -> a + b } }
            val sheets = hashSetOf<String>()
            ctx.content.drawings.forEach { s -> sheets.add(s.buildingCode + " " + s.floorCode) }
            perFloor.forEach { (floor, _) ->
                if (!sheets.contains(floor)) {
                    out.add(Finding.of(ctx.sectionAnchor("ch5.drawings"), mapOf("kind" to "drawing", "floor" to floor),
                        "망도 1장", "없음", "결함이 있는 층의 외관조사망도가 없습니다: " + floor))
                }
            }
            ctx.section("ch5.drawings").ifPresent { s ->
                s.blocks.filter { b -> "IMAGE" == b.kind }.forEach { b ->
                    val m = CAPTION.matcher(b.text)
                    if (m.find()) {
                        val floor = m.group(1) + " " + m.group(2)
                        val n = perFloor.getOrDefault(floor, 0)
                        if (Integer.parseInt(m.group(3)) != n) {
                            out.add(Finding.of(ctx.blockAnchor(b), mapOf("kind" to "drawing", "floor" to floor),
                                n.toString() + "건", m.group(3) + "건", "망도 핀(결함) 수가 결함 수와 다릅니다: " + floor))
                        }
                    }
                }
            }
            return out
        }

        companion object {
            private val CAPTION: Pattern = Pattern.compile("^(\\S+)\\s+(\\S+)\\s+외관조사망도.*?결함\\s*(\\d+)\\s*건")
        }
    }

    internal class AcDate001 : AutoCheckRule {
        override fun id(): String = "AC-DATE-001"

        override fun evaluate(ctx: ReviewContext, params: RuleParams): List<Finding> {
            val out = mutableListOf<Finding>()
            // Java 판 ctx.content().revision().inspectionDate() 를 바로 역참조 — null 이면 같은 NPE
            val insp: LocalDate = ctx.content.revision!!.inspectionDate!!
            if (insp.isAfter(ctx.asOf)) {
                out.add(Finding.of(ctx.sectionAnchor("ch1.overview"), mapOf("kind" to "report", "field" to "inspectionDate"),
                    "점검일 ≤ 제출일(" + ctx.asOf + ")", insp.toString(), "점검일이 보고서 제출일보다 늦습니다"))
            }
            val from = insp.minusDays(params.integer("maxSurveyDays", 90).toLong())
            for (d in ctx.defects()) {
                val measured: LocalDate = d.measuredOn ?: continue
                if (measured.isAfter(insp) || measured.isBefore(from)) {
                    out.add(Finding.of(null, ReviewContext.defectRef(d.id), "$from ~ $insp", measured.toString(),
                        "측정일이 현장조사 기간 밖입니다: " + d.id))
                }
            }
            return out
        }
    }

    companion object {
        @JvmStatic
        fun all(): List<AutoCheckRule> = listOf(AcNum001(), AcNum002(), AcGrd001(), AcGrd002(), AcGrd003(), AcPho001(),
            AcPho002(), AcEqp001(), AcHrq001(), AcSec001(), AcSec002(), AcTxt001(),
            AcTxt002(), AcDrw001(), AcDate001())

        /** 사람이 쓰는 서술 블록(잠금 아님 또는 AI) — 스냅샷 파생 잠금 블록은 바인딩 검사만 */
        internal fun narrative(b: Block): Boolean =
            ("PARAGRAPH" == b.kind || "HEADING" == b.kind) && (!b.locked || "AI" == b.source)

        internal fun plain(v: BigDecimal?): String = v?.stripTrailingZeros()?.toPlainString() ?: ""
    }
}
