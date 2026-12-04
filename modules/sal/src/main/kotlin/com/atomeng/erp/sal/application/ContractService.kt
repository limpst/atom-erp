package com.atomeng.erp.sal.application

import com.atomeng.common.core.text.isBlankJava
import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.common.web.http.IfMatch
import com.atomeng.erp.core.api.ProjectCommandApi
import com.atomeng.erp.sal.adapter.out.persistence.SalJdbc
import com.atomeng.erp.sal.api.SalEvents
import com.atomeng.erp.sal.application.port.AssignmentFeasibilityPort
import com.atomeng.erp.sal.domain.ContractStatus
import com.atomeng.erp.sal.domain.OpportunityStage
import com.atomeng.erp.sal.domain.SalCodes
import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.databind.ObjectMapper
import java.math.BigDecimal
import java.math.RoundingMode
import java.sql.Timestamp
import java.time.Clock
import java.time.LocalDate
import java.util.UUID
import org.springframework.beans.factory.annotation.Value
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 계약 (FR-SAL-018–020, BR-SAL-008·011·012, 설계 B5.2 + v0.3 ready-to-sign, 01-IMPL Step 9).
 * 1. 등록(DRAFT): 기회 WON, 견적은 ACCEPTED, 수의계약 사유(DB CHECK ck_negotiated → 422), 최종 견적과 1% 이상 차이면 사유(A8-8),
 *    외화는 환율로 KRW 환산(BR-SAL-012)
 * 2. 사내 결재(EXEC, If-Match): DRAFT → PENDING + `sal.contract.ready-to-sign`(고객 서명 요청)
 * 3. 고객 서명 기록(If-Match): HRQ 투입 가능성 검사(포트, BR-SAL-011 — 견적 인건비 등급별 수요 + 영업기회 제안 기술자 V0078) →
 *    [FeasibilityGate] 판정(HARD → 409 SAL-409-003, 등급 여력 부족 → 409 SAL-409-020 `atom.sal.feasibility.block-on-shortage`
 *    기본 true, 그 밖 SOFT 는 응답 `feasibilityWarnings`) → 같은 트랜잭션에서 core::api 로 프로젝트 생성
 *    (PRJ-{서명연도}, 지분 금액) → APPROVED · 기회 CONTRACTED → `sal.contract.signed`
 */
@Service
class ContractService(
    private val sal: SalJdbc,
    private val projects: ProjectCommandApi,
    private val feasibility: AssignmentFeasibilityPort,
    private val estimates: EstimateService,
    private val opportunities: OpportunityService,
    private val outbox: OutboxPublisher,
    private val audit: AuditLog,
    private val actor: CurrentActor,
    private val om: ObjectMapper,
    private val clock: Clock,
    private val staffing: PlannedEngineerService,
    @Value("\${atom.sal.feasibility.block-on-shortage:true}") private val blockOnShortage: Boolean,
) {

    @JvmRecord
    data class Create(val opportunityId: UUID?, val estimateId: UUID?, val clientId: UUID?, val title: String?,
                      val serviceType: String?, val contractMethod: String?, val negotiatedReason: String?,
                      val jointShare: BigDecimal?, val amount: BigDecimal?, val currency: String?, val fxRate: BigDecimal?,
                      val vatIncluded: Boolean, val signDate: LocalDate?, val startDate: LocalDate?,
                      val endDate: LocalDate?, val warrantyMonths: Int?, val amountDiffReason: String?,
                      val scanAttachmentId: UUID?)

    @Transactional
    fun create(c: Create): MutableMap<String, Any?> {
        var clientId = c.clientId
        var serviceType = c.serviceType
        if (c.opportunityId != null) {
            if (c.estimateId == null) {   // SAL-03 견적 없이 계약 → BR-SAL-006 할인 통제 우회 차단
                throw DomainException(SalCodes.CONTRACT_ESTIMATE_REQUIRED,
                    "영업 기회에 연결된 계약은 고객이 수락한 견적(estimateId)이 필요합니다")
            }
            val opp = sal.lock("opportunity", c.opportunityId)
            if (OpportunityStage.WON.name != SalJdbc.str(opp, "stage")) {
                throw DomainException(SalCodes.STAGE_NOT_ALLOWED, "계약은 WON 기회에서만 등록합니다: " + opp["stage"])
            }
            clientId = clientId ?: SalJdbc.uuid(opp, "client_id")
            serviceType = serviceType ?: SalJdbc.str(opp, "service_type")
        }
        if (clientId == null || serviceType == null) {
            throw DomainException(SalCodes.INVALID, "고객(clientId) · 용역 종류(serviceType)가 필요합니다")
        }
        val currency = c.currency ?: "KRW"
        val amountKrw: BigDecimal
        if ("KRW" == currency) {
            amountKrw = c.amount!!.setScale(0, RoundingMode.FLOOR)
        } else {
            if (c.fxRate == null || c.fxRate.signum() <= 0) {
                throw DomainException(SalCodes.INVALID, "외화 계약은 계약일 환율(fxRate)이 필요합니다(BR-SAL-012)")
            }
            amountKrw = c.amount!!.multiply(c.fxRate).setScale(0, RoundingMode.FLOOR)
        }
        if (c.estimateId != null) {
            val est = sal.get("estimate", c.estimateId)
            if ("ACCEPTED" != SalJdbc.str(est, "status")) {
                throw DomainException(SalCodes.ESTIMATE_STATE, "고객이 수락한(ACCEPTED) 견적만 계약에 연결합니다")
            }
            if (c.opportunityId != null && c.opportunityId != SalJdbc.uuid(est, "opportunity_id")) {
                // 다른 기회의 수락 견적으로 금액 대조(1%)를 통과시키는 것을 막는다(보안 검토 2026-10-19)
                throw DomainException(SalCodes.INVALID, "연결한 견적이 이 계약의 영업 기회 견적이 아닙니다")
            }
            val offer = SalJdbc.dec(est, "offer_amount")!!
            if (offer.signum() > 0 && amountKrw.subtract(offer).abs().divide(offer, 6, RoundingMode.HALF_UP)
                    .compareTo(ONE_PCT) >= 0 && (c.amountDiffReason == null || c.amountDiffReason.isBlankJava())) {
                throw DomainException(SalCodes.AMOUNT_DIFF_REASON_REQUIRED,
                    "계약 금액이 최종 견적(%s)과 1%% 이상 다릅니다 — 사유 필수(A8-8)".format(offer.toPlainString()))
            }
        }
        val by = actor.actorIdOrSystem()
        val id = UuidV7.next()
        val no = sal.nextDocNo("CTR", c.signDate!!.year)
        try {
            sal.jdbc().update("""
                    INSERT INTO sal.contract(id, contract_no, opportunity_id, estimate_id, client_id, title, service_type,
                                             contract_method, negotiated_reason, joint_share, amount, currency, fx_rate,
                                             amount_krw, vat_included, amount_diff_reason, sign_date, start_date, end_date,
                                             warranty_months, scan_attachment_id, created_by, updated_by)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""".trimIndent(),
                id, no, c.opportunityId, c.estimateId, clientId, c.title, serviceType, c.contractMethod,
                c.negotiatedReason, c.jointShare ?: BigDecimal("100.00"),
                c.amount, currency, c.fxRate, amountKrw, c.vatIncluded, c.amountDiffReason,
                SalJdbc.d(c.signDate), SalJdbc.d(c.startDate), SalJdbc.d(c.endDate), c.warrantyMonths,
                c.scanAttachmentId, by, by)
        } catch (e: DataIntegrityViolationException) {
            val msg = e.mostSpecificCause.message.toString()   // = String.valueOf(…getMessage())
            if (msg.contains("ck_negotiated")) {   // TC-SAL-032: DB CHECK 위반을 업무 오류로
                throw DomainException(SalCodes.NEGOTIATED_REASON_REQUIRED, "수의계약은 사유 코드가 필요합니다(FR-SAL-020)")
            }
            if (msg.contains("ck_contract_period")) {
                throw DomainException(SalCodes.INVALID, "계약 종료일은 시작일 이후여야 합니다")
            }
            throw e
        }
        val v = get(id)
        audit.append("SAL", AuditLog.Action.CREATE, "contract", id, null, v)
        return v
    }

    /** 사내 결재(EXEC) — DRAFT → PENDING, sal.contract.ready-to-sign 1회 */
    @Transactional
    fun approve(id: UUID?, expectedVersion: Long, signDeadline: LocalDate?, signers: List<String>?): MutableMap<String, Any?> {
        val c = sal.lock("contract", id)
        IfMatch.check(expectedVersion, SalJdbc.lng(c, "version"))
        requireStatus(c, ContractStatus.DRAFT)
        val by = actor.actorIdOrSystem()
        // SAL-06 결재자 ≠ 계약 작성자 · 연결 견적 작성자(다중 역할 SALES+EXEC 본인 결재 금지)
        val estimateId = SalJdbc.uuid(c, "estimate_id")
        val estimateAuthor = if (estimateId == null) null else SalJdbc.uuid(sal.get("estimate", estimateId), "created_by")
        if (by == SalJdbc.uuid(c, "created_by") || by == estimateAuthor) {
            throw DomainException(SalCodes.SELF_APPROVAL, "계약 · 견적 작성자는 본인 계약을 결재할 수 없습니다")
        }
        val deadline: LocalDate = signDeadline ?: SalJdbc.localDate(c["sign_date"])!!.plusDays(14)
        val who: List<String> = if (signers == null) java.util.List.of() else java.util.List.copyOf(signers)
        sal.jdbc().update("""
                UPDATE sal.contract SET status = 'PENDING', approved_by = ?, approved_at = ?, sign_deadline = ?,
                       signers = ?::jsonb, version = version + 1, updated_at = now(), updated_by = ? WHERE id = ?""".trimIndent(),
            by, Timestamp.from(clock.instant()), SalJdbc.d(deadline), json(who), by, id)
        outbox.publish(SalEvents.ContractReadyToSign(id, SalJdbc.uuid(c, "client_id"),
            SalJdbc.uuid(c, "scan_attachment_id"), SalJdbc.dec(c, "amount_krw"), deadline, who))
        val v = get(id)
        audit.append("SAL", AuditLog.Action.APPROVE, "contract", id, java.util.Map.of("status", "DRAFT"),
            java.util.Map.of("status", "PENDING", "signDeadline", deadline.toString()))
        return v
    }

    /**
     * 고객 서명 기록 → 프로젝트 생성 · sal.contract.signed (TC-SAL-030·031). 투입 HARD 위반이면 409 SAL-409-003,
     * 등급별 여력 부족이면 409 SAL-409-020(설정으로 끌 수 있음) — 프로젝트 · outbox 모두 생성 안 됨(예외로 롤백).
     * problem+json 에 `violations` · `warnings` 목록(묶음 O).
     */
    @Transactional
    fun sign(id: UUID?, expectedVersion: Long, signedOn: LocalDate?): MutableMap<String, Any?> {
        val c = sal.lock("contract", id)
        IfMatch.check(expectedVersion, SalJdbc.lng(c, "version"))
        requireStatus(c, ContractStatus.PENDING)
        val start = SalJdbc.localDate(c["start_date"])
        val end = SalJdbc.localDate(c["end_date"])
        val estimateId = SalJdbc.uuid(c, "estimate_id")
        val oppId = SalJdbc.uuid(c, "opportunity_id")
        val f = feasibility.check(AssignmentFeasibilityPort.Request(id, estimateId, start, end, staffing.plannedFor(oppId)))
        val warnings = FeasibilityGate.enforce(f, blockOnShortage)
        val signDate = signedOn ?: opportunities.today()
        val share = SalJdbc.dec(c, "joint_share")
        val selfAmount = SalJdbc.dec(c, "amount_krw")!!.multiply(share)
            .divide(BigDecimal.valueOf(100), 0, RoundingMode.FLOOR)
        val created = projects.createFromContract(ProjectCommandApi.CreateFromContract(id,
            SalJdbc.str(c, "title"), SalJdbc.str(c, "service_type"), SalJdbc.uuid(c, "client_id"), start, end,
            selfAmount, SalJdbc.str(c, "currency"), signDate.year))
        val by = actor.actorIdOrSystem()
        sal.jdbc().update("""
                UPDATE sal.contract SET status = 'APPROVED', project_id = ?, signed_recorded_by = ?, signed_at = ?,
                       version = version + 1, updated_at = now(), updated_by = ? WHERE id = ?""".trimIndent(),
            created.projectId, by, Timestamp.from(clock.instant()), by, id)
        val facilities = mutableListOf<UUID>()
        if (oppId != null) {
            opportunities.moveIfAllowed(oppId, OpportunityStage.CONTRACTED, "계약 서명 " + c["contract_no"])
            val fac = SalJdbc.uuid(sal.get("opportunity", oppId), "facility_id")
            if (fac != null) {
                facilities.add(fac)
            }
        }
        outbox.publish(SalEvents.ContractSigned(id, created.projectId, created.projectNo,
            SalJdbc.uuid(c, "client_id"), java.util.List.copyOf(facilities), estimateId, selfAmount, "KRW", share,
            signDate, start, end, estimates.linesForEvent(estimateId)))
        audit.append("SAL", AuditLog.Action.APPROVE, "contract", id, java.util.Map.of("status", "PENDING"),
            java.util.Map.of("status", "APPROVED", "projectNo", created.projectNo))
        val v = get(id)
        v["projectNo"] = created.projectNo
        v["feasibilityWarnings"] = warnings
        return v
    }

    /** 영업기회의 계약(최근 등록 순) — Flutter 견적 화면의 계약 칸 */
    fun byOpportunity(opportunityId: UUID?): List<MutableMap<String, Any?>> {
        sal.get("opportunity", opportunityId)
        return sal.jdbc().queryForList("SELECT id FROM sal.contract WHERE opportunity_id = ? ORDER BY created_at DESC, id DESC",
            UUID::class.java, opportunityId).map(::get)
    }

    fun get(id: UUID?): MutableMap<String, Any?> {
        val c = sal.get("contract", id)
        val m = mutableMapOf<String, Any?>()
        m["id"] = c["id"]
        m["contractNo"] = c["contract_no"]
        m["opportunityId"] = c["opportunity_id"]
        m["estimateId"] = c["estimate_id"]
        m["clientId"] = c["client_id"]
        m["title"] = c["title"]
        m["serviceType"] = c["service_type"]
        m["contractMethod"] = c["contract_method"]
        m["negotiatedReason"] = c["negotiated_reason"]
        m["jointShare"] = c["joint_share"]
        m["amount"] = c["amount"]
        m["currency"] = c["currency"]
        m["fxRate"] = c["fx_rate"]
        m["amountKrw"] = c["amount_krw"]
        m["signDate"] = SalJdbc.localDate(c["sign_date"])
        m["startDate"] = SalJdbc.localDate(c["start_date"])
        m["endDate"] = SalJdbc.localDate(c["end_date"])
        m["signDeadline"] = SalJdbc.localDate(c["sign_deadline"])
        m["projectId"] = c["project_id"]
        m["status"] = c["status"]
        m["approvedBy"] = c["approved_by"]
        m["version"] = c["version"]
        return m
    }

    private fun json(o: Any?): String {
        try {
            return om.writeValueAsString(o)
        } catch (e: JsonProcessingException) {
            throw DomainException(SalCodes.INVALID, "JSON 직렬화 오류")
        }
    }

    companion object {
        private val ONE_PCT = BigDecimal("0.01")

        private fun requireStatus(c: Map<String, Any?>, expected: ContractStatus) {
            if (expected.name != SalJdbc.str(c, "status")) {
                throw DomainException(SalCodes.CONTRACT_STATE, "계약 상태 %s 에서는 할 수 없습니다(필요: %s)"
                    .format(c["status"], expected))
            }
        }
    }
}
