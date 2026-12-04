package com.atomeng.erp.rpt.application

import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.core.util.Hashing
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.erp.eqp.api.CalibrationValidityPort
import com.atomeng.erp.fld.api.FldSurveyQuery
import com.atomeng.erp.rpt.adapter.out.persistence.RptJdbc
import com.atomeng.erp.rpt.api.RptEvents
import com.atomeng.erp.rpt.domain.ReportStatus
import com.atomeng.erp.rpt.domain.RptCodes
import com.atomeng.erp.rpt.domain.RptJson
import com.atomeng.common.core.text.isBlankJava as jblank
import com.atomeng.erp.rpt.domain.snapshot.SnapshotDocument
import com.atomeng.erp.rpt.domain.snapshot.SnapshotDocument.Defect
import java.nio.charset.StandardCharsets
import java.util.UUID
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 스냅샷 동결 · 사전검증 (FR-RPT-002 · 003, BR-RPT-002 · 003, 06-IMPL Step 3 · 4).
 * - FLD 공개 API 가 아직 없어 결함 · 부재 · 동 데이터는 요청 본문(합성 FLD export)으로 받는다
 * - 정규 JSON → SHA-256 → rpt-snapshots 저장 + rpt.snapshot(append-only) · 점검일 기준 rule 버전 고정
 * - 사전검증(스냅샷 문서만 대상 — 재현성): BLOCKING 이 있으면 SNAPSHOT_FROZEN → DRAFT(A6) 이고 compose 불가
 * - 검교정 유효성은 eqp::api [CalibrationValidityPort] 단일 진입점(BR-RPT-003, TC-RPT-003)
 */
@Service
class SnapshotService(
    private val sup: RevisionSupport,
    private val rules: RuleTableService,
    private val storage: RptStorage,
    private val calibration: CalibrationValidityPort,
    private val outbox: OutboxPublisher,
    private val fldQuery: FldSurveyQuery,
    private val ownership: FacilityOwnershipGuard,
) {

    @JvmRecord
    data class Issue(val ruleCode: String, val severity: String, val targetRef: Map<String, Any?>, val message: String)

    private val rpt: RptJdbc = sup.jdbc()

    @Transactional
    fun freeze(reportId: UUID, input: SnapshotDocument, facilityName: String?): Map<String, Any?> =
        freeze(reportId, input, facilityName, null)

    /**
     * fldRoundId 가 있으면 결함은 요청 본문 대신 fld::api [FldSurveyQuery.export] 에서 읽는다(06-IMPL Step 3 "요청 본문 → 모듈 API").
     * 동 · 부재 그룹(부재 수)은 FAC/HRQ 공개 API 전까지 요청 본문. 측정값은 FLD 확정 값만(잠정 · AI 미수락 제외).
     */
    @Transactional
    fun freeze(reportId: UUID, input: SnapshotDocument, facilityName: String?, fldRoundId: UUID?): Map<String, Any?> {
        var doc0 = input
        val report = rpt.lock("report", reportId)
        val cur = rpt.jdbc().queryForMap(
            "SELECT id FROM rpt.report_revision WHERE report_id = ? AND rev_no = ?", reportId, report["current_rev"])
        val c = sup.lock(RptJdbc.uuid(cur, "id"), "rpt:report:create")
        sup.requireStatus(c, ReportStatus.DRAFT, ReportStatus.SNAPSHOT_FROZEN, ReportStatus.COMPOSING)
        doc0.buildings.forEach { b -> ownership.requireLinkedToProject(c.projectId(), b.buildingId) }   // RPT-02b

        val watermarks = LinkedHashMap<String, Any?>()
        watermarks["fld"] = "request-body"
        if (fldRoundId != null) {
            if (doc0.defects.isNotEmpty()) {
                throw DomainException(RptCodes.INVALID, "defects 와 fldRoundId 를 함께 줄 수 없습니다")
            }
            val round = fldQuery.round(fldRoundId)
                .orElseThrow { DomainException(RptCodes.INVALID, "FLD 조사 회차 없음: $fldRoundId") }
            if (round.projectId != c.projectId()) {
                throw DomainException(RptCodes.INVALID, "보고서 프로젝트의 조사 회차가 아닙니다")
            }
            val ex = fldQuery.export(fldRoundId)
            val defects = ArrayList<Defect>()
            val skipped = ArrayList<String?>()
            val blds = doc0.buildings
            for (d in ex.defects!!) {   // Java 판도 null 이면 NPE
                val type = FLD_DEFECT_TYPES[d.typeCode]
                if (type == null) {
                    skipped.add(d.code)
                    continue
                }
                val bcode = blds.stream().filter { b -> d.buildingId == b.buildingId }
                    .map { b -> b.code }.findFirst()
                    .orElse(if (blds.size == 1) blds[0].code else null)
                defects.add(Defect(d.code, bcode, d.floorCode,
                    if (d.memberType == null) null else FAC_MEMBER_TYPES[d.memberType], d.memberCode, type,
                    d.widthMm, d.lengthM, d.areaM2, d.widthEquipmentId, d.widthMeasuredOn, null, d.memo))
            }
            doc0 = SnapshotDocument.of(doc0.schemaVersion, doc0.meta, doc0.buildings, doc0.memberGroups, defects)
            watermarks["fld"] = "fld::api"
            watermarks["roundId"] = fldRoundId.toString()
            watermarks["roundStatus"] = round.status
            watermarks["asOfSeq"] = ex.asOfSeq
            watermarks["skippedDefects"] = skipped
        }
        val fc = RptJdbc.str(report, "facility_class")
        val inspection = RptJdbc.localDate(report["inspection_date"])
        val pinned = rules.resolve(fc, inspection)
        val doc = doc0.withMeta(SnapshotDocument.Meta(reportId, RptJdbc.str(report, "report_type"),
            facilityName ?: RptJdbc.str(report, "title"), fc, inspection))
        val json = RptJson.canonicalBytes(doc)
        val sha = Hashing.sha256Hex(json)
        val ver: Int = rpt.jdbc().queryForObject(
            "SELECT coalesce(max(snapshot_ver), 0) + 1 FROM rpt.snapshot WHERE report_id = ?",
            Int::class.javaObjectType, reportId)!!
        val key = "$reportId/$ver.json"
        storage.put(RptStorage.SNAPSHOTS, key, json, "application/json")

        val issues = validate(doc, c.projectId())
        val blocking = issues.stream().filter { i -> i.severity == "BLOCKING" }.count().toInt()
        val snapId = UuidV7.next()
        rpt.jdbc().update("""
            INSERT INTO rpt.snapshot(id, report_id, revision_id, snapshot_ver, object_key, sha256, document,
                                     source_watermarks, rule_set_versions, defect_count, blocking_count, frozen_by)
            VALUES (?, ?, ?, ?, ?, ?, ?::jsonb, ?::jsonb, ?::jsonb, ?, ?, ?)
            """.trimIndent(),
            snapId, reportId, c.revId(), ver, key, sha, String(json, StandardCharsets.UTF_8),
            RptJdbc.json(watermarks), RptJdbc.json(pinned.tables.pinned()),
            doc.defects.size, blocking, sup.actorId())
        for (i in issues) {
            rpt.jdbc().update("""
                INSERT INTO rpt.validation_issue(id, revision_id, snapshot_id, rule_code, severity, target_ref, message)
                VALUES (?, ?, ?, ?, ?, ?::jsonb, ?)
                """.trimIndent(), UuidV7.next(), c.revId(), snapId, i.ruleCode, i.severity,
                RptJdbc.json(i.targetRef), i.message)
        }
        rpt.jdbc().update("UPDATE rpt.report_revision SET snapshot_id = ? WHERE id = ?", snapId, c.revId())
        // A6: DRAFT → SNAPSHOT_FROZEN, BLOCKING 이면 다시 DRAFT / 작성 중 재동결은 COMPOSING 유지
        if (c.status() == ReportStatus.DRAFT) {
            sup.transition(c, ReportStatus.SNAPSHOT_FROZEN)
            if (blocking > 0) {
                sup.transition(sup.lock(c.revId(), "rpt:report:create"), ReportStatus.DRAFT)
            }
        } else if (c.status() == ReportStatus.SNAPSHOT_FROZEN && blocking > 0) {
            sup.transition(c, ReportStatus.DRAFT)
        } else {
            sup.touch(c.revId())
        }
        outbox.publish(RptEvents.SnapshotFrozen(reportId, c.revId(), ver, sha, blocking))
        val v = LinkedHashMap<String, Any?>()
        v["reportId"] = reportId
        v["revisionId"] = c.revId()
        v["snapshotId"] = snapId
        v["snapshotVer"] = ver
        v["sha256"] = sha
        v["ruleSetVersions"] = pinned.tables.pinned()
        v["sourceWatermarks"] = watermarks
        v["defectCount"] = doc.defects.size
        v["blockingCount"] = blocking
        v["status"] = RptJdbc.str(rpt.get("report_revision", c.revId()), "status")
        v["issues"] = issues
        return v
    }

    /** 사전검증 규칙(06-IMPL Step 4 의 기본 규칙 중 이번 단계 대상) — 스냅샷 문서만 본다 */
    internal fun validate(doc: SnapshotDocument, projectId: UUID?): List<Issue> {
        val out = ArrayList<Issue>()
        val buildings = HashSet<String?>()
        doc.buildings.forEach { b -> buildings.add(b.code) }
        val groups = HashSet<String>()
        for (g in doc.memberGroups) {
            groups.add(g.buildingCode + "|" + g.floorCode + "|" + g.memberType)
            if (!buildings.contains(g.buildingCode)) {
                out.add(Issue("VAL-BUILDING-UNKNOWN", "BLOCKING", ref("member-group", g.buildingCode),
                    "부재 그룹의 동 코드가 동 목록에 없음: " + g.buildingCode))
            }
            if (g.memberCount <= 0 || !MEMBER_TYPES.contains(g.memberType)) {
                out.add(Issue("VAL-MEMBER-GROUP-INVALID", "BLOCKING", ref("member-group", g.buildingCode),
                    "부재 그룹 오류(부재 수 1 이상 · 부재유형 %s): %s/%s/%s".format(MEMBER_TYPES, g.buildingCode,
                        g.floorCode, g.memberType)))
            }
        }
        if (doc.memberGroups.isEmpty()) {
            out.add(Issue("VAL-NO-MEMBER-GROUP", "BLOCKING", ref("snapshot", "memberGroups"),
                "부재 그룹이 없어 상태평가를 할 수 없음"))
        }
        val ids = HashSet<String>()
        for (d in doc.defects) {
            if (d.id == null || !ids.add(d.id)) {
                out.add(Issue("VAL-DEFECT-ID", "BLOCKING", ref("defect", d.id.toString()),
                    "결함 표시번호 누락 또는 중복: " + d.id))
                continue
            }
            if (d.memberType == null || d.memberType.jblank() || !MEMBER_TYPES.contains(d.memberType)) {
                out.add(Issue("VAL-MEMBER-UNCLASSIFIED", "BLOCKING", ref("defect", d.id),
                    "부재 유형 미지정 결함(상태평가 불가): " + d.id))
            } else if (!groups.contains(d.buildingCode + "|" + d.floorCode + "|" + d.memberType)) {
                out.add(Issue("VAL-GROUP-MISSING", "BLOCKING", ref("defect", d.id),
                    "결함의 동·층·부재 그룹(부재 수)이 없음: " + d.id))
            }
            if (!DEFECT_TYPES.contains(d.defectType.toString())) {
                out.add(Issue("VAL-DEFECT-TYPE", "BLOCKING", ref("defect", d.id), "결함 유형 오류: " + d.defectType))
            }
            if ("CRACK" == d.defectType && d.widthMm == null) {
                out.add(Issue("VAL-CRACK-WIDTH-NULL", "BLOCKING", ref("defect", d.id),
                    "균열 결함인데 폭 미측정: " + d.id))
            }
            if (d.equipmentId != null && d.measuredOn != null) {
                val v = calibration.validate(d.equipmentId, d.measuredOn, projectId)
                if (!v.valid) {
                    out.add(Issue("VAL-CALIBRATION-EXPIRED", "BLOCKING", ref("measurement", d.id),
                        "측정 시점(%s) 검교정 무효 장비(%s) 측정값: %s (사유 %s)".format(d.measuredOn,
                            d.equipmentId, d.id, v.reason)))
                }
            }
            if (d.polyline == null || d.polyline.isEmpty()) {
                out.add(Issue("VAL-DRAWING-POLYLINE-MISSING", "WARNING", ref("defect", d.id),
                    "도면 좌표 없음 — 망도는 격자 위치로 표시: " + d.id))
            }
        }
        return out
    }

    @Transactional(readOnly = true)
    fun issues(revId: UUID): List<Map<String, Any?>> {
        val c = sup.read(revId, "rpt:report:read")
        if (c.snapshotId() == null) {
            return java.util.List.of()
        }
        return rpt.jdbc().queryForList("""
            SELECT rule_code AS "ruleCode", severity, target_ref::text AS "targetRef", message
              FROM rpt.validation_issue WHERE snapshot_id = ? ORDER BY severity, rule_code, message
            """.trimIndent(), c.snapshotId()).map { m ->
            val x = LinkedHashMap<String, Any?>(m)
            x["targetRef"] = RptJdbc.tree(m["targetRef"])
            x
        }
    }

    /** 동결 문서 로드(compose · 렌더 공용) */
    fun document(snapshotId: UUID?): SnapshotDocument {
        if (snapshotId == null) {
            throw DomainException(RptCodes.STATE, "스냅샷 동결 전입니다")
        }
        val s = rpt.get("snapshot", snapshotId)
        val n = RptJdbc.tree(rpt.jdbc().queryForObject("SELECT document::text FROM rpt.snapshot WHERE id = ?",
            String::class.java, snapshotId))
        try {
            return RptJson.MAPPER.treeToValue(n, SnapshotDocument::class.java)
        } catch (e: Exception) {
            throw IllegalStateException("스냅샷 문서 해석 실패: " + s["id"], e)
        }
    }

    companion object {
        @JvmField
        val MEMBER_TYPES: Set<String> = java.util.Set.of("FOUNDATION", "COLUMN", "BEAM", "SLAB", "WALL", "ROOF")

        @JvmField
        val DEFECT_TYPES: Set<String> = java.util.Set.of("CRACK", "SPALL", "REBAR_EXPOSURE", "EFFLORESCENCE", "LEAK")

        /** FLD 결함 유형(A1.3) → RPT 상태평가 결함 유형. 표에 없는 유형(COR · HCB · DEF · TLT · DMG · FIN)은 스냅샷 제외 + 워터마크 기록 */
        @JvmField
        internal val FLD_DEFECT_TYPES: Map<String, String> = java.util.Map.of("CRK", "CRACK", "SPA", "SPALL", "SPL",
            "SPALL", "RBX", "REBAR_EXPOSURE", "EFF", "EFFLORESCENCE", "LEK", "LEAK")

        /** FAC 부재 유형 → RPT 부재 유형(STAIR · ETC · 미연결 = 미분류 → VAL-MEMBER-UNCLASSIFIED, BR-FLD-001) */
        @JvmField
        internal val FAC_MEMBER_TYPES: Map<String, String> = java.util.Map.of("COL", "COLUMN", "GIR", "BEAM", "BEAM",
            "BEAM", "SLAB", "SLAB", "WALL", "WALL", "FDN", "FOUNDATION")

        private fun ref(type: String, id: String?): Map<String, Any?> = java.util.Map.of("module", "fld", "type", type, "id", id)
    }
}
