package com.atomeng.erp.aip.adapter.out.persistence

import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.aip.domain.AipCodes
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.SerializationFeature
import com.fasterxml.jackson.databind.json.JsonMapper
import java.sql.Timestamp
import java.time.Instant
import java.time.OffsetDateTime
import java.util.Optional
import java.util.UUID
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Repository

/** aip 스키마 공통 JDBC — 행(Map, snake_case) 조회 · 잠금 · JSON 변환. API 뷰는 서비스가 만든다(QAR · RPT 와 같은 방식). */
@Repository
class AipJdbc(private val jdbc: JdbcTemplate) {

    fun jdbc(): JdbcTemplate = jdbc

    fun row(table: String, id: UUID?, forUpdate: Boolean): Optional<MutableMap<String, Any?>> {
        if (!TABLES.contains(table)) {
            throw IllegalArgumentException(table)
        }
        val rows: List<MutableMap<String, Any?>> = jdbc.queryForList("SELECT * FROM aip." + table + " WHERE id = ?" +
            (if (forUpdate) " FOR UPDATE" else ""), id)
        return if (rows.isEmpty()) Optional.empty() else Optional.of(rows[0])
    }

    fun get(table: String, id: UUID?): MutableMap<String, Any?> = row(table, id, false).orElseThrow { notFound(table, id) }

    fun lock(table: String, id: UUID?): MutableMap<String, Any?> = row(table, id, true).orElseThrow { notFound(table, id) }

    companion object {
        @JvmField
        val MAPPER: ObjectMapper = JsonMapper.builder().findAndAddModules()
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS).build()

        private val TABLES: Set<String> = setOf("job", "suggestion", "feedback", "label_task", "model_version",
            "dataset_version", "deployment", "prompt_version")

        @JvmStatic
        fun notFound(what: String, id: Any?): DomainException = DomainException(AipCodes.NOT_FOUND, "$what 없음: $id")

        /** 응답용 행 정리: jsonb/json(PGobject) → JsonNode, SQL 배열 → List (드라이버 객체를 그대로 직렬화하지 않도록) */
        @JvmStatic
        fun clean(row: Map<String, Any?>): MutableMap<String, Any?> {
            val out = LinkedHashMap<String, Any?>()
            row.forEach { (k, v) -> out[k] = cleanValue(v) }
            return out
        }

        @JvmStatic
        fun cleanAll(rows: List<Map<String, Any?>>): List<MutableMap<String, Any?>> = rows.stream().map { clean(it) }.toList()

        private fun cleanValue(v: Any?): Any? {
            if (v != null && "org.postgresql.util.PGobject" == v.javaClass.name) {   // 드라이버 컴파일 의존 없이
                val text: String? = v.toString()
                try {
                    return if (text == null) null else MAPPER.readTree(text)
                } catch (notJson: Exception) {
                    return text
                }
            }
            if (v is java.sql.Array) {
                try {
                    @Suppress("UNCHECKED_CAST")   // JDBC 배열은 Object[] 로 온다(Java 판과 같은 캐스트)
                    val arr = v.array as Array<Any?>
                    return arr.toList().stream().map { cleanValue(it) }.toList()
                } catch (e: java.sql.SQLException) {
                    throw IllegalStateException("배열 변환 실패", e)
                }
            }
            return v
        }

        @JvmStatic
        fun json(o: Any?): String {
            try {
                return if (o is String) o else MAPPER.writeValueAsString(o)
            } catch (e: Exception) {
                throw IllegalArgumentException("JSON 직렬화 실패", e)
            }
        }

        @JvmStatic
        fun tree(pgJson: Any?): JsonNode {
            if (pgJson == null) {
                return MAPPER.nullNode()
            }
            try {
                return MAPPER.readTree(pgJson.toString())
            } catch (e: Exception) {
                throw IllegalStateException("JSON 파싱 실패", e)
            }
        }

        @JvmStatic
        fun uuid(row: Map<String, Any?>, col: String): UUID? {
            val v = row[col]
            return if (v == null) null else if (v is UUID) v else UUID.fromString(v.toString())
        }

        @JvmStatic
        fun str(row: Map<String, Any?>, col: String): String? {
            val v = row[col]
            return v?.toString()
        }

        @JvmStatic
        fun integer(row: Map<String, Any?>, col: String): Int {
            val v = row[col]
            return if (v == null) 0 else (v as Number).toInt()
        }

        @JvmStatic
        fun instant(row: Map<String, Any?>, col: String): Instant? {
            val v = row[col] ?: return null
            if (v is Timestamp) {
                return v.toInstant()
            }
            if (v is OffsetDateTime) {
                return v.toInstant()
            }
            return Instant.parse(v.toString())
        }
    }
}
