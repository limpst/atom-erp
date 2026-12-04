package com.atomeng.erp.dem.application

import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.dem.adapter.out.persistence.DemJdbc
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 웹 화면용 DEM 목록 조회(읽기 전용) — 프로젝트 목록 · 패키지별 감리일지 · 도서 · 트랜스미털.
 * 단건 조회와 같은 권한 · 범위 규칙을 쓴다(감리일지 = dem:supervision-log:read 프로젝트 범위 + 패키지 감리자).
 */
@Service
class DemQueryService(
    private val dem: DemJdbc,
    private val projects: DemProjectService,
    private val structural: StructuralService,
    private val supervisors: SupervisorService,
    private val access: DemAccess,
    private val clock: Clock,
) {

    @Transactional(readOnly = true)
    fun projects(): List<MutableMap<String, Any?>> {
        val out = mutableListOf<MutableMap<String, Any?>>()
        for (id in dem.jdbc().queryForList("SELECT project_id FROM dem.project ORDER BY created_at DESC, project_id",
            UUID::class.java)) {
            if (access.allows("dem:project:read", id)) {   // DEM-02: PROJECT 범위는 투입 프로젝트만
                out.add(projects.view(id))
            }
        }
        return out
    }

    private fun projectOfPackage(wpId: UUID?): UUID =
        dem.jdbc().queryForList("SELECT project_id FROM dem.work_package WHERE id = ? AND deleted_at IS NULL",
            UUID::class.java, wpId).stream().findFirst()
            .orElseThrow { DomainException(DemErrors.NOT_FOUND, "업무 패키지 없음: $wpId") }

    /** 패키지의 감리일지 요약(최신 날짜 먼저). 잠금 여부 · 내용 해시 · 정정 건수 포함 */
    @Transactional(readOnly = true)
    fun dailyLogs(wpId: UUID?): List<MutableMap<String, Any?>> {
        val projectId = projectOfPackage(wpId)
        val today = LocalDate.now(clock.withZone(SEOUL))
        access.requireProject("dem:supervision-log:read", projectId) { emp ->
            supervisors.isActiveSupervisor(wpId, emp, today)
        }
        val out = mutableListOf<MutableMap<String, Any?>>()
        for (r in dem.jdbc().queryForList("""
                SELECT l.id, l.log_date, l.author_id, l.phase_code, l.progress_pct, l.workers_count, l.status,
                       l.late_sync, l.locked_at, l.content_sha256, l.version,
                       (SELECT count(*) FROM dem.log_amendment a WHERE a.daily_log_id = l.id) AS amendments,
                       (SELECT count(*) FROM dem.log_amendment a WHERE a.daily_log_id = l.id AND a.status = 'PENDING'
                           AND NOT EXISTS (SELECT 1 FROM dem.log_amendment_decision d
                                            WHERE d.amendment_id = a.id)) AS pending_amendments
                  FROM dem.daily_log l
                 WHERE l.work_package_id = ? AND l.deleted_at IS NULL
                 ORDER BY l.log_date DESC, l.author_id""".trimIndent(), wpId)) {
            val m = mutableMapOf<String, Any?>()
            m["id"] = r["id"]
            m["workPackageId"] = wpId
            m["logDate"] = DemJdbc.ld(r["log_date"])!!.toString()
            m["authorId"] = r["author_id"]
            m["phaseCode"] = r["phase_code"]
            m["progressPct"] = r["progress_pct"]
            m["workersCount"] = r["workers_count"]
            m["status"] = r["status"]
            m["locked"] = "LOCKED" == r["status"]
            m["lateSync"] = r["late_sync"]
            val lockedAt = DemJdbc.inst(r["locked_at"])
            m["lockedAt"] = lockedAt?.toString()
            m["contentSha256"] = r["content_sha256"]
            m["amendments"] = (r["amendments"] as Number).toInt()
            m["pendingAmendments"] = (r["pending_amendments"] as Number).toInt()
            m["version"] = (r["version"] as Number).toLong()
            out.add(m)
        }
        return out
    }

    /** 패키지의 도서(리비전 · 미결 의견 수 포함) — 도서번호 순 */
    @Transactional(readOnly = true)
    fun documents(wpId: UUID?): List<MutableMap<String, Any?>> {
        access.requirePackage("dem:revision:read", wpId, false)
        val out = mutableListOf<MutableMap<String, Any?>>()
        for (id in dem.jdbc().queryForList(
            "SELECT id FROM dem.document WHERE work_package_id = ? ORDER BY doc_no, id", UUID::class.java, wpId)) {
            out.add(structural.document(id))
        }
        return out
    }

    /** 패키지의 트랜스미털(최신 먼저) + 포함 리비전 */
    @Transactional(readOnly = true)
    fun transmittals(wpId: UUID?): List<MutableMap<String, Any?>> {
        access.requirePackage("dem:revision:read", wpId, false)
        val out = mutableListOf<MutableMap<String, Any?>>()
        for (t in dem.jdbc().queryForList("""
                SELECT id, transmittal_no, purpose, recipient_name, issued_at, issued_by
                  FROM dem.transmittal WHERE work_package_id = ? ORDER BY issued_at DESC, transmittal_no DESC""".trimIndent(),
            wpId)) {
            val m = mutableMapOf<String, Any?>()
            m["id"] = t["id"]
            m["transmittalNo"] = t["transmittal_no"]
            m["purpose"] = t["purpose"]
            m["recipientName"] = t["recipient_name"]
            m["issuedAt"] = DemJdbc.inst(t["issued_at"]).toString()
            m["issuedBy"] = t["issued_by"]
            val revs = mutableListOf<Map<String, Any?>>()
            for (r in dem.jdbc().queryForList("""
                    SELECT r.id, d.doc_no, r.rev_code, r.issued_rev FROM dem.transmittal_item i
                      JOIN dem.document_revision r ON r.id = i.revision_id JOIN dem.document d ON d.id = r.document_id
                     WHERE i.transmittal_id = ? ORDER BY d.doc_no""".trimIndent(), t["id"])) {
                val x = mutableMapOf<String, Any?>()
                x["revisionId"] = r["id"]
                x["docNo"] = r["doc_no"]
                x["revCode"] = r["rev_code"]
                x["issuedRev"] = r["issued_rev"]
                revs.add(x)
            }
            m["revisions"] = revs
            out.add(m)
        }
        return out
    }

    private companion object {
        val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")
    }
}
