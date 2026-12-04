package com.atomeng.erp.sal.application

import com.atomeng.common.core.text.trimJava
import com.atomeng.common.core.text.isBlankJava
import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.web.http.IfMatch
import com.atomeng.erp.core.api.EmployeeDirectoryApi
import com.atomeng.erp.sal.adapter.out.persistence.SalJdbc
import com.atomeng.erp.sal.domain.SalCodes
import java.sql.ResultSet
import java.time.Instant
import java.util.UUID
import org.springframework.dao.DuplicateKeyException
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 영업 그룹 소속 관리 (BR-SAL-006 SALES_LEAD 할인 한도, V0036) — ADMIN 전용, 모든 변경은 감사 로그(before/after).
 * 비활성화는 active = false(행 보존). 할인 한도 해석([SalJdbc.groupsOf])은 active 행만 본다.
 */
@Service
class SalesGroupService(
    private val sal: SalJdbc,
    private val employees: EmployeeDirectoryApi,
    private val audit: AuditLog,
    private val actor: CurrentActor,
) {

    @JvmRecord
    data class Member(val employeeId: UUID?, val groupCode: String?, val active: Boolean, val note: String?,
                      val createdAt: Instant?, val createdBy: UUID?, val updatedAt: Instant?, val updatedBy: UUID?,
                      val version: Long)

    fun list(): List<Member> =
        sal.jdbc().query("SELECT * FROM sal.sales_group_member ORDER BY group_code, active DESC, created_at",
            RowMapper { rs, _ -> member(rs) })

    fun get(employeeId: UUID?, groupCode: String?): Member = find(employeeId, groupCode, false)

    @Transactional
    fun add(employeeId: UUID?, groupCode: String?, note: String?): Member {
        checkGroup(groupCode)
        if (!employees.isActiveEmployee(employeeId)) {
            throw DomainException(SalCodes.INVALID, "재직 중인 직원이 아닙니다: $employeeId")
        }
        val exists: Int? = sal.jdbc().queryForObject("SELECT count(*) FROM sal.sales_group_member WHERE employee_id = ? " +
                "AND group_code = ?", Int::class.javaObjectType, employeeId, groupCode)
        if (exists != null && exists > 0) {
            throw duplicate()
        }
        try {
            sal.jdbc().update("INSERT INTO sal.sales_group_member(employee_id, group_code, note, created_by) " +
                    "VALUES (?, ?, ?, ?)", employeeId, groupCode, blankToNull(note), actor.actorIdOrSystem())
        } catch (e: DuplicateKeyException) {
            throw duplicate()
        }
        val m = get(employeeId, groupCode)
        audit.append("SAL", AuditLog.Action.CREATE, "SalesGroupMember", employeeId, null, view(m))
        return m
    }

    /** 메모 · 활성 여부 변경(If-Match). active=false 가 "비활성화" */
    @Transactional
    fun update(employeeId: UUID?, groupCode: String?, expectedVersion: Long, active: Boolean?, note: String?): Member {
        checkGroup(groupCode)
        val cur = find(employeeId, groupCode, true)
        IfMatch.check(expectedVersion, cur.version)
        if (true == active && !cur.active && !employees.isActiveEmployee(employeeId)) {
            throw DomainException(SalCodes.INVALID, "재직 중인 직원만 다시 활성화할 수 있습니다")
        }
        sal.jdbc().update("""
                UPDATE sal.sales_group_member SET active = ?, note = ?, updated_at = now(), updated_by = ?,
                       version = version + 1 WHERE employee_id = ? AND group_code = ?""".trimIndent(),
            active ?: cur.active, if (note == null) cur.note else blankToNull(note),
            actor.actorIdOrSystem(), employeeId, groupCode)
        val after = get(employeeId, groupCode)
        audit.append("SAL", AuditLog.Action.UPDATE, "SalesGroupMember", employeeId, view(cur), view(after))
        return after
    }

    private fun find(employeeId: UUID?, groupCode: String?, lock: Boolean): Member =
        sal.jdbc().query("SELECT * FROM sal.sales_group_member WHERE employee_id = ? AND group_code = ?" +
                (if (lock) " FOR UPDATE" else ""), RowMapper { rs, _ -> member(rs) }, employeeId, groupCode)
            .stream().findFirst()
            .orElseThrow { DomainException(SalCodes.NOT_FOUND, "영업 그룹 소속 없음: $employeeId/$groupCode") }

    companion object {
        @JvmField
        val GROUPS: Set<String> = java.util.Set.of("SALES_LEAD")

        private fun duplicate(): DomainException =
            DomainException(SalCodes.GROUP_MEMBER_EXISTS, "이미 등록된 소속입니다 — 비활성 상태라면 수정에서 다시 활성화하세요")

        private fun checkGroup(groupCode: String?) {
            if (!GROUPS.contains(groupCode)) {
                throw DomainException(SalCodes.INVALID, "groupCode: $GROUPS")
            }
        }

        private fun member(rs: ResultSet): Member {
            val c = rs.getTimestamp("created_at")
            val u = rs.getTimestamp("updated_at")
            return Member(rs.getObject("employee_id", UUID::class.java), rs.getString("group_code"),
                rs.getBoolean("active"), rs.getString("note"), c?.toInstant(), rs.getObject("created_by", UUID::class.java),
                u?.toInstant(), rs.getObject("updated_by", UUID::class.java), rs.getLong("version"))
        }

        private fun view(m: Member): Map<String, Any?> {
            val v = mutableMapOf<String, Any?>()
            v["employeeId"] = m.employeeId!!.toString()
            v["groupCode"] = m.groupCode
            v["active"] = m.active
            v["note"] = m.note
            v["version"] = m.version
            return v
        }

        private fun blankToNull(s: String?): String? = if (s == null || s.isBlankJava()) null else s.trimJava()
    }
}
