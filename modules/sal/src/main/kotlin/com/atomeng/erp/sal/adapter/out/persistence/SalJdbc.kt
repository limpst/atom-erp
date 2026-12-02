package com.atomeng.erp.sal.adapter.out.persistence

import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.sal.domain.SalCodes
import java.math.BigDecimal
import java.sql.Date
import java.sql.Timestamp
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.Optional
import java.util.UUID
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Repository

/**
 * sal 스키마 공통 JDBC — 행 조회 · 잠금 · 채번. 견적 · 이력은 불변 트리거가 지키는 append 성격이라 JPA 대신 JDBC(HRQ · EQP 와 같은 방식).
 * 행은 Map(컬럼명 snake_case) 으로 다루고 API 뷰는 서비스가 만든다.
 */
@Repository
class SalJdbc(private val jdbc: JdbcTemplate) {

    fun jdbc(): JdbcTemplate = jdbc

    /** core.next_doc_no — OPP-2026-0001 · EST-2026-0001 · CTR-2026-0001 (호출자 트랜잭션 참여, 동시성 안전) */
    fun nextDocNo(prefix: String, year: Int): String? =
        jdbc.queryForObject("SELECT core.next_doc_no(?::text, ?::int, 4)", String::class.java, prefix, year)

    fun find(table: String, id: UUID?): Optional<Map<String, Any?>> {
        val rows: List<Map<String, Any?>> = jdbc.queryForList("SELECT * FROM sal.$table WHERE id = ?", id)
        return rows.stream().findFirst()
    }

    fun get(table: String, id: UUID?): Map<String, Any?> =
        find(table, id).orElseThrow { DomainException(SalCodes.NOT_FOUND, "%s 없음: %s".format(table, id)) }

    /** SELECT … FOR UPDATE — 같은 행의 상태 전이 직렬화 */
    fun lock(table: String, id: UUID?): Map<String, Any?> {
        val rows: List<Map<String, Any?>> = jdbc.queryForList("SELECT * FROM sal.$table WHERE id = ? FOR UPDATE", id)
        if (rows.isEmpty()) {
            throw DomainException(SalCodes.NOT_FOUND, "%s 없음: %s".format(table, id))
        }
        return rows[0]
    }

    /** 영업 그룹(SALES_LEAD 등) — BR-SAL-006 한도 해석용 */
    fun groupsOf(employeeId: UUID?): List<String> =
        jdbc.queryForList("SELECT group_code FROM sal.sales_group_member WHERE employee_id = ? AND active",
            String::class.java, employeeId)

    companion object {
        @JvmStatic
        fun d(x: LocalDate?): Date? = if (x == null) null else Date.valueOf(x)

        @JvmStatic
        fun ts(x: Instant?): Timestamp? = if (x == null) null else Timestamp.from(x)

        @JvmStatic
        fun ts(x: OffsetDateTime?): Timestamp? = if (x == null) null else Timestamp.from(x.toInstant())

        @JvmStatic
        fun localDate(o: Any?): LocalDate? {
            if (o == null) {
                return null
            }
            if (o is Date) {
                return o.toLocalDate()
            }
            if (o is LocalDate) {
                return o
            }
            return LocalDate.parse(o.toString())
        }

        @JvmStatic
        fun uuid(row: Map<String, Any?>, col: String): UUID? = row[col] as UUID?

        @JvmStatic
        fun str(row: Map<String, Any?>, col: String): String? = row[col]?.toString()

        /**
         * row[col] 문자열 → enum 상수. Java 판 `X.valueOf(str(row, col))` 와 같다 — 값이 null 이면 NPE,
         * 없는 이름이면 IllegalArgumentException(Enum.valueOf 같은 메시지). 호출 자리마다 붙던 `!!` 를 이 한 곳에 모았다.
         */
        internal inline fun <reified E : Enum<E>> enumOf(row: Map<String, Any?>, col: String): E = enumValueOf(str(row, col)!!)

        @JvmStatic
        fun dec(row: Map<String, Any?>, col: String): BigDecimal? {
            val o = row[col] ?: return null
            return o as? BigDecimal ?: BigDecimal(o.toString())
        }

        @JvmStatic
        fun lng(row: Map<String, Any?>, col: String): Long = (row[col] as Number).toLong()
    }
}
