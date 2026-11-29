package com.atomeng.erp.sal.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.common.web.http.IfMatch
import com.atomeng.erp.sal.adapter.out.persistence.SalJdbc
import com.atomeng.erp.sal.api.SalEvents
import com.atomeng.erp.sal.domain.DiscountPolicy
import com.atomeng.erp.sal.domain.EstimateStatus
import com.atomeng.erp.sal.domain.OpportunityStage
import com.atomeng.erp.sal.domain.SalCodes
import com.atomeng.erp.sal.domain.fee.FeeEngine
import com.atomeng.erp.sal.domain.fee.FeeModels.FacilityProfile
import com.atomeng.erp.sal.domain.fee.FeeModels.FeeCalcCommand
import com.atomeng.erp.sal.domain.fee.FeeRuleSet
import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.databind.ObjectMapper
import java.math.BigDecimal
import java.sql.Timestamp
import java.time.Clock
import java.time.LocalDate
import java.util.UUID
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 견적 (FR-SAL-011·012, BR-SAL-002·006, NFR-SAL-05, 01-IMPL Step 6).
 * - 버전: 기회당 견적번호 1개(EST-yyyy-nnnn), 새 버전마다 version_no+1, 이전 열린 버전은 SUPERSEDED
 * - 스냅샷: 규칙 본문 · 시설물 규모 · 산정 근거를 저장 — 규칙이 바뀌어도 재계산 안 함(BR-SAL-002)
 * - 할인: :issue 때 **작성자**(created_by)의 역할 · 그룹 한도(atom.sal.discount-limits, 작성 시점 기록
 *   author_discount_limit) 초과면 PENDING_APPROVAL(FR-SAL-012) — 발행자가 EXEC 여도 마찬가지(SAL-06).
 *   EXEC :approve-discount(If-Match) 로 approved_by 기록 뒤 :issue → ISSUED, 반려면 DRAFT. EXEC 한도 49%, DB CHECK < 50%
 * - SAL-06 직무 분리: 할인 승인자 ≠ 작성자. 작성자 한도에는 EXEC 승인 권한을 넣지 않는다(다중 역할 SALES+EXEC 도
 *   영업 한도를 넘는 본인 견적은 다른 EXEC 의 승인이 필요)
 * - 불변: ISSUED 이후(및 승인 이후) 금액 · 요율 · 스냅샷 · 라인 변경은 DB 트리거가 SAL-409-010 으로 거부
 */
@Service
class EstimateService(
    private val sal: SalJdbc,
    private val fees: FeeService,
    private val engine: FeeEngine,
    private val policy: DiscountPolicy,
    private val opportunities: OpportunityService,
    private val props: SalProperties,
    private val outbox: OutboxPublisher,
    private val audit: AuditLog,
    private val actor: CurrentActor,
    private val om: ObjectMapper,
    private val clock: Clock,
) {

    @JvmRecord
    data class CreateVersion(val calc: FeeCalcCommand, val facility: FacilityProfile?, val discountRate: BigDecimal?,
                             val validDays: Int?)

    /**
     * SAL-06 작성자 할인 한도 — 작성자 역할 + 영업 그룹 중 가장 큰 한도, 단 EXEC(할인 승인 권한)는 제외한다.
     * 승인 권한은 다른 사람의 견적에만 쓰인다(승인자 ≠ 작성자).
     */
    internal fun authorLimit(author: UUID?, authorRoles: Set<String>?): BigDecimal {
        val rolesAndGroups = HashSet<String>(authorRoles ?: java.util.Set.of())
        rolesAndGroups.addAll(sal.groupsOf(author))
        rolesAndGroups.remove(DiscountPolicy.EXEC)
        return policy.limitFor(rolesAndGroups)
    }

    @Transactional
    fun createVersion(opportunityId: UUID?, c: CreateVersion, authorRoles: Set<String>?): MutableMap<String, Any?> {
        val rate = c.discountRate ?: BigDecimal.ZERO
        DiscountPolicy.requireValidRate(rate)
        val opp = sal.lock("opportunity", opportunityId)
        val stage = OpportunityStage.valueOf(SalJdbc.str(opp, "stage")!!)
        if (!stage.allowsEstimate()) {
            throw DomainException(SalCodes.STAGE_NOT_ALLOWED,
                "견적은 QUALIFYING · PROPOSING · NEGOTIATING 단계에서만 작성합니다: $stage")
        }
        val calc = if (c.calc.serviceType == null)
            FeeCalcCommand(c.calc.asOfDate, SalJdbc.str(opp, "service_type"), c.calc.overheadRate,
                c.calc.techFeeRate, c.calc.expenses, c.calc.manDayOverrides)
        else c.calc
        val rr = fees.resolve(calc.asOfDate)
        val r = engine.calculate(calc, rr.rule, c.facility)

        val by = actor.actorIdOrSystem()
        val prev: List<Map<String, Any?>> = sal.jdbc().queryForList("""
                SELECT id, estimate_no, version_no, status FROM sal.estimate
                 WHERE opportunity_id = ? AND deleted_at IS NULL ORDER BY version_no DESC LIMIT 1 FOR UPDATE""".trimIndent(),
            opportunityId)
        val estimateNo: String?
        val versionNo: Int
        if (prev.isEmpty()) {
            estimateNo = sal.nextDocNo("EST", opportunities.today().year)
            versionNo = 1
        } else {
            estimateNo = SalJdbc.str(prev[0], "estimate_no")
            versionNo = (prev[0]["version_no"] as Number).toInt() + 1
            // 이전 열린 버전(DRAFT · PENDING · ISSUED · SENT) → SUPERSEDED (금액은 트리거로 불변 유지)
            sal.jdbc().update("""
                    UPDATE sal.estimate SET status = 'SUPERSEDED', version = version + 1, updated_at = now(), updated_by = ?
                     WHERE opportunity_id = ? AND status IN ('DRAFT','PENDING_APPROVAL','ISSUED','SENT')""".trimIndent(),
                by, opportunityId)
        }
        val offer = offerOf(r.subtotal, rate)
        val vat = FeeEngine.vatOf(offer)
        val validDays: Int = c.validDays ?: props.estimateValidDays!!
        val id = UuidV7.next()
        val trace = LinkedHashMap<String, Any?>()
        trace["explanations"] = r.explanations
        trace["warnings"] = r.warnings
        trace["command"] = calc
        sal.jdbc().update("""
                INSERT INTO sal.estimate(id, estimate_no, version_no, opportunity_id, service_type, as_of_date,
                                         fee_rule_set_id, rule_version, rule_snapshot, facility_snapshot, calc_trace,
                                         direct_labor, direct_expense, overhead_rate, overhead, tech_fee_rate, tech_fee,
                                         subtotal, discount_rate, offer_amount, vat, valid_until, status,
                                         author_discount_limit, created_by, updated_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?::jsonb, ?::jsonb, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?)""".trimIndent(),
            id, estimateNo, versionNo, opportunityId, calc.serviceType, SalJdbc.d(calc.asOfDate), rr.id,
            rr.ruleVersion, rr.body.toString(), json(c.facility), json(trace), r.directLabor,
            r.directExpense, r.overheadRate, r.overhead, r.techFeeRate, r.techFee, r.subtotal, rate,
            offer, vat, SalJdbc.d(opportunities.today().plusDays(validDays.toLong())), authorLimit(by, authorRoles), by, by)
        var seq = 1
        for (l in r.lines) {
            sal.jdbc().update("""
                    INSERT INTO sal.estimate_line(id, estimate_id, seq, line_type, work_item, grade, base_man_days, adj_factor,
                                                  man_days, unit_price, quantity, amount)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""".trimIndent(),
                UuidV7.next(), id, seq++, l.lineType, l.workItem, l.grade, l.baseManDays, l.adjFactor,
                l.manDays, l.unitPrice, l.quantity, l.amount)
        }
        val v = get(id)
        audit.append("SAL", AuditLog.Action.CREATE, "estimate", id, null, amounts(v))
        return v
    }

    /**
     * POST /estimates/{id}:issue — **작성자** 한도(author_discount_limit, SAL-06) 초과 + 미승인이면 PENDING_APPROVAL
     * (발송 차단, TC-SAL-013), 아니면 ISSUED + sal.estimate.issued. 작성자가 아닌 EXEC 승인(approved_by)이 있으면 바로 발행(TC-SAL-016).
     * 발행자의 역할은 한도에 쓰지 않는다 — EXEC 가 직접 발행해도 작성자 한도를 넘으면 다른 사람의 승인 기록이 필요하다.
     * 한도 기록이 없는 예전 견적은 0(할인이 있으면 승인 필요).
     */
    @Transactional
    fun issue(id: UUID?): MutableMap<String, Any?> {
        val e = sal.lock("estimate", id)
        val st = EstimateStatus.valueOf(SalJdbc.str(e, "status")!!)
        if (st != EstimateStatus.DRAFT && st != EstimateStatus.PENDING_APPROVAL) {
            throw DomainException(SalCodes.ESTIMATE_STATE, "발행할 수 없는 상태: $st")
        }
        val by = actor.actorIdOrSystem()
        val rate = SalJdbc.dec(e, "discount_rate")!!
        val limit: BigDecimal = if (e["author_discount_limit"] == null) BigDecimal.ZERO
        else SalJdbc.dec(e, "author_discount_limit")!!
        val approvedBy = SalJdbc.uuid(e, "approved_by")
        val approved = approvedBy != null && approvedBy != SalJdbc.uuid(e, "created_by")
        if (rate.compareTo(limit) > 0 && !approved) {
            sal.jdbc().update("""
                    UPDATE sal.estimate SET status = 'PENDING_APPROVAL', discount_limit = ?, version = version + 1,
                           updated_at = now(), updated_by = ? WHERE id = ?""".trimIndent(), limit, by, id)
            val v = get(id)
            audit.append("SAL", AuditLog.Action.UPDATE, "estimate", id, java.util.Map.of("status", st.name),
                java.util.Map.of("status", "PENDING_APPROVAL", "discountRate", rate, "limit", limit))
            return v
        }
        sal.jdbc().update("""
                UPDATE sal.estimate SET status = 'ISSUED', discount_limit = ?, issued_at = ?, version = version + 1,
                       updated_at = now(), updated_by = ? WHERE id = ?""".trimIndent(), limit, Timestamp.from(clock.instant()),
            by, id)
        outbox.publish(SalEvents.EstimateIssued(id, SalJdbc.uuid(e, "opportunity_id"), SalJdbc.str(e, "estimate_no"),
            (e["version_no"] as Number).toInt(), SalJdbc.dec(e, "offer_amount"), SalJdbc.dec(e, "vat"),
            SalJdbc.uuid(e, "document_id")))
        val v = get(id)
        audit.append("SAL", AuditLog.Action.UPDATE, "estimate", id, java.util.Map.of("status", st.name),
            java.util.Map.of("status", "ISSUED", "offerAmount", v["offerAmount"]))
        return v
    }

    /**
     * POST /estimates/{id}:approve-discount (v0.2, EXEC 전용 — 권한 sal:discount:approve, If-Match).
     * APPROVE: approved_by 기록(상태 PENDING_APPROVAL 유지 → 다음 :issue 에서 ISSUED). EXEC 한도(49%) 초과는 422.
     * REJECT: DRAFT 복귀(approved_by 없음).
     */
    @Transactional
    fun approveDiscount(id: UUID?, expectedVersion: Long, decision: String?, comment: String?): MutableMap<String, Any?> {
        val e = sal.lock("estimate", id)
        IfMatch.check(expectedVersion, SalJdbc.lng(e, "version"))
        val st = EstimateStatus.valueOf(SalJdbc.str(e, "status")!!)
        if (st != EstimateStatus.PENDING_APPROVAL) {
            throw DomainException(SalCodes.ESTIMATE_STATE, "할인 승인 대기 상태가 아닙니다: $st")
        }
        val by = actor.actorIdOrSystem()
        val rate = SalJdbc.dec(e, "discount_rate")!!
        when (decision!!) {   // Java switch(String) 와 같이 null 은 NPE
            "APPROVE" -> {
                if (by == SalJdbc.uuid(e, "created_by")) {   // SAL-06 다중 역할(SALES+EXEC) 본인 할인 승인 금지
                    throw DomainException(SalCodes.SELF_APPROVAL, "견적 작성자는 본인 견적의 할인을 승인할 수 없습니다")
                }
                if (rate.compareTo(policy.execLimit()) > 0) {
                    throw DomainException(SalCodes.DISCOUNT_RANGE, "EXEC 승인 한도 %s 초과: %s"
                        .format(policy.execLimit().toPlainString(), rate.toPlainString()))
                }
                sal.jdbc().update("""
                        UPDATE sal.estimate SET approved_by = ?, approved_at = ?, approval_comment = ?, version = version + 1,
                               updated_at = now(), updated_by = ? WHERE id = ?""".trimIndent(),
                    by, Timestamp.from(clock.instant()), comment, by, id)
                audit.append("SAL", AuditLog.Action.APPROVE, "estimate-discount", id, java.util.Map.of("status", st.name),
                    java.util.Map.of("decision", "APPROVE", "discountRate", rate, "approvedBy", by))
            }
            "REJECT" -> {
                // 앞선 APPROVE 의 approved_by 가 남으면 반려된 견적이 다음 :issue 에서 승인된 것으로 발행된다(보안 검토 2026-10-19)
                sal.jdbc().update("""
                        UPDATE sal.estimate SET status = 'DRAFT', approved_by = NULL, approved_at = NULL,
                               approval_comment = ?, version = version + 1,
                               updated_at = now(), updated_by = ? WHERE id = ?""".trimIndent(), comment, by, id)
                audit.append("SAL", AuditLog.Action.APPROVE, "estimate-discount", id, java.util.Map.of("status", st.name),
                    java.util.Map.of("decision", "REJECT", "status", "DRAFT"))
            }
            else -> throw DomainException(SalCodes.INVALID, "decision 은 APPROVE | REJECT: $decision")
        }
        return get(id)
    }

    /** POST /estimates/{id}:send — ISSUED 만 발송(미발행 · 승인 대기는 SAL-422-007). 기회 PROPOSING → NEGOTIATING */
    @Transactional
    fun send(id: UUID?, contacts: List<String>?): MutableMap<String, Any?> {
        val e = sal.lock("estimate", id)
        val st = EstimateStatus.valueOf(SalJdbc.str(e, "status")!!)
        if (st != EstimateStatus.ISSUED) {
            throw DomainException(SalCodes.NOT_ISSUED, "발행(ISSUED)된 견적만 발송할 수 있습니다: $st")
        }
        val by = actor.actorIdOrSystem()
        sal.jdbc().update("UPDATE sal.estimate SET status = 'SENT', version = version + 1, updated_at = now(), " +
                "updated_by = ? WHERE id = ?", by, id)
        opportunities.moveIfAllowed(SalJdbc.uuid(e, "opportunity_id"), OpportunityStage.NEGOTIATING,
            "견적 발송 " + SalJdbc.str(e, "estimate_no") + " v" + e["version_no"])
        audit.append("SAL", AuditLog.Action.UPDATE, "estimate", id, java.util.Map.of("status", st.name),
            java.util.Map.of("status", "SENT", "contacts", contacts ?: java.util.List.of<String>()))
        return get(id)
    }

    /** 고객 응답 기록: ACCEPT → ACCEPTED(기회 NEGOTIATING → WON) / REJECT → REJECTED */
    @Transactional
    fun respond(id: UUID?, accepted: Boolean, note: String?): MutableMap<String, Any?> {
        val e = sal.lock("estimate", id)
        val st = EstimateStatus.valueOf(SalJdbc.str(e, "status")!!)
        val to = if (accepted) EstimateStatus.ACCEPTED else EstimateStatus.REJECTED
        if (!st.canMoveTo(to)) {
            throw DomainException(SalCodes.ESTIMATE_STATE, "견적 상태 전이 불가: %s → %s".format(st, to))
        }
        val by = actor.actorIdOrSystem()
        sal.jdbc().update("UPDATE sal.estimate SET status = ?, version = version + 1, updated_at = now(), updated_by = ? " +
                "WHERE id = ?", to.name, by, id)
        if (accepted) {
            opportunities.moveIfAllowed(SalJdbc.uuid(e, "opportunity_id"), OpportunityStage.WON,
                "고객 수락 " + SalJdbc.str(e, "estimate_no"))
        }
        audit.append("SAL", AuditLog.Action.UPDATE, "estimate", id, java.util.Map.of("status", st.name),
            java.util.Map.of("status", to.name, "note", note ?: ""))
        return get(id)
    }

    fun get(id: UUID?): MutableMap<String, Any?> {
        val e = sal.get("estimate", id)
        val m = LinkedHashMap<String, Any?>()
        m["id"] = e["id"]
        m["estimateNo"] = e["estimate_no"]
        m["versionNo"] = e["version_no"]
        m["opportunityId"] = e["opportunity_id"]
        m["serviceType"] = e["service_type"]
        m["asOfDate"] = SalJdbc.localDate(e["as_of_date"])
        m["feeRuleSetId"] = e["fee_rule_set_id"]
        m["ruleVersion"] = e["rule_version"]
        m["directLabor"] = e["direct_labor"]
        m["directExpense"] = e["direct_expense"]
        m["overheadRate"] = e["overhead_rate"]
        m["overhead"] = e["overhead"]
        m["techFeeRate"] = e["tech_fee_rate"]
        m["techFee"] = e["tech_fee"]
        m["subtotal"] = e["subtotal"]
        m["discountRate"] = e["discount_rate"]
        m["offerAmount"] = e["offer_amount"]
        m["vat"] = e["vat"]
        m["validUntil"] = SalJdbc.localDate(e["valid_until"])
        m["status"] = e["status"]
        m["discountLimit"] = e["discount_limit"]
        m["authorDiscountLimit"] = e["author_discount_limit"]
        m["createdBy"] = e["created_by"]
        m["approvedBy"] = e["approved_by"]
        m["documentId"] = e["document_id"]
        m["version"] = e["version"]
        m["lines"] = sal.jdbc().queryForList("""
                SELECT seq, line_type AS "lineType", work_item AS "workItem", grade, base_man_days AS "baseManDays",
                       adj_factor AS "adjFactor", man_days AS "manDays", unit_price AS "unitPrice", quantity, amount
                  FROM sal.estimate_line WHERE estimate_id = ? ORDER BY seq""".trimIndent(), id)
        return m
    }

    fun versionsOf(opportunityId: UUID?): List<Map<String, Any?>> =
        sal.jdbc().queryForList("""
                SELECT id, estimate_no AS "estimateNo", version_no AS "versionNo", status, subtotal,
                       discount_rate AS "discountRate", offer_amount AS "offerAmount", as_of_date AS "asOfDate"
                  FROM sal.estimate WHERE opportunity_id = ? AND deleted_at IS NULL ORDER BY version_no""".trimIndent(),
            opportunityId)

    /** 계약 → 실행예산 원천(sal.contract.signed estimateLines) */
    fun linesForEvent(estimateId: UUID?): List<SalEvents.EstimateLine> {
        if (estimateId == null) {
            return java.util.List.of()
        }
        return sal.jdbc().query("""
                SELECT line_type, work_item, grade, man_days, unit_price, quantity, amount
                  FROM sal.estimate_line WHERE estimate_id = ? ORDER BY seq""".trimIndent(),
            RowMapper { rs, _ ->
                SalEvents.EstimateLine(rs.getString("line_type"), rs.getString("work_item"),
                    rs.getString("grade"), rs.getBigDecimal("man_days"), rs.getBigDecimal("unit_price"),
                    rs.getBigDecimal("quantity"), rs.getBigDecimal("amount"))
            }, estimateId)
    }

    private fun json(o: Any?): String {
        try {
            return om.writeValueAsString(o)
        } catch (e: JsonProcessingException) {
            throw DomainException(SalCodes.INVALID, "JSON 직렬화 오류")
        }
    }

    /** 오늘(KST) 기준 유효기간 경과 SENT 견적 → EXPIRED (일 배치 후보 — 스케줄러는 후속) */
    @Transactional
    fun expire(today: LocalDate?): Int =
        sal.jdbc().update("""
                UPDATE sal.estimate SET status = 'EXPIRED', version = version + 1, updated_at = now(),
                       updated_by = ? WHERE status = 'SENT' AND valid_until < ?""".trimIndent(), CurrentActor.SYSTEM,
            SalJdbc.d(today))

    companion object {
        /** 제안가 = 합계 × (1 − 할인율), 천 원 미만 절사 (01-IMPL Step 2 Estimate.applyDiscount) */
        @JvmStatic
        fun offerOf(subtotal: BigDecimal, discountRate: BigDecimal): BigDecimal =
            FeeRuleSet.Rounding.FLOOR_1000.apply(subtotal.multiply(BigDecimal.ONE.subtract(discountRate)))
                .max(BigDecimal.ZERO)

        private fun amounts(v: Map<String, Any?>): Map<String, Any?> {
            val m = LinkedHashMap<String, Any?>()
            for (k in java.util.List.of("estimateNo", "versionNo", "ruleVersion", "subtotal", "discountRate",
                "offerAmount", "vat", "status")) {
                m[k] = v[k]
            }
            return m
        }
    }
}
