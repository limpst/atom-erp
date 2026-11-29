package com.atomeng.common.testing

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres
import java.io.IOException
import java.io.UncheckedIOException
import java.sql.DriverManager
import java.sql.SQLException
import java.time.Duration
import java.util.concurrent.atomic.AtomicInteger

/**
 * 테스트 JVM 당 1개의 내장 PostgreSQL 16 인스턴스 (Docker/Testcontainers 대체).
 *
 * 제약: zonky 바이너리에는 PostGIS·pgvector가 없다. 그래서 V0001__core_schema.sql 은 확장 없이 동작하도록
 * 작성했고, PostGIS 의존 DDL은 `db/migration-ext` 위치(프로필 `postgis`)로 분리했다.
 */
object EmbeddedPg {

    @Volatile
    private var instance: EmbeddedPostgres? = null
    private val DB_SEQ = AtomicInteger()

    @JvmStatic
    @Synchronized
    fun get(): EmbeddedPostgres {
        val existing = instance
        if (existing != null) {
            return existing
        }
        val pg: EmbeddedPostgres = try {
            EmbeddedPostgres.builder()
                .setPGStartupWait(Duration.ofSeconds(90)) // 느린 PC·병렬 빌드 대비
                .setServerConfig("timezone", "UTC")
                .setServerConfig("max_connections", "200")
                .setServerConfig("lc_messages", "C") // 오류 메시지 영어 고정(OS 로캘 무관)
                .start()
        } catch (e: IOException) {
            throw UncheckedIOException("embedded PostgreSQL 기동 실패", e)
        }
        instance = pg
        Runtime.getRuntime().addShutdownHook(
            Thread {
                try {
                    instance?.close()
                } catch (ignored: IOException) {
                    // 종료 중
                }
            },
        )
        return pg
    }

    /** 테스트 격리를 위해 새 빈 데이터베이스를 만들고 JDBC URL을 돌려준다. */
    @JvmStatic
    fun newDatabaseUrl(prefix: String): String {
        val name = prefix + "_" + DB_SEQ.incrementAndGet() + "_" + ProcessHandle.current().pid()
        val pg = get()
        try {
            DriverManager.getConnection(pg.getJdbcUrl("postgres", "postgres")).use { c ->
                c.createStatement().use { st -> st.execute("CREATE DATABASE $name") }
            }
        } catch (e: SQLException) {
            throw IllegalStateException(e)
        }
        return pg.getJdbcUrl("postgres", name)
    }

    @JvmStatic
    fun user(): String = "postgres"

    @JvmStatic
    fun password(): String = "postgres"
}
