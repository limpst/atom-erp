package com.atomeng.erp.rpt.application

import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.core.util.Hashing
import com.atomeng.erp.rpt.adapter.out.persistence.RptJdbc
import com.atomeng.erp.rpt.application.RevisionSupport.Ctx
import com.atomeng.erp.rpt.application.port.PdfConverterPort
import com.atomeng.erp.rpt.domain.ReportStatus
import com.atomeng.erp.rpt.domain.ReportType
import com.atomeng.erp.rpt.domain.RptCodes
import com.atomeng.erp.rpt.domain.RptJson
import com.atomeng.erp.rpt.domain.hwpx.HwpxBinder
import com.atomeng.erp.rpt.domain.hwpx.HwpxPackage
import com.atomeng.erp.rpt.domain.hwpx.HwpxValidator
import com.atomeng.erp.rpt.domain.hwpx.RenderModel
import com.atomeng.erp.rpt.domain.i18n.ReportGlossaries
import com.atomeng.erp.rpt.domain.i18n.ReportGlossary
import com.atomeng.erp.rpt.domain.layout.AnchorLayout
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.UncheckedIOException
import java.math.BigDecimal
import java.nio.charset.StandardCharsets
import java.util.Optional
import java.util.UUID
import javax.imageio.ImageIO
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 렌더링 (FR-RPT-012, 06-IMPL Step 8 · 9 일부): 섹션/블록 + 등급 + 망도 PNG → HWPX(템플릿 바인딩 · 검증) →
 * PDF(변환 포트: Gotenberg 또는 스텁) → anchors.json(블록 → 페이지 · rect · 텍스트 해시). 결과는 rpt-renders 에 저장하고
 * render_job(DONE, content_hash) · revision_anchor 를 남긴다. 이번 단계는 동기 처리(Redis 큐 · 워커 · PDF/A 는 후속).
 */
@Service
class RenderService(
    private val sup: RevisionSupport,
    private val storage: RptStorage,
    private val pdf: PdfConverterPort,
) {

    private val rpt: RptJdbc = sup.jdbc()

    @Transactional
    fun render(revId: UUID): Map<String, Any?> {
        val c = sup.lock(revId, "rpt:report:update")
        sup.requireStatus(c, ReportStatus.COMPOSING, ReportStatus.IN_REVIEW, ReportStatus.APPROVED)
        val model = model(c)
        val tv = rpt.get("template_version", templateVersionId(c))
        val template = HwpxPackage.fromClasspath(RptJdbc.str(tv, "package_ref")!!)
        val hwpx = HwpxBinder.bind(template, model).toZip()
        val report = HwpxValidator.validate(hwpx)
        if (!report.valid()) {
            throw DomainException(RptCodes.HWPX_INVALID, "생성한 HWPX 검증 실패: " + report.errors)
                .with("errors", report.errors)
        }
        val anchors = AnchorLayout.layout(revId, model)
        val pdfResult = pdf.convert("report.hwpx", hwpx, anchors.pageCount)
        val anchorsJson = RptJson.canonicalBytes(anchors)
        val jobId = UuidV7.next()
        val base = "$revId/$jobId/"
        storage.put(RptStorage.RENDERS, base + "report.hwpx", hwpx, "application/hwp+zip")
        storage.put(RptStorage.RENDERS, base + "report.pdf", pdfResult.pdf, "application/pdf")
        storage.put(RptStorage.RENDERS, base + "anchors.json", anchorsJson, "application/json")
        val contentHash = sup.contentHash(revId)
        val hwpxSha = Hashing.sha256Hex(hwpx)
        val pdfSha = Hashing.sha256Hex(pdfResult.pdf)
        rpt.jdbc().update("""
            INSERT INTO rpt.render_job(id, revision_id, kind, status, progress, attempts, content_hash, converter,
                                       hwpx_object_key, hwpx_sha256, pdf_object_key, pdf_sha256, page_count,
                                       started_at, finished_at, created_by)
            VALUES (?, ?, 'PDF', 'DONE', 100, 1, ?, ?, ?, ?, ?, ?, ?, now(), now(), ?)
            """.trimIndent(),
            jobId, revId, contentHash, pdfResult.converter, base + "report.hwpx", hwpxSha, base + "report.pdf",
            pdfSha, if (pdfResult.pageCount > 0) pdfResult.pageCount else anchors.pageCount, sup.actorId())
        rpt.jdbc().update("DELETE FROM rpt.revision_anchor WHERE revision_id = ?", revId)
        rpt.jdbc().update("""
            INSERT INTO rpt.revision_anchor(revision_id, render_job_id, anchors, anchors_sha256, page_count, source)
            VALUES (?, ?, ?::jsonb, ?, ?, ?)
            """.trimIndent(), revId, jobId, String(anchorsJson, StandardCharsets.UTF_8),
            Hashing.sha256Hex(anchorsJson), anchors.pageCount, anchors.source)
        sup.touch(revId)
        val v = LinkedHashMap<String, Any?>()
        v["jobId"] = jobId
        v["status"] = "DONE"
        v["converter"] = pdfResult.converter
        v["hwpxSha256"] = hwpxSha
        v["pdfSha256"] = pdfSha
        v["pageCount"] = anchors.pageCount
        v["anchorCount"] = anchors.anchors.size
        v["contentHash"] = contentHash
        v["hwpx"] = java.util.Map.of("paragraphs", report.paragraphs, "tables", report.tables, "pictures", report.pictures)
        return v
    }

    /**
     * 바인딩 모델 — 표시 문자열은 모두 DB(스냅샷 파생) 값. 고정 문구 · 용어는 리비전 언어의 용어집
     * (ko 용어집 값 = 예전 문자열이라 한국어 출력은 바이트 단위로 같다, KoBaselineHashTest · KoGlossaryParityTest).
     */
    internal fun model(c: Ctx): RenderModel {
        val revId = c.revId()
        val g = rpt.jdbc().queryForList("SELECT * FROM rpt.grade_result WHERE revision_id = ?", revId)
        if (g.isEmpty()) {
            throw DomainException(RptCodes.STATE, "compose 전에는 렌더할 수 없습니다")
        }
        val glossary = ReportGlossaries.of(language(c))
        val values = values(c, glossary, RptJdbc.str(g[0], "computed_grade"), RptJdbc.str(g[0], "final_grade"),
            g[0]["weighted_score"] as BigDecimal)
        val stored = storedSections(revId, true, glossary)
        return RenderModel(java.util.Map.copyOf(values), java.util.Map.of("ruleRows", ruleRows(c.snapshotId())),
            stored.first, java.util.Map.copyOf(stored.second))
    }

    /** 리비전 언어(V0066, 없으면 ko) */
    internal fun language(c: Ctx): String = RptJdbc.str(c.rev, "language") ?: ReportGlossaries.BASE

    /** 렌더 템플릿 버전: 리비전에 고정된 언어 템플릿(V0066) → 없으면 보고서 생성 때 고정한 템플릿(BR-RPT-010) */
    internal fun templateVersionId(c: Ctx): UUID? =
        RptJdbc.uuid(c.rev, "template_version_id") ?: RptJdbc.uuid(c.report, "template_version_id")

    /** 단순 placeholder 값 — null 값은 Map.copyOf 에서 걸리므로 등급 값은 호출자가 채운다 */
    internal fun values(c: Ctx, glossary: ReportGlossary, computed: String?, finalGrade: String?,
                        weightedScore: BigDecimal): HashMap<String, String?> {
        val report = c.report
        val values = HashMap<String, String?>()
        values["report.title"] = RptJdbc.str(report, "title")
        values["report.typeName"] = glossary.reportType(ReportType.valueOf(RptJdbc.str(report, "report_type")!!).name)
        values["report.revNo"] = c.revNo().toString()
        values["inspection.date"] = RptJdbc.localDate(report["inspection_date"]).toString()
        values["grade.computed"] = computed
        values["grade.final"] = finalGrade ?: glossary.text("undecided")
        values["grade.weightedScore"] = RptJson.plain(weightedScore).toPlainString()
        values["grade.computedName"] = glossary.grade(computed)
        values["grade.finalName"] = if (finalGrade == null) glossary.text("undecided") else glossary.grade(finalGrade)
        values["i18n.language"] = glossary.language
        values["i18n.notice"] = glossary.notice()
        val doc = RptJdbc.tree(rpt.jdbc().queryForObject("SELECT document::text FROM rpt.snapshot WHERE id = ?",
            String::class.java, c.snapshotId()))!!
        values["facility.name"] = doc.path("meta").path("facilityName").asText(RptJdbc.str(report, "title"))
        return values
    }

    /** 적용 rule 표 행(스냅샷 고정 버전) */
    internal fun ruleRows(snapshotId: UUID?): List<Map<String, String?>> {
        val snap = rpt.get("snapshot", snapshotId)
        val ruleRows = ArrayList<Map<String, String?>>()
        val pinned = RptJdbc.tree(rpt.jdbc().queryForObject(
            "SELECT rule_set_versions::text FROM rpt.snapshot WHERE id = ?", String::class.java, snap["id"]))!!
        pinned.properties().forEach { e ->
            val ref = e.value.asText()
            val rs = rpt.jdbc().queryForList("""
                SELECT effective_from FROM rpt.rule_set WHERE rule_kind = ? AND facility_class = ? AND version = ?
                """.trimIndent(),
                e.key, ref.substring(0, ref.indexOf('@')), ref.substring(ref.indexOf('@') + 1))
            ruleRows.add(java.util.Map.of("kind", e.key, "version", ref,
                "effectiveFrom", if (rs.isEmpty()) "" else RptJdbc.localDate(rs[0]["effective_from"]).toString()))
        }
        return java.util.List.copyOf(ruleRows)
    }

    /**
     * 저장된 섹션 · 블록. withImages=false(미리보기)면 그림을 읽지 않고 IMAGE 블록을 "[그림] 캡션" 문단으로 바꾼다.
     * @return (섹션, 그림)
     */
    internal fun storedSections(revId: UUID, withImages: Boolean, glossary: ReportGlossary):
        Pair<List<RenderModel.Section>, Map<String, RenderModel.Image>> {
        val sections = ArrayList<RenderModel.Section>()
        val images = LinkedHashMap<String, RenderModel.Image>()
        for (s in rpt.jdbc().queryForList(
            "SELECT id, section_key, title FROM rpt.section WHERE revision_id = ? ORDER BY order_no", revId)) {
            val blocks = ArrayList<RenderModel.Block>()
            for (b in rpt.jdbc().queryForList(
                "SELECT id, kind, text, data::text AS data FROM rpt.block WHERE section_id = ? ORDER BY order_no",
                s["id"])) {
                val kind = RptJdbc.str(b, "kind")
                val data = RptJdbc.tree(b["data"])
                val columns = ArrayList<String>()
                val rows = ArrayList<List<String>>()
                var imageKey: String? = null
                if ("TABLE" == kind && data != null) {
                    data.path("columns").forEach { x -> columns.add(x.asText()) }
                    data.path("rows").forEach { r ->
                        val row = ArrayList<String>()
                        r.forEach { x -> row.add(x.asText()) }
                        rows.add(row)
                    }
                }
                if ("IMAGE" == kind && !withImages) {
                    blocks.add(RenderModel.Block(RptJdbc.uuid(b, "id"), "PARAGRAPH",
                        glossary.text("figure") + " " + (b["text"] as String?).orEmpty(), java.util.List.of(),
                        java.util.List.of(), null))
                    continue
                }
                if ("IMAGE" == kind && data != null) {
                    val key = data.path("objectKey").asText()
                    imageKey = key
                    if (!images.containsKey(key)) {
                        val png = storage.get(RptStorage.RENDERS, key)
                        val wh = size(png)
                        images[key] = RenderModel.Image(key, png, wh[0], wh[1])
                    }
                }
                blocks.add(RenderModel.Block(RptJdbc.uuid(b, "id"), kind, b["text"] as String?,
                    java.util.List.copyOf(columns), java.util.List.copyOf(rows), imageKey))
            }
            sections.add(RenderModel.Section(RptJdbc.str(s, "section_key"), RptJdbc.str(s, "title"),
                java.util.List.copyOf(blocks)))
        }
        return Pair(java.util.List.copyOf(sections), images)
    }

    /** 최신 렌더 산출물(HWPX · PDF) 다운로드 */
    @Transactional(readOnly = true)
    fun file(revId: UUID, kind: String): ByteArray {
        val c = sup.read(revId, "rpt:report:read")
        if (c.status().isFrozen()) {
            val key = if ("pdf" == kind) RptJdbc.str(c.rev, "pdf_object_key") else RptJdbc.str(c.rev, "hwpx_object_key")
            return storage.get(RptStorage.PUBLISHED, key)
        }
        val job = latestDone(revId).orElseThrow { DomainException(RptCodes.NOT_FOUND, "렌더 결과 없음") }
        return storage.get(RptStorage.RENDERS, RptJdbc.str(job, if ("pdf" == kind) "pdf_object_key" else "hwpx_object_key"))
    }

    internal fun latestDone(revId: UUID?): Optional<Map<String, Any?>> =
        Optional.ofNullable(rpt.jdbc().queryForList("""
            SELECT * FROM rpt.render_job WHERE revision_id = ? AND status = 'DONE' ORDER BY created_at DESC, id DESC
             LIMIT 1
            """.trimIndent(), revId).firstOrNull())

    /** 최신 렌더가 현재 본문과 같은지(편집 후 재렌더 강제) */
    internal fun requireFreshRender(c: Ctx) {
        val job = latestDone(c.revId()).orElseThrow {
            DomainException(RptCodes.RENDER_STALE, "렌더(PDF) 결과가 없습니다 — 먼저 렌더하세요")
        }
        if (sup.contentHash(c.revId()) != RptJdbc.str(job, "content_hash")) {
            throw DomainException(RptCodes.RENDER_STALE, "본문 · 등급이 렌더 이후 바뀌었습니다 — 다시 렌더하세요")
        }
    }

    private companion object {
        fun size(png: ByteArray): IntArray {
            try {
                val img = ImageIO.read(ByteArrayInputStream(png))
                return if (img == null) intArrayOf(1200, 800) else intArrayOf(img.width, img.height)
            } catch (e: IOException) {
                throw UncheckedIOException(e)
            }
        }
    }
}
