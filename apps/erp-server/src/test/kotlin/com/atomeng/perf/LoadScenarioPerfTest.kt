package com.atomeng.perf

import com.atomeng.devserver.DevAipWorker
import com.atomeng.devserver.DevPublicApiStub
import com.atomeng.devserver.DevSeed
import com.atomeng.devserver.DevSeedHrqInput
import com.atomeng.devserver.DevSeedRound2
import com.atomeng.devserver.DevSeedRound4
import com.atomeng.devserver.DevSeedWorkplace
import com.atomeng.erp.ErpServerApplication
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ObjectNode
import com.zaxxer.hikari.HikariDataSource
import io.micrometer.core.instrument.MeterRegistry
import java.io.IOException
import java.lang.management.ManagementFactory
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Random
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import javax.sql.DataSource
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.ObjectProvider
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.context.ApplicationContext
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.context.TestPropertySource

/**
 * 성능 · 부하 시험(묶음 Y1, 2026-12-04) — 동시 사용자 50명이 9개 화면의 API 를 섞어 부른다(실제 포트 · JDK HttpClient).
 *
 * 구성: `@SpringBootTest(RANDOM_PORT)` + 성능 전용 내장 PostgreSQL([PerfPg], pg_stat_statements) + dev 서버와 같은 합성 시드
 * ([DevSeed] 전체 + 합성 청구 60건). 설정 · 스케줄러는 dev 서버(DevServer)와 같다(local-noauth · outbox relay 켜짐). 외부 API 는 WireMock 대역.
 *
 * 화면(가중치): 대시보드(프로젝트 · EVM · 수익성) 15 · 프로젝트 목록 15 · 시설물 10 · FLD 동기화 push 10 · pull 10 · 보고서 조회 10 ·
 * 미수 aging 10 · 내 할 일(역할별 inbox) 10 · 고객 포털 10. 사용자마다 화면 하나를 고르고 think time(기본 100~500 ms) 뒤 다음 화면.
 *
 * 기록: API 별 p50 · p95 · p99 · 오류율 · 처리량, Hikari 커넥션 대기(100 ms 표본 + Micrometer acquire), 느린 SQL 상위 20(pg_stat_statements),
 * 느린 API 상위 10, 기계 부하(/proc/loadavg). 결과 = `apps/erp-server/build/perf/perf-<시각>.json` · `.md`.
 * 판정(강제 없음): 스모크(화면마다 1번, 2xx)만 assert 한다. 회귀 기준 제안은 docs/PERFORMANCE_BASELINE_20261204.md.
 *
 * 기본 시험 묶음에서 빠진다(@Tag perf, 루트 build.gradle.kts). 실행:
 * `~/atom-erp-kt/kgradle.sh :apps:erp-server:test -PincludePerf --tests 'com.atomeng.perf.*'`
 * 환경변수: PERF_USERS(50) · PERF_WARMUP_SEC(20) · PERF_DURATION_SEC(150) · PERF_THINK_MIN_MS(100) · PERF_THINK_MAX_MS(500) · PERF_INVOICES(60).
 */
@Tag("perf")
@SpringBootTest(
    classes = [ErpServerApplication::class, DevAipWorker.Config::class],
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
)
@ActiveProfiles("local-noauth")
@TestPropertySource(properties = ["atom.sal.collect.enabled=false"])
class LoadScenarioPerfTest {

    @field:LocalServerPort
    private var port: Int = 0

    @Autowired
    private lateinit var ctx: ApplicationContext

    @Autowired
    private lateinit var dataSource: DataSource

    @Autowired
    private lateinit var meters: ObjectProvider<MeterRegistry>

    private val om: ObjectMapper = ObjectMapper().findAndRegisterModules()
    private val http: HttpClient = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
        .connectTimeout(Duration.ofSeconds(10)).build()
    private val rec = LoadRecorder()
    private val today: LocalDate = LocalDate.now(SEOUL)
    private lateinit var base: String
    private lateinit var fx: Fixture

    @Test
    @DisplayName("동시 사용자 50명 · 9개 화면 혼합 부하 — p50/p95/p99 · 오류율 · 처리량 · DB 커넥션 대기 · 느린 SQL · 느린 API 기록")
    fun mixedLoad() {
        val cfg = Config.fromEnv()
        val loadAtStart = loadAvg()
        base = "http://127.0.0.1:$port"

        // 1) 합성 시드 — dev 서버와 같은 API 시드 + 미수 aging 용 합성 청구
        val seedT0 = System.nanoTime()
        DevSeed(base, EVIDENCE).run()
        DevSeedWorkplace(ctx).run()
        DevSeedHrqInput(ctx).run()
        fx = discover()
        val invoices = seedInvoices(cfg.invoices)
        val seedSec = (System.nanoTime() - seedT0) / 1e9
        println("[perf] 시드 ${"%.1f".format(seedSec)} s · 프로젝트 ${fx.projects.size}(대시보드 ${fx.dashboardProjects.size}) · 시설물 ${fx.buildings.size} · " +
            "보고서 ${fx.reports.size} · FLD 회차 ${fx.roundId} · 청구 $invoices")

        // 2) 스모크 — 화면마다 1번. 경로 · 권한이 틀리면 여기서 멈춘다(부하 결과를 오염시키지 않게)
        val smokeFailures = mutableListOf<String>()
        val smoke = Vu(0, Random(7), smokeFailures)
        actions.forEach { a -> a.exec(smoke) }
        assertThat(smokeFailures).describedAs("스모크(화면마다 1번) 실패").isEmpty()

        // 3) 부하 — 예열(기록 안 함) 뒤 측정
        val hikari = dataSource.unwrap(HikariDataSource::class.java)
        val pool = PoolSampler(hikari)
        val sys = SysSampler()
        val sampler = Executors.newScheduledThreadPool(2)
        sampler.scheduleAtFixedRate({ pool.sample() }, 0, 100, TimeUnit.MILLISECONDS)
        sampler.scheduleAtFixedRate({ sys.sample() }, 0, 5, TimeUnit.SECONDS)
        val t0 = System.nanoTime()
        val measureFrom = t0 + TimeUnit.SECONDS.toNanos(cfg.warmupSec.toLong())
        val end = measureFrom + TimeUnit.SECONDS.toNanos(cfg.durationSec.toLong())
        val acquireAtStart = AtomicReference<Acquire?>()
        val loadAtMeasure = AtomicReference<String?>()
        sampler.schedule({
            PerfPg.resetStatements()
            acquireAtStart.set(acquire())
            loadAtMeasure.set(loadAvg())
            pool.reset()
            sys.reset()
            rec.measureFromNanos = measureFrom
        }, measureFrom - System.nanoTime(), TimeUnit.NANOSECONDS)
        val workers = Executors.newFixedThreadPool(cfg.users)
        val rampNanos = TimeUnit.SECONDS.toNanos(Math.min(10, cfg.warmupSec).toLong()) / Math.max(1, cfg.users)
        for (i in 1..cfg.users) {
            workers.execute {
                val vu = Vu(i, Random(1000L + i), null)
                sleepNanos(rampNanos * (i - 1))
                while (System.nanoTime() < end) {
                    try {
                        pick(vu.rnd).exec(vu)
                    } catch (e: RuntimeException) {   // 응답 JSON 이 예상과 다름 등 — 사용자를 멈추지 않고 센다
                        rec.functionalError("시나리오 예외 ${e.javaClass.simpleName}")
                    }
                    sleepNanos(TimeUnit.MILLISECONDS.toNanos(
                        (cfg.thinkMinMs + vu.rnd.nextInt(Math.max(1, cfg.thinkMaxMs - cfg.thinkMinMs + 1))).toLong()))
                }
            }
        }
        workers.shutdown()
        val finished = workers.awaitTermination(cfg.warmupSec + cfg.durationSec + 120L, TimeUnit.SECONDS)
        val measuredSec = (System.nanoTime() - measureFrom) / 1e9
        val acquireAtEnd = acquire()
        sampler.shutdownNow()
        val loadAtEnd = loadAvg()

        // 4) 결과
        val overall = rec.overall()
        val apis = rec.summaries()
        val sql = PerfPg.topStatements(DB_NAME, 20)
        val tables = JdbcTemplate(dataSource).queryForList(
            "SELECT schemaname || '.' || relname AS t, n_live_tup AS n FROM pg_stat_user_tables ORDER BY n_live_tup DESC LIMIT 15")
        val result = linkedMapOf<String, Any?>(
            "measuredAt" to OffsetDateTime.now(SEOUL).toString(),
            "config" to cfg,
            "workersFinishedInTime" to finished,
            "seedSec" to round1(seedSec),
            "measuredSec" to round1(measuredSec),
            "throughputRps" to round1(overall.count / measuredSec),
            "overall" to overall,
            "functionalErrors" to rec.functionalErrors.mapValues { it.value.get() },
            "apis" to apis,
            "slowApisTop10" to apis.take(10).map { it.label },
            "pool" to pool.result(hikari.maximumPoolSize, acquireAtStart.get(), acquireAtEnd),
            "machine" to linkedMapOf(
                "cpus" to Runtime.getRuntime().availableProcessors(),
                "loadavgAtStart" to loadAtStart, "loadavgAtMeasureStart" to loadAtMeasure.get(), "loadavgAtEnd" to loadAtEnd,
                "loadavg1mMaxDuringMeasure" to sys.maxLoad1(), "processCpuMeanPct" to sys.meanProcessCpuPct(),
                "jvmMaxHeapMb" to Runtime.getRuntime().maxMemory() / 1024 / 1024,
            ),
            "pgStatStatements" to linkedMapOf(
                "available" to PerfPg.statementsAvailable, "reason" to PerfPg.statementsUnavailableReason,
                "top20ByTotalTime" to sql,
            ),
            "dataVolumeTopTables" to tables,
        )
        val dir = Path.of("build", "perf")
        Files.createDirectories(dir)
        val stamp = OffsetDateTime.now(SEOUL).format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
        val json = dir.resolve("perf-$stamp.json")
        om.writerWithDefaultPrettyPrinter().writeValue(json.toFile(), result)
        val md = markdown(cfg, overall, apis, sql, result)
        Files.writeString(dir.resolve("perf-$stamp.md"), md)
        println(md)
        println("[perf] 결과 ${json.toAbsolutePath()}")
        assertThat(overall.count).describedAs("측정 구간 요청 수").isPositive()
    }

    // ------------------------------------------------------------------ 화면(시나리오)

    /** 화면 하나 = 이름 · 가중치 · 그 화면이 부르는 API 묶음 */
    private class Action(val name: String, val weight: Int, val exec: (Vu) -> Unit)

    private val actions: List<Action> = listOf(
        Action("대시보드", 15) { vu ->
            val p = fx.dashboardProjects[vu.rnd.nextInt(fx.dashboardProjects.size)]
            get(vu, "GET /core/projects/{id}", "/api/v1/core/projects/$p", EXEC, "EXEC")
            get(vu, "GET /cst/projects/{id}/evm", "/api/v1/cst/projects/$p/evm", EXEC, "EXEC")
            get(vu, "GET /cst/projects/{id}/profitability", "/api/v1/cst/projects/$p/profitability", EXEC, "EXEC")
        },
        Action("프로젝트 목록", 15) { vu ->
            if (vu.rnd.nextBoolean()) {
                get(vu, "GET /core/projects (EXEC 전체)", "/api/v1/core/projects", EXEC, "EXEC")
            } else {
                get(vu, "GET /core/projects (PM 투입분)", "/api/v1/core/projects", PM, "PM")
            }
        },
        Action("시설물", 10) { vu ->
            val b = fx.buildings[vu.rnd.nextInt(fx.buildings.size)]
            get(vu, "GET /fac/buildings", "/api/v1/fac/buildings?page=0&size=50", PM, "PM")
            get(vu, "GET /fac/buildings/{id}", "/api/v1/fac/buildings/$b", PM, "PM")
            get(vu, "GET /fac/buildings/{id}/nodes", "/api/v1/fac/buildings/$b/nodes", PM, "PM")
        },
        Action("FLD 동기화 push", 10) { vu -> fldPush(vu) },
        Action("FLD 동기화 pull", 10) { vu ->
            val fromStart = vu.lastSeq == 0L || vu.rnd.nextInt(5) == 0   // 다섯 번에 한 번은 새 기기처럼 처음부터
            val since = if (fromStart) 0L else vu.lastSeq
            val r = get(vu, if (fromStart) "GET /fld/sync/pull (처음부터)" else "GET /fld/sync/pull (이어서)",
                "/api/v1/fld/sync/pull?roundId=${fx.roundId}&deviceId=${vu.device}&sinceSeq=$since&limit=500", ENG, "ENG")
            val last = r?.get("lastSeq")
            if (last != null && last.isNumber) {
                vu.lastSeq = last.asLong()
            }
        },
        Action("보고서 조회", 10) { vu ->
            val (p, id) = fx.reports[vu.rnd.nextInt(fx.reports.size)]
            get(vu, "GET /rpt/reports?projectId", "/api/v1/rpt/reports?projectId=$p", PM, "PM")
            get(vu, "GET /rpt/reports/{id}", "/api/v1/rpt/reports/$id", PM, "PM")
        },
        Action("미수 aging", 10) { vu ->
            get(vu, "GET /cst/receivables/aging", "/api/v1/cst/receivables/aging?asOf=$today", FIN, "FIN")
        },
        Action("내 할 일", 10) { vu ->
            when (vu.rnd.nextInt(3)) {
                0 -> {
                    get(vu, "GET /cst/inbox/budget-approvals", "/api/v1/cst/inbox/budget-approvals", EXEC, "EXEC")
                    get(vu, "GET /sal/inbox/discount-approvals", "/api/v1/sal/inbox/discount-approvals", EXEC, "EXEC")
                    get(vu, "GET /qar/inbox/assignments", "/api/v1/qar/inbox/assignments", EXEC, "EXEC")
                }
                1 -> {
                    get(vu, "GET /hrq/inbox/timesheet-approvals", "/api/v1/hrq/inbox/timesheet-approvals", PM, "PM")
                    get(vu, "GET /qar/inbox/assignments", "/api/v1/qar/inbox/assignments", PM, "PM")
                }
                else -> get(vu, "GET /qar/inbox/assignments", "/api/v1/qar/inbox/assignments", QA, "QA")
            }
        },
        Action("고객 포털", 10) { vu ->
            val org = mapOf("X-Client-Org-Id" to fx.clientA.toString())
            get(vu, "GET /ptl/me", "/api/v1/ptl/me", CUSTOMER_A, "CUSTOMER", org)
            get(vu, "GET /ptl/buildings", "/api/v1/ptl/buildings", CUSTOMER_A, "CUSTOMER", org)
            get(vu, "GET /ptl/reports", "/api/v1/ptl/reports", CUSTOMER_A, "CUSTOMER", org)
            get(vu, "GET /ptl/notifications", "/api/v1/ptl/notifications", CUSTOMER_A, "CUSTOMER", org)
        },
    )

    private val totalWeight = actions.sumOf { it.weight }

    private fun pick(rnd: Random): Action {
        var x = rnd.nextInt(totalWeight)
        for (a in actions) {
            x -= a.weight
            if (x < 0) {
                return a
            }
        }
        return actions.last()
    }

    /** 새 결함 1건(DefectCreated + 폭 측정) — 기기마다 HLC 단조 증가. 결과 REJECTED 는 기능 오류로 센다 */
    private fun fldPush(vu: Vu) {
        val r = push(vu, "POST /fld/sync/push", UUID.randomUUID(), fx.createdTemplate)
        r?.get("results")?.forEach {
            if ("REJECTED" == it.get("status")?.asText()) {
                rec.functionalError("POST /fld/sync/push 결과 REJECTED")
                vu.fail("FLD push REJECTED: $it")
            }
        }
    }

    private fun push(vu: Vu, label: String, defect: UUID, created: ObjectNode): JsonNode? {
        val measured = linkedMapOf<String, Any?>("item" to "width_mm", "value" to 0.05 + vu.rnd.nextInt(40) / 100.0,
            "unit" to "mm", "method" to "VISUAL", "measuredAt" to OffsetDateTime.now(SEOUL).toString())
        val ops = listOf(op(vu, defect, "DefectCreated", created.deepCopy()), op(vu, defect, "DefectMeasured", measured))
        val body = linkedMapOf<String, Any?>("deviceId" to vu.device.toString(), "roundId" to fx.roundId.toString(),
            "clientLastPulledSeq" to vu.lastSeq, "ops" to ops)
        return call(vu, label, "POST", "/api/v1/fld/sync/push", body, ENG, "ENG", emptyMap())
    }

    private fun op(vu: Vu, defect: UUID, type: String, payload: Any): Map<String, Any?> = linkedMapOf(
        "opId" to UUID.randomUUID().toString(), "defectId" to defect.toString(), "eventType" to type,
        "hlc" to "%016d:%04d:%s".format(System.currentTimeMillis(), vu.hlc.incrementAndGet() % 10000,
            vu.device.toString().substring(32)),
        "payload" to payload)

    // ------------------------------------------------------------------ HTTP

    private fun get(vu: Vu, label: String, path: String, actor: UUID, roles: String,
                    extra: Map<String, String> = emptyMap()): JsonNode? =
        call(vu, label, "GET", path, null, actor, roles, extra)

    private fun call(vu: Vu, label: String, method: String, path: String, body: Any?, actor: UUID, roles: String,
                     extra: Map<String, String>): JsonNode? {
        val b = HttpRequest.newBuilder(URI.create(base + path)).timeout(Duration.ofSeconds(30))
            .header("X-Actor-Id", actor.toString()).header("X-Roles", roles).header("Accept", "application/json")
        extra.forEach { (k, v) -> b.header(k, v) }
        if (body == null) {
            b.method(method, HttpRequest.BodyPublishers.noBody())
        } else {
            b.header("Content-Type", "application/json").header("Idempotency-Key", UUID.randomUUID().toString())
            b.method(method, HttpRequest.BodyPublishers.ofString(om.writeValueAsString(body)))
        }
        val t0 = System.nanoTime()
        var status = -1
        var text: String? = null
        try {
            val r = http.send(b.build(), HttpResponse.BodyHandlers.ofString())
            status = r.statusCode()
            text = r.body()
        } catch (e: IOException) {
            text = e.toString()
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            text = e.toString()
        }
        rec.record(label, t0, System.nanoTime(), status)
        if (status !in 200..299) {
            vu.fail("$label → $status ${text?.take(300)}")
            return null
        }
        return if (text.isNullOrBlank()) null else om.readTree(text)
    }

    /** 가상 사용자 1명 — 자기 난수 · FLD 기기 id · 마지막으로 받은 seq. failures 가 있으면 스모크 모드(실패를 모은다) */
    private class Vu(id: Int, val rnd: Random, private val failures: MutableList<String>?) {
        val device: UUID = UUID.fromString("00000000-0000-7000-8000-%012x".format(0xf000 + id))
        val hlc = AtomicLong()
        var lastSeq = 0L

        fun fail(msg: String) {
            failures?.add(msg)
        }
    }

    // ------------------------------------------------------------------ 시드 뒤 대상 찾기 · 합성 청구

    /** 부하 대상 — 시드가 만든 id 를 API 로 찾는다 */
    private class Fixture(
        val projects: List<Project>, val dashboardProjects: List<UUID>, val buildings: List<UUID>, val reports: List<Pair<UUID, UUID>>, val roundId: UUID,
        val createdTemplate: ObjectNode, val clientA: UUID,
    )

    private class Project(val id: UUID, val clientId: UUID?)

    private fun must(vu: Vu, path: String, actor: UUID, roles: String): JsonNode =
        get(vu, "setup", path, actor, roles) ?: throw IllegalStateException("시드 조회 실패: $path")

    private fun discover(): Fixture {
        val vu = Vu(0, Random(1), null)
        val projects = must(vu, "/api/v1/core/projects", EXEC, "EXEC")
            .map { Project(UUID.fromString(it.get("id").asText()), it.get("clientId")?.takeIf { c -> !c.isNull }?.asText()?.let(UUID::fromString)) }
        check(projects.isNotEmpty()) { "시드 프로젝트 0건" }
        // 대시보드(EVM)는 승인된 실행예산이 있는 프로젝트만 연다(없으면 CST-404-001 — 화면도 같은 안내)
        val dashboardProjects = projects.map { it.id }
            .filter { get(vu, "setup", "/api/v1/cst/projects/$it/evm", EXEC, "EXEC") != null }
        check(dashboardProjects.isNotEmpty()) { "승인된 실행예산이 있는 프로젝트 0건" }
        val pmProjects = must(vu, "/api/v1/core/projects", PM, "PM").map { UUID.fromString(it.get("id").asText()) }
        val buildings = must(vu, "/api/v1/fac/buildings?page=0&size=200", PM, "PM").get("content")
            ?.map { UUID.fromString(it.get("id").asText()) }.orEmpty()
        check(buildings.isNotEmpty()) { "시드 시설물 0건" }
        val reports = pmProjects.flatMap { p ->
            must(vu, "/api/v1/rpt/reports?projectId=$p", PM, "PM").map { p to UUID.fromString(it.get("id").asText()) }
        }
        check(reports.isNotEmpty()) { "PM 이 볼 수 있는 보고서 0건" }
        val clientA = must(vu, "/api/v1/core/clients", EXEC, "EXEC").first { it.get("name").asText() == "(합성) 한빛자산관리" }
            .get("id").asText().let(UUID::fromString)
        // FLD: PM 투입 프로젝트의 회차 중, 기존 DefectCreated 를 본뜬 새 결함 push 가 받아들여지는 첫 회차
        val tried = mutableListOf<String>()
        for (p in pmProjects) {
            for (round in must(vu, "/api/v1/fld/rounds?projectId=$p", PM, "PM")) {
                val roundId = UUID.fromString(round.get("id").asText())
                val events = must(vu, "/api/v1/fld/sync/pull?roundId=$roundId&sinceSeq=0&limit=1000", PM, "PM").get("events")
                    ?: continue
                for (e in events.filter { it.get("eventType")?.asText() == "DefectCreated" }) {
                    val stored = e.get("payload") as? ObjectNode ?: continue
                    // 저장된 payload 에는 서버가 붙인 예약 필드(_server 등)가 있다 — 클라이언트가 보내면 INVALID_PAYLOAD
                    val template = stored.deepCopy().apply { remove(properties().map { it.key }.filter { it.startsWith("_") }) }
                    fx = Fixture(projects, dashboardProjects, buildings, reports, roundId, template, clientA)
                    val trialVu = Vu(4095, Random(2), tried)
                    val trial = push(trialVu, "setup", UUID.randomUUID(), template)
                    val ok = trial?.get("results")?.all { it.get("status")?.asText() != "REJECTED" } ?: false
                    if (ok) {
                        return fx
                    }
                    tried += "회차 $roundId: ${trial?.get("results")}"
                }
            }
        }
        throw IllegalStateException("새 결함 push 가 받아들여지는 FLD 회차 없음: ${tried.take(6)}")
    }

    /** 미수 aging 용 합성 청구 — 발행일을 0 ~ 약 240일 전으로 흩어 5개 구간이 다 차게 */
    private fun seedInvoices(n: Int): Int {
        val withClient = fx.projects.filter { it.clientId != null }
        check(withClient.isNotEmpty()) { "고객이 있는 프로젝트 0건" }
        val vu = Vu(0, Random(3), null)
        var ok = 0
        for (i in 0 until n) {
            val p = withClient[i % withClient.size]
            val issue = today.minusDays(i * 4L)
            val supply = 1_000_000L * (1 + vu.rnd.nextInt(50))
            val body = linkedMapOf<String, Any?>("projectId" to p.id.toString(), "clientId" to p.clientId.toString(),
                "issueDate" to issue.toString(), "dueDate" to issue.plusDays(30).toString(), "supplyKrw" to supply,
                "vatKrw" to supply / 10, "memo" to "(합성) 성능 시험 청구 ${i + 1}")
            if (call(vu, "setup", "POST", "/api/v1/cst/invoices", body, FIN, "FIN", emptyMap()) != null) {
                ok++
            }
        }
        return ok
    }

    // ------------------------------------------------------------------ 표본(커넥션 풀 · 기계 부하)

    /** Micrometer hikaricp.connections.acquire 누적값 */
    private class Acquire(val count: Long, val totalMs: Double, val maxMs: Double, val timeouts: Double)

    private fun acquire(): Acquire? {
        val reg = meters.ifAvailable ?: return null
        val t = reg.find("hikaricp.connections.acquire").timer() ?: return null
        val timeouts = reg.find("hikaricp.connections.timeout").counter()?.count() ?: 0.0
        return Acquire(t.count(), t.totalTime(TimeUnit.MILLISECONDS), t.max(TimeUnit.MILLISECONDS), timeouts)
    }

    /** Hikari 풀 100 ms 표본 — 커넥션을 기다리는 스레드 수 · 사용 중 커넥션 수 */
    private class PoolSampler(private val ds: HikariDataSource) {
        private var n = 0L
        private var waitingSum = 0L
        private var waitingSamples = 0L
        private var waitingMax = 0
        private var activeMax = 0
        private var activeSum = 0L

        @Synchronized
        fun sample() {
            val mx = ds.hikariPoolMXBean ?: return
            val w = mx.threadsAwaitingConnection
            val a = mx.activeConnections
            n++
            waitingSum += w
            activeSum += a
            if (w > 0) {
                waitingSamples++
            }
            waitingMax = Math.max(waitingMax, w)
            activeMax = Math.max(activeMax, a)
        }

        @Synchronized
        fun reset() {
            n = 0; waitingSum = 0; waitingSamples = 0; waitingMax = 0; activeMax = 0; activeSum = 0
        }

        @Synchronized
        fun result(poolMax: Int, a0: Acquire?, a1: Acquire?): Map<String, Any?> {
            val m = linkedMapOf<String, Any?>(
                "poolMax" to poolMax, "samples" to n,
                "activeMean" to round1(if (n == 0L) 0.0 else activeSum.toDouble() / n), "activeMax" to activeMax,
                "waitingMean" to round1(if (n == 0L) 0.0 else waitingSum.toDouble() / n), "waitingMax" to waitingMax,
                "waitingSamplePct" to round1(if (n == 0L) 0.0 else 100.0 * waitingSamples / n),
            )
            if (a0 != null && a1 != null) {
                val c = a1.count - a0.count
                m["acquireCount"] = c
                m["acquireMeanMs"] = if (c == 0L) 0.0 else Math.round((a1.totalMs - a0.totalMs) / c * 1000) / 1000.0
                m["acquireMaxMsRecentWindow"] = round1(a1.maxMs)
                m["acquireTimeouts"] = a1.timeouts - a0.timeouts
            }
            return m
        }
    }

    /** 기계 부하 5 s 표본 — 1분 loadavg · 이 JVM 의 CPU 사용률 */
    private class SysSampler {
        private val loads = mutableListOf<Double>()
        private val cpu = mutableListOf<Double>()

        @Synchronized
        fun sample() {
            loadAvg().split(' ').firstOrNull()?.toDoubleOrNull()?.let { loads += it }
            val os = ManagementFactory.getOperatingSystemMXBean()
            if (os is com.sun.management.OperatingSystemMXBean) {
                val p = os.processCpuLoad
                if (p >= 0) {
                    cpu += p * 100
                }
            }
        }

        @Synchronized
        fun reset() {
            loads.clear(); cpu.clear()
        }

        @Synchronized
        fun maxLoad1(): Double = loads.maxOrNull() ?: 0.0

        @Synchronized
        fun meanProcessCpuPct(): Double = round1(if (cpu.isEmpty()) 0.0 else cpu.average())
    }

    // ------------------------------------------------------------------ 보고서(markdown)

    private fun markdown(cfg: Config, all: LoadRecorder.Summary, apis: List<LoadRecorder.Summary>,
                         sql: List<PerfPg.SqlStat>, r: Map<String, Any?>): String {
        val sb = StringBuilder()
        sb.append("# 부하 시험 결과 ${r["measuredAt"]}\n\n")
        sb.append("- 사용자 ${cfg.users} · 예열 ${cfg.warmupSec} s · 측정 ${r["measuredSec"]} s · think ${cfg.thinkMinMs}~${cfg.thinkMaxMs} ms\n")
        sb.append("- 요청 ${all.count} · 오류 ${all.errors} (${pct(all.errorRate)}) · 처리량 ${r["throughputRps"]} req/s\n")
        sb.append("- 전체 p50 ${ms(all.p50Ms)} · p95 ${ms(all.p95Ms)} · p99 ${ms(all.p99Ms)} · max ${ms(all.maxMs)} ms\n")
        sb.append("- 기능 오류 ${r["functionalErrors"]}\n- 커넥션 풀 ${r["pool"]}\n- 기계 ${r["machine"]}\n\n")
        sb.append("## API (p95 큰 순)\n\n| API | 요청 | 오류 | p50 ms | p95 ms | p99 ms | max ms |\n|---|---:|---:|---:|---:|---:|---:|\n")
        apis.forEach {
            sb.append("| ${it.label} | ${it.count} | ${it.errors} | ${ms(it.p50Ms)} | ${ms(it.p95Ms)} | ${ms(it.p99Ms)} | ${ms(it.maxMs)} |\n")
        }
        sb.append("\n## SQL (총 실행 시간 순, pg_stat_statements)\n\n| # | calls | total ms | mean ms | max ms | rows | query |\n|---:|---:|---:|---:|---:|---:|---|\n")
        sql.forEachIndexed { i, s ->
            sb.append("| ${i + 1} | ${s.calls} | ${ms(s.totalMs)} | ${"%.3f".format(s.meanMs)} | ${ms(s.maxMs)} | ${s.rows} | " +
                "`${s.query.take(220).replace("|", "\\|").replace("`", "'")}` |\n")
        }
        if (sql.isEmpty()) {
            sb.append("\n(pg_stat_statements 없음: ${PerfPg.statementsUnavailableReason})\n")
        }
        return sb.toString()
    }

    /** 부하 설정 — 환경변수로 바꾼다(기본 = 사용자 50 · 예열 20 s · 측정 150 s) */
    data class Config(
        val users: Int, val warmupSec: Int, val durationSec: Int, val thinkMinMs: Int, val thinkMaxMs: Int, val invoices: Int,
    ) {
        companion object {
            fun fromEnv(): Config = Config(env("PERF_USERS", 50), env("PERF_WARMUP_SEC", 20), env("PERF_DURATION_SEC", 150),
                env("PERF_THINK_MIN_MS", 100), env("PERF_THINK_MAX_MS", 500), env("PERF_INVOICES", 60))

            private fun env(k: String, d: Int): Int = System.getenv(k)?.toIntOrNull() ?: d
        }
    }

    companion object {
        private val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")
        private val DB_NAME = "erp_perf_" + ProcessHandle.current().pid()
        private val DB_URL: String by lazy { PerfPg.newDatabaseUrl(DB_NAME) }
        private val EVIDENCE: Path = Files.createTempDirectory("atom-evidence-perf")

        private val EXEC: UUID = DevSeed.EXEC
        private val PM: UUID = DevSeed.PM
        private val ENG: UUID = DevSeed.ENG
        private val QA: UUID = DevSeed.QA
        private val FIN: UUID = DevSeed.FIN
        private val CUSTOMER_A: UUID = DevSeedRound2.CUSTOMER_A

        /** 공공 API · 나라장터 대역(WireMock, 합성 응답) — DevServer 와 같은 설정 */
        private val STUB_PROPS: Map<String, Any> by lazy {
            val m = HashMap<String, Any>()
            val stub = DevPublicApiStub.start()
            m["atom.fac.external.juso.base-url"] = "$stub/juso"
            m["atom.fac.external.juso.confm-key"] = "synthetic-dev-key"
            m["atom.fac.external.building-register.base-url"] = "$stub/hub"
            m["atom.fac.external.building-register.service-key"] = "synthetic-dev-key"
            DevSeedRound4.configureG2bStub(m)
            m
        }

        @JvmStatic
        @DynamicPropertySource
        fun props(r: DynamicPropertyRegistry) {
            r.add("spring.datasource.url") { DB_URL }
            r.add("spring.datasource.username") { "postgres" }
            r.add("spring.datasource.password") { "postgres" }
            r.add("atom.evidence.local-root") { EVIDENCE.toString() }
            STUB_PROPS.forEach { (k, v) -> r.add(k) { v } }
        }

        private fun loadAvg(): String = try {
            Files.readString(Path.of("/proc/loadavg")).trim()
        } catch (e: IOException) {
            "n/a ($e)"
        }

        private fun sleepNanos(n: Long) {
            if (n > 0) {
                TimeUnit.NANOSECONDS.sleep(n)
            }
        }

        private fun round1(d: Double): Double = Math.round(d * 10) / 10.0
        private fun ms(d: Double): String = "%.1f".format(d)
        private fun pct(d: Double): String = "%.2f%%".format(d * 100)

    }
}
