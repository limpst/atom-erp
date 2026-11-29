package com.atomeng.common.identity

import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.boot.context.properties.bind.ConstructorBinding

/**
 * @param enabled true(기본) = Keycloak OIDC 리소스 서버. false = 개발/테스트용 헤더 인증
 *                (X-Actor-Id, X-Roles, X-Client-Id, X-Client-Org-Id). 운영 프로필에서 false 금지.
 * @param issuers 신뢰 issuer 목록 (atom-internal, atom-portal Realm, 설계 8.1)
 * @param audiences 허용 토큰 audience(보안 검토 CMN-06). OIDC 모드에서 비어 있으면 기동 거부
 *
 * Kotlin 전환: Java record 의 compact 생성자(null → 기본값 정규화)는 [ConstructorBinding] 보조 생성자가 맡는다.
 */
@ConfigurationProperties("atom.security")
@JvmRecord
data class AtomSecurityProperties(val enabled: Boolean, val issuers: List<String>, val audiences: List<String>) {

    @ConstructorBinding
    constructor(enabled: Boolean?, issuers: List<String>?, audiences: List<String>?) : this(
        enabled ?: true,
        if (issuers == null) java.util.List.of() else java.util.List.copyOf(issuers),
        if (audiences == null) java.util.List.of() else java.util.List.copyOf(audiences),
    )
}
