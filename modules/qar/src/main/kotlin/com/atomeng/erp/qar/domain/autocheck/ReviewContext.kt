package com.atomeng.erp.qar.domain.autocheck

import com.atomeng.common.core.text.isBlankJava
import com.atomeng.common.core.text.trimJava
import com.atomeng.erp.rpt.api.RptRevisionQuery.Block
import com.atomeng.erp.rpt.api.RptRevisionQuery.Defect
import com.atomeng.erp.rpt.api.RptRevisionQuery.RevisionContent
import com.atomeng.erp.rpt.api.RptRevisionQuery.Section
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Optional
import java.util.UUID

/**
 * 라운드 대상 리비전의 읽기 전용 검토 컨텍스트 (설계 B1 ReviewContext). RPT 내용은 rpt::api `RptRevisionQuery.content`
 * 로만 받고, HRQ 자격 · FLD 사진 · FAC 이력 · 재료시험 같은 원천은 [ExternalEvidence](null = 미연동)로 받는다.
 *
 * @param asOf 실행 기준일(제출일) — 규칙 세트 선택 · 날짜 규칙 기준
 */
@JvmRecord
data class ReviewContext(val content: RevisionContent, val asOf: LocalDate?, val evidence: ExternalEvidence) {

    /** 원천 데이터(다른 모듈) — 각 필드 null 이면 해당 원천 미연동 */
    @JvmRecord
    data class ExternalEvidence(
        val qualifications: List<Qualification>?,
        val photos: List<Photo>?,
        val gradeHistory: GradeHistory?,
        val materialTests: Map<String, Int>?,
    ) {
        companion object {
            @JvmField
            val NONE: ExternalEvidence = ExternalEvidence(null, null, null, null)
        }
    }

    @JvmRecord
    data class Qualification(val employeeId: UUID?, val role: String?, val valid: Boolean, val reason: String?)

    @JvmRecord
    data class Photo(val photoNo: String?, val defectId: String?, val takenOn: LocalDate?, val sha256: String?)

    /** previousGrade = 직전 회차 확정 등급(없으면 null), repairsSince = 그 이후 보수보강 이력 수 */
    @JvmRecord
    data class GradeHistory(val previousGrade: String?, val previousOn: LocalDate?, val repairsSince: Int)

    /** 결함물량표 행(ch4.quantities): 동 · 층 · 부재 · 결함 · 개소 · 길이(m) · 면적(m²) */
    @JvmRecord
    data class QuantityRow(
        val index: Int,
        val buildingCode: String?,
        val floorCode: String?,
        val memberType: String?,
        val defectType: String?,
        val count: String?,
        val lengthM: String?,
        val areaM2: String?,
    ) {
        fun key(): String = "$buildingCode/$floorCode/$memberType/$defectType"
    }

    // Java 판 content.revision().revisionId() · reportType() — revision 이 null 이면 같은 NPE
    fun revisionId(): UUID? = content.revision!!.revisionId

    fun reportType(): String? = content.revision!!.reportType

    /** 리비전 언어(ko · en · vi · ru). null = 언어 열 이전 · 단위 시험 픽스처 → ko 로 본다 */
    fun language(): String? = content.language

    fun sections(): List<Section> = content.sections

    fun blocks(): List<Block> {
        val out = mutableListOf<Block>()
        content.sections.forEach { s -> out.addAll(s.blocks) }
        return out
    }

    // Java 판 b.blockId().equals(..) · s.sectionKey().equals(..) — null 이면 NPE. 같은 동작으로 !!
    fun block(blockId: UUID?): Optional<Block> = blocks().stream().filter { b -> b.blockId!!.equals(blockId) }.findFirst()

    fun section(key: String?): Optional<Section> =
        content.sections.stream().filter { s -> s.sectionKey!!.equals(key) }.findFirst()

    fun defects(): List<Defect> = content.defects

    fun quantityTable(): Optional<Block> =
        section(QUANTITY_SECTION).flatMap { s -> s.blocks.stream().filter { b -> "TABLE" == b.kind }.findFirst() }

    /**
     * 물량표 행. 동 · 층 · 부재 · 결함은 언어와 무관한 코드로 둔다: 다국어 보고서(en · vi · ru)는 칸에 번역 용어를 쓰고
     * 코드를 rpt::api `Block.rowCodes` 에 같이 싣는다 → 그 코드를 쓴다. rowCodes 가 없거나 행 수가 다르면(ko · 예전 리비전)
     * 칸 값이 곧 코드다(예전과 같음). 개소 · 길이 · 면적은 언제나 칸 값(2026-12-04 묶음 W — en 리비전 AC-NUM-002 오탐 수정).
     */
    fun quantityRows(): List<QuantityRow> {
        val out = mutableListOf<QuantityRow>()
        quantityTable().ifPresent { t ->
            val codes = if (t.rowCodes.size == t.rows.size && t.rowCodes.all { it.size >= 4 }) t.rowCodes else null
            var i = 0
            for (r in t.rows) {
                if (r.size >= 7) {
                    val k = codes?.get(i) ?: r
                    out.add(QuantityRow(i, k[0], k[1], k[2], k[3], r[4], r[5], r[6]))
                }
                i++
            }
        }
        return out
    }

    /** 블록 전체 앵커(SECTION 단위보다 정밀, 텍스트 범위 없음) */
    fun blockAnchor(b: Block): Map<String, Any?> {
        val a = mutableMapOf<String, Any?>()
        a["type"] = "BLOCK"
        a["revisionId"] = revisionId()
        a["sectionKey"] = b.sectionKey
        a["blockId"] = b.blockId
        return a
    }

    fun textAnchor(b: Block, start: Int, end: Int): Map<String, Any?> {
        val a = mutableMapOf<String, Any?>()
        a["type"] = "TEXT_RANGE"
        a["revisionId"] = revisionId()
        a["sectionKey"] = b.sectionKey
        a["blockId"] = b.blockId
        a["start"] = start
        a["end"] = end
        a["quote"] = b.text!!.substring(start, end)   // Java 판도 역참조(NPE 같음)
        return a
    }

    fun sectionAnchor(sectionKey: String?): Map<String, Any?> {
        val a = mutableMapOf<String, Any?>()
        a["type"] = "SECTION"
        a["revisionId"] = revisionId()
        a["sectionKey"] = sectionKey
        return a
    }

    fun quantityCellRef(r: QuantityRow, field: String): Map<String, Any?> {
        val s = mutableMapOf<String, Any?>()
        s["kind"] = "quantityTable"
        s["row"] = r.index
        s["key"] = r.key()
        s["field"] = field
        return s
    }

    companion object {
        const val QUANTITY_SECTION = "ch4.quantities"

        @JvmStatic
        fun defectRef(defectId: String?): Map<String, Any?> {
            val s = mutableMapOf<String, Any?>()
            s["kind"] = "defect"
            s["id"] = defectId
            return s
        }

        @JvmStatic
        fun num(s: String?): BigDecimal? = try {
            if (s == null || s.isBlankJava()) null else BigDecimal(s.trimJava())
        } catch (e: NumberFormatException) {
            null
        }
    }
}
