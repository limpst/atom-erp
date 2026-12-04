package com.atomeng.common.identity

import java.util.Locale
import org.springframework.core.env.Environment

/**
 * 운영 프로필 안전장치 (보안 검토 CMN-04 · CMN-06).
 * - 운영 프로필(prod · production)에서 `atom.security.enabled=false`(헤더 위조 인증)면 기동 거부
 * - OIDC 모드에서 허용 audience(`atom.security.audiences`)가 비어 있으면 기동 거부
 * - CMN-04(배포): 운영 배포 표식 `atom.deploy.environment=prod`(deploy/prod/run-erp.* 가 설정)인데 prod 프로필이
 *   꺼져 있으면 기동 거부 — 배포 환경에서 SPRING_PROFILES_ACTIVE 가 다른 값으로 덮여 운영 가드가 모두 꺼지는 것을 막는다.
 *   표식이 없는 개발 · 시험 기동에는 영향 없음
 * - CMN-13: 운영 프로필에서 DB 비밀번호가 비었거나 개발 기본값([DEV_DB_PASSWORD])이면 기동 거부
 */
object ProductionGuards {

    /** 운영으로 보는 Spring 프로필 */
    @JvmField
    val PROD_PROFILES: Set<String> = java.util.Set.of("prod", "production")

    /** application.yml 의 로컬 개발용 DB 비밀번호 기본값 — 운영에서 금지(CMN-13) */
    const val DEV_DB_PASSWORD = "atom_app_local"

    /** 배포 기동기(deploy/prod/run-erp.sh · .ps1)가 설정하는 운영 배포 표식(환경변수 ATOM_DEPLOY_ENVIRONMENT) */
    const val DEPLOY_ENVIRONMENT_PROPERTY = "atom.deploy.environment"

    @JvmStatic
    fun isProd(env: Environment): Boolean =
        env.activeProfiles.map { it.lowercase(Locale.ROOT) }.any { PROD_PROFILES.contains(it) }

    /** CMN-04(배포 절차): 운영 배포 표식이 있으면 prod 프로필이 켜져 있어야 한다 */
    @JvmStatic
    fun checkDeployment(env: Environment) {
        val marker = env.getProperty(DEPLOY_ENVIRONMENT_PROPERTY, "").trim().lowercase(Locale.ROOT)
        if (PROD_PROFILES.contains(marker) && !isProd(env)) {
            throw IllegalStateException(
                "운영 배포(" + DEPLOY_ENVIRONMENT_PROPERTY + "=" + marker +
                    ")인데 prod 프로필이 꺼져 있습니다 — SPRING_PROFILES_ACTIVE=prod 로 기동하세요(deploy/prod/run-erp.*, CMN-04). 현재: " +
                    env.activeProfiles.joinToString(","),
            )
        }
    }

    /** CMN-13: 운영 프로필 + DB 비밀번호 미설정 · 개발 기본값이면 기동 거부 */
    @JvmStatic
    fun checkDatasource(env: Environment) {
        if (!isProd(env)) {
            return
        }
        val pw: String? = try {
            env.getProperty("spring.datasource.password")
        } catch (unresolved: IllegalArgumentException) { // ${PG_APP_PASSWORD} 자리표시자 미해결
            null
        }
        if (pw == null || pw.isBlank() || DEV_DB_PASSWORD == pw.trim()) {
            throw IllegalStateException("운영 프로필에서는 DB 비밀번호(PG_APP_PASSWORD)를 반드시 설정해야 하고 개발 기본값은 쓸 수 없습니다(CMN-13)")
        }
    }

    @JvmStatic
    fun check(env: Environment, props: AtomSecurityProperties) {
        if (isProd(env) && !props.enabled) {
            throw IllegalStateException(
                "운영 프로필(" + env.activeProfiles.joinToString(",") +
                    ")에서 atom.security.enabled=false(헤더 인증 스텁)는 허용되지 않습니다(CMN-04)",
            )
        }
        if (props.enabled && props.audiences.isEmpty()) {
            throw IllegalStateException("atom.security.audiences(허용 토큰 audience)가 비어 있습니다(CMN-06)")
        }
    }
}
