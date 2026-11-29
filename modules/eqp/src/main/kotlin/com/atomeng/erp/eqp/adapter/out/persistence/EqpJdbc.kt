package com.atomeng.erp.eqp.adapter.out.persistence

import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.eqp.application.EqpErrors
import com.atomeng.erp.eqp.domain.EquipmentStatus
import java.math.BigDecimal
import java.sql.Date
import java.sql.ResultSet
import java.sql.SQLException
import java.time.LocalDate
import java.util.Optional
import java.util.UUID
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Repository

/**
 * eqp 스키마 공통 JDBC 저장소 — 장비 행 조회 · 잠금 · 상태 전이(전이표 + 이력 + version 증가).
 * 이력·판정 테이블은 append-only 라 JPA dirty checking 대신 JDBC (HRQ · FCD 와 같은 방식).
 */
@Repository
class EqpJdbc(private val jdbc: JdbcTemplate) {

    @JvmRecord
    data class EquipmentRow(
        val id: UUID,
        val code: String,
        val typeId: UUID?,
        val typeCode: String?,
        val typeName: String?,
        val calibrationRequired: Boolean,
        val parentId: UUID?,
        val model: String?,
        val manufacturer: String?,
        val serialNo: String?,
        val ownership: String?,
        val status: EquipmentStatus,
        val spec: String?,
        val nfcUid: String?,
        val homeLocation: String?,
        val acquiredOn: LocalDate?,
        val acquisitionCost: BigDecimal?,
        val usefulLifeMonths: Int?,
        val salvageValue: BigDecimal?,
        val depreciationMethod: String?,
        val dailyRate: BigDecimal?,
        val disposedOn: LocalDate?,
        val disposalAmount: BigDecimal?,
        val version: Long,
    )

    /** 웹 교정 현황: 장비별 현재 유효 교정(최신 비FAIL, calibrated_on <= today)의 차기 교정일. 폐기 장비 제외 */
    @JvmRecord
    data class CalibrationStatusRow(
        val equipmentId: UUID?,
        val code: String?,
        val typeCode: String?,
        val typeName: String?,
        val status: String?,
        val calibrationRequired: Boolean,
        val nextDueOn: LocalDate?,
        val failedAfter: Boolean,
    )

    fun jdbc(): JdbcTemplate = jdbc

    fun find(id: UUID?): Optional<EquipmentRow> =
        jdbc.query("$SELECT WHERE e.id = ?", ROW, id).stream().findFirst()

    fun get(id: UUID?): EquipmentRow =
        find(id).orElseThrow { DomainException(EqpErrors.NOT_FOUND, "장비 없음: $id") }

    fun findByCode(code: String?): Optional<EquipmentRow> =
        jdbc.query("$SELECT WHERE e.code = ?", ROW, code).stream().findFirst()

    /** 장비 행 잠금(SELECT … FOR UPDATE OF e) — 같은 장비의 반출 · 반납 · 교정 · 스캔을 직렬화 */
    fun lock(id: UUID?): EquipmentRow =
        jdbc.query("$SELECT WHERE e.id = ? FOR UPDATE OF e", ROW, id).stream().findFirst()
            .orElseThrow { DomainException(EqpErrors.NOT_FOUND, "장비 없음: $id") }

    fun list(status: String?, typeCode: String?, calDueWithinDays: Int?, today: LocalDate?, limit: Int,
             offset: Long): List<EquipmentRow> =
        jdbc.query(SELECT + listWhere() + " ORDER BY e.code LIMIT ? OFFSET ?", ROW,
            status, status, typeCode, typeCode, calDueWithinDays, d(today), d(today), calDueWithinDays, limit, offset)

    fun count(status: String?, typeCode: String?, calDueWithinDays: Int?, today: LocalDate?): Long {
        val n: Long? = jdbc.queryForObject(
            "SELECT count(*) FROM eqp.equipment e JOIN eqp.equipment_type t ON t.id = e.type_id" + listWhere(),
            Long::class.java, status, status, typeCode, typeCode, calDueWithinDays, d(today), d(today),
            calDueWithinDays)
        return n ?: 0L
    }

    fun calibrationStatus(today: LocalDate?): List<CalibrationStatusRow> =
        jdbc.query(
            """
            SELECT e.id, e.code, t.code AS type_code, t.name AS type_name, e.status, t.calibration_required,
                   c.next_due_on, c.calibrated_on,
                   EXISTS (SELECT 1 FROM eqp.calibration f WHERE f.equipment_id = e.id AND f.result = 'FAIL'
                              AND f.calibrated_on >= coalesce(c.calibrated_on, DATE '1900-01-01')
                              AND f.calibrated_on <= ?::date) AS failed_after
              FROM eqp.equipment e JOIN eqp.equipment_type t ON t.id = e.type_id
              LEFT JOIN LATERAL (SELECT next_due_on, calibrated_on FROM eqp.calibration x
                                  WHERE x.equipment_id = e.id AND x.result <> 'FAIL' AND x.calibrated_on <= ?::date
                                  ORDER BY x.calibrated_on DESC, x.next_due_on DESC LIMIT 1) c ON true
             WHERE e.status <> 'DISPOSED'
             ORDER BY c.next_due_on NULLS FIRST, e.code
            """.trimIndent(),
            RowMapper { rs, _ ->
                val due: Date? = rs.getDate("next_due_on")
                CalibrationStatusRow(rs.getObject("id", UUID::class.java), rs.getString("code"),
                    rs.getString("type_code"), rs.getString("type_name"), rs.getString("status"),
                    rs.getBoolean("calibration_required"), due?.toLocalDate(),
                    rs.getBoolean("failed_after"))
            },
            d(today), d(today),
        )

    fun qrSecret(id: UUID?): ByteArray? =
        jdbc.queryForObject("SELECT qr_secret FROM eqp.equipment WHERE id = ?", ByteArray::class.java, id)

    fun children(parentId: UUID?): List<EquipmentRow> =
        jdbc.query("$SELECT WHERE e.parent_id = ? AND e.status <> 'DISPOSED' ORDER BY e.code", ROW, parentId)

    /**
     * 전이표(설계 A6.1)를 지키는 상태 변경 + 이력 + version 증가. 허용되지 않으면 409 EQP-409-006.
     * @return 새 version
     */
    fun transition(eq: EquipmentRow, to: EquipmentStatus, reason: String?, refId: UUID?, actor: UUID?): Long {
        if (!eq.status.canTransitionTo(to)) {
            throw DomainException(EqpErrors.STATE, "상태 전이 불가: %s %s → %s".format(eq.code, eq.status, to))
        }
        val n = jdbc.update(
            """
            UPDATE eqp.equipment SET status = ?, version = version + 1, updated_at = now(), updated_by = ?
             WHERE id = ? AND status = ?
            """.trimIndent(), to.name, actor, eq.id, eq.status.name)
        if (n != 1) {
            throw DomainException(EqpErrors.STATE, "장비 상태가 바뀌었습니다: " + eq.code)
        }
        jdbc.update(
            """
            INSERT INTO eqp.equipment_status_history(equipment_id, from_status, to_status, reason_code, ref_id, changed_by)
            VALUES (?, ?, ?, ?, ?, ?)
            """.trimIndent(), eq.id, eq.status.name, to.name, reason, refId, actor)
        return eq.version + 1
    }

    /** 경로 전이(예: CAL_DUE → IN_CALIBRATION → AVAILABLE). 각 단계 이력 기록 */
    fun transitionPath(eq: EquipmentRow, path: List<EquipmentStatus>, reason: String?, refId: UUID?,
                       actor: UUID?): EquipmentRow {
        var cur = eq
        for (s in path) {
            transition(cur, s, reason, refId, actor)
            cur = get(eq.id)
        }
        return cur
    }

    fun history(equipmentId: UUID?, from: String?, to: String?, reason: String?, refId: UUID?, actor: UUID?) {
        jdbc.update(
            """
            INSERT INTO eqp.equipment_status_history(equipment_id, from_status, to_status, reason_code, ref_id, changed_by)
            VALUES (?, ?, ?, ?, ?, ?)
            """.trimIndent(), equipmentId, from, to, reason, refId, actor)
    }

    companion object {
        private val SELECT = """
            SELECT e.id, e.code, e.type_id, t.code AS type_code, t.name AS type_name, t.calibration_required, e.parent_id,
                   e.model, e.manufacturer, e.serial_no, e.ownership, e.status, e.spec::text AS spec, e.nfc_uid,
                   e.home_location, e.acquired_on, e.acquisition_cost, e.useful_life_months, e.salvage_value,
                   e.depreciation_method, e.daily_rate, e.disposed_on, e.disposal_amount, e.version
              FROM eqp.equipment e JOIN eqp.equipment_type t ON t.id = e.type_id
            """.trimIndent()

        private val ROW = RowMapper { rs, _ ->
            EquipmentRow(
                rs.getObject("id", UUID::class.java), rs.getString("code"), rs.getObject("type_id", UUID::class.java),
                rs.getString("type_code"), rs.getString("type_name"), rs.getBoolean("calibration_required"),
                rs.getObject("parent_id", UUID::class.java), rs.getString("model"), rs.getString("manufacturer"),
                rs.getString("serial_no"), rs.getString("ownership"), EquipmentStatus.valueOf(rs.getString("status")),
                rs.getString("spec"), rs.getString("nfc_uid"), rs.getString("home_location"), ld(rs, "acquired_on"),
                rs.getBigDecimal("acquisition_cost"), rs.getObject("useful_life_months") as Int?,
                rs.getBigDecimal("salvage_value"), rs.getString("depreciation_method"), rs.getBigDecimal("daily_rate"),
                ld(rs, "disposed_on"), rs.getBigDecimal("disposal_amount"), rs.getLong("version"),
            )
        }

        @JvmStatic
        @Throws(SQLException::class)
        fun ld(rs: ResultSet, col: String): LocalDate? {
            val d: Date? = rs.getDate(col)
            return d?.toLocalDate()
        }

        @JvmStatic
        fun d(x: LocalDate?): Date? = if (x == null) null else Date.valueOf(x)

        /** calDueWithinDays: 현재 유효 교정(최신 비FAIL)의 next_due_on 이 today + n 이내 */
        private fun listWhere(): String = " " + """
             WHERE (?::text IS NULL OR e.status = ?::text)
               AND (?::text IS NULL OR t.code = ?::text)
               AND (?::int IS NULL OR (t.calibration_required AND (
                    SELECT max(c.next_due_on) FROM eqp.calibration c
                     WHERE c.equipment_id = e.id AND c.result <> 'FAIL' AND c.calibrated_on <= ?::date)
                    <= ?::date + ?::int))
            """.trimIndent()
    }
}
