package com.atomeng.common.web.idempotency

import java.sql.Timestamp
import java.time.Clock
import java.time.Instant
import java.util.Optional
import java.util.UUID
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowMapper

/**
 * core.idempotency_key 저장소 (PK (actor_id, key), 설계 9.4).
 *
 * 처리 중 잠금: response_code IS NULL 인 행 = 처리 중. 운영 설계의 Redis `SET NX 30s` 와 같은 의미를
 * DB 행 하나로 구현했다(로컬·테스트에 Redis 불필요). INSERT … ON CONFLICT DO NOTHING 이 원자적 락 획득이다.
 * 각 호출은 자동 커밋(업무 트랜잭션 밖)이라 다른 요청에 즉시 보인다.
 */
open class IdempotencyStore(private val jdbc: JdbcTemplate, private val clock: Clock) {

    @JvmRecord
    data class Entry(
        val actorId: UUID,
        val key: String,
        val requestHash: String,
        val responseCode: Int?,
        val responseBody: String?,
        val createdAt: Instant,
    ) {
        fun inProgress(): Boolean = responseCode == null
    }

    /** 처리 중 행 선점. 성공 시 true(이 요청이 소유자). */
    open fun tryBegin(actorId: UUID, key: String, requestHash: String): Boolean =
        jdbc.update(
            """
            INSERT INTO core.idempotency_key(key, actor_id, request_hash, created_at)
            VALUES (?, ?, ?, ?) ON CONFLICT (actor_id, key) DO NOTHING
            """.trimIndent(),
            key, actorId, requestHash, Timestamp.from(clock.instant()),
        ) == 1

    open fun find(actorId: UUID, key: String): Optional<Entry> =
        jdbc.query(
            """
            SELECT actor_id, key, request_hash, response_code, response_body::text AS body, created_at
              FROM core.idempotency_key WHERE actor_id = ? AND key = ?
            """.trimIndent(),
            RowMapper { rs, _ ->
                Entry(
                    rs.getObject("actor_id", UUID::class.java), rs.getString("key"),
                    rs.getString("request_hash"), rs.getObject("response_code") as Int?,
                    rs.getString("body"), rs.getTimestamp("created_at").toInstant(),
                )
            },
            actorId, key,
        ).stream().findFirst()

    /** 만료된 행(보관 기간 경과 또는 잠금 시간 초과)을 조건부로 새 요청 소유로 교체. */
    open fun takeOver(stale: Entry, requestHash: String): Boolean =
        jdbc.update(
            """
            UPDATE core.idempotency_key
               SET request_hash = ?, response_code = NULL, response_body = NULL, created_at = ?
             WHERE actor_id = ? AND key = ? AND created_at = ?
            """.trimIndent(),
            requestHash, Timestamp.from(clock.instant()), stale.actorId, stale.key,
            Timestamp.from(stale.createdAt),
        ) == 1

    open fun complete(actorId: UUID, key: String, status: Int, jsonBodyOrNull: String?) {
        jdbc.update(
            """
            UPDATE core.idempotency_key SET response_code = ?, response_body = ?::jsonb
             WHERE actor_id = ? AND key = ?
            """.trimIndent(),
            status, jsonBodyOrNull, actorId, key,
        )
    }

    /** 5xx·예외: 저장하지 않고 잠금 해제 → 재시도 시 재처리 허용 (설계 9.4) */
    open fun release(actorId: UUID, key: String) {
        jdbc.update("DELETE FROM core.idempotency_key WHERE actor_id = ? AND key = ?", actorId, key)
    }

    /** 보관 기간 경과 행 삭제. 삭제 건수 반환. */
    open fun purgeOlderThan(cutoff: Instant): Int =
        jdbc.update("DELETE FROM core.idempotency_key WHERE created_at < ?", Timestamp.from(cutoff))
}
