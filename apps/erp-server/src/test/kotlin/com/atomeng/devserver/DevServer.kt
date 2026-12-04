package com.atomeng.devserver

import com.atomeng.common.testing.EmbeddedPg
import com.atomeng.erp.ErpServerApplication
import java.nio.file.Files
import java.nio.file.Path
import java.util.HashMap
import java.util.UUID
import org.springframework.boot.SpringApplication

/**
 * 로컬 개발 · 웹 E2E 용 백엔드 — 내장 PostgreSQL 16(zonky, Docker 불필요) + local-noauth(헤더 인증) + 합성 시드.
 *
 * 실행: `./gradlew :apps:erp-server:devServer` (기본 127.0.0.1:8081). 운영 금지 — 테스트 소스셋에만 있고
 * 패키지가 com.atomeng.erp 밖이라 통합 테스트 컴포넌트 스캔에도 잡히지 않는다. DB 는 실행마다 새로 만든다.
 *
 * 환경변수: ATOM_DEV_PORT(기본 8081) · ATOM_DEV_SEED(기본 true) · ATOM_DEV_WIREMOCK(기본 true — 공공 API 대역
 * [DevPublicApiStub]. false 면 공공 API 미설정 → 등록 마법사는 수기 입력 모드).
 *
 * ATOM_DEV_AUTH=oidc (2026-12-04 Android OIDC 실기 점검): local-noauth 대신 Keycloak 을 issuer 로 쓰는 OIDC 리소스 서버
 * (`atom.security.enabled=true`, JWT 서명 · 만료 · iss · aud 검사)로 띄운다. issuer 는 ATOM_DEV_OIDC_ISSUERS(쉼표, 기본
 * `http://localhost:8180/realms/atom-internal,http://localhost:8180/realms/atom-portal`). 합성 시드는 [DevSeedAuth] 의
 * 기동마다 새 키로만 헤더 인증을 쓴다. 절차: deploy/keycloak/README.md "dev Keycloak 으로 Android OIDC 점검".
 */
class DevServer private constructor() {

    companion object {

        @JvmStatic
        fun main(args: Array<String>) {
            val port = System.getenv().getOrDefault("ATOM_DEV_PORT", "8081").toInt()
            val seed = !"false".equals(System.getenv().getOrDefault("ATOM_DEV_SEED", "true"), ignoreCase = true)
            val dbUrl = EmbeddedPg.newDatabaseUrl("erp_dev")
            val evidence = Path.of("build", "dev-evidence").toAbsolutePath()
            Files.createDirectories(evidence)

            val oidc = "oidc".equals(System.getenv().getOrDefault("ATOM_DEV_AUTH", "noauth"), ignoreCase = true)
            val props: MutableMap<String, Any> = HashMap()
            if (oidc) {
                props["atom.security.enabled"] = "true"
                props["atom.security.issuers"] = System.getenv().getOrDefault("ATOM_DEV_OIDC_ISSUERS",
                    "http://localhost:8180/realms/atom-internal,http://localhost:8180/realms/atom-portal")
                // FCD 카드 토큰 HMAC: OIDC(운영 모드)에서는 개발용 기본 키를 거부한다(CardService) — 기동마다 새 임의 키(dev 전용, 저장 안 함)
                props["atom.fcd.token-hmac.v1"] = UUID.randomUUID().toString() + UUID.randomUUID()
                DevSeedAuth.enable()
            } else {
                props["spring.profiles.active"] = "local-noauth"
            }
            props["server.address"] = "127.0.0.1"
            props["server.port"] = port
            props["spring.datasource.url"] = dbUrl
            props["spring.datasource.username"] = EmbeddedPg.user()
            props["spring.datasource.password"] = EmbeddedPg.password()
            props["atom.evidence.local-root"] = evidence.toString()
            props["atom.sal.collect.enabled"] = "false"
            // 실제 공공 API 는 호출하지 않는다. 기본은 로컬 WireMock 대역(합성 응답, "합성로 1234" 형식 주소만 응답),
            // ATOM_DEV_WIREMOCK=false 면 닿지 않는 주소 + 키 없음 → 수기 입력 경로
            val wiremock = !"false".equals(System.getenv().getOrDefault("ATOM_DEV_WIREMOCK", "true"), ignoreCase = true)
            if (wiremock) {
                val stub = DevPublicApiStub.start()
                props["atom.fac.external.juso.base-url"] = "$stub/juso"
                props["atom.fac.external.juso.confm-key"] = "synthetic-dev-key"
                props["atom.fac.external.building-register.base-url"] = "$stub/hub"
                props["atom.fac.external.building-register.service-key"] = "synthetic-dev-key"
                DevSeedRound4.configureG2bStub(props)   // 나라장터 입찰공고 대역(합성 공고 5건)
            } else {
                props["atom.fac.external.juso.base-url"] = "http://127.0.0.1:9/juso"
                props["atom.fac.external.building-register.base-url"] = "http://127.0.0.1:9/hub"
            }

            // 시스템 속성은 application.yml 보다 우선한다(기본 속성은 yml 에 덮인다)
            props.forEach { (k, value) -> System.setProperty(k, value.toString()) }
            // AIP 워커 대역(평소 DISABLED, 시드 동안만 켬 — DevAipWorker)
            val app = if (oidc) {
                SpringApplication(ErpServerApplication::class.java, DevAipWorker.Config::class.java, DevSeedAuth.Config::class.java)
            } else {
                SpringApplication(ErpServerApplication::class.java, DevAipWorker.Config::class.java)
            }
            val ctx = app.run(*args)

            if (seed) {
                try {
                    DevSeed("http://127.0.0.1:$port", evidence)
                        .run()
                } catch (e: Exception) {
                    System.err.println("[dev-seed] 실패: $e")
                    e.printStackTrace()
                }
                try {
                    DevSeedWorkplace(ctx).run()   // 표준사업장 지표 합성 장애 정보 · 월 임금(2026-12-03)
                } catch (e: Exception) {
                    System.err.println("[dev-seed] 표준사업장 시드 실패: $e")
                }
                try {
                    DevSeedHrqInput(ctx).run()   // 장애 정보 · 월 임금 입력 화면 이력 예시(2026-12-03 묶음 Q)
                } catch (e: Exception) {
                    System.err.println("[dev-seed] 입력 화면 시드 실패: $e")
                }
            }
            // ATOM_DEV_AIP_ONLINE=true: 시드 뒤에도 AIP 워커 대역(합성 응답)을 켜 둔다 — Flutter "AI 균열 검토" 화면 연습용
            if ("true".equals(System.getenv().getOrDefault("ATOM_DEV_AIP_ONLINE", "false"), ignoreCase = true)) {
                DevAipWorker.online = true
            }
            println("[dev-server] READY http://127.0.0.1:$port (" +
                (if (oidc) "OIDC issuers=" + System.getProperty("atom.security.issuers") else "local-noauth") +
                ", embedded PostgreSQL)")
        }
    }
}
