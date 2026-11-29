package com.atomeng.erp.ptl.application

import java.sql.Date
import java.sql.Timestamp

/** JDBC 행 → API 값 정규화(Timestamp → Instant, Date → LocalDate, char 공백 제거) */
internal object PtlRows {

    @JvmStatic
    fun value(v: Any?): Any? {
        if (v is Timestamp) {
            return v.toInstant()
        }
        if (v is Date) {
            return v.toLocalDate()
        }
        return v
    }

    @JvmStatic
    fun normalize(row: Map<String, Any?>): Map<String, Any?> {
        val m = LinkedHashMap<String, Any?>()
        row.forEach { (k, v) -> m[k] = value(v) }
        return m
    }
}
