package com.atomeng.devserver

import com.atomeng.devserver.DevSeed.Companion.ENG
import com.atomeng.devserver.DevSeed.Companion.EXEC
import com.atomeng.devserver.DevSeed.Companion.PM
import com.atomeng.devserver.DevSeed.Companion.id
import com.atomeng.devserver.DevSeed.Companion.log
import com.atomeng.devserver.DevSeed.Companion.map
import com.fasterxml.jackson.databind.JsonNode
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

/**
 * dev 시드 — 결함 계보(회차별 같은 균열) 합성 이력. 실제 HTTP API 로만 만든다(직접 SQL 없음). 전부 합성 값.
 * <ul>
 *   <li>한빛타워(DevSeedRound2 의 현장조사 건물)에 지난 점검 2회: 2년 전 정기점검 · 1년 전 정밀점검 — 각각 별도 합성 프로젝트 · 회차</li>
 *   <li>2F 기둥 X2Y2 균열: 0.15 → 0.25 → (지금 회차 0.35mm) 연결 = 진전(PROGRESSED) 2개 → 진행 그래프 3점</li>
 *   <li>1F 기둥 X1Y1 균열: 0.20 → 0.20mm 연결 = 동일(UNCHANGED) 1개, 지금 회차 결함은 일부러 연결하지 않음 → 연결 후보 화면 연습용</li>
 * </ul>
 * 구역 잠금 TC-FLD-011(묶음 X): 1년 전 1F X1Y1 결함은 지금 회차에서 연결도 carry 도 없다. 그래서 지금 회차의 <b>마지막 구역</b>을
 * 잠그면 422 FLD-422-005(승계 미지정)가 난다 — 회차 매칭 화면(승계 상태 지정) 연습용이라 시드에서 미리 지정하지 않는다.
 * DevSeedRound2 가 잠그는 계단실 구역은 마지막 구역이 아니고 그때는 지난 회차도 없어서 시드 순서는 그대로 둔다.
 */
class DevSeedLineage(private val s: DevSeed, private val today: LocalDate) {

    private val hlcCounter = AtomicInteger()

    fun run(projectA: UUID) {
        val current = s.call("GET", "/api/v1/fld/rounds?projectId=$projectA", null, PM, "PM", null)
        if (current.size() == 0) {
            log("계보 건너뜀 — 현장조사 회차 없음")
            return
        }
        val building = UUID.fromString(current.get(0).get("buildingId").asText())
        val tree = s.call("GET", "/api/v1/fac/buildings/$building/nodes", null, PM, "PM", null)
        val c1 = node(tree, "1F-C-X1Y1")
        val c2 = node(tree, "2F-C-X2Y2")
        val now = s.call("GET", "/api/v1/fld/rounds/" + current.get(0).get("id").asText() + "/defects", null, PM, "PM", null)
        val cur2F = now.firstOrNull { it.path("locationNodeId").asText() == c2.toString() }
        val client = s.call("GET", "/api/v1/core/projects/$projectA", null, EXEC, "EXEC", null).get("clientId").asText()

        val y2 = today.minusYears(2)
        val y1 = today.minusYears(1)
        val r2024 = pastRound(client, building, "(합성) 한빛타워 정기안전점검 " + y2.year, y2, "REGULAR")
        val r2025 = pastRound(client, building, "(합성) 한빛타워 정밀안전점검 " + y1.year, y1, "PRECISE_INSPECTION")
        val a1 = crack(r2024, c2, 0.40, "0.15", "1.40", y2)
        val a2 = crack(r2025, c2, 0.41, "0.25", "1.80", y1)
        val b1 = crack(r2024, c1, 0.41, "0.20", "1.00", y2)
        val b2 = crack(r2025, c1, 0.41, "0.20", "1.05", y1)
        link(a2, a1, "PROGRESSED")
        if (cur2F != null) {
            link(UUID.fromString(cur2F.get("id").asText()), a2, "PROGRESSED")
        }
        link(b2, b1, "UNCHANGED")
        log("계보 이력 — 지난 회차 2(" + y2 + " · " + y1 + ") · 결함 4 · 연결 " + (if (cur2F != null) 3 else 2) +
            " (2F X2Y2 진전 사슬 3점, 1F X1Y1 지금 회차는 미연결)")
    }

    /** 지난 점검 = 별도 합성 프로젝트 + 회차(시작일) + 구역(ENG). 투입 기간은 지금까지 열어 둔다(시드 push 가 범위 검사를 통과하게) */
    private fun pastRound(client: String, building: UUID, name: String, on: LocalDate, type: String): Pair<UUID, UUID> {
        val project = id(s.call("POST", "/api/v1/core/projects", map("name", name, "serviceType", "PRECISE_DIAG",
            "clientId", client, "startDate", on.minusMonths(1).toString(), "endDate", today.plusMonths(6).toString()),
            PM, "PM", null))
        val from = on.minusMonths(1).toString()
        val to = today.plusMonths(6).toString()
        s.call("POST", "/api/v1/core/projects/$project/members",
            map("employeeId", PM, "roleInProject", "RESP", "fromDate", from, "toDate", to), EXEC, "EXEC", null)
        s.call("POST", "/api/v1/core/projects/$project/members",
            map("employeeId", ENG, "roleInProject", "PART", "fromDate", from, "toDate", to), PM, "PM", null)
        val round = id(s.call("POST", "/api/v1/fld/rounds", map("projectId", project, "buildingId", building,
            "surveyType", type, "startedOn", on.toString()), PM, "PM", null))
        val zone = id(s.call("POST", "/api/v1/fld/rounds/$round/zones", map("zoneName", "전체(지난 점검)",
            "assigneeId", ENG), PM, "PM", null))
        return Pair(round, zone)
    }

    /** 균열 1건 — 폭 · 길이 육안 측정, 측정일 = 그 점검일 10:00 KST */
    private fun crack(rz: Pair<UUID, UUID>, node: UUID, u: Double, width: String, length: String, on: LocalDate): UUID {
        val d = UUID.randomUUID()
        val at = on.atTime(10, 0).atZone(SEOUL).toOffsetDateTime().toString()
        val device = UUID.fromString("00000000-0000-7000-8000-00000000dc0c")
        val ops = listOf(
            op(d, "DefectCreated", map("zoneId", rz.second, "typeCode", "CRK", "subtypeCode", "FLEXURE",
                "locationNodeId", node, "geomNorm", map("type", "LineString",
                    "coords", listOf(listOf(u, 0.33), listOf(u + 0.05, 0.34))))),
            op(d, "DefectMeasured", map("item", "width_mm", "value", width.toDouble(), "unit", "mm", "method", "VISUAL",
                "measuredAt", at)),
            op(d, "DefectMeasured", map("item", "length_m", "value", length.toDouble(), "unit", "m", "method", "VISUAL",
                "measuredAt", at)),
        )
        val r = s.call("POST", "/api/v1/fld/sync/push", map("deviceId", device, "roundId", rz.first,
            "clientLastPulledSeq", 0, "ops", ops), ENG, "ENG", null)
        for (x in r.get("results")) {
            if ("ACCEPTED" != x.get("status").asText()) {
                throw IllegalStateException("계보 시드 op 거부: $x")
            }
        }
        return d
    }

    private fun op(defect: UUID, type: String, payload: MutableMap<String, Any?>): MutableMap<String, Any?> {
        Thread.sleep(2)   // HLC 단조 증가
        return map("opId", UUID.randomUUID(), "defectId", defect, "eventType", type, "payload", payload,
            "hlc", "%016d:%04d:%s".format(System.currentTimeMillis(), hlcCounter.incrementAndGet() % 10000, "dc0c"))
    }

    private fun link(next: UUID, prev: UUID, succession: String) {
        s.call("POST", "/api/v1/fld/defects/$next/lineage", map("prevDefectId", prev, "succession", succession), ENG, "ENG",
            null)
    }

    private companion object {
        val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")

        fun node(nodes: JsonNode, code: String): UUID {
            for (n in nodes) {
                if (code == n.get("code").asText()) {
                    return UUID.fromString(n.get("id").asText())
                }
                if (n.has("children")) {
                    try {
                        return node(n.get("children"), code)
                    } catch (ignored: IllegalStateException) {
                        // 다른 가지
                    }
                }
            }
            throw IllegalStateException("위치 노드 없음: $code")
        }
    }
}
