package com.atomeng.erp.sal.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.web.http.IfMatch
import com.atomeng.erp.fac.api.FacDueOutlookApi
import com.atomeng.erp.fac.api.FacDueOutlookApi.DueOutlook
import com.atomeng.erp.sal.adapter.out.persistence.SalJdbc
import com.atomeng.erp.sal.domain.DueLeadPolicy
import com.atomeng.erp.sal.domain.DueLeadPolicy.Decision
import com.atomeng.erp.sal.domain.SalCodes
import com.fasterxml.jackson.databind.ObjectMapper
import java.sql.Array as SqlArray
import java.sql.Timestamp
import java.time.Clock
import java.time.LocalDate
import java.util.UUID
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 점검 주기 기반 자동 영업 (Notion 설계 차별화 C, V0062).
 * FAC 가 계산한 점검 도래(fac::api [FacDueOutlookApi]) 중 미리보기 기간 안의 것을 영업기회(LEAD, source = DUE_SOON)로 등록한다.
 *  - 멱등: 업무 키 {buildingId}:{type}:{dueDate} = ux_opp_due · due_auto_lead.idempotency_key (ON CONFLICT DO NOTHING)
 *  - 제외: 진행 중 영업기회 · 수주(WON · 진행 중 계약 · FAC 도래 CONTRACTED) — 판정은 [DueLeadPolicy]
 *  - 발주처 = 시설물 소유 고객사(fac.site.owner_client_id), 근거(마지막 점검일 · 등급 · 주기 · 도래일 · 자사 실적)는 due_auto_lead
 *  - 기존 D-180 이벤트 리드(근거 없음)는 같은 키면 근거만 보강(ENRICHED), 고객사가 비어 있으면 채운다
 * 실행은 advisory lock 으로 직렬화(정기 · 수동 동시 실행 방지). 미리보기(dryRun)는 아무것도 쓰지 않는다.
 */
@Service
class DueAutoLeadService(
    private val sal: SalJdbc,
    private val fac: FacDueOutlookApi,
    private val audit: AuditLog,
    private val actor: CurrentActor,
    private val clock: Clock,
    private val om: ObjectMapper,
) {

    @JvmRecord
    data class Settings(val enabled: Boolean, val lookaheadMonths: Int, val inspectionTypes: List<String>,
                        val version: Long, val updatedAt: Any?, val updatedBy: UUID?)

    fun today(): LocalDate = LocalDate.now(clock.withZone(OpportunityService.SEOUL))

    // ------------------------------------------------------------------ 설정

    @Transactional(readOnly = true)
    fun settings(): Settings = toSettings(sal.jdbc().queryForMap("SELECT * FROM sal.due_auto_lead_setting WHERE id = 1"))

    /** PUT /due-auto-lead/settings (If-Match) — null 인 항목은 그대로 둔다 */
    @Transactional
    fun updateSettings(expectedVersion: Long, enabled: Boolean?, lookaheadMonths: Int?,
                       inspectionTypes: List<String>?): Settings {
        val before = toSettings(sal.jdbc().queryForMap("SELECT * FROM sal.due_auto_lead_setting WHERE id = 1 FOR UPDATE"))
        IfMatch.check(expectedVersion, before.version)
        val months = lookaheadMonths ?: before.lookaheadMonths
        if (months < DueLeadPolicy.MIN_MONTHS || months > DueLeadPolicy.MAX_MONTHS) {
            throw DomainException(SalCodes.INVALID,
                "미리보기 기간은 %d–%d개월입니다: %d".format(DueLeadPolicy.MIN_MONTHS, DueLeadPolicy.MAX_MONTHS, months))
        }
        val types = (inspectionTypes ?: before.inspectionTypes).distinct()
        if (types.isEmpty() || !DueLeadPolicy.INSPECTION_TYPES.containsAll(types)) {
            throw DomainException(SalCodes.INVALID, "대상 점검 종류는 ${DueLeadPolicy.INSPECTION_TYPES} 중 1개 이상: $types")
        }
        val by = actor.actorIdOrSystem()
        sal.jdbc().update("""
                UPDATE sal.due_auto_lead_setting
                   SET enabled = ?, lookahead_months = ?, inspection_types = ?::varchar(20)[], updated_at = ?,
                       updated_by = ?, version = version + 1
                 WHERE id = 1""".trimIndent(),
            enabled ?: before.enabled, months, pgArray(types), Timestamp.from(clock.instant()), by)
        val after = settings()
        audit.append("SAL", AuditLog.Action.UPDATE, "due-auto-lead-setting", null, view(before), view(after))
        return after
    }

    // ------------------------------------------------------------------ 실행

    /**
     * 정기(SCHEDULE) · 수동(MANUAL) 실행. 꺼져 있으면 정기는 "꺼짐" 기록만, 수동은 409 SAL-409-013.
     * dryRun = 미리보기(판정만 돌려주고 쓰지 않음, 꺼져 있어도 허용).
     * @return 실행 요약 + 후보별 판정(items)
     */
    @Transactional
    fun run(trigger: String, dryRun: Boolean): Map<String, Any?> {
        if (trigger != "SCHEDULE" && trigger != "MANUAL") {
            throw DomainException(SalCodes.INVALID, "trigger 는 SCHEDULE · MANUAL")
        }
        if (!dryRun) {
            sal.jdbc().queryForObject("SELECT 1 FROM (SELECT pg_advisory_xact_lock(hashtext(?))) l",
                Int::class.javaObjectType, LOCK_KEY)
        }
        val s = settings()
        val today = today()
        val windowTo = DueLeadPolicy.windowEnd(today, s.lookaheadMonths)
        val by = actor.actorIdOrSystem()
        if (!s.enabled && !dryRun && trigger == "MANUAL") {
            throw DomainException(SalCodes.DUE_LEAD_DISABLED, "점검 도래 자동 등록이 꺼져 있습니다(설정에서 켜야 실행)")
        }
        val runId: UUID? = if (dryRun) null else UuidV7.next()
        if (runId != null) {
            // 근거 행이 run_id 를 참조하므로 실행 기록을 먼저 넣고, 끝에 건수를 채운다
            sal.jdbc().update("""
                    INSERT INTO sal.due_auto_lead_run(id, trigger_type, enabled, window_from, window_to, lookahead_months,
                                                      started_at, actor_id)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)""".trimIndent(),
                runId, trigger, s.enabled, SalJdbc.d(today), SalJdbc.d(windowTo), s.lookaheadMonths,
                Timestamp.from(clock.instant()), by)
        }
        val counts = mutableMapOf<Decision, Int>()
        Decision.entries.forEach { counts[it] = 0 }
        val items = mutableListOf<Map<String, Any?>>()
        if (s.enabled || dryRun) {
            val allowed = s.inspectionTypes.toSet()
            for (d in fac.duesBetween(today, windowTo)) {
                val item = judge(d, allowed, today, s.lookaheadMonths, runId)
                val decision = item["decision"] as Decision
                counts[decision] = counts.getValue(decision) + 1
                items.add(item)
            }
        }
        val summary = mutableMapOf<String, Any?>()
        summary["runId"] = runId
        summary["trigger"] = trigger
        summary["dryRun"] = dryRun
        summary["enabled"] = s.enabled
        summary["windowFrom"] = today
        summary["windowTo"] = windowTo
        summary["lookaheadMonths"] = s.lookaheadMonths
        summary["candidates"] = items.size
        summary["created"] = counts[Decision.CREATE]
        summary["enriched"] = counts[Decision.ENRICH]
        summary["skippedOpen"] = counts[Decision.SKIP_OPEN]
        summary["skippedContracted"] = counts[Decision.SKIP_CONTRACTED]
        summary["skippedDuplicate"] = counts[Decision.SKIP_DUPLICATE]
        summary["skippedType"] = counts[Decision.SKIP_TYPE]
        if (runId != null) {
            sal.jdbc().update("""
                    UPDATE sal.due_auto_lead_run
                       SET candidates = ?, created = ?, enriched = ?, skipped_open = ?, skipped_contracted = ?,
                           skipped_duplicate = ?, skipped_type = ?, finished_at = ?
                     WHERE id = ?""".trimIndent(),
                items.size, counts[Decision.CREATE], counts[Decision.ENRICH], counts[Decision.SKIP_OPEN],
                counts[Decision.SKIP_CONTRACTED], counts[Decision.SKIP_DUPLICATE], counts[Decision.SKIP_TYPE],
                Timestamp.from(clock.instant()), runId)
            if (s.enabled) {
                audit.append("SAL", AuditLog.Action.CREATE, "due-auto-lead-run", runId, null, summary)
            }
        }
        summary["items"] = items
        return summary
    }

    /** 후보 1건 판정 + (dryRun 이 아니면) 등록 · 보강 */
    private fun judge(d: DueOutlook, allowed: Set<String>, today: LocalDate, months: Int,
                      runId: UUID?): Map<String, Any?> {
        val key = DueLeadPolicy.idempotencyKey(d.buildingId, d.inspectionType, d.dueDate)
        val existing: Map<String, Any?>? = sal.jdbc().queryForList("""
                SELECT o.id, o.opp_no, o.client_id, (a.id IS NOT NULL) AS has_evidence
                  FROM sal.opportunity o LEFT JOIN sal.due_auto_lead a ON a.opportunity_id = o.id
                 WHERE o.source = 'DUE_SOON' AND o.deleted_at IS NULL
                   AND o.facility_id = ? AND o.due_inspection_type = ? AND o.due_date = ?""".trimIndent(),
            d.buildingId, d.inspectionType, SalJdbc.d(d.dueDate)).firstOrNull()
        val won = sal.jdbc().queryForObject("""
                SELECT EXISTS (SELECT 1 FROM sal.opportunity o
                                WHERE o.facility_id = ? AND o.deleted_at IS NULL AND o.stage = 'WON')
                    OR EXISTS (SELECT 1 FROM sal.contract c JOIN sal.opportunity o ON o.id = c.opportunity_id
                                WHERE o.facility_id = ? AND c.deleted_at IS NULL
                                  AND c.status IN ('DRAFT','PENDING','APPROVED','ACTIVE') AND c.end_date >= ?)""".trimIndent(),
            Boolean::class.javaObjectType, d.buildingId, d.buildingId, SalJdbc.d(today)) == true
        val open: Map<String, Any?>? = sal.jdbc().queryForList("""
                SELECT id, opp_no, stage FROM sal.opportunity
                 WHERE facility_id = ? AND deleted_at IS NULL AND stage NOT IN ('WON','LOST','DROPPED','CONTRACTED')
                 ORDER BY created_at LIMIT 1""".trimIndent(), d.buildingId).firstOrNull()
        val decision = DueLeadPolicy.decide(DueLeadPolicy.Facts(d.inspectionType, d.dueStatus, allowed,
            existing != null, existing?.get("has_evidence") == true, won, open != null))

        val pastContracts = sal.jdbc().queryForObject("""
                SELECT (SELECT count(*) FROM sal.contract c JOIN sal.opportunity o ON o.id = c.opportunity_id
                         WHERE o.facility_id = ? AND c.deleted_at IS NULL AND c.status IN ('ACTIVE','COMPLETED'))
                     + (SELECT count(*) FROM sal.performance_record p WHERE p.facility_id = ?)""".trimIndent(),
            Int::class.javaObjectType, d.buildingId, d.buildingId) ?: 0
        val dueDate: LocalDate = d.dueDate!! // fac.inspection_due.due_date NOT NULL
        val daysLeft = DueLeadPolicy.daysLeft(today, dueDate)
        val reason = DueLeadPolicy.reason(DueLeadPolicy.Basis(d.inspectionType, dueDate, daysLeft,
            d.baseDate ?: d.lastPerformedOn, if (d.baseDate != null) d.basisFrom ?: d.inspectionType else d.lastPerformedType,
            d.latestGrade, d.cycleMonths, d.lawCode, d.facilityClass, d.ruleCode, d.dueBasis,
            d.atomPerformedCount, pastContracts, d.ruleVerified))

        val item = mutableMapOf<String, Any?>()
        item["decision"] = decision
        item["idempotencyKey"] = key
        item["buildingId"] = d.buildingId
        item["buildingName"] = buildingLabel(d)
        item["clientId"] = d.ownerClientId
        item["inspectionType"] = d.inspectionType
        item["dueDate"] = d.dueDate
        item["daysLeft"] = daysLeft
        item["dueStatus"] = d.dueStatus
        item["grade"] = d.latestGrade
        item["reason"] = reason
        item["relation"] = DueLeadPolicy.relation(d.atomPerformedCount, pastContracts)
        item["opportunityId"] = existing?.get("id") ?: open?.get("id")
        item["oppNo"] = existing?.get("opp_no") ?: open?.get("opp_no")
        if (runId == null || (decision != Decision.CREATE && decision != Decision.ENRICH)) {
            return item
        }
        val oppId: UUID
        val origin: String
        if (decision == Decision.CREATE) {
            val id = UuidV7.next()
            val no = sal.nextDocNo("OPP", today.year)
            val n = sal.jdbc().update("""
                    INSERT INTO sal.opportunity(id, opp_no, source, client_id, facility_id, due_inspection_type, due_date,
                                                service_type, title, stage, expected_close, created_by, updated_by)
                    VALUES (?, ?, 'DUE_SOON', ?, ?, ?, ?, ?, ?, 'LEAD', ?, ?, ?)
                    ON CONFLICT (facility_id, due_inspection_type, due_date) WHERE source = 'DUE_SOON' AND deleted_at IS NULL
                    DO NOTHING""".trimIndent(),
                id, no, clientOrNull(d.ownerClientId), d.buildingId, d.inspectionType, SalJdbc.d(d.dueDate),
                DueLeadPolicy.serviceTypeOf(d.inspectionType), title(d), SalJdbc.d(d.dueDate), CurrentActor.SYSTEM,
                CurrentActor.SYSTEM)
            if (n == 0) {
                item["decision"] = Decision.SKIP_DUPLICATE // 동시 실행에서 먼저 들어간 행
                return item
            }
            sal.jdbc().update("""
                    INSERT INTO sal.opportunity_stage_history(opportunity_id, from_stage, to_stage, changed_by, changed_at, note)
                    VALUES (?, NULL, 'LEAD', ?, ?, ?)""".trimIndent(), id, CurrentActor.SYSTEM,
                Timestamp.from(clock.instant()), "점검 도래 자동 등록 — $reason")
            oppId = id
            origin = "CREATED"
            item["oppNo"] = no
        } else {
            oppId = existing!!["id"] as UUID
            origin = "ENRICHED"
            val client = clientOrNull(d.ownerClientId)
            if (existing["client_id"] == null && client != null) {
                sal.jdbc().update("""
                        UPDATE sal.opportunity SET client_id = ?, version = version + 1, updated_at = now(), updated_by = ?
                         WHERE id = ? AND client_id IS NULL""".trimIndent(), client, CurrentActor.SYSTEM, oppId)
            }
        }
        val ev = evidence(d, today, months, daysLeft, pastContracts)
        val inserted = sal.jdbc().update("""
                INSERT INTO sal.due_auto_lead(id, idempotency_key, opportunity_id, run_id, origin, building_id, client_id,
                    inspection_type, due_date, days_left, lookahead_months, base_date, basis_from, due_basis,
                    last_inspected_on, last_inspection_type, grade, grade_performed_on, law_code, facility_class, rule_code,
                    cycle_months, legal_reference, atom_performed_count, last_atom_performed_on, past_contracts, relation,
                    reason, evidence)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb)
                ON CONFLICT DO NOTHING""".trimIndent(),
            UuidV7.next(), key, oppId, runId, origin, d.buildingId, clientOrNull(d.ownerClientId), d.inspectionType,
            SalJdbc.d(d.dueDate), daysLeft.toInt(), months, SalJdbc.d(d.baseDate), d.basisFrom, d.dueBasis,
            SalJdbc.d(d.lastPerformedOn), d.lastPerformedType, d.latestGrade, SalJdbc.d(d.gradePerformedOn), d.lawCode,
            d.facilityClass, d.ruleCode, d.cycleMonths, d.legalReference, d.atomPerformedCount,
            SalJdbc.d(d.lastAtomPerformedOn), pastContracts, item["relation"], reason, om.writeValueAsString(ev))
        if (inserted == 0) {
            item["decision"] = Decision.SKIP_DUPLICATE
            return item
        }
        item["opportunityId"] = oppId
        return item
    }

    private fun evidence(d: DueOutlook, today: LocalDate, months: Int, daysLeft: Long, pastContracts: Int):
        Map<String, Any?> {
        val m = mutableMapOf<String, Any?>()
        m["computedOn"] = today.toString()
        m["windowTo"] = DueLeadPolicy.windowEnd(today, months).toString()
        m["lookaheadMonths"] = months
        m["dueId"] = d.dueId?.toString()
        m["dueStatus"] = d.dueStatus
        m["dueDate"] = d.dueDate?.toString()
        m["daysLeft"] = daysLeft
        m["baseDate"] = d.baseDate?.toString()
        m["basisFrom"] = d.basisFrom
        m["dueBasis"] = d.dueBasis
        m["lawCode"] = d.lawCode
        m["facilityClass"] = d.facilityClass
        m["ruleCode"] = d.ruleCode
        m["cycleMonths"] = d.cycleMonths
        m["legalReference"] = d.legalReference
        m["ruleVerified"] = d.ruleVerified
        m["ruleSourceUrl"] = d.ruleSourceUrl
        m["latestGrade"] = d.latestGrade
        m["gradePerformedOn"] = d.gradePerformedOn?.toString()
        m["lastPerformedOn"] = d.lastPerformedOn?.toString()
        m["lastPerformedType"] = d.lastPerformedType
        m["atomPerformedCount"] = d.atomPerformedCount
        m["lastAtomPerformedOn"] = d.lastAtomPerformedOn?.toString()
        m["pastContracts"] = pastContracts
        m["source"] = "fac::api FacDueOutlookApi (fac.inspection_due · inspection_cycle_rule · grade_history)"
        return m
    }

    // ------------------------------------------------------------------ 조회

    @Transactional(readOnly = true)
    fun runs(limit: Int): List<Map<String, Any?>> =
        sal.jdbc().queryForList("""
                SELECT id, trigger_type AS "trigger", enabled, window_from AS "windowFrom", window_to AS "windowTo",
                       lookahead_months AS "lookaheadMonths", candidates, created, enriched, skipped_open AS "skippedOpen",
                       skipped_contracted AS "skippedContracted", skipped_duplicate AS "skippedDuplicate",
                       skipped_type AS "skippedType", started_at AS "startedAt", finished_at AS "finishedAt",
                       actor_id AS "actorId"
                  FROM sal.due_auto_lead_run ORDER BY started_at DESC, id DESC LIMIT ?""".trimIndent(),
            Math.min(Math.max(limit, 1), 100))

    /** GET /opportunities/{id}/due-evidence — 자동 등록 근거(없으면 404) */
    @Transactional(readOnly = true)
    fun evidenceOf(opportunityId: UUID?): Map<String, Any?> {
        sal.get("opportunity", opportunityId)
        val r = sal.jdbc().queryForList("SELECT * FROM sal.due_auto_lead WHERE opportunity_id = ?", opportunityId)
            .firstOrNull() ?: throw DomainException(SalCodes.NOT_FOUND, "점검 도래 자동 등록 근거 없음: $opportunityId")
        val m = mutableMapOf<String, Any?>()
        m["opportunityId"] = r["opportunity_id"]
        m["idempotencyKey"] = r["idempotency_key"]
        m["origin"] = r["origin"]
        m["runId"] = r["run_id"]
        m["buildingId"] = r["building_id"]
        m["clientId"] = r["client_id"]
        m["inspectionType"] = r["inspection_type"]
        m["dueDate"] = SalJdbc.localDate(r["due_date"])
        m["daysLeftAtRegistration"] = r["days_left"]
        m["lookaheadMonths"] = r["lookahead_months"]
        m["baseDate"] = SalJdbc.localDate(r["base_date"])
        m["basisFrom"] = r["basis_from"]
        m["dueBasis"] = r["due_basis"]
        m["lastInspectedOn"] = SalJdbc.localDate(r["last_inspected_on"])
        m["lastInspectionType"] = r["last_inspection_type"]
        m["grade"] = r["grade"]?.toString()
        m["gradePerformedOn"] = SalJdbc.localDate(r["grade_performed_on"])
        m["lawCode"] = r["law_code"]
        m["facilityClass"] = r["facility_class"]
        m["ruleCode"] = r["rule_code"]
        m["cycleMonths"] = r["cycle_months"]
        m["legalReference"] = r["legal_reference"]
        m["atomPerformedCount"] = r["atom_performed_count"]
        m["lastAtomPerformedOn"] = SalJdbc.localDate(r["last_atom_performed_on"])
        m["pastContracts"] = r["past_contracts"]
        m["relation"] = r["relation"]
        m["reason"] = r["reason"]
        m["evidence"] = om.readTree(r["evidence"].toString())
        m["createdAt"] = r["created_at"]
        return m
    }

    // ------------------------------------------------------------------ 도우미

    private fun clientOrNull(clientId: UUID?): UUID? {
        if (clientId == null) {
            return null
        }
        val n = sal.jdbc().queryForObject("SELECT count(*) FROM core.client WHERE id = ?", Int::class.javaObjectType,
            clientId)
        return if (n != null && n > 0) clientId else null
    }

    /** 화이트리스트(INSPECTION_TYPES)로 검증한 값만 — PostgreSQL 배열 리터럴 */
    private fun pgArray(values: List<String>): String = values.joinToString(",", "{", "}")

    private fun toSettings(r: Map<String, Any?>): Settings {
        val arr = r["inspection_types"]
        val types: List<String> = when (arr) {
            is SqlArray -> (arr.array as Array<*>).map { it.toString() }
            is Array<*> -> arr.map { it.toString() }
            else -> DueLeadPolicy.INSPECTION_TYPES
        }
        return Settings(r["enabled"] == true, (r["lookahead_months"] as Number).toInt(),
            DueLeadPolicy.INSPECTION_TYPES.filter { types.contains(it) }, (r["version"] as Number).toLong(),
            r["updated_at"], r["updated_by"] as UUID?)
    }

    companion object {
        private const val LOCK_KEY = "sal.due-auto-lead"

        @JvmStatic
        fun view(s: Settings): Map<String, Any?> {
            val m = mutableMapOf<String, Any?>()
            m["enabled"] = s.enabled
            m["lookaheadMonths"] = s.lookaheadMonths
            m["inspectionTypes"] = s.inspectionTypes
            m["availableInspectionTypes"] = DueLeadPolicy.INSPECTION_TYPES
            m["version"] = s.version
            m["updatedAt"] = s.updatedAt
            m["updatedBy"] = s.updatedBy
            return m
        }

        private fun buildingLabel(d: DueOutlook): String {
            val dong = d.dongName
            return if (dong == null || dong.isEmpty()) d.buildingName ?: "" else "${d.buildingName} $dong"
        }

        private fun title(d: DueOutlook): String {
            val t = "점검 도래 자동 등록: %s %s (%s)".format(buildingLabel(d), DueLeadPolicy.typeLabel(d.inspectionType),
                d.dueDate)
            return if (t.length <= 300) t else t.substring(0, 300)
        }
    }
}
