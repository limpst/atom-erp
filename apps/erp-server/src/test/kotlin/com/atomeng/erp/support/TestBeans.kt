package com.atomeng.erp.support

import com.atomeng.common.events.EventEnvelope
import com.atomeng.common.events.IdempotentListener
import com.atomeng.erp.aip.api.AipJobApi
import com.atomeng.erp.aip.application.port.AipWorkerPort
import com.atomeng.erp.eqp.application.port.PilotQualificationPort
import com.atomeng.erp.qar.application.port.AtomAiCorePort
import com.atomeng.erp.qar.application.port.QarEvidencePort
import com.atomeng.erp.qar.domain.autocheck.ReviewContext
import com.atomeng.erp.sal.adapter.out.hrq.HrqAssignmentFeasibilityAdapter
import com.atomeng.erp.sal.application.port.AssignmentFeasibilityPort
import com.fasterxml.jackson.databind.JsonNode
import java.math.BigDecimal
import java.nio.charset.StandardCharsets
import java.time.Duration
import java.time.LocalDate
import java.util.Collections
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import java.util.function.Function
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Primary
import org.springframework.context.event.EventListener
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RestController

/** 통합 테스트 전용 빈: 5xx 를 내는 컨트롤러, 멱등 컨슈머. */
@TestConfiguration(proxyBeanMethods = false)
class TestBeans {

    // BoomController 는 @RestController 라 컴포넌트 스캔으로 등록된다(별도 @Bean 불필요).

    /** EQP 조종자 자격 포트 대역(HRQ 연동 전) — 기본 VALID, 테스트가 무효 · 조회 장애 조종자를 지정 */
    @Bean
    @Primary
    fun fakePilotQualification(): FakePilotQualification {
        return FakePilotQualification()
    }

    class FakePilotQualification : PilotQualificationPort {
        private val invalid: MutableSet<UUID> = ConcurrentHashMap.newKeySet()
        private val failing: MutableSet<UUID> = ConcurrentHashMap.newKeySet()

        fun markInvalid(pilotId: UUID) {
            invalid.add(pilotId)
        }

        fun markFailing(pilotId: UUID) {
            failing.add(pilotId)
        }

        override fun check(pilotId: UUID?, mtowKg: BigDecimal?, on: LocalDate?): PilotQualificationPort.Result {
            if (failing.contains(pilotId)) {
                throw IllegalStateException("synthetic HRQ outage")
            }
            return if (invalid.contains(pilotId)) {
                PilotQualificationPort.Result(PilotQualificationPort.Status.INVALID, "합성: 초경량비행장치 조종자 자격 만료")
            } else {
                PilotQualificationPort.Result(PilotQualificationPort.Status.VALID, "합성")
            }
        }
    }

    /**
     * SAL BR-SAL-011 HRQ 투입 가능성 포트 대역 — 기본 OK(다른 흐름의 서명 시험이 HRQ 직원 수 · 시험 순서에 흔들리지 않게),
     * 테스트가 충돌 · 여력 부족 계약을 지정(TC-SAL-030 · 묶음 O)하거나 [FakeAssignmentFeasibility.useReal] 로 실제 HRQ 어댑터를 쓴다.
     * 받은 요청을 기록한다(제안 기술자가 포트로 넘어가는지 확인).
     */
    @Bean
    @Primary
    fun fakeAssignmentFeasibility(real: HrqAssignmentFeasibilityAdapter): FakeAssignmentFeasibility {
        return FakeAssignmentFeasibility(real)
    }

    class FakeAssignmentFeasibility(private val real: AssignmentFeasibilityPort) : AssignmentFeasibilityPort {
        private val conflicting: MutableSet<UUID> = ConcurrentHashMap.newKeySet()
        private val short: MutableSet<UUID> = ConcurrentHashMap.newKeySet()
        private val seen: MutableList<AssignmentFeasibilityPort.Request> = CopyOnWriteArrayList()

        @Volatile
        private var delegate = false

        fun markConflict(contractId: UUID) {
            conflicting.add(contractId)
        }

        /** 이 계약 서명 때 등급별 여력 부족(R-CAPACITY, SOFT) 경고를 돌려준다 */
        fun markShortage(contractId: UUID) {
            short.add(contractId)
        }

        /** true 면 실제 HRQ 어댑터(HrqAssignmentFeasibilityAdapter)에 그대로 맡긴다. 시험 끝에 [reset] */
        fun useReal(on: Boolean) {
            delegate = on
        }

        fun reset() {
            delegate = false
            seen.clear()
        }

        fun requests(): List<AssignmentFeasibilityPort.Request> = java.util.List.copyOf(seen)

        override fun check(request: AssignmentFeasibilityPort.Request): AssignmentFeasibilityPort.Result {
            seen.add(request)
            if (delegate) {
                return real.check(request)
            }
            val contractId = request.contractId
            return if (contractId != null && conflicting.contains(contractId)) {
                AssignmentFeasibilityPort.Result(
                    false,
                    java.util.List.of(
                        AssignmentFeasibilityPort.Violation(
                            "R-CONC-03", "HARD", UUID.nameUUIDFromBytes(byteArrayOf(1)), "MASTER",
                            "합성: 같은 기간 다른 프로젝트 투입",
                        ),
                    ),
                    java.util.List.of(),
                )
            } else if (contractId != null && short.contains(contractId)) {
                AssignmentFeasibilityPort.Result(
                    true, java.util.List.of(),
                    java.util.List.of(
                        AssignmentFeasibilityPort.Violation("R-CAPACITY", "SOFT", null, "MASTER", "합성: MASTER 이상 여력 부족 0.5명분"),
                        AssignmentFeasibilityPort.Violation("R-LOAD-100", "SOFT", UUID.nameUUIDFromBytes(byteArrayOf(2)), "SENIOR", "합성: 120%"),
                    ),
                )
            } else {
                AssignmentFeasibilityPort.Result.okResult()
            }
        }
    }

    /**
     * QAR Atom AI Core 대역 — 실제 vLLM 은 호출하지 않는다. 기본: 지적 0건. 테스트가 응답 함수(합성 지적 · 예외)를 지정.
     */
    @Bean
    @Primary
    fun fakeAtomAiCore(): FakeAtomAiCore {
        return FakeAtomAiCore()
    }

    class FakeAtomAiCore : AtomAiCorePort {
        @Volatile
        private var behavior: Function<AtomAiCorePort.Request, AtomAiCorePort.Response> =
            Function { _ -> AtomAiCorePort.Response("stub-model", java.util.List.of()) }
        private val calls = AtomicInteger()

        fun respond(f: Function<AtomAiCorePort.Request, AtomAiCorePort.Response>) {
            this.behavior = f
        }

        fun reset() {
            behavior = Function { _ -> AtomAiCorePort.Response("stub-model", java.util.List.of()) }
            calls.set(0)
        }

        fun calls(): Int {
            return calls.get()
        }

        override fun review(request: AtomAiCorePort.Request): AtomAiCorePort.Response {
            calls.incrementAndGet()
            return behavior.apply(request)
        }
    }

    /** QAR 원천 데이터 포트 대역(HRQ · FLD · FAC 미연동) — 기본 미연동 · 자격 UNKNOWN, 테스트가 무효 승인자 지정(TC-QAR-011) */
    @Bean
    @Primary
    fun fakeQarEvidence(): FakeQarEvidence {
        return FakeQarEvidence()
    }

    class FakeQarEvidence : QarEvidencePort {
        private val invalidApprovers: MutableSet<UUID> = ConcurrentHashMap.newKeySet()

        fun markInvalid(approver: UUID) {
            invalidApprovers.add(approver)
        }

        fun clear() {
            invalidApprovers.clear()
        }

        override fun evidence(q: QarEvidencePort.Query): ReviewContext.ExternalEvidence {
            return ReviewContext.ExternalEvidence.NONE
        }

        override fun approverQualification(approverId: UUID, projectId: UUID?, on: LocalDate): QarEvidencePort.Qualification {
            return if (invalidApprovers.contains(approverId)) {
                QarEvidencePort.Qualification.INVALID
            } else {
                QarEvidencePort.Qualification.UNKNOWN
            }
        }
    }

    /**
     * AIP Python 워커 대역 — 실제 워커 · vLLM 은 호출하지 않는다. 기본: 활성, 경로별 계약 예시 응답(jobId 에코).
     * 요청 본문을 기록해 시험이 기록된 OpenAPI 계약(AipContract)으로 검증한다. enabled=false 면 미설정 워커와 같다.
     */
    @Bean
    @Primary
    fun fakeAipWorker(): FakeAipWorker {
        return FakeAipWorker()
    }

    class FakeAipWorker : AipWorkerPort {
        @Volatile
        private var enabled = true
        private val handlers: MutableMap<String, Function<JsonNode, JsonNode>> = ConcurrentHashMap()
        private val requests: MutableList<Map.Entry<String, JsonNode>> =
            Collections.synchronizedList(ArrayList())

        fun reset() {
            enabled = true
            handlers.clear()
            requests.clear()
        }

        fun setEnabled(v: Boolean) {
            enabled = v
        }

        fun on(path: String, fn: Function<JsonNode, JsonNode>) {
            handlers.put(path, fn)
        }

        fun requests(): List<Map.Entry<String, JsonNode>> {
            synchronized(requests) {
                return java.util.List.copyOf(requests)
            }
        }

        fun calls(path: String): Long {
            return requests().stream().filter { e -> e.key == path }.count()
        }

        override fun enabled(): Boolean {
            return enabled
        }

        override fun post(path: String, body: JsonNode?, timeout: Duration): AipWorkerPort.Response {
            if (!enabled) {
                throw AipJobApi.AipDisabledException("DISABLED: 시험 대역 비활성")
            }
            val body = body!!   // 워커 요청 본문은 항상 있다(Java 판도 deepCopy 에서 역참조)
            requests.add(java.util.Map.entry(path, body.deepCopy<JsonNode>()))
            val fn = handlers.get(path)
            return AipWorkerPort.Response(200, if (fn != null) fn.apply(body) else AipSamples.reply(path, body), 5)
        }
    }

    @Bean
    fun testEventConsumer(jdbc: JdbcTemplate): TestEventConsumer {
        return TestEventConsumer(jdbc)
    }

    /** 항상 500 을 내는 엔드포인트 — "5xx 는 멱등 저장하지 않음" 검증용 · 바이너리 응답(CMN-09) 검증용 */
    @RestController
    class BoomController {
        // @JvmField = Java public final 필드(호출자가 boom.calls.get()) — all-open(@RestController) 이 열지 않도록 final
        @JvmField
        final val calls = AtomicInteger()

        @JvmField
        final val binaryCalls = AtomicInteger()

        /** 보안 검토 CMN-09: 비 JSON(PDF) 응답 — 멱등 저장 · 재반환 제외 확인용(합성 바이트) */
        @PostMapping("/api/v1/test/binary")
        fun binary(): ResponseEntity<ByteArray> {
            val n = binaryCalls.incrementAndGet()
            return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .body(("%PDF-1.7 synthetic " + n).toByteArray(StandardCharsets.US_ASCII))
        }

        @PostMapping("/api/v1/test/boom")
        fun boom(): Map<String, Any> {
            calls.incrementAndGet()
            throw IllegalStateException("synthetic failure")
        }
    }

    @Bean
    fun fanoutSubscribers(): FanoutSubscribers {
        return FanoutSubscribers()
    }

    /**
     * 보안 검토 CMN-14 시험용: 같은 이벤트(tst.fanout.raised)의 두 구독자 — good 은 항상 성공, bad 는 failBad 이면 실패.
     * 커밋된 처리 = core.processed_event(consumer, event_id) 행(구독자 트랜잭션과 함께 커밋 · 롤백).
     *
     * open: 멱등 aspect(@IdempotentListener)가 CGLIB 프록시를 만든다(Java 클래스와 같이 상속 가능해야 한다).
     */
    open class FanoutSubscribers {
        private val good = AtomicInteger()
        private val bad = AtomicInteger()

        @Volatile
        private var failBad = false

        @EventListener(condition = "#env.eventType == 'tst.fanout.raised'")
        @IdempotentListener(consumer = GOOD)
        open fun onGood(env: EventEnvelope) {
            good.incrementAndGet()
        }

        @EventListener(condition = "#env.eventType == 'tst.fanout.raised'")
        @IdempotentListener(consumer = BAD)
        open fun onBad(env: EventEnvelope) {
            bad.incrementAndGet()
            if (failBad) {
                throw IllegalStateException("injected subscriber failure")
            }
        }

        open fun reset(failBad: Boolean) {
            good.set(0)
            bad.set(0)
            this.failBad = failBad
        }

        open fun goodDeliveries(): Int {
            return good.get()
        }

        open fun badDeliveries(): Int {
            return bad.get()
        }

        companion object {
            const val GOOD = "test.fanout-good"
            const val BAD = "test.fanout-bad"
        }
    }

    /**
     * 멱등 컨슈머 예시 (설계 10.2). 부수효과를 **같은 트랜잭션의 DB 행**(audit_log, module 'TST')으로 남긴다
     * → 실패·크래시 시 processed_event 와 함께 롤백되어 "중복 소비 0" 을 DB 로 확인할 수 있다.
     *
     * open: 멱등 aspect(@IdempotentListener)가 CGLIB 프록시를 만든다(Java 클래스와 같이 상속 가능해야 한다).
     */
    open class TestEventConsumer(private val jdbc: JdbcTemplate) {
        // CGLIB 프록시(멱등 aspect) 너머에서도 보이도록 필드는 private + 메서드로만 접근
        private val deliveries = AtomicInteger()

        @Volatile
        private var alwaysFail = false

        @EventListener
        @IdempotentListener(consumer = CONSUMER)
        open fun on(env: EventEnvelope) {
            deliveries.incrementAndGet()
            jdbc.queryForObject(
                "SELECT core.audit_append(NULL, NULL, 'TST', 'CREATE', 'Event', ?::uuid, " +
                    "NULL, NULL, NULL)",
                Long::class.java,
                env.eventId,
            )
            if (alwaysFail) {
                throw IllegalStateException("injected consumer/transport failure")
            }
        }

        open fun reset() {
            deliveries.set(0)
            alwaysFail = false
        }

        open fun setAlwaysFail(v: Boolean) {
            alwaysFail = v
        }

        open fun deliveries(): Int {
            return deliveries.get()
        }

        /** 이 이벤트의 커밋된 부수효과 횟수 */
        open fun sideEffects(eventId: UUID): Int {
            return jdbc.queryForObject(
                "SELECT count(*) FROM core.audit_log WHERE module = 'TST' AND target_id = ?",
                Int::class.java,
                eventId,
            )!!
        }

        /** 주어진 이벤트들 중 부수효과가 정확히 1회인 개수 */
        open fun exactlyOnceCount(eventIds: Collection<UUID>): Int {
            return eventIds.stream().filter { id -> sideEffects(id) == 1 }.count().toInt()
        }

        companion object {
            const val CONSUMER = "test.side-effect-counter"
        }
    }
}
