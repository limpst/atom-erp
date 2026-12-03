package com.atomeng.erp.hrq.adapter.out.crypto

import com.atomeng.common.core.pii.PiiCipher
import com.atomeng.common.identity.ProductionGuards
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.env.Environment

/**
 * HRQ 민감정보(장애 정도) 암호화 키 (BR-HRQ-010, 설계 03 Step 14 — 2026-12-03).
 * 키는 환경변수 `ATOM_PII_KEY_V{n}`(base64 32바이트) · 활성 버전 `ATOM_PII_ACTIVE_VERSION`(기본 1)로만 받는다.
 * 운영 프로필(prod · production)에서 활성 키가 없거나 개발 키 · 길이 오류면 기동 거부(ProductionGuards 패턴).
 * 개발 · 시험은 키가 없으면 공개된 고정 시험 키([PiiCipher.DEV_TEST_KEY_B64])를 쓴다.
 */
@Configuration(proxyBeanMethods = false)
class HrqPiiCipherConfig {

    @Bean
    fun hrqPiiCipher(env: Environment): PiiCipher = PiiCipher.fromProperties({ env.getProperty(it) }, ProductionGuards.isProd(env))
}
