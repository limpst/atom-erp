package com.atomeng.erp.qar

import com.atomeng.erp.rpt.api.RptRevisionQuery.Block
import com.atomeng.erp.rpt.api.RptRevisionQuery.Defect
import com.atomeng.erp.rpt.api.RptRevisionQuery.DrawingSheet
import com.atomeng.erp.rpt.api.RptRevisionQuery.Grade
import com.atomeng.erp.rpt.api.RptRevisionQuery.MemberGroup
import com.atomeng.erp.rpt.api.RptRevisionQuery.MemberRating
import com.atomeng.erp.rpt.api.RptRevisionQuery.RevisionContent
import com.atomeng.erp.rpt.api.RptRevisionQuery.RevisionInfo
import com.atomeng.erp.rpt.api.RptRevisionQuery.Section
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

/**
 * 합성 RPT 리비전 컨텍스트(실데이터 없음) — RptFlow 의 compose 결과와 같은 모양:
 * B01 · 1F/2F 기둥 그룹, 층마다 균열 2건(폭 0.25mm · 길이 1.20m), 섹션 5개.
 */
class Fixtures private constructor() {

    companion object {
        @JvmField
        val INSPECTION: LocalDate = LocalDate.of(2026, 9, 30)

        @JvmField
        val OPINION_BLOCK: UUID = UUID.fromString("0192f070-0000-7000-8000-00000000b007")

        @JvmStatic
        fun info(): RevisionInfo = RevisionInfo(UUID.fromString("0192f070-0000-7000-8000-0000000000a1"),
            UUID.fromString("0192f070-0000-7000-8000-0000000000a2"), UUID.randomUUID(), UUID.randomUUID(), "RT_PRC", 1,
            "IN_REVIEW", 1, "c".repeat(64), "p".repeat(64), true, INSPECTION)

        @JvmStatic
        fun defects(): List<Defect> {
            val out = ArrayList<Defect>()
            var n = 0
            for (f in listOf("1F", "2F")) {
                for (k in 1..2) {
                    n++
                    out.add(Defect("D-%04d".format(n), "B01", f, "COLUMN", f + "-COL-0" + k, "CRACK",
                        BigDecimal("0.25"), BigDecimal("1.20"), null, null, null, null, null))
                }
            }
            return out
        }

        @JvmStatic
        fun block(id: UUID, section: String, order: Int, kind: String, text: String, locked: Boolean,
                  source: String, bound: List<String>): Block =
            Block(id, section, order, kind, text, locked, source, listOf(), listOf(), bound)

        @JvmStatic
        fun quantityTable(rows: List<List<String>>): Block =
            Block(UUID.fromString("0192f070-0000-7000-8000-00000000b004"), "ch4.quantities", 1, "TABLE",
                "표", true, "AUTO", listOf("동", "층", "부재", "결함", "개소", "길이(m)", "면적(m²)"), rows, listOf())

        @JvmStatic
        fun quantityRows(): List<List<String>> = listOf(listOf("B01", "1F", "COLUMN", "CRACK", "2", "2.40", "0.00"),
            listOf("B01", "2F", "COLUMN", "CRACK", "2", "2.40", "0.00"))

        @JvmStatic
        fun content(opinion: String): RevisionContent =
            content(opinion, defects(), quantityRows(), grade("C", "C", null, listOf()))

        @JvmStatic
        fun grade(computed: String, fin: String?, reason: String?, evidence: List<String>): Grade =
            Grade(computed, fin, reason, evidence, BigDecimal("3.000"), listOf(
                MemberRating("B01", "1F", "COLUMN", 10, "c", 1, listOf("D-0001", "D-0002")),
                MemberRating("B01", "2F", "COLUMN", 10, "c", 1, listOf("D-0003", "D-0004"))))

        @JvmStatic
        fun content(opinion: String, defects: List<Defect>, qrows: List<List<String>>, grade: Grade): RevisionContent {
            val sections = listOf(
                Section("ch1.overview", "1. 개요", 1, "AUTO", listOf(block(
                    UUID.fromString("0192f070-0000-7000-8000-00000000b001"), "ch1.overview", 1, "PARAGRAPH",
                    "합성 사옥 정밀점검 — 점검일 2026-09-30, 조사 동 1개 · 층 2개 · 부재 그룹 2개 · 결함 %d건(스냅샷 v1, SHA-256 abc…)."
                        .format(defects.size), true, "AUTO",
                    listOf("meta.facilityName", "meta.inspectionDate", "defects.length")))),
                Section("ch4.quantities", "4. 결함물량표", 2, "AUTO", listOf(quantityTable(qrows))),
                Section("ch5.drawings", "5. 외관조사망도", 3, "AUTO", listOf(
                    block(UUID.randomUUID(), "ch5.drawings", 1, "IMAGE", "B01 1F 외관조사망도 — 결함 2건", true, "AUTO",
                        listOf()),
                    block(UUID.randomUUID(), "ch5.drawings", 2, "IMAGE", "B01 2F 외관조사망도 — 결함 2건", true, "AUTO",
                        listOf()))),
                Section("ch6.condition", "6. 상태평가 및 안전등급", 4, "AUTO", listOf(
                    Block(UUID.randomUUID(), "ch6.condition", 1, "TABLE", "표", true, "AUTO", listOf("동"),
                        listOf(), listOf()))),
                Section("ch7.opinion", "7. 종합 의견", 5, "HUMAN", listOf(block(OPINION_BLOCK, "ch7.opinion", 1,
                    "PARAGRAPH", opinion, false, "HUMAN", listOf()))))
            return RevisionContent(info(), "합성 사옥", sections, grade,
                listOf(MemberGroup("B01", "1F", "COLUMN", 10), MemberGroup("B01", "2F", "COLUMN", 10)), defects,
                listOf(DrawingSheet("B01", "1F", 9), DrawingSheet("B01", "2F", 9)))
        }
    }
}
