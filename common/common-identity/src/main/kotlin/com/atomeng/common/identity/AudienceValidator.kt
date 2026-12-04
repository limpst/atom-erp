package com.atomeng.common.identity

import org.springframework.security.oauth2.core.OAuth2Error
import org.springframework.security.oauth2.core.OAuth2TokenValidator
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult
import org.springframework.security.oauth2.jwt.Jwt

/**
 * 토큰 audience 검증 (보안 검토 CMN-06) — JWT `aud` 에 허용 audience 가 하나라도 있어야 한다.
 * Keycloak 은 클라이언트 scope 의 audience 매퍼(deploy/keycloak, `atom-erp-api`)로 넣는다.
 * 다른 클라이언트 · 다른 서비스용으로 발급된 토큰을 이 API 에 재사용하는 것을 막는다.
 */
open class AudienceValidator(allowed: Collection<String>) : OAuth2TokenValidator<Jwt> {

    private val allowed: Set<String> = java.util.Set.copyOf(allowed)

    override fun validate(jwt: Jwt): OAuth2TokenValidatorResult {
        val aud: List<String>? = jwt.audience
        if (aud != null && aud.any { allowed.contains(it) }) {
            return OAuth2TokenValidatorResult.success()
        }
        return OAuth2TokenValidatorResult.failure(INVALID)
    }

    private companion object {
        val INVALID = OAuth2Error("invalid_token", "허용되지 않은 audience", null)
    }
}
