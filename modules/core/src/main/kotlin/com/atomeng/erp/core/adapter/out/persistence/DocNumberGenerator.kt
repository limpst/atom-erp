package com.atomeng.erp.core.adapter.out.persistence

import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Component

/** 문서 번호 채번 — core.next_doc_no() (동시성 안전, 호출자 트랜잭션 참여) */
@Component
class DocNumberGenerator(private val jdbc: JdbcTemplate) {

    /** CL-000001 */
    fun nextClientNo(): String? =
        jdbc.queryForObject("SELECT core.next_doc_no(?::text, NULL::int, ?::int)", String::class.java, "CL", 6)

    /** PRJ-2026-0001 */
    fun nextProjectNo(year: Int): String? =
        jdbc.queryForObject("SELECT core.next_doc_no(?::text, ?::int, ?::int)", String::class.java, "PRJ", year, 4)
}
