package com.atomeng.erp.fcd.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.fcd.domain.rules.RuleSet
import com.atomeng.erp.fcd.domain.rules.RuleSetRegistry
import java.io.IOException
import java.io.UncheckedIOException
import java.nio.charset.StandardCharsets
import java.sql.Date
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.core.io.support.PathMatchingResourcePatternResolver
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowCallbackHandler
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate

/**
 * 룰셋 버전 관리 (BR-FCD-009, 12-IMPL Step 5). 저장 형식은 Python 프로토타입과 **같은 YAML** 원문(fcd.rule_set.yaml).
 * - 기동 시 클래스패스 `fcd/rulesets` 의 `*.yaml` 을 시드(없을 때만). `_draft*` 는 항상 DRAFT
 * - API 로 올린 YAML 은 작성자 = 요청자, 상태 DRAFT — 다른 사람(AUDITOR · EXEC)이 승인해야 ACTIVE(4-eyes, DB CHECK 이중화)
 * - 거래일 기준 ACTIVE 룰셋 선택(같은 시행일이면 상위 버전) — 거래 시점 규칙으로 평가
 */
@Service
class RuleSetService(
    private val jdbc: JdbcTemplate,
    private val audit: AuditLog,
    private val tx: TransactionTemplate,
) {
    private val cache = AtomicReference<RuleSetRegistry?>()

    @EventListener(ApplicationReadyEvent::class)
    fun seedFromClasspath() {
        tx.executeWithoutResult { seed() }
    }

    internal fun seed() {
        try {
            val files = PathMatchingResourcePatternResolver().getResources("classpath*:fcd/rulesets/*.yaml")
            for (f in files) {
                val yaml: String = f.inputStream.use { input -> String(input.readAllBytes(), StandardCharsets.UTF_8) }
                val rs = RuleSet.parse(yaml, "fcd")
                val fileName = f.filename
                val draft = fileName != null && fileName.startsWith("_draft")
                val n: Int? = jdbc.queryForObject(
                    "SELECT count(*) FROM fcd.rule_set WHERE name = ? AND version = ?",
                    Int::class.javaObjectType, rs.name(), rs.version(),
                )
                if (n != null && n > 0) {
                    continue
                }
                jdbc.update(
                    """
                    INSERT INTO fcd.rule_set(id, name, version, effective_from, effective_to, status, authored_by,
                                             approved_by, approved_at, yaml, sha256, source)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, CASE WHEN ?::text IS NULL THEN NULL ELSE now() END, ?, ?, 'SEED')
                    """.trimIndent(),
                    UuidV7.next(), rs.name(), rs.version(), Date.valueOf(rs.effectiveFrom()),
                    rs.effectiveTo()?.let { Date.valueOf(it) }, if (draft) "DRAFT" else rs.status(),
                    rs.authoredBy(), if (draft) null else rs.approvedBy(), if (draft) null else rs.approvedBy(), yaml,
                    rs.sha256(),
                )
                log.info("FCD 룰셋 시드: {} {} ({})", rs.name(), rs.version(), if (draft) "DRAFT" else rs.status())
            }
        } catch (e: IOException) {
            throw UncheckedIOException(e)
        }
        cache.set(null)
    }

    fun registry(): RuleSetRegistry {
        var r = cache.get()
        if (r == null) {
            val fresh = RuleSetRegistry()
            jdbc.query(
                "SELECT yaml, status, authored_by, approved_by FROM fcd.rule_set ORDER BY created_at",
                RowCallbackHandler { rs ->
                    fresh.add(
                        RuleSet.parse(rs.getString("yaml"), "fcd").governed(
                            rs.getString("status"),
                            rs.getString("authored_by"), rs.getString("approved_by"),
                        ),
                    )
                },
            )
            cache.compareAndSet(null, fresh)
            r = fresh
        }
        return r
    }

    fun list(): List<Map<String, Any?>> =
        jdbc.queryForList(
            """
            SELECT version, name, effective_from, effective_to, status, authored_by, approved_by, sha256, source
              FROM fcd.rule_set ORDER BY effective_from, created_at
            """.trimIndent(),
        )

    /** 초안 등록 — YAML 검증(legal_basis · 가중치 · 표현식 화이트리스트) 후 DRAFT */
    @Transactional
    fun createDraft(yaml: String, author: UUID): Map<String, Any?> {
        val rs: RuleSet
        try {
            rs = RuleSet.parse(yaml, "fcd")
        } catch (e: RuntimeException) {
            throw DomainException(FcdErrors.RULESET_INVALID, "룰셋 YAML 오류: " + e.message)
        }
        try {
            jdbc.update(
                """
                INSERT INTO fcd.rule_set(id, name, version, effective_from, effective_to, status, authored_by, yaml,
                                         sha256, source) VALUES (?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?, 'API')
                """.trimIndent(),
                UuidV7.next(), rs.name(), rs.version(), Date.valueOf(rs.effectiveFrom()),
                rs.effectiveTo()?.let { Date.valueOf(it) }, author.toString(), yaml, rs.sha256(),
            )
        } catch (e: DataIntegrityViolationException) {
            throw DomainException(FcdErrors.STATE, "같은 버전이 이미 있습니다: " + rs.version())
        }
        cache.set(null)
        audit.append(
            "FCD", AuditLog.Action.CREATE, "rule_set",
            UUID.nameUUIDFromBytes(rs.version().toByteArray(StandardCharsets.UTF_8)), null,
            java.util.Map.of("version", rs.version(), "sha256", rs.sha256()),
        )
        return java.util.Map.of("version", rs.version(), "status", "DRAFT", "rules", rs.rules().size)
    }

    /** 4-eyes 승인 — 작성자 본인 금지(TC-FCD-024: API 403 + DB CHECK) */
    @Transactional
    fun approve(version: String, approver: UUID): Map<String, Any?> = approve(version, null, approver)

    /**
     * 4-eyes 승인. 유일성은 (name, version) 이므로 버전만으로 여러 행이 잡히면 name 으로 특정해야 한다
     * (SEC-FCD-004: 같은 버전 · 다른 이름 초안이 함께 ACTIVE 되는 것 방지). 갱신은 id 한 행만.
     */
    @Transactional
    fun approve(version: String, name: String?, approver: UUID): Map<String, Any?> {
        val rows: List<Map<String, Any>> = jdbc.query(
            """
            SELECT id, name, status, authored_by FROM fcd.rule_set
             WHERE version = ? AND (?::text IS NULL OR name = ?) ORDER BY id FOR UPDATE
            """.trimIndent(),
            RowMapper { rs, _ ->
                java.util.Map.of<String, Any>(
                    "id", rs.getObject(1, UUID::class.java), "name", rs.getString(2),
                    "status", rs.getString(3), "author", rs.getString(4),
                )
            },
            version, name, name,
        )
        if (rows.isEmpty()) {
            throw DomainException(FcdErrors.NOT_FOUND, "룰셋 없음: $version")
        }
        if (rows.size > 1) {
            throw DomainException(FcdErrors.STATE, "같은 버전의 룰셋이 여러 개입니다 — name 으로 지정하세요: $version")
        }
        val row = rows[0]
        if (row["author"] == approver.toString()) {
            throw DomainException(FcdErrors.FOUR_EYES, "4-eyes: 작성자 본인은 승인할 수 없습니다")
        }
        if (!java.util.List.of("DRAFT", "PENDING_APPROVAL").contains(row["status"] as String)) {
            throw DomainException(FcdErrors.STATE, "승인할 수 없는 상태: " + row["status"])
        }
        val n = jdbc.update(
            "UPDATE fcd.rule_set SET status = 'ACTIVE', approved_by = ?, approved_at = now() WHERE id = ?",
            approver.toString(), row["id"],
        )
        if (n != 1) {
            throw IllegalStateException("룰셋 승인 갱신 행 수 오류: $n")
        }
        cache.set(null)
        val before: Map<String, Any?> = java.util.Map.of("status", row["status"], "author", row["author"], "name", row["name"])
        audit.append(
            "FCD", AuditLog.Action.APPROVE, "rule_set",
            UUID.nameUUIDFromBytes(version.toByteArray(StandardCharsets.UTF_8)), before,
            java.util.Map.of("status", "ACTIVE", "approvedBy", approver.toString()),
        )
        return java.util.Map.of("version", version, "name", row["name"], "status", "ACTIVE")
    }

    companion object {
        private val log: Logger = LoggerFactory.getLogger(RuleSetService::class.java)
    }
}
