package com.atomeng.erp.policy

import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.yaml.snakeyaml.Yaml

/**
 * 운영판 Render Blueprint 초안 `deploy/render/render.prod.yaml` · `Dockerfile.prod` · `start.prod.sh` 정책 —
 * 비밀값은 저장소에 값이 없고(sync: false 또는 fromDatabase), 운영 서버는 preflight → run-erp.sh(prod 고정)로만 뜬다.
 * 데모 render.yaml 은 그대로 데모다.
 */
class RenderProdBlueprintTest {

    @Test
    @DisplayName("비밀값(PASSWORD · SECRET · KEY · HMAC · TOKEN)은 value 없이 sync: false 또는 fromDatabase · fromService 로만")
    fun secretsAreNeverInlined() {
        val services = blueprint()["services"] as List<*>
        val envVars = services.flatMap { s -> ((s as Map<*, *>)["envVars"] as List<*>?).orEmpty() }.map { it as Map<*, *> }
        assertThat(envVars).isNotEmpty()
        val secretKey = Regex(".*(PASSWORD|SECRET|ACCESS_KEY|SERVICE_KEY|HMAC|TOKEN).*")
        val secrets = envVars.filter { secretKey.matches(it["key"].toString()) }
        assertThat(secrets.map { it["key"].toString() }).contains(
            "PG_APP_PASSWORD", "ATOM_EVIDENCE_S3_ACCESS_KEY", "ATOM_EVIDENCE_S3_SECRET_KEY", "ATOM_FCD_TOKEN_HMAC_V1",
            "ATOM_AIP_WORKER_SECRET", "G2B_SERVICE_KEY", "KC_BOOTSTRAP_ADMIN_PASSWORD", "KC_DB_PASSWORD",
        )
        for (v in secrets) {
            assertThat(v.containsKey("value")).`as`(v.toString()).isFalse()
            assertThat(v["sync"] == false || v.containsKey("fromDatabase") || v.containsKey("fromService"))
                .`as`(v.toString()).isTrue()
        }
        // 어떤 서비스도 프로필 · 보안 스위치를 환경변수로 바꾸지 않는다(CMN-04)
        assertThat(envVars.map { it["key"].toString() }).doesNotContain(
            "SPRING_PROFILES_ACTIVE", "ATOM_SECURITY_ENABLED", "ATOM_EVIDENCE_STORE", "ATOM_EVIDENCE_ALLOW_LOCAL_IN_PROD",
        )
    }

    @Test
    @DisplayName("ERP web 서비스: Dockerfile.prod · 수동 배포 · actuator health, DB 는 Render Postgres 16 · 외부 접속 차단")
    fun erpServiceShape() {
        val bp = blueprint()
        val erp = (bp["services"] as List<*>).map { it as Map<*, *> }.single { it["name"] == "atom-erp" }
        assertThat(erp["type"]).isEqualTo("web")
        assertThat(erp["runtime"]).isEqualTo("docker")
        assertThat(erp["dockerfilePath"]).isEqualTo("./deploy/render/Dockerfile.prod")
        assertThat(erp["autoDeploy"]).isEqualTo(false)
        assertThat(erp["healthCheckPath"]).isEqualTo("/actuator/health")
        val dbs = (bp["databases"] as List<*>).map { it as Map<*, *> }
        val erpDb = dbs.single { it["name"] == "atom-erp-db" }
        assertThat(erpDb["postgresMajorVersion"].toString()).isEqualTo("16")
        assertThat(erpDb["ipAllowList"] as List<*>).isEmpty()
    }

    @Test
    @DisplayName("Dockerfile.prod · start.prod.sh: 시험 소스셋(DevServer) · basic auth 없음, preflight 뒤 run-erp.sh 로 기동, Flutter web 은 OIDC 모드")
    fun prodImageStartsThroughPreflightAndLauncher() {
        val df = read("deploy/render/Dockerfile.prod")
        assertThat(df).contains(":apps:erp-server:installDist").contains("ERP_AUTH_MODE=oidc")
            .contains("CMD [\"/app/start.prod.sh\"]").contains("USER app")
            .doesNotContain("DevServer").doesNotContain("demoDist").doesNotContain("caddy")
        val start = read("deploy/render/start.prod.sh")
        val pre = start.indexOf("/app/deploy/prod/preflight.sh")
        val launch = start.indexOf("exec /app/deploy/prod/run-erp.sh")
        assertThat(pre).isGreaterThan(0)
        assertThat(launch).isGreaterThan(pre)
        assertThat(start).contains("set -eu").doesNotContain("spring.profiles").doesNotContain("SPRING_PROFILES_ACTIVE")
        // 데모 Blueprint 는 그대로 데모
        val demo = read("render.yaml")
        assertThat(demo).contains("name: atom-erp-demo").contains("./deploy/render/Dockerfile\n")
    }

    private fun blueprint(): Map<*, *> = Yaml().load<Map<*, *>>(read("deploy/render/render.prod.yaml"))

    private fun read(rel: String): String = Files.readString(root().resolve(rel), StandardCharsets.UTF_8)

    private fun root(): Path = DeployLauncherPolicyTest.deploy().parent.parent
}
