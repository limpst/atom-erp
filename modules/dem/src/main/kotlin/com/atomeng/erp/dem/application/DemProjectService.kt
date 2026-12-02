@file:Suppress("PLATFORM_CLASS_MAPPED_TO_KOTLIN") // java.util.Map.of/Set.of — Java 와 같은 불변 · null 거부 의미 유지

package com.atomeng.erp.dem.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.common.web.http.IfMatch
import com.atomeng.erp.dem.adapter.out.persistence.DemJdbc
import com.atomeng.erp.dem.api.DemEvents
import com.atomeng.erp.dem.domain.DemStates.ProjectStatus
import java.math.BigDecimal
import java.sql.Timestamp
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * DEM 프로젝트 · 업무 패키지 (FR-DEM-001 수동 경로, A6.1 상태 전이, BR-DEM-001, 설계 v0.3 해체 완료 · 종료 이벤트).
 * - DEM 프로젝트 = core.project 1:1 확장(dem.project) + 해체 대상 fac.building
 * - IN_PROGRESS(착공) 전이: 감리 패키지가 있으면 오늘 유효한 책임감리자 + 감리자 공백 없음(BR-DEM-001)
 * - 해체 완료 신고 → COMPLETING + `dem.demolition.completed`(buildingId — FAC 멸실 처리)
 * - 종료 → CLOSED + `dem.project.closed`
 */
@Service
class DemProjectService(
    private val dem: DemJdbc,
    private val outbox: OutboxPublisher,
    private val audit: AuditLog,
    private val actor: CurrentActor,
    private val clock: Clock,
    private val access: DemAccess,
) {

    @JvmRecord
    data class PackageSpec(val packageType: String?, val facilityId: UUID?, val locale: String?,
                           val designCode: String?, val currency: String?, val fxRateSnapshot: BigDecimal?,
                           val plannedStart: LocalDate?, val plannedEnd: LocalDate?)

    @JvmRecord
    data class Create(val projectId: UUID?, val buildingId: UUID?, val packages: List<PackageSpec>?)

    @JvmRecord
    data class Submission(val authorityName: String?, val submissionType: String?, val submittedAt: Instant?,
                          val receiptNo: String?, val status: String?, val bundleAttachmentIds: List<UUID>?)

    fun today(): LocalDate = LocalDate.now(clock.withZone(SEOUL))

    @Transactional
    fun create(c: Create): MutableMap<String, Any?> {
        val by = actor.actorIdOrSystem()
        if (c.packages == null || c.packages.isEmpty()) {
            throw DomainException(DemErrors.INVALID, "업무 패키지가 1개 이상 필요합니다")
        }
        val projects = dem.jdbc().queryForObject("SELECT count(*) FROM core.project WHERE id = ?",
            Int::class.javaObjectType, c.projectId)
        if (projects == null || projects == 0) {
            throw DomainException(DemErrors.NOT_FOUND, "프로젝트 없음: ${c.projectId}")
        }
        access.requireProject("dem:project:create", c.projectId, null)   // DEM-02: PM 은 투입 프로젝트만
        if (c.buildingId != null) {
            requireBuilding(c.buildingId)
        }
        val inserted = dem.jdbc().update("""
                INSERT INTO dem.project(project_id, building_id, created_by, updated_by) VALUES (?, ?, ?, ?)
                ON CONFLICT (project_id) DO NOTHING""".trimIndent(), c.projectId, c.buildingId, by, by)
        if (inserted == 0) {
            throw DomainException(DemErrors.INVALID, "이미 DEM 프로젝트로 등록된 프로젝트입니다: ${c.projectId}")
                .with("reason", "DEM_PROJECT_EXISTS")
        }
        for (p in c.packages) {
            val facility = p.facilityId ?: c.buildingId
            if (facility != null && p.facilityId != null) {
                requireBuilding(facility)
            }
            val id = UuidV7.next()
            dem.jdbc().update("""
                    INSERT INTO dem.work_package(id, project_id, facility_id, package_type, locale, design_code, currency,
                                                 fx_rate_snapshot, planned_start, planned_end, created_by, updated_by)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""".trimIndent(), id, c.projectId, facility,
                p.packageType, p.locale ?: "ko", p.designCode, p.currency ?: "KRW", p.fxRateSnapshot,
                DemJdbc.d(p.plannedStart), DemJdbc.d(p.plannedEnd), by, by)
            outbox.publish(DemEvents.WorkPackageCreated(id, c.projectId, p.packageType, facility))
        }
        audit.append("DEM", AuditLog.Action.CREATE, "dem-project", c.projectId, null,
            java.util.Map.of("buildingId", c.buildingId.toString(), "packages",
                c.packages.stream().map(PackageSpec::packageType).toList()))
        return view(c.projectId)
    }

    private fun requireBuilding(buildingId: UUID) {
        val st = dem.jdbc().queryForList("SELECT status FROM fac.building WHERE id = ? AND deleted_at IS NULL",
            String::class.java, buildingId)
        if (st.isEmpty()) {
            throw DomainException(DemErrors.NOT_FOUND, "시설물 없음: $buildingId")
        }
    }

    fun view(projectId: UUID?): MutableMap<String, Any?> {
        val p = dem.one("DEM 프로젝트", """
                SELECT project_id, building_id, status, completed_on, completion_submission_id, closed_at, version
                  FROM dem.project WHERE project_id = ?""".trimIndent(), projectId)
        val m = mutableMapOf<String, Any?>()
        m["projectId"] = p["project_id"]
        m["buildingId"] = p["building_id"]
        m["status"] = p["status"]
        m["completedOn"] = DemJdbc.ld(p["completed_on"])
        m["completionSubmissionId"] = p["completion_submission_id"]
        m["closedAt"] = DemJdbc.inst(p["closed_at"])
        m["version"] = p["version"]
        val pkgs = mutableListOf<Map<String, Any?>>()
        for (w in dem.jdbc().queryForList("""
                SELECT id, package_type, facility_id, status, locale, currency, supervisor_gap, version
                  FROM dem.work_package WHERE project_id = ? AND deleted_at IS NULL ORDER BY package_type""".trimIndent(),
            projectId)) {
            val x = mutableMapOf<String, Any?>()
            x["id"] = w["id"]
            x["packageType"] = w["package_type"]
            x["facilityId"] = w["facility_id"]
            x["status"] = w["status"]
            x["locale"] = w["locale"]
            x["currency"] = w["currency"]
            x["supervisorGap"] = w["supervisor_gap"]
            pkgs.add(x)
        }
        m["workPackages"] = pkgs
        return m
    }

    private fun lock(projectId: UUID?): MutableMap<String, Any?> =
        dem.one("DEM 프로젝트", "SELECT status, building_id, version FROM dem.project WHERE project_id = ? FOR UPDATE",
            projectId)

    /** A6.1 일반 전이(PLANNING · REVIEWING · PERMIT_PENDING · IN_PROGRESS · SUSPENDED). 완료 · 종료는 전용 명령 */
    @Transactional
    fun transition(projectId: UUID, target: String?, expectedVersion: Long?): MutableMap<String, Any?> {
        val to = parse(target)
        if (to == ProjectStatus.COMPLETING || to == ProjectStatus.CLOSED || to == ProjectStatus.DRAFT) {
            throw DomainException(DemErrors.INVALID, "$to 전이는 전용 명령(:complete-demolition · :close)으로만 합니다")
        }
        val p = lock(projectId)
        if (expectedVersion != null) {
            IfMatch.check(expectedVersion, (p["version"] as Number).toLong())
        }
        val from = ProjectStatus.valueOf(p["status"] as String)
        from.assertCanMoveTo(to)
        if (to == ProjectStatus.IN_PROGRESS) {
            assertSupervisorsReady(projectId, today())
        }
        update(projectId, to, null, null)
        audit.append("DEM", AuditLog.Action.UPDATE, "dem-project", projectId, java.util.Map.of("status", from.name),
            java.util.Map.of("status", to.name))
        return view(projectId)
    }

    /** BR-DEM-001: 감리 패키지마다 기준일 유효 책임감리자(ACTIVE) 1명 + 감리자 공백 플래그 없음 */
    internal fun assertSupervisorsReady(projectId: UUID?, on: LocalDate) {
        val missing = dem.jdbc().queryForList("""
                SELECT w.id, w.package_type, w.supervisor_gap FROM dem.work_package w
                 WHERE w.project_id = ? AND w.deleted_at IS NULL AND w.package_type IN ('DEM_SUPERVISION','STR_SUPERVISION')
                   AND (w.supervisor_gap OR NOT EXISTS (
                        SELECT 1 FROM dem.supervisor_assignment a
                         WHERE a.work_package_id = w.id AND a.role = 'CHIEF' AND a.status = 'ACTIVE' AND a.deleted_at IS NULL
                           AND a.valid_from <= ? AND (a.valid_to IS NULL OR a.valid_to >= ?)))""".trimIndent(),
            projectId, DemJdbc.d(on), DemJdbc.d(on))
        if (!missing.isEmpty()) {
            throw DomainException(DemErrors.SUPERVISOR_REQUIRED,
                "감리 패키지에 유효한 책임감리자가 없어 착공(IN_PROGRESS)할 수 없습니다(BR-DEM-001)")
                .with("reason", "DEM_SUPERVISOR_REQUIRED")
                .with("workPackageIds", missing.stream().map { r -> r["id"] }.toList())
        }
    }

    /** 해체 완료 신고 → COMPLETING + dem.demolition.completed (설계 v0.3, 구독자 FAC) */
    @Transactional
    fun completeDemolition(projectId: UUID, completedOn: LocalDate?, submissionId: UUID?): MutableMap<String, Any?> {
        val p = lock(projectId)
        val from = ProjectStatus.valueOf(p["status"] as String)
        from.assertCanMoveTo(ProjectStatus.COMPLETING)
        val buildingId = p["building_id"] as UUID?
            ?: throw DomainException(DemErrors.INVALID, "해체 대상 건축물(buildingId)이 연결되지 않은 프로젝트입니다")
                .with("reason", "DEM_BUILDING_REQUIRED")
        val on = completedOn ?: today()
        if (on.isAfter(today())) {
            throw DomainException(DemErrors.INVALID, "해체 완료일은 미래일 수 없습니다: $on")
        }
        if (submissionId != null) {
            val n = dem.jdbc().queryForObject("SELECT count(*) FROM dem.submission WHERE id = ? AND project_id = ?",
                Int::class.javaObjectType, submissionId, projectId)
            if (n == null || n == 0) {
                throw DomainException(DemErrors.NOT_FOUND, "이 프로젝트의 제출 기록 없음: $submissionId")
            }
        }
        update(projectId, ProjectStatus.COMPLETING, on, submissionId)
        val wp = primaryPackage(projectId)
        outbox.publish(DemEvents.DemolitionCompleted(projectId, wp, buildingId, on, submissionId))
        audit.append("DEM", AuditLog.Action.UPDATE, "dem-project", projectId, java.util.Map.of("status", from.name),
            java.util.Map.of("status", "COMPLETING", "completedOn", on.toString(), "buildingId", buildingId.toString()))
        return view(projectId)
    }

    /** 이벤트의 workPackageId: 해체 감리 패키지 우선, 없으면 첫 해체 패키지, 없으면 첫 패키지 */
    private fun primaryPackage(projectId: UUID): UUID? {
        val ids = dem.jdbc().queryForList("""
                SELECT id FROM dem.work_package WHERE project_id = ? AND deleted_at IS NULL
                 ORDER BY CASE package_type WHEN 'DEM_SUPERVISION' THEN 0 WHEN 'DEM_PLAN' THEN 1 WHEN 'DEM_SAFETY' THEN 2
                          WHEN 'DEM_TEMP' THEN 3 ELSE 9 END, id LIMIT 1""".trimIndent(), UUID::class.java, projectId)
        return if (ids.isEmpty()) null else ids[0]
    }

    /** 완료보고서 발행 · 제출 → CLOSED + dem.project.closed */
    @Transactional
    fun close(projectId: UUID): MutableMap<String, Any?> {
        val p = lock(projectId)
        val from = ProjectStatus.valueOf(p["status"] as String)
        from.assertCanMoveTo(ProjectStatus.CLOSED)
        update(projectId, ProjectStatus.CLOSED, null, null)
        dem.jdbc().update("UPDATE dem.project SET closed_at = ? WHERE project_id = ?", Timestamp.from(clock.instant()),
            projectId)
        val on = today()
        outbox.publish(DemEvents.ProjectClosed(projectId, p["building_id"] as UUID?, on))
        audit.append("DEM", AuditLog.Action.UPDATE, "dem-project", projectId, java.util.Map.of("status", from.name),
            java.util.Map.of("status", "CLOSED"))
        return view(projectId)
    }

    private fun update(projectId: UUID, to: ProjectStatus, completedOn: LocalDate?, submissionId: UUID?) {
        dem.jdbc().update("""
                UPDATE dem.project SET status = ?, completed_on = coalesce(?, completed_on),
                       completion_submission_id = coalesce(?, completion_submission_id),
                       updated_at = now(), updated_by = ?, version = version + 1
                 WHERE project_id = ?""".trimIndent(), to.name, DemJdbc.d(completedOn), submissionId,
            actor.actorIdOrSystem(), projectId)
    }

    /** 지자체 제출 기록(FR-DEM-011) — 같은 프로젝트 · 제출 유형 안에서 차수 자동 증가 */
    @Transactional
    fun submit(projectId: UUID, s: Submission): MutableMap<String, Any?> {
        lock(projectId)
        val by = actor.actorIdOrSystem()
        val seq = dem.jdbc().queryForObject("""
                SELECT coalesce(max(seq), 0) + 1 FROM dem.submission WHERE project_id = ? AND submission_type = ?""".trimIndent(),
            Int::class.javaObjectType, projectId, s.submissionType)
        val id = UuidV7.next()
        dem.jdbc().update("""
                INSERT INTO dem.submission(id, project_id, authority_name, submission_type, seq, submitted_at, receipt_no,
                                           status, bundle_attachment_ids, created_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?::uuid[], ?)""".trimIndent(), id, projectId, s.authorityName,
            s.submissionType, seq, Timestamp.from(s.submittedAt ?: clock.instant()), s.receiptNo,
            s.status ?: "SUBMITTED", DemJdbc.uuidArray(s.bundleAttachmentIds), by)
        val m = mutableMapOf<String, Any?>()
        m["id"] = id
        m["projectId"] = projectId
        m["submissionType"] = s.submissionType
        m["seq"] = seq
        m["status"] = s.status ?: "SUBMITTED"
        return m
    }

    companion object {
        @JvmField
        val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")

        /** 감리 패키지(BR-DEM-001 대상) */
        @JvmField
        val SUPERVISION_PACKAGES: Set<String> = java.util.Set.of("DEM_SUPERVISION", "STR_SUPERVISION")

        private fun parse(s: String?): ProjectStatus {
            try {
                return ProjectStatus.valueOf(s!!)
            } catch (e: IllegalArgumentException) {
                throw DomainException(DemErrors.INVALID, "알 수 없는 상태: $s")
            } catch (e: NullPointerException) {
                throw DomainException(DemErrors.INVALID, "알 수 없는 상태: $s")
            }
        }
    }
}
