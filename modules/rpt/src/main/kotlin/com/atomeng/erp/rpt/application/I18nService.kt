package com.atomeng.erp.rpt.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.web.http.IfMatch
import com.atomeng.erp.rpt.adapter.out.persistence.RptJdbc
import com.atomeng.erp.rpt.domain.ReportStatus
import com.atomeng.erp.rpt.domain.ReportType
import com.atomeng.erp.rpt.domain.RptCodes
import com.atomeng.erp.rpt.domain.grade.GradeEngine
import com.atomeng.erp.rpt.domain.hwpx.HwpxBinder
import com.atomeng.erp.rpt.domain.hwpx.HwpxPackage
import com.atomeng.erp.rpt.domain.hwpx.HwpxValidator
import com.atomeng.erp.rpt.domain.hwpx.Owpml
import com.atomeng.erp.rpt.domain.hwpx.RenderModel
import com.atomeng.erp.rpt.domain.i18n.ReportGlossaries
import com.atomeng.erp.rpt.domain.i18n.ReportGlossary
import java.util.IdentityHashMap
import java.util.TreeMap
import java.util.UUID
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.w3c.dom.Element

/**
 * 다국어 보고서 (Notion 설계 아이디어 H "해외 · 다국어 지원", 2026-12-03).
 * - 용어집 조회: 언어 · 판 · 검수 상태 · fallback 으로 채운 키
 * - 리비전 언어 지정: DRAFT · SNAPSHOT_FROZEN · COMPOSING 에서만. COMPOSING 이면 그 언어로 다시 compose
 *   (사람이 고친 HUMAN 섹션은 compose 규칙대로 그대로 남는다 → 미리보기 경고). 발행본은 DB 트리거도 거부(V0066)
 * - 미리보기: 그 언어 템플릿으로 HWPX 를 바인딩 · 검증하고 글자만 돌려준다(저장 · 렌더 기록 없음, 그림은 "[그림] 캡션")
 */
@Service
class I18nService(
    private val sup: RevisionSupport,
    private val reports: ReportService,
    private val compose: ComposeService,
    private val render: RenderService,
    private val snapshots: SnapshotService,
    private val rules: RuleTableService,
    private val engine: GradeEngine,
    private val audit: AuditLog,
) {

    private val rpt: RptJdbc = sup.jdbc()

    fun glossaries(): List<Map<String, Any?>> {
        val ref = ReportGlossaries.reference()
        return ReportGlossaries.all().map { g ->
            val v = LinkedHashMap<String, Any?>()
            v["language"] = g.language
            v["name"] = g.name
            v["glossaryVersion"] = g.glossaryVersion
            v["reviewStatus"] = g.reviewStatus
            v["reviewLabel"] = g.reviewLabel
            v["fallback"] = g.fallbackLanguage
            v["entries"] = ref.leafPaths().size
            v["missingKeys"] = g.missingKeys(ref).size
            v
        }
    }

    fun glossary(language: String): Map<String, Any?> {
        val g = glossaryOf(language)
        val v = LinkedHashMap<String, Any?>(g.resolved())
        v["missingKeys"] = g.missingKeys(ReportGlossaries.reference())
        return v
    }

    @Transactional
    fun setLanguage(revId: UUID, expectedVersion: Long, language: String): Map<String, Any?> {
        val c = sup.lock(revId, "rpt:report:update")
        IfMatch.check(expectedVersion, RptJdbc.version(c.rev))
        sup.requireStatus(c, ReportStatus.DRAFT, ReportStatus.SNAPSHOT_FROZEN, ReportStatus.COMPOSING)
        glossaryOf(language)
        val before = RptJdbc.str(c.rev, "language") ?: ReportGlossaries.BASE
        val tv = reports.languageTemplate(c.report, language)
        var recomposed = false
        if (before != language || tv != RptJdbc.uuid(c.rev, "template_version_id")) {
            rpt.jdbc().update("UPDATE rpt.report_revision SET language = ?, template_version_id = ? WHERE id = ?",
                language, tv, revId)
            sup.touch(revId)
            audit.append("RPT", AuditLog.Action.UPDATE, "ReportRevision", revId,
                java.util.Map.of("language", before), java.util.Map.of("language", language))
            if (c.status() == ReportStatus.COMPOSING) {
                compose.compose(revId)
                recomposed = true
            }
        }
        val v = LinkedHashMap<String, Any?>(reports.revisionView(revId))
        v["recomposed"] = recomposed
        return v
    }

    @Transactional(readOnly = true)
    fun preview(revId: UUID, language: String?): Map<String, Any?> {
        val c = sup.read(revId, "rpt:report:read")
        val revLang = render.language(c)
        val lang = language ?: revLang
        val glossary = glossaryOf(lang)
        if (c.snapshotId() == null) {
            throw DomainException(RptCodes.STATE, "스냅샷 동결 전에는 미리보기를 만들 수 없습니다")
        }
        val tvId = if (lang == revLang) render.templateVersionId(c)
        else reports.languageTemplate(c.report, lang) ?: RptJdbc.uuid(c.report, "template_version_id")
        val tv = rpt.get("template_version", tvId)
        val warnings = ArrayList<String>()
        val stored = rpt.jdbc().queryForList("SELECT * FROM rpt.grade_result WHERE revision_id = ?", revId)
        val source: String
        val model: RenderModel
        if (lang == revLang && stored.isNotEmpty()) {
            source = "STORED"
            val g = stored[0]
            val values = render.values(c, glossary, RptJdbc.str(g, "computed_grade"), RptJdbc.str(g, "final_grade"),
                g["weighted_score"] as java.math.BigDecimal)
            model = RenderModel(java.util.Map.copyOf(values), java.util.Map.of("ruleRows", render.ruleRows(c.snapshotId())),
                render.storedSections(revId, false, glossary).first, java.util.Map.of())
        } else {
            source = "PREVIEW_COMPOSE"
            model = composed(c, glossary, stored.firstOrNull(), warnings)
        }
        if (glossary.reviewStatus != "SOURCE" && glossary.reviewStatus != "REVIEWED") {
            warnings.add("용어집 ${glossary.language} ${glossary.glossaryVersion} 검수 상태 ${glossary.reviewStatus} — " +
                glossary.reviewNote)
        }
        val missing = glossary.missingKeys(ReportGlossaries.reference())
        if (missing.isNotEmpty()) {
            warnings.add("용어집 빈 키 ${missing.size}개는 ${glossary.fallbackLanguage} 값으로 채웠다")
        }
        val pkg = HwpxBinder.bind(HwpxPackage.fromClasspath(RptJdbc.str(tv, "package_ref")!!), model)
        val report = HwpxValidator.validate(pkg.toZip())
        val v = LinkedHashMap<String, Any?>()
        v["revisionId"] = revId
        v["language"] = lang
        v["revisionLanguage"] = revLang
        v["source"] = source
        v["glossary"] = linkedMapOf("language" to glossary.language, "name" to glossary.name,
            "glossaryVersion" to glossary.glossaryVersion, "reviewStatus" to glossary.reviewStatus,
            "reviewLabel" to glossary.reviewLabel, "fallback" to glossary.fallbackLanguage, "missingKeys" to missing)
        v["template"] = linkedMapOf("id" to tv["id"], "semver" to tv["semver"], "packageRef" to tv["package_ref"])
        v["hwpx"] = linkedMapOf("valid" to report.valid(), "errors" to report.errors, "paragraphs" to report.paragraphs,
            "tables" to report.tables)
        v["lines"] = lines(pkg)
        v["warnings"] = warnings
        return v
    }

    /** 저장 없이 그 언어로 compose 한 모델(그림 = "[그림] 캡션" 문단). 사람이 고친 HUMAN 섹션은 저장본 그대로 */
    private fun composed(c: RevisionSupport.Ctx, glossary: ReportGlossary, storedGrade: Map<String, Any?>?,
                         warnings: MutableList<String>): RenderModel {
        val snap = rpt.get("snapshot", c.snapshotId())
        if (RptJdbc.integer(snap, "blocking_count") > 0) {
            warnings.add("BLOCKING 사전검증 이슈가 있어 compose 할 수 없는 스냅샷이다 — 미리보기만 만든다")
        }
        val doc = snapshots.document(c.snapshotId())
        val pinned = rules.load(RptJdbc.tree(rpt.jdbc().queryForObject(
            "SELECT rule_set_versions::text FROM rpt.snapshot WHERE id = ?", String::class.java, c.snapshotId())))
        val grade = engine.compute(doc, pinned.tables)
        val byFloor = TreeMap<String, Int>()
        doc.defects.forEach { d -> byFloor.merge(d.buildingCode + "\u0000" + d.floorCode, 1, Int::plus) }
        val drawings = byFloor.entries.map { e ->
            val k = e.key.split("\u0000")
            ComposeContent.Drawing(k[0], k[1], e.value, "")   // 미리보기: 그림 없이 캡션만(Map.of 는 null 값 불가)
        }
        val type = ReportType.valueOf(RptJdbc.str(c.report, "report_type")!!)
        val content = ComposeContent.build(glossary, doc, grade, type, RptJdbc.integer(snap, "snapshot_ver"),
            RptJdbc.str(snap, "sha256")!!, drawings)
        val human = HashMap<String, RenderModel.Section>()
        val stored = render.storedSections(c.revId(), false, glossary).first
        val humanKeys = rpt.jdbc().queryForList("SELECT section_key FROM rpt.section WHERE revision_id = ? AND source = 'HUMAN'",
            String::class.java, c.revId())
        stored.filter { humanKeys.contains(it.key) }.forEach { human[it.key!!] = it }
        val sections = ArrayList<RenderModel.Section>()
        for (order in ComposeContent.sections(glossary)) {
            val key = order[0]
            val h = human[key]
            if (h != null) {
                warnings.add("섹션 $key 은 사람이 고친 본문(HUMAN) — 언어를 바꿔도 그대로 남는다(번역 필요)")
                sections.add(h)
                continue
            }
            val blocks = content.getOrDefault(key, java.util.List.of()).map { b ->
                when (b.kind) {
                    "TABLE" -> {
                        @Suppress("UNCHECKED_CAST")   // ComposeContent 가 넣은 columns · rows(List<String?>)
                        val cols = (b.data!!["columns"] as List<String?>)
                        @Suppress("UNCHECKED_CAST")
                        val rows = (b.data["rows"] as List<List<String?>>)
                        RenderModel.Block(null, "TABLE", b.text, cols, rows, null)
                    }
                    "IMAGE" -> RenderModel.Block(null, "PARAGRAPH", glossary.text("figure") + " " + b.text.orEmpty(),
                        java.util.List.of(), java.util.List.of(), null)
                    else -> RenderModel.Block(null, b.kind, b.text, java.util.List.of(), java.util.List.of(), null)
                }
            }
            sections.add(RenderModel.Section(key, order[1], blocks))
        }
        val finalGrade = storedGrade?.let { RptJdbc.str(it, "final_grade") }
        val values = render.values(c, glossary, grade.computedGrade, finalGrade, grade.facilityScore)
        return RenderModel(java.util.Map.copyOf(values), java.util.Map.of("ruleRows", render.ruleRows(c.snapshotId())),
            sections, java.util.Map.of())
    }

    private companion object {
        fun glossaryOf(language: String): ReportGlossary {
            if (!ReportGlossaries.isSupported(language)) {
                throw DomainException(RptCodes.INVALID,
                    "지원하지 않는 보고서 언어: $language (지원: ${ReportGlossaries.LANGUAGES})")
            }
            return ReportGlossaries.of(language)
        }

        /** section0 의 문단별 글자(표 칸 문단 포함, 문서 순서) */
        fun lines(pkg: HwpxPackage): List<String> {
            val sec = Owpml.parse(pkg.get(HwpxPackage.SECTION0), HwpxPackage.SECTION0)
            val byPara = IdentityHashMap<Element, StringBuilder>()
            val order = ArrayList<Element>()
            for (t in Owpml.all(sec, Owpml.HP, "t")) {
                var n = t.parentNode
                while (n != null && !(n is Element && n.localName == "p" && n.namespaceURI == Owpml.HP)) {
                    n = n.parentNode
                }
                val p: Element = n ?: continue
                byPara.getOrPut(p) {
                    order.add(p)
                    StringBuilder()
                }.append(t.textContent)
            }
            return order.map { byPara[it].toString() }.filter { it.isNotEmpty() }
        }
    }
}
