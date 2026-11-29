package com.atomeng.erp

import com.atomeng.common.core.util.CanonicalJson
import com.atomeng.common.core.util.Hashing
import com.atomeng.common.web.idempotency.IdempotencyPurgeJob
import com.atomeng.erp.support.IntegrationTestBase
import com.atomeng.erp.support.TestBeans
import java.nio.charset.StandardCharsets
import java.sql.Timestamp
import java.time.Duration
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.header
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

/** 설계 9.4 멱등 키 처리 규격 — TC-CORE-002 및 규격 표 6행 전부 */
class IdempotencyIntegrationTest : IntegrationTestBase() {

    @Autowired
    lateinit var boom: TestBeans.BoomController

    @Autowired
    lateinit var purgeJob: IdempotencyPurgeJob

    @AfterEach
    fun resetClock() {
        clock.reset()
    }

    private fun clientsNamed(name: String): Int {
        return jdbc.queryForObject("SELECT count(*) FROM core.client WHERE name = ?", Int::class.java, name)!!
    }

    @Test
    @DisplayName("TC-CORE-002: 같은 Idempotency-Key 로 고객 생성 3회 → 고객 1건, 2·3회차 Idempotent-Replayed: true")
    fun tcCore002_sameKeyThreeTimesCreatesOneClient() {
        val actor = actor()
        val key = UUID.randomUUID().toString()
        val name = "합성고객-TC002-" + key.substring(0, 8)

        val first = mvc.perform(`as`(postJson(CLIENTS, body(name)), actor, "SALES").header("Idempotency-Key", key))
                .andExpect(status().isCreated())
                .andExpect(header().doesNotExist("Idempotent-Replayed"))
                .andReturn()
        val id = json(first).get("id").asText()

        repeat(2) { // i = 2, 3
            mvc.perform(`as`(postJson(CLIENTS, body(name)), actor, "SALES").header("Idempotency-Key", key))
                    .andExpect(status().isCreated())
                    .andExpect(header().string("Idempotent-Replayed", "true"))
                    .andExpect(jsonPath("$.id").value(id))
        }
        assertThat(clientsNamed(name)).isEqualTo(1)
        // 감사 로그도 1건(업무 로직 미실행)
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core.audit_log WHERE target_id = ?::uuid",
                Int::class.java, id)).isEqualTo(1)
    }

    @Test
    @DisplayName("설계 9.4: 키 순서만 다른 JSON 본문은 같은 요청(정규화 해시) → 재반환")
    fun canonicalJsonBodyIsSameRequest() {
        val actor = actor()
        val key = UUID.randomUUID().toString()
        val name = "합성고객-canon-" + key.substring(0, 8)
        mvc.perform(`as`(postJson(CLIENTS, "{\"name\":\"" + name + "\",\"clientType\":\"APT\"}"), actor, "SALES")
                .header("Idempotency-Key", key)).andExpect(status().isCreated())
        mvc.perform(`as`(postJson(CLIENTS, "{ \"clientType\":\"APT\", \"name\":\"" + name + "\" }"), actor, "SALES")
                        .header("Idempotency-Key", key))
                .andExpect(status().isCreated())
                .andExpect(header().string("Idempotent-Replayed", "true"))
        assertThat(clientsNamed(name)).isEqualTo(1)
    }

    @Test
    @DisplayName("설계 9.4: 다른 actor 가 같은 key 사용 → 별개 네임스페이스, 신규 처리(타인 응답 노출 없음)")
    fun differentActorSameKeyIsIndependent() {
        val key = UUID.randomUUID().toString()
        val name = "합성고객-ns-" + key.substring(0, 8)
        val a = mvc.perform(`as`(postJson(CLIENTS, body(name)), actor(), "SALES").header("Idempotency-Key", key))
                .andExpect(status().isCreated()).andReturn()
        val b = mvc.perform(`as`(postJson(CLIENTS, body(name)), actor(), "SALES").header("Idempotency-Key", key))
                .andExpect(status().isCreated())
                .andExpect(header().doesNotExist("Idempotent-Replayed")).andReturn()
        assertThat(json(a).get("id").asText()).isNotEqualTo(json(b).get("id").asText())
        assertThat(clientsNamed(name)).isEqualTo(2)
    }

    @Test
    @DisplayName("설계 9.4: 같은 actor·같은 key·다른 본문 → 422 CORE-422-009")
    fun sameKeyDifferentBodyIs422() {
        val actor = actor()
        val key = UUID.randomUUID().toString()
        mvc.perform(`as`(postJson(CLIENTS, body("합성고객-A-" + key)), actor, "SALES").header("Idempotency-Key", key))
                .andExpect(status().isCreated())
        mvc.perform(`as`(postJson(CLIENTS, body("합성고객-B-" + key)), actor, "SALES").header("Idempotency-Key", key))
                .andExpect(status().`is`(422))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("CORE-422-009"))
        assertThat(clientsNamed("합성고객-B-" + key)).isZero()
    }

    @Test
    @DisplayName("설계 9.4: 같은 key·같은 본문이 처리 중 → 409 CORE-409-010")
    fun inProgressIs409() {
        val actor = actor()
        val key = UUID.randomUUID().toString()
        val b = body("합성고객-inflight-" + key.substring(0, 8))
        insertKeyRow(actor, key, hashOf(CLIENTS, b), null, clock.instant())   // 처리 중(응답 없음)
        mvc.perform(`as`(postJson(CLIENTS, b), actor, "SALES").header("Idempotency-Key", key))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CORE-409-010"))
    }

    @Test
    @DisplayName("처리 중 잠금이 30초를 넘으면(프로세스 중단) 다음 요청이 이어받아 처리")
    fun staleLockIsTakenOver() {
        val actor = actor()
        val key = UUID.randomUUID().toString()
        val name = "합성고객-stale-" + key.substring(0, 8)
        insertKeyRow(actor, key, hashOf(CLIENTS, body(name)), null, clock.instant().minusSeconds(31))
        mvc.perform(`as`(postJson(CLIENTS, body(name)), actor, "SALES").header("Idempotency-Key", key))
                .andExpect(status().isCreated())
        assertThat(clientsNamed(name)).isEqualTo(1)
    }

    @Test
    @DisplayName("설계 9.4: field-app 이 키 없이 POST → 428 CORE-428-001, 웹(erp-web)은 일반 처리")
    fun fieldAppRequiresKey() {
        mvc.perform(`as`(postJson(CLIENTS, body("합성고객-fa-" + UUID.randomUUID())), actor(), "SALES")
                        .header("X-Client-Id", "field-app"))
                .andExpect(status().`is`(428))
                .andExpect(jsonPath("$.code").value("CORE-428-001"))
        mvc.perform(`as`(postJson(CLIENTS, body("합성고객-web-" + UUID.randomUUID())), actor(), "SALES")
                        .header("X-Client-Id", "erp-web"))
                .andExpect(status().isCreated())
    }

    @Test
    @DisplayName("설계 9.4: 5xx 응답은 저장하지 않음 → 같은 키 재시도 시 재처리")
    fun fiveXxIsNotStored() {
        val actor = actor()
        val key = UUID.randomUUID().toString()
        val before = boom.calls.get()
        repeat(2) {
            mvc.perform(`as`(postJson("/api/v1/test/boom", "{}"), actor, "SALES").header("Idempotency-Key", key))
                    .andExpect(status().isInternalServerError())
                    .andExpect(header().doesNotExist("Idempotent-Replayed"))
                    .andExpect(jsonPath("$.code").value("CORE-500-001"))
        }
        assertThat(boom.calls.get() - before).isEqualTo(2)
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core.idempotency_key WHERE actor_id = ? AND key = ?",
                Int::class.java, actor, key)).isZero()
    }

    @Test
    @DisplayName("4xx(검증 실패) 응답은 저장 → 재시도 시 같은 422 재반환")
    fun fourXxIsStoredAndReplayed() {
        val actor = actor()
        val key = UUID.randomUUID().toString()
        for (i in 0 until 2) {
            val r = mvc.perform(`as`(postJson(CLIENTS, "{\"clientType\":\"PRIVATE\"}"), actor, "SALES")
                            .header("Idempotency-Key", key))
                    .andExpect(status().`is`(422))
                    .andExpect(jsonPath("$.code").value("CORE-422-001"))
            if (i == 1) {
                r.andExpect(header().string("Idempotent-Replayed", "true"))
            }
        }
    }

    @Test
    @DisplayName("설계 9.4: 24시간 보관 — 경과 키는 신규 요청으로 처리되고 정리 배치가 삭제")
    fun retention24h() {
        val actor = actor()
        val key = UUID.randomUUID().toString()
        // 25시간 전 완료된(다른 본문) 키
        insertKeyRow(actor, key, "f".repeat(64), 201, clock.instant().minus(Duration.ofHours(25)))
        val name = "합성고객-ttl-" + key.substring(0, 8)
        mvc.perform(`as`(postJson(CLIENTS, body(name)), actor, "SALES").header("Idempotency-Key", key))
                .andExpect(status().isCreated())
                .andExpect(header().doesNotExist("Idempotent-Replayed"))
        assertThat(clientsNamed(name)).isEqualTo(1)

        val other = actor()
        insertKeyRow(other, "old-" + key, "e".repeat(64), 201, clock.instant().minus(Duration.ofHours(30)))
        assertThat(purgeJob.purge()).isGreaterThanOrEqualTo(1)
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core.idempotency_key WHERE actor_id = ?",
                Int::class.java, other)).isZero()
        // 방금 만든 키(24시간 이내)는 남는다
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core.idempotency_key WHERE actor_id = ?",
                Int::class.java, actor)).isEqualTo(1)
    }

    @Test
    @DisplayName("인증 없이 Idempotency-Key 사용 → 401 CORE-401-001 (actor 네임스페이스 불가)")
    fun keyWithoutActorIs401() {
        mvc.perform(postJson(CLIENTS, body("합성고객-anon")).header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("CORE-401-001"))
    }

    @Test
    @DisplayName("보안 검토 SEC-002: 멱등 키 POST 본문이 상한(51MB) 초과 → 413 CORE-413-001, 키 행 미생성(힙 고갈 방지)")
    fun oversizedIdempotentBodyIs413() {
        val actor = actor()
        val key = UUID.randomUUID().toString()
        val huge = ByteArray(51 * 1024 * 1024 + 1)
        java.util.Arrays.fill(huge, ' '.code.toByte())
        mvc.perform(`as`(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(CLIENTS)
                        .contentType(MediaType.APPLICATION_JSON).content(huge), actor, "SALES")
                        .header("Idempotency-Key", key))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.code").value("CORE-413-001"))
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core.idempotency_key WHERE actor_id = ? AND key = ?",
                Int::class.java, actor, key)).isZero()
    }

    @Test
    @DisplayName("보안 검토 SEC-001: 요청 본문 BigDecimal 지수 폭탄(1e999999999) → 400, 정상 금액은 통과")
    fun bigDecimalExponentBombRejected() {
        org.assertj.core.api.Assertions.assertThatThrownBy {
                        objectMapper.readValue("{\"v\":\"1e999999999\"}", Amount::class.java) }
                .isInstanceOf(com.fasterxml.jackson.databind.exc.InvalidFormatException::class.java)
        org.assertj.core.api.Assertions.assertThatThrownBy {
                        objectMapper.readValue("{\"v\":1e-999999999}", Amount::class.java) }
                .isInstanceOf(com.fasterxml.jackson.databind.exc.InvalidFormatException::class.java)
        assertThat(objectMapper.readValue("{\"v\":123456789012345.67}", Amount::class.java).v)
                .isEqualByComparingTo("123456789012345.67")
        assertThat(objectMapper.readValue("{\"v\":\"0.075\"}", Amount::class.java).v).isEqualByComparingTo("0.075")
        // HTTP 경로: SAL 대가 산정 본문의 단가 지수 폭탄 → 400(CPU 점유 없이 즉시)
        mvc.perform(`as`(postJson("/api/v1/sal/fee-calculations",
                        "{\"asOfDate\":\"2026-03-01\",\"expenses\":[{\"unitPrice\":\"1e999999999\",\"quantity\":1}]}"),
                        actor(), "SALES"))
                .andExpect(status().isBadRequest())
    }

    @Test
    @DisplayName("CMN-09: 재반환 전 권한 재확인 — 권한이 회수된 같은 사용자 · 같은 키는 403(저장 응답 비노출), 권한이 있으면 업무 미실행 재반환")
    fun cmn09ReplayRechecksPermission() {
        val actor = actor()
        val key = UUID.randomUUID().toString()
        val name = "합성고객-CMN09-" + key.substring(0, 8)
        val first = mvc.perform(`as`(postJson(CLIENTS, body(name)), actor, "SALES").header("Idempotency-Key", key))
                .andExpect(status().isCreated()).andReturn()
        val id = json(first).get("id").asText()

        // 역할 회수(SALES → EMPLOYEE) 뒤 같은 키 재전송 → 권한 재검사 403, 저장 응답(고객 id) 비노출
        val denied = mvc.perform(`as`(postJson(CLIENTS, body(name)), actor, "EMPLOYEE").header("Idempotency-Key", key))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Idempotent-Replayed"))
                .andExpect(jsonPath("$.code").value("CORE-403-001")).andReturn()
        assertThat(denied.response.contentAsString).doesNotContain(id)

        // 권한이 그대로면 저장 응답 재반환(업무 · 감사 미실행)
        mvc.perform(`as`(postJson(CLIENTS, body(name)), actor, "SALES").header("Idempotency-Key", key))
                .andExpect(status().isCreated())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andExpect(jsonPath("$.id").value(id))
        assertThat(clientsNamed(name)).isEqualTo(1)
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core.audit_log WHERE target_id = ?::uuid",
                Int::class.java, id)).isEqualTo(1)
    }

    @Test
    @DisplayName("CMN-09: 바이너리(비 JSON, PDF) 응답은 멱등 저장 · 재반환 제외 — 같은 키 재전송도 매번 본문 있는 200(빈 200 버그 수정)")
    fun cmn09BinaryResponsesAreNotStored() {
        val actor = actor()
        val key = UUID.randomUUID().toString()
        val before = boom.binaryCalls.get()
        repeat(2) {
            val r = mvc.perform(`as`(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/test/binary"),
                            actor, "SALES").header("Idempotency-Key", key))
                    .andExpect(status().isOk())
                    .andExpect(header().doesNotExist("Idempotent-Replayed")).andReturn()
            assertThat(r.response.contentType).isEqualTo("application/pdf")
            assertThat(String(r.response.contentAsByteArray, StandardCharsets.US_ASCII)).startsWith("%PDF-1.7 synthetic")
        }
        assertThat(boom.binaryCalls.get() - before).isEqualTo(2)
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core.idempotency_key WHERE actor_id = ? AND key = ?",
                Int::class.java, actor, key)).isZero()
    }

    private fun insertKeyRow(actor: UUID, key: String, hash: String, code: Int?, createdAt: java.time.Instant) {
        jdbc.update("""
                INSERT INTO core.idempotency_key(key, actor_id, request_hash, response_code, response_body, created_at)
                VALUES (?, ?, ?, ?::int, CASE WHEN ?::int IS NULL THEN NULL ELSE '{}'::jsonb END, ?)""".trimIndent(),
                key, actor, hash, code, code, Timestamp.from(createdAt))
    }

    companion object {
        private const val CLIENTS = "/api/v1/core/clients"

        private fun body(name: String): String {
            return "{\"name\":\"" + name + "\",\"clientType\":\"PRIVATE\"}"
        }

        private fun hashOf(path: String, json: String): String {
            return Hashing.sha256Hex("POST\n" + path + "\n"
                    + CanonicalJson.canonicalize(json.toByteArray(StandardCharsets.UTF_8)))
        }
    }

    /** Java 의 메서드 안 local record — Kotlin local class 는 static 이 아니라 Jackson 이 역직렬화하지 못하므로 nested 로 둔다 */
    @JvmRecord
    data class Amount(val v: java.math.BigDecimal)
}
