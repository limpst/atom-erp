package com.atomeng.erp.qar

import com.atomeng.erp.qar.domain.Command
import com.atomeng.erp.qar.domain.CommentStatus
import com.atomeng.erp.qar.domain.CommentStatus.ReplyAction
import com.atomeng.erp.qar.domain.ReviewStatus
import com.atomeng.erp.qar.domain.TransitionTable
import com.atomeng.erp.qar.domain.ai.CitationGuard
import com.atomeng.erp.qar.domain.ai.CitationGuard.Citation
import com.atomeng.erp.qar.domain.ai.CitationGuard.Draft
import com.atomeng.erp.qar.domain.anchor.AnchorResolver
import com.atomeng.erp.qar.domain.autocheck.NumberExtractor
import com.atomeng.erp.rpt.api.RptRevisionQuery.Block
import com.atomeng.erp.rpt.api.RptRevisionQuery.Section
import com.fasterxml.jackson.databind.ObjectMapper
import java.math.BigDecimal
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/** 순수 도메인: 전이 표 · 코멘트 상태 · CitationGuard · 앵커 검증/재매핑 · 수치 추출 */
internal class DomainTest {

    @Test
    @DisplayName("B7.1 전이 표: 7 상태 × 9 명령 = 63 조합 중 허용 10건(AI_START · REOPEN_FOR_CORRECTION 포함), 나머지 QAR_STATE")
    fun transitionTable() {
        var allowed = 0
        for (s in ReviewStatus.entries) {
            for (c in Command.entries) {
                if (TransitionTable.find(s, c).isPresent) {
                    allowed++
                }
            }
        }
        assertThat(ReviewStatus.entries.size * Command.entries.size).isEqualTo(63)
        assertThat(allowed).isEqualTo(10).isEqualTo(TransitionTable.all().size)
        assertThat(TransitionTable.find(ReviewStatus.SUBMITTED, Command.AI_START)).isPresent()
        assertThat(TransitionTable.find(ReviewStatus.SUBMITTED, Command.AI_START).get().to).isEqualTo(ReviewStatus.AI_REVIEWING)
        assertThat(TransitionTable.find(ReviewStatus.APPROVED, Command.REOPEN_FOR_CORRECTION)).isPresent()
        TransitionTable.find(ReviewStatus.APPROVED, Command.REOPEN_FOR_CORRECTION).get().let { t ->
            assertThat(t.to).isEqualTo(ReviewStatus.SELF_CHECK)
            assertThat(t.guards).containsExactly(TransitionTable.Guard.CORRECTION_REVISION_EXISTS)
            assertThat(t.effects).contains(TransitionTable.Effect.NEW_ROUND)
        }
        assertThat(TransitionTable.find(ReviewStatus.SELF_CHECK, Command.SUBMIT).orElseThrow().guards)
            .contains(TransitionTable.Guard.NO_BLOCKING, TransitionTable.Guard.CHECKLIST_SELF_COMPLETE)
        assertThat(TransitionTable.find(ReviewStatus.PENDING_APPROVAL, Command.APPROVE).orElseThrow().guards)
            .contains(TransitionTable.Guard.SOD_APPROVER, TransitionTable.Guard.QUALIFICATION_VALID)
        assertThat(TransitionTable.find(ReviewStatus.APPROVED, Command.APPROVE)).isEmpty()
        assertThat(TransitionTable.find(ReviewStatus.SELF_CHECK, Command.APPROVE)).isEmpty()
    }

    @Test
    @DisplayName("A6 코멘트 상태: OPEN → ANSWERED → RESOLUTION_REQUESTED → RESOLVED / 재오픈, 철회는 OPEN 만, 작성자 전용 동작")
    fun commentStates() {
        assertThat(CommentStatus.OPEN.next(ReplyAction.ANSWER)).contains(CommentStatus.ANSWERED)
        assertThat(CommentStatus.ANSWERED.next(ReplyAction.REQUEST_RESOLUTION)).contains(CommentStatus.RESOLUTION_REQUESTED)
        assertThat(CommentStatus.RESOLUTION_REQUESTED.next(ReplyAction.CONFIRM)).contains(CommentStatus.RESOLVED)
        assertThat(CommentStatus.RESOLUTION_REQUESTED.next(ReplyAction.REOPEN)).contains(CommentStatus.OPEN)
        assertThat(CommentStatus.OPEN.next(ReplyAction.CONFIRM)).isEmpty()
        assertThat(CommentStatus.ANSWERED.next(ReplyAction.WITHDRAW)).isEmpty()
        assertThat(CommentStatus.RESOLVED.next(ReplyAction.ANSWER)).isEmpty()
        assertThat(CommentStatus.commentAuthorOnly(ReplyAction.CONFIRM)).isTrue()
        assertThat(CommentStatus.commentAuthorOnly(ReplyAction.REQUEST_RESOLUTION)).isFalse()
    }

    // ------------------------------------------------------------------ CitationGuard (TC-QAR-005)

    @Test
    @DisplayName("TC-QAR-005: 보고서에 없는 인용문 · 없는 블록 · 앵커 없는 블록 · 값 불일치 · 근거 부족 → 거부 사유, 정상 인용(공백 정규화)만 통과")
    fun citationGuard() {
        val c = ctx(setOf(B1, B2))
        assertThat(CitationGuard.guard(Draft("NUM_MISMATCH", "MAJOR", "본문 3개소 vs 물량표 2개소",
            listOf(report(B1, "균열이 3개소 확인"), data("quantityTable[0].count", 2))), c).passed).isTrue()
        assertThat(CitationGuard.guard(Draft("NUM_MISMATCH", "MAJOR", "x",
            listOf(report(B1, "균열이 5개소"), data("quantityTable[0].count", 2))), c).reason).isEqualTo("QUOTE_NOT_FOUND")
        assertThat(CitationGuard.guard(Draft("LOGIC_GAP", "MINOR", "x", listOf(report(UUID.randomUUID(), "표"))), c)
            .reason).isEqualTo("UNKNOWN_BLOCK")
        assertThat(CitationGuard.guard(Draft("LOGIC_GAP", "MINOR", "x", listOf(report(B2, "표"))), ctx(setOf(B1)))
            .reason).isEqualTo("UNKNOWN_ANCHOR")
        assertThat(CitationGuard.guard(Draft("NUM_MISMATCH", "MAJOR", "x",
            listOf(report(B1, "3개소"), data("quantityTable[0].count", 4))), c).reason).isEqualTo("DATA_MISMATCH")
        assertThat(CitationGuard.guard(Draft("NUM_MISMATCH", "MAJOR", "x", listOf(report(B1, "3개소"))), c).reason)
            .isEqualTo("INSUFFICIENT_EVIDENCE")
        assertThat(CitationGuard.guard(Draft("LOGIC_GAP", "MINOR", "x", listOf()), c).reason).isEqualTo("NO_CITATION")
        assertThat(CitationGuard.guard(Draft("LOGIC_GAP", "MINOR", "x", listOf(data("grade.final", "C"))), c).reason)
            .isEqualTo("NO_REPORT_CITATION")
        assertThat(CitationGuard.guard(Draft("HALLUCINATION", "MINOR", "x", listOf(report(B1, "3개소"))), c).reason)
            .isEqualTo("INVALID_CATEGORY")
        // facts 경로: 배열 길이 · id 선택
        assertThat(CitationGuard.resolve(c.facts, "defects.length")).isPresent()
        assertThat(CitationGuard.resolve(c.facts, "defects.length").get().asInt()).isEqualTo(1)
        assertThat(CitationGuard.resolve(c.facts, "defects[D-0001].widthMm")).isPresent()
        assertThat(CitationGuard.resolve(c.facts, "defects[D-0001].widthMm").get().decimalValue())
            .isEqualTo(BigDecimal("0.25"))
        // 렌더 전(anchors.json 없음) — 블록 존재만 확인
        assertThat(CitationGuard.guard(Draft("LOGIC_GAP", "MINOR", "x", listOf(report(B2, "표"))), ctx(null)).passed)
            .isTrue()
    }

    // ------------------------------------------------------------------ 앵커 (TC-QAR-014 · 007)

    @Test
    @DisplayName("TC-QAR-014(도메인): TEXT_RANGE 앵커는 블록 원문 [start, end) = quote 여야 하고, start/end 없으면 quote 위치로 계산")
    fun anchorValidation() {
        val b = blk(B1, "지하1층 기둥 C-12에서 폭 0.3mm 수직균열이 3개소 확인되었다.")
        val a: MutableMap<String, Any?> = LinkedHashMap(mapOf("type" to "TEXT_RANGE", "blockId" to B1.toString(),
            "start" to 15, "end" to 28, "quote" to "폭 0.3mm 수직균열이"))
        assertThat(AnchorResolver.validateTextRange(a, b)).isPresent()
        a["quote"] = "폭 0.4mm 수직균열이"
        assertThat(AnchorResolver.validateTextRange(a, b)).isEmpty()
        val noOffsets: MutableMap<String, Any?> = LinkedHashMap(mapOf("type" to "TEXT_RANGE", "quote" to "3개소"))
        assertThat(AnchorResolver.validateTextRange(noOffsets, b)).isPresent()
        assertThat(AnchorResolver.validateTextRange(noOffsets, b).get()).containsEntry("start", 29).containsEntry("end", 32)
    }

    @Test
    @DisplayName("TC-QAR-007(도메인): 재매핑 — 그대로(OK) · 위치 이동(REMAPPED) · 일부 수정(퍼지 REMAPPED) · 문단 삭제(LOST)")
    fun anchorRemap() {
        val rev2 = UUID.randomUUID()
        val old: Map<String, Any?> = mapOf("type" to "TEXT_RANGE", "blockId" to B1.toString(), "sectionKey" to "ch7.opinion",
            "start" to 0, "end" to 12, "quote" to "1F 기둥 균열 3개소")
        val same = listOf(Section("ch7.opinion", "7", 5, "HUMAN", listOf(blk(B1, "1F 기둥 균열 3개소 확인."))))
        assertThat(AnchorResolver.remap(old, rev2, same).status).isEqualTo(AnchorResolver.Status.OK)
        val moved = listOf(Section("ch7.opinion", "7", 5, "HUMAN", listOf(blk(B1, "점검 결과 1F 기둥 균열 3개소."))))
        val r = AnchorResolver.remap(old, rev2, moved)
        assertThat(r.status).isEqualTo(AnchorResolver.Status.REMAPPED)
        assertThat(r.anchor).containsEntry("start", 6).containsEntry("revisionId", rev2)
        val edited = listOf(Section("ch7.opinion", "7", 5, "HUMAN", listOf(blk(B1, "1F 기둥 균열 2개소 확인."))))
        assertThat(AnchorResolver.remap(old, rev2, edited).status).isEqualTo(AnchorResolver.Status.REMAPPED)
        val deleted = ArrayList(listOf(Section("ch7.opinion", "7", 5, "HUMAN",
            listOf(blk(UUID.randomUUID(), "전혀 다른 의견 문단입니다. 보수 우선순위는 낮다.")))))
        val lost = AnchorResolver.remap(old, rev2, deleted)
        assertThat(lost.status).isEqualTo(AnchorResolver.Status.LOST)
        assertThat(lost.anchor).containsEntry("lostQuote", "1F 기둥 균열 3개소")
    }

    @Test
    @DisplayName("NumberExtractor: 단위 정규화 · 범위 · 약 · 층/부재/결함 문맥 · 식별자 숫자 제외")
    fun numbers() {
        val ms = NumberExtractor.extract("지하1층 기둥 균열 3곳, 2F 보 박리 약 1.5m², 균열폭 0.2~0.3㎜, D-0001 외 결함 총 7건")
        assertThat(ms.map { it.raw }).containsExactly("3곳", "약 1.5m²", "0.2~0.3㎜", "7건")
        ms[0].let { m ->
            assertThat(m.unit).isEqualTo(NumberExtractor.Unit.COUNT)
            assertThat(m.floor).isEqualTo("B1")
            assertThat(m.member).isEqualTo("COLUMN")
            assertThat(m.defectType).isEqualTo("CRACK")
        }
        ms[1].let { m ->
            assertThat(m.floor).isEqualTo("2F")
            assertThat(m.member).isEqualTo("BEAM")
            assertThat(m.defectType).isEqualTo("SPALL")
            assertThat(m.approx).isTrue()
            assertThat(m.matches(BigDecimal("1.55"), BigDecimal.ZERO)).isTrue()
        }
        assertThat(ms[2].matches(BigDecimal("0.25"), BigDecimal.ZERO)).isTrue()
        assertThat(ms[3].total).isTrue()
        // '보수' 의 '보' 는 부재(보)가 아니다
        assertThat(NumberExtractor.extract("보수 대상 3개소")[0].member).isNull()
    }

    companion object {
        @JvmField
        val B1: UUID = UUID.randomUUID()

        @JvmField
        val B2: UUID = UUID.randomUUID()

        @JvmStatic
        fun ctx(anchors: Set<UUID>?): CitationGuard.Context {
            val facts = ObjectMapper().readTree("""
                {"quantityTable":[{"floorCode":"1F","memberType":"COLUMN","count":2,"lengthM":2.40}],
                 "grade":{"computed":"C","final":"C"},"defects":[{"id":"D-0001","widthMm":0.25}]}""".trimIndent())
            return CitationGuard.Context(mapOf(B1 to "1F 기둥 균열이 3개소   확인되었다.", B2 to "표"), anchors, facts)
        }

        @JvmStatic
        fun report(block: UUID, quote: String): Citation = Citation("report", block, quote, null, null)

        @JvmStatic
        fun data(ref: String, value: Any): Citation = Citation("data", null, null, ref, value)

        @JvmStatic
        fun blk(id: UUID, text: String): Block = Fixtures.block(id, "ch7.opinion", 1, "PARAGRAPH", text, false, "HUMAN", listOf())
    }
}
