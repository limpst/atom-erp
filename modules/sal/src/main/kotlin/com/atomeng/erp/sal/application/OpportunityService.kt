package com.atomeng.erp.sal.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.common.identity.AtomAuthentication
import com.atomeng.common.identity.authz.PermissionRegistry
import com.atomeng.common.web.http.IfMatch
import com.atomeng.erp.fac.api.FacEvents
import com.atomeng.erp.sal.adapter.out.persistence.SalJdbc
import com.atomeng.erp.sal.api.SalEvents
import com.atomeng.erp.sal.api.SalSubscriptionContracts.PtlServiceRequestSubmitted
import com.atomeng.erp.sal.domain.OpportunityStage
import com.atomeng.erp.sal.domain.SalCodes
import java.math.BigDecimal
import java.sql.Timestamp
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 기회 파이프라인 (FR-SAL-014–016, A6.1, BR-SAL-007·010, 01-IMPL Step 8).
 * 단계 이동은 전이표(OpportunityStage)로만, 이력(opportunity_stage_history) + sal.opportunity.stage-changed 를 같은 트랜잭션에.
 * 점검 도래 리드는 (facility, inspectionType, dueDate) 부분 유니크 인덱스 + ON CONFLICT DO NOTHING — 리스너 트랜잭션을 깨지 않는다.
 */
@Service
class OpportunityService(
    private val sal: SalJdbc,
    private val outbox: OutboxPublisher,
    private val audit: AuditLog,
    private val actor: CurrentActor,
    private val clock: Clock,
    private val registry: PermissionRegistry,
) {

    @JvmRecord
    data class Create(val source: String?, val clientId: UUID?, val facilityId: UUID?, val bidNoticeId: UUID?,
                      val serviceType: String?, val title: String?, val expectedAmount: BigDecimal?,
                      val probability: Int?, val expectedClose: LocalDate?, val ownerId: UUID?)

    fun today(): LocalDate = LocalDate.now(clock.withZone(SEOUL))

    @Transactional
    fun create(c: Create): Map<String, Any?> {
        if (!SOURCES.contains(c.source)) {
            throw DomainException(SalCodes.INVALID, "알 수 없는 리드 출처: " + c.source)
        }
        val by = actor.actorIdOrSystem()
        val id = UuidV7.next()
        val no = sal.nextDocNo("OPP", today().year)
        sal.jdbc().update("""
                INSERT INTO sal.opportunity(id, opp_no, source, bid_notice_id, client_id, facility_id, service_type, title,
                                            stage, expected_amount, probability, expected_close, owner_id,
                                            created_by, updated_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'LEAD', ?, ?, ?, ?, ?, ?)""".trimIndent(),
            id, no, c.source, c.bidNoticeId, c.clientId, c.facilityId, c.serviceType, c.title,
            c.expectedAmount, c.probability, SalJdbc.d(c.expectedClose), c.ownerId, by, by)
        history(id, null, "LEAD", by, "생성(" + c.source + ")")
        if (c.bidNoticeId != null) {
            sal.jdbc().update("UPDATE sal.bid_notice SET status = 'CONVERTED', updated_at = now() WHERE id = ? " +
                    "AND status IN ('NEW','WATCHING')", c.bidNoticeId)
        }
        val v = view(sal.get("opportunity", id))
        audit.append("SAL", AuditLog.Action.CREATE, "opportunity", id, null, v)
        return v
    }

    fun get(id: UUID?): Map<String, Any?> {
        val v = LinkedHashMap(view(sal.get("opportunity", id)))
        v["autoLead"] = sal.jdbc().queryForObject(
            "SELECT EXISTS (SELECT 1 FROM sal.due_auto_lead WHERE opportunity_id = ?)", Boolean::class.javaObjectType, id)
        return v
    }

    /** autoLead = true 면 점검 도래 자동 등록(근거 있음)만, false 면 그 밖만, null 이면 전부(V0062) */
    @JvmOverloads
    fun list(stage: String?, ownerId: UUID?, source: String?, page: Int, size: Int,
             autoLead: Boolean? = null): List<Map<String, Any?>> =
        sal.jdbc().queryForList("""
                SELECT o.*, EXISTS (SELECT 1 FROM sal.due_auto_lead a WHERE a.opportunity_id = o.id) AS auto_lead
                  FROM sal.opportunity o
                 WHERE o.deleted_at IS NULL AND (?::text IS NULL OR o.stage = ?::text)
                   AND (?::uuid IS NULL OR o.owner_id = ?::uuid) AND (?::text IS NULL OR o.source = ?::text)
                   AND (?::boolean IS NULL
                        OR EXISTS (SELECT 1 FROM sal.due_auto_lead a WHERE a.opportunity_id = o.id) = ?::boolean)
                 ORDER BY o.created_at DESC, o.id DESC LIMIT ? OFFSET ?""".trimIndent(),
            stage, stage, ownerId, ownerId, source, source, autoLead, autoLead, size, page.toLong() * size)
            .stream().map { view(it) }.toList()

    @JvmOverloads
    fun count(stage: String?, ownerId: UUID?, source: String?, autoLead: Boolean? = null): Long {
        val n: Long? = sal.jdbc().queryForObject("""
                SELECT count(*) FROM sal.opportunity o
                 WHERE o.deleted_at IS NULL AND (?::text IS NULL OR o.stage = ?::text)
                   AND (?::uuid IS NULL OR o.owner_id = ?::uuid) AND (?::text IS NULL OR o.source = ?::text)
                   AND (?::boolean IS NULL
                        OR EXISTS (SELECT 1 FROM sal.due_auto_lead a WHERE a.opportunity_id = o.id) = ?::boolean)""".trimIndent(),
            Long::class.java, stage, stage, ownerId, ownerId, source, source, autoLead, autoLead)
        return n ?: 0
    }

    /**
     * POST /opportunities/{id}:move (If-Match) — LEAD → QUALIFYING 은 담당 배정 필수, LOST 는 사유 코드 필수(BR-SAL-010).
     * SAL-03: →BID_APPROVED 는 `sal:opportunity:approve`(EXEC) 보유자만(전용 `:approve-bid` 권장),
     * →WON · →CONTRACTED 는 시스템 전이(견적 수락 · 계약 서명)로만 — 수동 이동은 409 SAL-409-012.
     */
    @Transactional
    fun move(id: UUID?, expectedVersion: Long, toStage: String?, note: String?, lostReason: String?,
             ownerId: UUID?): Map<String, Any?> {
        val before = sal.lock("opportunity", id)
        IfMatch.check(expectedVersion, SalJdbc.lng(before, "version"))
        val to: OpportunityStage = try {
            OpportunityStage.valueOf(toStage!!)
        } catch (e: RuntimeException) {
            throw DomainException(SalCodes.INVALID, "알 수 없는 단계: $toStage")
        }
        if (to == OpportunityStage.WON || to == OpportunityStage.CONTRACTED) {
            throw DomainException(SalCodes.WON_BY_ACCEPTANCE_ONLY, if (to == OpportunityStage.WON)
                "수주(WON)는 고객의 견적 수락(:accept)으로만 전이합니다(수동 단계 이동 금지)"
            else "계약(CONTRACTED)은 계약 서명(:sign)으로만 전이합니다(수동 단계 이동 금지)")
        }
        if (to == OpportunityStage.BID_APPROVED) {
            requireBidApprover()
        }
        if (to == OpportunityStage.LOST && (lostReason == null || !LOST_REASONS.contains(lostReason))) {
            throw DomainException(SalCodes.LOST_REASON_REQUIRED, "Lost 사유 코드 필수(BR-SAL-010): $LOST_REASONS")
        }
        val owner = ownerId ?: SalJdbc.uuid(before, "owner_id")
        if (owner == null && to != OpportunityStage.DROPPED) {
            throw DomainException(SalCodes.INVALID, "담당 영업(ownerId)을 배정해야 다음 단계로 갈 수 있습니다")
        }
        if (ownerId != null) {
            sal.jdbc().update("UPDATE sal.opportunity SET owner_id = ? WHERE id = ?", ownerId, id)
        }
        transition(before, to, note, lostReason)
        val after = view(sal.get("opportunity", id))
        audit.append("SAL", AuditLog.Action.UPDATE, "opportunity", id, view(before), after)
        return after
    }

    /**
     * POST /opportunities/{id}:approve-bid (If-Match, sal:opportunity:approve = EXEC) — SAL-03 입찰 품의 승인
     * BIDDING → BID_APPROVED. BR-SAL-009 투찰금액 입력은 이 승인 뒤에만.
     */
    @Transactional
    fun approveBid(id: UUID?, expectedVersion: Long, note: String?): Map<String, Any?> {
        requireBidApprover()
        val before = sal.lock("opportunity", id)
        IfMatch.check(expectedVersion, SalJdbc.lng(before, "version"))
        transition(before, OpportunityStage.BID_APPROVED, note ?: "입찰 품의 승인", null)
        val after = view(sal.get("opportunity", id))
        audit.append("SAL", AuditLog.Action.APPROVE, "opportunity-bid", id, view(before), after)
        return after
    }

    /** 웹 요청 주체가 sal:opportunity:approve 를 가져야 함(주체 없음 = 시스템 실행은 통과) */
    private fun requireBidApprover() {
        val p = AtomAuthentication.currentPrincipal().orElse(null)
        if (p != null && registry.scopeFor(p.roles, BID_APPROVE_PERMISSION).isEmpty) {
            throw DomainException(SalCodes.BID_APPROVAL_REQUIRED,
                "입찰 품의 승인(→BID_APPROVED)은 $BID_APPROVE_PERMISSION 권한(EXEC)이 필요합니다")
        }
    }

    /**
     * 시스템 전이(견적 발송 → NEGOTIATING, 고객 수락 → WON, 계약 서명 → CONTRACTED, 공고 취소 → DROPPED).
     * 이미 그 단계거나 전이표에 없으면 건너뛰고 false (업무 흐름을 막지 않음, 로그만).
     */
    fun moveIfAllowed(id: UUID?, to: OpportunityStage, note: String?): Boolean {
        val row = sal.lock("opportunity", id)
        val from = OpportunityStage.valueOf(SalJdbc.str(row, "stage")!!)
        if (from == to || !from.canMoveTo(to)) {
            log.info("opportunity {} 자동 전이 생략: {} → {}", SalJdbc.str(row, "opp_no"), from, to)
            return false
        }
        if (row["owner_id"] == null && to != OpportunityStage.DROPPED) {
            return false
        }
        transition(row, to, note, null)
        return true
    }

    private fun transition(row: Map<String, Any?>, to: OpportunityStage, note: String?, lostReason: String?) {
        val id = SalJdbc.uuid(row, "id")
        val from = OpportunityStage.valueOf(SalJdbc.str(row, "stage")!!)
        if (!from.canMoveTo(to)) {
            throw DomainException(SalCodes.STAGE_TRANSITION, "기회 단계 전이 불가: %s → %s".format(from, to))
        }
        val by = actor.actorIdOrSystem()
        sal.jdbc().update("""
                UPDATE sal.opportunity SET stage = ?, lost_reason = ?, lost_note = coalesce(?, lost_note),
                       version = version + 1, updated_at = now(), updated_by = ? WHERE id = ?""".trimIndent(),
            to.name, if (to == OpportunityStage.LOST) lostReason else null,
            if (to == OpportunityStage.LOST || to == OpportunityStage.DROPPED) note else null, by, id)
        history(id, from.name, to.name, by, note)
        outbox.publish(SalEvents.OpportunityStageChanged(id, from.name, to.name))
    }

    private fun history(oppId: UUID?, from: String?, to: String?, by: UUID?, note: String?) {
        sal.jdbc().update("""
                INSERT INTO sal.opportunity_stage_history(opportunity_id, from_stage, to_stage, changed_by, changed_at, note)
                VALUES (?, ?, ?, ?, ?, ?)""".trimIndent(), oppId, from, to, by, Timestamp.from(clock.instant()), note)
    }

    fun stageHistory(id: UUID?): List<Map<String, Any?>> =
        sal.jdbc().queryForList("""
                SELECT from_stage AS "from", to_stage AS "to", changed_by AS "changedBy", changed_at AS "changedAt", note
                  FROM sal.opportunity_stage_history WHERE opportunity_id = ? ORDER BY id""".trimIndent(), id)

    @Transactional
    fun addActivity(oppId: UUID?, type: String?, summary: String?, nextAction: String?,
                    nextActionAt: LocalDate?): Map<String, Any?> {
        val opp = sal.get("opportunity", oppId)
        val id = UuidV7.next()
        sal.jdbc().update("""
                INSERT INTO sal.activity(id, opportunity_id, client_id, activity_type, occurred_at, summary, next_action,
                                         next_action_at, owner_id) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)""".trimIndent(),
            id, oppId, opp["client_id"], type, Timestamp.from(clock.instant()), summary, nextAction,
            SalJdbc.d(nextActionAt), actor.actorIdOrSystem())
        return sal.jdbc().queryForMap("""
                SELECT id, opportunity_id AS "opportunityId", activity_type AS "type", occurred_at AS "occurredAt", summary,
                       next_action AS "nextAction", next_action_at AS "nextActionAt" FROM sal.activity WHERE id = ?""".trimIndent(),
            id)
    }

    fun activities(oppId: UUID?): List<Map<String, Any?>> =
        sal.jdbc().queryForList("""
                SELECT id, activity_type AS "type", occurred_at AS "occurredAt", summary, next_action AS "nextAction",
                       next_action_at AS "nextActionAt" FROM sal.activity WHERE opportunity_id = ? ORDER BY occurred_at, id""".trimIndent(),
            oppId)

    // ------------------------------------------------------------------ 구독: 점검 도래 · 포털 요청 → 리드

    /**
     * FR-SAL-015 / BR-SAL-007 / TC-SAL-020. 같은 시설물에 진행 중(종결 아닌) 기회가 있으면 리드 대신 활동만 추가.
     * D-180 · 90 · 30 세 번 와도 유니크 키에 dDay 가 없어 첫 이벤트만 리드, 이후는 활동(01-IMPL Step 8 팁).
     * 담당은 비워 둔다(LEAD — 담당 배정은 QUALIFYING 전이 때). 고객은 fac::api 에 조회 포트가 없어 비워 둔다.
     * @return 생성된 기회 id (활동만 추가했거나 중복이면 null)
     */
    @Transactional
    fun onDueApproaching(e: FacEvents.InspectionDueApproaching): UUID? {
        val open: List<Map<String, Any?>> = sal.jdbc().queryForList("""
                SELECT id, opp_no FROM sal.opportunity
                 WHERE facility_id = ? AND deleted_at IS NULL
                   AND stage NOT IN ('WON','LOST','DROPPED','CONTRACTED')
                 ORDER BY created_at LIMIT 1""".trimIndent(), e.buildingId)
        val note = "점검 도래 D-%d (%s, %s)".format(e.threshold, e.inspectionType, e.dueDate)
        if (!open.isEmpty()) {
            val oppId = SalJdbc.uuid(open[0], "id")
            sal.jdbc().update("""
                    INSERT INTO sal.activity(id, opportunity_id, activity_type, occurred_at, summary, owner_id)
                    VALUES (?, ?, 'NOTE', ?, ?, ?)""".trimIndent(), UuidV7.next(), oppId, Timestamp.from(clock.instant()),
                note, CurrentActor.SYSTEM)
            return null
        }
        val id = UuidV7.next()
        val no = sal.nextDocNo("OPP", today().year)
        val n = sal.jdbc().update("""
                INSERT INTO sal.opportunity(id, opp_no, source, facility_id, due_inspection_type, due_date, service_type,
                                            title, stage, created_by, updated_by)
                VALUES (?, ?, 'DUE_SOON', ?, ?, ?, ?, ?, 'LEAD', ?, ?)
                ON CONFLICT (facility_id, due_inspection_type, due_date) WHERE source = 'DUE_SOON' AND deleted_at IS NULL
                DO NOTHING""".trimIndent(),
            id, no, e.buildingId, e.inspectionType, SalJdbc.d(e.dueDate), serviceTypeOf(e.inspectionType),
            "점검 도래 재영업: %s (%s)".format(e.inspectionType, e.dueDate), CurrentActor.SYSTEM,
            CurrentActor.SYSTEM)
        if (n == 0) {
            return null
        }
        history(id, null, "LEAD", CurrentActor.SYSTEM, note)
        return id
    }

    /** ptl.service-request.submitted (스텁 계약) → PORTAL 리드, serviceRequestId 로 멱등 */
    @Transactional
    fun onServiceRequest(r: PtlServiceRequestSubmitted): UUID? {
        val id = UuidV7.next()
        val no = sal.nextDocNo("OPP", today().year)
        val clientExists: Int? = if (r.clientId == null) 0 else sal.jdbc().queryForObject(
            "SELECT count(*) FROM core.client WHERE id = ?", Int::class.javaObjectType, r.clientId)
        val n = sal.jdbc().update("""
                INSERT INTO sal.opportunity(id, opp_no, source, source_ref, client_id, facility_id, service_type, title,
                                            stage, created_by, updated_by)
                VALUES (?, ?, 'PORTAL', ?, ?, ?, ?, ?, 'LEAD', ?, ?)
                ON CONFLICT (source_ref) WHERE source = 'PORTAL' AND deleted_at IS NULL DO NOTHING""".trimIndent(),
            id, no, r.serviceRequestId!!.toString(), if (clientExists != null && clientExists > 0) r.clientId else null,
            r.facilityId, r.requestType ?: "INQUIRY",
            "포털 요청: " + (if (r.message == null) "(내용 없음)" else abbreviate(r.message, 250)),
            CurrentActor.SYSTEM, CurrentActor.SYSTEM)
        if (n == 0) {
            return null
        }
        history(id, null, "LEAD", CurrentActor.SYSTEM, "포털 요청 " + r.serviceRequestId)
        return id
    }

    companion object {
        @JvmField
        val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")

        /** SAL-03: 입찰 품의 승인(→BID_APPROVED) 권한 */
        const val BID_APPROVE_PERMISSION = "sal:opportunity:approve"

        private val log = LoggerFactory.getLogger(OpportunityService::class.java)
        private val SOURCES: Set<String> = java.util.Set.of("G2B", "DUE_SOON", "INQUIRY", "REFERRAL", "RENEWAL", "PORTAL")
        private val LOST_REASONS: Set<String> = java.util.Set.of("PRICE", "PERFORMANCE", "STAFF", "SCHEDULE",
            "COMPETITOR", "OTHER")

        /** FAC 점검 종류 → 용역 종류 코드(⚠️ 코드표 확정 전 단순 매핑) */
        @JvmStatic
        internal fun serviceTypeOf(inspectionType: String?): String {
            if (inspectionType == null) {
                return "INSPECTION"
            }
            return when (inspectionType) {
                "PRECISE_DIAG", "PRECISE_DIAGNOSIS" -> "PRECISE_DIAG"
                "PRECISE_INSP", "PRECISE_INSPECTION" -> "PRECISE_INSP"
                else -> abbreviate(inspectionType, 30)
            }
        }

        private fun abbreviate(s: String, max: Int): String = if (s.length <= max) s else s.substring(0, max)

        @JvmStatic
        fun view(r: Map<String, Any?>): Map<String, Any?> {
            val m = LinkedHashMap<String, Any?>()
            m["id"] = r["id"]
            m["oppNo"] = r["opp_no"]
            m["source"] = r["source"]
            m["bidNoticeId"] = r["bid_notice_id"]
            m["clientId"] = r["client_id"]
            m["facilityId"] = r["facility_id"]
            m["dueInspectionType"] = r["due_inspection_type"]
            m["dueDate"] = SalJdbc.localDate(r["due_date"])
            m["serviceType"] = r["service_type"]
            m["title"] = r["title"]
            m["stage"] = r["stage"]
            m["expectedAmount"] = r["expected_amount"]
            m["probability"] = r["probability"]
            m["expectedClose"] = SalJdbc.localDate(r["expected_close"])
            m["ownerId"] = r["owner_id"]
            m["lostReason"] = r["lost_reason"]
            m["criteriaChanged"] = r["criteria_changed"]
            if (r.containsKey("auto_lead")) {
                m["autoLead"] = r["auto_lead"] // V0062 점검 도래 자동 등록(근거 있음)
            }
            m["version"] = r["version"]
            return m
        }
    }
}
