package com.atomeng.erp.sal.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.web.http.IfMatch
import com.atomeng.erp.hrq.api.AssignmentFeasibilityQuery
import com.atomeng.erp.sal.adapter.out.persistence.SalJdbc
import com.atomeng.erp.sal.application.port.AssignmentFeasibilityPort
import com.atomeng.erp.sal.application.port.AssignmentFeasibilityPort.PlannedEngineer
import com.atomeng.erp.sal.domain.SalCodes
import java.math.BigDecimal
import java.sql.Timestamp
import java.time.Clock
import java.time.LocalDate
import java.util.UUID
import org.springframework.beans.factory.annotation.Value
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 제안 기술자(plannedEngineers, 설계 01 B5.2 · BR-SAL-011, V0078 — 묶음 O 2026-12-03).
 *
 * - 명단은 영업기회 단위로 통째로 바꾼다(If-Match = sal.staffing_plan.version, 명단이 없으면 0). 계약 완료 · 실주 · 중단 기회는 409 SAL-409-021.
 * - 입력 규칙: 같은 직원 두 번 · 책임기술자 2명 이상 · 기간 한쪽만 · 끝 < 시작 · core 직원이 아님 → 422 SAL-422-001.
 * - 충돌 미리보기: 같은 포트([AssignmentFeasibilityPort])로 HRQ 판정을 받아 HARD/SOFT 와 "서명하면 막히는지"를 돌려준다(저장 없음).
 * - 계약 서명은 [ContractService.sign] 이 [plannedFor] 를 포트로 넘기고 [FeasibilityGate] 로 판정한다.
 */
@Service
class PlannedEngineerService(
    private val sal: SalJdbc,
    private val feasibility: AssignmentFeasibilityPort,
    private val hrq: AssignmentFeasibilityQuery,
    private val opportunities: OpportunityService,
    private val audit: AuditLog,
    private val actor: CurrentActor,
    private val clock: Clock,
    @Value("\${atom.sal.feasibility.block-on-shortage:true}") private val blockOnShortage: Boolean,
) {

    /** 명단 1줄(요청). 기간은 둘 다 비우면 계약 기간 */
    @JvmRecord
    data class Item(val employeeId: UUID?, val role: String?, val grade: String?, val ratio: BigDecimal?,
                    val fromDate: LocalDate?, val toDate: LocalDate?, val note: String?)

    @Transactional(readOnly = true)
    fun view(opportunityId: UUID?): MutableMap<String, Any?> {
        val opp = sal.get("opportunity", opportunityId)
        val plan = sal.jdbc().queryForList("SELECT * FROM sal.staffing_plan WHERE opportunity_id = ?", opportunityId)
        val m = linkedMapOf<String, Any?>()
        m["opportunityId"] = opportunityId
        m["stage"] = opp["stage"]
        m["locked"] = SalJdbc.str(opp, "stage") in LOCKED_STAGES
        m["version"] = if (plan.isEmpty()) 0L else SalJdbc.lng(plan[0], "version")
        m["updatedAt"] = if (plan.isEmpty()) null else plan[0]["updated_at"]
        m["updatedBy"] = if (plan.isEmpty()) null else plan[0]["updated_by"]
        m["engineers"] = sal.jdbc().queryForList("""
                SELECT p.seq, p.employee_id AS "employeeId", e.emp_no AS "empNo", e.name AS "employeeName", p.role, p.grade,
                       p.ratio, p.from_date AS "fromDate", p.to_date AS "toDate", p.note
                  FROM sal.planned_engineer p JOIN core.employee e ON e.id = p.employee_id
                 WHERE p.opportunity_id = ? ORDER BY p.seq""".trimIndent(), opportunityId)
            .map { r -> LinkedHashMap(r).also { it["fromDate"] = SalJdbc.localDate(r["fromDate"]); it["toDate"] = SalJdbc.localDate(r["toDate"]) } }
        return m
    }

    @Transactional
    fun replace(opportunityId: UUID?, expectedVersion: Long, items: List<Item>): MutableMap<String, Any?> {
        val opp = sal.lock("opportunity", opportunityId)
        if (SalJdbc.str(opp, "stage") in LOCKED_STAGES) {
            throw DomainException(SalCodes.PLANNED_ENGINEERS_LOCKED,
                "영업기회 단계 %s 에서는 제안 기술자를 바꿀 수 없습니다".format(opp["stage"]))
        }
        validate(items)
        val by = actor.actorIdOrSystem()
        sal.jdbc().update("INSERT INTO sal.staffing_plan(opportunity_id, updated_by) VALUES (?, ?) ON CONFLICT DO NOTHING",
            opportunityId, by)
        val plan = sal.jdbc().queryForMap("SELECT * FROM sal.staffing_plan WHERE opportunity_id = ? FOR UPDATE", opportunityId)
        IfMatch.check(expectedVersion, SalJdbc.lng(plan, "version"))
        val before = view(opportunityId)["engineers"]
        sal.jdbc().update("DELETE FROM sal.planned_engineer WHERE opportunity_id = ?", opportunityId)
        items.forEachIndexed { i, it ->
            sal.jdbc().update("""
                    INSERT INTO sal.planned_engineer(id, opportunity_id, seq, employee_id, role, grade, ratio, from_date, to_date, note)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""".trimIndent(),
                UuidV7.next(), opportunityId, i + 1, it.employeeId, it.role, it.grade, it.ratio ?: BigDecimal.ONE,
                SalJdbc.d(it.fromDate), SalJdbc.d(it.toDate), it.note)
        }
        sal.jdbc().update("""
                UPDATE sal.staffing_plan SET version = version + 1, updated_at = ?, updated_by = ?
                 WHERE opportunity_id = ?""".trimIndent(), Timestamp.from(clock.instant()), by, opportunityId)
        val v = view(opportunityId)
        audit.append("SAL", AuditLog.Action.UPDATE, "staffing_plan", opportunityId, java.util.Map.of("engineers", before),
            java.util.Map.of("engineers", v["engineers"], "version", v["version"]))
        return v
    }

    /** 포트 입력 — 영업기회가 없으면(기회 없는 계약) 빈 목록 */
    fun plannedFor(opportunityId: UUID?): List<PlannedEngineer> {
        if (opportunityId == null) {
            return listOf()
        }
        return sal.jdbc().query("""
                SELECT employee_id, role, grade, ratio, from_date, to_date FROM sal.planned_engineer
                 WHERE opportunity_id = ? ORDER BY seq""".trimIndent(),
            RowMapper { rs, _ ->
                PlannedEngineer(rs.getObject("employee_id", UUID::class.java), rs.getString("role"), rs.getString("grade"),
                    rs.getBigDecimal("ratio"), rs.getDate("from_date")?.toLocalDate(), rs.getDate("to_date")?.toLocalDate())
            }, opportunityId)
    }

    /**
     * 충돌 미리보기(저장 없음). estimateId 가 없으면 기회의 가장 높은 버전 견적. 결과의 blocking = 지금 서명하면 막히는지,
     * blockCode = 그때의 오류 코드(SAL-409-003 · SAL-409-020).
     */
    @Transactional(readOnly = true)
    fun preview(opportunityId: UUID?, from: LocalDate?, to: LocalDate?, estimateId: UUID?): Map<String, Any?> {
        sal.get("opportunity", opportunityId)
        if (from == null || to == null || to < from) {
            throw DomainException(SalCodes.INVALID, "기간(from ≤ to)이 필요합니다: $from~$to")
        }
        val est = estimateId ?: sal.jdbc().queryForList("""
                SELECT id FROM sal.estimate WHERE opportunity_id = ? AND deleted_at IS NULL
                 ORDER BY version_no DESC LIMIT 1""".trimIndent(), UUID::class.java, opportunityId).firstOrNull()
        if (estimateId != null && opportunityId != SalJdbc.uuid(sal.get("estimate", estimateId), "opportunity_id")) {
            throw DomainException(SalCodes.INVALID, "견적이 이 영업기회의 것이 아닙니다")
        }
        val planned = plannedFor(opportunityId)
        val f = feasibility.check(AssignmentFeasibilityPort.Request(null, est, from, to, planned))
        val blockCode = when {
            !f.ok -> SalCodes.ASSIGNMENT_CONFLICT
            blockOnShortage && f.shortages().isNotEmpty() -> SalCodes.CAPACITY_SHORTAGE
            else -> null
        }
        val m = linkedMapOf<String, Any?>()
        m["opportunityId"] = opportunityId
        m["estimateId"] = est
        m["from"] = from
        m["to"] = to
        m["plannedCount"] = planned.size
        m["ok"] = f.ok
        m["blockOnShortage"] = blockOnShortage
        m["blocking"] = blockCode != null
        m["blockCode"] = blockCode
        m["conflicts"] = f.conflicts
        m["warnings"] = f.warnings
        return m
    }

    /** 지명 후보(HRQ 기준일 재직 · 등급 있음) + SAL 대가 등급 */
    @Transactional(readOnly = true)
    fun candidates(on: LocalDate?): List<Map<String, Any?>> =
        hrq.candidates(on ?: opportunities.today()).map { c ->
            val m = linkedMapOf<String, Any?>()
            m["employeeId"] = c.employeeId
            m["empNo"] = c.empNo
            m["name"] = c.name
            m["field"] = c.field
            m["hrqGrade"] = c.grade
            m["grade"] = SAL_GRADE[c.grade]
            m["lastDay"] = c.lastDay
            m
        }

    private fun validate(items: List<Item>) {
        if (items.size > MAX_ENGINEERS) {
            throw DomainException(SalCodes.INVALID, "제안 기술자는 $MAX_ENGINEERS 명까지입니다")
        }
        val ids = items.map { it.employeeId }
        if (ids.toSet().size != ids.size) {
            throw DomainException(SalCodes.INVALID, "같은 직원을 두 번 넣을 수 없습니다")
        }
        if (items.count { it.role == "RESPONSIBLE" } > 1) {
            throw DomainException(SalCodes.INVALID, "책임기술자(RESPONSIBLE)는 1명입니다")
        }
        for (it in items) {
            if ((it.fromDate == null) != (it.toDate == null) || (it.fromDate != null && it.toDate!! < it.fromDate)) {
                throw DomainException(SalCodes.INVALID, "기술자 기간은 둘 다 비우거나(계약 기간) 시작 ≤ 끝으로 넣습니다: ${it.employeeId}")
            }
        }
        if (ids.isNotEmpty()) {
            val known = sal.jdbc().queryForList(
                "SELECT id FROM core.employee WHERE deleted_at IS NULL AND id IN (" + ids.joinToString(",") { "?" } + ")",
                UUID::class.java, *ids.toTypedArray()).toSet()
            val unknown = ids.filter { it !in known }
            if (unknown.isNotEmpty()) {
                throw DomainException(SalCodes.INVALID, "직원이 아닙니다: $unknown")
            }
        }
    }

    companion object {
        /** 제안 기술자를 바꿀 수 없는 단계 */
        @JvmField
        val LOCKED_STAGES: Set<String?> = setOf("CONTRACTED", "LOST", "DROPPED")

        const val MAX_ENGINEERS = 50

        /** HRQ 기술자 등급 → SAL 대가 등급(어댑터 GRADE 의 역) */
        private val SAL_GRADE: Map<String, String> = mapOf("MASTER" to "SPECIAL", "SENIOR" to "ADVANCED", "INTER" to "INTERMEDIATE", "JUNIOR" to "BEGINNER")
    }
}
