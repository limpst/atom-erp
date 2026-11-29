package com.atomeng.erp.rpt.application

import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.aip.api.AipJobApi
import com.atomeng.erp.aip.api.AipServiceCode
import com.atomeng.erp.rpt.api.RptRevisionQuery
import com.atomeng.erp.rpt.domain.RptCodes
import com.fasterxml.jackson.databind.ObjectMapper
import java.math.BigDecimal
import java.time.Duration
import java.util.UUID
import org.springframework.stereotype.Service

/**
 * AI 소견 초안 (설계 06 Step 12 · 11 v0.3 B6/B7.6 — RPT → aip::api REPORT_DRAFT 동기 Job). 리비전 스냅샷 결함을 숫자 집계(facts)로
 * 만들어 보내고, AIP 워커가 근거 검색 → JSON 스키마 강제 생성 → 인용 · 수치 검증기를 통과한 초안만 돌려준다.
 * 결과는 **제안**이며 섹션 본문에 자동 반영하지 않는다(기술자 편집 필수, BR-AIP-001 취지). 워커 미설정 · 장애여도 보고서 작성은 그대로.
 */
@Service
class AiDraftService(
    private val query: RptRevisionQueryService,
    private val access: RptAccess,
    private val aip: AipJobApi,
    private val mapper: ObjectMapper,
) {

    fun draft(revisionId: UUID): Map<String, Any?> {
        val c = query.content(revisionId)
            .orElseThrow { DomainException(RptCodes.NOT_FOUND, "리비전 없음: $revisionId") }
        access.requireProject("rpt:report:update", c.revision!!.projectId)
        val facts = facts(c)
        val words = LinkedHashSet<String>()
        c.defects.forEach { d -> words.add(KO.getOrDefault(d.defectType, "결함")) }
        c.defects.forEach { d ->
            if (d.memberType != null) {
                words.add(d.memberType)
            }
        }
        val payload = mapper.createObjectNode()
        val fj = payload.putObject("facts")
        facts.forEach { (k, v) -> fj.put(k, v) }
        payload.put("query", words.joinToString(" ") + " 소견")
        val r: AipJobApi.SyncResult
        try {
            r = aip.runSync(AipJobApi.SyncRequest(AipServiceCode.REPORT_DRAFT, "RPT", c.revision.projectId,
                "rpt-draft-" + revisionId + "-" + shortHash(c.revision.contentHash), payload, TIMEOUT))
        } catch (e: AipJobApi.AipTimeoutException) {
            throw DomainException(RptCodes.AI_DRAFT_TIMEOUT, "AI 소견 초안 응답 시간 초과")
        } catch (e: AipJobApi.AipUnavailableException) {
            throw DomainException(RptCodes.AI_DRAFT_UNAVAILABLE, "AI 소견 초안 사용 불가: " + e.message)
        }
        val out = r.output!!   // Java 판도 null 이면 out.path 에서 NPE
        val v = LinkedHashMap<String, Any?>()
        v["revisionId"] = revisionId
        v["jobId"] = r.jobId
        v["status"] = out.path("status").asText("FAILED")
        v["draft"] = if (out.path("draft").isMissingNode || out.path("draft").isNull) null else out.get("draft")
        v["errors"] = out.path("errors")
        v["retrievedChunkIds"] = out.path("retrievedChunkIds")
        v["facts"] = facts
        v["model"] = if (r.model == null) null else r.model + "@" + r.modelVersion
        v["replayed"] = r.replayed
        v["suggestionOnly"] = true
        return v
    }

    companion object {
        private val KO: Map<String?, String> = java.util.Map.of("CRACK", "균열", "SPALL", "박리", "EFFLORESCENCE", "백태",
            "REBAR_EXPOSURE", "철근노출", "LEAK", "누수", "SCALING", "박락")
        private val TIMEOUT: Duration = Duration.ofMinutes(3)   // NFR P2 p95 3분

        /** 결함 집계(수치만) — 키 = "{유형}.count" · "crack.max_width_mm" · "{유형}.area_m2" · "defect.count" */
        @JvmStatic
        internal fun facts(c: RptRevisionQuery.RevisionContent): Map<String, BigDecimal> {
            val f = LinkedHashMap<String, BigDecimal>()
            var maxW: BigDecimal? = null
            var total = 0
            for (d in c.defects) {
                total++
                val t = d.defectType?.lowercase() ?: "unknown"
                f.merge("$t.count", BigDecimal.ONE, BigDecimal::add)
                if (d.areaM2 != null) {
                    f.merge("$t.area_m2", d.areaM2, BigDecimal::add)
                }
                if ("CRACK" == d.defectType && d.widthMm != null && (maxW == null || d.widthMm > maxW)) {
                    maxW = d.widthMm
                }
            }
            if (maxW != null) {
                f["crack.max_width_mm"] = maxW
            }
            f["defect.count"] = BigDecimal.valueOf(total.toLong())
            return f
        }

        private fun shortHash(h: String?): String = if (h == null) "none" else h.substring(0, Math.min(16, h.length))
    }
}
