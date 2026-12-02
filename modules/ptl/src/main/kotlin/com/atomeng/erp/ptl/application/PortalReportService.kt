package com.atomeng.erp.ptl.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.core.util.Hashing
import com.atomeng.erp.ptl.domain.WatermarkStamp
import com.atomeng.common.core.text.isBlankJava
import com.atomeng.common.core.text.stripJava
import com.atomeng.erp.rpt.api.RptPublishedDocumentQuery
import java.sql.Timestamp
import java.time.Clock
import java.util.UUID
import java.util.regex.Pattern
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 납품 보고서 열람 · 워터마크 다운로드 (FR-PTL-006 · BR-PTL-003 · 012, 09-IMPL Step 6 일부 · 7).
 * 목록 · 상세는 ptl.published_report(RLS) 만 읽는다 — 다른 고객사 행은 DB 가 돌려주지 않는다.
 * 다운로드: RLS 로 행 확인 → rpt::api 로 WORM 원본(해시 재검증) → 고객 id · 시각 · 다운로드 id 워터마크 → 다운로드 감사
 * (ptl.report_download, append-only) + 접근 로그 + core 감사 로그(EXPORT).
 */
@Service
class PortalReportService(
    private val jdbc: JdbcTemplate,
    private val rls: PortalRls,
    private val accessLog: PortalAccessLog,
    private val rptDocs: RptPublishedDocumentQuery,
    private val watermarker: PdfWatermarker,
    private val audit: AuditLog,
    private val clock: Clock,
    private val rateLimiter: PortalDownloadRateLimiter,
) {

    @JvmRecord
    @Suppress("ArrayInDataClass")   // Java record 와 같이 배열은 참조 비교
    data class Download(val downloadId: UUID, val fileName: String, val pdf: ByteArray, val sha256: String)

    @Transactional
    fun list(c: PortalAccess.Customer): List<Map<String, Any?>> =
        rls.asCustomer(c.customerId) {
            jdbc.queryForList("SELECT * FROM ptl.published_report ORDER BY delivered_at DESC, rev_no DESC")
                .map { view(it) }
        }

    @Transactional
    fun get(c: PortalAccess.Customer, id: UUID): Map<String, Any?> {
        val row = rls.asCustomer(c.customerId) {
            val r = find(id)
            if (r != null) {
                accessLog.appendInContext(c.customerId, c.actorId, "VIEW", "PublishedReport", id, null)
            }
            r
        } ?: throw hidden(c, id)
        return view(row)
    }

    @Transactional
    fun download(c: PortalAccess.Customer, id: UUID, clientIp: String?): Download {
        rateLimiter.acquire(c.customerId)   // PTL-03 고객사별 속도 제한(워터마크 작업 전에)
        val row = rls.asCustomer(c.customerId) { find(id) } ?: throw hidden(c, id)
        val status = row["status"] as String?
        if ("SUPERSEDED" == status) {
            throw DomainException(PtlErrors.REPORT_SUPERSEDED, "정정본으로 대체된 보고서는 다운로드할 수 없습니다: $id")
                .with("supersededByRevisionId", row["superseded_by_revision_id"])
                .with("banner", SUPERSEDED_BANNER)
        }
        if ("REVOKED" == status) {
            throw DomainException(PtlErrors.REPORT_REVOKED, "공개가 회수된 보고서입니다: $id")
        }
        val revisionId = row["revision_id"] as UUID
        val expected = (row["pdf_sha256"] as String).stripJava()
        val source: ByteArray
        try {
            source = rptDocs.publishedPdf(revisionId)
        } catch (e: RuntimeException) {
            throw DomainException(PtlErrors.SOURCE_INTEGRITY, "발행본 원본을 확인할 수 없습니다: " + e.message)
        }
        if (Hashing.sha256Hex(source) != expected) {
            throw DomainException(PtlErrors.SOURCE_INTEGRITY, "발행본 원본 해시가 공개 시점과 다릅니다: $revisionId")
        }
        val now = clock.instant()
        val downloadId = UuidV7.next()
        val stamp = WatermarkStamp(c.customerId, downloadId, now)
        val out = watermarker.apply(source, stamp)
        rls.runAsCustomer(c.customerId) {
            jdbc.update("""
                INSERT INTO ptl.report_download(id, customer_id, published_report_id, actor_id, downloaded_at,
                                                watermark_text, source_sha256, output_sha256, client_ip)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(), downloadId, c.customerId, id, c.actorId,
                Timestamp.from(now), stamp.summary(), expected, out.sha256, maskIp(clientIp))
            accessLog.appendInContext(c.customerId, c.actorId, "DOWNLOAD", "PublishedReport", id,
                "download-id $downloadId")
        }
        val after = mutableMapOf<String, Any?>()
        after["downloadId"] = downloadId
        after["customerId"] = c.customerId
        after["revisionId"] = revisionId
        after["outputSha256"] = out.sha256
        audit.append("PTL", AuditLog.Action.EXPORT, "PublishedReport", id, null, after)
        val file = "report-%s-rev%s-%s.pdf".format(row["report_id"], row["rev_no"], downloadId)
        return Download(downloadId, file, out.pdf, out.sha256)
    }

    /** 내 고객사의 다운로드 감사 이력(FR-PTL-019 조직 접근 로그 일부) */
    @Transactional
    fun downloads(c: PortalAccess.Customer): List<Map<String, Any?>> =
        rls.asCustomer(c.customerId) {
            jdbc.queryForList("""
                SELECT id AS "downloadId", published_report_id AS "reportId", actor_id AS "actorId",
                       downloaded_at AS "downloadedAt", output_sha256 AS "outputSha256"
                  FROM ptl.report_download ORDER BY downloaded_at DESC, id DESC
                """.trimIndent()).map { PtlRows.normalize(it) }
        }

    private fun find(id: UUID): Map<String, Any?>? =
        jdbc.queryForList("SELECT * FROM ptl.published_report WHERE id = ?", id).firstOrNull()

    private fun hidden(c: PortalAccess.Customer, id: UUID): DomainException {
        accessLog.denied(c, "PublishedReport", id, "NOT_FOUND_OR_OTHER_CUSTOMER")
        return DomainException(PtlErrors.NOT_FOUND, "보고서 없음: $id")
    }

    companion object {
        const val SUPERSEDED_BANNER = "이 보고서는 정정본으로 대체되었습니다. 최신 정정본을 확인하세요(열람만 가능)."

        private val DOT: Pattern = Pattern.compile("\\.")

        @JvmStatic
        internal fun view(raw: Map<String, Any?>): Map<String, Any?> {
            val r = PtlRows.normalize(raw)
            val m = mutableMapOf<String, Any?>()
            m["id"] = r["id"]
            m["reportId"] = r["report_id"]
            m["revisionId"] = r["revision_id"]
            m["revNo"] = r["rev_no"]
            m["facilityId"] = r["facility_id"]
            m["reportType"] = r["report_type"]
            m["title"] = r["title"]
            m["inspectionDate"] = r["inspection_date"]
            m["safetyGrade"] = r["safety_grade"]?.toString()?.stripJava()
            m["pageCount"] = r["page_count"]
            m["deliveredAt"] = r["delivered_at"]
            m["status"] = r["status"]
            val superseded = "SUPERSEDED" == r["status"]
            m["downloadable"] = "PUBLISHED" == r["status"]
            m["banner"] = if (superseded) SUPERSEDED_BANNER else null
            m["supersededByRevisionId"] = r["superseded_by_revision_id"]
            m["supersededReason"] = r["superseded_reason"]
            m["supersededAt"] = r["superseded_at"]
            return m
        }

        /** IP 앞 2옥텟만 보관(개인정보 최소화, B7.1) */
        @JvmStatic
        internal fun maskIp(ip: String?): String? {
            if (ip == null || ip.isBlankJava()) {
                return null
            }
            val p = DOT.split(ip)
            if (p.size == 4) {
                return p[0] + "." + p[1] + ".x.x"
            }
            val colon = ip.indexOf(':', ip.indexOf(':') + 1)
            return (if (colon > 0) ip.substring(0, colon) else ip) + ":x"
        }
    }
}
