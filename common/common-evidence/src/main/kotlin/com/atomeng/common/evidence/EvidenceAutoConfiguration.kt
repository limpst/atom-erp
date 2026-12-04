package com.atomeng.common.evidence

import java.net.URI
import java.nio.file.Path
import java.time.Clock
import java.time.Duration
import java.util.Locale
import org.springframework.beans.factory.ObjectProvider
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.context.annotation.Bean
import org.springframework.core.env.ConfigurableEnvironment
import org.springframework.core.env.Environment
import org.springframework.core.env.SystemEnvironmentPropertySource

/**
 * ObjectStorage 선택 — `atom.evidence.store`:
 * - `local`(기본 · 개발 · 시험): 로컬 파일시스템(atom.evidence.local-root, WORM 모사)
 * - `s3`(운영 prod 프로필 기본): S3 호환 Object Lock(COMPLIANCE) — [S3ObjectLockStorage]. 엔드포인트 등은
 *   `atom.evidence.s3.*`(환경변수 ATOM_EVIDENCE_S3_ENDPOINT · _REGION 도 됨), **자격 증명은 환경변수에서만**
 *   (ATOM_EVIDENCE_S3_ACCESS_KEY · ATOM_EVIDENCE_S3_SECRET_KEY — 설정 파일 · 속성으로 주면 기동 거부)
 *
 * 보안 검토 CMN-07: 운영 프로필은 s3 만 허용. 로컬 FS 는 `atom.evidence.allow-local-in-prod=true`(위험 인지 재정의)일 때만,
 * 그 경우에도 tmpdir 은 금지([requireDurableRootInProd]).
 */
@AutoConfiguration
class EvidenceAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    fun objectStorage(
        @Value("\${atom.evidence.local-root:\${java.io.tmpdir}/atom-evidence}") root: String,
        clock: ObjectProvider<Clock>, env: Environment,
    ): ObjectStorage {
        val c = clock.getIfAvailable { Clock.systemUTC() }
        val store = env.getProperty("atom.evidence.store", "local").trim().lowercase(Locale.ROOT)
        requireObjectLockStoreInProd(env, store)
        if ("s3" == store) {
            return s3(env, System.getenv(), c)
        }
        if ("local" != store) {
            throw IllegalStateException("atom.evidence.store 는 local 또는 s3: $store")
        }
        requireDurableRootInProd(env, root, System.getProperty("java.io.tmpdir"))
        return LocalFsObjectStorage(Path.of(root), Buckets.WORM, c)
    }

    @Bean
    @ConditionalOnMissingBean
    fun thumbnailer(): Thumbnailer = Thumbnailer()

    companion object {
        internal const val ACCESS_KEY_ENV = "ATOM_EVIDENCE_S3_ACCESS_KEY"
        internal const val SECRET_KEY_ENV = "ATOM_EVIDENCE_S3_SECRET_KEY"

        /** 운영으로 보는 Spring 프로필 (common-identity ProductionGuards 와 같은 목록) */
        internal val PROD_PROFILES: Set<String> = java.util.Set.of("prod", "production")

        /** S3 Object Lock 저장소 — 자격 증명은 OS 환경변수 맵에서만 읽는다(CMN-07) */
        internal fun s3(env: Environment, osEnv: Map<String, String>, clock: Clock): S3ObjectLockStorage {
            for (p in listOf(
                "atom.evidence.s3.access-key", "atom.evidence.s3.secret-key",
                "atom.evidence.s3.accessKey", "atom.evidence.s3.secretKey",
            )) {
                if (configuredOutsideOsEnv(env, p)) {
                    throw IllegalStateException(
                        p + " 를 설정 파일 · 속성으로 줄 수 없습니다 — 환경변수 " +
                            ACCESS_KEY_ENV + " · " + SECRET_KEY_ENV + " 만 사용(CMN-07)",
                    )
                }
            }
            val endpoint = env.getProperty("atom.evidence.s3.endpoint", env.getProperty("ATOM_EVIDENCE_S3_ENDPOINT", ""))
            if (endpoint.isBlank()) {
                throw IllegalStateException("atom.evidence.store=s3 인데 atom.evidence.s3.endpoint(ATOM_EVIDENCE_S3_ENDPOINT)가 없습니다")
            }
            val cfg = S3ObjectLockStorage.Config(
                URI.create(endpoint.trim()),
                env.getProperty("atom.evidence.s3.region", env.getProperty("ATOM_EVIDENCE_S3_REGION", "us-east-1")),
                env.getProperty("atom.evidence.s3.bucket-prefix", ""),
                env.getProperty("atom.evidence.s3.retention", Duration::class.java, Duration.ofDays(3650)),
                env.getProperty("atom.evidence.s3.timeout", Duration::class.java, Duration.ofSeconds(60)),
            )
            val ak = osEnv[ACCESS_KEY_ENV]
            val sk = osEnv[SECRET_KEY_ENV]
            if (ak == null || ak.isBlank() || sk == null || sk.isBlank()) {
                throw IllegalStateException(
                    "S3 Object Lock 저장소 자격 증명 환경변수(" + ACCESS_KEY_ENV + " · " + SECRET_KEY_ENV +
                        ")가 없습니다(CMN-07)",
                )
            }
            return S3ObjectLockStorage(cfg, ak, sk, Buckets.WORM, clock)
        }

        /** OS 환경변수 말고 설정 파일 · 시스템 속성 · 명령줄 등으로 준 속성인지(Spring 의 환경변수 느슨한 매핑은 제외) */
        internal fun configuredOutsideOsEnv(env: Environment, name: String): Boolean {
            if (env is ConfigurableEnvironment) {
                for (ps in env.propertySources) {
                    if (ps is SystemEnvironmentPropertySource || "configurationProperties" == ps.name) {
                        continue
                    }
                    if (ps.containsProperty(name)) {
                        return true
                    }
                }
                return false
            }
            return env.containsProperty(name)
        }

        /**
         * 보안 검토 CMN-07: 운영 프로필은 S3 Object Lock 저장소만. 로컬 FS 는 `atom.evidence.allow-local-in-prod=true`
         * (위험을 인지한 명시 재정의)일 때만 허용.
         */
        internal fun requireObjectLockStoreInProd(env: Environment, store: String) {
            val prod = env.activeProfiles.any { p -> PROD_PROFILES.contains(p.lowercase(Locale.ROOT)) }
            if (prod && "s3" != store &&
                !env.getProperty("atom.evidence.allow-local-in-prod", Boolean::class.javaObjectType, false)
            ) {
                throw IllegalStateException(
                    "운영 프로필의 증거 저장소는 S3 Object Lock(atom.evidence.store=s3)이어야 합니다 — " +
                        "로컬 파일시스템은 atom.evidence.allow-local-in-prod=true 로 위험을 명시 인정할 때만(CMN-07): " + store,
                )
            }
        }

        /**
         * 보안 검토 CMN-07: 운영 프로필에서 증거 · 발행본을 OS 임시 폴더에 두면 정리 작업 · 로컬 사용자가 지우거나 바꿀 수 있다 —
         * atom.evidence.local-root 미설정(기본 tmpdir) 또는 tmpdir 아래 경로면 기동 거부.
         */
        internal fun requireDurableRootInProd(env: Environment, root: String, tmpdir: String?) {
            val prod = env.activeProfiles.any { p -> PROD_PROFILES.contains(p.lowercase(Locale.ROOT)) }
            if (!prod) {
                return
            }
            val configured = env.containsProperty("atom.evidence.local-root") &&
                !env.getProperty("atom.evidence.local-root", "").isBlank()
            val r = Path.of(root).toAbsolutePath().normalize()
            val underTmp = tmpdir != null && !tmpdir.isBlank() &&
                r.startsWith(Path.of(tmpdir).toAbsolutePath().normalize())
            if (!configured || underTmp) {
                throw IllegalStateException(
                    "운영 프로필에서는 증거 저장소를 임시 폴더에 둘 수 없습니다 — " +
                        "atom.evidence.local-root 를 영구 경로로 설정하거나 Object Lock 저장소 어댑터를 등록하세요(CMN-07): " + r,
                )
            }
        }
    }
}
