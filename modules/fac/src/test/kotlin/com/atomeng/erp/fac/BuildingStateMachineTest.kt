package com.atomeng.erp.fac

import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.fac.domain.model.Building
import com.atomeng.erp.fac.domain.model.FacTypes.BuildingStatus
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/** 02-IMPL Step 2 BuildingStateMachineTest — 설계 A6.1 */
internal class BuildingStateMachineTest {

    @Test
    @DisplayName("A6.1 정상 경로: DRAFT → VERIFIED → CLASSIFIED → ACTIVE → DEMOLISHED")
    fun happyPath() {
        val b = draft()
        b.verify()
        b.classify()
        b.activate()
        b.classify() // ACTIVE 재분류는 상태 유지
        assertThat(b.status).isEqualTo(BuildingStatus.ACTIVE)
        b.markDemolished()
        assertThat(b.status).isEqualTo(BuildingStatus.DEMOLISHED)
    }

    @Test
    @DisplayName("A6.1 금지 전이 → FAC-409-002")
    fun illegalTransitions() {
        val b = draft()
        assertThatThrownBy { b.activate() }.isInstanceOf(DomainException::class.java).extracting("code")
            .isEqualTo("FAC-409-002")
        assertThatThrownBy { b.markDemolished() }.isInstanceOf(DomainException::class.java)
        b.verify()
        assertThatThrownBy { b.verify() }.isInstanceOf(DomainException::class.java)
        b.markMerged(UUID.randomUUID())
        assertThatThrownBy { b.markMerged(UUID.randomUUID()) }.isInstanceOf(DomainException::class.java)
        assertThatThrownBy { b.classify() }.isInstanceOf(DomainException::class.java)
        assertThatThrownBy {
            b.change(Building.Spec("x", null, null, null, null, null, null, null, null,
                null, null, null))
        }.isInstanceOf(DomainException::class.java)
    }

    companion object {
        @JvmStatic
        fun draft(): Building =
            Building.register(UUID.randomUUID(), Building.Spec("합성 동", "", null, null, null, null, null,
                null, null, null, null, null))
    }
}
