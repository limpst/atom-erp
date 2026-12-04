package com.atomeng.erp.fcd.adapter.`in`.event

import com.atomeng.common.events.EventEnvelope
import com.atomeng.common.events.IdempotentListener
import com.atomeng.erp.fcd.api.FcdSubscriptionContracts.CstVoucherSynced
import com.atomeng.erp.fcd.application.EmployeeLifecycleService
import com.atomeng.erp.fcd.application.ExpenseService
import com.atomeng.erp.hrq.api.HrqEvents.EmployeeTerminated
import com.fasterxml.jackson.databind.ObjectMapper
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

/** FCD 구독: hrq.employee.terminated(hrq::api 공개 타입) · cst.voucher.synced(FCD 쪽 계약) — 컨슈머 멱등 */
@Component
class FcdEventListeners(
    private val employees: EmployeeLifecycleService,
    private val expenses: ExpenseService,
    private val om: ObjectMapper,
) {

    @EventListener(condition = "#env.eventType == 'hrq.employee.terminated'")
    @IdempotentListener(consumer = "fcd.employee-terminated")
    fun onEmployeeTerminated(env: EventEnvelope) {
        employees.onTerminated(om.convertValue(env.payload, EmployeeTerminated::class.java))
    }

    @EventListener(condition = "#env.eventType == 'cst.voucher.synced'")
    @IdempotentListener(consumer = "fcd.voucher-synced")
    fun onVoucherSynced(env: EventEnvelope) {
        expenses.onVoucherSynced(om.convertValue(env.payload, CstVoucherSynced::class.java))
    }
}
