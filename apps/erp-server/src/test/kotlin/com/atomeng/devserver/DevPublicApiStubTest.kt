package com.atomeng.devserver

import com.atomeng.erp.fac.domain.cycle.InspectionCycleEngine
import com.atomeng.erp.fac.domain.cycle.InspectionCycleEngine.BuildingSnapshot
import com.atomeng.erp.fac.domain.cycle.InspectionCycleEngine.CycleRule
import com.atomeng.erp.fac.domain.model.FacTypes.InspectionType
import com.atomeng.erp.fac.domain.model.FacTypes.SitbeopClass
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

/**
 * Android 점검(2026-12-04) 결함 H — dev 시드 고객 포털 점검 일정이 "2005-05-20 · D+7868" 로 보였다.
 * 공공 API 대역의 사용승인일이 고정값(2001-05-20)이라 최초 정밀안전점검 도래(사용승인일 + 4년)가 21년 전이었다.
 * 이제 사용승인일은 기동한 날 기준 상대 날짜 → 도래일이 늘 오늘 + 45일.
 */
internal class DevPublicApiStubTest {

    /** V0075 `SITBEOP-CLASS2-DET-NG-L2026` 과 같은 모양(등급 전 · APPROVAL_DATE + 48개월). 값은 시험용 */
    private val firstDetailed = CycleRule(UUID.randomUUID(), "SITBEOP-CLASS2-DET-NG-L2026", "SITBEOP", "CLASS2", null,
        InspectionType.DETAILED, 48, "APPROVAL_DATE", 48, listOf(InspectionType.REGULAR), LocalDate.parse("2026-08-28"), null,
        "시설물안전법 시행령 별표 3 비고 5")

    @ParameterizedTest(name = "오늘 {0}")
    @ValueSource(strings = ["2026-12-04", "2027-01-15", "2027-12-31", "2028-01-15", "2031-02-28"])
    @DisplayName("합성 사용승인일 → 최초 정밀안전점검 도래 = 오늘 + 45일(D-45), 과거(D+) 가 아니다")
    fun relativeApprovalDate(todayText: String) {
        val today = LocalDate.parse(todayText)
        val approval = DevPublicApiStub.approvalDateFor(today)
        assertThat(approval).isBefore(today)

        val engine = InspectionCycleEngine(InspectionCycleEngine.inMemory(listOf(firstDetailed)))
        val due = engine.compute(BuildingSnapshot(UUID.randomUUID(), SitbeopClass.CLASS2, false, approval, null, emptyMap()), today)
            .single { it.type == InspectionType.DETAILED }
        assertThat(due.trace["dueBasis"]).isEqualTo("APPROVAL_DATE")
        assertThat(due.dueDate).isEqualTo(today.plusDays(DevPublicApiStub.FIRST_DUE_IN_DAYS))
        assertThat(ChronoUnit.DAYS.between(today, due.dueDate)).isEqualTo(45)
    }
}
