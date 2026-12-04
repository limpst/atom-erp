package com.atomeng.erp.sal

import com.atomeng.erp.sal.domain.DueLeadPolicy
import com.atomeng.erp.sal.domain.DueLeadPolicy.Decision
import java.time.LocalDate
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/** 점검 주기 기반 자동 영업 판정 (V0062, Notion 설계 차별화 C) — 순수 도메인, 합성 값만 */
internal class DueLeadPolicyTest {

    private val all = DueLeadPolicy.INSPECTION_TYPES.toSet()

    private fun facts(type: String? = "DETAILED", status: String? = "SCHEDULED", allowed: Set<String> = all,
                      existing: Boolean = false, evidence: Boolean = false, won: Boolean = false,
                      open: Boolean = false) = DueLeadPolicy.Facts(type, status, allowed, existing, evidence, won, open)

    @Test
    @DisplayName("판정 순서: 종류 → 같은 키 리드(근거 없으면 보강) → 수주 진행 중 → 진행 중 기회 → 등록")
    fun decisionOrder() {
        assertThat(DueLeadPolicy.decide(facts())).isEqualTo(Decision.CREATE)
        assertThat(DueLeadPolicy.decide(facts(type = "EMERGENCY"))).isEqualTo(Decision.SKIP_TYPE)
        assertThat(DueLeadPolicy.decide(facts(type = null))).isEqualTo(Decision.SKIP_TYPE)
        assertThat(DueLeadPolicy.decide(facts(allowed = setOf("PRECISION_DIAG")))).isEqualTo(Decision.SKIP_TYPE)
        // 같은 키 리드가 있으면 진행 중 기회 · 수주보다 먼저(그 리드 자신이 진행 중 기회이므로)
        assertThat(DueLeadPolicy.decide(facts(existing = true, open = true, won = true))).isEqualTo(Decision.ENRICH)
        assertThat(DueLeadPolicy.decide(facts(existing = true, evidence = true, open = true)))
            .isEqualTo(Decision.SKIP_DUPLICATE)
        assertThat(DueLeadPolicy.decide(facts(status = "CONTRACTED"))).isEqualTo(Decision.SKIP_CONTRACTED)
        assertThat(DueLeadPolicy.decide(facts(won = true, open = true))).isEqualTo(Decision.SKIP_CONTRACTED)
        assertThat(DueLeadPolicy.decide(facts(open = true))).isEqualTo(Decision.SKIP_OPEN)
        assertThat(DueLeadPolicy.decide(facts(status = "APPROACHING_90"))).isEqualTo(Decision.CREATE)
    }

    @Test
    @DisplayName("미리보기 구간 = 오늘 + N개월(1–24), 월 말일 보정 · 남은 일수")
    fun window() {
        val today = LocalDate.of(2026, 8, 31)
        assertThat(DueLeadPolicy.windowEnd(today, 6)).isEqualTo(LocalDate.of(2027, 2, 28))
        assertThat(DueLeadPolicy.windowEnd(today, 1)).isEqualTo(LocalDate.of(2026, 9, 30))
        assertThatThrownBy { DueLeadPolicy.windowEnd(today, 0) }.isInstanceOf(IllegalArgumentException::class.java)
        assertThatThrownBy { DueLeadPolicy.windowEnd(today, 25) }.isInstanceOf(IllegalArgumentException::class.java)
        assertThat(DueLeadPolicy.daysLeft(today, LocalDate.of(2026, 10, 30))).isEqualTo(60L)
    }

    @Test
    @DisplayName("멱등 키 · 용역 종류 매핑 · 재영업/신규 구분")
    fun keysAndMappings() {
        val b = UUID.fromString("00000000-0000-7000-8000-000000000001")
        assertThat(DueLeadPolicy.idempotencyKey(b, "DETAILED", LocalDate.of(2027, 3, 1)))
            .isEqualTo("00000000-0000-7000-8000-000000000001:DETAILED:2027-03-01")
        assertThat(DueLeadPolicy.serviceTypeOf("DETAILED")).isEqualTo("PRECISE_INSP")
        assertThat(DueLeadPolicy.serviceTypeOf("PRECISION_DIAG")).isEqualTo("PRECISE_DIAG")
        assertThat(DueLeadPolicy.serviceTypeOf("REGULAR")).isEqualTo("REGULAR_INSP")
        assertThat(DueLeadPolicy.serviceTypeOf(null)).isEqualTo("INSPECTION")
        assertThat(DueLeadPolicy.relation(0, 0)).isEqualTo("NEW")
        assertThat(DueLeadPolicy.relation(2, 0)).isEqualTo("REPEAT")
        assertThat(DueLeadPolicy.relation(0, 1)).isEqualTo("REPEAT")
    }

    @Test
    @DisplayName("사유 문장: 마지막 점검일 · 등급 · 주기 · 도래일 · 자사 실적, 이력 없으면 사용승인일 기준")
    fun reason() {
        val withHistory = DueLeadPolicy.reason(DueLeadPolicy.Basis("DETAILED", LocalDate.of(2027, 3, 1), 120,
            LocalDate.of(2024, 3, 1), "DETAILED", "B", 36, "SITBEOP", "CLASS2", "SITBEOP-CLASS2-DET-B-v2018",
            "LAST_PERFORMED", 2, 1))
        assertThat(withHistory).isEqualTo("정밀안전점검 도래 2027-03-01 (D-120) — 마지막 점검 2024-03-01(정밀안전점검) · " +
            "안전등급 B · 주기 36개월(SITBEOP CLASS2 SITBEOP-CLASS2-DET-B-v2018) · 자사 수행 2건 · 과거 계약 1건")
        val first = DueLeadPolicy.reason(DueLeadPolicy.Basis("PRECISION_DIAG", LocalDate.of(2027, 1, 5), 30, null,
            null, null, 60, null, null, null, "APPROVAL_DATE", 0, 0))
        assertThat(first).isEqualTo("정밀안전진단 도래 2027-01-05 (D-30) — 점검 이력 없음(사용승인일 기준 최초 도래) · " +
            "안전등급 미정 · 주기 60개월 · 자사 수행 0건 · 과거 계약 0건")
    }

    @Test
    @DisplayName("사유 문장: 주기 규칙 원문 대조 여부(FAC V0075)를 끝에 붙인다 — null 이면 붙이지 않음")
    fun reasonRuleVerified() {
        fun b(v: Boolean?) = DueLeadPolicy.Basis("REGULAR", LocalDate.of(2027, 1, 5), 30, LocalDate.of(2026, 7, 5),
            "REGULAR", "B", 6, "SITBEOP", "CLASS2", "R", "LAST_PERFORMED", 0, 0, v)
        assertThat(DueLeadPolicy.reason(b(true))).endsWith(" · 주기 규칙 법령 원문 대조됨")
        assertThat(DueLeadPolicy.reason(b(false))).endsWith(" · ⚠️ 주기 규칙 확인 필요")
        assertThat(DueLeadPolicy.reason(b(null))).endsWith("과거 계약 0건")
    }
}
