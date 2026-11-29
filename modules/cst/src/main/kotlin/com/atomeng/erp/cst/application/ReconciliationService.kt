package com.atomeng.erp.cst.application

import com.atomeng.common.core.UuidV7
import com.atomeng.erp.cst.adapter.out.persistence.CstJdbc
import com.atomeng.erp.cst.domain.reconcile.MandayReconciler
import com.atomeng.erp.cst.domain.reconcile.MandayReconciler.CstRow
import com.atomeng.erp.cst.domain.reconcile.MandayReconciler.HrqRow
import com.atomeng.erp.cst.domain.reconcile.MandayReconciler.Key
import com.atomeng.erp.hrq.api.HrqEvents
import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.databind.ObjectMapper
import java.math.BigDecimal
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.NoSuchAlgorithmException
import java.util.HexFormat
import java.util.UUID
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

/**
 * `hrq.manday.closed` 처리 — **대사·잠금 확인 전용** (BR-HRQ-013, 설계 08 B6 콜아웃).
 * 원장에는 절대 쓰지 않는다(이중 집계 방지). HRQ 인·일 vs CST 원장 인·일을 같은 단위로 비교해 기록하고,
 * 회계기간에 HRQ 마감 수신 시각을 남긴다(CST 월 마감 체크리스트 전제). 불일치는 경보 로그 + MISMATCH 기록.
 */
@Service
class ReconciliationService(private val jdbc: CstJdbc, private val om: ObjectMapper) {

    @Transactional(propagation = Propagation.MANDATORY)
    fun onMandayClosed(eventId: UUID?, e: HrqEvents.MandayClosed): MandayReconciler.Result {
        val ym = CstErrors.period(e.yearMonth)
        jdbc.ensurePartition(ym.value())
        val hrq: List<HrqRow> = e.rows.stream().map { r ->
            HrqRow(Key(r.projectId, r.employeeId, r.grade, r.workType), r.mandays)
        }.toList()
        val cst: List<CstRow> = jdbc.laborGroupsForReconciliation(ym.value()).stream().map { m ->
            CstRow(Key(m["project_id"] as UUID?, m["employee_id"] as UUID?, m["grade"] as String?,
                m["work_type"] as String?), m["hours"] as BigDecimal)
        }.toList()
        val r = MandayReconciler.reconcile(hrq, cst)
        if (e.totalMandays != null && e.totalMandays.compareTo(r.hrqTotal) != 0) {
            log.warn("hrq.manday.closed totalMandays({}) 와 행 합계({}) 불일치 ym={}", e.totalMandays, r.hrqTotal, ym)
        }
        val detail = LinkedHashMap<String, Any?>()
        detail["groups"] = r.groups
        detail["eventTotalMandays"] = e.totalMandays
        detail["diffs"] = r.diffs.stream().map { d ->
            java.util.Map.of("projectId", d.key.projectId.toString(),
                "employeeId", d.key.employeeId.toString(), "grade", d.key.grade, "workType", d.key.workType,
                "hrqMandays", d.hrqMandays, "cstMandays", d.cstMandays, "diff", d.diff)
        }.toList()
        val status = if (r.matched) "MATCHED" else "MISMATCH"
        val hash = sha256(om.valueToTree<com.fasterxml.jackson.databind.JsonNode>(e).toString())
        if (!jdbc.insertReconciliation(UuidV7.next(), ym.value(), eventId, hash, r.hrqTotal, r.cstTotal,
                r.diffTotal, status, json(detail))) {
            log.info("hrq.manday.closed {} 같은 마감 내용 재수신 — 대사 기록 생략", ym)
            return r
        }
        jdbc.markHrqClosed(ym.value(), eventId)
        if (!r.matched) {
            log.warn("HRQ↔CST 인·일 대사 불일치 ym={} hrq={} cst={} diffs={}", ym, r.hrqTotal, r.cstTotal,
                r.diffs.size)
        }
        return r
    }

    private fun json(o: Any): String =
        try {
            om.writeValueAsString(o)
        } catch (ex: JsonProcessingException) {
            throw IllegalStateException(ex)
        }

    private companion object {
        val log = LoggerFactory.getLogger(ReconciliationService::class.java)

        fun sha256(s: String): String =
            try {
                HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.toByteArray(StandardCharsets.UTF_8)))
            } catch (ex: NoSuchAlgorithmException) {
                throw IllegalStateException(ex)
            }
    }
}
