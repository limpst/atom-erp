package com.atomeng.erp.fld

import com.atomeng.erp.fld.application.FldLineageLockPolicy
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.mock.env.MockEnvironment

/** 구역 잠금 승계 검사 설정(atom.fld.lineage.lock-requires-carry, 사용자 결정 2026-12-04) — 기본 켜짐 · 운영에서 끄면 기동 경고(거부 아님) */
class FldLineageLockPolicyTest {

    @Test
    @DisplayName("기동 경고: 운영 프로필 + false 만 경고(BR-FLD-005 \"반드시\" 문구), 켜짐 · 개발 프로필은 없음 · 기동 거부 아님")
    fun startupWarning() {
        assertThat(FldLineageLockPolicy.startupWarning(true, true)).isNull()
        assertThat(FldLineageLockPolicy.startupWarning(true, false)).isNull()
        assertThat(FldLineageLockPolicy.startupWarning(false, false)).isNull()
        assertThat(FldLineageLockPolicy.startupWarning(false, true))
            .contains("atom.fld.lineage.lock-requires-carry=false", "BR-FLD-005", "반드시")

        val prod = MockEnvironment()
        prod.setActiveProfiles("prod")
        // 운영 프로필에서 false 여도 만들어진다(경고만)
        assertThat(FldLineageLockPolicy(false, prod).lockRequiresCarry()).isFalse()
        assertThat(FldLineageLockPolicy(true, MockEnvironment()).lockRequiresCarry()).isTrue()
    }
}
