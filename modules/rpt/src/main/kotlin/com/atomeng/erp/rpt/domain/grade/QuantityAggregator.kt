package com.atomeng.erp.rpt.domain.grade

import com.atomeng.erp.rpt.domain.snapshot.SnapshotDocument
import com.atomeng.erp.rpt.domain.snapshot.SnapshotDocument.Defect
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.TreeMap

/**
 * 결함물량표 (FR-RPT-005, 06-IMPL Step 5) — 동 × 층 × 부재 × 결함유형별 개소 · 길이(m) · 면적(m²).
 * 합계는 원 값 합산 후 표시 단계에서 1회 반올림(2자리 HALF_UP) — 부분합 반올림 금지(Step 5 팁).
 */
object QuantityAggregator {

    @JvmRecord
    data class Row(
        val buildingCode: String?,
        val floorCode: String?,
        val memberType: String?,
        val defectType: String?,
        val count: Int,
        val lengthM: BigDecimal,
        val areaM2: BigDecimal,
        val defectIds: List<String?>,
    )

    @JvmStatic
    fun aggregate(doc: SnapshotDocument): List<Row> {
        val acc: MutableMap<String, MutableList<Defect>> = TreeMap()
        for (d in doc.defects) {
            val key = listOf(nz(d.buildingCode), nz(d.floorCode), nz(d.memberType), nz(d.defectType)).joinToString("\u0000")
            acc.computeIfAbsent(key) { ArrayList() }.add(d)
        }
        val rows = ArrayList<Row>()
        for (ds in acc.values) {
            val f = ds[0]
            var len = BigDecimal.ZERO
            var area = BigDecimal.ZERO
            for (d in ds) {
                if (d.lengthM != null) {
                    len = len.add(d.lengthM)
                }
                if (d.areaM2 != null) {
                    area = area.add(d.areaM2)
                }
            }
            rows.add(Row(f.buildingCode, f.floorCode, f.memberType, f.defectType, ds.size,
                len.setScale(2, RoundingMode.HALF_UP), area.setScale(2, RoundingMode.HALF_UP),
                ds.stream().map { it.id }.sorted().toList()))
        }
        return rows
    }

    private fun nz(s: String?): String = s ?: ""
}
