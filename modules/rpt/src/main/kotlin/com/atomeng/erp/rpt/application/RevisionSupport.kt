package com.atomeng.erp.rpt.application

import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.rpt.adapter.out.persistence.RptJdbc
import com.atomeng.erp.rpt.domain.ReportStatus
import com.atomeng.erp.rpt.domain.RptCodes
import com.atomeng.erp.rpt.domain.RptJson
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.util.EnumSet
import java.util.UUID
import org.springframework.stereotype.Component

/**
 * 리비전 공통 — 잠금 조회 · 프로젝트 범위 확인 · 상태 전이(A6, 보고서 상태 동기화) · 본문 정규 해시(렌더 최신성).
 */
@Component
class RevisionSupport(
    private val rpt: RptJdbc,
    private val access: RptAccess,
    private val actor: CurrentActor,
    private val clock: Clock,
) {

    /** 리비전 + 보고서 행 */
    @JvmRecord
    data class Ctx(val rev: Map<String, Any?>, val report: Map<String, Any?>) {
        fun revId(): UUID = RptJdbc.uuid(rev, "id")!!

        fun reportId(): UUID = RptJdbc.uuid(report, "id")!!

        fun projectId(): UUID? = RptJdbc.uuid(report, "project_id")

        fun revNo(): Int = RptJdbc.integer(rev, "rev_no")

        fun status(): ReportStatus = ReportStatus.valueOf(RptJdbc.str(rev, "status")!!)

        fun snapshotId(): UUID? = RptJdbc.uuid(rev, "snapshot_id")
    }

    fun jdbc(): RptJdbc = rpt

    fun actorId(): UUID = actor.actorIdOrSystem()

    fun today(): LocalDate = LocalDate.now(clock.withZone(SEOUL))

    fun clock(): Clock = clock

    /** 리비전 잠금(FOR UPDATE) + 프로젝트 범위 확인 */
    fun lock(revId: UUID?, permission: String): Ctx {
        val rev = rpt.lock("report_revision", revId)
        val report = rpt.lock("report", RptJdbc.uuid(rev, "report_id"))
        access.requireProject(permission, RptJdbc.uuid(report, "project_id"))
        val c = Ctx(rev, report)
        if (access.isClientScope(permission) && !c.status().isFrozen()) {
            // SEC-RPT-02: 고객(CLIENT 범위)에게 미발행 리비전은 존재 자체를 드러내지 않는다
            throw DomainException(RptCodes.NOT_FOUND, "리비전을 찾을 수 없습니다")
        }
        return c
    }

    fun read(revId: UUID?, permission: String): Ctx {
        val rev = rpt.get("report_revision", revId)
        val report = rpt.get("report", RptJdbc.uuid(rev, "report_id"))
        access.requireProject(permission, RptJdbc.uuid(report, "project_id"))
        val c = Ctx(rev, report)
        if (access.isClientScope(permission) && !c.status().isFrozen()) {
            // SEC-RPT-02: 고객(CLIENT 범위)에게 미발행 리비전은 존재 자체를 드러내지 않는다
            throw DomainException(RptCodes.NOT_FOUND, "리비전을 찾을 수 없습니다")
        }
        return c
    }

    fun requireStatus(c: Ctx, vararg allowed: ReportStatus) {
        val s: MutableSet<ReportStatus> = EnumSet.noneOf(ReportStatus::class.java)
        s.addAll(allowed)
        if (!s.contains(c.status())) {
            throw DomainException(RptCodes.STATE, "현재 상태(%s)에서는 할 수 없습니다 — 허용: %s".format(c.status(), s))
        }
    }

    /** A6 전이 검사 후 리비전 상태 갱신 + 보고서 상태 동기화(현재 리비전일 때) */
    fun transition(c: Ctx, target: ReportStatus) {
        c.status().transitionTo(target)
        rpt.jdbc().update("UPDATE rpt.report_revision SET status = ?, version = version + 1, updated_at = now(), "
            + "updated_by = ? WHERE id = ?", target.name, actorId(), c.revId())
        syncReport(c.reportId())
    }

    fun touch(revId: UUID?) {
        rpt.jdbc().update("UPDATE rpt.report_revision SET version = version + 1, updated_at = now(), updated_by = ? "
            + "WHERE id = ?", actorId(), revId)
    }

    fun syncReport(reportId: UUID?) {
        rpt.jdbc().update("""
            UPDATE rpt.report r SET status = v.status, version = r.version + 1, updated_at = now(), updated_by = ?
              FROM rpt.report_revision v
             WHERE r.id = ? AND v.report_id = r.id AND v.rev_no = r.current_rev
            """.trimIndent(), actorId(), reportId)
    }

    /**
     * 본문 정규 해시 — 섹션 · 블록(종류 · 텍스트 · 데이터) · 등급(산정 · 확정 · 점수). 렌더 시 기록하고, 검토 요청 · 발행 때
     * 최신 렌더와 같아야 한다(편집 후 재렌더 강제).
     */
    fun contentHash(revId: UUID?): String {
        val blocks = rpt.jdbc().queryForList("""
            SELECT s.section_key, s.title, s.order_no AS s_order, b.order_no, b.kind, b.text, b.data::text AS data
              FROM rpt.section s LEFT JOIN rpt.block b ON b.section_id = s.id
             WHERE s.revision_id = ? ORDER BY s.order_no, b.order_no
            """.trimIndent(), revId)
        val parts = ArrayList<Any>()
        for (b in blocks) {
            val m = LinkedHashMap<String, Any?>()
            m["s"] = b["section_key"]
            m["t"] = b["title"]
            m["k"] = b["kind"]
            m["x"] = b["text"]
            m["d"] = if (b["data"] == null) null else RptJdbc.tree(b["data"])
            parts.add(m)
        }
        val g = rpt.jdbc().queryForList(
            "SELECT computed_grade, final_grade, weighted_score, result_sha256 FROM rpt.grade_result WHERE revision_id = ?",
            revId)
        val root = LinkedHashMap<String, Any?>()
        root["blocks"] = parts
        root["grade"] = if (g.isEmpty()) null else g[0]
        return RptJson.sha256(root)
    }

    fun storeContentHash(revId: UUID?) {
        rpt.jdbc().update("UPDATE rpt.report_revision SET content_hash = ? WHERE id = ?", contentHash(revId), revId)
    }

    companion object {
        @JvmField
        val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")
    }
}
