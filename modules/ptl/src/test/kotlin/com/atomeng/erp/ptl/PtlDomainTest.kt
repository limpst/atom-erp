package com.atomeng.erp.ptl

import com.atomeng.erp.ptl.domain.InspectionSeverity
import com.atomeng.erp.ptl.domain.ServiceRequestKind
import java.time.LocalDate
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

/** 09 B7.2 심각도 경계 · 서비스 요청 종류 규칙 */
class PtlDomainTest {

    @ParameterizedTest(name = "D{0} → {1}")
    @CsvSource("-1,OVERDUE", "0,RED", "30,RED", "31,YELLOW", "90,YELLOW", "91,GREEN", "400,GREEN")
    @DisplayName("B7.2: 경과 OVERDUE · D-30 이하 RED · D-90 이하 YELLOW · 그 외 GREEN")
    fun severityBoundaries(days: Int, expected: InspectionSeverity) {
        assertThat(InspectionSeverity.of(TODAY.plusDays(days.toLong()), TODAY)).isEqualTo(expected)
        assertThat(InspectionSeverity.dDay(TODAY.plusDays(days.toLong()), TODAY)).isEqualTo(days.toLong())
    }

    @Test
    @DisplayName("BR-PTL-007: 긴급점검만 사유 필수 · SLA 2시간, 종류별 기본 용역 종류")
    fun serviceRequestKinds() {
        assertThat(ServiceRequestKind.EMERGENCY.requiresReason()).isTrue()
        assertThat(ServiceRequestKind.QUOTE.requiresReason()).isFalse()
        assertThat(ServiceRequestKind.EMERGENCY_SLA_HOURS).isEqualTo(2L)
        assertThat(ServiceRequestKind.QUOTE.defaultServiceType()).isEqualTo("INQUIRY")
    }

    companion object {
        @JvmField
        val TODAY: LocalDate = LocalDate.of(2026, 10, 19)
    }
}
