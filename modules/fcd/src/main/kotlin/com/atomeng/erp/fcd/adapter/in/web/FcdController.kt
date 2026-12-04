package com.atomeng.erp.fcd.adapter.`in`.web

import com.atomeng.common.core.error.DomainException
import com.atomeng.common.identity.AtomAuthentication
import com.atomeng.common.identity.AtomPrincipal
import com.atomeng.common.identity.PermissionScope
import com.atomeng.common.identity.authz.PermissionRegistry
import com.atomeng.common.identity.authz.RequirePermission
import com.atomeng.erp.fcd.application.CardService
import com.atomeng.erp.fcd.application.CaseService
import com.atomeng.erp.fcd.application.ExpenseService
import com.atomeng.erp.fcd.application.FcdErrors
import com.atomeng.erp.fcd.application.ImportService
import com.atomeng.erp.fcd.application.ReviewQueueService
import com.atomeng.erp.fcd.application.RuleSetService
import com.atomeng.erp.fcd.application.ScoringService
import com.fasterxml.jackson.databind.JsonNode
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.PositiveOrZero
import java.io.IOException
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.util.UUID
import java.util.function.Function
import java.util.stream.Collectors
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.ResultSetExtractor
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RequestPart
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.multipart.MultipartFile

/**
 * /api/v1/fcd (설계 12 B4 일부) — 카드 · 가져오기 · 중복 확인 큐 · 룰셋 · 채점 · 검토 큐 · 케이스 · 정산.
 * PAN 은 카드 등록 본문으로만 받고 응답 · 로그에 남기지 않는다(마스킹 번호만).
 */
@RestController
@RequestMapping("/api/v1/fcd")
internal class FcdController(
    private val cards: CardService,
    private val imports: ImportService,
    private val rulesets: RuleSetService,
    private val scoring: ScoringService,
    private val review: ReviewQueueService,
    private val cases: CaseService,
    private val expenses: ExpenseService,
    private val registry: PermissionRegistry,
    private val jdbc: JdbcTemplate,
) {

    @JvmRecord
    data class CardRequest(
        @field:NotBlank val cardCompany: String?, @field:NotBlank val pan: String?, @field:NotBlank val cardType: String?,
        val holderEmployeeId: UUID?, val dept: String?, val alias: String?, @field:PositiveOrZero val limitPerTxn: Long,
        @field:PositiveOrZero val limitDaily: Long, @field:PositiveOrZero val limitMonthly: Long, val validThru: LocalDate?,
    ) {
        override fun toString(): String = // 로그 · 오류 메시지에 PAN 이 섞이지 않게
            "CardRequest[$cardCompany, ****]"
    }

    @JvmRecord
    data class AssignRequest(
        @field:NotNull val employeeId: UUID?, @field:NotNull val start: LocalDateTime?, @field:NotNull val end: LocalDateTime?,
        @field:NotBlank val purpose: String?, val projectId: UUID?,
    )

    @JvmRecord
    data class ReasonRequest(@field:NotBlank val reason: String?)

    @JvmRecord
    data class DecisionRequest(@field:NotBlank val decision: String?)

    @JvmRecord
    data class ScoringRequest(@field:NotNull val from: LocalDate?, @field:NotNull val to: LocalDate?)

    /** FCD-13: policy = MONTHLY_BUDGET | THRESHOLD, kPer1000 · minScore 재정의는 AUDITOR + reason */
    @JvmRecord
    data class ReviewRequest(val policy: String?, val kPer1000: Double?, val minScore: Int?, val reason: String?)

    @JvmRecord
    data class ExplanationRequest(@field:NotBlank val purpose: String?, @field:NotBlank val text: String?, val attendees: JsonNode?)

    @JvmRecord
    data class ResolveRequest(@field:NotBlank val label: String?, @field:NotBlank val reason: String?, val recoveryAmount: BigDecimal?)

    @JvmRecord
    data class NoteRequest(val note: String?)

    @JvmRecord
    data class ExpenseRequest(
        @field:NotBlank val accountCode: String?, @field:NotBlank val purpose: String?, val projectId: UUID?,
        val wbsCode: String?, @field:NotNull @field:PositiveOrZero val supplyAmount: BigDecimal?,
        @field:NotNull @field:PositiveOrZero val vatAmount: BigDecimal?, val vatDeductible: Boolean, val attendees: Int?,
    )

    private fun has(permission: String): Boolean = registry.scopeFor(me().roles, permission).isPresent

    private fun selfOnly(permission: String): Boolean {
        val p = me()
        return registry.scopeFor(p.roles, permission).map { s -> s == PermissionScope.SELF }.orElse(true)
    }

    // ------------------------------------------------------------------ 카드

    @PostMapping("/cards")
    @ResponseStatus(HttpStatus.CREATED)
    @RequirePermission("fcd:card:write")
    fun register(@Valid @RequestBody r: CardRequest): Map<String, Any?> =
        cards.register(
            CardService.RegisterCard(
                r.cardCompany, r.pan!!.toCharArray(), r.cardType,
                r.holderEmployeeId, r.dept, r.alias, r.limitPerTxn, r.limitDaily, r.limitMonthly,
                r.validThru,
            ),
            me().actorId(),
        )

    @GetMapping("/cards")
    @RequirePermission("fcd:card:read")
    fun cards(): List<Map<String, Any?>> = cards.list()

    @PostMapping("/cards/{id}/assignments")
    @ResponseStatus(HttpStatus.CREATED)
    @RequirePermission(value = "fcd:card:assign", scopeCheckedInService = true)
    fun assign(@PathVariable id: UUID, @Valid @RequestBody r: AssignRequest): Map<String, Any?> {
        if (selfOnly("fcd:card:assign") && r.employeeId != me().actorId()) {
            throw DomainException(FcdErrors.NOT_OWNER, "본인 대여만 신청할 수 있습니다")
        }
        return java.util.Map.of(
            "id",
            cards.assign(
                id, r.employeeId!!, r.start!!, r.end!!, r.purpose, r.projectId, me().actorId(),
                selfOnly("fcd:card:assign"), roleNames(),
            ),
        )
    }

    // ------------------------------------------------------------------ 가져오기

    @PostMapping(value = ["/imports"], consumes = [MediaType.MULTIPART_FORM_DATA_VALUE])
    @ResponseStatus(HttpStatus.CREATED)
    @RequirePermission("fcd:import:write")
    @Throws(IOException::class)
    fun upload(
        @RequestPart("file") file: MultipartFile,
        @RequestParam(required = false) profileCode: String?,
    ): Map<String, Any?> = imports.upload(file.bytes, file.originalFilename, profileCode, me().actorId())

    /** 가져오기 배치 목록(웹) — 읽기 전용 */
    @GetMapping("/imports")
    @RequirePermission("fcd:import:read")
    fun batches(@RequestParam(defaultValue = "50") limit: Int): List<Map<String, Any?>> =
        imports.batches(Math.max(1, Math.min(limit, 200)))

    @GetMapping("/imports/{id}")
    @RequirePermission("fcd:import:read")
    fun batch(@PathVariable id: UUID): Map<String, Any?> = imports.batch(id)

    @GetMapping("/imports/{id}/preview")
    @RequirePermission("fcd:import:read")
    fun preview(@PathVariable id: UUID, @RequestParam(required = false) bucket: String?): List<Map<String, Any?>> =
        imports.preview(id, bucket)

    @GetMapping("/imports/{id}/errors.csv")
    @RequirePermission("fcd:import:read")
    fun errors(@PathVariable id: UUID): ResponseEntity<ByteArray> =
        ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"errors-$id.csv\"")
            .contentType(MediaType("text", "csv", java.nio.charset.StandardCharsets.UTF_8))
            .body(imports.errorsCsv(id))

    @PostMapping("/imports/{id}:commit")
    @RequirePermission("fcd:import:write")
    fun commit(@PathVariable id: UUID): Map<String, Any?> = imports.commit(id, me().actorId())

    @PostMapping("/imports/{id}:discard")
    @RequirePermission("fcd:import:write")
    fun discard(@PathVariable id: UUID): Map<String, Any?> = imports.discard(id, me().actorId())

    @GetMapping("/imports/{id}/rollback-impact")
    @RequirePermission("fcd:import:read")
    fun rollbackImpact(@PathVariable id: UUID): Map<String, Int> {
        // FCD-12: 승인자(AUDITOR · fcd:import:read)도 영향 미리보기를 본다 — 요청 · 승인 권한 중 하나 필요
        if (!has("fcd:import:rollback") && !has("fcd:import:rollback-approve")) {
            throw DomainException(FcdErrors.NOT_OWNER, "롤백 요청 · 승인 권한 필요")
        }
        return imports.rollbackImpact(id)
    }

    /** FCD-12 롤백 4-eyes ① 요청(FIN · ADMIN) — 실행은 AUDITOR 승인 때 */
    @PostMapping("/imports/{id}:rollback")
    @RequirePermission("fcd:import:rollback")
    fun rollback(@PathVariable id: UUID, @Valid @RequestBody r: ReasonRequest): Map<String, Any?> =
        imports.requestRollback(id, r.reason, me().actorId())

    /** FCD-12 롤백 4-eyes ② 승인(AUDITOR, 요청자 ≠ 승인자) → 실행 */
    @PostMapping("/imports/{id}:approve-rollback")
    @RequirePermission("fcd:import:rollback-approve")
    fun approveRollback(@PathVariable id: UUID): Map<String, Any?> = imports.approveRollback(id, me().actorId())

    @PostMapping("/imports/{id}:reject-rollback")
    @RequirePermission("fcd:import:rollback-approve")
    fun rejectRollback(@PathVariable id: UUID, @RequestBody(required = false) r: NoteRequest?): Map<String, Any?> =
        imports.rejectRollback(id, me().actorId(), r?.note)

    @GetMapping("/dedup-candidates")
    @RequirePermission("fcd:dedup:decide")
    fun candidates(): List<Map<String, Any?>> = imports.candidates()

    @PostMapping("/dedup-candidates/{id}:decide")
    @RequirePermission("fcd:dedup:decide")
    fun decide(@PathVariable id: UUID, @Valid @RequestBody r: DecisionRequest): Map<String, Any?> =
        imports.decideCandidate(id, r.decision, me().actorId())

    // ------------------------------------------------------------------ 룰셋 · 채점 · 검토 큐

    @GetMapping("/rule-sets")
    @RequirePermission("fcd:ruleset:read")
    fun rulesets(): List<Map<String, Any?>> = rulesets.list()

    @PostMapping(value = ["/rule-sets"], consumes = ["application/yaml", "text/plain"])
    @ResponseStatus(HttpStatus.CREATED)
    @RequirePermission("fcd:ruleset:write")
    fun draft(@RequestBody yaml: String): Map<String, Any?> = rulesets.createDraft(yaml, me().actorId())

    @PostMapping("/rule-sets/{version}:approve")
    @RequirePermission("fcd:ruleset:approve")
    fun approve(@PathVariable version: String, @RequestParam(required = false) name: String?): Map<String, Any?> =
        rulesets.approve(version, name, me().actorId())

    @PostMapping("/scoring:run")
    @RequirePermission("fcd:score:run")
    fun score(@Valid @RequestBody r: ScoringRequest): Map<String, Any?> {
        val res = scoring.scorePeriod(r.from!!, r.to!!, "RESCORE")
        return java.util.Map.of(
            "scored", res.size,
            "byGrade",
            res.stream().collect(
                Collectors.groupingBy(Function<ScoringService.Scored, String?> { it.gradeCode }, Collectors.counting()),
            ),
        )
    }

    @PostMapping("/review-queue/{ym}:run")
    @RequirePermission("fcd:review:run")
    fun runReview(@PathVariable ym: String, @RequestBody(required = false) r: ReviewRequest?): Map<String, Any?> {
        val q = r ?: ReviewRequest(null, null, null, null)
        return review.run(YearMonth.parse(ym), q.policy, q.kPer1000, q.minScore, q.reason, me().actorId(), roleNames())
    }

    // ------------------------------------------------------------------ 거래 조회

    @GetMapping("/transactions")
    @RequirePermission(value = "fcd:txn:read", scopeCheckedInService = true)
    fun transactions(
        @RequestParam(required = false) from: LocalDate?,
        @RequestParam(required = false) to: LocalDate?,
    ): List<Map<String, Any?>> {
        val emp: UUID? = if (selfOnly("fcd:txn:read")) me().actorId() else null
        return jdbc.queryForList(
            """
            SELECT t.id, c.masked_no, t.employee_id, t.approval_no, t.approved_at, t.approved_at_precision, t.amount_krw,
                   t.cancelled_amount_krw, t.status, t.merchant_name, t.risk_score, t.risk_grade
              FROM fcd.txn t JOIN fcd.card c ON c.id = t.card_id
             WHERE t.removed_at IS NULL AND (?::uuid IS NULL OR t.employee_id = ?)
               AND (?::date IS NULL OR t.approved_at >= ?::date) AND (?::date IS NULL OR t.approved_at < ?::date)
             ORDER BY t.approved_at, t.seq LIMIT 1000
            """.trimIndent(),
            emp, emp, from, from, to, to,
        )
    }

    @GetMapping("/transactions/{id}/risk")
    @RequirePermission(value = "fcd:txn:read", scopeCheckedInService = true)
    fun risk(@PathVariable id: UUID): List<Map<String, Any?>> {
        if (selfOnly("fcd:txn:read")) {
            val owner: UUID? = jdbc.query(
                "SELECT employee_id FROM fcd.txn WHERE id = ?",
                ResultSetExtractor { rs -> if (rs.next()) rs.getObject(1, UUID::class.java) else null }, id,
            )
            if (me().actorId() != owner) {
                throw DomainException(FcdErrors.NOT_OWNER, "본인 거래만 조회할 수 있습니다")
            }
            // FCD-18: SELF 범위는 적중 요약만(규칙 코드 · 임계값 · 근거 · 기여도 없음) — 탐지 회피 학습 방지
            return jdbc.queryForList(
                """
                SELECT scored_at, rule_set_version, grade, jsonb_array_length(hits) AS hit_count, true AS summary
                  FROM fcd.risk_score WHERE txn_id = ? ORDER BY scored_at DESC, id DESC
                """.trimIndent(),
                id,
            )
        }
        return jdbc.queryForList(
            """
            SELECT scored_at, trigger, rule_set_version, model_version, score, grade, hits::text AS hits,
                   mitigations::text AS mitigations, reasons::text AS reasons, l3_status
              FROM fcd.risk_score WHERE txn_id = ? ORDER BY scored_at DESC, id DESC
            """.trimIndent(),
            id,
        )
    }

    // ------------------------------------------------------------------ 케이스

    @GetMapping("/cases")
    @RequirePermission(value = "fcd:case:read", scopeCheckedInService = true)
    fun cases(): List<Map<String, Any?>> = cases.list(if (selfOnly("fcd:case:read")) me().actorId() else null)

    @GetMapping("/cases/{id}")
    @RequirePermission(value = "fcd:case:read", scopeCheckedInService = true)
    fun caseView(@PathVariable id: UUID): Map<String, Any?> {
        val c = cases.view(id)
        if (selfOnly("fcd:case:read")) {
            if (me().actorId() != c["subject_employee_id"]) {
                throw DomainException(FcdErrors.NOT_OWNER, "본인 케이스만 조회할 수 있습니다")
            }
            return CaseService.subjectSummary(c) // FCD-18 탐지 사유(임계값 포함 메시지)는 요약으로
        }
        return c
    }

    @PostMapping("/cases/{id}:request-explanation")
    @RequirePermission("fcd:case:request")
    fun requestExplanation(@PathVariable id: UUID): Map<String, Any?> = cases.requestExplanation(id, me().actorId())

    @PostMapping("/cases/{id}/explanations")
    @ResponseStatus(HttpStatus.CREATED)
    @RequirePermission(value = "fcd:case:explain", scopeCheckedInService = true)
    fun explain(@PathVariable id: UUID, @Valid @RequestBody r: ExplanationRequest): Map<String, Any?> =
        cases.submitExplanation(id, me().actorId(), r.purpose, r.text, r.attendees?.toString())

    @PostMapping("/cases/{id}:request-supplement")
    @RequirePermission("fcd:case:request")
    fun supplement(@PathVariable id: UUID, @RequestBody(required = false) r: NoteRequest?): Map<String, Any?> =
        cases.requestSupplement(id, me().actorId(), r?.note)

    @PostMapping("/cases/{id}:escalate")
    @RequirePermission("fcd:case:resolve")
    fun escalate(@PathVariable id: UUID): Map<String, Any?> = cases.escalate(id, me().actorId())

    @PostMapping("/cases/{id}:resolve")
    @RequirePermission("fcd:case:resolve")
    fun resolve(@PathVariable id: UUID, @Valid @RequestBody r: ResolveRequest): Map<String, Any?> {
        val p = me()
        val roles: Set<String> = p.roles.stream().map { it.name }.collect(Collectors.toSet())
        return cases.resolve(id, p.actorId(), roles, r.label, r.reason, r.recoveryAmount)
    }

    @PostMapping("/cases:sweep")
    @RequirePermission("fcd:case:request")
    fun sweep(): Map<String, Any?> = cases.sweep(me().actorId())

    // ------------------------------------------------------------------ 정산

    @PutMapping("/transactions/{id}/expense")
    @RequirePermission(value = "fcd:expense:write", scopeCheckedInService = true)
    fun expense(@PathVariable id: UUID, @Valid @RequestBody r: ExpenseRequest): Map<String, Any?> =
        expenses.upsertLine(
            id, me().actorId(),
            ExpenseService.LineInput(
                r.accountCode, r.purpose,
                r.projectId, r.wbsCode, r.supplyAmount, r.vatAmount, r.vatDeductible, r.attendees,
            ),
        )

    @PostMapping("/expense-reports/{period}:submit")
    @RequirePermission(value = "fcd:expense:write", scopeCheckedInService = true)
    fun submit(@PathVariable period: String): Map<String, Any?> {
        val me = me().actorId()
        return expenses.submit(me, period, cases.blockingCases(me))
    }

    @PostMapping("/expense-reports/{id}:approve")
    @RequirePermission("fcd:expense:approve")
    fun approveReport(@PathVariable id: UUID): Map<String, Any?> = expenses.approve(id, me().actorId())

    @PostMapping("/expense-reports/{id}:post")
    @RequirePermission("fcd:expense:post")
    fun post(@PathVariable id: UUID): Map<String, Any?> = expenses.post(id, me().actorId())

    @GetMapping("/expense-reports/{id}")
    @RequirePermission(value = "fcd:expense:write", scopeCheckedInService = true)
    fun report(@PathVariable id: UUID): Map<String, Any?> {
        val r = expenses.report(id)
        // SEC-FCD-002: fcd:expense:write 는 모든 역할에 SELF — 결재(approve) · 전기(post) 권한자만 남의 정산서를 본다
        if (me().actorId() != r["employee_id"] && !has("fcd:expense:approve") && !has("fcd:expense:post")) {
            throw DomainException(FcdErrors.NOT_OWNER, "본인 정산서만 조회할 수 있습니다")
        }
        return r
    }

    @GetMapping("/employees/{id}/expense-gate")
    @RequirePermission(value = "fcd:case:read", scopeCheckedInService = true)
    fun gate(@PathVariable id: UUID): Map<String, Any?> {
        // SEC-FCD-003: SELF 범위(EMPLOYEE · PM)는 본인 게이트만 — 남의 '조사 중' 여부 노출 방지
        if (selfOnly("fcd:case:read") && me().actorId() != id) {
            throw DomainException(FcdErrors.NOT_OWNER, "본인 정산 게이트만 조회할 수 있습니다")
        }
        val blocking = cases.blockingCases(id)
        return java.util.Map.of("canSubmit", blocking.isEmpty(), "blockingCases", blocking)
    }

    private companion object {
        fun me(): AtomPrincipal =
            AtomAuthentication.currentPrincipal()
                .orElseThrow { DomainException("CORE-401-001", "인증 필요") }

        fun roleNames(): Set<String> = me().roles.stream().map { it.name }.collect(Collectors.toSet())
    }
}
