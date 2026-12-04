package com.atomeng.erp.rpt.application

import com.atomeng.common.core.util.Hashing
import com.atomeng.erp.rpt.adapter.out.persistence.RptJdbc
import com.atomeng.erp.rpt.api.RptPublishedDocumentQuery
import com.atomeng.erp.rpt.api.RptPublishedDocumentQuery.PublishedDocument
import java.util.Optional
import java.util.UUID
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/** rpt::api [RptPublishedDocumentQuery] 구현 — 발행 상태 리비전만, PDF 는 WORM(reports) 원본 + 해시 재검증 */
@Service
class RptPublishedDocumentService(
    private val rpt: RptJdbc,
    private val storage: RptStorage,
) : RptPublishedDocumentQuery {

    @Transactional(readOnly = true)
    override fun publishedDocument(revisionId: UUID): Optional<PublishedDocument> =
        row(revisionId).map { r ->
            PublishedDocument(RptJdbc.uuid(r, "id"), RptJdbc.uuid(r, "report_id"),
                RptJdbc.integer(r, "rev_no"), RptJdbc.uuid(r, "project_id"), RptJdbc.uuid(r, "facility_id"),
                RptJdbc.str(r, "report_type"), RptJdbc.str(r, "title"), RptJdbc.localDate(r["inspection_date"]),
                RptJdbc.str(r, "status"), RptJdbc.str(r, "final_grade"), RptJdbc.str(r, "pdf_sha256"),
                if (r["page_count"] == null) null else RptJdbc.integer(r, "page_count"),
                RptJdbc.instant(r["published_at"]), RptJdbc.instant(r["delivered_at"]),
                RptJdbc.uuid(r, "superseded_by"), RptJdbc.str(r, "change_note"))
        }

    @Transactional(readOnly = true)
    override fun publishedPdf(revisionId: UUID): ByteArray {
        val r = row(revisionId)
            .orElseThrow { IllegalArgumentException("발행본이 아닌 리비전: $revisionId") }
        val pdf = storage.get(RptStorage.PUBLISHED, RptJdbc.str(r, "pdf_object_key"))
        if (Hashing.sha256Hex(pdf) != RptJdbc.str(r, "pdf_sha256")) {
            throw IllegalStateException("발행본 PDF 해시 불일치(WORM 무결성): $revisionId")
        }
        return pdf
    }

    private fun row(revisionId: UUID): Optional<Map<String, Any?>> =
        Optional.ofNullable(rpt.jdbc().queryForList("""
            SELECT v.id, v.report_id, v.rev_no, v.status, v.pdf_object_key, v.pdf_sha256, v.page_count, v.published_at,
                   v.delivered_at, v.superseded_by, v.change_note, r.project_id, r.facility_id, r.report_type, r.title,
                   r.inspection_date, g.final_grade
              FROM rpt.report_revision v
              JOIN rpt.report r ON r.id = v.report_id
              LEFT JOIN rpt.grade_result g ON g.revision_id = v.id
             WHERE v.id = ? AND v.status IN ('PUBLISHED','DELIVERED','SUPERSEDED')
            """.trimIndent(), revisionId).firstOrNull())
}
