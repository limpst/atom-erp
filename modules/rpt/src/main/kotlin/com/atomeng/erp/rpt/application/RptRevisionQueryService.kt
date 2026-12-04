package com.atomeng.erp.rpt.application

import com.atomeng.erp.eqp.api.CalibrationValidityPort
import com.atomeng.erp.rpt.adapter.out.persistence.RptJdbc
import com.atomeng.erp.rpt.api.RptRevisionQuery
import com.atomeng.erp.rpt.api.RptRevisionQuery.Anchor
import com.atomeng.erp.rpt.api.RptRevisionQuery.AnchorSet
import com.atomeng.erp.rpt.api.RptRevisionQuery.Authorship
import com.atomeng.erp.rpt.api.RptRevisionQuery.Block
import com.atomeng.erp.rpt.api.RptRevisionQuery.BoundValue
import com.atomeng.erp.rpt.api.RptRevisionQuery.Defect
import com.atomeng.erp.rpt.api.RptRevisionQuery.DrawingSheet
import com.atomeng.erp.rpt.api.RptRevisionQuery.Editor
import com.atomeng.erp.rpt.api.RptRevisionQuery.Grade
import com.atomeng.erp.rpt.api.RptRevisionQuery.MemberGroup
import com.atomeng.erp.rpt.api.RptRevisionQuery.MemberRating
import com.atomeng.erp.rpt.api.RptRevisionQuery.Rect
import com.atomeng.erp.rpt.api.RptRevisionQuery.RevisionContent
import com.atomeng.erp.rpt.api.RptRevisionQuery.RevisionInfo
import com.atomeng.erp.rpt.api.RptRevisionQuery.Section
import com.atomeng.erp.rpt.api.RptRevisionQuery.SectionEditors
import com.atomeng.erp.rpt.domain.RptJson
import com.fasterxml.jackson.databind.JsonNode
import java.math.BigDecimal
import java.time.Instant
import java.util.Optional
import java.util.TreeSet
import java.util.UUID
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * rpt::api [RptRevisionQuery] 구현 — QAR 이 쓰는 공개 조회(권한 검사는 호출 모듈의 웹 경계 책임).
 */
@Service
class RptRevisionQueryService(
    private val rpt: RptJdbc,
    private val sup: RevisionSupport,
    private val render: RenderService,
    private val snapshots: SnapshotService,
    private val calibration: CalibrationValidityPort,
) : RptRevisionQuery {

    @Transactional(readOnly = true)
    override fun revision(revisionId: UUID): Optional<RevisionInfo> =
        rpt.row("report_revision", revisionId, false).map(this::info)

    @Transactional(readOnly = true)
    override fun currentRevision(reportId: UUID): Optional<RevisionInfo> =
        Optional.ofNullable(rpt.jdbc().queryForList(
            "SELECT * FROM rpt.report_revision WHERE report_id = ? ORDER BY rev_no DESC LIMIT 1", reportId)
            .firstOrNull()).map(this::info)

    @Transactional(readOnly = true)
    override fun authorship(revisionId: UUID): Optional<Authorship> =
        rpt.row("report_revision", revisionId, false).map { rev ->
            val report = rpt.get("report", RptJdbc.uuid(rev, "report_id"))
            val decidedBy = rpt.jdbc().queryForList("SELECT decided_by FROM rpt.grade_result WHERE revision_id = ?",
                UUID::class.java, revisionId).firstOrNull { it != null }
            Authorship(RptJdbc.uuid(report, "created_by"), RptJdbc.uuid(rev, "created_by"), decidedBy)
        }

    private fun info(rev: Map<String, Any?>): RevisionInfo {
        val revId = RptJdbc.uuid(rev, "id")
        val report = rpt.get("report", RptJdbc.uuid(rev, "report_id"))
        val snapVer: Int? = if (rev["snapshot_id"] == null) null
        else RptJdbc.integer(rpt.get("snapshot", RptJdbc.uuid(rev, "snapshot_id")), "snapshot_ver")
        val contentHash = sup.contentHash(revId)
        val job = render.latestDone(revId)
        val pdfSha = job.map { j -> RptJdbc.str(j, "pdf_sha256") }.orElse(null)
        val fresh = job.map { j -> contentHash == RptJdbc.str(j, "content_hash") }.orElse(false)
        return RevisionInfo(revId, RptJdbc.uuid(report, "id"), RptJdbc.uuid(report, "project_id"),
            RptJdbc.uuid(report, "facility_id"), RptJdbc.str(report, "report_type"), RptJdbc.integer(rev, "rev_no"),
            RptJdbc.str(rev, "status"), snapVer, contentHash, pdfSha, fresh,
            RptJdbc.localDate(report["inspection_date"]))
    }

    @Transactional(readOnly = true)
    override fun content(revisionId: UUID): Optional<RevisionContent> {
        val info = revision(revisionId)
        if (info.isEmpty) {
            return Optional.empty()
        }
        val ri = info.get()
        val sections = ArrayList<Section>()
        for (s in rpt.jdbc().queryForList(
            "SELECT id, section_key, title, order_no, source FROM rpt.section WHERE revision_id = ? ORDER BY order_no",
            revisionId)) {
            val blocks = ArrayList<Block>()
            for (b in rpt.jdbc().queryForList("""
                SELECT id, section_key, order_no, kind, text, data::text AS data, locked, source FROM rpt.block
                 WHERE section_id = ? ORDER BY order_no
                """.trimIndent(), s["id"])) {
                val data = RptJdbc.tree(b["data"])
                val columns = ArrayList<String>()
                val rows = ArrayList<List<String>>()
                val bound = ArrayList<String>()
                val rowCodes = ArrayList<List<String?>>()
                val boundValues = ArrayList<BoundValue>()
                if (data != null) {
                    data.path("columns").forEach { c -> columns.add(c.asText()) }
                    data.path("rows").forEach { r ->
                        val row = ArrayList<String>()
                        r.forEach { x -> row.add(x.asText()) }
                        rows.add(java.util.List.copyOf(row))
                    }
                    data.path("bound").forEach { x -> bound.add(x.asText()) }
                    data.path(ComposeContent.ROW_CODES).forEach { r ->
                        rowCodes.add(java.util.Collections.unmodifiableList(r.map { x -> if (x.isNull) null else x.asText() }))
                    }
                    data.path(ComposeContent.BOUND_VALUES).forEach { v ->
                        boundValues.add(BoundValue(v.path("path").textValue(), v.path("value").textValue(),
                            v.path("start").asInt(-1), v.path("end").asInt(-1)))
                    }
                }
                blocks.add(Block(RptJdbc.uuid(b, "id"), RptJdbc.str(b, "section_key"), RptJdbc.integer(b, "order_no"),
                    RptJdbc.str(b, "kind"), RptJdbc.str(b, "text"), true == b["locked"],
                    RptJdbc.str(b, "source"), java.util.List.copyOf(columns), java.util.List.copyOf(rows),
                    java.util.List.copyOf(bound), java.util.List.copyOf(rowCodes), java.util.List.copyOf(boundValues)))
            }
            sections.add(Section(RptJdbc.str(s, "section_key"), RptJdbc.str(s, "title"),
                RptJdbc.integer(s, "order_no"), RptJdbc.str(s, "source"), java.util.List.copyOf(blocks)))
        }
        val grade = rpt.jdbc().queryForList("""
            SELECT id, computed_grade, final_grade, override_reason, override_evidence, weighted_score
              FROM rpt.grade_result WHERE revision_id = ?
            """.trimIndent(), revisionId).firstOrNull()?.let { grade(it) }
        val groups = ArrayList<MemberGroup>()
        val defects = ArrayList<Defect>()
        var facilityName: String? = null
        val rev = rpt.get("report_revision", revisionId)
        if (rev["snapshot_id"] != null) {
            val doc = snapshots.document(RptJdbc.uuid(rev, "snapshot_id"))
            facilityName = doc.meta?.facilityName
            doc.memberGroups.forEach { g -> groups.add(MemberGroup(g.buildingCode, g.floorCode, g.memberType,
                g.memberCount)) }
            for (d in doc.defects) {
                var valid: Boolean? = null
                var reason: String? = null
                if (d.equipmentId != null && d.measuredOn != null) {
                    val v = calibration.validate(d.equipmentId, d.measuredOn, ri.projectId)
                    valid = v.valid
                    reason = v.reason
                }
                defects.add(Defect(d.id, d.buildingCode, d.floorCode, d.memberType, d.memberId,
                    d.defectType, d.widthMm, d.lengthM, d.areaM2, d.equipmentId, d.measuredOn, valid,
                    reason))
            }
        }
        val drawings: List<DrawingSheet> = rpt.jdbc().queryForList("""
            SELECT building_code, floor_code, entity_count FROM rpt.drawing_sheet WHERE revision_id = ?
             ORDER BY building_code, floor_code
            """.trimIndent(), revisionId).stream()
            .map { d -> DrawingSheet(RptJdbc.str(d, "building_code"), RptJdbc.str(d, "floor_code"),
                RptJdbc.integer(d, "entity_count")) }.toList()
        return Optional.of(RevisionContent(ri, facilityName, java.util.List.copyOf(sections), grade,
            java.util.List.copyOf(groups), java.util.List.copyOf(defects), drawings, RptJdbc.str(rev, "language")))
    }

    private fun grade(g: Map<String, Any?>): Grade {
        val members = ArrayList<MemberRating>()
        for (m in rpt.jdbc().queryForList("""
            SELECT building_code, floor_code, member_type, member_count, rating, evidence::text AS evidence
              FROM rpt.member_rating WHERE grade_result_id = ? ORDER BY building_code, floor_code, member_type
            """.trimIndent(), g["id"])) {
            val ev = RptJdbc.tree(m["evidence"])
            val ids = TreeSet<String>()
            var n = 0
            if (ev != null) {
                for (e in ev) {
                    n++
                    e.path("defectIds").forEach { x -> ids.add(x.asText()) }
                }
            }
            members.add(MemberRating(RptJdbc.str(m, "building_code"), RptJdbc.str(m, "floor_code"),
                RptJdbc.str(m, "member_type"), RptJdbc.integer(m, "member_count"), RptJdbc.str(m, "rating"), n,
                java.util.List.copyOf(ids)))
        }
        val evidence = ArrayList<String>()
        val oe = g["override_evidence"]
        if (oe is java.sql.Array) {
            try {
                for (o in oe.array as Array<*>) {
                    evidence.add(o.toString())
                }
            } catch (e: java.sql.SQLException) {
                throw IllegalStateException(e)
            }
        }
        return Grade(RptJdbc.str(g, "computed_grade"), RptJdbc.str(g, "final_grade"), RptJdbc.str(g, "override_reason"),
            java.util.List.copyOf(evidence), g["weighted_score"] as BigDecimal?, java.util.List.copyOf(members))
    }

    @Transactional(readOnly = true)
    override fun anchors(revisionId: UUID): Optional<AnchorSet> {
        val rows = rpt.jdbc().queryForList(
            "SELECT anchors::text AS anchors, anchors_sha256 FROM rpt.revision_anchor WHERE revision_id = ?", revisionId)
        if (rows.isEmpty()) {
            return Optional.empty()
        }
        val n: JsonNode = RptJdbc.tree(rows[0]["anchors"])!!
        val anchors = ArrayList<Anchor>()
        for (a in n.path("anchors")) {
            val rects = ArrayList<Rect>()
            for (r in a.path("rects")) {
                rects.add(Rect(r.path("page").asInt(), r.path("x").decimalValue(), r.path("y").decimalValue(),
                    r.path("w").decimalValue(), r.path("h").decimalValue()))
            }
            anchors.add(Anchor(UUID.fromString(a.path("blockId").asText()), a.path("sectionKey").asText(),
                a.path("kind").asText(), a.path("page").asInt(), java.util.List.copyOf(rects), a.path("textHash").asText()))
        }
        return Optional.of(AnchorSet(revisionId, n.path("source").asText(), n.path("unit").asText(),
            n.path("pageCount").asInt(), RptJdbc.str(rows[0], "anchors_sha256"), java.util.List.copyOf(anchors)))
    }

    private class Acc {
        val sources = TreeSet<String?>()
        var count = 0
        var first: Instant? = null
        var last: Instant? = null
    }

    @Transactional(readOnly = true)
    override fun sectionEditors(revisionId: UUID): List<SectionEditors> {
        val acc = LinkedHashMap<String?, MutableMap<UUID?, Acc>>()
        for (r in rpt.jdbc().queryForList("""
            SELECT e.section_key, e.editor_id, e.source, e.edited_at
              FROM rpt.block_edit e LEFT JOIN rpt.section s ON s.revision_id = e.revision_id AND s.section_key = e.section_key
             WHERE e.revision_id = ? ORDER BY coalesce(s.order_no, 999), e.section_key, e.id
            """.trimIndent(), revisionId)) {
            val at = RptJdbc.instant(r["edited_at"])
            val a = acc.computeIfAbsent(RptJdbc.str(r, "section_key")) { LinkedHashMap() }
                .computeIfAbsent(RptJdbc.uuid(r, "editor_id")) { Acc() }
            a.sources.add(RptJdbc.str(r, "source"))
            a.count++
            if (a.first == null) {
                a.first = at
            }
            a.last = at
        }
        val out = ArrayList<SectionEditors>()
        acc.forEach { (key, editors) ->
            val list = ArrayList<Editor>()
            editors.forEach { (id, a) -> list.add(Editor(id, java.util.List.copyOf(a.sources), a.count, a.first, a.last)) }
            out.add(SectionEditors(key, java.util.List.copyOf(list)))
        }
        return out
    }

    /** REST 응답용(같은 내용) */
    fun anchorsJson(revisionId: UUID): JsonNode? = anchors(revisionId).map { RptJson.tree(it) }.orElse(null)
}
