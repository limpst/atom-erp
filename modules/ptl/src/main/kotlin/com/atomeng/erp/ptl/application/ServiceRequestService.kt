package com.atomeng.erp.ptl.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.erp.ptl.api.PtlEvents
import com.atomeng.erp.ptl.domain.ServiceRequestKind
import com.atomeng.common.core.text.isBlankJava
import java.sql.Timestamp
import java.time.Clock
import java.time.Duration
import java.util.UUID
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 서비스 요청(견적 · 긴급점검 · 재점검 · 확인점검, FR-PTL-010 · 011, 09-IMPL Step 9 일부).
 * 시설물을 지정하면 고객 소유인지 fac::api 로 확인(아니면 404 존재 은닉). 저장(RLS)과 같은 트랜잭션에서
 * `ptl.service-request.submitted` 를 outbox 에 기록 → SAL 이 PORTAL 리드를 만든다(SalEventListener, 멱등 serviceRequestId).
 * 긴급점검은 sla_due_at = 접수 + 2시간(BR-PTL-007). SLA 타이머 · 에스컬레이션 · 당직 알림은 후속(Step 9 나머지).
 */
@Service
class ServiceRequestService(
    private val jdbc: JdbcTemplate,
    private val rls: PortalRls,
    private val facilities: PortalFacilityService,
    private val accessLog: PortalAccessLog,
    private val outbox: OutboxPublisher,
    private val audit: AuditLog,
    private val clock: Clock,
) {

    @JvmRecord
    data class Submit(val kind: String?, val facilityId: UUID?, val serviceType: String?, val reasonCode: String?,
                      val description: String?, val contactName: String?)

    @Transactional
    fun submit(c: PortalAccess.Customer, cmd: Submit): Map<String, Any?> {
        val kind: ServiceRequestKind
        try {
            kind = ServiceRequestKind.valueOf(cmd.kind!!)
        } catch (e: IllegalArgumentException) {
            throw DomainException(PtlErrors.INVALID, "알 수 없는 요청 종류: " + cmd.kind)
        } catch (e: NullPointerException) {
            throw DomainException(PtlErrors.INVALID, "알 수 없는 요청 종류: " + cmd.kind)
        }
        if (kind.requiresReason() && (cmd.reasonCode == null || cmd.reasonCode.isBlankJava())) {
            throw DomainException(PtlErrors.INVALID, "긴급점검 요청은 사유 코드(reasonCode)가 필요합니다")
        }
        if (cmd.facilityId != null) {
            facilities.owned(c, cmd.facilityId)   // 다른 고객사 시설물 → 404 + DENIED
        }
        val id = UuidV7.next()
        val now = clock.instant()
        val slaDue = if (kind == ServiceRequestKind.EMERGENCY)
            now.plus(Duration.ofHours(ServiceRequestKind.EMERGENCY_SLA_HOURS)) else null
        val serviceType = if (cmd.serviceType == null || cmd.serviceType.isBlankJava())
            kind.defaultServiceType() else cmd.serviceType
        val saved = rls.asCustomer(c.customerId) {
            jdbc.update("""
                INSERT INTO ptl.service_request(id, customer_id, facility_id, kind, service_type, reason_code,
                                                description, contact_name, sla_due_at, submitted_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(), id, c.customerId, cmd.facilityId, kind.name,
                serviceType, blankToNull(cmd.reasonCode), cmd.description, cmd.contactName,
                if (slaDue == null) null else Timestamp.from(slaDue), c.actorId, Timestamp.from(now))
            find(id)
        }
        val tag = kind.name + (if (cmd.reasonCode == null || cmd.reasonCode.isBlankJava()) "" else "/" + cmd.reasonCode)
        outbox.publish(PtlEvents.ServiceRequestSubmitted(id, c.customerId, cmd.facilityId, serviceType,
            "[" + tag + "] " + cmd.description))
        audit.append("PTL", AuditLog.Action.CREATE, "ServiceRequest", id, null,
            java.util.Map.of("kind", kind.name, "customerId", c.customerId, "serviceType", serviceType))
        return view(saved!!)
    }

    @Transactional
    fun list(c: PortalAccess.Customer): List<Map<String, Any?>> =
        rls.asCustomer(c.customerId) {
            jdbc.queryForList("SELECT * FROM ptl.service_request ORDER BY created_at DESC, id DESC").map { view(it) }
        }

    @Transactional
    fun get(c: PortalAccess.Customer, id: UUID): Map<String, Any?> {
        val row = rls.asCustomer(c.customerId) { find(id) }
        if (row == null) {
            accessLog.denied(c, "ServiceRequest", id, "NOT_FOUND_OR_OTHER_CUSTOMER")
            throw DomainException(PtlErrors.NOT_FOUND, "서비스 요청 없음: $id")
        }
        return view(row)
    }

    private fun find(id: UUID): Map<String, Any?>? =
        jdbc.queryForList("SELECT * FROM ptl.service_request WHERE id = ?", id).firstOrNull()

    private companion object {
        fun view(raw: Map<String, Any?>): Map<String, Any?> {
            val r = PtlRows.normalize(raw)
            val m = mutableMapOf<String, Any?>()
            m["id"] = r["id"]
            m["kind"] = r["kind"]
            m["facilityId"] = r["facility_id"]
            m["serviceType"] = r["service_type"]
            m["reasonCode"] = r["reason_code"]
            m["description"] = r["description"]
            m["status"] = r["status"]
            m["slaDueAt"] = r["sla_due_at"]
            m["createdAt"] = r["created_at"]
            return m
        }

        fun blankToNull(s: String?): String? = if (s == null || s.isBlankJava()) null else s
    }
}
