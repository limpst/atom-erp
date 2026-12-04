package com.atomeng.erp.cst.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.erp.cst.api.CstSubscriptionContracts.SalContractSigned
import com.atomeng.erp.cst.api.CstSubscriptionContracts.SalContractSigned.EstimateLine
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.UUID
import org.slf4j.LoggerFactory
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 계약 체결 → 실행예산 Rev.0 초안 (FR-CST-001, 설계 08 A3.2-1 · B5.1, TC-CST-01, 08-IMPL Step 4 일부).
 * - 멱등: 이벤트 단위는 core.processed_event(cst.budget-drafter), 업무 단위는 "프로젝트에 예산 Rev 가 이미 있으면 생성 안 함"
 *   (같은 계약의 이벤트가 다른 eventId 로 다시 와도 1건)
 * - WBS: 견적 공종(workItem)마다 1노드(가중치 = 공종 인건비 비율, 합 100), 경비는 90-EXPENSE 노드(가중치 0)
 * - 라인: LABOR = 공종 × 등급 인·일 × 견적 노임단가(등급은 HRQ 코드로 변환 ⚠️ 매핑 확인 필요), 경비 = 항목 → 원가요소
 * - BAC = 라인 합(직접인건비 + 직접경비). 제경비 · 기술료는 가격 구성요소라 실행예산 라인에 넣지 않는다.
 *   낙찰률 조정안 · WBS 템플릿 6종 · cst.budget.drafted 알림은 후속(Step 2·4)
 */
@Service
class BudgetDraftService(private val jdbc: JdbcTemplate, private val audit: AuditLog) {

    /** @return 만든 budget_revision id (이미 있으면 null) */
    @Transactional
    fun draftFromContract(e: SalContractSigned): UUID? {
        // 프로젝트 행 잠금 → 같은 프로젝트 초안 생성 직렬화
        val project = jdbc.queryForList("SELECT id FROM core.project WHERE id = ? FOR UPDATE", UUID::class.java,
            e.projectId)
        if (project.isEmpty()) {
            throw IllegalStateException("sal.contract.signed 의 프로젝트가 없습니다: " + e.projectId)
        }
        val existing: Int? = jdbc.queryForObject("SELECT count(*) FROM cst.budget_revision WHERE project_id = ?",
            Int::class.javaObjectType, e.projectId)
        if (existing != null && existing > 0) {
            log.info("실행예산 초안 생략(이미 있음): project={} contract={}", e.projectNo, e.contractId)
            return null
        }
        val lines: List<EstimateLine> = e.estimateLines ?: java.util.List.of()
        val laborByItem = LinkedHashMap<String?, BigDecimal>()
        for (l in lines) {
            if ("LABOR" == l.lineType) {
                laborByItem.merge(l.workItem, nz(l.amount)) { a, b -> a.add(b) }
            }
        }
        val hasExpense = lines.stream().anyMatch { l -> "EXPENSE" == l.lineType }
        val laborTotal = laborByItem.values.stream().reduce(BigDecimal.ZERO) { a, b -> a.add(b) }
        val by = CurrentActor.SYSTEM
        val wbs = LinkedHashMap<String?, UUID?>()
        val items = ArrayList<String?>(laborByItem.keys)
        var assigned = BigDecimal.ZERO
        for (i in items.indices) {
            val wi = items[i]
            val weight: BigDecimal = if (i == items.size - 1) BigDecimal.valueOf(100).subtract(assigned)
            else if (laborTotal.signum() == 0) BigDecimal.ZERO
            else laborByItem[wi]!!.multiply(BigDecimal.valueOf(100)).divide(laborTotal, 2, RoundingMode.HALF_UP)
            assigned = assigned.add(weight)
            val id = UuidV7.next()
            jdbc.update("""
                    INSERT INTO cst.wbs_node(id, project_id, code, name, weight_pct, milestone_event, sort_order)
                    VALUES (?, ?, ?, ?, ?, ?, ?) ON CONFLICT (project_id, code) DO NOTHING""".trimIndent(), id, e.projectId,
                "%02d-%s".format((i + 1) * 10, wi), WORK_NAME.getOrDefault(wi, wi), weight.max(BigDecimal.ZERO),
                MILESTONE[wi], (i + 1) * 10)
            wbs[wi] = wbsId(e.projectId, "%02d-%s".format((i + 1) * 10, wi))
        }
        if (hasExpense || items.isEmpty()) {
            jdbc.update("""
                    INSERT INTO cst.wbs_node(id, project_id, code, name, weight_pct, sort_order) VALUES (?, ?, '90-EXPENSE',
                           '직접경비', ?, 90) ON CONFLICT (project_id, code) DO NOTHING""".trimIndent(),
                UuidV7.next(), e.projectId, if (items.isEmpty()) BigDecimal.valueOf(100) else BigDecimal.ZERO)
            wbs["__EXPENSE"] = wbsId(e.projectId, "90-EXPENSE")
        }
        val rev = UuidV7.next()
        jdbc.update("""
                INSERT INTO cst.budget_revision(id, project_id, rev_no, status, bac_krw, contract_amount_krw, change_reason,
                                                created_by)
                VALUES (?, ?, 0, 'DRAFT', 0, ?, ?, ?)""".trimIndent(), rev, e.projectId, nz(e.amount),
            "sal.contract.signed 자동 초안(계약 " + e.contractId + ")", by)
        for (l in lines) {
            val labor = "LABOR" == l.lineType
            val w = if (labor) wbs[l.workItem] else wbs["__EXPENSE"]
            val qty = if (labor) nz(l.manDays) else nz(l.quantity)
            val unit = nz(l.unitPrice)
            jdbc.update("""
                    INSERT INTO cst.budget_line(id, revision_id, wbs_id, cost_element, grade_code, qty, unit_cost_krw,
                                                planned_start, planned_end, memo)
                    VALUES (?, ?, ?, ?::cst.cost_element, ?, ?, ?, ?, ?, ?)""".trimIndent(),
                UuidV7.next(), rev, w, if (labor) "LABOR" else ELEMENT.getOrDefault(l.workItem, "OTHER"),
                if (labor && l.grade != null) GRADE[l.grade] else null, qty, unit.setScale(0, RoundingMode.HALF_UP),
                if (e.startDate == null) null else java.sql.Date.valueOf(e.startDate),
                if (e.endDate == null) null else java.sql.Date.valueOf(e.endDate),
                if (labor) "SAL " + l.workItem + "/" + l.grade else "SAL 경비 " + l.workItem)
        }
        jdbc.update("""
                UPDATE cst.budget_revision SET bac_krw = (SELECT coalesce(sum(amount_krw), 0) FROM cst.budget_line
                                                           WHERE revision_id = ?) WHERE id = ?""".trimIndent(), rev, rev)
        audit.append("CST", AuditLog.Action.CREATE, "budget_revision", rev, null,
            java.util.Map.of("projectId", e.projectId!!.toString(), "revNo", 0, "status", "DRAFT", "source",
                "sal.contract.signed", "lines", lines.size))
        return rev
    }

    private fun wbsId(projectId: UUID?, code: String): UUID? =
        jdbc.queryForObject("SELECT id FROM cst.wbs_node WHERE project_id = ? AND code = ?", UUID::class.java,
            projectId, code)

    companion object {
        private val log = LoggerFactory.getLogger(BudgetDraftService::class.java)

        /** SAL 대가 등급 → HRQ 기술자 등급 (⚠️ 코드표 확정 전 가정). Map.of: null 키 조회는 Java 와 같이 NPE */
        @JvmField
        internal val GRADE: Map<String?, String> = java.util.Map.of("SPECIAL", "MASTER", "ADVANCED", "SENIOR",
            "INTERMEDIATE", "INTER", "BEGINNER", "JUNIOR")

        @JvmField
        internal val ELEMENT: Map<String?, String> = java.util.Map.of("TRAVEL", "TRAVEL", "LODGING", "LODGING",
            "VEHICLE", "VEHICLE", "EQUIPMENT_DEPRECIATION", "EQUIP_USE", "EQUIP_USE", "EQUIP_USE", "MATERIAL_TEST",
            "MATERIAL_TEST", "PRINTING", "PRINTING", "DRONE", "DRONE", "SUBCONTRACT", "SUBCONTRACT")

        /**
         * 공종 → 진척 마일스톤 이벤트. 현장조사(FIELD) WBS 는 FLD 조사 완료(`fld.survey.completed`)로 진척 100% 가 된다
         * (`FldSurveyMilestoneListener`). 예전에는 초안이 milestone_event 를 비워 계약으로 생긴 프로젝트의 진척(EV)이 0 이었다.
         */
        @JvmField
        internal val MILESTONE: Map<String?, String> = java.util.Map.of("FIELD", "fld.survey.completed")

        @JvmField
        internal val WORK_NAME: Map<String?, String?> = java.util.Map.of("DATA", "자료수집·분석", "FIELD", "현장조사",
            "TEST", "재료시험", "ANALYSIS", "구조해석", "REPORT", "보고서 작성")

        private fun nz(v: BigDecimal?): BigDecimal = v ?: BigDecimal.ZERO
    }
}
