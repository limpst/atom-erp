package com.atomeng.erp.hrq.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.erp.hrq.adapter.out.persistence.HrqJdbc
import com.atomeng.erp.hrq.adapter.out.persistence.HrqJdbc.CredentialRow
import com.atomeng.erp.hrq.api.HrqEvents
import java.time.Clock
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/** 자격 등록·승인·만료 스캔 (03-IMPL Step 4·5, FR-HRQ-004·006, BR-HRQ-005, A6.1, TC-HRQ-006) */
@Service
class CredentialService(
    private val jdbc: HrqJdbc,
    private val outbox: OutboxPublisher,
    private val audit: AuditLog,
    private val actor: CurrentActor,
    private val clock: Clock,
    @Value("\${atom.hrq.expiry.thresholds:90,60,30,7}") thresholds: List<Int>,
) {

    @JvmRecord
    data class ScanResult(val notified: Int, val expiring: Int, val expired: Int)

    private val thresholds: List<Int> = thresholds.sorted() // 7, 30, 60, 90

    @Transactional
    fun register(empId: UUID, typeCode: String, certNo: String?, acquiredOn: LocalDate, expiresOn: LocalDate?): UUID {
        jdbc.employee(empId).orElseThrow { DomainException(HrqErrors.NOT_FOUND, "기술자 없음: $empId") }
        if (expiresOn != null && !expiresOn.isAfter(acquiredOn)) {
            throw DomainException(HrqErrors.INVALID, "만료일은 취득일 이후")
        }
        return jdbc.insertCredential(empId, typeCode, certNo, acquiredOn, expiresOn, actor.actorIdOrSystem()) // PENDING
    }

    /** PENDING → VALID(D-90 이내면 EXPIRING), 같은 종목 이전 레코드 SUPERSEDED, 감사 */
    @Transactional
    fun approve(id: UUID): CredentialRow {
        val c = jdbc.lockCredential(id).orElseThrow { DomainException(HrqErrors.NOT_FOUND, "자격 없음") }
        if ("PENDING" != c.status) {
            throw DomainException(HrqErrors.INVALID_STATE, "PENDING 만 승인 가능(현재 " + c.status + ")")
        }
        EmployeeService.requireNotSelf(c.employeeId, actor.actorIdOrSystem(), "본인 자격은 승인할 수 없습니다(HRQ-06)")
        val today = HrqErrors.today(clock)
        val next = if (c.expiresOn == null) {
            "VALID"
        } else if (c.expiresOn.isBefore(today)) {
            "EXPIRED"
        } else if (ChronoUnit.DAYS.between(today, c.expiresOn) <= thresholds[thresholds.size - 1]) {
            "EXPIRING"
        } else {
            "VALID"
        }
        val by = actor.actorIdOrSystem()
        jdbc.setCredentialStatus(id, next, by, null, true)
        jdbc.supersedeOthers(c.employeeId, c.typeCode, id, by)
        audit.append(
            "HRQ", AuditLog.Action.APPROVE, "Credential", id, java.util.Map.of("status", "PENDING"),
            java.util.Map.of("status", next, "typeCode", c.typeCode),
        )
        return jdbc.lockCredential(id).orElseThrow()
    }

    @Transactional
    fun reject(id: UUID, reason: String?) {
        val c = jdbc.lockCredential(id).orElseThrow { DomainException(HrqErrors.NOT_FOUND, "자격 없음") }
        if ("PENDING" != c.status) {
            throw DomainException(HrqErrors.INVALID_STATE, "PENDING 만 반려 가능")
        }
        EmployeeService.requireNotSelf(c.employeeId, actor.actorIdOrSystem(), "본인 자격은 반려할 수 없습니다(HRQ-06)")
        if (reason == null || reason.isBlank()) {
            throw DomainException(HrqErrors.INVALID, "반려 사유 필수")
        }
        jdbc.setCredentialStatus(id, "REJECTED", actor.actorIdOrSystem(), reason, false)
        audit.append(
            "HRQ", AuditLog.Action.UPDATE, "Credential", id, java.util.Map.of("status", "PENDING"),
            java.util.Map.of("status", "REJECTED", "reason", reason),
        )
    }

    /**
     * 매일 06:00 만료 스캔. VALID→EXPIRING(D-90), →EXPIRED(+hrq.credential.expired 1회),
     * D-90/60/30/7 알림은 notification_log 멱등키 {credentialId}:{threshold} — 남은 일수 이하의 가장 작은
     * threshold 하나만(배치가 하루 빠져도 보충 발송). 같은 날 2회 실행해도 알림 1회(TC-HRQ-006).
     */
    @Transactional
    fun scan(): ScanResult {
        val today = HrqErrors.today(clock)
        val maxT = thresholds[thresholds.size - 1]
        val expiring = jdbc.markExpiring(today, maxT)
        val expired = jdbc.markExpired(today)
        // markExpired 는 expires_on < 오늘 인 행만 돌려준다 → expiresOn 은 null 이 아니다
        expired.forEach { c ->
            outbox.publish(HrqEvents.CredentialExpired(c.employeeId, c.id, c.typeCode, c.expiresOn!!))
        }
        var notified = 0
        for (c in jdbc.expiringWithin(today, maxT)) {
            val daysLeft = ChronoUnit.DAYS.between(today, c.expiresOn)
            val t: Int? = thresholds.firstOrNull { x -> daysLeft <= x }
            if (t != null && jdbc.insertNotificationIfAbsent(c.id.toString() + ":" + t, c.id, t)) {
                // 알림 채널(메일·메신저·FCM)은 Step 5 후속 — 지금은 멱등 기록 + 로그
                log.info("자격 만료 알림 D-{} credential={} employee={}", t, c.id, c.employeeId)
                notified++
            }
        }
        return ScanResult(notified, expiring, expired.size)
    }

    private companion object {
        private val log = LoggerFactory.getLogger(CredentialService::class.java)
    }
}
