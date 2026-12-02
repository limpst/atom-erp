package com.atomeng.erp.rpt.adapter.out.persistence

import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.rpt.domain.RptCodes
import com.atomeng.erp.rpt.domain.RptJson
import com.atomeng.common.core.text.stripJava as jstrip
import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.databind.JsonNode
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
 * rpt 스키마 공통 JDBC — 행 조회 · 잠금 · 변환. 리비전 하위 행은 불변 트리거가 지키는 append/replace 성격이라
 * JPA 대신 JDBC(HRQ · EQP · SAL 과 같은 방식). 행은 Map(컬럼명 snake_case), API 뷰는 서비스가 만든다.
 */
@Repository
class RptJdbc(private val jdbc: JdbcTemplate) {

    fun jdbc(): JdbcTemplate = jdbc

    fun lock(table: String, id: UUID?): Map<String, Any?> = row(table, id, true).orElseThrow { notFound(table, id) }

    fun get(table: String, id: UUID?): Map<String, Any?> = row(table, id, false).orElseThrow { notFound(table, id) }

    fun row(table: String, id: UUID?, forUpdate: Boolean): Optional<Map<String, Any?>> {
        if (!TABLES.contains(table)) {
            throw IllegalArgumentException(table)
        }
        val rows = jdbc.queryForList("SELECT * FROM rpt." + table + " WHERE id = ?"
            + (if (forUpdate) " FOR UPDATE" else ""), id)
        return if (rows.isEmpty()) Optional.empty() else Optional.of(rows[0])
    }

    companion object {
        private val TABLES: Set<String> = java.util.Set.of("report", "report_revision", "snapshot", "grade_result",
            "section", "render_job", "template_version")

        @JvmStatic
        fun notFound(what: String, id: Any?): DomainException =
            DomainException(RptCodes.NOT_FOUND, "RPT 레코드 없음: $what $id")

        @JvmStatic
        fun json(v: Any?): String {
            try {
                return RptJson.MAPPER.writeValueAsString(v)
            } catch (e: JsonProcessingException) {
                throw IllegalStateException(e)
            }
        }

        @JvmStatic
        fun tree(pgJson: Any?): JsonNode? {
            if (pgJson == null) {
                return null
            }
            try {
                return RptJson.MAPPER.readTree(pgJson.toString())
            } catch (e: JsonProcessingException) {
                throw IllegalStateException(e)
            }
        }

        @JvmStatic
        fun d(x: LocalDate?): Date? = if (x == null) null else Date.valueOf(x)

        @JvmStatic
        fun ts(x: Instant?): Timestamp? = if (x == null) null else Timestamp.from(x)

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
        fun instant(o: Any?): Instant? {
            if (o == null) {
                return null
            }
            if (o is Timestamp) {
                return o.toInstant()
            }
            if (o is OffsetDateTime) {
                return o.toInstant()
            }
            if (o is Instant) {
                return o
            }
            return OffsetDateTime.parse(o.toString()).toInstant()
        }

        @JvmStatic
        fun uuid(row: Map<String, Any?>, col: String): UUID? {
            val v = row[col] ?: return null
            return if (v is UUID) v else UUID.fromString(v.toString())
        }

        @JvmStatic
        fun str(row: Map<String, Any?>, col: String): String? {
            val v = row[col] ?: return null
            return v.toString().jstrip()
        }

        @JvmStatic
        fun integer(row: Map<String, Any?>, col: String): Int {
            val v = row[col] ?: return 0
            return (v as Number).toInt()
        }

        @JvmStatic
        fun version(row: Map<String, Any?>): Long {
            val v = row["version"] ?: return 0L
            return (v as Number).toLong()
        }
    }
}
