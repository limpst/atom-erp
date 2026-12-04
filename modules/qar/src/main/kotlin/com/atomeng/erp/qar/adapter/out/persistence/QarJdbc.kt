package com.atomeng.erp.qar.adapter.out.persistence

import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.qar.domain.QarCodes
import com.atomeng.common.core.text.stripJava
import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.SerializationFeature
import com.fasterxml.jackson.databind.json.JsonMapper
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
 * qar 스키마 공통 JDBC — 행 조회 · 잠금 · 변환(RPT · EQP · SAL 과 같은 방식). 행은 Map(snake_case), API 뷰는 서비스가 만든다.
 */
@Repository
class QarJdbc(private val jdbc: JdbcTemplate) {

    fun jdbc(): JdbcTemplate = jdbc

    fun lock(table: String, id: UUID?): Map<String, Any?> = row(table, id, true).orElseThrow { notFound(table, id) }

    fun get(table: String, id: UUID?): Map<String, Any?> = row(table, id, false).orElseThrow { notFound(table, id) }

    fun row(table: String, id: UUID?, forUpdate: Boolean): Optional<Map<String, Any?>> {
        if (!TABLES.contains(table)) {
            throw IllegalArgumentException(table)
        }
        val rows: List<Map<String, Any?>> = jdbc.queryForList("SELECT * FROM qar." + table + " WHERE id = ?" +
            (if (forUpdate) " FOR UPDATE" else ""), id)
        return if (rows.isEmpty()) Optional.empty() else Optional.of(rows[0])
    }

    companion object {
        @JvmField
        val MAPPER: ObjectMapper = JsonMapper.builder().findAndAddModules()
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS).build()

        private val TABLES: Set<String> = setOf("review", "review_round", "review_comment", "autocheck_result",
            "ai_finding", "ai_review_job", "waiver", "checklist_item")

        @JvmStatic
        fun notFound(what: String, id: Any?): DomainException =
            DomainException(QarCodes.NOT_FOUND, "QAR 레코드 없음: $what $id")

        @JvmStatic
        fun json(v: Any?): String? = try {
            if (v == null) null else MAPPER.writeValueAsString(v)
        } catch (e: JsonProcessingException) {
            throw IllegalStateException(e)
        }

        @JvmStatic
        fun tree(pgJson: Any?): JsonNode? {
            if (pgJson == null) {
                return null
            }
            return try {
                MAPPER.readTree(pgJson.toString())
            } catch (e: JsonProcessingException) {
                throw IllegalStateException(e)
            }
        }

        @JvmStatic
        fun map(pgJson: Any?): Map<String, Any?>? {
            if (pgJson == null) {
                return null
            }
            return try {
                // Java 와 같은 raw Map 역직렬화(값 형은 Jackson 기본: LinkedHashMap · ArrayList · Integer · String …)
                @Suppress("UNCHECKED_CAST")
                (MAPPER.readValue(pgJson.toString(), Map::class.java) as Map<String, Any?>)
            } catch (e: JsonProcessingException) {
                throw IllegalStateException(e)
            }
        }

        @JvmStatic
        fun d(x: LocalDate?): Date? = if (x == null) null else Date.valueOf(x)

        @JvmStatic
        fun ts(x: Instant?): Timestamp? = if (x == null) null else Timestamp.from(x)

        @JvmStatic
        fun instant(o: Any?): Instant? = when (o) {
            null -> null
            is Timestamp -> o.toInstant()
            is OffsetDateTime -> o.toInstant()
            is Instant -> o
            else -> OffsetDateTime.parse(o.toString()).toInstant()
        }

        @JvmStatic
        fun uuid(row: Map<String, Any?>, col: String): UUID? {
            val v = row[col] ?: return null
            return v as? UUID ?: UUID.fromString(v.toString())
        }

        @JvmStatic
        fun str(row: Map<String, Any?>, col: String): String? {
            val v = row[col] ?: return null
            return v.toString().stripJava()
        }

        /**
         * row[col] 문자열 → enum 상수. Java 판 `X.valueOf(str(row, col))` 와 같다 — 값이 null 이면 NPE,
         * 없는 이름이면 IllegalArgumentException(Enum.valueOf 같은 메시지). 호출 자리마다 붙던 `!!` 를 이 한 곳에 모았다.
         */
        internal inline fun <reified E : Enum<E>> enumOf(row: Map<String, Any?>, col: String): E = enumValueOf(str(row, col)!!)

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
