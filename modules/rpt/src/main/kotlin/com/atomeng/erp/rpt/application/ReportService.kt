package com.atomeng.erp.rpt.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.rpt.adapter.out.persistence.RptJdbc
import com.atomeng.erp.rpt.domain.ReportStatus
import com.atomeng.erp.rpt.domain.ReportType
import com.atomeng.erp.rpt.domain.RptCodes
import com.atomeng.erp.rpt.domain.i18n.ReportGlossaries
import java.time.LocalDate
import java.util.Optional
import java.util.UUID
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 보고서 생성 · 조회 · 정정본(새 리비전) (FR-RPT-001 · 014 · 016, BR-RPT-008 · 010).
 * 템플릿 버전은 생성 시점에 유효한 DEPLOYED 버전으로 고정되고(BR-RPT-010, TC-RPT-010), 진행 중 보고서는 바뀌지 않는다.
 */
@Service
class ReportService(
    private val sup: RevisionSupport,
    private val access: RptAccess,
    private val props: RptProperties,
    private val audit: AuditLog,
    private val ownership: FacilityOwnershipGuard,
) {

    @JvmRecord
    data class CreateReport(val projectId: UUID?, val facilityId: UUID?, val reportType: String?, val title: String?,
                            val inspectionDate: LocalDate?, val locale: String?, val facilityClass: String?,
                            val dueDate: LocalDate?, val templateVersionId: UUID?)

    private val rpt: RptJdbc = sup.jdbc()

    @Transactional
    fun create(c: CreateReport): Map<String, Any?> {
        access.requireProject("rpt:report:create", c.projectId)
        ownership.requireSameClient(c.projectId, c.facilityId)   // SEC-RPT-04
        val type: ReportType
        try {
            type = ReportType.valueOf(c.reportType!!)
        } catch (e: IllegalArgumentException) {
            throw DomainException(RptCodes.INVALID, "보고서 유형 오류: " + c.reportType)
        }
        val locale = c.locale ?: "ko"
        if (!ReportGlossaries.isSupported(locale)) {
            throw DomainException(RptCodes.INVALID, "지원하지 않는 보고서 언어: $locale (지원: ${ReportGlossaries.LANGUAGES})")
        }
        val tv = if (c.templateVersionId != null) requireDeployed(c.templateVersionId)
        else effectiveTemplate(type, locale, sup.today())
        val id = UuidV7.next()
        val revId = UuidV7.next()
        val by = sup.actorId()
        try {
            rpt.jdbc().update("""
                INSERT INTO rpt.report(id, project_id, facility_id, report_type, template_version_id, facility_class,
                                       locale, title, inspection_date, status, current_rev, due_date, created_by, updated_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', 1, ?, ?, ?)
                """.trimIndent(),
                id, c.projectId, c.facilityId, type.name, tv,
                c.facilityClass ?: props.facilityClass, locale, c.title,
                RptJdbc.d(c.inspectionDate), RptJdbc.d(c.dueDate), by, by)
        } catch (e: DataIntegrityViolationException) {
            throw DomainException(RptCodes.INVALID, "프로젝트가 없거나 입력이 제약을 어깁니다: " + c.projectId)
        }
        // 다국어(V0066): Rev.1 언어 = 보고서 locale, 템플릿은 보고서에 고정한 것(template_version_id NULL)
        rpt.jdbc().update("INSERT INTO rpt.report_revision(id, report_id, rev_no, status, language, created_by, updated_by) "
            + "VALUES (?, ?, 1, 'DRAFT', ?, ?, ?)", revId, id, locale, by, by)
        audit.append("RPT", AuditLog.Action.CREATE, "Report", id, null,
            java.util.Map.of("projectId", c.projectId, "type", type.name, "templateVersionId", tv))
        return report(id)
    }

    private fun requireDeployed(templateVersionId: UUID): UUID {
        val rows = rpt.jdbc().queryForList(
            "SELECT id FROM rpt.template_version WHERE id = ? AND status = 'DEPLOYED'", templateVersionId)
        if (rows.isEmpty()) {
            throw DomainException(RptCodes.TEMPLATE_NOT_FOUND, "DEPLOYED 템플릿 버전이 아님: $templateVersionId")
        }
        return templateVersionId
    }

    /** 오늘 유효한 DEPLOYED 템플릿(유형 전용 우선, 없으면 RT_COMMON) */
    internal fun effectiveTemplate(type: ReportType, locale: String, today: LocalDate): UUID? {
        val rows = rpt.jdbc().queryForList("""
            SELECT tv.id FROM rpt.template_version tv JOIN rpt.template t ON t.id = tv.template_id
             WHERE t.report_type IN (?, 'RT_COMMON') AND t.locale = ? AND tv.status = 'DEPLOYED'
               AND tv.deleted_at IS NULL AND tv.effective_from <= ? AND (tv.effective_to IS NULL OR tv.effective_to > ?)
             ORDER BY (t.report_type = ?) DESC, tv.effective_from DESC LIMIT 1
            """.trimIndent(),
            type.name, locale, RptJdbc.d(today), RptJdbc.d(today), type.name)
        if (rows.isEmpty()) {
            throw DomainException(RptCodes.TEMPLATE_NOT_FOUND, "오늘 유효한 템플릿 버전이 없습니다: $type")
        }
        return RptJdbc.uuid(rows[0], "id")
    }

    /**
     * 리비전 언어의 템플릿 버전 — 보고서 locale 과 같으면 NULL(보고서 템플릿 그대로, BR-RPT-010),
     * 다르면 그 언어의 오늘 유효한 DEPLOYED 템플릿(유형 전용 우선, 없으면 RT_COMMON). 없으면 RPT-422-007.
     */
    internal fun languageTemplate(report: Map<String, Any?>, language: String): UUID? {
        if (!ReportGlossaries.isSupported(language)) {
            throw DomainException(RptCodes.INVALID, "지원하지 않는 보고서 언어: $language (지원: ${ReportGlossaries.LANGUAGES})")
        }
        if (language == (RptJdbc.str(report, "locale") ?: "ko")) {
            return null
        }
        return effectiveTemplate(ReportType.valueOf(RptJdbc.str(report, "report_type")!!), language, sup.today())
    }

    @Transactional(readOnly = true)
    fun get(reportId: UUID): Map<String, Any?> {
        val r = rpt.get("report", reportId)
        access.requireProject("rpt:report:read", RptJdbc.uuid(r, "project_id"))
        if (access.isClientScope("rpt:report:read")) {
            return clientView(reportId).orElseThrow { DomainException(RptCodes.NOT_FOUND, "보고서를 찾을 수 없습니다") }
        }
        return report(reportId)
    }

    @Transactional(readOnly = true)
    fun list(projectId: UUID): List<Map<String, Any?>> {
        access.requireProject("rpt:report:read", projectId)
        val client = access.isClientScope("rpt:report:read")
        return rpt.jdbc().queryForList("SELECT id FROM rpt.report WHERE project_id = ? AND deleted_at IS NULL "
            + "ORDER BY created_at", projectId)
            .mapNotNull { m -> if (client) clientView(RptJdbc.uuid(m, "id")).orElse(null) else report(RptJdbc.uuid(m, "id")) }
    }

    /** SEC-RPT-02: 고객(CLIENT 범위) 보기 — 발행 리비전만, 발행본이 없으면 보고서 자체를 숨긴다 */
    internal fun clientView(id: UUID?): Optional<Map<String, Any?>> {
        val v = report(id)
        @Suppress("UNCHECKED_CAST")   // report() 가 넣은 revisions 는 queryForList 결과(List<Map>)
        val published = (v["revisions"] as List<Map<String, Any?>>).stream()
            .filter { rv -> ReportStatus.valueOf(rv["status"].toString()).isFrozen() }.toList()
        if (published.isEmpty()) {
            return Optional.empty()
        }
        v["revisions"] = published
        v["currentRevisionId"] = published[published.size - 1]["id"]
        return Optional.of(v)
    }

    internal fun report(id: UUID?): MutableMap<String, Any?> {
        val r = rpt.get("report", id)
        val tv = rpt.get("template_version", RptJdbc.uuid(r, "template_version_id"))
        val v = LinkedHashMap<String, Any?>()
        v["id"] = id
        v["projectId"] = r["project_id"]
        v["facilityId"] = r["facility_id"]
        v["reportType"] = r["report_type"]
        v["title"] = r["title"]
        v["locale"] = r["locale"]
        v["facilityClass"] = r["facility_class"]
        v["inspectionDate"] = RptJdbc.localDate(r["inspection_date"])
        v["status"] = r["status"]
        v["currentRev"] = r["current_rev"]
        v["templateVersion"] = java.util.Map.of("id", tv["id"], "semver", tv["semver"],
            "effectiveFrom", RptJdbc.localDate(tv["effective_from"])!!.toString())
        v["version"] = RptJdbc.version(r)
        v["revisions"] = rpt.jdbc().queryForList("""
            SELECT id, rev_no AS "revNo", status, version, published_at AS "publishedAt", pdf_sha256 AS "pdfSha256",
                   superseded_by AS "supersededBy", delivered_at AS "deliveredAt", language
              FROM rpt.report_revision WHERE report_id = ? ORDER BY rev_no
            """.trimIndent(), id)
        val cur = rpt.jdbc().queryForMap(
            "SELECT id FROM rpt.report_revision WHERE report_id = ? AND rev_no = ?", id, r["current_rev"])
        v["currentRevisionId"] = cur["id"]
        return v
    }

    @Transactional(readOnly = true)
    fun revision(revId: UUID): Map<String, Any?> {
        val c = sup.read(revId, "rpt:report:read")
        return revisionView(c.revId())
    }

    internal fun revisionView(revId: UUID?): Map<String, Any?> {
        val r = rpt.get("report_revision", revId)
        val v = LinkedHashMap<String, Any?>()
        v["id"] = revId
        v["reportId"] = r["report_id"]
        v["revNo"] = r["rev_no"]
        v["status"] = r["status"]
        v["snapshotId"] = r["snapshot_id"]
        v["changeNote"] = r["change_note"]
        v["contentHash"] = RptJdbc.str(r, "content_hash")
        v["pdfSha256"] = RptJdbc.str(r, "pdf_sha256")
        v["hwpxSha256"] = RptJdbc.str(r, "hwpx_sha256")
        v["pdfObjectKey"] = r["pdf_object_key"]
        v["pageCount"] = r["page_count"]
        v["publishedAt"] = RptJdbc.instant(r["published_at"])
        v["deliveredAt"] = RptJdbc.instant(r["delivered_at"])
        v["supersededBy"] = r["superseded_by"]
        v["version"] = RptJdbc.version(r)
        v["language"] = RptJdbc.str(r, "language")
        v["languageTemplateVersionId"] = r["template_version_id"]
        val g = rpt.jdbc().queryForList("""
            SELECT computed_grade AS "computedGrade", final_grade AS "finalGrade", weighted_score AS "weightedScore"
              FROM rpt.grade_result WHERE revision_id = ?
            """.trimIndent(), revId)
        v["grade"] = if (g.isEmpty()) null else g[0]
        return v
    }

    /**
     * 정정본(Rev.N+1) 생성 (BR-RPT-008) — 현재 리비전이 PUBLISHED · DELIVERED 일 때만. reuseSnapshot 이면 이전 스냅샷을
     * 그대로 가리켜 SNAPSHOT_FROZEN 으로 시작(재동결도 가능). 이전 발행본은 새 리비전 발행 때 SUPERSEDED.
     */
    @Transactional
    @JvmOverloads
    fun createCorrection(reportId: UUID, changeNote: String?, reuseSnapshot: Boolean, language: String? = null):
        Map<String, Any?> {
        val report = rpt.lock("report", reportId)
        access.requireProject("rpt:report:create", RptJdbc.uuid(report, "project_id"))
        val cur = rpt.jdbc().queryForMap(
            "SELECT * FROM rpt.report_revision WHERE report_id = ? AND rev_no = ? FOR UPDATE",
            reportId, report["current_rev"])
        val st = ReportStatus.valueOf(RptJdbc.str(cur, "status")!!)
        if (st != ReportStatus.PUBLISHED && st != ReportStatus.DELIVERED) {
            throw DomainException(RptCodes.CORRECTION_NOT_ALLOWED,
                "정정본은 발행 · 납품된 현재 리비전에서만 만들 수 있습니다(현재 $st)")
        }
        val next = RptJdbc.integer(cur, "rev_no") + 1
        val snap = if (reuseSnapshot) RptJdbc.uuid(cur, "snapshot_id") else null
        // 다국어(V0066): 정정본은 이전 판의 언어 · 언어 템플릿을 잇는다. language 를 주면 그 언어로(템플릿은 오늘 유효한 것)
        val curLang = RptJdbc.str(cur, "language") ?: "ko"
        val lang = language ?: curLang
        val tvId: UUID? = if (lang == curLang) RptJdbc.uuid(cur, "template_version_id")
        else languageTemplate(report, lang)
        val revId = UuidV7.next()
        val by = sup.actorId()
        rpt.jdbc().update("""
            INSERT INTO rpt.report_revision(id, report_id, rev_no, snapshot_id, status, change_note, language,
                                            template_version_id, created_by, updated_by)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent(), revId, reportId, next, snap,
            if (snap == null) "DRAFT" else "SNAPSHOT_FROZEN", changeNote, lang, tvId, by, by)
        rpt.jdbc().update("UPDATE rpt.report SET current_rev = ?, version = version + 1, updated_at = now(), "
            + "updated_by = ? WHERE id = ?", next, by, reportId)
        sup.syncReport(reportId)
        audit.append("RPT", AuditLog.Action.CREATE, "ReportRevision", revId, null,
            java.util.Map.of("reportId", reportId, "revNo", next, "changeNote", changeNote))
        return revisionView(revId)
    }
}
