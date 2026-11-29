package com.atomeng.erp.eqp.application

import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.eqp.adapter.out.persistence.EqpJdbc
import java.sql.SQLException
import java.time.LocalDate
import java.util.UUID
import org.springframework.dao.DataAccessException
import org.springframework.stereotype.Service
import org.springframework.transaction.support.TransactionTemplate

/**
 * 예약 (FR-EQP-006, BR-EQP-002, 04-IMPL Step 7).
 * 이중 예약 방지는 애플리케이션 락이 아니라 DB 배타 제약 `no_double_booking`(btree_gist EXCLUDE, NFR-EQP-05) —
 * 동시에 같은 기간을 요청하면 뒤 트랜잭션이 앞 커밋을 기다렸다가 23P01 로 실패 → 409 EQP-409-002 + 대체 장비(TC-EQP-002).
 * 실패한 트랜잭션은 PostgreSQL 에서 더 쿼리할 수 없으므로, 삽입은 짧은 트랜잭션으로 하고 대체 추천은 롤백 뒤 따로 계산한다.
 * 기간 [from, to] 은 daterange [from, to+1) 로 저장한다.
 *
 * 교착(40P01) 방지: 삽입 전 장비 행을 `FOR NO KEY UPDATE` 로 잠가 같은 장비 예약을 직렬화한다(반출과 같은 잠금 순서).
 * 그래도 다른 경로와 교착하면 1회 재시도하고, 재시도까지 교착이면 23P01 과 같은 409 EQP-409-002 로 응답한다.
 */
@Service
class ReservationService(
    private val eqp: EqpJdbc,
    private val validity: CalibrationValidityService,
    private val alternatives: AlternativeFinder,
    private val actor: CurrentActor,
    private val tx: TransactionTemplate,
    private val access: EqpAccess,
) {

    fun request(equipmentId: UUID?, projectId: UUID?, from: LocalDate?, to: LocalDate?, base: String?): Map<String, Any?> {
        if (from == null || to == null || to.isBefore(from)) {
            throw DomainException(EqpErrors.INVALID, "예약 기간 오류: from ≤ to")
        }
        // EQP-01: 예약은 PROJECT 범위 — 신청자는 그 프로젝트 투입 인원(ALL 범위 역할은 통과)
        access.requireProject("eqp:reservation:create", projectId)
        val by = actor.actorIdOrSystem()
        val e = eqp.get(equipmentId)
        // 단일 판정기: 시작일 무효(만료 · 고장 · 키트) → 사유별 409, 종료일 무효(기간 중 만료) → BR-EQP-002 거부
        val vFrom = validity.validate(equipmentId, from, projectId)
        if (!vFrom.valid) {
            throw CalibrationValidityService.blocked(equipmentId, vFrom,
                alternatives.find(e.typeId, from, to, equipmentId, projectId, base))
        }
        val vTo = validity.validate(equipmentId, to, projectId)
        if (!vTo.valid) {
            throw DomainException(EqpErrors.CAL_EXPIRES_IN_PERIOD,
                "예약 기간 중 검교정 만료(" + vFrom.validUntil + ")")
                .with("reason", vTo.reason).with("equipmentId", equipmentId)
                .with("alternatives", alternatives.find(e.typeId, from, to, equipmentId, projectId, base))
        }
        val id = UuidV7.next()
        var attempt = 1
        while (true) {
            try {
                tx.executeWithoutResult { _ ->
                    // 같은 장비 예약 삽입을 장비 행 잠금으로 직렬화 — 반출(CheckoutService)과 같은 잠금 순서(장비 → 예약).
                    // 잠금 없이 두 트랜잭션이 동시에 GiST EXCLUDE 에 삽입하면, 서로 상대의 미커밋 인덱스 항목을 보고
                    // 상대 트랜잭션 종료를 기다려 40P01(deadlock_detected)이 날 수 있다(PostgreSQL 배타 제약의 알려진 동작).
                    eqp.jdbc().queryForList("SELECT id FROM eqp.equipment WHERE id = ? FOR NO KEY UPDATE", UUID::class.java,
                        equipmentId)
                    eqp.jdbc().update(
                        """
                        INSERT INTO eqp.reservation(id, equipment_id, project_id, period, status, requested_by)
                        VALUES (?, ?, ?, daterange(?::date, ?::date + 1, '[)'), 'REQUESTED', ?)
                        """.trimIndent(),
                        id, equipmentId, projectId, EqpJdbc.d(from), EqpJdbc.d(to), by)
                }
                break
            } catch (ex: DataAccessException) {
                val state = sqlState(ex)
                if (DEADLOCK == state && attempt < MAX_ATTEMPTS) {
                    attempt++
                    continue   // 안전망: 다른 경로와 교착 시 한 번만 재시도 → 재시도에서는 EXCLUDE 가 23P01 로 판정
                }
                if (EXCLUSION_VIOLATION == state || DEADLOCK == state) {
                    throw DomainException(EqpErrors.DOUBLE_BOOKING, "같은 장비가 겹치는 기간에 이미 예약되어 있습니다")
                        .with("equipmentId", equipmentId)
                        .with("alternatives", alternatives.find(e.typeId, from, to, equipmentId, projectId, base))
                }
                throw ex
            }
        }
        return view(id)
    }

    /**
     * REQUESTED → CONFIRMED. EQP-01: 승인자 ≠ 신청자, 승인자는 예약 프로젝트에 투입된 PM(PROJECT 범위) 또는 ALL 범위 역할(ADMIN).
     */
    fun approve(id: UUID?): Map<String, Any?> = move(id, setOf("REQUESTED"), "CONFIRMED", true)

    /**
     * REQUESTED · CONFIRMED → CANCELLED — EXCLUDE 조건에서 빠져 슬롯이 자동으로 풀린다.
     * EQP-01: 신청자 본인 또는 그 프로젝트의 승인 권한자(eqp:reservation:approve 범위 안)만.
     */
    fun cancel(id: UUID?): Map<String, Any?> = move(id, setOf("REQUESTED", "CONFIRMED"), "CANCELLED", false)

    private fun move(id: UUID?, from: Set<String>, to: String, approver: Boolean): Map<String, Any?> {
        val by = actor.actorIdOrSystem()
        tx.executeWithoutResult { _ ->
            val cur = eqp.jdbc().queryForList("SELECT status, project_id, requested_by FROM eqp.reservation " +
                "WHERE id = ? FOR UPDATE", id)
            if (cur.isEmpty()) {
                throw DomainException(EqpErrors.NOT_FOUND, "예약 없음: $id")
            }
            val project = cur[0]["project_id"] as UUID?
            val requester = cur[0]["requested_by"] as UUID?
            val p = access.principal().orElse(null)
            if (p != null) {
                if (approver) {
                    if (by == requester) {
                        throw DomainException(EqpErrors.SELF_APPROVAL, "본인이 신청한 예약은 승인할 수 없습니다")
                    }
                    access.requireProject("eqp:reservation:approve", project)
                } else if (by != requester && !access.allowed(p, "eqp:reservation:approve", project)) {
                    throw DomainException(EqpErrors.RESERVATION_CANCEL_DENIED,
                        "예약 취소는 신청자 본인 또는 이 프로젝트의 승인 권한자만 할 수 있습니다")
                }
            }
            val status = cur[0]["status"] as String?
            if (!from.contains(status)) {
                throw DomainException(EqpErrors.STATE, "예약 상태 전이 불가: %s → %s".format(status, to))
            }
            eqp.jdbc().update(
                """
                UPDATE eqp.reservation SET status = ?, approved_by = CASE WHEN ? THEN ? ELSE approved_by END,
                       version = version + 1, updated_at = now() WHERE id = ?
                """.trimIndent(), to, approver, by, id)
        }
        return view(id)
    }

    fun view(id: UUID?): Map<String, Any?> {
        val rows = eqp.jdbc().queryForList(
            """
            SELECT id, equipment_id, project_id, lower(period) AS from_date, upper(period) - 1 AS to_date, status,
                   conditional, requested_by, approved_by, version FROM eqp.reservation WHERE id = ?
            """.trimIndent(), id)
        if (rows.isEmpty()) {
            throw DomainException(EqpErrors.NOT_FOUND, "예약 없음: $id")
        }
        return LinkedHashMap(rows[0])
    }

    fun list(equipmentId: UUID?, projectId: UUID?): List<Map<String, Any?>> =
        eqp.jdbc().queryForList(
            """
            SELECT id, equipment_id, project_id, lower(period) AS from_date, upper(period) - 1 AS to_date, status,
                   conditional, requested_by, version FROM eqp.reservation
             WHERE (?::uuid IS NULL OR equipment_id = ?::uuid) AND (?::uuid IS NULL OR project_id = ?::uuid)
             ORDER BY lower(period), created_at
            """.trimIndent(), equipmentId, equipmentId, projectId, projectId)

    /** GET /reservations/availability — 유형 · 기간 기준 가용 장비 상위 3 (B7.2) */
    fun availability(typeCode: String?, from: LocalDate?, to: LocalDate?, projectId: UUID?,
                     base: String?): List<Map<String, Any?>> {
        val ids: List<UUID> = eqp.jdbc().queryForList("SELECT id FROM eqp.equipment_type WHERE code = ?",
            UUID::class.java, typeCode)
        if (ids.isEmpty()) {
            throw DomainException(EqpErrors.INVALID, "알 수 없는 장비 유형: $typeCode")
        }
        if (from == null || to == null || to.isBefore(from)) {
            throw DomainException(EqpErrors.INVALID, "기간 오류: from ≤ to")
        }
        return alternatives.find(ids[0], from, to, null, projectId, base)
    }

    companion object {
        internal const val EXCLUSION_VIOLATION = "23P01"
        internal const val DEADLOCK = "40P01"
        internal const val MAX_ATTEMPTS = 2

        private val ACTIVE: Set<String> = setOf("REQUESTED", "CONFIRMED", "IN_USE", "OVERDUE")

        @JvmStatic
        internal fun isActive(status: String?): Boolean = ACTIVE.contains(status)

        private fun sqlState(t: Throwable?): String? {
            var c = t
            while (c != null) {
                if (c is SQLException && c.sqlState != null) {
                    return c.sqlState
                }
                c = c.cause
            }
            return null
        }
    }
}
