package com.atomeng.erp.rpt.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.core.util.Hashing
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.common.identity.AtomAuthentication
import com.atomeng.common.web.http.IfMatch
import com.atomeng.erp.core.api.ProjectRoleQuery
import com.atomeng.erp.rpt.adapter.out.persistence.RptJdbc
import com.atomeng.erp.rpt.api.RptEvents
import com.atomeng.erp.rpt.application.port.EngineerQualificationPort
import com.atomeng.erp.rpt.domain.ReportStatus
import com.atomeng.erp.rpt.domain.ReportType
import com.atomeng.erp.rpt.domain.RptCodes
import com.atomeng.erp.rpt.domain.RptJson
import com.atomeng.erp.rpt.domain.drawing.DefectMapPng
import com.atomeng.erp.rpt.domain.drawing.DxfR12Writer
import com.atomeng.erp.rpt.domain.grade.GradeEngine
import com.atomeng.erp.rpt.domain.grade.GradeResult
import com.atomeng.erp.rpt.domain.grade.QuantityAggregator
import com.atomeng.erp.rpt.domain.grade.SafetyGrade
import com.atomeng.common.core.text.stripJava as jstrip
import com.atomeng.erp.rpt.domain.snapshot.SnapshotDocument.Defect
import java.math.BigDecimal
import java.nio.charset.StandardCharsets
import java.util.TreeMap
import java.util.UUID
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 자동 생성(compose) · 등급 확정 (FR-RPT-004~007 · 011, BR-RPT-001 · 002 · 005, 06-IMPL Step 5 · 6 · 7).
 * 1. BLOCKING 사전검증이 있으면 409 RPT-409-002(TC-RPT-003)
 * 2. 스냅샷에 고정된 rule 버전으로 등급 산정(순수 엔진) → grade_result · member_rating(근거 포함)
 * 3. 결함물량표 · 층별 외관조사망도(DXF R12 + 미리보기 PNG) → drawing_sheet
 * 4. 섹션/블록 자동 생성(수치 블록은 잠금) — 사람이 고친 섹션(source=HUMAN)은 재생성 때 유지
 * 5. 리비전 최초 compose 면 `rpt.report.drafted`(v0.2) 1회
 */
@Service
class ComposeService(
    private val sup: RevisionSupport,
    private val snapshots: SnapshotService,
    private val rules: RuleTableService,
    private val engine: GradeEngine,
    private val storage: RptStorage,
    private val sections: SectionService,
    private val outbox: OutboxPublisher,
    private val audit: AuditLog,
    private val roles: ProjectRoleQuery,
    private val qualification: EngineerQualificationPort,
) {

    private val rpt: RptJdbc = sup.jdbc()

    @Transactional
    fun compose(revId: UUID): Map<String, Any?> {
        val c = sup.lock(revId, "rpt:report:update")
        sup.requireStatus(c, ReportStatus.SNAPSHOT_FROZEN, ReportStatus.COMPOSING)
        val snap = rpt.get("snapshot", c.snapshotId())
        val blocking = RptJdbc.integer(snap, "blocking_count")
        if (blocking > 0) {
            throw DomainException(RptCodes.BLOCKING_ISSUES,
                "BLOCKING 사전검증 이슈 %d건 — 원천(FLD) 보완 후 재동결하세요".format(blocking))
                .with("blockingCount", blocking)
        }
        val doc = snapshots.document(c.snapshotId())
        val pinned = rules.load(RptJdbc.tree(rpt.jdbc().queryForObject(
            "SELECT rule_set_versions::text FROM rpt.snapshot WHERE id = ?", String::class.java, c.snapshotId())))
        val grade = engine.compute(doc, pinned.tables)

        // 등급 결과(재생성 시 교체, 확정 등급은 산정 결과가 같을 때만 유지)
        val prev = rpt.jdbc().queryForList(
            "SELECT id, computed_grade, final_grade, override_reason, decided_by, decided_at FROM rpt.grade_result "
                + "WHERE revision_id = ?", revId)
        rpt.jdbc().update("DELETE FROM rpt.member_rating WHERE grade_result_id IN "
            + "(SELECT id FROM rpt.grade_result WHERE revision_id = ?)", revId)
        rpt.jdbc().update("DELETE FROM rpt.grade_result WHERE revision_id = ?", revId)
        val gid = UuidV7.next()
        val scope = LinkedHashMap<String, Any?>()
        scope["floorScores"] = grade.floorScores
        scope["buildingScores"] = grade.buildingScores
        scope["appliedFloorRules"] = grade.appliedFloorRules
        rpt.jdbc().update("""
            INSERT INTO rpt.grade_result(id, revision_id, rule_set_versions, scope_tree, weighted_score, computed_grade,
                                         result_sha256)
            VALUES (?, ?, ?::jsonb, ?::jsonb, ?, ?, ?)
            """.trimIndent(), gid, revId, RptJdbc.json(grade.ruleVersions),
            RptJdbc.json(scope), grade.facilityScore, grade.computedGrade, grade.sha256())
        for (m in grade.memberRatings) {
            rpt.jdbc().update("""
                INSERT INTO rpt.member_rating(id, grade_result_id, building_code, floor_code, member_type, member_count,
                                              rating, score, weight, evidence)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb)
                """.trimIndent(), UuidV7.next(), gid, m.buildingCode, m.floorCode,
                m.memberType, m.memberCount, m.rating, m.score, m.weight, RptJdbc.json(m.evidence))
        }
        if (prev.isNotEmpty() && prev[0]["final_grade"] != null
            && grade.computedGrade == RptJdbc.str(prev[0], "computed_grade")) {
            // 확정자도 유지(QAR-01 최종 승인자 ≠ 등급 결정자 판정 근거)
            rpt.jdbc().update("UPDATE rpt.grade_result SET final_grade = ?, override_reason = ?, decided_by = ?, "
                + "decided_at = ? WHERE id = ?", RptJdbc.str(prev[0], "final_grade"),
                prev[0]["override_reason"], prev[0]["decided_by"], prev[0]["decided_at"], gid)
        }

        // 망도: 결함이 있는 (동, 층)마다 DXF + PNG
        rpt.jdbc().update("DELETE FROM rpt.drawing_sheet WHERE revision_id = ?", revId)
        val byFloor: MutableMap<String, MutableList<Defect>> = TreeMap()
        for (d in doc.defects) {
            byFloor.computeIfAbsent(d.buildingCode + "\u0000" + d.floorCode) { ArrayList() }.add(d)
        }
        val drawings = ArrayList<Map<String, String>>()
        for (e in byFloor.entries) {
            val k = e.key.split("\u0000")
            val sheet = DxfR12Writer.write(k[0], k[1], e.value)
            val png = DefectMapPng.render(e.value, 1200)
            val dxf = sheet.dxf.toByteArray(StandardCharsets.US_ASCII)
            val base = revId.toString() + "/drawings/" + k[0] + "-" + k[1]
            storage.put(RptStorage.RENDERS, "$base.dxf", dxf, "application/dxf")
            storage.put(RptStorage.RENDERS, "$base.png", png.bytes, "image/png")
            rpt.jdbc().update("""
                INSERT INTO rpt.drawing_sheet(id, revision_id, building_code, floor_code, dxf_object_key, dxf_sha256,
                                              png_object_key, entity_count)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(), UuidV7.next(), revId, k[0], k[1], "$base.dxf",
                Hashing.sha256Hex(dxf), "$base.png", sheet.entityCount)
            drawings.add(java.util.Map.of("buildingCode", k[0], "floorCode", k[1], "key", "$base.png",
                "caption", "%s %s 외관조사망도 — 결함 %d건".format(k[0], k[1], e.value.size)))
        }

        // 섹션 · 블록
        val report = c.report
        val type = ReportType.valueOf(RptJdbc.str(report, "report_type")!!)
        val content = LinkedHashMap<String, List<SectionService.NewBlock>>()
        val floors = HashSet<String>()
        doc.memberGroups.forEach { g -> floors.add(g.buildingCode + "/" + g.floorCode) }
        val meta = doc.meta!!
        content["ch1.overview"] = java.util.List.of(SectionService.NewBlock.locked("PARAGRAPH",
            "%s %s — 점검일 %s, 조사 동 %d개 · 층 %d개 · 부재 그룹 %d개 · 결함 %d건(스냅샷 v%d, SHA-256 %s…)."
                .format(meta.facilityName, type.displayName(), meta.inspectionDate,
                    doc.buildings.size, floors.size, doc.memberGroups.size, doc.defects.size,
                    RptJdbc.integer(snap, "snapshot_ver"), RptJdbc.str(snap, "sha256")!!.substring(0, 12)),
            java.util.Map.of("bound", java.util.List.of("meta.facilityName", "meta.inspectionDate", "defects.length"))))
        val qrows = ArrayList<List<String?>>()
        for (r in QuantityAggregator.aggregate(doc)) {
            qrows.add(java.util.List.of(r.buildingCode, r.floorCode, r.memberType, r.defectType,
                r.count.toString(), r.lengthM.toPlainString(), r.areaM2.toPlainString()))
        }
        content["ch4.quantities"] = java.util.List.of(SectionService.NewBlock.table(
            java.util.List.of("동", "층", "부재", "결함", "개소", "길이(m)", "면적(m²)"), qrows))
        val drawingBlocks = ArrayList<SectionService.NewBlock>()
        for (d in drawings) {
            drawingBlocks.add(SectionService.NewBlock.image(d["caption"], d["key"]))
        }
        if (drawingBlocks.isEmpty()) {
            drawingBlocks.add(SectionService.NewBlock.locked("PARAGRAPH", "기록된 결함이 없어 외관조사망도를 생략합니다.", null))
        }
        content["ch5.drawings"] = drawingBlocks
        val grows = ArrayList<List<String?>>()
        for (m in grade.memberRatings) {
            val ev = StringBuilder()
            for (e in m.evidence) {
                if (e.defectIds.isNotEmpty()) {
                    ev.append(if (ev.isEmpty()) "" else "; ").append(e.indicator).append(' ')
                        .append(RptJson.plain(e.value).toPlainString()).append(if (e.unit == "mm") "mm" else "")
                        .append("→").append(e.rating)
                }
            }
            grows.add(java.util.List.of(m.buildingCode, m.floorCode, m.memberType, m.memberCount.toString(),
                m.rating, RptJson.plain(m.score!!).toPlainString(), m.weight.toPlainString(),
                if (ev.isEmpty()) "결함 없음" else ev.toString()))
        }
        val summary = "가중 점수 %s → 산정 등급 %s (rule %s)%s".format(grade.facilityScore.toPlainString(),
            grade.computedGrade, grade.ruleVersions.values.distinct().joinToString(", "),
            if (grade.appliedFloorRules.isEmpty()) "" else " · 하한 규칙 " + grade.appliedFloorRules.joinToString(", "))
        content["ch6.condition"] = java.util.List.of(
            SectionService.NewBlock.table(java.util.List.of("동", "층", "부재", "부재 수", "등급", "점수", "가중치", "판정 근거"), grows),
            SectionService.NewBlock.locked("PARAGRAPH", summary, java.util.Map.of("bound", java.util.List.of("grade.facilityScore",
                "grade.computedGrade"))))
        content["ch7.opinion"] = java.util.List.of(SectionService.NewBlock.editable("PARAGRAPH",
            "결함 %d건을 조사하였으며 상태평가 결과는 위 표와 같다. 보수·보강 우선순위와 종합 의견은 책임기술자가 작성한다."
                .format(doc.defects.size)))
        sections.regenerate(revId, SECTIONS, content)

        val first = c.rev["drafted_at"] == null
        val now = sup.clock().instant()
        if (first) {
            rpt.jdbc().update("UPDATE rpt.report_revision SET drafted_at = ? WHERE id = ?", RptJdbc.ts(now), revId)
        }
        if (c.status() == ReportStatus.SNAPSHOT_FROZEN) {
            sup.transition(c, ReportStatus.COMPOSING)
        } else {
            sup.touch(revId)
        }
        sup.storeContentHash(revId)
        if (first) {
            outbox.publish(RptEvents.ReportDrafted(c.reportId(), revId, c.projectId(), c.revNo(), now))
        }
        val v = LinkedHashMap<String, Any?>(grade(revId, false))
        v["status"] = RptJdbc.str(rpt.get("report_revision", revId), "status")
        v["drawings"] = drawings.size
        v["drafted"] = first
        return v
    }

    @Transactional(readOnly = true)
    fun grade(revId: UUID): Map<String, Any?> = grade(revId, true)

    private fun grade(revId: UUID, checkAccess: Boolean): Map<String, Any?> {
        if (checkAccess) {
            sup.read(revId, "rpt:report:read")
        }
        val rows = rpt.jdbc().queryForList("SELECT * FROM rpt.grade_result WHERE revision_id = ?", revId)
        if (rows.isEmpty()) {
            throw DomainException(RptCodes.NOT_FOUND, "등급 산정 전입니다(compose 필요)")
        }
        val g: Map<String, Any?> = rows[0]
        val v = LinkedHashMap<String, Any?>()
        v["revisionId"] = revId
        v["ruleSet"] = RptJdbc.tree(g["rule_set_versions"])
        val members = ArrayList<Map<String, Any?>>()
        for (m in rpt.jdbc().queryForList("""
            SELECT building_code, floor_code, member_type, member_count, rating, score, weight, evidence::text AS evidence
              FROM rpt.member_rating WHERE grade_result_id = ? ORDER BY building_code, floor_code, member_type
            """.trimIndent(), g["id"])) {
            val x = LinkedHashMap<String, Any?>()
            x["buildingCode"] = m["building_code"]
            x["floorCode"] = m["floor_code"]
            x["memberType"] = m["member_type"]
            x["count"] = m["member_count"]
            x["rating"] = RptJdbc.str(m, "rating")
            x["score"] = m["score"]
            x["weight"] = m["weight"]
            x["evidence"] = RptJdbc.tree(m["evidence"])
            members.add(x)
        }
        v["members"] = members
        v["scopeTree"] = RptJdbc.tree(g["scope_tree"])
        v["weightedScore"] = g["weighted_score"]
        v["computedGrade"] = RptJdbc.str(g, "computed_grade")
        v["finalGrade"] = RptJdbc.str(g, "final_grade")
        v["overridden"] = g["final_grade"] != null && RptJdbc.str(g, "final_grade") != RptJdbc.str(g, "computed_grade")
        v["overrideReason"] = g["override_reason"]
        v["resultSha256"] = RptJdbc.str(g, "result_sha256")
        v["decidedBy"] = g["decided_by"]
        return v
    }

    /**
     * 책임기술자 등급 확정 / override (BR-RPT-005): 산정과 다르면 사유 100자 이상 + 근거 결함 1건 이상(스냅샷에 있는 번호),
     * 감사 로그(before/after). If-Match = 리비전 ETag.
     * 보안 검토 2026-10-19 RPT-07: 결정 · 변경은 그 프로젝트의 지정 책임기술자(core.project_member RESP 투입)만,
     * 그리고 hrq::api 자격이 오늘 기준 유효해야 한다(포트 [EngineerQualificationPort]) — 아니면 403.
     */
    @Transactional
    fun decide(revId: UUID, expectedVersion: Long, finalGrade: String, reason: String?,
               evidenceDefectIds: List<String>?): Map<String, Any?> {
        val c = sup.lock(revId, "rpt:grade:decide")
        IfMatch.check(expectedVersion, RptJdbc.version(c.rev))
        sup.requireStatus(c, ReportStatus.COMPOSING)
        requireResponsibleEngineer(c.projectId())
        val g: Map<String, Any?> = rpt.jdbc().queryForList("SELECT * FROM rpt.grade_result WHERE revision_id = ?", revId)
            .firstOrNull() ?: throw DomainException(RptCodes.STATE, "등급 산정 전입니다")
        val fin = SafetyGrade.valueOf(finalGrade)
        val computed = RptJdbc.str(g, "computed_grade")
        val evidence: List<String> = evidenceDefectIds ?: java.util.List.of()
        if (fin.name != computed) {
            if (reason == null || reason.jstrip().let { it.codePointCount(0, it.length) } < 100 || evidence.isEmpty()) {
                throw DomainException(RptCodes.OVERRIDE_REASON,
                    "산정 등급(%s)과 다르게 확정하려면 사유 100자 이상과 근거 결함 1건 이상이 필요합니다".format(computed))
            }
            val known = HashSet<String?>()
            snapshots.document(c.snapshotId()).defects.forEach { d -> known.add(d.id) }
            val unknown = evidence.filter { e -> !known.contains(e) }
            if (unknown.isNotEmpty()) {
                throw DomainException(RptCodes.OVERRIDE_REASON, "스냅샷에 없는 근거 결함: $unknown")
            }
        }
        val overridden = fin.name != computed
        rpt.jdbc().update("""
            UPDATE rpt.grade_result SET final_grade = ?, override_reason = ?, override_evidence = ?,
                   decided_by = ?, decided_at = now() WHERE id = ?
            """.trimIndent(), fin.name, if (overridden) reason!!.jstrip() else null,
            if (overridden) evidence.toTypedArray() else null, sup.actorId(), g["id"])
        sup.touch(revId)
        sup.storeContentHash(revId)
        val before = LinkedHashMap<String, Any?>()
        before["finalGrade"] = g["final_grade"]
        val after = LinkedHashMap<String, Any?>()
        after["computedGrade"] = computed
        after["finalGrade"] = fin.name
        after["overridden"] = overridden
        audit.append("RPT", AuditLog.Action.APPROVE, "GradeResult", RptJdbc.uuid(g, "id"), before, after)
        val v = LinkedHashMap<String, Any?>(grade(revId, false))
        v["revisionVersion"] = RptJdbc.version(rpt.get("report_revision", revId))
        return v
    }

    /** RPT-07: 지정 책임기술자(RESP) + 유효 자격. 시스템 실행(행위자 없음)은 웹 경계 밖이라 검사하지 않는다 */
    private fun requireResponsibleEngineer(projectId: UUID?) {
        val actor = sup.actorId()
        if (AtomAuthentication.currentPrincipal().isEmpty) {
            return
        }
        if (!roles.hasRole(actor, projectId, ProjectRoleQuery.RESP, sup.today())) {
            throw DomainException(RptCodes.NOT_RESPONSIBLE_ENGINEER,
                "등급 결정 · 변경은 이 프로젝트의 지정 책임기술자(RESP 투입)만 할 수 있습니다")
                .with("reason", "NOT_RESPONSIBLE_ENGINEER")
        }
        val q = qualification.responsibleEngineer(actor, sup.today())
        if (!q.valid) {
            throw DomainException(RptCodes.ENGINEER_NOT_QUALIFIED,
                "책임기술자 자격이 유효하지 않습니다(" + sup.today() + " 기준, HRQ 자격 확인)")
                .with("reason", "ENGINEER_NOT_QUALIFIED").with("basis", q.basis)
        }
    }

    @Transactional(readOnly = true)
    fun drawingDxf(revId: UUID, buildingCode: String, floorCode: String): ByteArray {
        sup.read(revId, "rpt:report:read")
        val rows = rpt.jdbc().queryForList("""
            SELECT dxf_object_key FROM rpt.drawing_sheet WHERE revision_id = ? AND building_code = ? AND floor_code = ?
            """.trimIndent(), revId, buildingCode, floorCode)
        if (rows.isEmpty()) {
            throw DomainException(RptCodes.NOT_FOUND, "망도 없음: %s %s".format(buildingCode, floorCode))
        }
        return storage.get(RptStorage.RENDERS, RptJdbc.str(rows[0], "dxf_object_key"))
    }

    companion object {
        /** 표준 섹션 키 · 제목 · 순서 */
        @JvmField
        val SECTIONS: List<Array<String>> = java.util.List.of(
            arrayOf("ch1.overview", "1. 개요"),
            arrayOf("ch4.quantities", "4. 결함물량표"),
            arrayOf("ch5.drawings", "5. 외관조사망도"),
            arrayOf("ch6.condition", "6. 상태평가 및 안전등급"),
            arrayOf("ch7.opinion", "7. 종합 의견"),
        )

        @JvmStatic
        internal fun nz(v: BigDecimal?): BigDecimal = v ?: BigDecimal.ZERO
    }
}
