package com.atomeng.erp.support

import com.atomeng.common.testing.EmbeddedPg
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.github.tomakehurst.wiremock.WireMockServer
import com.github.tomakehurst.wiremock.core.WireMockConfiguration
import java.io.IOException
import java.io.UncheckedIOException
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MvcResult
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders

/**
 * 통합 테스트 공통 기반 — 내장 PostgreSQL 16 + Flyway V1 + 전체 Spring 컨텍스트(MockMvc).
 * 인증은 atom.security.enabled=false (헤더 스텁), Relay 스케줄러는 끄고 테스트가 직접 pollOnce() 호출.
 * 모든 데이터는 합성값.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestClockConfig::class, TestBeans::class)
@TestPropertySource(
    properties = [
        "atom.security.enabled=false",
        "atom.outbox.relay.enabled=false",
        "atom.fac.due-scan.enabled=false",
        "atom.hrq.expiry.enabled=false",
        "atom.eqp.calibration-scan.enabled=false",
        "atom.sal.collect.enabled=false",
        "atom.qar.worker.enabled=false",
        "atom.dem.log-lock.enabled=false",
        "atom.aip.scheduler.enabled=false",
        "atom.fld.upload.cleanup.enabled=false",
        "spring.jpa.open-in-view=false",
    ],
)
abstract class IntegrationTestBase {

    @Autowired
    protected lateinit var mvc: MockMvc

    @Autowired
    protected lateinit var jdbc: JdbcTemplate

    @Autowired
    protected lateinit var objectMapper: ObjectMapper

    @Autowired
    protected lateinit var clock: MutableClock

    protected fun json(r: MvcResult): JsonNode = objectMapper.readTree(r.response.contentAsByteArray)

    /** SALES 역할로 합성 고객 1건 생성 → id */
    protected fun createClient(actor: UUID, name: String): UUID {
        val r = mvc.perform(
            `as`(postJson("/api/v1/core/clients", "{\"name\":\"" + name + "\",\"clientType\":\"PRIVATE\"}"), actor, "SALES"),
        ).andReturn()
        if (r.response.status != 201) {
            throw IllegalStateException("client create failed: " + r.response.contentAsString)
        }
        return UUID.fromString(json(r).get("id").asText())
    }

    companion object {
        // 초기화 순서 = Java static 순서(DB_URL → EVIDENCE_ROOT → PUBLIC_API → start)
        private val DB_URL: String = EmbeddedPg.newDatabaseUrl("erp_it")

        /** 로컬 파일시스템 객체 저장소 루트(MinIO 대체) — 테스트 JVM 마다 새 임시 폴더 */
        @JvmField
        val EVIDENCE_ROOT: Path = try {
            Files.createTempDirectory("atom-evidence-it")
        } catch (e: IOException) {
            throw UncheckedIOException(e)
        }

        /** 공공 API(도로명주소·건축HUB) 대역 — 합성 응답만. 모든 통합 테스트가 공유(컨텍스트 1개 유지) */
        @JvmField
        val PUBLIC_API: WireMockServer = WireMockServer(WireMockConfiguration.options().dynamicPort())

        init {
            PUBLIC_API.start()
            Runtime.getRuntime().addShutdownHook(Thread { PUBLIC_API.stop() })
        }

        @JvmStatic
        @DynamicPropertySource
        fun datasource(r: DynamicPropertyRegistry) {
            r.add("atom.fac.external.juso.base-url") { PUBLIC_API.baseUrl() + "/juso" }
            r.add("atom.fac.external.juso.confm-key") { "synthetic-test-key" }
            r.add("atom.fac.external.building-register.base-url") { PUBLIC_API.baseUrl() + "/hub" }
            r.add("atom.fac.external.building-register.service-key") { "synthetic-test-key" }
            r.add("atom.fac.external.building-register.read-timeout") { "400ms" }
            r.add("atom.fac.external.building-register.initial-backoff") { "20ms" }
            r.add("atom.sal.g2b.base-url") { PUBLIC_API.baseUrl() + "/g2b" }
            r.add("atom.sal.g2b.service-key") { "synthetic-test-key" }
            r.add("atom.sal.g2b.read-timeout") { "400ms" }
            r.add("atom.sal.g2b.initial-backoff") { "20ms" }
            r.add("spring.datasource.url") { DB_URL }
            r.add("spring.datasource.username") { EmbeddedPg.user() }
            r.add("spring.datasource.password") { EmbeddedPg.password() }
            r.add("atom.evidence.local-root") { EVIDENCE_ROOT.toString() }
        }

        /** 합성 actor */
        @JvmStatic
        fun actor(): UUID = UUID.randomUUID()

        @JvmStatic
        fun `as`(b: MockHttpServletRequestBuilder, actor: UUID, roles: String): MockHttpServletRequestBuilder =
            b.header("X-Actor-Id", actor.toString()).header("X-Roles", roles)

        @JvmStatic
        fun postJson(url: String, json: String): MockHttpServletRequestBuilder =
            MockMvcRequestBuilders.post(url).contentType(MediaType.APPLICATION_JSON).content(json)
    }
}
