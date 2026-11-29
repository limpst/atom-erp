package com.atomeng.erp

import com.atomeng.common.identity.PermissionScope
import com.atomeng.common.identity.Role
import com.atomeng.common.identity.authz.PermissionRegistry
import com.atomeng.erp.support.IntegrationTestBase
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.util.Locale
import java.util.Objects
import java.util.UUID
import java.util.regex.Pattern
import java.util.stream.Collectors
import java.util.stream.Stream
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.MethodSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.core.io.support.PathMatchingResourcePatternResolver
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

/**
 * 00-IMPL Step 4 권한 매트릭스 테스트 — 설계 00 v0.3 §8.2 표(12역할 × 11모듈 = 132셀) 전수.
 *
 * ① 셀 단위(132건): 표 원문 셀을 이 클래스의 독립 해석기로 풀어 기대 권한·범위 집합을 만들고,
 * DB(core.role_permission, 생성기 tools/gen_role_permission_seed.py 로 만든 V0002 시드)를 읽은
 * PermissionRegistry 결과와 **정확히 일치**하는지 검사한다.
 * ② HTTP 단위: @RequirePermission 이 붙은 프로브 엔드포인트로 대표 시나리오(행 수준 권한 포함)를 검증한다.
 */
class PermissionMatrixTest : IntegrationTestBase() {

    @Autowired
    lateinit var registry: PermissionRegistry

    // ---------------------------------------------------------------- ① 셀 단위 132건

    @Test
    @DisplayName("Step4: 매트릭스는 12역할(EMPLOYEE·FIN·AUDITOR 포함) × 11모듈 = 132셀")
    fun matrixCoversAllRolesAndModules() {
        val all = cells().toList()
        assertThat(all).hasSize(132)
        assertThat(all.stream().map { a -> a.get()[0] as String }.collect(Collectors.toSet()))
            .isEqualTo(Stream.of(*Role.values()).map { r -> r.name }.collect(Collectors.toSet()))
    }

    @ParameterizedTest(name = "[{index}] {0} × {1} = \"{2}\"")
    @MethodSource("cells")
    @DisplayName("Step4 §8.2 셀: DB 권한 = 표 해석 결과")
    fun cell(role: String, module: String, cellText: String) {
        val expected: MutableMap<String, PermissionScope> = Interpreter.grants(role, module, cellText)
        val prefix = module.lowercase(Locale.getDefault()) + ":"
        // 보안 검토 정책 결정(2026-10-19 §2)으로 바뀐 셀 — permission-policy/*.csv (role,permission,scope|-,근거 ID)
        val matrixRes: Set<String> = Interpreter.matrixResources(module)
        for (o in policyOverrides()) {
            if (o[0] == role && o[1].startsWith(prefix) && matrixRes.contains(o[1].split(":")[1])) {
                if ("-" == o[2]) {
                    expected.remove(o[1])
                } else {
                    expected.put(o[1], PermissionScope.valueOf(o[2]))
                }
            }
        }
        val actual: Map<String, PermissionScope> = registry.permissionsOf(Role.valueOf(role)).entries.stream()
            .filter { e -> e.key.startsWith(prefix) }
            // 모듈 설계서 A2 의 세분 권한(fac:building:* 등)은 8.2 매트릭스 범위 밖 → 매트릭스 리소스만 비교
            .filter { e -> Interpreter.matrixResources(module).contains(e.key.split(":")[1]) }
            .collect(
                Collectors.toMap(
                    { e: Map.Entry<String, PermissionScope> -> e.key },
                    { e: Map.Entry<String, PermissionScope> -> e.value },
                ),
            )
        assertThat(actual).`as`("%s × %s (%s)", role, module, cellText).isEqualTo(expected)
    }

    /** 표 셀 해석기 (생성기와 독립 구현, 같은 규칙 — 클래스 문서 참조) */
    class Interpreter private constructor() {
        companion object {
            @JvmField
            val DEFAULT: Map<String, String> = java.util.Map.ofEntries(
                java.util.Map.entry("SAL", "opportunity"), java.util.Map.entry("FAC", "facility"),
                java.util.Map.entry("HRQ", "engineer"),
                java.util.Map.entry("EQP", "equipment"), java.util.Map.entry("FLD", "defect"),
                java.util.Map.entry("RPT", "report"),
                java.util.Map.entry("QAR", "review"), java.util.Map.entry("CST", "budget"),
                java.util.Map.entry("PTL", "share"),
                java.util.Map.entry("DEM", "supervision-log"), java.util.Map.entry("AIP", "inference-job"),
            )

            @JvmField
            val QUALIFIER: MutableMap<String, String> = HashMap()

            init {
                QUALIFIER.put("가용인력", "availability")
                QUALIFIER.put("대여", "checkout")
                QUALIFIER.put("계약", "contract")
                QUALIFIER.put("의견", "comment")
                QUALIFIER.put("시간", "timesheet")
                QUALIFIER.put("경비", "expense")
                QUALIFIER.put("견적", "estimate")
                QUALIFIER.put("라벨 과제", "label-task")
                QUALIFIER.put("청구", "invoice")
                QUALIFIER.put("감사로그", "audit-log")
                // 본인·공유분 = 기본 리소스
            }

            @JvmField
            val SELF: Set<String> = java.util.Set.of("본인", "시간", "경비", "라벨 과제")

            /** 이 모듈 열(column)의 8.2 표 셀들에서 실제로 나오는 리소스 집합 — 모듈 세부 권한(A2)은 비교 대상 밖 */
            @JvmStatic
            fun matrixResources(module: String): Set<String> {
                val r: MutableSet<String> = java.util.HashSet()
                try {
                    cells().filter { a -> a.get()[1] == module }.forEach { a ->
                        grants(a.get()[0] as String, module, a.get()[2] as String).keys
                            .forEach { p -> r.add(p.split(":")[1]) }
                    }
                } catch (e: Exception) {
                    throw IllegalStateException(e)
                }
                return r
            }

            @JvmField
            val TOKEN: Pattern = Pattern.compile("([CRUDA]+)(?:\\(([^)]*)\\))?(◐)?")

            @JvmStatic
            fun grants(role: String, module: String, cell: String): MutableMap<String, PermissionScope> {
                val mod = module.lowercase(Locale.getDefault())
                val m: MutableMap<String, PermissionScope> = HashMap()
                // Java String.trim() = 코드값 <= ' ' 제거
                when (cell.trim { it <= ' ' }) {
                    "-" -> {
                        return m
                    }
                    "설정" -> {
                        m.put("$mod:setting:update", PermissionScope.ALL)
                        return m
                    }
                    "템플릿" -> {
                        m.put("rpt:template:update", PermissionScope.ALL)
                        return m
                    }
                    "체크리스트" -> {
                        m.put("qar:checklist:update", PermissionScope.ALL)
                        return m
                    }
                    "모델 배포" -> {
                        m.put("aip:model:deploy", PermissionScope.ALL)
                        return m
                    }
                    else -> { }
                }
                val scoped = cell.contains("◐")
                val t = TOKEN.matcher(cell)
                while (t.find()) {
                    val qual: String? = t.group(2)
                    // QUALIFIER.getOrDefault(qual, DEFAULT.get(module)) — QUALIFIER 값은 null 이 없다
                    val res: String? = if (qual == null) DEFAULT[module] else (QUALIFIER[qual] ?: DEFAULT[module])
                    val scope = if (scoped) {
                        if ("CUSTOMER" == role) {
                            PermissionScope.CLIENT
                        } else if (qual != null && SELF.contains(qual)) {
                            PermissionScope.SELF
                        } else {
                            PermissionScope.PROJECT
                        }
                    } else {
                        if ("본인" == qual) PermissionScope.SELF else PermissionScope.ALL
                    }
                    for (ch in t.group(1).toCharArray()) {
                        val action = when (ch) {
                            'C' -> "create"
                            'R' -> "read"
                            'U' -> "update"
                            'D' -> "delete"
                            else -> "approve"
                        }
                        m.put("$mod:$res:$action", scope)
                    }
                }
                assertThat(m).`as`("해석 불가 셀 %s/%s: %s", role, module, cell).isNotEmpty()
                return m
            }
        }
    }

    // ---------------------------------------------------------------- ② HTTP 프로브 (00-IMPL permission-matrix.csv 예시 포함)

    lateinit var engineer: UUID
    lateinit var projectA: UUID
    lateinit var projectB: UUID

    @BeforeEach
    fun projects() {
        val sales = actor()
        val client = createClient(sales, "합성발주처-matrix-" + UUID.randomUUID())
        projectA = project(client, "합성 A")
        projectB = project(client, "합성 B")
        engineer = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO core.employee(id, emp_no, name, hire_date, created_by, updated_by) " +
                "VALUES (?, ?, '합성기술자', DATE '2025-01-01', ?, ?)",
            engineer,
            "M-" + engineer.toString().substring(0, 8), engineer, engineer,
        )
        jdbc.update(
            "INSERT INTO core.project_member(project_id, employee_id, role_in_project, from_date, to_date) " +
                "VALUES (?, ?, 'PART', ?, ?)",
            projectA, engineer, LocalDate.now().minusDays(1),
            LocalDate.now().plusDays(10),
        )
    }

    private fun project(client: UUID, name: String): UUID {
        val r = mvc.perform(
            `as`(
                postJson(
                    "/api/v1/core/projects",
                    "{\"name\":\"" + name +
                        "\",\"serviceType\":\"PRECISE_DIAG\",\"clientId\":\"" + client + "\"}",
                ),
                actor(), "PM",
            ),
        ).andReturn()
        return UUID.fromString(json(r).get("id").asText())
    }

    @ParameterizedTest(name = "{0} {1} {2} → {3}")
    @CsvSource(
        "ENG,      POST, /api/v1/test/fld/projects/{A}/defects,   200",
        "ENG,      POST, /api/v1/test/fld/projects/{B}/defects,   403",
        "PM,       POST, /api/v1/test/fld/projects/{B}/defects,   403",
        "QA,       POST, /api/v1/test/qar/reviews/R1:approve,     200",
        "FIN,      POST, /api/v1/test/qar/reviews/R1:approve,     403",
        "SALES,    GET,  /api/v1/test/cst/projects/{A}/budget,    403",
        "EXEC,     GET,  /api/v1/test/cst/projects/{A}/budget,    200",
        "AUDITOR,  GET,  /api/v1/test/cst/projects/{B}/budget,    200",
        "CUSTOMER, GET,  /api/v1/test/hrq/engineers,              403",
        "SALES,    GET,  /api/v1/test/hrq/availability,           200",
        "ENG,      GET,  /api/v1/test/hrq/availability,           403",
        "EMPLOYEE, POST, /api/v1/test/cst/expenses,               200",
        "ENG,      POST, /api/v1/test/cst/expenses,               403",
        "AUDITOR,  GET,  /api/v1/test/aip/audit-logs,             200",
        "SYSADMIN, GET,  /api/v1/test/aip/audit-logs,             403",
        "SYSADMIN, POST, /api/v1/test/aip/models/M1:deploy,       200",
        "PM,       POST, /api/v1/test/aip/models/M1:deploy,       403",
        "LABELER,  POST, /api/v1/test/aip/label-tasks,            200",
        "AUDITOR,  POST, /api/v1/test/aip/label-tasks,            403",
    )
    @DisplayName("Step4 HTTP: @RequirePermission + 행 수준 권한")
    fun http(role: String, method: String, path: String, expected: Int) {
        val actor = if ("ENG" == role) engineer else actor()
        val url = path.replace("{A}", projectA.toString()).replace("{B}", projectB.toString())
        mvc.perform(
            `as`(request(HttpMethod.valueOf(method), url), actor, role)
                .contentType(MediaType.APPLICATION_JSON).content("{}"),
        )
            .andExpect(status().`is`(expected))
    }

    companion object {
        private val MODULES: List<String> =
            java.util.List.of("SAL", "FAC", "HRQ", "EQP", "FLD", "RPT", "QAR", "CST", "PTL", "DEM", "AIP")

        // Java String.split(regex) 와 같은 동작(끝의 빈 문자열 버림)
        private val COMMA: Pattern = Pattern.compile(",")

        @JvmStatic
        fun cells(): Stream<Arguments> {
            val out = ArrayList<Arguments>()
            PermissionMatrixTest::class.java.getResourceAsStream("/permission-matrix-8.2.csv").use { input ->
                BufferedReader(InputStreamReader(Objects.requireNonNull(input), StandardCharsets.UTF_8)).use { r ->
                    val lines: List<String> = r.lines().filter { l -> !l.isBlank() }.toList()
                    val header: List<String> = java.util.List.of(*COMMA.split(lines[0]))
                    assertThat(header.subList(1, header.size)).isEqualTo(MODULES)
                    for (line in lines.subList(1, lines.size)) {
                        val c = line.split(",") // = Java split(",", -1): 빈 칸 유지
                        for (i in 1 until c.size) {
                            out.add(Arguments.of(c[0], header[i], c[i]))
                        }
                    }
                }
            }
            return out.stream()
        }

        /**
         * 정책 결정으로 설계 표와 달라진 권한 목록. 파일 하나 = 결정 하나(예: `permission-policy/PTL-01.csv`).
         * 줄 형식 `ROLE,module:resource:action,SCOPE 또는 -,근거`. `#` 으로 시작하는 줄은 주석.
         */
        @JvmStatic
        fun policyOverrides(): List<Array<String>> {
            try {
                val resolver = PathMatchingResourcePatternResolver()
                val out = ArrayList<Array<String>>()
                for (res in resolver.getResources("classpath*:permission-policy/*.csv")) {
                    BufferedReader(InputStreamReader(res.inputStream, StandardCharsets.UTF_8)).use { r ->
                        r.lines().map { l -> l.trim { it <= ' ' } }.filter { l -> !l.isEmpty() && !l.startsWith("#") }
                            .forEach { l -> out.add(l.split(",").toTypedArray()) }
                    }
                }
                return out
            } catch (e: java.io.IOException) {
                throw IllegalStateException(e)
            }
        }
    }
}
