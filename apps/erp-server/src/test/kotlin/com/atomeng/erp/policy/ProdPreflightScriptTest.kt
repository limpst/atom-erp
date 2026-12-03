package com.atomeng.erp.policy

import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.springframework.core.io.ClassPathResource

/**
 * 운영 기동 전 점검 `deploy/prod/preflight.sh` — 가짜 psql · curl(대역, test resources `preflight-fakes/`)로 돌린다.
 * 실제 DB · Keycloak · S3 를 부르지 않는다. 비밀값은 합성 값이고 출력 · 명령줄에 나오지 않아야 한다.
 */
class ProdPreflightScriptTest {

    @TempDir
    lateinit var dir: Path

    private lateinit var env: MutableMap<String, String>

    @BeforeEach
    fun setUp() {
        assumeTrue(Files.isExecutable(Path.of("/bin/sh")), "POSIX sh 가 있는 기계에서만(CI = ubuntu)")
        for (f in listOf("fake-psql", "fake-curl")) {
            val p = dir.resolve(f)
            ClassPathResource("preflight-fakes/$f").inputStream.use { Files.copy(it, p) }
            p.toFile().setExecutable(true)
        }
        Files.createDirectories(dir.resolve("resp"))
        env = linkedMapOf(
            "PG_HOST" to "db.example.test", "PG_PORT" to "5432", "PG_DB" to "atom_erp", "PG_APP_USER" to "atom_app",
            "PG_APP_PASSWORD" to DB_PW,
            "KEYCLOAK_URL" to "https://kc.example.test", "ATOM_SECURITY_AUDIENCES" to "atom-erp-api",
            "ATOM_EVIDENCE_S3_ENDPOINT" to "https://s3.example.test", "ATOM_EVIDENCE_S3_REGION" to "us-east-1",
            "ATOM_EVIDENCE_S3_ACCESS_KEY" to S3_AK, "ATOM_EVIDENCE_S3_SECRET_KEY" to S3_SK,
            "ATOM_EVIDENCE_S3_BUCKET_PREFIX" to "atom-prod-",
            "ATOM_FCD_TOKEN_HMAC_V1" to HMAC,
            "ATOM_PII_KEY_V1" to PII_KEY,
            "GOTENBERG_URL" to "http://gotenberg.internal:3000",
        )
        write("ext.out", "ext:ltree::true\next:pg_trgm:1.6:true\next:btree_gist::true\next:postgis::false\nsuper:false\ndbcreate:true\nserver:160004\n")
        write("hist.out", "hist:true\n")
        write("rows.out", "row:0001:true\nrow:0002:true\nrow:0057:true\n")
        for (realm in listOf("atom-internal", "atom-portal")) {
            resp("realms_${realm}_.well-known_openid-configuration", 200,
                "{\"issuer\":\"https://kc.example.test/realms/$realm\",\"jwks_uri\":\"https://kc.example.test/realms/$realm/certs\"}")
        }
        for (b in BUCKETS) {
            resp("atom-prod-$b", 200, null)
        }
        for (b in WORM) {
            resp("atom-prod-${b}_object-lock_", 200,
                "<ObjectLockConfiguration><ObjectLockEnabled>Enabled</ObjectLockEnabled></ObjectLockConfiguration>")
        }
    }

    @Test
    @DisplayName("모두 갖춤 → exit 0 · FAIL 0, 비밀값은 출력 · psql/curl 명령줄에 없고 S3 자격 증명은 curl stdin 으로만")
    fun allGoodPassesWithoutLeakingSecrets() {
        val r = run()
        assertThat(r.exit).`as`(r.out).isEqualTo(0)
        assertThat(r.out).contains("FAIL 0").contains("realm atom-internal issuer 일치")
            .contains("버킷 atom-prod-reports Object Lock Enabled").contains("확장 btree_gist")
            .contains("기동 때 적용할 새 마이그레이션")
        for (s in SECRETS) {
            assertThat(r.out).doesNotContain(s)
            assertThat(read("psql.argv")).doesNotContain(s)
            assertThat(read("curl.argv")).doesNotContain(s)
        }
        assertThat(read("psql.env")).contains("pgpassword-set")
        assertThat(read("curl.stdin")).contains("user = \"$S3_AK:$S3_SK\"")
        assertThat(read("curl.argv")).contains("--aws-sigv4").contains("-K -")
    }

    @Test
    @DisplayName("환경변수: 필수값 없음 · DB 개발 기본 비밀번호 · 짧은 HMAC 키 · http Keycloak · 헤더 인증 · local 저장소 · 짧은 보존 기간 → 각각 FAIL(exit 1)")
    fun envProblemsFail() {
        val cases = listOf(
            mapOf("PG_APP_PASSWORD" to "") to "PG_APP_PASSWORD 가 비어 있다",
            mapOf("PG_APP_PASSWORD" to "atom_app_local") to "CMN-13",
            mapOf("ATOM_FCD_TOKEN_HMAC_V1" to "short") to "FCD-01",
            mapOf("ATOM_FCD_TOKEN_HMAC_V1" to "") to "ATOM_FCD_TOKEN_HMAC_V1 가 비어 있다",
            mapOf("ATOM_PII_KEY_V1" to "") to "ATOM_PII_KEY_V1 가 비어 있다",
            mapOf("ATOM_PII_KEY_V1" to "YXRvbS1kZXYtdGVzdC1vbmx5LXBpaS1rZXktMDAwMSE=") to "BR-HRQ-010",
            mapOf("ATOM_PII_KEY_V1" to "c2hvcnQ=") to "BR-HRQ-010",
            mapOf("KEYCLOAK_URL" to "http://kc.example.test") to "https://",
            mapOf("ATOM_SECURITY_ENABLED" to "false") to "CMN-04",
            mapOf("ATOM_EVIDENCE_STORE" to "local") to "CMN-07",
            mapOf("ATOM_EVIDENCE_S3_RETENTION" to "365d") to "5년",
            mapOf("GOTENBERG_URL" to "") to "GOTENBERG_URL 가 비어 있다",
            mapOf("ATOM_AIP_WORKER_URL" to "http://127.0.0.1:8090", "ATOM_AIP_WORKER_SECRET" to "short") to "AIP-06",
        )
        for ((overrides, expected) in cases) {
            val r = run(overrides = overrides, offline = true)
            assertThat(r.exit).`as`("$overrides\n${r.out}").isEqualTo(1)
            assertThat(r.out).`as`(overrides.toString()).contains("[FAIL]").contains(expected)
            for (s in SECRETS) {
                assertThat(r.out).doesNotContain(s)
            }
        }
    }

    @Test
    @DisplayName("DB 확장: btree_gist 없음 → FAIL, postgis 프로필인데 postgis 미설치 · 권한 없음 → FAIL")
    fun extensionProblemsFail() {
        write("ext.out", "ext:ltree::true\next:pg_trgm::true\next:postgis::false\nsuper:false\ndbcreate:true\nserver:160004\n")
        val r1 = run()
        assertThat(r1.exit).isEqualTo(1)
        assertThat(r1.out).contains("확장 btree_gist 를 이 DB 서버에서 쓸 수 없다")
        write("ext.out", "ext:ltree::true\next:pg_trgm::true\next:btree_gist::true\next:postgis::false\nsuper:false\ndbcreate:true\nserver:160004\n")
        write("hist.out", "hist:false\n")
        val r = run(overrides = mapOf("SPRING_PROFILES_INCLUDE" to "postgis"))
        assertThat(r.exit).isEqualTo(1)
        assertThat(r.out).contains("확장 postgis 미설치이고 앱 계정이 만들 권한이 없다").contains("새 DB")
    }

    @Test
    @DisplayName("마이그레이션: 실패 행 · DB 가 배포본보다 새로움 · postgis 설치 결정 불일치 → FAIL, DB 접속 실패 → FAIL")
    fun migrationProblemsFail() {
        write("rows.out", "row:0001:true\nrow:0004:true\nrow:9999:false\n")
        val r = run()
        assertThat(r.exit).isEqualTo(1)
        assertThat(r.out).contains("실패한 마이그레이션 1건").contains("V9999").contains("배포본 최대")
            .contains("postgis 프로필로 설치됐는데")
        write("rows.out", "row:0001:true\nrow:0002:true\n")
        val r2 = run(overrides = mapOf("SPRING_PROFILES_INCLUDE" to "postgis"))
        assertThat(r2.out).contains("postgis 없이 설치됐는데")
        Files.writeString(dir.resolve("psql.fail"), "")
        val r3 = run()
        assertThat(r3.exit).isEqualTo(1)
        assertThat(r3.out).contains("DB 접속 · 조회 실패").doesNotContain(DB_PW)
    }

    @Test
    @DisplayName("Keycloak: issuer 불일치 · discovery 404 → FAIL")
    fun keycloakProblemsFail() {
        resp("realms_atom-internal_.well-known_openid-configuration", 200,
            "{\"issuer\":\"http://localhost:8180/realms/atom-internal\",\"jwks_uri\":\"x\"}")
        Files.delete(dir.resolve("resp/realms_atom-portal_.well-known_openid-configuration.code"))
        val r = run()
        assertThat(r.exit).isEqualTo(1)
        assertThat(r.out).contains("realm atom-internal issuer 불일치").contains("realm atom-portal discovery HTTP 404")
    }

    @Test
    @DisplayName("S3: 버킷 없음 · WORM 버킷 Object Lock 꺼짐 → FAIL")
    fun s3ProblemsFail() {
        Files.delete(dir.resolve("resp/atom-prod-temp-upload.code"))
        resp("atom-prod-drawings_object-lock_", 200, "<ObjectLockConfiguration/>")
        val r = run()
        assertThat(r.exit).isEqualTo(1)
        assertThat(r.out).contains("버킷 atom-prod-temp-upload 없음").contains("버킷 atom-prod-drawings Object Lock 꺼짐")
            .contains("버킷 atom-prod-reports Object Lock Enabled")
    }

    @Test
    @DisplayName("--offline: 접속 점검은 SKIP 이고 psql · curl 을 부르지 않는다, 모르는 인자는 exit 64")
    fun offlineSkipsNetwork() {
        val r = run(offline = true)
        assertThat(r.exit).`as`(r.out).isEqualTo(0)
        assertThat(r.out).contains("[SKIP] DB 접속 점검").contains("[SKIP] S3 접속 점검").contains("오프라인 점검 통과")
        assertThat(dir.resolve("psql.argv")).doesNotExist()
        assertThat(dir.resolve("curl.argv")).doesNotExist()
        assertThat(run(extraArgs = listOf("--bogus")).exit).isEqualTo(64)
    }

    // ---------------------------------------------------------------------

    private data class Result(val exit: Int, val out: String)

    private fun run(overrides: Map<String, String> = mapOf(), offline: Boolean = false, extraArgs: List<String> = listOf()): Result {
        val envFile = dir.resolve("erp.env")
        val merged = LinkedHashMap(env).apply { putAll(overrides) }
        Files.writeString(envFile, merged.entries.joinToString("\n", postfix = "\n") { (k, v) -> "$k=$v" })
        val cmd = mutableListOf("/bin/sh", DeployLauncherPolicyTest.deploy().resolve("preflight.sh").toString())
        if (offline) {
            cmd += "--offline"
        }
        cmd += extraArgs
        val pb = ProcessBuilder(cmd).redirectErrorStream(true)
        val e = pb.environment()
        e.clear()
        e["PATH"] = "/usr/bin:/bin"
        e["FAKE_DIR"] = dir.toString()
        e["TMPDIR"] = dir.toString()
        e["ATOM_ENV_FILE"] = envFile.toString()
        e["ATOM_ERP_HOME"] = dir.resolve("no-install").toString()   // 배포본 없음 → 저장소 소스의 마이그레이션 목록
        e["ATOM_PREFLIGHT_PSQL"] = dir.resolve("fake-psql").toString()
        e["ATOM_PREFLIGHT_CURL"] = dir.resolve("fake-curl").toString()
        val p = pb.start()
        val out = String(p.inputStream.readAllBytes(), StandardCharsets.UTF_8)
        assertThat(p.waitFor(60, TimeUnit.SECONDS)).isTrue()
        return Result(p.exitValue(), out)
    }

    private fun write(name: String, text: String) {
        Files.writeString(dir.resolve(name), text)
    }

    private fun resp(key: String, code: Int, body: String?) {
        Files.writeString(dir.resolve("resp/$key.code"), code.toString())
        if (body != null) {
            Files.writeString(dir.resolve("resp/$key.body"), body)
        }
    }

    private fun read(name: String): String {
        val p = dir.resolve(name)
        return if (Files.exists(p)) Files.readString(p) else ""
    }

    companion object {
        const val DB_PW = "synthetic-db-pass-7f3a"
        const val S3_AK = "synthetic-ak-91c2"
        const val S3_SK = "synthetic-sk-44d8e0"
        const val HMAC = "synthetic-hmac-key-0123456789abcdef-55aa"
        /** 합성 민감정보 키(base64 32바이트 "synthetic-pii-key-0123456789abcd") */
        const val PII_KEY = "c3ludGhldGljLXBpaS1rZXktMDEyMzQ1Njc4OWFiY2Q="
        val SECRETS: List<String> = listOf(DB_PW, S3_AK, S3_SK, HMAC, PII_KEY)
        val BUCKETS: List<String> = listOf("field-original", "field-derived", "drawings", "reports", "ai-datasets", "temp-upload")
        val WORM: List<String> = listOf("field-original", "drawings", "reports")
    }
}
