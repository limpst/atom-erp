package com.atomeng.erp.qar.application

import com.atomeng.erp.qar.adapter.out.persistence.QarJdbc
import com.atomeng.erp.rpt.api.RptRevisionQuery.AnchorSet
import com.atomeng.erp.rpt.api.RptRevisionQuery.RevisionContent
import com.atomeng.erp.rpt.api.RptRevisionQuery.RevisionInfo
import java.util.Optional
import java.util.UUID
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * GET /api/v1/qar/rounds/{roundId}/anchors (설계 B4 v0.2): 라운드 고정 리비전의 anchors.json(rpt::api
 * `RptRevisionQuery.anchors`) 프록시. ETag = `"revisionId:pdfSha256"`(제출 전이면 현재 렌더 해시) —
 * If-None-Match 일치면 304. anchors.json 이 없는 리비전은 섹션 목록(SECTION 폴백)을 돌려준다(TC-QAR-014).
 */
@Service
class AnchorService(private val sup: ReviewSupport) {

    @JvmRecord
    data class Result(val etag: String, val notModified: Boolean, val body: Map<String, Any?>?)

    @Transactional(readOnly = true)
    fun anchors(roundId: UUID, ifNoneMatch: String?): Result {
        val round = sup.round(roundId)
        sup.reviewOfRound(round, "qar:review:read")
        val revisionId = QarJdbc.uuid(round, "revision_id")
        var pdfSha = QarJdbc.str(round, "pdf_sha256")
        if (pdfSha == null) {
            val info: RevisionInfo = sup.revision(revisionId)
            pdfSha = info.renderedPdfSha256 ?: "none"
        }
        val etag = "\"" + revisionId + ":" + pdfSha + "\""
        if (ifNoneMatch != null && (ifNoneMatch == etag || ifNoneMatch == "W/$etag")) {
            return Result(etag, true, null)
        }
        val set: Optional<AnchorSet> = sup.rpt().anchors(revisionId)
        val body = LinkedHashMap<String, Any?>()
        body["roundId"] = roundId
        body["revisionId"] = revisionId
        body["pdfSha256"] = pdfSha
        if (set.isPresent) {
            body["source"] = set.get().source
            body["unit"] = set.get().unit
            body["pageCount"] = set.get().pageCount
            body["anchorsSha256"] = set.get().sha256
            body["anchors"] = set.get().anchors
        } else {
            val content: RevisionContent = sup.content(revisionId)
            val sections = ArrayList<Map<String, Any?>>()
            content.sections.forEach { s ->
                sections.add(mapOf("type" to "SECTION", "sectionKey" to s.sectionKey, "title" to s.title))
            }
            body["source"] = "SECTION_FALLBACK"
            body["anchors"] = sections
        }
        return Result(etag, false, body)
    }
}
