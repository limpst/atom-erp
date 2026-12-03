package com.atomeng.erp.fld.application.lineage

import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.CoreErrors
import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.fac.api.FacQueryApi
import com.atomeng.erp.fld.adapter.out.persistence.FldJdbc
import com.atomeng.erp.fld.application.FldAccess
import com.atomeng.erp.fld.application.FldErrors
import com.atomeng.erp.fld.domain.lineage.DefectLineage
import com.atomeng.common.core.text.trimJava
import com.fasterxml.jackson.databind.JsonNode
import java.math.BigDecimal
import java.sql.Timestamp
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 결함 계보 서비스 — 회차별 같은 균열 연결(이벤트 누적) · 연결 후보 제안 · 진행 속도(mm/년) · 조회.
 * <ul>
 *   <li>원천은 fld.defect_lineage_event(append-only). fld.defect_lineage 는 이벤트를 다시 읽어 만든 프로젝션이며
 *       이 서비스는 이벤트를 쓴 같은 트랜잭션에서 도메인 [DefectLineage.project] 결과로 프로젝션 행을 맞춘다</li>
 *   <li>연결 규칙: 같은 시설물 · 다른 회차 · 같은 유형, 이전 결함 관측일 &lt; 다음 결함 관측일, 앞 · 뒤 각 1개(1:1)</li>
 *   <li>권한: 조회 fld:defect:read · 연결 fld:lineage:link — 기준(다음) 결함 회차의 프로젝트 범위.
 *       계보에 이어진 이전 회차 결함(다른 프로젝트일 수 있음)은 같은 시설물의 점검 이력으로 함께 보여 준다</li>
 * </ul>
 * 관측일 = 그 결함의 확정(잠정 아님) 폭 · 길이 측정 중 가장 늦은 측정일(KST) → 없으면 회차 시작일 → 회차 생성일.
 */
@Service
class DefectLineageService(
    private val fld: FldJdbc,
    private val access: FldAccess,
    private val fac: FacQueryApi,
    private val actor: CurrentActor,
    private val clock: Clock,
) {

    /** 화면 · 계산에 쓰는 결함 1건(+ 회차 정보) */
    private class Row(
        val point: DefectLineage.Point,
        val code: String?,
        val status: String?,
        val subtypeCode: String?,
        val projectId: UUID?,
        val buildingId: UUID,
        val roundNo: Int,
        val surveyType: String?,
        val memberCode: String?,
    )

    // ------------------------------------------------------------------ 조회

    /** 기준 결함이 든 계보 사슬 · 회차별 폭 · 길이 · 구간 속도 · 전체 속도 · 진행성 판단 · 연결 이벤트 이력 */
    fun timeline(defectId: UUID): Map<String, Any?> {
        val anchor = row(defectId)
        access.requireProject("fld:defect:read", anchor.projectId)
        return timelineView(anchor)
    }

    /** 연결 후보(이전 회차 · 같은 시설물 · 같은 유형) — 점수 · 근거 항목 · 추천 승계 상태 */
    fun candidates(defectId: UUID, limit: Int): Map<String, Any?> {
        val anchor = row(defectId)
        access.requireProject("fld:defect:read", anchor.projectId)
        val links = links(anchor.buildingId)
        val currentPrev = links.firstOrNull { it.nextDefectId == defectId }?.prevDefectId
        val taken = links.filter { it.nextDefectId != defectId }.map { it.prevDefectId }.toSet()
        val rows = buildingRows(anchor.buildingId)
        val earlier = rows
            .filter { it.point.defectId != defectId && !taken.contains(it.point.defectId) && "REMOVED" != it.status }
        val byId = earlier.associateBy { it.point.defectId }
        val list = DefectLineage.candidates(anchor.point, earlier.map { it.point }, Math.max(1, Math.min(limit, 20)))
        // 회차 사이 1:1 최적 매칭(TC-FLD-010)으로 본 제안: 같은 회차의 다른 미연결 결함과 이전 결함을 나눠 가진 결과
        val proposed = if (currentPrev != null) null else {
            val linkedNext = links.map { it.nextDefectId }.toSet()
            val roundNext = rows.filter {
                it.point.roundId == anchor.point.roundId && "REMOVED" != it.status && !linkedNext.contains(it.point.defectId)
            }.map { it.point } + anchor.point
            DefectLineage.matchRounds(earlier.map { it.point }, roundNext).pairs
                .firstOrNull { it.nextDefectId == defectId }?.prevDefectId
        }
        val out = mutableMapOf<String, Any?>()
        out["defect"] = pointView(anchor)
        out["currentPrevDefectId"] = currentPrev
        out["proposedPrevDefectId"] = proposed
        out["thresholds"] = mapOf("strong" to DefectLineage.STRONG, "candidate" to DefectLineage.CANDIDATE,
            "listFloor" to DefectLineage.LIST_FLOOR, "note" to "⚠️ 예시 기준(05-IMPL 초기안) — 05 FSD 원문 확인 전")
        out["candidates"] = list.map { c ->
            val r = byId.getValue(c.defectId)
            val m = LinkedHashMap<String, Any?>(pointView(r))
            m["score"] = c.score
            m["level"] = c.level
            m["scoreParts"] = mapOf("location" to c.location, "geometry" to c.geometry, "size" to c.size)
            m["suggestedSuccession"] = c.suggestedSuccession
            m["rates"] = ratesView(DefectLineage.rates(r.point, anchor.point))
            m["current"] = c.defectId == currentPrev
            m["proposed"] = c.defectId == proposed
            m
        }
        return out
    }

    /**
     * 회차 사이 1:1 최적 매칭 제안(TC-FLD-010, Hungarian) — 이번 회차의 아직 연결 안 된 결함과 같은 시설물의 이전 결함(다른 결함으로
     * 이미 이어진 것 · 삭제된 것 제외)을 점수 합이 가장 크게 짝짓는다. 점수가 후보 하한(0.550) 미만이면 연결 없음.
     * [prevRoundId] 를 주면 그 회차의 결함만 이전 결함으로 쓴다(같은 시설물이어야 한다). 결과는 제안이며 연결은 POST …/lineage 로
     * 사람이 확정한다. 권한: 이번 회차 프로젝트 범위 fld:defect:read. 이전 회차 결함은 다른 프로젝트여도 같은 시설물의 지난 점검
     * 이력으로 함께 보인다(설계 변경 승인 2026-12-03).
     */
    fun roundMatches(roundId: UUID, prevRoundId: UUID?): Map<String, Any?> {
        val round = roundInfo(roundId)
        access.requireProject("fld:defect:read", round.second)
        if (prevRoundId != null) {
            val pr = roundInfo(prevRoundId)
            if (pr.first != round.first) {
                throw DomainException(FldErrors.INVALID, "이전 회차는 같은 시설물의 회차여야 합니다")
            }
            if (prevRoundId == roundId) {
                throw DomainException(FldErrors.INVALID, "같은 회차끼리는 매칭하지 않습니다")
            }
        }
        val buildingId = round.first
        val links = links(buildingId)
        val linkedNext = links.associateBy { it.nextDefectId }
        val taken = links.map { it.prevDefectId }.toSet()
        val all = buildingRows(buildingId).filter { "REMOVED" != it.status }
        val byId = all.associateBy { it.point.defectId }
        val inRound = all.filter { it.point.roundId == roundId }
        val next = inRound.filter { !linkedNext.containsKey(it.point.defectId) }
        val prev = all.filter {
            it.point.roundId != roundId && !taken.contains(it.point.defectId) &&
                (prevRoundId == null || it.point.roundId == prevRoundId)
        }
        val m = DefectLineage.matchRounds(prev.map { it.point }, next.map { it.point })
        val out = mutableMapOf<String, Any?>()
        out["roundId"] = roundId
        out["buildingId"] = buildingId
        out["prevRoundId"] = prevRoundId
        out["method"] = "HUNGARIAN"
        out["thresholds"] = mapOf("minScore" to DefectLineage.CANDIDATE, "strong" to DefectLineage.STRONG,
            "note" to "⚠️ 예시 기준(05-IMPL 초기안) — 05 FSD 원문 확인 전. 결과는 제안이고 연결은 사람이 확정한다")
        out["totalScore"] = m.totalScore
        out["proposals"] = m.pairs.map { p ->
            val pr = byId.getValue(p.prevDefectId)
            val nx = byId.getValue(p.nextDefectId)
            val c = p.candidate
            val v = mutableMapOf<String, Any?>()
            v["next"] = pointView(nx)
            v["prev"] = pointView(pr)
            v["score"] = c.score
            v["level"] = c.level
            v["scoreParts"] = mapOf("location" to c.location, "geometry" to c.geometry, "size" to c.size)
            v["suggestedSuccession"] = c.suggestedSuccession
            v["rates"] = ratesView(DefectLineage.rates(pr.point, nx.point))
            v
        }
        out["unmatchedNext"] = m.unmatchedNext.map { pointView(byId.getValue(it)) }
        out["unmatchedPrev"] = m.unmatchedPrev.map { pointView(byId.getValue(it)) }
        out["alreadyLinked"] = inRound.mapNotNull { r ->
            linkedNext[r.point.defectId]?.let { l ->
                mapOf("nextDefectId" to l.nextDefectId, "prevDefectId" to l.prevDefectId, "succession" to l.succession)
            }
        }
        return out
    }

    /** 시설물의 계보 목록(사슬마다 최신 결함 · 관측 수 · 속도 · 판단). PROJECT 범위 역할은 최신 결함 프로젝트 투입분만 */
    fun buildingLineages(buildingId: UUID): List<Map<String, Any?>> {
        if (fac.building(buildingId).isEmpty) {
            throw DomainException(FldErrors.NOT_FOUND, "시설물 없음: $buildingId")
        }
        val links = links(buildingId)
        if (links.isEmpty()) {
            return listOf()   // 역할 권한(fld:defect:read)은 웹 경계에서 이미 확인
        }
        val rows = buildingRows(buildingId).associateBy { it.point.defectId }
        val roots = links.map { it.prevDefectId }.toSet() - links.map { it.nextDefectId }.toSet()
        val out = mutableListOf<Map<String, Any?>>()
        for (root in roots.sortedBy { it.toString() }) {
            val ids = DefectLineage.chain(root, links)
            val pts = ids.mapNotNull { rows[it] }
            if (pts.size < 2) {
                continue
            }
            val latest = pts.last()
            if (!allows("fld:defect:read", latest.projectId)) {
                continue
            }
            val lastLink = links.firstOrNull { it.nextDefectId == latest.point.defectId }
            val points = pts.map { it.point }
            val m = mutableMapOf<String, Any?>()
            m["rootDefectId"] = root
            m["latest"] = pointView(latest)
            m["points"] = pts.size
            m["firstObservedOn"] = pts.first().point.observedOn
            m["lastObservedOn"] = latest.point.observedOn
            m["codes"] = pts.map { it.code }
            m["rates"] = ratesView(DefectLineage.overallRates(points))
            m["assessment"] = DefectLineage.assess(points, lastLink?.succession)
            out.add(m)
        }
        out.sortWith(compareByDescending<Map<String, Any?>> { it["lastObservedOn"] as LocalDate }
            .thenBy { it["rootDefectId"].toString() })
        return out
    }

    // ------------------------------------------------------------------ 연결 · 해제 · 재구축

    /**
     * 이전 회차 결함(prev) → 이 결함(next) 연결. 같은 짝 · 같은 승계 상태면 새 이벤트 없이 그대로(replayed=true),
     * 같은 짝 · 다른 승계 상태면 새 LINKED 이벤트(승계 상태 정정 — 옛 이벤트는 남는다).
     */
    @Transactional
    fun link(nextDefectId: UUID, prevDefectId: UUID?, succession: String?, score: BigDecimal?): Map<String, Any?> {
        if (prevDefectId == null) {
            throw DomainException(FldErrors.INVALID, "prevDefectId 필수")
        }
        val next = row(nextDefectId)
        access.requireProject("fld:lineage:link", next.projectId)
        val st = succession?.trimJava()?.uppercase()
        if (st == null || !DefectLineage.SUCCESSIONS.contains(st)) {
            throw DomainException(FldErrors.INVALID, "succession 은 " + DefectLineage.SUCCESSIONS + " 중 하나")
        }
        if (score != null && (score.signum() < 0 || score > BigDecimal.ONE)) {
            throw DomainException(FldErrors.INVALID, "matchScore 는 0~1")
        }
        val prev = row(prevDefectId)
        if (prev.buildingId != next.buildingId) {
            throw DomainException(FldErrors.INVALID, "같은 시설물의 결함만 이을 수 있습니다")
        }
        if (prev.point.roundId == next.point.roundId) {
            throw DomainException(FldErrors.INVALID, "같은 회차 결함은 계보로 잇지 않습니다(중복 병합은 별도)")
        }
        if (!prev.point.observedOn.isBefore(next.point.observedOn)) {
            throw DomainException(FldErrors.INVALID, "이전 결함은 먼저 관측된 결함이어야 합니다(" +
                prev.point.observedOn + " ≥ " + next.point.observedOn + ")")
        }
        if (prev.point.typeCode != next.point.typeCode) {
            throw DomainException(FldErrors.INVALID, "결함 유형이 다릅니다(" + prev.point.typeCode + " ≠ " +
                next.point.typeCode + ") — 유형을 먼저 바로잡으세요")
        }
        if ("REMOVED" == prev.status || "REMOVED" == next.status) {
            throw DomainException(FldErrors.INVALID, "삭제(REMOVED)된 결함은 이을 수 없습니다")
        }
        lock(next.buildingId)
        val links = links(next.buildingId)
        val cur = links.firstOrNull { it.nextDefectId == nextDefectId }
        if (cur != null && cur.prevDefectId != prevDefectId) {
            throw DomainException(FldErrors.IMMUTABLE, "이미 다른 이전 결함과 연결되어 있습니다 — 먼저 사유와 함께 연결을 끊으세요")
                .with("currentPrevDefectId", cur.prevDefectId.toString())
        }
        val taken = links.firstOrNull { it.prevDefectId == prevDefectId && it.nextDefectId != nextDefectId }
        if (taken != null) {
            throw DomainException(FldErrors.IMMUTABLE, "이전 결함이 이미 다른 결함으로 이어져 있습니다")
                .with("nextDefectId", taken.nextDefectId.toString())
        }
        val replayed = cur != null && cur.succession == st
        if (!replayed) {
            append("LINKED", next.buildingId, prevDefectId, nextDefectId, st, score, null)
            reproject(next.buildingId)
        }
        val out = LinkedHashMap<String, Any?>(timelineView(next))
        out["replayed"] = replayed
        return out
    }

    /** 연결 끊기(사유 5자 이상) — UNLINKED 이벤트를 더하고 프로젝션에서 뺀다. 옛 LINKED 이벤트는 그대로 남는다 */
    @Transactional
    fun unlink(nextDefectId: UUID, reason: String?): Map<String, Any?> {
        val next = row(nextDefectId)
        access.requireProject("fld:lineage:link", next.projectId)
        val why = reason?.trimJava() ?: ""
        if (why.length < 5) {
            throw DomainException(FldErrors.INVALID, "연결을 끊는 사유(5자 이상)가 필요합니다")
        }
        lock(next.buildingId)
        val cur = links(next.buildingId).firstOrNull { it.nextDefectId == nextDefectId }
            ?: throw DomainException(FldErrors.NOT_FOUND, "이 결함의 이전 회차 연결이 없습니다")
        append("UNLINKED", next.buildingId, cur.prevDefectId, nextDefectId, null, null, why)
        reproject(next.buildingId)
        return timelineView(next)
    }

    /** 프로젝션 재구축(이벤트 → 표). 재구축 전후 연결 수를 돌려준다 */
    @Transactional
    fun rebuild(buildingId: UUID): Map<String, Any?> {
        lock(buildingId)
        val before: Int = fld.jdbc().queryForObject("SELECT count(*) FROM fld.defect_lineage WHERE building_id = ?",
            Int::class.javaObjectType, buildingId)!!
        fld.jdbc().update("DELETE FROM fld.defect_lineage WHERE building_id = ?", buildingId)
        reproject(buildingId)
        val after: Int = fld.jdbc().queryForObject("SELECT count(*) FROM fld.defect_lineage WHERE building_id = ?",
            Int::class.javaObjectType, buildingId)!!
        return mapOf("buildingId" to buildingId, "before" to before, "after" to after,
            "events" to events(buildingId).size)
    }

    // ------------------------------------------------------------------ 내부

    private fun timelineView(anchor: Row): Map<String, Any?> {
        val links = links(anchor.buildingId)
        val ids = DefectLineage.chain(anchor.point.defectId, links)
        val rows = if (ids.size == 1) listOf(anchor) else rowsOf(ids)
        val byNext = links.associateBy { it.nextDefectId }
        val points = mutableListOf<Map<String, Any?>>()
        for ((i, r) in rows.withIndex()) {
            val m = LinkedHashMap<String, Any?>(pointView(r))
            val l = byNext[r.point.defectId]
            m["succession"] = l?.succession
            m["matchScore"] = l?.score
            m["linkedBy"] = l?.linkedBy
            m["linkedAt"] = l?.linkedAt
            m["sincePrevious"] = if (i == 0) null else ratesView(DefectLineage.rates(rows[i - 1].point, r.point))
            m["anchor"] = r.point.defectId == anchor.point.defectId
            points.add(m)
        }
        val pts = rows.map { it.point }
        val lastSuccession = byNext[rows.last().point.defectId]?.succession
        val summary = mutableMapOf<String, Any?>()
        summary["points"] = rows.size
        summary["firstObservedOn"] = pts.first().observedOn
        summary["lastObservedOn"] = pts.last().observedOn
        summary["rates"] = ratesView(DefectLineage.overallRates(pts))
        summary["assessment"] = DefectLineage.assess(pts, lastSuccession)
        summary["criteria"] = mapOf("widthMmPerYear" to DefectLineage.PROGRESSIVE_WIDTH_MM_PER_YEAR,
            "lengthMmPerYear" to DefectLineage.PROGRESSIVE_LENGTH_MM_PER_YEAR,
            "note" to "⚠️ 예시 기준 — 세부지침 · 05 FSD 원문 확인 전. 판단은 책임기술자가 한다")
        val chainIds = ids.toSet()
        val history = events(anchor.buildingId)
            .filter { chainIds.contains(it["prevDefectId"]) || chainIds.contains(it["nextDefectId"]) }
        val out = mutableMapOf<String, Any?>()
        out["anchorDefectId"] = anchor.point.defectId
        out["buildingId"] = anchor.buildingId
        out["rootDefectId"] = ids.first()
        out["points"] = points
        out["summary"] = summary
        out["events"] = history
        return out
    }

    private fun pointView(r: Row): Map<String, Any?> {
        val m = mutableMapOf<String, Any?>()
        m["defectId"] = r.point.defectId
        m["code"] = r.code
        m["typeCode"] = r.point.typeCode
        m["subtypeCode"] = r.subtypeCode
        m["status"] = r.status
        m["roundId"] = r.point.roundId
        m["roundNo"] = r.roundNo
        m["surveyType"] = r.surveyType
        m["projectId"] = r.projectId
        m["observedOn"] = r.point.observedOn
        m["widthMm"] = r.point.widthMm
        m["lengthM"] = r.point.lengthM
        m["locationNodeId"] = r.point.locationNodeId
        m["memberCode"] = r.memberCode
        m["floorCode"] = r.point.floorCode
        m["memberType"] = r.point.memberType
        m["u"] = r.point.u
        m["v"] = r.point.v
        return m
    }

    private fun ratesView(r: DefectLineage.Rates): Map<String, Any?> =
        mapOf("widthMmPerYear" to r.widthMmPerYear, "lengthMmPerYear" to r.lengthMmPerYear, "days" to r.days)

    private fun allows(permission: String, projectId: UUID?): Boolean = try {
        access.requireProject(permission, projectId)
        true
    } catch (e: DomainException) {
        if (e.code() != CoreErrors.OUT_OF_PROJECT_SCOPE) {
            throw e
        }
        false
    }

    private fun lock(buildingId: UUID) {
        fld.jdbc().queryForObject("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", Any::class.java,
            "fld.lineage:$buildingId")
    }

    private fun append(type: String, building: UUID, prev: UUID, next: UUID, succession: String?, score: BigDecimal?,
                       reason: String?) {
        fld.jdbc().update(
            """
            INSERT INTO fld.defect_lineage_event(event_id, event_type, building_id, prev_defect_id, next_defect_id,
                                                 succession, match_score, reason, actor_id, at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent(), UuidV7.next(), type, building, prev, next, succession, score, reason,
            actor.actorIdOrSystem(), Timestamp.from(clock.instant()),
        )
    }

    private fun domainEvents(buildingId: UUID): List<DefectLineage.Event> = fld.jdbc().query(
        """
        SELECT seq, event_type, prev_defect_id, next_defect_id, succession, match_score, actor_id, at
          FROM fld.defect_lineage_event WHERE building_id = ? ORDER BY seq
        """.trimIndent(),
        { rs, _ ->
            DefectLineage.Event(rs.getLong("seq"), rs.getString("event_type"),
                rs.getObject("prev_defect_id", UUID::class.java), rs.getObject("next_defect_id", UUID::class.java),
                rs.getString("succession"), rs.getBigDecimal("match_score"), rs.getObject("actor_id", UUID::class.java),
                rs.getTimestamp("at").toInstant())
        }, buildingId,
    )

    /** 이벤트를 다시 읽어 프로젝션을 맞춘다(삭제 후 삽입 — 프로젝션은 읽기 모델이라 UPDATE · DELETE 허용) */
    private fun reproject(buildingId: UUID) {
        val proj = DefectLineage.project(domainEvents(buildingId))
        fld.jdbc().update("DELETE FROM fld.defect_lineage WHERE building_id = ?", buildingId)
        for (l in proj.values) {
            fld.jdbc().update(
                """
                INSERT INTO fld.defect_lineage(next_defect_id, prev_defect_id, building_id, succession, match_score,
                                               linked_seq, linked_by, linked_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(), l.nextDefectId, l.prevDefectId, buildingId, l.succession, l.score, l.linkedSeq,
                l.linkedBy, Timestamp.from(l.linkedAt),
            )
        }
    }

    private fun links(buildingId: UUID): List<DefectLineage.Link> = fld.jdbc().query(
        """
        SELECT prev_defect_id, next_defect_id, succession, match_score, linked_seq, linked_by, linked_at
          FROM fld.defect_lineage WHERE building_id = ? ORDER BY linked_seq
        """.trimIndent(),
        { rs, _ ->
            DefectLineage.Link(rs.getObject("prev_defect_id", UUID::class.java),
                rs.getObject("next_defect_id", UUID::class.java), rs.getString("succession"),
                rs.getBigDecimal("match_score"), rs.getLong("linked_seq"), rs.getObject("linked_by", UUID::class.java),
                rs.getTimestamp("linked_at").toInstant())
        }, buildingId,
    )

    private fun events(buildingId: UUID): List<Map<String, Any?>> = fld.jdbc().queryForList(
        """
        SELECT seq, event_type, prev_defect_id, next_defect_id, succession, match_score, reason, actor_id, at
          FROM fld.defect_lineage_event WHERE building_id = ? ORDER BY seq
        """.trimIndent(), buildingId,
    ).map { e ->
        val m = mutableMapOf<String, Any?>()
        m["seq"] = e["seq"]
        m["eventType"] = e["event_type"]
        m["prevDefectId"] = e["prev_defect_id"]
        m["nextDefectId"] = e["next_defect_id"]
        m["succession"] = e["succession"]
        m["matchScore"] = e["match_score"]
        m["reason"] = e["reason"]
        m["actorId"] = e["actor_id"]
        m["at"] = (e["at"] as Timestamp).toInstant()
        m
    }

    /** 회차 → (시설물 id, 프로젝트 id). 없으면 NOT_FOUND */
    private fun roundInfo(roundId: UUID): Pair<UUID, UUID?> = fld.jdbc().query(
        "SELECT building_id, project_id FROM fld.survey_round WHERE id = ?",
        { rs, _ -> Pair(rs.getObject("building_id", UUID::class.java), rs.getObject("project_id", UUID::class.java)) },
        roundId,
    ).firstOrNull() ?: throw DomainException(FldErrors.NOT_FOUND, "회차 없음: $roundId")

    private fun row(defectId: UUID): Row = rowsWhere("d.id = ?", defectId).firstOrNull()
        ?: throw DomainException(FldErrors.NOT_FOUND, "결함 없음: $defectId")

    /** ids 순서를 지킨 행 목록(없는 id 는 빠진다) */
    private fun rowsOf(ids: List<UUID>): List<Row> {
        val m = rowsWhere("d.id = ANY(?::uuid[])", ids.joinToString(",", "{", "}")).associateBy { it.point.defectId }
        return ids.mapNotNull { m[it] }
    }

    private fun buildingRows(buildingId: UUID): List<Row> = rowsWhere("r.building_id = ?", buildingId)

    private fun rowsWhere(where: String, arg: Any): List<Row> {
        val nodes = hashMapOf<UUID, FacQueryApi.LocationNode?>()
        return fld.jdbc().queryForList(
            """
            SELECT d.id, d.round_id, d.code, d.type_code, d.subtype_code, d.location_node_id, d.geom_norm::text AS geom,
                   d.attrs::text AS attrs, d.status, r.project_id, r.building_id, r.round_no, r.survey_type, r.started_on,
                   r.created_at AS round_created_at,
                   (SELECT max(m.measured_at) FROM fld.measurement m
                     WHERE m.defect_id = d.id AND NOT m.provisional AND m.item IN ('width_mm', 'length_m')) AS measured_at
              FROM fld.defect_current d JOIN fld.survey_round r ON r.id = d.round_id
             WHERE $where
             ORDER BY d.id
            """.trimIndent(), arg,
        ).map { x ->
            val nodeId = x["location_node_id"] as UUID?
            val node = if (nodeId == null) null else nodes.getOrPut(nodeId) { fac.locationNode(nodeId).orElse(null) }
            val attrs = fld.tree(x["attrs"] as String?)
            val (u, v) = centroid(fld.tree(x["geom"] as String?))
            Row(
                DefectLineage.Point(x["id"] as UUID, x["round_id"] as UUID, observedOn(x), x["type_code"] as String,
                    nodeId, node?.floorCode, node?.memberType, u, v, dec(attrs, "width_mm"), dec(attrs, "length_m")),
                x["code"] as String?, x["status"] as String?, x["subtype_code"] as String?, x["project_id"] as UUID?,
                x["building_id"] as UUID, (x["round_no"] as Number).toInt(), x["survey_type"] as String?, node?.code,
            )
        }
    }

    private fun observedOn(x: Map<String, Any?>): LocalDate {
        val measured = x["measured_at"] as Timestamp?
        if (measured != null) {
            return measured.toInstant().atZone(SEOUL).toLocalDate()
        }
        val started = x["started_on"] as java.sql.Date?
        if (started != null) {
            return started.toLocalDate()
        }
        return (x["round_created_at"] as Timestamp).toInstant().atZone(SEOUL).toLocalDate()
    }

    private companion object {
        val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")

        fun dec(attrs: JsonNode?, key: String): BigDecimal? {
            val n = attrs?.get(key) ?: return null
            return when {
                n.isNumber -> n.decimalValue()
                n.isTextual -> n.asText().toBigDecimalOrNull()
                else -> null
            }
        }

        /** 정규화 좌표 중심(Point · LineString · Polygon 꼭짓점 평균). 없으면 (null, null) */
        fun centroid(g: JsonNode?): Pair<Double?, Double?> {
            val coords = g?.path("coords") ?: return Pair(null, null)
            if (!coords.isArray || coords.isEmpty) {
                return Pair(null, null)
            }
            val pts = mutableListOf<JsonNode>()
            if (coords.size() == 2 && coords.get(0).isNumber) {
                pts.add(coords)
            } else {
                coords.forEach { c ->
                    if (c.isArray && c.size() == 2 && c.get(0).isNumber) {
                        pts.add(c)
                    } else if (c.isArray) {
                        c.forEach { cc -> if (cc.isArray && cc.size() == 2) pts.add(cc) }   // Polygon 고리
                    }
                }
            }
            if (pts.isEmpty()) {
                return Pair(null, null)
            }
            return Pair(pts.sumOf { it.get(0).asDouble() } / pts.size, pts.sumOf { it.get(1).asDouble() } / pts.size)
        }
    }
}
