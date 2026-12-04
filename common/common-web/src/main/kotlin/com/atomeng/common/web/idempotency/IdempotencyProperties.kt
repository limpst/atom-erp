package com.atomeng.common.web.idempotency

import java.time.Duration
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.boot.context.properties.bind.ConstructorBinding

/**
 * 멱등 키 설정 (설계 9.4).
 *
 * @param requiredClients 키가 필수인 OIDC 클라이언트 (기본 field-app → 없으면 428 CORE-428-001)
 * @param retention       보관 기간 (기본 24시간, 이후 배치 삭제·만료 키는 신규 요청으로 취급)
 * @param lockTimeout     처리 중 잠금 유효 시간 (Redis SET NX 30초와 동일 의미)
 * @param purgeEnabled    24시간 경과 행 삭제 배치 활성화
 * @param maxBodyBytes    멱등 키가 붙은 POST 본문을 해시용으로 메모리에 읽는 상한(기본 51MB = multipart 상한).
 *                        넘으면 413 CORE-413-001 (보안 검토 SEC-002: 무제한 readAllBytes → 힙 고갈)
 *
 * Kotlin 전환: Java record 의 compact 생성자(null → 기본값 정규화)는 아래 [ConstructorBinding] 보조 생성자가 맡는다.
 * Java 의 `new IdempotencyProperties(Set, Duration, Duration, Boolean, Long)` 호출 모양은 그 보조 생성자가 그대로 받는다.
 */
@ConfigurationProperties("atom.idempotency")
@JvmRecord
data class IdempotencyProperties(
    val requiredClients: Set<String>,
    val retention: Duration,
    val lockTimeout: Duration,
    val purgeEnabled: Boolean,
    val maxBodyBytes: Long,
) {

    @ConstructorBinding
    constructor(
        requiredClients: Set<String>?,
        retention: Duration?,
        lockTimeout: Duration?,
        purgeEnabled: Boolean?,
        maxBodyBytes: Long?,
    ) : this(
        if (requiredClients == null) java.util.Set.of("field-app") else java.util.Set.copyOf(requiredClients),
        retention ?: Duration.ofHours(24),
        lockTimeout ?: Duration.ofSeconds(30),
        purgeEnabled ?: true,
        if (maxBodyBytes == null || maxBodyBytes <= 0) 51L * 1024 * 1024 else maxBodyBytes,
    )
}
