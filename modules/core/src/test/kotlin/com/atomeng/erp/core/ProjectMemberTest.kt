package com.atomeng.erp.core

import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.core.domain.model.ProjectMember
import java.time.LocalDate
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/** 전체 업무 흐름 시험에서 드러난 연결 누락(투입 지정 API) — 투입 값 검증 단위 시험 */
class ProjectMemberTest {

    @Test
    @DisplayName("역할 4종(RESP · PART · QA · SUPPORT)만, 기간은 양 끝 포함(같은 날 허용) · 역전 거부, RESP 만 PM")
    fun validation() {
        assertThat(ProjectMember(P, E, "RESP", D, D).isResponsible()).isTrue()
        for (r in arrayOf("PART", "QA", "SUPPORT")) {
            assertThat(ProjectMember(P, E, r, D, D.plusDays(1)).isResponsible()).isFalse()
        }
        assertThatThrownBy { ProjectMember(P, E, "PM", D, D) }.isInstanceOf(DomainException::class.java)
            .hasMessageContaining("투입 역할")
        assertThatThrownBy { ProjectMember(P, E, "PART", D, D.minusDays(1)) }.isInstanceOf(DomainException::class.java)
            .hasMessageContaining("종료일")
        assertThatThrownBy { ProjectMember(P, E, "PART", null, D) }.isInstanceOf(DomainException::class.java)
        assertThatThrownBy { ProjectMember(null, E, "PART", D, D) }.isInstanceOf(DomainException::class.java)
        assertThatThrownBy { ProjectMember(P, null, "PART", D, D) }.isInstanceOf(DomainException::class.java)
    }

    companion object {
        val P: UUID = UUID.randomUUID()
        val E: UUID = UUID.randomUUID()
        val D: LocalDate = LocalDate.of(2026, 10, 1)
    }
}
