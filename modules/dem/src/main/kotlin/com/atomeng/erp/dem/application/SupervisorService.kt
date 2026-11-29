@file:Suppress("PLATFORM_CLASS_MAPPED_TO_KOTLIN") // java.util.Map.of — Java 와 같은 불변 · null 거부 의미 유지

package com.atomeng.erp.dem.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.erp.dem.adapter.out.persistence.DemJdbc
import com.atomeng.erp.dem.api.DemEvents
import com.atomeng.erp.hrq.api.HrqEvents
import com.atomeng.erp.hrq.api.HrqQueryApi
import java.time.LocalDate
import java.util.UUID
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

/**
 * 감리자 지정 · 해제 · 공백 (FR-DEM-002, BR-DEM-002·003, A8, 10-IMPL Step 3, TC-DEM-001·002·003).
 * - 자격: rule SUPERVISOR_QUALIFICATION_CODES 중 하나를 hrq::api [HrqQueryApi.credentialsOf] 로 확인하되,
 *   `hrq.credential.expired` 로 받은 자격(dem.hrq_credential_block)은 HRQ 상태와 무관하게 무효로 본다
 *   (이벤트 수신 즉시 차단 — HRQ 만료 스캔과 DEM 사이 시차 제거). 퇴사(`hrq.employee.terminated`) 직원도 차단
 * - 동시 감리 한도(MAX_CONCURRENT_SUPERVISION.chief): 직원 단위 advisory lock 으로 직렬화 후 계수
 * - 책임감리자 기간 중복은 DB EXCLUDE(ex_chief_period, 23P01) → 409 DEM-409-003
 * - hrq_check_snapshot: 지정 시점 검증 결과 전체 보존(감사 증빙)
 */
@Service
class SupervisorService(
    private val dem: DemJdbc,
    private val rules: RuleParams,
    private val hrq: HrqQueryApi,
    private val outbox: OutboxPublisher,
    private val audit: AuditLog,
    private val actor: CurrentActor,
    private val access: DemAccess,
) {

    @JvmRecord
    data class Assign(val employeeId: UUID?, val role: String?, val validFrom: LocalDate?, val validTo: LocalDate?,
                      val reason: String?, val basisAttachmentId: UUID?)

    @Transactional
    fun assign(workPackageId: UUID, a: Assign): MutableMap<String, Any?> {
        val by = actor.actorIdOrSystem()
        if (a.validTo != null && a.validTo.isBefore(a.validFrom)) {
            throw DomainException(DemErrors.INVALID, "validTo 가 validFrom 보다 빠릅니다")
        }
        val wp = dem.one("업무 패키지", "SELECT project_id FROM dem.work_package WHERE id = ? AND deleted_at IS NULL FOR UPDATE",
            workPackageId)
        access.requireProject("dem:supervisor:assign", wp["project_id"] as UUID?, null)   // DEM-02
        // 보안 검토 2026-10-19 DEM-03(a): 지정하는 사람 ≠ 감리자(자기 감리 금지)
        if (by == a.employeeId) {
            throw DomainException(DemErrors.SELF_SUPERVISOR, "자기 자신을 감리자로 지정할 수 없습니다")
                .with("reason", "DEM_SELF_SUPERVISOR")
        }
        // 같은 직원 동시 지정 요청 직렬화(10-IMPL Step 3 함정: activeCount 경쟁 조건)
        dem.jdbc().queryForObject("SELECT 1 FROM (SELECT pg_advisory_xact_lock(hashtext(?))) l",
            Int::class.javaObjectType, "dem-supervisor:" + a.employeeId)

        val snapshot = LinkedHashMap<String, Any?>()
        snapshot["checkedOn"] = a.validFrom!!.toString()
        val reasons = qualificationReasons(a.employeeId, a.validFrom, snapshot)
        if (!reasons.isEmpty()) {
            throw DomainException(DemErrors.SUPERVISOR_NOT_QUALIFIED,
                "감리자 자격 요건 미충족(BR-DEM-002): " + reasons.joinToString(", "))
                .with("reason", "DEM_SUPERVISOR_NOT_QUALIFIED").with("reasons", reasons)
        }
        if ("CHIEF" == a.role) {
            val limit = rules.get("MAX_CONCURRENT_SUPERVISION", a.validFrom).path("chief").asInt(Int.MAX_VALUE)
            val active = dem.jdbc().queryForObject("""
                    SELECT count(DISTINCT work_package_id) FROM dem.supervisor_assignment
                     WHERE employee_id = ? AND role = 'CHIEF' AND status = 'ACTIVE' AND deleted_at IS NULL
                       AND work_package_id <> ?
                       AND daterange(valid_from, coalesce(valid_to, 'infinity'::date), '[]')
                           && daterange(?, coalesce(?, 'infinity'::date), '[]')""".trimIndent(),
                Int::class.javaObjectType, a.employeeId, workPackageId, DemJdbc.d(a.validFrom), DemJdbc.d(a.validTo))
            snapshot["activeChiefCount"] = active
            snapshot["maxConcurrentChief"] = limit
            if (active != null && active >= limit) {
                throw DomainException(DemErrors.SUPERVISOR_OVER_LIMIT,
                    "동시 감리 한도 초과(BR-DEM-003): 현재 %d / 한도 %d".format(active, limit))
                    .with("reason", "DEM_SUPERVISOR_OVER_LIMIT").with("activeCount", active).with("limit", limit)
            }
        }
        val id = UuidV7.next()
        try {
            dem.jdbc().update("""
                    INSERT INTO dem.supervisor_assignment(id, work_package_id, employee_id, role, valid_from, valid_to,
                                                          reason, basis_attachment_id, hrq_check_snapshot, created_by, updated_by)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?)""".trimIndent(), id, workPackageId, a.employeeId,
                a.role, DemJdbc.d(a.validFrom), DemJdbc.d(a.validTo), a.reason, a.basisAttachmentId,
                dem.json(snapshot), by, by)
        } catch (ex: DataIntegrityViolationException) {
            if (isExclusionViolation(ex)) {
                throw DomainException(DemErrors.CHIEF_PERIOD_OVERLAP,
                    "같은 업무 패키지에 기간이 겹치는 책임감리자가 이미 있습니다(TC-DEM-003)")
                    .with("reason", "DEM_CHIEF_PERIOD_OVERLAP")
            }
            throw ex
        }
        if ("CHIEF" == a.role) {   // 대체 책임감리자 지정 → 공백 해소
            dem.jdbc().update("""
                    UPDATE dem.work_package SET supervisor_gap = false, updated_at = now(), version = version + 1
                     WHERE id = ? AND supervisor_gap""".trimIndent(), workPackageId)
            dem.jdbc().update("UPDATE dem.supervisor_alert SET resolved_at = now() WHERE work_package_id = ? " +
                "AND resolved_at IS NULL", workPackageId)
        }
        outbox.publish(DemEvents.SupervisorAssigned(id, workPackageId, wp["project_id"] as UUID?, a.employeeId,
            a.role, a.validFrom, a.validTo))
        audit.append("DEM", AuditLog.Action.CREATE, "supervisor-assignment", id, null,
            java.util.Map.of("workPackageId", workPackageId, "employeeId", a.employeeId, "role", a.role))
        return view(id)
    }

    /**
     * BR-DEM-002 판정 — 빈 목록이면 적격. 사유: EMPLOYEE_TERMINATED · CREDENTIAL_EXPIRED(이벤트로 받은 만료) ·
     * NO_VALID_QUALIFICATION. snapshot 에 판정 근거를 채운다.
     */
    internal fun qualificationReasons(employeeId: UUID?, on: LocalDate, snapshot: MutableMap<String, Any?>): List<String> {
        val reasons = ArrayList<String>()
        val resigned = dem.jdbc().queryForList(
            "SELECT resigned_on FROM dem.hrq_employee_block WHERE employee_id = ?", java.sql.Date::class.java, employeeId)
            .stream().map { it.toLocalDate() }.toList()
        if (!resigned.isEmpty() && !resigned[0].isAfter(on)) {
            reasons.add("EMPLOYEE_TERMINATED")
        }
        val required = HashSet<String>()
        val any = rules.get("SUPERVISOR_QUALIFICATION_CODES", on).path("any")
        any.forEach { n -> required.add(n.asText()) }
        val blocked = HashSet(dem.jdbc().queryForList(
            "SELECT credential_id FROM dem.hrq_credential_block WHERE employee_id = ?", UUID::class.java, employeeId))
        val creds = hrq.credentialsOf(employeeId)
        val evaluated = ArrayList<Map<String, Any?>>()
        var qualified = false
        var expiredQualifying = false
        for (c in creds) {
            if (!required.contains(c.typeCode)) {
                continue
            }
            val blockedByEvent = blocked.contains(c.credentialId)
            val valid = c.validOn(on) && !blockedByEvent
            if (valid) {
                qualified = true
            } else if (blockedByEvent || "EXPIRED" == c.status ||
                (c.expiresOn != null && c.expiresOn.isBefore(on))) {
                expiredQualifying = true
            }
            val e = LinkedHashMap<String, Any?>()
            e["credentialId"] = c.credentialId.toString()
            e["typeCode"] = c.typeCode
            e["status"] = c.status
            e["expiresOn"] = c.expiresOn?.toString()
            e["expiredEventReceived"] = blockedByEvent
            e["valid"] = valid
            evaluated.add(e)
        }
        snapshot["requiredAnyOf"] = required.stream().sorted().toList()
        snapshot["credentials"] = evaluated
        snapshot["qualified"] = qualified
        if (!qualified) {
            reasons.add(if (expiredQualifying) "CREDENTIAL_EXPIRED" else "NO_VALID_QUALIFICATION")
        }
        snapshot["reasons"] = reasons
        return reasons
    }

    @Transactional
    fun release(assignmentId: UUID, releasedOn: LocalDate, reason: String?): MutableMap<String, Any?> {
        val a = dem.one("감리자 지정", """
                SELECT id, work_package_id, employee_id, valid_from, status FROM dem.supervisor_assignment
                 WHERE id = ? AND deleted_at IS NULL FOR UPDATE""".trimIndent(), assignmentId)
        access.requirePackage("dem:supervisor:assign", a["work_package_id"] as UUID?, false)   // DEM-02
        if ("ACTIVE" != a["status"]) {
            throw DomainException(DemErrors.INVALID_TRANSITION, "이미 해제된 지정입니다").with("reason", "DEM_INVALID_TRANSITION")
        }
        val from = DemJdbc.ld(a["valid_from"])
        val to = if (releasedOn.isBefore(from)) from!! else releasedOn
        doRelease(a["id"] as UUID?, a["work_package_id"] as UUID?, a["employee_id"] as UUID?, to, reason ?: "MANUAL")
        return view(assignmentId)
    }

    private fun doRelease(id: UUID?, wpId: UUID?, employeeId: UUID?, on: LocalDate, reason: String) {
        dem.jdbc().update("""
                UPDATE dem.supervisor_assignment SET status = 'RELEASED', valid_to = ?, release_reason = ?,
                       updated_at = now(), updated_by = ?, version = version + 1 WHERE id = ?""".trimIndent(),
            DemJdbc.d(on), reason, actor.actorIdOrSystem(), id)
        outbox.publish(DemEvents.SupervisorReleased(id, wpId, employeeId, on, reason))
        audit.append("DEM", AuditLog.Action.UPDATE, "supervisor-assignment", id, java.util.Map.of("status", "ACTIVE"),
            java.util.Map.of("status", "RELEASED", "validTo", on.toString(), "reason", reason))
    }

    fun view(assignmentId: UUID?): MutableMap<String, Any?> {
        val r = dem.one("감리자 지정", """
                SELECT id, work_package_id, employee_id, role, valid_from, valid_to, status, release_reason,
                       hrq_check_snapshot::text AS snap, version FROM dem.supervisor_assignment WHERE id = ?""".trimIndent(),
            assignmentId)
        val m = LinkedHashMap<String, Any?>()
        m["id"] = r["id"]
        m["workPackageId"] = r["work_package_id"]
        m["employeeId"] = r["employee_id"]
        m["role"] = r["role"]
        m["validFrom"] = DemJdbc.ld(r["valid_from"])
        m["validTo"] = DemJdbc.ld(r["valid_to"])
        m["status"] = r["status"]
        m["releaseReason"] = r["release_reason"]
        m["hrqCheckSnapshot"] = dem.tree(r["snap"] as String?)
        m["version"] = r["version"]
        return m
    }

    /** GET /work-packages/{id}/supervisors — DEM-02 범위(투입 인원 · 그 패키지 활성 감리자) 검사 후 목록 · 경고 */
    @Transactional(readOnly = true)
    fun listWithAlerts(workPackageId: UUID): Map<String, Any?> {
        access.requirePackage("dem:supervisor:read", workPackageId, true)
        return java.util.Map.of("assignments", list(workPackageId), "alerts", alerts(workPackageId))
    }

    fun list(workPackageId: UUID?): List<MutableMap<String, Any?>> =
        dem.jdbc().queryForList("SELECT id FROM dem.supervisor_assignment WHERE work_package_id = ? " +
            "AND deleted_at IS NULL ORDER BY valid_from, id", UUID::class.java, workPackageId)
            .stream().map { id -> view(id) }.toList()

    /** 기준일에 업무 패키지의 ACTIVE 감리자(역할 무관)인가 — 일지 작성 권한 */
    fun isActiveSupervisor(workPackageId: UUID?, employeeId: UUID?, on: LocalDate): Boolean {
        val n = dem.jdbc().queryForObject("""
                SELECT count(*) FROM dem.supervisor_assignment
                 WHERE work_package_id = ? AND employee_id = ? AND status = 'ACTIVE' AND deleted_at IS NULL
                   AND valid_from <= ? AND (valid_to IS NULL OR valid_to >= ?)""".trimIndent(),
            Int::class.javaObjectType, workPackageId, employeeId, DemJdbc.d(on), DemJdbc.d(on))
        return n != null && n > 0
    }

    // ------------------------------------------------------------------ HRQ 이벤트 (A8 감리자 공백)

    /**
     * hrq.credential.expired — 만료 자격을 읽기 모델에 기록(이후 지정 차단) 하고, 그 직원이 지금 맡은 감리 패키지 중
     * 다른 유효 자격이 없는 곳에 공백 경고 · 일지 작성 차단 플래그.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    fun onCredentialExpired(e: HrqEvents.CredentialExpired): Int {
        dem.jdbc().update("""
                INSERT INTO dem.hrq_credential_block(credential_id, employee_id, credential_type, expired_on)
                VALUES (?, ?, ?, ?) ON CONFLICT (credential_id) DO NOTHING""".trimIndent(),
            e.credentialId, e.employeeId, e.credentialType, DemJdbc.d(e.expiredOn))
        val reasons = qualificationReasons(e.employeeId, e.expiredOn, LinkedHashMap())
        if (reasons.isEmpty()) {
            return 0   // 다른 유효 자격이 있어 감리 계속 가능
        }
        var gaps = 0
        for (a in activeAssignments(e.employeeId, e.expiredOn)) {
            gaps += markGap(a["work_package_id"] as UUID?, e.employeeId, "CREDENTIAL_EXPIRED", e.expiredOn,
                java.util.Map.of("credentialId", e.credentialId.toString(), "credentialType", e.credentialType,
                    "assignmentId", a["id"].toString()))
        }
        return gaps
    }

    /** hrq.employee.terminated — 퇴사 직원 차단 + 진행 중 지정 해제(valid_to = 퇴사일) + 공백 경고 */
    @Transactional(propagation = Propagation.MANDATORY)
    fun onEmployeeTerminated(e: HrqEvents.EmployeeTerminated): Int {
        dem.jdbc().update("""
                INSERT INTO dem.hrq_employee_block(employee_id, resigned_on) VALUES (?, ?)
                ON CONFLICT (employee_id) DO UPDATE SET resigned_on = EXCLUDED.resigned_on, received_at = now()""".trimIndent(),
            e.employeeId, DemJdbc.d(e.resignedOn))
        var released = 0
        for (a in dem.jdbc().queryForList("""
                SELECT id, work_package_id, role, valid_from FROM dem.supervisor_assignment
                 WHERE employee_id = ? AND status = 'ACTIVE' AND deleted_at IS NULL
                   AND (valid_to IS NULL OR valid_to >= ?) ORDER BY id FOR UPDATE""".trimIndent(), e.employeeId,
            DemJdbc.d(e.resignedOn))) {
            val from = DemJdbc.ld(a["valid_from"])
            val to = if (e.resignedOn.isBefore(from)) from!! else e.resignedOn
            doRelease(a["id"] as UUID?, a["work_package_id"] as UUID?, e.employeeId, to, "HRQ_TERMINATED")
            markGap(a["work_package_id"] as UUID?, e.employeeId, "EMPLOYEE_TERMINATED", e.resignedOn,
                java.util.Map.of("assignmentId", a["id"].toString(), "role", a["role"] as String?))
            released++
        }
        return released
    }

    private fun activeAssignments(employeeId: UUID?, on: LocalDate?): List<MutableMap<String, Any?>> =
        dem.jdbc().queryForList("""
                SELECT id, work_package_id FROM dem.supervisor_assignment
                 WHERE employee_id = ? AND status = 'ACTIVE' AND deleted_at IS NULL
                   AND (valid_to IS NULL OR valid_to >= ?) ORDER BY id""".trimIndent(), employeeId, DemJdbc.d(on))

    private fun markGap(wpId: UUID?, employeeId: UUID?, kind: String, on: LocalDate?, detail: Map<String, Any?>): Int {
        val wp = dem.one("업무 패키지", "SELECT project_id FROM dem.work_package WHERE id = ? FOR UPDATE", wpId)
        dem.jdbc().update("""
                UPDATE dem.work_package SET supervisor_gap = true, updated_at = now(), version = version + 1 WHERE id = ?""".trimIndent(),
            wpId)
        dem.jdbc().update("""
                INSERT INTO dem.supervisor_alert(id, work_package_id, employee_id, kind, detail) VALUES (?, ?, ?, ?, ?::jsonb)""".trimIndent(),
            UuidV7.next(), wpId, employeeId, kind, dem.json(detail))
        outbox.publish(DemEvents.SupervisorGapDetected(wpId, wp["project_id"] as UUID?, employeeId, kind, on))
        return 1
    }

    fun alerts(workPackageId: UUID?): List<MutableMap<String, Any?>> {
        val out = ArrayList<MutableMap<String, Any?>>()
        for (r in dem.jdbc().queryForList("""
                SELECT id, employee_id, kind, detail::text AS detail, created_at, resolved_at FROM dem.supervisor_alert
                 WHERE work_package_id = ? ORDER BY created_at, id""".trimIndent(), workPackageId)) {
            val m = LinkedHashMap<String, Any?>()
            m["id"] = r["id"]
            m["employeeId"] = r["employee_id"]
            m["kind"] = r["kind"]
            m["detail"] = dem.tree(r["detail"] as String?)
            m["createdAt"] = DemJdbc.inst(r["created_at"])
            m["resolvedAt"] = DemJdbc.inst(r["resolved_at"])
            out.add(m)
        }
        return out
    }

    private companion object {
        fun isExclusionViolation(ex: Throwable): Boolean {
            var t: Throwable? = ex
            while (t != null) {
                if (t is java.sql.SQLException && "23P01" == t.sqlState) {
                    return true
                }
                t = t.cause
            }
            return false
        }
    }
}
