package com.atomeng.erp.dem.adapter.out.persistence

import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.dem.application.DemErrors
import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import java.sql.Date
import java.sql.ResultSet
import java.sql.SQLException
import java.sql.Timestamp
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import java.util.stream.Collectors
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Repository

/**
 * dem 스키마 공통 JDBC 도우미 — 채번 카운터 · 날짜/JSON 변환 · 단건 조회(없으면 404).
 * 불변 · append-only 테이블이 많아 JPA dirty checking 대신 JDBC (HRQ · EQP · RPT 와 같은 방식).
 */
@Repository
class DemJdbc(private val jdbc: JdbcTemplate, private val om: ObjectMapper) {

    fun jdbc(): JdbcTemplate = jdbc

    fun json(o: Any?): String? {
        try {
            return if (o == null) null else om.writeValueAsString(o)
        } catch (e: JsonProcessingException) {
            throw DomainException(DemErrors.INVALID, "JSON 직렬화 오류")
        }
    }

    fun tree(json: String?): JsonNode? {
        try {
            return if (json == null) null else om.readTree(json)
        } catch (e: JsonProcessingException) {
            throw IllegalStateException("저장된 JSON 오류", e)
        }
    }

    /** 단건 행(없으면 404 DEM-404-001) */
    fun one(what: String, sql: String, vararg args: Any?): MutableMap<String, Any?> {
        val rows = jdbc.queryForList(sql, *args)
        if (rows.isEmpty()) {
            throw DomainException(DemErrors.NOT_FOUND, "$what 없음")
        }
        return rows[0]
    }

    /** 채번: {prefix}-{year}-{0000} (INSERT … ON CONFLICT 카운터, max()+1 금지) */
    fun nextCode(prefix: String, year: Int): String {
        val seq = jdbc.queryForObject("""
                INSERT INTO dem.code_sequence(prefix, year, last_seq) VALUES (?, ?, 1)
                ON CONFLICT (prefix, year) DO UPDATE SET last_seq = dem.code_sequence.last_seq + 1
                RETURNING last_seq""".trimIndent(), Int::class.javaObjectType, prefix, year)
        return "%s-%d-%04d".format(prefix, year, seq)
    }

    companion object {
        @JvmStatic
        fun d(x: LocalDate?): Date? = if (x == null) null else Date.valueOf(x)

        @JvmStatic
        fun ts(x: Instant?): Timestamp? = if (x == null) null else Timestamp.from(x)

        @JvmStatic
        @Throws(SQLException::class)
        fun ld(rs: ResultSet, col: String): LocalDate? {
            val v = rs.getDate(col)
            return v?.toLocalDate()
        }

        @JvmStatic
        fun ld(v: Any?): LocalDate? = if (v == null) null else (v as Date).toLocalDate()

        @JvmStatic
        fun inst(v: Any?): Instant? = if (v == null) null else (v as Timestamp).toInstant()

        /** uuid[] 리터럴 — ?::uuid[] 바인딩용 */
        @JvmStatic
        fun uuidArray(ids: Collection<UUID?>?): String =
            ids?.stream()?.map { it!!.toString() }?.collect(Collectors.joining(",", "{", "}")) ?: "{}"
    }
}
