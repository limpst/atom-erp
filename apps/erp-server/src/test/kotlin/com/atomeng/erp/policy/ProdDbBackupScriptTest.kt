package com.atomeng.erp.policy

import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.TimeUnit
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.springframework.core.io.ClassPathResource

/**
 * 운영 DB 월 덤프 보관 `deploy/prod/backup/pg-dump-monthly.sh` · 복원 시험 `restore-test.sh` (체크리스트 A-8 ②) —
 * 가짜 pg_dump · pg_restore · psql · age · curl · aws(test resources `policy/backup-fakes/`)로 흐름만 돌린다.
 * 실제 DB · S3 를 부르지 않는다. 비밀값은 합성 값이고 출력 · 명령줄 · 매니페스트에 나오지 않아야 한다.
 */
class ProdDbBackupScriptTest {

    @TempDir
    lateinit var dir: Path

    private lateinit var env: MutableMap<String, String>

    @BeforeEach
    fun setUp() {
        assumeTrue(Files.isExecutable(Path.of("/bin/sh")), "POSIX sh 가 있는 기계에서만(CI = ubuntu)")
        for (f in FAKES) {
            val p = dir.resolve(f)
            ClassPathResource("policy/backup-fakes/$f").inputStream.use { Files.copy(it, p) }
            p.toFile().setExecutable(true)
        }
        Files.createDirectories(dir.resolve("resp"))
        Files.createDirectories(dir.resolve("tmp"))
        Files.createDirectories(dir.resolve("rep"))
        env = linkedMapOf(
            "PG_HOST" to "db.example.test", "PG_PORT" to "5432", "PG_DB" to "atom_erp", "PG_APP_USER" to "atom_app",
            "PG_APP_PASSWORD" to DB_PW,
            "ATOM_BACKUP_S3_ENDPOINT" to "https://s3.example.test", "ATOM_BACKUP_S3_REGION" to "ap-northeast-2",
            "ATOM_BACKUP_S3_BUCKET" to BUCKET, "ATOM_BACKUP_S3_ACCESS_KEY" to S3_AK, "ATOM_BACKUP_S3_SECRET_KEY" to S3_SK,
            "ATOM_BACKUP_AGE_RECIPIENTS" to AGE_PUB,
            "ATOM_BACKUP_NOW" to NOW.toString(),
        )
        write("meta.out", "16.4|0072|12|ok\n")
        write("restore.meta.out", "16.4|0072|12|ok\n")
        write("empty.out", "0\n")
        write("counts.out", "core.audit_log|12\ncore.app_user|3\n")
        lock("<ObjectLockConfiguration><ObjectLockEnabled>Enabled</ObjectLockEnabled><Rule><DefaultRetention>" +
            "<Mode>COMPLIANCE</Mode><Years>5</Years></DefaultRetention></Rule></ObjectLockConfiguration>")
    }

    @Test
    @DisplayName("백업: pg_dump -Fc → age 암호화 → 덤프 · 매니페스트를 COMPLIANCE(5년 + 여유) · Content-MD5 · 덮어쓰기 금지로 올리고, 평문 · 비밀값을 남기지 않는다")
    fun backupUploadsLockedEncryptedDumpWithManifest() {
        val r = backup()
        assertThat(r.exit).`as`(r.out).isEqualTo(0)
        assertThat(r.out).contains("BACKUP OK").contains("Object Lock Enabled").contains("보존 모드 COMPLIANCE 확인")
            .contains("감사 해시 체인 정상")
        // 보관 객체 2개: <prefix><db>/<yyyy>/<mm>/<db>-<stamp>.dump.age · .manifest.json
        assertThat(stored()).containsExactly("${OBJ}.dump.age", "${OBJ}.manifest.json")
        val enc = Files.readAllBytes(dir.resolve("s3/${OBJ}.dump.age"))
        assertThat(String(enc, StandardCharsets.UTF_8)).startsWith("age-encryption.org/v1")   // 암호화본만 올라간다
        assertThat(read("s3/${OBJ}.dump.age.mode")).isEqualTo("COMPLIANCE")
        val headers = read("curl.headers")
        assertThat(headers).contains("x-amz-object-lock-mode: COMPLIANCE")
            .contains("x-amz-object-lock-retain-until-date: $UNTIL").contains("If-None-Match: *")
            .contains("Content-MD5: " + Base64.getEncoder().encodeToString(MessageDigest.getInstance("MD5").digest(enc)))
        // 매니페스트: sha256 · 크기 · 시각 · DB 버전 · Flyway 최신 버전(비밀값 없음)
        val m = read("s3/${OBJ}.manifest.json")
        assertThat(m).contains("\"sha256\": \"${sha256(enc)}\"").contains("\"sizeBytes\": ${enc.size},")
            .contains("\"createdAt\": \"2030-11-30T00:00:00Z\"").contains("\"serverVersion\": \"16.4\"")
            .contains("\"flywayVersion\": \"0072\"").contains("\"pgDumpVersion\": \"pg_dump (PostgreSQL) 16.4\"")
            .contains("\"retainUntil\": \"$UNTIL\"").contains("\"lockMode\": \"COMPLIANCE\"").contains("\"auditRows\": 12,")
        assertThat(read("pg_dump.argv")).contains("-Fc").contains("-Z 6").contains("-d atom_erp")
        assertThat(read("pg_restore.argv")).contains("-l ")
        assertThat(read("pg_dump.env")).contains("pgpassword-set")
        assertThat(read("curl.stdin")).contains("user = \"$S3_AK:$S3_SK\"")
        assertThat(read("curl.argv")).contains("--aws-sigv4 aws:amz:ap-northeast-2:s3").contains("-K -")
        for (s in SECRETS) {
            assertThat(r.out).doesNotContain(s)
            assertThat(m).doesNotContain(s)
            for (f in listOf("curl.argv", "pg_dump.argv", "pg_restore.argv", "psql.argv", "age.argv", "curl.headers")) {
                assertThat(read(f)).`as`(f).doesNotContain(s)
            }
        }
        assertThat(dir.resolve("tmp").listDirectoryEntries()).isEmpty()   // 평문 덤프 · 임시 파일 정리
        assertThat(read("curl.argv")).doesNotContain("DELETE").doesNotContain("-X")   // 지우기 · 다른 메서드 요청 없음
    }

    @Test
    @DisplayName("백업 환경: 버킷 없음 · 보존 5년 미만 · 개인키를 수신자로 둠 · 수신자 없음 · http 저장소 · 키 없음 → FAIL(exit 1), 덤프 · 업로드 없음")
    fun envProblemsFailBeforeDump() {
        val cases = listOf(
            mapOf("ATOM_BACKUP_S3_BUCKET" to "") to "ATOM_BACKUP_S3_BUCKET 이 비어 있다",
            mapOf("ATOM_BACKUP_RETENTION_DAYS" to "365") to "5년",
            mapOf("ATOM_BACKUP_AGE_RECIPIENTS" to "AGE-SECRET-" + "KEY-1SYNTHETICPRIVATE") to "개인키",
            mapOf("ATOM_BACKUP_AGE_RECIPIENTS" to "") to "암호화 없이 올리지 않는다",
            mapOf("ATOM_BACKUP_S3_ENDPOINT" to "http://s3.example.test") to "https://",
            mapOf("ATOM_BACKUP_S3_SECRET_KEY" to "") to "ATOM_BACKUP_S3_SECRET_KEY",
            mapOf("ATOM_BACKUP_ENCRYPT" to "none") to "age 또는 gpg",
        )
        for ((overrides, expected) in cases) {
            val r = backup(overrides)
            assertThat(r.exit).`as`("$overrides\n${r.out}").isEqualTo(1)
            assertThat(r.out).`as`(overrides.toString()).contains("[FAIL]").contains(expected).contains("덤프 · 업로드하지 않았다")
            for (s in SECRETS) {
                assertThat(r.out).doesNotContain(s)
            }
        }
        assertThat(dir.resolve("pg_dump.argv")).doesNotExist()
        assertThat(dir.resolve("s3")).doesNotExist()
    }

    @Test
    @DisplayName("백업: Object Lock 꺼진 버킷 · 조회 실패 → 업로드하지 않고 FAIL, pg_dump 실패 · 업로드 412 · 보존 모드 확인 실패 → FAIL")
    fun storageAndDumpProblemsFail() {
        lock("<ObjectLockConfiguration/>")
        val r1 = backup()
        assertThat(r1.exit).isEqualTo(1)
        assertThat(r1.out).contains("Object Lock 꺼짐")
        assertThat(dir.resolve("pg_dump.argv")).doesNotExist()
        Files.delete(dir.resolve("resp/${BUCKET}_object-lock.code"))
        assertThat(backup().out).contains("Object Lock 설정 조회 실패(HTTP 404)")

        lock("<ObjectLockConfiguration><ObjectLockEnabled>Enabled</ObjectLockEnabled></ObjectLockConfiguration>")
        write("pg_dump.fail", "")
        val r2 = backup()
        assertThat(r2.exit).isEqualTo(1)
        assertThat(r2.out).contains("pg_dump 실패").doesNotContain(DB_PW)
        assertThat(stored()).isEmpty()
        Files.delete(dir.resolve("pg_dump.fail"))

        write("put.code", "412")
        assertThat(backup().out).contains("이미 있다(덮어쓰기 금지, HTTP 412)")
        Files.delete(dir.resolve("put.code"))
        write("head.nomode", "")
        val r3 = backup()
        assertThat(r3.exit).isEqualTo(1)
        assertThat(r3.out).contains("보존 모드가 COMPLIANCE 가 아니다")
    }

    @Test
    @DisplayName("백업: 해시 체인이 끊긴 DB 는 WARN 과 함께 그대로 보관하고 매니페스트에 끊긴 id 를 적는다")
    fun brokenAuditChainIsRecorded() {
        write("meta.out", "16.4|0072|12|42\n")
        val r = backup()
        assertThat(r.exit).`as`(r.out).isEqualTo(0)
        assertThat(r.out).contains("[WARN] 감사 해시 체인이 id 42 에서 끊겼다")
        assertThat(read("s3/${OBJ}.manifest.json")).contains("\"auditChain\": \"42\"")
    }

    @Test
    @DisplayName("백업 --dry-run: 환경 · 버킷 · DB 조회만 하고 pg_dump · 업로드 없음, 모르는 인자는 exit 64")
    fun dryRunDoesNotDumpOrUpload() {
        val r = backup(extraArgs = listOf("--dry-run"))
        assertThat(r.exit).`as`(r.out).isEqualTo(0)
        assertThat(r.out).contains("드라이런 통과")
        assertThat(dir.resolve("pg_dump.argv")).doesNotExist()
        assertThat(read("curl.argv")).doesNotContain(" -T ")
        assertThat(backup(extraArgs = listOf("--bogus")).exit).isEqualTo(64)
    }

    @Test
    @DisplayName("백업 aws CLI 경로: put-object 에 COMPLIANCE · retain-until · if-none-match, 자격 증명은 환경변수로만(인자에 없음)")
    fun awsUploaderPassesCredentialsByEnvOnly() {
        val r = backup(mapOf("ATOM_BACKUP_UPLOADER" to "aws"))
        assertThat(r.exit).`as`(r.out).isEqualTo(0)
        val argv = read("aws.argv")
        assertThat(argv).contains("put-object").contains("--object-lock-mode COMPLIANCE")
            .contains("--object-lock-retain-until-date $UNTIL").contains("--if-none-match *").contains("--content-md5")
        assertThat(read("aws.env")).contains("aws-secret-env-set")
        for (s in SECRETS) {
            assertThat(argv).doesNotContain(s)
            assertThat(r.out).doesNotContain(s)
        }
        assertThat(read("aws-s3/${KEY_DUMP.replace(Regex("[^A-Za-z0-9.-]"), "_")}.mode")).isEqualTo("COMPLIANCE")
    }

    @Test
    @DisplayName("복원 시험: S3 → sha256 확인 → 복호화 → restore_ 임시 DB 에 pg_restore(--no-owner) → Flyway · 해시 체인 · audit 행 수 · 표별 행 수 보고서")
    fun restoreRoundTrip() {
        assertThat(backup().exit).isEqualTo(0)
        val r = restore()
        assertThat(r.exit).`as`(r.out).isEqualTo(0)
        assertThat(r.out).contains("RESTORE TEST PASS").contains("암호화 덤프 크기 · sha256 = 매니페스트")
            .contains("평문 덤프 sha256 = 매니페스트").contains("Flyway 최신 V0072 = 매니페스트")
            .contains("감사 해시 체인 정상").contains("audit_log 12행 ≥ 덤프 직전 12행")
        assertThat(read("pg_restore.argv")).contains("-d restore_20310301").contains("--no-owner").contains("--no-privileges")
            .contains("--exit-on-error")
        val report = dir.resolve("rep").listDirectoryEntries().single()
        assertThat(Files.readString(report)).contains("core.audit_log|12").contains("판정 FAIL 0")
        for (s in SECRETS + listOf(RESTORE_PW, RO_AK, RO_SK)) {
            assertThat(r.out).doesNotContain(s)
            assertThat(read("pg_restore.argv")).doesNotContain(s)
        }
        assertThat(read("curl.stdin")).contains("user = \"$RO_AK:$RO_SK\"")
    }

    @Test
    @DisplayName("복원 시험: 암호화본 변조 · 해시 체인 끊김 · Flyway 불일치 → FAIL, 운영 DB · restore_ 아닌 이름 · 비어 있지 않은 대상 → exit 64")
    fun restoreProblemsFail() {
        assertThat(backup().exit).isEqualTo(0)
        write("restore.meta.out", "16.4|0071|12|7\n")
        val r1 = restore()
        assertThat(r1.exit).isEqualTo(1)
        assertThat(r1.out).contains("감사 해시 체인이 id 7 에서 끊겼다").contains("Flyway 최신 V0071 ≠ 매니페스트 V0072")

        val enc = dir.resolve("s3/${OBJ}.dump.age")
        Files.write(enc, Files.readAllBytes(enc) + byteArrayOf(1))
        Files.deleteIfExists(dir.resolve("pg_restore.argv"))
        val r2 = restore()
        assertThat(r2.exit).isEqualTo(1)
        assertThat(r2.out).contains("크기가 매니페스트와 다르다")
        assertThat(read("pg_restore.argv")).doesNotContain("-d restore_")   // 변조본은 복원하지 않는다

        val r3 = restore(mapOf("RESTORE_PG_DB" to "atom_erp"))
        assertThat(r3.exit).isEqualTo(64)
        assertThat(r3.out).contains("restore_ 로 시작")
        assertThat(restore(mapOf("RESTORE_PG_HOST" to "db.example.test", "PG_DB" to "restore_20310301")).exit).isEqualTo(64)
        write("empty.out", "5\n")
        assertThat(restore().out).contains("비어 있지 않다")
        assertThat(restore(extraArgs = listOf()).exit).isEqualTo(64)
    }

    @Test
    @DisplayName("backup.env.example: 비밀값(PASSWORD · SECRET · ACCESS_KEY)은 비어 있고, 보존 기본 1830일 · age 공개키 방식")
    fun envTemplateHasNoSecrets() {
        val lines = Files.readString(DeployLauncherPolicyTest.deploy().resolve("backup/backup.env.example"))
            .lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        val secret = Regex("^[A-Z0-9_]*(PASSWORD|SECRET|ACCESS_KEY)[A-Z0-9_]*=(.*)$")
        val secrets = lines.mapNotNull { secret.matchEntire(it) }
        assertThat(secrets).hasSizeGreaterThanOrEqualTo(3)
        secrets.forEach { assertThat(it.groupValues[2]).`as`(it.value).isEmpty() }
        assertThat(lines).contains("ATOM_BACKUP_RETENTION_DAYS=1830", "ATOM_BACKUP_ENCRYPT=age")
    }

    // ---------------------------------------------------------------------

    private data class Result(val exit: Int, val out: String)

    private fun backup(overrides: Map<String, String> = mapOf(), extraArgs: List<String> = listOf()): Result =
        run("pg-dump-monthly.sh", LinkedHashMap(env).apply { putAll(overrides) }, extraArgs)

    private fun restore(overrides: Map<String, String> = mapOf(), extraArgs: List<String>? = null): Result {
        Files.writeString(dir.resolve("ident.txt"), "synthetic-identity-file-test-only\n")
        val e = linkedMapOf(
            "PG_HOST" to "db.example.test", "PG_DB" to "atom_erp",
            "RESTORE_PG_HOST" to "restore.example.test", "RESTORE_PG_DB" to "restore_20310301",
            "RESTORE_PG_USER" to "postgres", "RESTORE_PG_PASSWORD" to RESTORE_PW,
            "ATOM_RESTORE_S3_ENDPOINT" to "https://s3.example.test", "ATOM_RESTORE_S3_REGION" to "ap-northeast-2",
            "ATOM_RESTORE_S3_BUCKET" to BUCKET, "ATOM_RESTORE_S3_ACCESS_KEY" to RO_AK, "ATOM_RESTORE_S3_SECRET_KEY" to RO_SK,
            "ATOM_RESTORE_AGE_IDENTITY" to dir.resolve("ident.txt").toString(),
            "ATOM_RESTORE_REPORT_DIR" to dir.resolve("rep").toString(),
        )
        e.putAll(overrides)
        return run("restore-test.sh", e, extraArgs ?: listOf("--key", "$KEY_PREFIX.manifest.json"))
    }

    private fun run(script: String, vars: Map<String, String>, args: List<String>): Result {
        val envFile = dir.resolve("$script.env")
        Files.writeString(envFile, vars.entries.joinToString("\n", postfix = "\n") { (k, v) -> "$k=$v" })
        val cmd = mutableListOf("/bin/sh", DeployLauncherPolicyTest.deploy().resolve("backup/$script").toString())
        cmd += args
        val pb = ProcessBuilder(cmd).redirectErrorStream(true)
        val e = pb.environment()
        e.clear()
        e["PATH"] = "/usr/bin:/bin"
        e["FAKE_DIR"] = dir.toString()
        e["TMPDIR"] = dir.resolve("tmp").toString()
        e["ATOM_ENV_FILE"] = envFile.toString()
        e["ATOM_BACKUP_PG_DUMP"] = dir.resolve("fake-pg_dump").toString()
        e["ATOM_BACKUP_PG_RESTORE"] = dir.resolve("fake-pg_restore").toString()
        e["ATOM_BACKUP_PSQL"] = dir.resolve("fake-psql").toString()
        e["ATOM_BACKUP_AGE"] = dir.resolve("fake-age").toString()
        e["ATOM_BACKUP_CURL"] = dir.resolve("fake-curl").toString()
        e["ATOM_BACKUP_AWS"] = dir.resolve("fake-aws").toString()
        val p = pb.start()
        val out = String(p.inputStream.readAllBytes(), StandardCharsets.UTF_8)
        assertThat(p.waitFor(60, TimeUnit.SECONDS)).isTrue()
        return Result(p.exitValue(), out)
    }

    /** 가짜 S3 에 올라간 객체 이름(보존 모드 기록 파일 제외) */
    private fun stored(): List<String> {
        val s3 = dir.resolve("s3")
        return if (!Files.isDirectory(s3)) listOf()
        else s3.listDirectoryEntries().map { it.name }.filter { !it.endsWith(".mode") }.sorted()
    }

    private fun lock(body: String) {
        Files.writeString(dir.resolve("resp/${BUCKET}_object-lock.code"), "200")
        Files.writeString(dir.resolve("resp/${BUCKET}_object-lock.body"), body)
    }

    private fun write(name: String, text: String) {
        Files.writeString(dir.resolve(name), text)
    }

    private fun read(name: String): String {
        val p = dir.resolve(name)
        return if (Files.exists(p)) Files.readString(p) else ""
    }

    private fun sha256(b: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    companion object {
        const val DB_PW = "synthetic-db-pass-7f3a"
        const val S3_AK = "synthetic-backup-ak-91c2"
        const val S3_SK = "synthetic-backup-sk-44d8e0"
        const val RESTORE_PW = "synthetic-restore-pass-5b1"
        const val RO_AK = "synthetic-restore-ro-ak"
        const val RO_SK = "synthetic-restore-ro-sk-9e"
        /** 합성 age 공개키 모양(실제 키 아님) — 공개키는 비밀이 아니다 */
        const val AGE_PUB = "age1synthetictestrecipientnotarealkey000000000000000000000000"
        const val BUCKET = "atom-prod-db-backup"
        /** 2030-11-30T00:00:00Z — 보존 1830일 → 2035-12-04T00:00:00Z */
        const val NOW = 1922227200L
        const val UNTIL = "2035-12-04T00:00:00Z"
        const val KEY_PREFIX = "pg-dump/atom_erp/2030/11/atom_erp-20301130T000000Z"
        const val KEY_DUMP = "$KEY_PREFIX.dump.age"
        /** 가짜 curl 저장 이름(URL 경로의 / 를 _ 로) */
        const val OBJ = "${BUCKET}_pg-dump_atom_erp_2030_11_atom_erp-20301130T000000Z"
        val SECRETS: List<String> = listOf(DB_PW, S3_AK, S3_SK)
        val FAKES: List<String> = listOf("fake-pg_dump", "fake-pg_restore", "fake-psql", "fake-age", "fake-curl", "fake-aws")
    }
}
