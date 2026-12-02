package com.atomeng.erp.policy

import com.atomeng.common.evidence.EvidenceAutoConfiguration
import com.atomeng.common.identity.AtomSecurityProperties
import com.atomeng.common.identity.IdentityAutoConfiguration
import com.atomeng.common.identity.ProductionGuards
import com.atomeng.erp.aip.adapter.out.worker.WorkerRequestSigner
import com.atomeng.common.core.pii.PiiCipher
import com.atomeng.erp.eqp.adapter.out.hrq.HrqPilotQualificationAdapter
import com.atomeng.erp.eqp.adapter.out.hrq.StubPilotQualificationAdapter
import com.atomeng.erp.eqp.application.port.PilotQualificationPort
import com.atomeng.erp.hrq.adapter.out.crypto.HrqPiiCipherConfig
import com.atomeng.erp.hrq.api.AssignmentFeasibilityQuery
import com.atomeng.erp.hrq.api.PilotQualificationQuery
import com.atomeng.erp.fcd.application.CardService
import com.atomeng.erp.sal.adapter.out.hrq.HrqAssignmentFeasibilityAdapter
import com.atomeng.erp.sal.adapter.out.hrq.StubAssignmentFeasibilityAdapter
import com.atomeng.erp.sal.application.port.AssignmentFeasibilityPort
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Base64
import java.util.UUID
import java.nio.charset.StandardCharsets
import java.time.Clock
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatCode
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.support.DefaultListableBeanFactory
import org.springframework.boot.Banner
import org.springframework.boot.WebApplicationType
import org.springframework.boot.builder.SpringApplicationBuilder
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.boot.context.properties.source.ConfigurationPropertySources
import org.springframework.context.ConfigurableApplicationContext
import org.springframework.context.annotation.Configuration
import org.springframework.core.env.StandardEnvironment
import org.springframework.core.env.SystemEnvironmentPropertySource
import org.springframework.core.io.support.PathMatchingResourcePatternResolver
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.datasource.SimpleDriverDataSource
import org.springframework.mock.env.MockEnvironment

/**
 * 운영(prod) 가드 묶음 점검 — Kotlin 전환(2026-11-29) 뒤 빠진 점검이 없는지 erp-server 클래스패스에서 다시 확인한다.
 * Java 판(b456945)의 운영 가드 8종: CMN-04 헤더 인증 · CMN-04 배포 표식 · CMN-06 audience · CMN-13 DB 비밀번호 ·
 * CMN-07 Object Lock 저장소 · CMN-07 자격 증명 위치 · EQP-03/SAL-08 HRQ 스텁 · FCD-01 HMAC 키 · AIP-06 워커 비밀.
 * 2026-12-03: 실제 HRQ 어댑터가 있으면 prod 기동 가능(스텁 비활성) · BR-HRQ-010 민감정보 키 가드.
 * 합성 값만 쓴다. 외부 서비스 · DB 를 부르지 않는다.
 */
class ProdProfileGuardsTest {

    @Test
    @DisplayName("자동 구성 등록: IdentityAutoConfiguration · EvidenceAutoConfiguration 이 AutoConfiguration.imports 에 있다(가드 빈이 실제로 만들어지는 경로)")
    fun guardAutoConfigurationsRegistered() {
        val listed = PathMatchingResourcePatternResolver()
            .getResources("classpath*:META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports")
            .flatMap { r -> r.inputStream.use { String(it.readAllBytes(), StandardCharsets.UTF_8) }.lines() }
            .map { it.trim() }
        assertThat(listed).contains(IdentityAutoConfiguration::class.java.name, EvidenceAutoConfiguration::class.java.name)
    }

    @Test
    @DisplayName("CMN-04 · CMN-06 · CMN-13: 가드 빈(atomProductionSecurityGuard)이 배포 표식 · 헤더 인증 · audience · DB 비밀번호를 모두 검사한다")
    fun identityGuardBeanChecksAll() {
        val cfg = IdentityAutoConfiguration()
        val ok = AtomSecurityProperties(true, ISSUERS, listOf("atom-erp-api"))
        // 1) 정상 운영 구성 → 통과
        assertThatCode { cfg.atomProductionSecurityGuard(prod(), ok) }.doesNotThrowAnyException()
        // 2) 배포 표식 + prod 아닌 프로필
        val marker = MockEnvironment().withProperty(ProductionGuards.DEPLOY_ENVIRONMENT_PROPERTY, "prod")
        marker.setActiveProfiles("local-noauth")
        assertThatThrownBy { cfg.atomProductionSecurityGuard(marker, ok) }.hasMessageContaining("CMN-04")
        // 3) prod + 헤더 인증
        assertThatThrownBy { cfg.atomProductionSecurityGuard(prod(), AtomSecurityProperties(false, ISSUERS, listOf())) }
            .hasMessageContaining("CMN-04")
        // 4) OIDC + audience 없음
        assertThatThrownBy { cfg.atomProductionSecurityGuard(prod(), AtomSecurityProperties(true, ISSUERS, listOf())) }
            .hasMessageContaining("CMN-06")
        // 5) prod + DB 비밀번호 빈 값 · 개발 기본값
        assertThatThrownBy { cfg.atomProductionSecurityGuard(prod().withProperty("spring.datasource.password", " "), ok) }
            .hasMessageContaining("CMN-13")
        assertThatThrownBy {
            cfg.atomProductionSecurityGuard(prod().withProperty("spring.datasource.password", ProductionGuards.DEV_DB_PASSWORD), ok)
        }.hasMessageContaining("CMN-13")
    }

    @Test
    @DisplayName("CMN-07: 운영 증거 저장소 — local 거부 · tmpdir 거부 · 설정 파일 자격 증명 거부 · 엔드포인트 없음 거부 · 환경변수 자격 증명 없음 거부")
    fun evidenceStoreGuards() {
        val cfg = EvidenceAutoConfiguration()
        val clock = DefaultListableBeanFactory().getBeanProvider(Clock::class.java)
        val tmpRoot = System.getProperty("java.io.tmpdir") + "/atom-evidence"
        // local(기본) 저장소 + prod → 거부
        assertThatThrownBy { cfg.objectStorage(tmpRoot, clock, prod()) }.hasMessageContaining("CMN-07")
        // allow-local-in-prod 재정의여도 tmpdir 은 거부
        val local = prod().withProperty("atom.evidence.store", "local").withProperty("atom.evidence.allow-local-in-prod", "true")
        assertThatThrownBy { cfg.objectStorage(tmpRoot, clock, local) }.hasMessageContaining("CMN-07")
        // s3: 자격 증명을 속성(설정 파일 경로)으로 주면 거부
        val s3Props = prod().withProperty("atom.evidence.store", "s3")
            .withProperty("atom.evidence.s3.endpoint", "https://s3.example.test")
            .withProperty("atom.evidence.s3.access-key", "synthetic-not-a-key")
        assertThatThrownBy { cfg.objectStorage(tmpRoot, clock, s3Props) }.hasMessageContaining("CMN-07")
        // s3: 엔드포인트 없음 → 거부
        assertThatThrownBy { cfg.objectStorage(tmpRoot, clock, prod().withProperty("atom.evidence.store", "s3")) }
            .hasMessageContaining("ATOM_EVIDENCE_S3_ENDPOINT")
        // s3: OS 환경변수 자격 증명 없음 → 거부(시험 기계에 실제 값이 있으면 건너뜀)
        assumeTrue(System.getenv("ATOM_EVIDENCE_S3_ACCESS_KEY") == null && System.getenv("ATOM_EVIDENCE_S3_SECRET_KEY") == null)
        val s3 = prod().withProperty("atom.evidence.store", "s3").withProperty("atom.evidence.s3.endpoint", "https://s3.example.test")
        assertThatThrownBy { cfg.objectStorage(tmpRoot, clock, s3) }.hasMessageContaining("CMN-07")
    }

    @Test
    @DisplayName("EQP-03 · SAL-08: prod 프로필에서 HRQ 스텁 어댑터 2개는 만들어지지 않는다 — 실제 HRQ 어댑터 전에는 운영 기동 불가(알려진 차단 요인)")
    fun hrqStubsRefuseProd() {
        assertThatThrownBy { StubPilotQualificationAdapter(false, prod()) }.hasMessageContaining("EQP-03")
        assertThatThrownBy { StubAssignmentFeasibilityAdapter(prod()) }.hasMessageContaining("SAL-08")
        val dev = MockEnvironment()
        assertThatCode { StubPilotQualificationAdapter(false, dev) }.doesNotThrowAnyException()
        assertThatCode { StubAssignmentFeasibilityAdapter(dev) }.doesNotThrowAnyException()
    }

    @Test
    @DisplayName("EQP-03 · SAL-08 해소(2026-12-03): prod 에서 실제 HRQ 어댑터 2개가 포트 빈이 되고 스텁은 만들어지지 않아 기동 가능, atom.hrq.ports=stub 이면 여전히 기동 거부")
    fun hrqRealAdaptersAllowProd() {
        val runner = ApplicationContextRunner()
            .withInitializer { it.environment.setActiveProfiles("prod") }
            .withBean(PilotQualificationQuery::class.java, { SYNTHETIC_PILOT })
            .withBean(AssignmentFeasibilityQuery::class.java, { SYNTHETIC_FEASIBILITY })
            .withBean(JdbcTemplate::class.java, { JdbcTemplate(SimpleDriverDataSource()) })   // 연결하지 않는 합성 DataSource
            .withUserConfiguration(
                HrqPilotQualificationAdapter::class.java, StubPilotQualificationAdapter::class.java,
                HrqAssignmentFeasibilityAdapter::class.java, StubAssignmentFeasibilityAdapter::class.java,
            )
        runner.run { ctx ->
            assertThat(ctx).hasNotFailed()
            assertThat(ctx.getBean(PilotQualificationPort::class.java)).isInstanceOf(HrqPilotQualificationAdapter::class.java)
            assertThat(ctx.getBean(AssignmentFeasibilityPort::class.java)).isInstanceOf(HrqAssignmentFeasibilityAdapter::class.java)
            assertThat(ctx).doesNotHaveBean(StubPilotQualificationAdapter::class.java)
            assertThat(ctx).doesNotHaveBean(StubAssignmentFeasibilityAdapter::class.java)
            // 실제 어댑터는 HRQ 판정을 그대로 옮긴다(합성 판정: 무효 + 이유)
            val r = ctx.getBean(PilotQualificationPort::class.java).check(UUID.randomUUID(), BigDecimal("5"), LocalDate.of(2026, 12, 3))
            assertThat(r!!.status).isEqualTo(PilotQualificationPort.Status.INVALID)
            assertThat(r.detail).startsWith("NO_CREDENTIAL")
        }
        runner.withPropertyValues("atom.hrq.ports=stub").run { ctx ->
            assertThat(ctx).hasFailed()
            assertThat(ctx.startupFailure).rootCause().hasMessageContaining("EQP-03")
        }
    }

    @Test
    @DisplayName("BR-HRQ-010: 민감정보 키 — prod 에서 ATOM_PII_KEY_V1 없음 · 개발 키 · 32바이트 아님이면 기동 거부, 운영 키가 있으면 통과, 개발은 고정 시험 키")
    fun piiKeyGuard() {
        val cfg = HrqPiiCipherConfig()
        assertThatThrownBy { cfg.hrqPiiCipher(prod()) }.hasMessageContaining("ATOM_PII_KEY_V1")
        assertThatThrownBy { cfg.hrqPiiCipher(prod().withProperty("atom.pii.key.v1", PiiCipher.DEV_TEST_KEY_B64)) }
            .isInstanceOf(IllegalStateException::class.java)
        assertThatThrownBy { cfg.hrqPiiCipher(prod().withProperty("atom.pii.key.v1", Base64.getEncoder().encodeToString(ByteArray(16)))) }
            .hasMessageContaining("32")
        val key = Base64.getEncoder().encodeToString(ByteArray(32) { (it * 7 + 3).toByte() })   // 합성 키
        assertThat(cfg.hrqPiiCipher(prod().withProperty("atom.pii.key.v1", key)).activeVersion).isEqualTo(1)
        assertThatCode { cfg.hrqPiiCipher(MockEnvironment()) }.doesNotThrowAnyException()
        // 환경변수 이름 연결(ATOM_PII_KEY_V1 → atom.pii.key.v1, ATOM_PII_ACTIVE_VERSION → atom.pii.active-version)
        val env = StandardEnvironment()
        env.propertySources.addFirst(
            SystemEnvironmentPropertySource(
                "systemEnvironment",
                mapOf<String, Any>("ATOM_PII_KEY_V1" to key, "ATOM_PII_KEY_V2" to key, "ATOM_PII_ACTIVE_VERSION" to "2"),
            ),
        )
        ConfigurationPropertySources.attach(env)
        env.setActiveProfiles("prod")
        val rotated = cfg.hrqPiiCipher(env)
        assertThat(rotated.activeVersion).isEqualTo(2)
        assertThat(rotated.versions()).containsExactly(1, 2)
        // preflight 필수 목록 · 양식에 키 이름이 있다
        assertThat(DeployLauncherPolicyTest.read("preflight.sh")).contains("ATOM_PII_KEY_V1")
        assertThat(DeployLauncherPolicyTest.read("erp.env.example")).contains("ATOM_PII_KEY_V1=")
    }

    @Test
    @DisplayName("FCD-01 · AIP-06: 운영(OIDC) 모드의 카드 토큰 HMAC 키와 AIP 워커 공유 비밀은 32바이트 이상")
    fun secretLengthGuards() {
        assertThatThrownBy { CardService.requireUsableKey(CardService.DEV_KEY, true) }.isInstanceOf(IllegalStateException::class.java)
        assertThatThrownBy { CardService.requireUsableKey("x".repeat(31), true) }.isInstanceOf(IllegalStateException::class.java)
        assertThatCode { CardService.requireUsableKey("x".repeat(32), true) }.doesNotThrowAnyException()
        assertThatThrownBy { WorkerRequestSigner(ByteArray(31), Clock.systemUTC()) }.isInstanceOf(IllegalArgumentException::class.java)
        assertThatCode { WorkerRequestSigner(ByteArray(32), Clock.systemUTC()) }.doesNotThrowAnyException()
    }

    @Test
    @DisplayName("환경변수 이름: preflight · erp.env.example 이 쓰는 이름이 Spring 속성으로 실제 연결된다(ATOM_FCD_TOKEN_HMAC_V1 → atom.fcd.token-hmac.v1 등)")
    fun envVarNamesBindToProperties() {
        val env = StandardEnvironment()
        env.propertySources.addFirst(
            SystemEnvironmentPropertySource(
                "systemEnvironment",
                mapOf<String, Any>(
                    "ATOM_FCD_TOKEN_HMAC_V1" to "synthetic-hmac",
                    "ATOM_EVIDENCE_S3_BUCKET_PREFIX" to "atom-prod-",
                    "ATOM_EVIDENCE_S3_RETENTION" to "3650d",
                    "ATOM_EVIDENCE_STORE" to "s3",
                    "ATOM_SECURITY_ENABLED" to "false",
                ),
            ),
        )
        ConfigurationPropertySources.attach(env)
        assertThat(env.getProperty("atom.fcd.token-hmac.v1")).isEqualTo("synthetic-hmac")
        assertThat(env.getProperty("atom.evidence.s3.bucket-prefix")).isEqualTo("atom-prod-")
        assertThat(env.getProperty("atom.evidence.s3.retention")).isEqualTo("3650d")
        assertThat(env.getProperty("atom.evidence.store")).isEqualTo("s3")
        assertThat(env.getProperty("atom.security.enabled")).isEqualTo("false")
    }

    @Test
    @DisplayName("prod 프로필 해석: run-erp.sh 처럼 --spring.profiles.active=prod 로 띄우면 증거 저장소 s3 · DB 비밀번호 기본값 없음, SPRING_PROFILES_INCLUDE=postgis 면 migration-ext 가 붙는다")
    fun prodProfileResolution() {
        // postgis 없이
        resolve(mapOf()).use { ctx ->
            val e = ctx.environment
            assertThat(e.activeProfiles).containsExactly("prod")
            assertThat(e.getProperty("atom.evidence.store")).isEqualTo("s3")
            assertThat(e.getProperty("spring.datasource.password")).isEmpty()
            assertThat(e.getProperty("atom.security.enabled")).isEqualTo("true")
            assertThat(e.getProperty("spring.flyway.locations")).doesNotContain("migration-ext")
            assertThat(e.getProperty("spring.flyway.out-of-order")).isEqualTo("false")
        }
        // 환경변수 SPRING_PROFILES_INCLUDE=postgis(설치 시점 결정) — 명령줄 prod 고정과 함께 켜진다
        resolve(mapOf("SPRING_PROFILES_INCLUDE" to "postgis")).use { ctx ->
            val e = ctx.environment
            assertThat(e.activeProfiles).contains("prod", "postgis")
            assertThat(e.getProperty("spring.flyway.locations")).contains("classpath:db/migration-ext")
            assertThat(e.getProperty("atom.evidence.store")).isEqualTo("s3")
        }
    }

    @Test
    @DisplayName("운영 환경 양식 erp.env.example 과 preflight.sh 필수 목록이 같다 — 운영 기동에 필요한 키가 양식에서 빠지지 않는다")
    fun envTemplateCoversPreflightRequired() {
        val pre = DeployLauncherPolicyTest.read("preflight.sh")
        val m = Regex("(?m)^REQUIRED_VARS=\"([^\"]+)\"").find(pre)
        assertThat(m).`as`("preflight.sh REQUIRED_VARS").isNotNull()
        val required = m!!.groupValues[1].split(' ').filter { it.isNotEmpty() }
        assertThat(required).contains(
            "PG_APP_PASSWORD", "KEYCLOAK_URL", "ATOM_SECURITY_AUDIENCES", "ATOM_EVIDENCE_S3_ENDPOINT",
            "ATOM_EVIDENCE_S3_ACCESS_KEY", "ATOM_EVIDENCE_S3_SECRET_KEY", "ATOM_FCD_TOKEN_HMAC_V1",
        )
        assertThat(required).contains("ATOM_PII_KEY_V1")   // BR-HRQ-010 민감정보 암호화 키(2026-12-03)
        val keys = DeployLauncherPolicyTest.read("erp.env.example").lines()
            .map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") && it.contains('=') }
            .map { it.substringBefore('=') }
        assertThat(keys).containsAll(required)
    }

    private fun resolve(osEnv: Map<String, Any>): ConfigurableApplicationContext {
        // 실제 OS 환경 · 시스템 속성 대신 합성 환경변수만(시험 기계의 SPRING_* 값이 섞이지 않게)
        val env = StandardEnvironment()
        env.propertySources.remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME)
        env.propertySources.remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME)
        env.propertySources.addLast(SystemEnvironmentPropertySource(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, osEnv))
        return SpringApplicationBuilder(Empty::class.java)
            .web(WebApplicationType.NONE)
            .bannerMode(Banner.Mode.OFF)
            .logStartupInfo(false)
            .environment(env)
            .run("--spring.profiles.active=prod")
    }

    /** 빈 없는 설정 — application.yml 프로필 해석만 본다 */
    @Configuration(proxyBeanMethods = false)
    class Empty

    companion object {
        val ISSUERS: List<String> = listOf("https://kc.example.test/realms/atom-internal", "https://kc.example.test/realms/atom-portal")

        /** 합성 HRQ 판정 — 늘 "유효 자격 없음" */
        val SYNTHETIC_PILOT = object : PilotQualificationQuery {
            override fun check(pilotId: UUID?, mtowKg: BigDecimal?, on: LocalDate?) =
                PilotQualificationQuery.PilotCheck(false, "NO_CREDENTIAL", "DRONE_PILOT_3", null, true, "합성")
        }

        val SYNTHETIC_FEASIBILITY = object : AssignmentFeasibilityQuery {
            override fun check(request: AssignmentFeasibilityQuery.Request) =
                AssignmentFeasibilityQuery.Feasibility(true, listOf(), listOf())
        }

        /** 운영 프로필 + 배포 표식 + 합성 DB 비밀번호 */
        fun prod(): MockEnvironment {
            val e = MockEnvironment()
                .withProperty(ProductionGuards.DEPLOY_ENVIRONMENT_PROPERTY, "prod")
                .withProperty("spring.datasource.password", "synthetic-db-password-0001")
            e.setActiveProfiles("prod")
            return e
        }
    }
}
