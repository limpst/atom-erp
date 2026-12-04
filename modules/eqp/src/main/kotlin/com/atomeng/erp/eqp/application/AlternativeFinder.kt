package com.atomeng.erp.eqp.application

import com.atomeng.erp.eqp.adapter.out.persistence.EqpJdbc
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID
import org.springframework.stereotype.Component

/**
 * 대체 장비 추천 (설계 B7.2, 04-IMPL Step 7). 후보 = 같은 유형 · 사용 가능 상태 · 요청 기간에 활성 예약 없음 ·
 * 기간 시작과 종료일 모두 유효 판정 통과. 점수 = 0.5 × min(종료일 이후 교정 잔여일/365, 1)
 * + 0.3 × (보관 위치 = 기준 위치) + 0.2 × (1 − min(최근 90일 고장 수/3, 1)). 상위 3개.
 */
@Component
class AlternativeFinder(
    private val eqp: EqpJdbc,
    private val validity: CalibrationValidityService,
) {

    fun find(typeId: UUID?, from: LocalDate, to: LocalDate, excludeId: UUID?, projectId: UUID?,
             base: String?): List<Map<String, Any?>> {
        val rows = eqp.jdbc().queryForList(
            """
            SELECT e.id, e.code, e.home_location,
                   (SELECT count(*) FROM eqp.fault f WHERE f.equipment_id = e.id
                       AND f.reported_at > (?::date - 90)) AS faults90
              FROM eqp.equipment e
             WHERE e.type_id = ? AND e.status IN ('AVAILABLE','RESERVED','REGISTERED')
               AND (?::uuid IS NULL OR e.id <> ?::uuid)
               AND NOT EXISTS (SELECT 1 FROM eqp.reservation r WHERE r.equipment_id = e.id
                                 AND r.status IN ('REQUESTED','CONFIRMED','IN_USE','OVERDUE')
                                 AND r.period && daterange(?::date, ?::date + 1))
               AND NOT EXISTS (SELECT 1 FROM eqp.checkout c WHERE c.equipment_id = e.id
                                 AND c.in_at IS NULL AND NOT c.sync_conflict)
             ORDER BY e.code LIMIT 200
            """.trimIndent(), EqpJdbc.d(to), typeId, excludeId, excludeId, EqpJdbc.d(from),
            EqpJdbc.d(to))
        val out: MutableList<MutableMap<String, Any?>> = ArrayList()
        for (r in rows) {
            val id = r["id"] as UUID?
            val vFrom = validity.validate(id, from, projectId)
            val vTo = validity.validate(id, to, projectId)
            if (!vFrom.valid || !vTo.valid) {
                continue
            }
            val calScore = if (vTo.validUntil == null) 1.0
            else Math.min(ChronoUnit.DAYS.between(to, vTo.validUntil) / 365.0, 1.0)
            val loc = if (base != null && base == r["home_location"]) 1.0 else 0.0
            val faults = (r["faults90"] as Number).toDouble()
            val score = 0.5 * Math.max(calScore, 0.0) + 0.3 * loc + 0.2 * (1 - Math.min(faults / 3.0, 1.0))
            val m = LinkedHashMap<String, Any?>()
            m["equipmentId"] = id
            m["code"] = r["code"]
            m["validUntil"] = vTo.validUntil
            m["score"] = Math.round(score * 1000) / 1000.0
            out.add(m)
        }
        out.sortWith(
            Comparator.comparingDouble { m: Map<String, Any?> -> m["score"] as Double }.reversed()
                .thenComparing { m: Map<String, Any?> -> m["code"] as String }
        )
        return if (out.size > 3) java.util.Collections.unmodifiableList(ArrayList(out.subList(0, 3))) else out
    }
}
