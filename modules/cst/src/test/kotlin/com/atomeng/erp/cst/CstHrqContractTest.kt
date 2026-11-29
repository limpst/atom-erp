package com.atomeng.erp.cst

import com.atomeng.common.events.EventEnvelope
import com.atomeng.common.events.EventNames
import com.atomeng.erp.cst.adapter.`in`.event.ExternalCostListener
import com.atomeng.erp.cst.adapter.`in`.event.HrqTimesheetListener
import com.atomeng.erp.cst.api.CstEvents
import com.atomeng.erp.cst.api.CstSubscriptionContracts.EqpEquipmentReturned
import com.atomeng.erp.cst.api.CstSubscriptionContracts.FcdExpensePosted
import com.atomeng.erp.cst.api.CstSubscriptionContracts.FcdExpenseReversed
import com.atomeng.erp.cst.application.ExternalCostService
import com.atomeng.erp.cst.application.LaborPostingService
import com.atomeng.erp.cst.application.ReconciliationService
import com.atomeng.erp.hrq.api.HrqEvents
import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.SerializationFeature
import com.fasterxml.jackson.databind.json.JsonMapper
import java.math.BigDecimal
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.Comparator
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.eq
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoMoreInteractions
import org.springframework.context.event.EventListener

/**
 * HRQ(생산자) ↔ CST(소비자) 이벤트 계약 테스트 (TC-HRQ-010 전제, TC-CST-13·14 전제).
 * 생산자 레코드(hrq::api HrqEvents)를 outbox 와 같은 방식(ObjectMapper.valueToTree)으로 payload 화한 뒤
 * ① 설계 03/08 B6 의 필수 필드가 모두 있는지 ② CST 리스너가 같은 값으로 역직렬화하는지 ③ 리스너 조건이 정본 이벤트명과 같은지 확인한다.
 * 합성 데이터만 사용.
 */
class CstHrqContractTest {

    @Test
    @DisplayName("계약: hrq.timesheet.confirmed payload 필수 필드(설계 B6) + BigDecimal·LocalDate 형식 + 왕복 동일")
    fun confirmedContract() {
        val e = confirmed()
        val p: JsonNode = OM.valueToTree(e)
        assertThat(fields(p)).contains("employeeId", "date", "postingPeriod", "lines")
        assertThat(fields(p.get("lines").get(0))).contains("entryId", "timesheetKey", "revision", "projectId", "wbsCode",
            "workType", "hours")
        assertThat(p.get("date").asText()).isEqualTo("2026-09-15")
        assertThat(p.get("postingPeriod").asText()).matches("^[0-9]{4}(0[1-9]|1[0-2])\$")
        assertThat(p.get("lines").get(0).get("hours").decimalValue()).isEqualByComparingTo("7.75")
        assertThat(OM.convertValue(p, HrqEvents.TimesheetConfirmed::class.java)).isEqualTo(e)
    }

    @Test
    @DisplayName("계약: hrq.timesheet.corrected 필수 필드(BR-CST-015·BR-HRQ-014) + 멱등키 = timesheetKey:newRevision")
    fun correctedContract() {
        val e = corrected()
        val p: JsonNode = OM.valueToTree(e)
        assertThat(fields(p)).contains("timesheetKey", "previousEntryId", "newEntryId", "previousRevision", "newRevision",
            "employeeId", "workDate", "postingPeriod", "projectId", "wbsCode", "workType", "previousHours", "newHours",
            "deltaHours", "reason", "correctedBy", "adjustment", "idempotencyKey")
        assertThat(LaborPostingService.correctionKey(e)).isEqualTo(p.get("idempotencyKey").asText())
        assertThat(p.get("newHours").decimalValue().subtract(p.get("previousHours").decimalValue()))
            .isEqualByComparingTo(p.get("deltaHours").decimalValue())
        assertThat(OM.convertValue(p, HrqEvents.TimesheetCorrected::class.java)).isEqualTo(e)
    }

    @Test
    @DisplayName("계약: hrq.manday.closed(대사 전용) rows(projectId, employeeId, grade, workType, mandays) 왕복")
    fun mandayClosedContract() {
        val e = closed()
        val p: JsonNode = OM.valueToTree(e)
        assertThat(fields(p)).contains("yearMonth", "totalMandays", "rows")
        assertThat(fields(p.get("rows").get(0))).contains("projectId", "employeeId", "grade", "workType", "mandays")
        assertThat(OM.convertValue(p, HrqEvents.MandayClosed::class.java)).isEqualTo(e)
        val g: JsonNode = OM.valueToTree(HrqEvents.GradeChanged(EMP, "SENIOR", "INTER", LocalDate.of(2026, 9, 16)))
        assertThat(fields(g)).contains("employeeId", "newGrade", "effectiveDate")
    }

    @Test
    @DisplayName("계약: CST 리스너가 HRQ 정본 이벤트명으로만 구독하고, payload 를 생산자 레코드와 같은 값으로 넘긴다")
    fun listenerBindsCanonicalNamesAndPayloads() {
        val expected = java.util.Map.of(
            "onConfirmed", HrqEvents.TimesheetConfirmed.TYPE,
            "onCorrected", HrqEvents.TimesheetCorrected.TYPE,
            "onMandayClosed", HrqEvents.MandayClosed.TYPE)
        for (en in expected.entries) {
            val m = HrqTimesheetListener::class.java.getMethod(en.key, EventEnvelope::class.java)
            assertThat(m.getAnnotation(EventListener::class.java).condition)
                .isEqualTo("#env.eventType == '" + en.value + "'")
        }
        val labor = mock(LaborPostingService::class.java)
        val recon = mock(ReconciliationService::class.java)
        val listener = HrqTimesheetListener(labor, recon, OM)
        listener.onConfirmed(envelope(HrqEvents.TimesheetConfirmed.TYPE, OM.valueToTree(confirmed())))
        verify(labor).onConfirmed(eqK(confirmed()))
        listener.onCorrected(envelope(HrqEvents.TimesheetCorrected.TYPE, OM.valueToTree(corrected())))
        verify(labor).onCorrected(eqK(corrected()))
        val env = envelope(HrqEvents.MandayClosed.TYPE, OM.valueToTree(closed()))
        listener.onMandayClosed(env)
        verify(recon).onMandayClosed(eqK(env.eventId), eqK(closed()))
        // BR-HRQ-013: 월 마감 이벤트는 인건비 전기 경로를 타지 않는다
        verifyNoMoreInteractions(labor)
    }

    @Test
    @DisplayName("계약(스텁): fcd.expense.posted/reversed·eqp.equipment.returned 왕복 + 리스너 바인딩, CST 발행 이벤트명 규칙")
    fun stubContracts() {
        val posted = FcdExpensePosted(UUID.randomUUID(), UUID.randomUUID(), PRJ, "10-FIELD", "LODGING",
            BigDecimal("70000"), BigDecimal("7000"), LocalDate.of(2026, 10, 14), "SYN-CARD-0001", EMP)
        val reversed = FcdExpenseReversed(posted.expenseReportId, posted.lineId, "합성 취소", null)
        val returned = EqpEquipmentReturned(UUID.randomUUID(), UUID.randomUUID(), "EQ-SYN-01", PRJ, 3,
            LocalDate.of(2026, 10, 10))
        val pp: JsonNode = OM.valueToTree(posted)
        assertThat(fields(pp)).contains("expenseReportId", "lineId", "projectId", "wbsCode", "costElement", "amountKrw",
            "vatKrw", "txnDate", "cardTxnKey")
        sameValue(OM.convertValue(pp, FcdExpensePosted::class.java), posted)
        assertThat(OM.convertValue(pp, FcdExpensePosted::class.java).amountKrw!!.setScale(0)).isEqualTo(BigDecimal("70000"))
        assertThat(OM.convertValue(OM.valueToTree<JsonNode>(reversed), FcdExpenseReversed::class.java)).isEqualTo(reversed)
        assertThat(OM.convertValue(OM.valueToTree<JsonNode>(returned), EqpEquipmentReturned::class.java)).isEqualTo(returned)

        val svc = mock(ExternalCostService::class.java)
        val l = ExternalCostListener(svc, OM)
        l.onExpensePosted(envelope(FcdExpensePosted.TYPE, pp))
        val cap = ArgumentCaptor.forClass(FcdExpensePosted::class.java)
        verify(svc).onExpensePosted(captureK(cap, posted))
        sameValue(cap.value, posted)
        l.onEquipmentReturned(envelope(EqpEquipmentReturned.TYPE, OM.valueToTree(returned)))
        verify(svc).onEquipmentReturned(anyK(returned))
        assertThat(ExternalCostListener::class.java.getMethod("onExpenseReversed", EventEnvelope::class.java)
            .getAnnotation(EventListener::class.java).condition).contains(FcdExpenseReversed.TYPE)

        val synced: JsonNode = OM.valueToTree(CstEvents.VoucherSynced(posted.expenseReportId, java.util.List.of(posted.lineId!!),
            "DZ-STUB-202610-0000", "202610", "SYNCED", "POSTED"))
        assertThat(fields(synced)).contains("expenseReportId", "lineIds", "douzoneDocNo", "periodYm", "status")
        for (t in java.util.List.of(CstEvents.VoucherSynced.TYPE, CstEvents.PeriodClosed.TYPE, CstEvents.LedgerCorrected.TYPE,
            FcdExpensePosted.TYPE, FcdExpenseReversed.TYPE, EqpEquipmentReturned.TYPE)) {
            assertThat(EventNames.requireValid(t)).isEqualTo(t)
        }
    }

    companion object {
        /** Spring Boot 기본 ObjectMapper 와 같은 설정(JSR-310, 날짜 문자열, 미지 속성 무시) */
        val OM: ObjectMapper = JsonMapper.builder().findAndAddModules()
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build()

        val EMP: UUID = UUID.fromString("0192f0a1-0000-7000-8000-000000000001")
        val PRJ: UUID = UUID.fromString("0192f0a1-0000-7000-8000-000000000002")
        val KEY: UUID = UUID.fromString("0192f0a1-0000-7000-8000-000000000003")
        val CORRECTOR: UUID = UUID.fromString("0192f0a1-0000-7000-8000-000000000005")

        /** outbox payload(valueToTree)는 BigDecimal 뒤 0을 정규화한다(70000 → 7E+4) — 금액은 값(compareTo)으로 비교 */
        fun <T> sameValue(actual: T, expected: T) {
            assertThat(actual).usingRecursiveComparison()
                .withComparatorForType(Comparator<BigDecimal> { a, b -> a.compareTo(b) }, BigDecimal::class.java)
                .isEqualTo(expected)
        }

        /**
         * Mockito 매처는 null 을 돌려준다 — Kotlin 이 호출 지점에 넣는 null 검사를 피하려고 매처를 등록한 뒤
         * 같은 형의 아무 값(dummy)을 넘긴다. 매처가 등록되면 Mockito 는 넘긴 값 대신 매처로 비교한다(KOTLIN_MIGRATION 규칙 7).
         */
        fun <T> anyK(dummy: T): T {
            any<T>()
            return dummy
        }

        fun <T> eqK(value: T): T {
            eq(value)
            return value
        }

        fun <T> captureK(c: ArgumentCaptor<T>, dummy: T): T {
            c.capture()
            return dummy
        }

        fun fields(n: JsonNode): List<String> {
            val out = ArrayList<String>()
            n.fieldNames().forEachRemaining { out.add(it) }
            return out
        }

        fun envelope(type: String, payload: JsonNode): EventEnvelope =
            EventEnvelope(UUID.randomUUID(), type, 1, OffsetDateTime.now(), "X", UUID.randomUUID(), null, null, payload)

        fun confirmed(): HrqEvents.TimesheetConfirmed =
            HrqEvents.TimesheetConfirmed(EMP, LocalDate.of(2026, 9, 15), "202609", java.util.List.of(
                HrqEvents.TimesheetLine(KEY, KEY, 1, PRJ, "10-FIELD", "FIELD", BigDecimal("7.75"))))

        fun corrected(): HrqEvents.TimesheetCorrected {
            val newId = UUID.fromString("0192f0a1-0000-7000-8000-000000000004")
            return HrqEvents.TimesheetCorrected(KEY, KEY, newId, 1, 2, EMP, LocalDate.of(2026, 9, 15), "202610", PRJ,
                null, "FIELD", BigDecimal("8"), BigDecimal("6"), BigDecimal("-2"), "합성 정정 사유",
                CORRECTOR, true, "$KEY:2")
        }

        fun closed(): HrqEvents.MandayClosed =
            HrqEvents.MandayClosed("202609", BigDecimal("1.75"), java.util.List.of(
                HrqEvents.MandayRow(PRJ, EMP, "SENIOR", "FIELD", BigDecimal("1.75"))))
    }
}
