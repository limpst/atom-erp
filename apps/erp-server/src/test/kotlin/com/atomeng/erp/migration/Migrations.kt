package com.atomeng.erp.migration

import java.io.IOException
import java.io.UncheckedIOException
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.security.NoSuchAlgorithmException
import java.sql.Connection
import java.sql.DriverManager
import java.sql.SQLException
import java.util.HexFormat
import java.util.TreeMap
import java.util.regex.Pattern
import org.springframework.core.io.Resource
import org.springframework.core.io.support.PathMatchingResourcePatternResolver
import org.yaml.snakeyaml.Yaml

/**
 * Flyway 마이그레이션 규칙 시험 공용 도구 (README "마이그레이션 규칙").
 *
 * - 클래스패스의 모든 모듈 마이그레이션(db/migration/{모듈}, db/migration-ext) 수집
 * - 커밋된 기준선 `db/migration-baseline.txt` 읽기 · 다시 쓰기
 * - application.yml 의 Flyway 위치 · 스키마 · out-of-order 설정 읽기(시험이 실제 설정을 쓰도록)
 * - 스키마 덤프(pg_catalog · information_schema) — 업그레이드 경로 = 새 설치 비교용
 */
class Migrations private constructor() {

    /** 클래스패스 마이그레이션 1개 */
    @JvmRecord
    data class Script(
        val version: Int,
        val module: String,
        val path: String,
        val fileName: String,
        val sha256: String,
        val ext: Boolean,
    ) {
        fun versionText(): String {
            return "%04d".format(version)
        }
    }

    /** 기준선 1행 */
    @JvmRecord
    data class BaselineEntry(val version: Int, val module: String, val path: String, val sha256: String)

    // ------------------------------------------------------------------ application.yml

    /** application.yml 첫 문서의 spring.flyway 설정 */
    // 배열 컴포넌트 = Java record 와 같이 참조 비교(equals 를 쓰는 곳 없음)
    @Suppress("ARRAY_IN_DATA_CLASS")
    @JvmRecord
    data class FlywaySettings(
        val schemas: Array<String>,
        val locations: Array<String>,
        val outOfOrder: Boolean,
        val validateOnMigrate: Boolean,
    )

    companion object {
        /** 모듈 접두 설명이 붙은 전역 단조 번호: V0001__core_schema.sql */
        @JvmField
        val NAME: Pattern = Pattern.compile("^V(\\d{4})__([a-z]+)_[a-z0-9_]+\\.sql$")

        /** 의존 순서(외래키 · 읽기 모델 방향) — 새 설치 순서가 이 순서와 맞아야 한다 */
        @JvmField
        val MODULE_ORDER: List<String> =
            java.util.List.of("core", "fac", "hrq", "eqp", "sal", "fld", "rpt", "qar", "cst", "dem", "ptl", "aip", "fcd")

        const val EXT_DIR = "migration-ext"

        // Java String.split(regex) 와 같은 동작(끝의 빈 문자열 버림)
        private val SLASH: Pattern = Pattern.compile("/")
        private val PIPE: Pattern = Pattern.compile("\\|")
        private val COMMA: Pattern = Pattern.compile(",")

        /** Java String.strip() 과 같은 공백 판정(Character.isWhitespace) */
        private fun strip(s: String): String {
            return s.trim { Character.isWhitespace(it) }
        }

        // ------------------------------------------------------------------ 수집

        @JvmStatic
        fun scanClasspath(): List<Script> {
            val resolver = PathMatchingResourcePatternResolver(Migrations::class.java.classLoader)
            val out = ArrayList<Script>()
            try {
                for (pattern in java.util.List.of("classpath*:db/migration/*/*.sql", "classpath*:db/$EXT_DIR/*.sql")) {
                    for (r in resolver.getResources(pattern)) {
                        out.add(toScript(r))
                    }
                }
            } catch (e: IOException) {
                throw UncheckedIOException(e)
            }
            out.sortWith { a, b -> a.version.compareTo(b.version) }
            return out
        }

        private fun toScript(r: Resource): Script {
            val url = r.url.toString().replace('\\', '/')
            val idx = url.lastIndexOf("/db/")
            if (idx < 0) {
                throw IllegalStateException("마이그레이션 경로 해석 실패: $url")
            }
            val path = url.substring(idx + 1) // db/migration/core/V0001__core_schema.sql
            val parts = SLASH.split(path)
            val fileName = parts[parts.size - 1]
            val ext = EXT_DIR == parts[1]
            val m = NAME.matcher(fileName)
            if (!m.matches()) {
                // 이름 규칙 위반도 Script 로 돌려주고 시험이 메시지로 실패시킨다
                return Script(-1, if (ext) "?" else parts[2], path, fileName, sha256(r), ext)
            }
            return Script(Integer.parseInt(m.group(1)), m.group(2), path, fileName, sha256(r), ext)
        }

        /** 줄바꿈(CRLF/LF) · BOM 무관 내용 해시 — Windows autocrlf 체크아웃에서도 같은 값 */
        @JvmStatic
        fun sha256(r: Resource): String {
            try {
                r.inputStream.use { input ->
                    var s = String(input.readAllBytes(), StandardCharsets.UTF_8)
                    if (s.startsWith("﻿")) {
                        s = s.substring(1)
                    }
                    s = s.replace("\r\n", "\n")
                    return HexFormat.of()
                        .formatHex(MessageDigest.getInstance("SHA-256").digest(s.toByteArray(StandardCharsets.UTF_8)))
                }
            } catch (e: NoSuchAlgorithmException) {
                throw IllegalStateException(e)
            }
        }

        // ------------------------------------------------------------------ 기준선

        @JvmStatic
        fun repoRoot(): Path {
            val prop = System.getProperty("atom.repo.root")
            if (prop != null && !prop.isBlank()) {
                return Path.of(prop)
            }
            var p: Path? = Path.of("").toAbsolutePath()
            while (p != null && !Files.exists(p.resolve("settings.gradle.kts"))) {
                p = p.parent
            }
            if (p == null) {
                throw IllegalStateException("저장소 루트(settings.gradle.kts)를 찾지 못함")
            }
            return p
        }

        @JvmStatic
        fun baselineFile(): Path {
            return repoRoot().resolve("db").resolve("migration-baseline.txt")
        }

        @JvmStatic
        fun readBaseline(): List<BaselineEntry> {
            try {
                val out = ArrayList<BaselineEntry>()
                for (line in Files.readAllLines(baselineFile(), StandardCharsets.UTF_8)) {
                    val t = strip(line)
                    if (t.isEmpty() || t.startsWith("#")) {
                        continue
                    }
                    val f = PIPE.split(t).map { strip(it) }
                    if (f.size != 4) {
                        throw IllegalStateException("기준선 형식 오류(버전|모듈|경로|sha256): $line")
                    }
                    out.add(BaselineEntry(Integer.parseInt(f[0]), f[1], f[2], f[3]))
                }
                return out
            } catch (e: IOException) {
                throw UncheckedIOException(e)
            }
        }

        @JvmStatic
        fun maxBaselineVersion(baseline: List<BaselineEntry>): Int {
            return baseline.stream().mapToInt { it.version }.max().orElse(0)
        }

        @JvmStatic
        fun writeBaseline(scripts: List<Script>) {
            val sb = StringBuilder()
            // Java text block(닫는 """ 가 따로 한 줄) = 끝 줄바꿈 포함 → trimIndent() + "\n"
            sb.append(
                """
                # Flyway 마이그레이션 기준선 (README "마이그레이션 규칙") — 손으로 고치지 말 것.
                # 배포(릴리스)에 포함된 마이그레이션 목록. 이 목록의 파일은 내용을 바꿀 수 없고(sha256 고정),
                # 새 마이그레이션 버전은 이 목록의 최대 버전보다 커야 한다(MigrationBaselineTest).
                # 다시 쓰기: ./gradlew :apps:erp-server:test --tests '*MigrationBaselineTest*' -PupdateMigrationBaseline
                # 형식: 버전 | 모듈 | 클래스패스 경로 | sha256(UTF-8, LF 정규화)
                """.trimIndent() + "\n",
            )
            for (s in scripts) {
                sb.append(s.versionText()).append(" | ").append(s.module).append(" | ")
                    .append(s.path).append(" | ").append(s.sha256).append('\n')
            }
            try {
                Files.createDirectories(baselineFile().parent)
                Files.writeString(baselineFile(), sb.toString(), StandardCharsets.UTF_8)
            } catch (e: IOException) {
                throw UncheckedIOException(e)
            }
        }

        // ------------------------------------------------------------------ application.yml

        @JvmStatic
        fun appFlywaySettings(): FlywaySettings {
            try {
                Migrations::class.java.classLoader.getResourceAsStream("application.yml").use { input ->
                    if (input == null) {
                        throw IllegalStateException("application.yml 없음")
                    }
                    val first: Any? = Yaml().loadAll(input).iterator().next()
                    val flyway = child(child(first, "spring"), "flyway")
                    return FlywaySettings(
                        COMMA.split(child(flyway, "schemas").toString()),
                        COMMA.split(child(flyway, "locations").toString()),
                        child(flyway, "out-of-order") == true,
                        child(flyway, "validate-on-migrate") != false,
                    )
                }
            } catch (e: IOException) {
                throw UncheckedIOException(e)
            }
        }

        /** postgis 프로필 문서의 spring.flyway 값(키 → 값). 없으면 빈 맵 */
        @JvmStatic
        fun postgisProfileFlyway(): Map<String, Any?> {
            try {
                Migrations::class.java.classLoader.getResourceAsStream("application.yml").use { input ->
                    for (doc in Yaml().loadAll(input)) {
                        val spring = child(doc, "spring")
                        val profile = child(child(child(spring, "config"), "activate"), "on-profile")
                        if ("postgis" == profile) {
                            val m = child(spring, "flyway")
                            if (m is Map<*, *>) {
                                val out = LinkedHashMap<String, Any?>()
                                m.forEach { (k, v) -> out.put(k.toString(), v) }
                                return out
                            }
                        }
                    }
                    return java.util.Map.of()
                }
            } catch (e: IOException) {
                throw UncheckedIOException(e)
            }
        }

        private fun child(node: Any?, key: String): Any? {
            return if (node is Map<*, *>) node[key] else null
        }

        // ------------------------------------------------------------------ 스키마 덤프

        /**
         * 비교용 스키마 덤프. 이름 · 정의만 담고 OID · 시각 · DB 이름처럼 설치마다 다른 값은 뺀다.
         * 항목: 테이블/뷰/물리뷰 · 컬럼 · 제약 · 인덱스 · 트리거 · RLS 정책/플래그 · 함수 본문 · 뷰 정의 · 시퀀스 ·
         * 파티션 상속 · 테이블 권한 · 행 수(시드 동일성) · Flyway 이력(버전 · 스크립트 · 체크섬).
         */
        @JvmStatic
        @Throws(SQLException::class)
        fun dumpSchema(url: String, user: String, password: String, schemas: Set<String>): Map<String, List<String>> {
            val inList = schemas.stream().map { s -> "'$s'" }.reduce { a, b -> "$a,$b" }.orElseThrow()
            val q = LinkedHashMap<String, String>()
            q.put(
                "relations",
                """
                SELECT n.nspname, c.relname, c.relkind, c.relpersistence, c.relrowsecurity, c.relforcerowsecurity,
                       c.relispartition, pg_get_partkeydef(c.oid)
                FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
                WHERE n.nspname IN (%s) AND c.relkind IN ('r','p','v','m','f','S')
                """.trimIndent().format(inList),
            )
            q.put(
                "columns",
                """
                SELECT table_schema, table_name, ordinal_position, column_name, data_type, udt_schema, udt_name,
                       is_nullable, column_default, character_maximum_length, numeric_precision, numeric_scale,
                       datetime_precision, is_identity, identity_generation, is_generated, generation_expression,
                       collation_name
                FROM information_schema.columns WHERE table_schema IN (%s)
                """.trimIndent().format(inList),
            )
            q.put(
                "constraints",
                """
                SELECT n.nspname, c.conname, c.contype, c.conrelid::regclass::text, c.contypid::regtype::text,
                       pg_get_constraintdef(c.oid), c.condeferrable, c.condeferred, c.convalidated
                FROM pg_constraint c JOIN pg_namespace n ON n.oid = c.connamespace
                WHERE n.nspname IN (%s)
                """.trimIndent().format(inList),
            )
            q.put(
                "indexes",
                "SELECT schemaname, tablename, indexname, indexdef FROM pg_indexes WHERE schemaname IN (%s)"
                    .format(inList),
            )
            q.put(
                "triggers",
                """
                SELECT n.nspname, c.relname, t.tgname, t.tgenabled, pg_get_triggerdef(t.oid)
                FROM pg_trigger t JOIN pg_class c ON c.oid = t.tgrelid JOIN pg_namespace n ON n.oid = c.relnamespace
                WHERE NOT t.tgisinternal AND n.nspname IN (%s)
                """.trimIndent().format(inList),
            )
            q.put(
                "policies",
                """
                SELECT schemaname, tablename, policyname, permissive, roles::text, cmd, qual, with_check
                FROM pg_policies WHERE schemaname IN (%s)
                """.trimIndent().format(inList),
            )
            q.put(
                "functions",
                """
                SELECT n.nspname, p.proname, pg_get_function_identity_arguments(p.oid), pg_get_function_result(p.oid),
                       p.prokind, p.provolatile, p.prosecdef, md5(p.prosrc), p.proconfig::text
                FROM pg_proc p JOIN pg_namespace n ON n.oid = p.pronamespace WHERE n.nspname IN (%s)
                """.trimIndent().format(inList),
            )
            q.put(
                "views",
                """
                SELECT n.nspname, c.relname, pg_get_viewdef(c.oid, true)
                FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
                WHERE n.nspname IN (%s) AND c.relkind IN ('v','m')
                """.trimIndent().format(inList),
            )
            q.put(
                "sequences",
                """
                SELECT sequence_schema, sequence_name, data_type, start_value, minimum_value, maximum_value, increment,
                       cycle_option FROM information_schema.sequences WHERE sequence_schema IN (%s)
                """.trimIndent().format(inList),
            )
            q.put(
                "inherits",
                """
                SELECT pc.relnamespace::regnamespace::text, pc.relname, cc.relname, pg_get_expr(cc.relpartbound, cc.oid)
                FROM pg_inherits i JOIN pg_class pc ON pc.oid = i.inhparent JOIN pg_class cc ON cc.oid = i.inhrelid
                WHERE pc.relnamespace::regnamespace::text IN (%s)
                """.trimIndent().format(inList),
            )
            q.put(
                "types",
                """
                SELECT n.nspname, t.typname, t.typtype,
                       (SELECT string_agg(e.enumlabel, ',' ORDER BY e.enumsortorder) FROM pg_enum e WHERE e.enumtypid = t.oid)
                FROM pg_type t JOIN pg_namespace n ON n.oid = t.typnamespace
                WHERE n.nspname IN (%s) AND t.typtype IN ('e','d','c') AND NOT EXISTS
                      (SELECT 1 FROM pg_class c WHERE c.oid = t.typrelid AND c.relkind <> 'c')
                """.trimIndent().format(inList),
            )
            q.put(
                "grants",
                """
                SELECT grantee, table_schema, table_name, privilege_type, is_grantable
                FROM information_schema.role_table_grants WHERE table_schema IN (%s)
                """.trimIndent().format(inList),
            )
            q.put(
                "history",
                """
                SELECT installed_rank, version, description, type, script, checksum, success
                FROM core.flyway_schema_history ORDER BY installed_rank
                """.trimIndent(),
            )

            val dump = TreeMap<String, List<String>>()
            DriverManager.getConnection(url, user, password).use { c ->
                for (e in q.entries) {
                    dump.put(e.key, rows(c, e.value, "history" != e.key))
                }
                // 행 수: 시드가 새 설치와 같은지(값은 uuid · 시각이 달라 비교하지 않음). 이력 표 제외
                val counts = ArrayList<String>()
                for (
                    rel in rows(
                        c,
                        (
                            """
                            SELECT quote_ident(table_schema) || '.' || quote_ident(table_name) FROM information_schema.tables
                            WHERE table_schema IN (%s) AND table_type = 'BASE TABLE' AND table_name <> 'flyway_schema_history'
                            """.trimIndent() + "\n"
                            ).format(inList),
                        true,
                    )
                ) {
                    counts.add(rel + " = " + rows(c, "SELECT count(*) FROM ONLY $rel", false).first())
                }
                dump.put("rowCounts", counts)
            }
            return dump
        }

        private fun rows(c: Connection, sql: String, sort: Boolean): List<String> {
            val out = ArrayList<String>()
            c.createStatement().use { st ->
                st.executeQuery(sql).use { rs ->
                    val n = rs.metaData.columnCount
                    while (rs.next()) {
                        val sb = StringBuilder()
                        for (i in 1..n) {
                            if (i > 1) {
                                sb.append(" | ")
                            }
                            sb.append(rs.getString(i))
                        }
                        out.add(sb.toString())
                    }
                }
            }
            if (sort) {
                out.sort()
            }
            return out
        }
    }
}
