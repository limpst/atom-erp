package com.atomeng.erp.dem.application

import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.evidence.HashChain
import com.atomeng.erp.dem.adapter.out.persistence.DemJdbc
import com.atomeng.erp.dem.domain.AdjacentMatcher
import com.atomeng.erp.dem.domain.AdjacentMatcher.Defect
import com.atomeng.erp.dem.domain.AdjacentMatcher.Thresholds
import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.SerializationFeature
import java.io.ByteArrayInputStream
import java.math.BigDecimal
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.util.Objects
import java.util.UUID
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 인접건축물 사전 · 사후 조사와 비교 (FR-DEM-018, 설계 B7.2, TC-DEM-011).
 * FLD 인접조사 모드 · `fld.adjacent-survey.completed` 가 아직 없어 조사 결과(결함 핀 좌표 · 균열폭 · 길이)는 DEM API 로 받는다.
 * 비교는 사후 조사일 기준 rule_param(거리 · 균열폭 · 길이 임계)을 고정해 결과와 함께 저장(append-only, 결과 SHA-256).
 */
@Service
class AdjacentSurveyService(
    private val dem: DemJdbc,
    private val rules: RuleParams,
    private val actor: CurrentActor,
    private val om: ObjectMapper,
) {

    @JvmRecord
    data class DefectInput(val defectNo: String?, val floor: String?, val memberRef: String?, val defectType: String?,
                           val x: BigDecimal?, val y: BigDecimal?, val crackWidthMm: BigDecimal?,
                           val lengthMm: BigDecimal?, val photoId: UUID?)

    @JvmRecord
    data class Survey(val adjacentBuildingId: UUID?, val adjacentName: String?, val phase: String?,
                      val surveyedOn: LocalDate?, val drawingVersion: String?, val defects: List<DefectInput>?)

    @Transactional
    fun createSurvey(projectId: UUID, s: Survey): MutableMap<String, Any?> {
        dem.one("DEM 프로젝트", "SELECT project_id FROM dem.project WHERE project_id = ?", projectId)
        val by = actor.actorIdOrSystem()
        val id = UuidV7.next()
        dem.jdbc().update("""
                INSERT INTO dem.adjacent_survey(id, project_id, adjacent_building_id, adjacent_name, phase, surveyed_on,
                                                drawing_version, created_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)""".trimIndent(), id, projectId, s.adjacentBuildingId, s.adjacentName,
            s.phase, DemJdbc.d(s.surveyedOn), s.drawingVersion, by)
        for (d in s.defects ?: listOf()) {
            dem.jdbc().update("""
                    INSERT INTO dem.adjacent_defect(id, survey_id, defect_no, floor, member_ref, defect_type, x_m, y_m,
                                                    crack_width_mm, length_mm, photo_id)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""".trimIndent(), UuidV7.next(), id, d.defectNo, d.floor,
                d.memberRef, d.defectType, d.x, d.y, d.crackWidthMm, d.lengthMm, d.photoId)
        }
        val m = LinkedHashMap<String, Any?>()
        m["id"] = id
        m["projectId"] = projectId
        m["phase"] = s.phase
        m["defectCount"] = s.defects?.size ?: 0
        return m
    }

    @Transactional
    fun compare(projectId: UUID, preId: UUID?, postId: UUID?): MutableMap<String, Any?> {
        val pre = survey(preId)
        val post = survey(postId)
        if (projectId != pre["project_id"] || projectId != post["project_id"]) {
            throw DomainException(DemErrors.INVALID, "다른 프로젝트의 조사입니다")
        }
        if ("PRE" != pre["phase"] || "POST" != post["phase"]) {
            throw DomainException(DemErrors.INVALID, "사전(PRE) · 사후(POST) 조사를 하나씩 지정해야 합니다")
        }
        if (!Objects.equals(pre["adjacent_building_id"], post["adjacent_building_id"]) ||
            !Objects.equals(pre["adjacent_name"], post["adjacent_name"])) {
            throw DomainException(DemErrors.INVALID, "같은 인접 건축물의 사전 · 사후 조사가 아닙니다")
        }
        if (pre["drawing_version"] != null && post["drawing_version"] != null &&
            pre["drawing_version"] != post["drawing_version"]) {
            throw DomainException(DemErrors.INVALID, "사전 · 사후 조사의 도면 버전이 달라 좌표 매칭을 할 수 없습니다")
                .with("reason", "DEM_DRAWING_VERSION_MISMATCH")
        }
        val asOf = DemJdbc.ld(post["surveyed_on"])
        val t = Thresholds(
            rules.get("ADJ_MATCH_DISTANCE_M", asOf).path("m").decimalValue(),
            rules.get("ADJ_CRACK_WIDTH_GROWTH_MM", asOf).path("mm").decimalValue(),
            rules.get("ADJ_CRACK_LENGTH_GROWTH_PCT", asOf).path("pct").decimalValue())
        val building = if (pre["adjacent_building_id"] != null) pre["adjacent_building_id"].toString()
        else pre["adjacent_name"] as String?
        val result = AdjacentMatcher.compare(defects(preId, building), defects(postId, building), t)
        val thresholds = LinkedHashMap<String, Any?>()
        thresholds["maxDistanceM"] = t.maxDistanceM
        thresholds["widthGrowthMm"] = t.widthGrowthMm
        thresholds["lengthGrowthPct"] = t.lengthGrowthPct
        thresholds["asOf"] = asOf!!.toString()
        val resultJson: String
        try {
            resultJson = CANONICAL.writeValueAsString(om.convertValue(result.rows, Any::class.java))
        } catch (e: JsonProcessingException) {
            throw IllegalStateException(e)
        }
        val sha = HashChain.sha256(ByteArrayInputStream(resultJson.toByteArray(StandardCharsets.UTF_8)))
        val id = UuidV7.next()
        dem.jdbc().update("""
                INSERT INTO dem.adjacent_comparison(id, project_id, pre_survey_id, post_survey_id, thresholds, summary,
                                                    result, result_sha256, created_by)
                VALUES (?, ?, ?, ?, ?::jsonb, ?::jsonb, ?::jsonb, ?, ?)""".trimIndent(), id, projectId, preId, postId,
            dem.json(thresholds), dem.json(result.summary), resultJson, sha, actor.actorIdOrSystem())
        val m = LinkedHashMap<String, Any?>()
        m["id"] = id
        m["preSurveyId"] = preId
        m["postSurveyId"] = postId
        m["thresholds"] = thresholds
        m["summary"] = result.summary
        m["rows"] = result.rows
        m["resultSha256"] = sha
        return m
    }

    private fun survey(id: UUID?): MutableMap<String, Any?> =
        dem.one("인접조사", """
                SELECT id, project_id, adjacent_building_id, adjacent_name, phase, surveyed_on, drawing_version
                  FROM dem.adjacent_survey WHERE id = ?""".trimIndent(), id)

    private fun defects(surveyId: UUID?, building: String?): List<Defect> =
        dem.jdbc().query("""
                SELECT id, defect_no, floor, member_ref, defect_type, x_m, y_m, crack_width_mm, length_mm
                  FROM dem.adjacent_defect WHERE survey_id = ? ORDER BY defect_no""".trimIndent(), RowMapper { rs, _ ->
            Defect(rs.getObject("id", UUID::class.java), rs.getString("defect_no"), building, rs.getString("floor"),
                rs.getString("member_ref"), rs.getString("defect_type"), rs.getBigDecimal("x_m"),
                rs.getBigDecimal("y_m"), rs.getBigDecimal("crack_width_mm"), rs.getBigDecimal("length_mm"))
        }, surveyId)

    private companion object {
        val CANONICAL: ObjectMapper = ObjectMapper().configure(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS, true)
    }
}
