package com.atomeng.erp.sal.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.sal.adapter.out.persistence.SalJdbc
import com.atomeng.erp.sal.domain.SalCodes
import com.atomeng.erp.sal.domain.qual.QualificationScorer
import com.atomeng.erp.sal.domain.qual.QualificationScorer.CompanySnapshot
import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.util.UUID
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 적격심사 시뮬레이션 · 실적 원천 (FR-SAL-006, BR-SAL-014, 01-IMPL Step 12 · 데이터 이관).
 * 수행능력 실적 금액은 sal.performance_record 만 사용한다(core.project · 견적 · 계약은 보지 않음):
 * 같은 용역 종류 · 공고일 기준 최근 N년(규칙 similarYears, 기본 5) 준공분의 Σ amount_krw × joint_share/100.
 * 실적증명서 번호(cert_no)는 유일 — 이관 시 중복 행은 넣지 않고 리포트로 돌려준다(TC-SAL-041).
 */
@Service
class QualificationService(
    private val sal: SalJdbc,
    private val scorer: QualificationScorer,
    private val audit: AuditLog,
    private val actor: CurrentActor,
    private val om: ObjectMapper,
) {

    @JvmRecord
    data class Simulate(val criteriaCode: String?, val noticeDate: LocalDate?, val estPrice: BigDecimal?,
                        val serviceType: String?, val bidRates: List<BigDecimal>?, val engineersQualified: Int?,
                        val engineersRequired: Int?, val creditGrade: String?, val disabledStandardWorkplace: Boolean)

    @JvmRecord
    data class PerformanceInput(val certNo: String?, val projectId: UUID?, val facilityId: UUID?,
                                val serviceType: String?, val clientName: String?, val amountKrw: BigDecimal?,
                                val jointShare: BigDecimal?, val startDate: LocalDate?, val endDate: LocalDate?)

    @Transactional
    fun simulate(opportunityId: UUID?, s: Simulate): Map<String, Any?> {
        val opp = sal.get("opportunity", opportunityId)
        var estPrice = s.estPrice
        var noticeDate = s.noticeDate
        val noticeId = SalJdbc.uuid(opp, "bid_notice_id")
        if (noticeId != null) {
            val n = sal.get("bid_notice", noticeId)
            if (estPrice == null) {
                estPrice = SalJdbc.dec(n, "est_price")
            }
            if (noticeDate == null && n["notice_at"] != null) {
                noticeDate = (n["notice_at"] as java.sql.Timestamp).toInstant()
                    .atZone(OpportunityService.SEOUL).toLocalDate()
            }
        }
        if (noticeDate == null) {
            throw DomainException(SalCodes.INVALID, "공고일(noticeDate)이 필요합니다")
        }
        if (s.bidRates == null || s.bidRates.isEmpty()) {
            throw DomainException(SalCodes.INVALID, "투찰률 시나리오(bidRates)가 1개 이상 필요합니다")
        }
        val code = s.criteriaCode ?: "LOCAL_GOV_SERVICE_V2025"
        val rows: List<Map<String, Any?>> = sal.jdbc().queryForList("""
                SELECT id, body::text AS body FROM sal.qual_criteria
                 WHERE criteria_code = ? AND status = 'ACTIVE' AND valid_from <= ? AND (valid_to IS NULL OR valid_to >= ?)
                 ORDER BY valid_from DESC LIMIT 1""".trimIndent(), code, SalJdbc.d(noticeDate), SalJdbc.d(noticeDate))
        if (rows.isEmpty()) {
            throw DomainException(SalCodes.RULE_NOT_FOUND, "적격심사 기준 %s 이(가) %s 에 ACTIVE 가 아닙니다"
                .format(code, noticeDate))
        }
        val criteriaId = SalJdbc.uuid(rows[0], "id")
        val criteria = read(SalJdbc.str(rows[0], "body"))
        val serviceType = s.serviceType ?: SalJdbc.str(opp, "service_type")
        val years = criteria.path("similarYears").asInt(5)
        val fromDate = noticeDate.minusYears(years.toLong())
        val used: List<Map<String, Any?>> = sal.jdbc().queryForList("""
                SELECT cert_no AS "certNo", amount_krw AS "amountKrw", joint_share AS "jointShare", end_date AS "endDate",
                       source, round(amount_krw * joint_share / 100, 0) AS "creditedKrw"
                  FROM sal.performance_record
                 WHERE service_type = ? AND end_date > ? AND end_date <= ? ORDER BY end_date, cert_no""".trimIndent(),
            serviceType, SalJdbc.d(fromDate), SalJdbc.d(noticeDate))
        var similar = BigDecimal.ZERO
        for (r in used) {
            similar = similar.add(SalJdbc.dec(r, "amountKrw")!!.multiply(SalJdbc.dec(r, "jointShare"))
                .divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP))
        }
        val snap = CompanySnapshot(similar, used.size, s.engineersQualified, s.engineersRequired,
            s.creditGrade, s.disabledStandardWorkplace)
        val result = scorer.simulate(criteria, snap, estPrice, s.bidRates)

        val inputs = mutableMapOf<String, Any?>()
        inputs["noticeDate"] = noticeDate.toString()
        inputs["estPrice"] = estPrice
        inputs["serviceType"] = serviceType
        inputs["similarYears"] = years
        inputs["performanceSource"] = "sal.performance_record"
        inputs["performanceRecords"] = used
        inputs["similarAmount"] = similar
        inputs["engineersQualified"] = s.engineersQualified
        inputs["engineersRequired"] = s.engineersRequired
        inputs["creditGrade"] = s.creditGrade
        inputs["disabledStandardWorkplace"] = s.disabledStandardWorkplace
        val items: List<Map<String, Any?>> = result.capability.items.stream().map { QualificationScorer.view(it) }.toList()
        val scenarios = mutableListOf<Map<String, Any?>>()
        result.scenarios.forEach { sc ->
            val m = mutableMapOf<String, Any?>()
            m["bidRate"] = sc.bidRate
            m["priceScore"] = sc.priceScore
            m["total"] = sc.total
            m["pass"] = sc.pass
            m["belowLowerLimit"] = sc.belowLowerLimit
            scenarios.add(m)
        }
        val id = UuidV7.next()
        sal.jdbc().update("""
                INSERT INTO sal.qual_simulation(id, opportunity_id, criteria_id, inputs, capability_scores, scenarios,
                                                selected_bid_rate, created_by)
                VALUES (?, ?, ?, ?::jsonb, ?::jsonb, ?::jsonb, ?, ?)""".trimIndent(),
            id, opportunityId, criteriaId, json(inputs), json(java.util.Map.of("items", items,
                "total", result.capability.total)), json(scenarios), result.recommendedBidRate,
            actor.actorIdOrSystem())
        val m = mutableMapOf<String, Any?>()
        m["id"] = id
        m["opportunityId"] = opportunityId
        m["criteriaCode"] = result.criteriaCode
        m["passScore"] = result.passScore
        m["lowerLimitRate"] = result.lowerLimitRate
        m["inputs"] = inputs
        m["capability"] = java.util.Map.of("items", items, "total", result.capability.total)
        m["scenarios"] = scenarios
        m["recommendedBidRate"] = result.recommendedBidRate
        m["notice"] = result.notice
        return m
    }

    /**
     * 실적 이관(MIGRATED) — cert_no 유일: DB 기존 · 같은 배치 안 중복은 거부하고 리포트(TC-SAL-041). 나머지는 넣는다.
     */
    @Transactional
    fun importRecords(rows: List<PerformanceInput>, source: String?): Map<String, Any?> {
        val src = source ?: "MIGRATED"
        val by = actor.actorIdOrSystem()
        val inserted = mutableListOf<String?>()
        val rejected = mutableListOf<Map<String, Any?>>()
        val seen = hashSetOf<String>()
        for (r in rows) {
            var reason = validate(r)
            if (reason == null && r.certNo != null && !seen.add(r.certNo)) {
                reason = "DUPLICATE_IN_BATCH"
            }
            if (reason != null) {
                rejected.add(java.util.Map.of("certNo", r.certNo.toString(), "reason", reason))
                continue
            }
            val n = sal.jdbc().update("""
                    INSERT INTO sal.performance_record(id, cert_no, project_id, facility_id, service_type, client_name,
                                                       amount_krw, joint_share, start_date, end_date, source, created_by)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) ON CONFLICT (cert_no) DO NOTHING""".trimIndent(),
                UuidV7.next(), r.certNo, r.projectId, r.facilityId, r.serviceType, r.clientName,
                r.amountKrw, r.jointShare ?: BigDecimal.valueOf(100),
                SalJdbc.d(r.startDate), SalJdbc.d(r.endDate), src, by)
            if (n == 1) {
                inserted.add(r.certNo)
            } else {
                rejected.add(java.util.Map.of<String, Any?>("certNo", r.certNo, "reason", "DUPLICATE_CERT_NO"))
            }
        }
        val report = mutableMapOf<String, Any?>()
        report["source"] = src
        report["requested"] = rows.size
        report["inserted"] = inserted.size
        report["rejected"] = rejected
        audit.append("SAL", AuditLog.Action.CREATE, "performance-import", UuidV7.next(), null,
            java.util.Map.of("requested", rows.size, "inserted", inserted.size, "rejected", rejected.size))
        return report
    }

    fun performanceRecords(serviceType: String?): List<Map<String, Any?>> =
        sal.jdbc().queryForList("""
                SELECT id, cert_no AS "certNo", service_type AS "serviceType", client_name AS "clientName",
                       amount_krw AS "amountKrw", joint_share AS "jointShare", start_date AS "startDate",
                       end_date AS "endDate", source FROM sal.performance_record
                 WHERE (?::text IS NULL OR service_type = ?::text) ORDER BY end_date DESC, cert_no LIMIT 500""".trimIndent(),
            serviceType, serviceType)

    private fun read(s: String?): JsonNode {
        try {
            return om.readTree(s)
        } catch (e: JsonProcessingException) {
            throw DomainException(SalCodes.RULE_INVALID, "적격심사 기준 JSON 오류")
        }
    }

    private fun json(o: Any?): String {
        try {
            return om.writeValueAsString(o)
        } catch (e: JsonProcessingException) {
            throw DomainException(SalCodes.INVALID, "JSON 직렬화 오류")
        }
    }

    companion object {
        private fun validate(r: PerformanceInput): String? {
            if (r.serviceType == null || r.clientName == null || r.amountKrw == null || r.startDate == null ||
                r.endDate == null) {
                return "MISSING_FIELD"
            }
            if (r.endDate.isBefore(r.startDate)) {
                return "INVALID_PERIOD"
            }
            if (r.jointShare != null && (r.jointShare.signum() <= 0 || r.jointShare.compareTo(BigDecimal.valueOf(100)) > 0)) {
                return "INVALID_JOINT_SHARE"
            }
            return null
        }
    }
}
