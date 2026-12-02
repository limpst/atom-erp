package com.atomeng.erp.fld.application

import com.atomeng.erp.fac.api.FacQueryApi
import com.atomeng.erp.fld.adapter.out.persistence.FldJdbc
import com.atomeng.erp.fld.api.FldSurveyQuery
import com.atomeng.erp.fld.api.FldSurveyQuery.DefectExport
import com.atomeng.erp.fld.api.FldSurveyQuery.PhotoExport
import com.atomeng.erp.fld.api.FldSurveyQuery.RoundSummary
import com.atomeng.erp.fld.api.FldSurveyQuery.SurveyExport
import com.fasterxml.jackson.databind.JsonNode
import java.math.BigDecimal
import java.sql.Timestamp
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.Optional
import java.util.UUID
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/** [FldSurveyQuery] 구현 — 프로젝션(defect_current) · 사진 읽기 전용 조회. 위치 노드 정보는 fac::api 로 채운다. */
@Service
@Transactional(readOnly = true)
class FldQueryService(private val fld: FldJdbc, private val fac: FacQueryApi) : FldSurveyQuery {

    private fun summary(r: Map<String, Any?>): RoundSummary {
        val id = r["id"] as UUID?
        return RoundSummary(id, r["project_id"] as UUID?, r["building_id"] as UUID?,
            (r["round_no"] as Number).toInt(), r["survey_type"] as String?, r["status"] as String?,
            if (r["completed_at"] == null) null else (r["completed_at"] as Timestamp).toInstant(), fld.maxSeq(id))
    }

    override fun round(roundId: UUID): Optional<RoundSummary> =
        fld.jdbc().queryForList("SELECT * FROM fld.survey_round WHERE id = ?", roundId).stream().findFirst()
            .map { summary(it) }

    override fun latestRound(projectId: UUID, buildingId: UUID?): Optional<RoundSummary> =
        fld.jdbc().queryForList(
            """
            SELECT * FROM fld.survey_round WHERE project_id = ? AND (?::uuid IS NULL OR building_id = ?)
             ORDER BY (status = 'COMPLETED') DESC, round_no DESC LIMIT 1
            """.trimIndent(), projectId, buildingId, buildingId,
        ).stream().findFirst().map { summary(it) }

    override fun export(roundId: UUID): SurveyExport {
        val round = round(roundId).orElseThrow { IllegalArgumentException("조사 회차 없음: $roundId") }
        val nodes = hashMapOf<UUID, Optional<FacQueryApi.LocationNode>>()
        val out = mutableListOf<DefectExport>()
        for (d in fld.jdbc().queryForList(
            """
            SELECT id, code, location_node_id, type_code, subtype_code, status, attrs::text AS attrs,
                   measure_meta::text AS meta
              FROM fld.defect_current WHERE round_id = ? AND status <> 'REMOVED' ORDER BY code
            """.trimIndent(), roundId)) {
            val attrs: JsonNode = fld.tree(d["attrs"] as String?)!!
            val width: JsonNode = fld.tree(d["meta"] as String?)!!.path("width_mm")
            val nodeId = d["location_node_id"] as UUID?
            val node: Optional<FacQueryApi.LocationNode> = if (nodeId == null) Optional.empty()
            else nodes.computeIfAbsent(nodeId) { fac.locationNode(it) }
            val equipment: UUID? = if (width.hasNonNull("equipmentId") && width.get("equipmentId").asText() != "null")
                UUID.fromString(width.get("equipmentId").asText()) else null
            var measuredOn: LocalDate? = null
            if (width.hasNonNull("measuredAt")) {
                measuredOn = OffsetDateTime.parse(width.get("measuredAt").asText()).atZoneSameInstant(SEOUL).toLocalDate()
            }
            out.add(DefectExport(d["id"] as UUID?, d["code"] as String?, round.buildingId, nodeId,
                node.map { it.floorCode }.orElse(null),
                node.map { it.memberType }.orElse(null),
                node.map { it.code }.orElse(null), d["type_code"] as String?,
                d["subtype_code"] as String?, d["status"] as String?, dec(attrs, "width_mm"),
                width.path("method").asText(null), equipment, measuredOn, dec(attrs, "length_m"),
                dec(attrs, "area_m2"), attrs.path("memo").asText(null)))
        }
        return SurveyExport(round, out, round.lastSeq)
    }

    override fun verifiedPhotos(roundId: UUID): List<PhotoExport> = fld.jdbc().query(
        """
        SELECT p.id, p.defect_id, d.code, p.taken_at, p.server_sha256 FROM fld.photo p
          LEFT JOIN fld.defect_current d ON d.id = p.defect_id
         WHERE p.round_id = ? AND p.upload_state = 'VERIFIED' AND NOT p.invalidated
           AND (d.id IS NULL OR d.status <> 'REMOVED') ORDER BY d.code, p.taken_at, p.id
        """.trimIndent(),
        RowMapper { rs, _ ->
            val t: Timestamp? = rs.getTimestamp("taken_at")
            PhotoExport(rs.getObject("id", UUID::class.java), rs.getObject("defect_id", UUID::class.java),
                rs.getString("code"), t?.toInstant()?.atZone(SEOUL)?.toLocalDate(),
                rs.getString("server_sha256"))
        }, roundId,
    )

    private companion object {
        val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")

        fun dec(attrs: JsonNode, f: String): BigDecimal? = if (attrs.path(f).isNumber) attrs.get(f).decimalValue() else null
    }
}
