package com.atomeng.erp.fld.application

import com.atomeng.common.identity.ProductionGuards
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.core.env.Environment
import org.springframework.stereotype.Component

/**
 * 구역 잠금 승계 검사 설정 `atom.fld.lineage.lock-requires-carry`(기본 true, 사용자 결정 2026-12-04).
 * - true: 회차 마지막 구역 잠금은 직전 회차 결함 · 오래된 미해결 결함의 승계 상태가 모두 있어야 된다(없으면 422 FLD-422-005).
 * - false: 잠금은 통과한다. 응답 `warnings` 에 미지정 목록을 싣고 감사 로그(core.audit_log, FLD · ZoneLockLineageCarryBypass)를 남긴다.
 *
 * 05 FSD BR-FLD-005 는 이전 결함이 5종 중 하나를 "반드시" 가진다고 쓴다. false 는 그 규칙을 잠금 시점에 강제하지 않는 운영 예외다.
 * 운영 프로필(prod · production)에서 false 면 기동 때 경고 로그를 남긴다(기동 거부는 아님 — 사용자 결정).
 */
@Component
class FldLineageLockPolicy(
    @Value("\${atom.fld.lineage.lock-requires-carry:true}") private val lockRequiresCarry: Boolean,
    env: Environment,
) {

    init {
        val warning = startupWarning(lockRequiresCarry, ProductionGuards.isProd(env))
        if (warning != null) {
            LOG.warn(warning)
        }
    }

    /** true 면 승계 미지정이 잠금을 막는다 */
    fun lockRequiresCarry(): Boolean = lockRequiresCarry

    companion object {
        private val LOG = LoggerFactory.getLogger(FldLineageLockPolicy::class.java)

        /** 설정 키 */
        const val PROPERTY = "atom.fld.lineage.lock-requires-carry"

        /** 운영 프로필에서 검사를 끈 경우의 기동 경고 문구(아니면 null) */
        @JvmStatic
        fun startupWarning(lockRequiresCarry: Boolean, prod: Boolean): String? =
            if (lockRequiresCarry || !prod) null
            else "$PROPERTY=false — 운영 프로필에서 구역 잠금 승계 검사(TC-FLD-011 · BR-FLD-005 \"반드시\")가 꺼져 있습니다. " +
                "승계 미지정 결함이 있어도 회차가 닫히고 감사 로그에만 남습니다"
    }
}
