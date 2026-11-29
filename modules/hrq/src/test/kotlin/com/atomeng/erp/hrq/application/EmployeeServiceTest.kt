package com.atomeng.erp.hrq.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.erp.core.api.EmployeeDirectoryApi
import com.atomeng.erp.hrq.adapter.out.persistence.HrqJdbc
import com.atomeng.erp.hrq.adapter.out.persistence.HrqJdbc.EmployeeRow
import java.time.LocalDate
import java.util.Optional
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers
import org.mockito.Mockito.inOrder
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`

/**
 * 전체 업무 흐름 시험에서 드러난 연결 누락 회귀 — HRQ 수동 등록이 core 직원 대장 행을 먼저 보장해야 한다
 * (예전: core.employee 를 만들 공개 경로가 없어 hrq.employee FK 위반으로 HTTP 등록 불가).
 */
class EmployeeServiceTest {

    @Test
    @DisplayName("register: core::api EmployeeDirectoryApi.ensureEmployee(id · 사번 · 이름 · 입사일) → hrq.employee INSERT 순서")
    fun registerEnsuresCoreEmployeeFirst() {
        val jdbc = mock(HrqJdbc::class.java)
        val directory = mock(EmployeeDirectoryApi::class.java)
        val actor = mock(CurrentActor::class.java)
        val admin = UUID.randomUUID()
        `when`(actor.actorIdOrSystem()).thenReturn(admin)
        val id = UUID.randomUUID()
        val hired = LocalDate.of(2020, 1, 1)
        `when`(jdbc.employee(id)).thenReturn(
            Optional.of(EmployeeRow(id, "G-1", "합성기술자", "ARCH", "FULLTIME", "ACTIVE", false, hired, null, null, 0)),
        )
        val service = EmployeeService(jdbc, mock(OutboxPublisher::class.java), mock(AuditLog::class.java), actor, directory)

        val row = service.register(
            EmployeeService.Register(id, "G-1", "합성기술자", "ARCH", "FULLTIME", false, hired, "INTER", hired),
        )

        assertThat(row.id).isEqualTo(id)
        val rec = ArgumentCaptor.forClass(EmployeeDirectoryApi.EmployeeRecord::class.java)
        val order = inOrder(directory, jdbc)
        order.verify(directory).ensureEmployee(captureK(rec, EmployeeDirectoryApi.EmployeeRecord(null, null, null, null)))
        order.verify(jdbc).insertEmployee(
            anyK(EmployeeRow::class.java, EmployeeRow(id, "", "", "", "", "", false, hired, null, null, 0)),
            eqK(admin),
        )
        order.verify(jdbc).insertGrade(id, "INTER", hired, null, admin)
        assertThat(rec.value).isEqualTo(EmployeeDirectoryApi.EmployeeRecord(id, "G-1", "합성기술자", hired))
    }

    private companion object {
        // Mockito 매처는 null 을 돌려준다 — Kotlin non-null 인자 자리에서 NPE 가 나지 않게 매처만 등록하고
        // 자리값(placeholder, 비교에 쓰이지 않음)을 돌려준다
        fun <T> anyK(type: Class<T>, placeholder: T): T {
            ArgumentMatchers.any(type)
            return placeholder
        }

        fun <T> eqK(value: T): T {
            ArgumentMatchers.eq(value)
            return value
        }

        fun <T> captureK(captor: ArgumentCaptor<T>, placeholder: T): T {
            captor.capture()
            return placeholder
        }
    }
}
