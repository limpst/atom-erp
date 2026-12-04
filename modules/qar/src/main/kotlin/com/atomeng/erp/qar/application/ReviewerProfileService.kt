package com.atomeng.erp.qar.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.web.http.IfMatch
import com.atomeng.erp.core.api.EmployeeDirectoryApi
import com.atomeng.erp.qar.adapter.out.persistence.QarJdbc
import com.atomeng.erp.qar.domain.QarCodes
import com.atomeng.common.core.text.isBlankJava
import com.atomeng.common.core.text.trimJava
import com.fasterxml.jackson.core.type.TypeReference
import java.sql.ResultSet
import java.time.Instant
import java.util.Objects
import java.util.UUID
import java.util.regex.Pattern
import org.springframework.jdbc.core.PreparedStatementCreator
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * QA 검토자 프로필 관리 (07 B7.2 배정 후보 · SEC-QAR-02 수동 배정 자격, V0037) — ADMIN 전용, 감사 로그(before/after).
 * 배정 판정에 쓰는 값: active · stepCode(QA_REVIEW) · maxOpen(동시 미완료 상한) · expertise(보고서 유형별 과거 검토 건수).
 * qualifications 는 표시 · 감사용(자격 · 전문분야 메모). 비활성화는 active = false — 자동 · 수동 배정 후보에서 빠진다.
 */
@Service
class ReviewerProfileService(
    private val qar: QarJdbc,
    private val employees: EmployeeDirectoryApi,
    private val audit: AuditLog,
    private val actor: CurrentActor,
) {

    @JvmRecord
    data class Profile(
        val employeeId: UUID?,
        val stepCode: String?,
        val active: Boolean,
        val maxOpen: Int,
        val expertise: Map<String, Int?>,
        val qualifications: List<String>,
        val note: String?,
        val openAssignments: Long,
        val createdAt: Instant?,
        val updatedAt: Instant?,
        val updatedBy: UUID?,
        val version: Long,
    )

    @JvmRecord
    data class Upsert(
        val stepCode: String?,
        val maxOpen: Int?,
        val expertise: Map<String, Int?>?,
        val qualifications: List<String?>?,
        val note: String?,
        val active: Boolean?,
    )

    fun list(): List<Profile> = qar.jdbc().query("$SELECT ORDER BY p.active DESC, p.created_at", ROW)

    fun get(employeeId: UUID?): Profile =
        qar.jdbc().query("$SELECT WHERE p.employee_id = ?", ROW, employeeId).stream()
            .findFirst().orElseThrow { QarJdbc.notFound("reviewer_profile", employeeId) }

    @Transactional
    fun create(employeeId: UUID?, u: Upsert): Profile {
        if (!employees.isActiveEmployee(employeeId)) {
            throw DomainException(QarCodes.INVALID, "재직 중인 직원이 아닙니다: $employeeId")
        }
        val exists: Int? = qar.jdbc().queryForObject("SELECT count(*) FROM qar.reviewer_profile WHERE employee_id = ?",
            Int::class.javaObjectType, employeeId)
        if (exists != null && exists > 0) {
            throw DomainException(QarCodes.PROFILE_EXISTS,
                "이미 등록된 검토자입니다 — 비활성 상태라면 수정에서 다시 활성화하세요")
        }
        val step = u.stepCode ?: "QA_REVIEW"
        val maxOpen = u.maxOpen ?: 5
        validate(step, maxOpen, u.expertise)
        val by = actor.actorIdOrSystem()
        qar.jdbc().update(PreparedStatementCreator { con ->
            val ps = con.prepareStatement("""
                    INSERT INTO qar.reviewer_profile(employee_id, step_code, active, max_open, expertise, qualifications,
                                                     note, created_by)
                    VALUES (?, ?, ?, ?, ?::jsonb, ?, ?, ?)""".trimIndent())
            ps.setObject(1, employeeId)
            ps.setString(2, step)
            ps.setBoolean(3, u.active == null || u.active)
            ps.setInt(4, maxOpen)
            ps.setString(5, QarJdbc.json(u.expertise ?: mapOf<String, Int>()))
            ps.setArray(6, con.createArrayOf("text", clean(u.qualifications).toTypedArray()))
            ps.setString(7, blankToNull(u.note))
            ps.setObject(8, by)
            ps
        })
        val p = get(employeeId)
        audit.append("QAR", AuditLog.Action.CREATE, "ReviewerProfile", employeeId, null, view(p))
        return p
    }

    /** 부분 수정(If-Match) — null 인 필드는 그대로. active=false 가 "비활성화" */
    @Transactional
    fun update(employeeId: UUID?, expectedVersion: Long, u: Upsert): Profile {
        val locked: List<Int> = qar.jdbc().queryForList("SELECT 1 FROM qar.reviewer_profile WHERE employee_id = ? " +
            "FOR UPDATE", Int::class.javaObjectType, employeeId)
        if (locked.isEmpty()) {
            throw QarJdbc.notFound("reviewer_profile", employeeId)
        }
        val cur = get(employeeId)
        IfMatch.check(expectedVersion, cur.version)
        val step = u.stepCode ?: cur.stepCode
        val maxOpen = u.maxOpen ?: cur.maxOpen
        val expertise: Map<String, Int?> = u.expertise ?: cur.expertise
        val quals: List<String> = if (u.qualifications == null) cur.qualifications else clean(u.qualifications)
        val active = u.active ?: cur.active
        validate(step, maxOpen, expertise)
        if (active && !cur.active && !employees.isActiveEmployee(employeeId)) {
            throw DomainException(QarCodes.INVALID, "재직 중인 직원만 다시 활성화할 수 있습니다")
        }
        val note = if (u.note == null) cur.note else blankToNull(u.note)
        val by = actor.actorIdOrSystem()
        qar.jdbc().update(PreparedStatementCreator { con ->
            val ps = con.prepareStatement("""
                    UPDATE qar.reviewer_profile SET step_code = ?, active = ?, max_open = ?, expertise = ?::jsonb,
                           qualifications = ?, note = ?, updated_at = now(), updated_by = ?, version = version + 1
                     WHERE employee_id = ?""".trimIndent())
            ps.setString(1, step)
            ps.setBoolean(2, active)
            ps.setInt(3, maxOpen)
            ps.setString(4, QarJdbc.json(expertise))
            ps.setArray(5, con.createArrayOf("text", quals.toTypedArray()))
            ps.setString(6, note)
            ps.setObject(7, by)
            ps.setObject(8, employeeId)
            ps
        })
        val after = get(employeeId)
        audit.append("QAR", AuditLog.Action.UPDATE, "ReviewerProfile", employeeId, view(cur), view(after))
        return after
    }

    companion object {
        @JvmField
        val STEPS: Set<String> = setOf("QA_REVIEW")

        private val EXPERTISE = object : TypeReference<Map<String, Int?>>() {}
        private val EXPERTISE_KEY: Pattern = Pattern.compile("^RT_[A-Z_]{2,20}$")

        private val SELECT = """
            SELECT p.*, (SELECT count(*) FROM qar.review_assignment a WHERE a.assignee_id = p.employee_id
                                                            AND a.completed_at IS NULL) AS open_count
              FROM qar.reviewer_profile p""".trimIndent()

        private val ROW: RowMapper<Profile> = RowMapper { rs, _ -> profile(rs) }

        private fun validate(step: String?, maxOpen: Int, expertise: Map<String, Int?>?) {
            if (!STEPS.contains(step)) {
                throw DomainException(QarCodes.INVALID, "stepCode: $STEPS (최종 승인은 PM 역할 — 프로필 대상 아님)")
            }
            if (maxOpen < 1 || maxOpen > 50) {
                throw DomainException(QarCodes.INVALID, "maxOpen 은 1~50")
            }
            if (expertise != null) {
                for (e in expertise.entries) {
                    // Java 와 같은 방어: 키 null(Java 호출자) · 형식 · 값 null · 음수
                    val value = e.value
                    if (Objects.isNull(e.key) || !EXPERTISE_KEY.matcher(e.key).matches() || value == null || value < 0) {
                        throw DomainException(QarCodes.INVALID,
                            "expertise 는 {보고서유형(RT_…): 0 이상 건수} 형식이어야 합니다: " + e.key)
                    }
                }
            }
        }

        private fun clean(q: List<String?>?): List<String> {
            if (q == null) {
                return listOf()
            }
            val out = q.filterNotNull().filter { x -> !x.isBlankJava() }.map { it.trimJava() }.distinct()
            if (out.size > 20 || out.any { x -> x.length > 100 }) {
                throw DomainException(QarCodes.INVALID, "자격은 20개 이하, 각 100자 이하")
            }
            return out
        }

        private fun profile(rs: ResultSet): Profile {
            val expertise: Map<String, Int?> = try {
                val raw: String? = rs.getString("expertise")
                if (raw == null) mapOf() else QarJdbc.MAPPER.readValue(raw, EXPERTISE)
            } catch (e: Exception) {
                mapOf()
            }
            val arr: java.sql.Array? = rs.getArray("qualifications")
            // Java `(String[]) arr.getArray()` 와 같은 캐스트(PG text[] → String[]) — Kotlin 은 제네릭 배열 캐스트를 unchecked 로 본다
            @Suppress("UNCHECKED_CAST")
            val quals: List<String> = if (arr == null) listOf() else (arr.array as Array<String>).asList()
            val c = rs.getTimestamp("created_at")
            val u = rs.getTimestamp("updated_at")
            return Profile(rs.getObject("employee_id", UUID::class.java), rs.getString("step_code"),
                rs.getBoolean("active"), rs.getInt("max_open"), expertise, quals, rs.getString("note"),
                rs.getLong("open_count"), c?.toInstant(), u?.toInstant(),
                rs.getObject("updated_by", UUID::class.java), rs.getLong("version"))
        }

        private fun view(p: Profile): Map<String, Any?> {
            val v = mutableMapOf<String, Any?>()
            v["employeeId"] = p.employeeId.toString()
            v["stepCode"] = p.stepCode
            v["active"] = p.active
            v["maxOpen"] = p.maxOpen
            v["expertise"] = p.expertise
            v["qualifications"] = p.qualifications
            v["note"] = p.note
            v["version"] = p.version
            return v
        }

        private fun blankToNull(s: String?): String? = if (s == null || s.isBlankJava()) null else s.trimJava()
    }
}
