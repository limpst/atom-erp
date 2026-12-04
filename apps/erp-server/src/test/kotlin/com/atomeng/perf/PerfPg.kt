package com.atomeng.perf

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres
import java.io.IOException
import java.sql.Connection
import java.sql.DriverManager
import java.sql.SQLException
import java.time.Duration

/**
 * 성능 시험 전용 내장 PostgreSQL 16(zonky) — 공용 [com.atomeng.common.testing.EmbeddedPg] 와 따로 띄운다.
 *
 * 다른 점: `shared_preload_libraries = pg_stat_statements` 로 기동해 느린 SQL 상위 목록을 낸다(zonky 16.15.0 바이너리에
 * `lib/postgresql/pg_stat_statements.so` 가 들어 있다, 2026-12-04 확인). 확장은 관리용 `postgres` DB 에만 만든다 —
 * 시험 대상 DB(Flyway 스키마)에는 아무것도 더하지 않는다. 확장을 못 띄우면 [statementsAvailable] = false 로 두고 시험은 계속한다.
 */
internal object PerfPg {

    private const val ADMIN_DB = "postgres"

    /** pg_stat_statements 를 쓸 수 있는지(기동 · CREATE EXTENSION 성공) */
    @Volatile
    var statementsAvailable: Boolean = false
        private set

    /** 왜 못 쓰는지(쓸 수 있으면 null) */
    @Volatile
    var statementsUnavailableReason: String? = null
        private set

    private val pg: EmbeddedPostgres by lazy { start() }

    private fun builder(): EmbeddedPostgres.Builder = EmbeddedPostgres.builder()
        .setPGStartupWait(Duration.ofSeconds(120))
        .setServerConfig("timezone", "UTC")
        .setServerConfig("max_connections", "200")
        .setServerConfig("lc_messages", "C")

    private fun start(): EmbeddedPostgres {
        val started: EmbeddedPostgres = try {
            builder()
                .setServerConfig("shared_preload_libraries", "pg_stat_statements")
                .setServerConfig("pg_stat_statements.track", "all")
                .setServerConfig("pg_stat_statements.max", "5000")
                .setServerConfig("track_io_timing", "on")
                .start()
        } catch (e: Exception) {
            statementsUnavailableReason = "pg_stat_statements 로 기동 실패: $e"
            builder().start()
        }
        Runtime.getRuntime().addShutdownHook(Thread {
            try {
                started.close()
            } catch (ignored: IOException) {
                // 종료 중
            }
        })
        if (statementsUnavailableReason == null) {
            try {
                DriverManager.getConnection(started.getJdbcUrl("postgres", ADMIN_DB)).use { c ->
                    c.createStatement().use { it.execute("CREATE EXTENSION IF NOT EXISTS pg_stat_statements") }
                }
                statementsAvailable = true
            } catch (e: SQLException) {
                statementsUnavailableReason = "CREATE EXTENSION pg_stat_statements 실패: ${e.message}"
            }
        }
        return started
    }

    /** 새 빈 DB 를 만들고 JDBC URL 을 돌려준다 */
    fun newDatabaseUrl(name: String): String {
        admin().use { c -> c.createStatement().use { it.execute("CREATE DATABASE $name") } }
        return pg.getJdbcUrl("postgres", name)
    }

    /** 관리용 연결(postgres DB, superuser) — pg_stat_statements 조회 · 초기화 */
    fun admin(): Connection = DriverManager.getConnection(pg.getJdbcUrl("postgres", ADMIN_DB))

    /** 측정 구간 시작 — 지금까지(시드 · 예열)의 통계를 지운다 */
    fun resetStatements() {
        if (!statementsAvailable) {
            return
        }
        admin().use { c -> c.createStatement().use { it.execute("SELECT pg_stat_statements_reset()") } }
    }

    /** 한 DB 의 SQL 을 총 실행 시간 순으로 [limit] 개 */
    fun topStatements(dbName: String, limit: Int): List<SqlStat> {
        if (!statementsAvailable) {
            return emptyList()
        }
        val sql = """
            SELECT s.calls, s.total_exec_time, s.mean_exec_time, s.max_exec_time, s.rows,
                   s.shared_blks_hit, s.shared_blks_read, regexp_replace(s.query, '\s+', ' ', 'g') AS q
              FROM pg_stat_statements s JOIN pg_database d ON d.oid = s.dbid
             WHERE d.datname = ?
             ORDER BY s.total_exec_time DESC
             LIMIT ?
        """.trimIndent()
        admin().use { c ->
            c.prepareStatement(sql).use { ps ->
                ps.setString(1, dbName)
                ps.setInt(2, limit)
                ps.executeQuery().use { rs ->
                    val out = mutableListOf<SqlStat>()
                    while (rs.next()) {
                        out += SqlStat(rs.getLong(1), rs.getDouble(2), rs.getDouble(3), rs.getDouble(4), rs.getLong(5),
                            rs.getLong(6), rs.getLong(7), rs.getString(8) ?: "")
                    }
                    return out
                }
            }
        }
    }

    /** pg_stat_statements 한 줄(시간 단위 ms) */
    data class SqlStat(
        val calls: Long, val totalMs: Double, val meanMs: Double, val maxMs: Double, val rows: Long,
        val sharedHit: Long, val sharedRead: Long, val query: String,
    )
}
