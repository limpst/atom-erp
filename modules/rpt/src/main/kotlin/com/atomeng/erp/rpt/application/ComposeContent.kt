package com.atomeng.erp.rpt.application

import com.atomeng.erp.rpt.domain.ReportType
import com.atomeng.erp.rpt.domain.RptJson
import com.atomeng.erp.rpt.domain.grade.GradeResult
import com.atomeng.erp.rpt.domain.grade.QuantityAggregator
import com.atomeng.erp.rpt.domain.i18n.ReportGlossary
import com.atomeng.erp.rpt.domain.snapshot.SnapshotDocument

/**
 * compose 본문(섹션 5개 · 블록) 만들기 — DB 없이 스냅샷 · 등급 결과 · 용어집만으로 (다국어, 2026-12-03).
 * [ComposeService.compose] 가 저장용으로, [I18nService.preview] 가 다른 언어 미리보기용으로 같은 함수를 쓴다.
 *
 * ko 용어집(localizeCodes=false)으로 만든 결과는 2026-12-03 이전 compose 코드의 문자열과 한 글자도 다르지 않다
 * (시험 `KoComposeParityTest` — 옛 코드를 시험 안에 그대로 두고 골든 12건으로 비교).
 */
internal object ComposeContent {

    /** 망도 1장: (동, 층) · 결함 수 · 미리보기 PNG 키(미리보기 경로에서는 null) */
    @JvmRecord
    data class Drawing(val buildingCode: String, val floorCode: String, val defects: Int, val key: String?)

    /** 표준 섹션 키 순서 — ComposeService.SECTIONS 와 같은 순서 */
    @JvmField
    val SECTION_KEYS: List<String> = listOf("ch1.overview", "ch4.quantities", "ch5.drawings", "ch6.condition",
        "ch7.opinion")

    /** [SectionService.regenerate] 의 order 인자(키 · 제목) */
    fun sections(g: ReportGlossary): List<Array<String>> = SECTION_KEYS.map { arrayOf(it, g.section(it)) }

    fun caption(g: ReportGlossary, d: Drawing): String = g.format("drawingCaption", d.buildingCode, d.floorCode, d.defects)

    fun build(g: ReportGlossary, doc: SnapshotDocument, grade: GradeResult, type: ReportType, snapshotVer: Int,
              snapshotSha: String, drawings: List<Drawing>): LinkedHashMap<String, List<SectionService.NewBlock>> {
        val content = LinkedHashMap<String, List<SectionService.NewBlock>>()
        val floors = HashSet<String>()
        doc.memberGroups.forEach { x -> floors.add(x.buildingCode + "/" + x.floorCode) }
        val meta = doc.meta!!
        val overviewArgs = arrayOf<Any?>(meta.facilityName, g.reportType(type.name), meta.inspectionDate,
            doc.buildings.size, floors.size, doc.memberGroups.size, doc.defects.size,
            snapshotVer, snapshotSha.substring(0, 12))
        val overview = g.format("overview", *overviewArgs)
        val overviewBound = java.util.List.of("meta.facilityName", "meta.inspectionDate", "defects.length")
        content["ch1.overview"] = java.util.List.of(SectionService.NewBlock.locked("PARAGRAPH", overview,
            if (!g.localizeCodes) {
                java.util.Map.of("bound", overviewBound)
            } else {
                java.util.Map.of("bound", overviewBound, BOUND_VALUES,
                    boundValues(g.text("overview"), overviewArgs, overview, OVERVIEW_DEFECTS_ARG, "defects.length"))
            }))
        val qrows = ArrayList<List<String?>>()
        val qcodes = ArrayList<List<String?>>()
        for (r in QuantityAggregator.aggregate(doc)) {
            qrows.add(java.util.List.of(r.buildingCode, r.floorCode, g.memberType(r.memberType), g.defectType(r.defectType),
                r.count.toString(), r.lengthM.toPlainString(), r.areaM2.toPlainString()))
            qcodes.add(listOf(r.buildingCode, r.floorCode, r.memberType, r.defectType))
        }
        content["ch4.quantities"] = java.util.List.of(quantityTable(g, qrows, qcodes))
        val drawingBlocks = ArrayList<SectionService.NewBlock>()
        for (d in drawings) {
            drawingBlocks.add(SectionService.NewBlock.image(caption(g, d), d.key))
        }
        if (drawingBlocks.isEmpty()) {
            drawingBlocks.add(SectionService.NewBlock.locked("PARAGRAPH", g.text("noDrawings"), null))
        }
        content["ch5.drawings"] = drawingBlocks
        val grows = ArrayList<List<String?>>()
        for (m in grade.memberRatings) {
            val ev = StringBuilder()
            for (e in m.evidence) {
                if (e.defectIds.isNotEmpty()) {
                    ev.append(if (ev.isEmpty()) "" else "; ").append(e.indicator).append(' ')
                        .append(RptJson.plain(e.value).toPlainString()).append(if (e.unit == "mm") "mm" else "")
                        .append("→").append(e.rating)
                }
            }
            grows.add(java.util.List.of(m.buildingCode, m.floorCode, g.memberType(m.memberType), m.memberCount.toString(),
                m.rating, RptJson.plain(m.score!!).toPlainString(), m.weight.toPlainString(),
                if (ev.isEmpty()) g.text("noEvidence") else ev.toString()))
        }
        val summary = g.format("summary", grade.facilityScore.toPlainString(), grade.computedGrade,
            grade.ruleVersions.values.distinct().joinToString(", "),
            if (grade.appliedFloorRules.isEmpty()) "" else g.text("floorRules") + grade.appliedFloorRules.joinToString(", "))
        content["ch6.condition"] = java.util.List.of(
            SectionService.NewBlock.table(g.columns("condition"), grows),
            SectionService.NewBlock.locked("PARAGRAPH", summary, java.util.Map.of("bound",
                java.util.List.of("grade.facilityScore", "grade.computedGrade"))))
        content["ch7.opinion"] = java.util.List.of(SectionService.NewBlock.editable("PARAGRAPH",
            g.format("opinion", doc.defects.size)))
        return content
    }

    /**
     * 결함물량표 블록. 부재 · 결함 칸을 그 언어 용어로 바꾸는 언어(localizeCodes=true — en · vi · ru)는 행마다 코드
     * (동 · 층 · 부재 코드 · 결함 코드)를 `data.rowCodes` 에 같이 싣는다 — QAR 자동검사(AC-NUM-001 · 002)가 번역 라벨이 아니라
     * 언어와 무관한 코드로 스냅샷과 맞춰 보게(2026-12-04 묶음 W). ko(localizeCodes=false)는 칸이 이미 코드라 싣지 않는다
     * (ko 본문 · 본문 해시 · 골든은 예전과 같다 — `KoGlossaryParityTest`).
     */
    internal fun quantityTable(g: ReportGlossary, rows: List<List<String?>>, codes: List<List<String?>>):
        SectionService.NewBlock {
        val t = SectionService.NewBlock.table(g.columns("quantities"), rows)
        if (!g.localizeCodes) {
            return t
        }
        return SectionService.NewBlock(t.kind, t.text, java.util.Map.of("columns", t.data!!["columns"], "rows", rows,
            ROW_CODES, codes), t.locked)
    }

    /** 표 블록 data 키: 행마다 [동, 층, 부재 코드, 결함 코드] — rpt::api `Block.rowCodes` 로 나간다 */
    const val ROW_CODES: String = "rowCodes"

    /** 바인딩 문장 data 키: [{path, value, start, end}] — rpt::api `Block.boundValues` 로 나간다 */
    const val BOUND_VALUES: String = "boundValues"

    /** 용어집 overview 문구의 결함 수(`defects.length`) 인자 순번(0부터) — [build] 의 overviewArgs 순서 */
    const val OVERVIEW_DEFECTS_ARG: Int = 6

    private val SPEC = Regex("%(\\d+\\$)?[-#+ 0,(]*\\d*(\\.\\d+)?[a-zA-Z%]")

    /**
     * 번역 언어의 잠금 바인딩 문장에 싣는 구조화 값(2026-12-04 묶음 AD). 문구 틀(template)에서 [argIndex] 번째 서식 지정자
     * 앞까지를 같은 인자로 서식해 시작 위치를 얻고, 그 지정자 하나로 값을 서식해 끝 위치를 얻는다.
     * 결과 본문(text)의 그 위치가 값과 같을 때만 싣는다 — 위치 지정(`%1$s`) 같은 틀이면 빈 목록(QAR 은 INFO 로 남긴다).
     */
    internal fun boundValues(template: String, args: Array<Any?>, text: String, argIndex: Int, path: String):
        List<Map<String, Any?>> {
        var n = 0
        for (m in SPEC.findAll(template)) {
            if (m.value == "%%") {
                continue
            }
            if (m.groupValues[1].isNotEmpty()) {
                return listOf()
            }
            if (n == argIndex) {
                val start = template.substring(0, m.range.first).format(*args.copyOfRange(0, n)).length
                val value = m.value.format(args[n])
                val end = start + value.length
                if (end > text.length || text.substring(start, end) != value) {
                    return listOf()
                }
                return listOf(mapOf("path" to path, "value" to value, "start" to start, "end" to end))
            }
            n++
        }
        return listOf()
    }
}
