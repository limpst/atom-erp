package com.atomeng.erp.fcd.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.core.text.isBlankJava
import com.atomeng.common.events.OutboxPublisher
import com.atomeng.erp.fcd.adapter.out.persistence.LedgerStore
import com.atomeng.erp.fcd.api.FcdEvents
import com.atomeng.erp.fcd.domain.dedup.DedupEngine
import com.atomeng.erp.fcd.domain.dedup.DedupEngine.Decision
import com.atomeng.erp.fcd.domain.ingest.CanonicalRow
import com.atomeng.erp.fcd.domain.ingest.FileParser
import com.atomeng.erp.fcd.domain.ingest.FileParser.ParseResult
import com.atomeng.erp.fcd.domain.ingest.FileParser.RowError
import com.atomeng.erp.fcd.domain.ingest.HeaderDetector.MappingProfile
import com.atomeng.erp.fcd.domain.ingest.RowSource
import com.fasterxml.jackson.core.type.TypeReference
import com.fasterxml.jackson.databind.ObjectMapper
import java.sql.SQLException
import java.util.Objects
import java.util.TreeMap
import java.util.UUID
import org.springframework.dao.DuplicateKeyException
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.ResultSetExtractor
import org.springframework.jdbc.core.RowCallbackHandler
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 파일 가져오기 배치 수명주기 (설계 A6.3 · B5.2, 12-IMPL Step 2·3, BR-FCD-004/005).
 * 업로드 → 파싱 · 검증 · 드라이런 중복 판정(VALIDATED, 미리보기 버킷) → 확정(커밋 시점 재판정 · 원장 쓰기 · 채점) /
 * 폐기 / 롤백(영향 미리보기 · 사유 필수). 같은 판정 코드([DedupEngine.decide])가 미리보기와 커밋에 쓰인다.
 */
@Service
class ImportService(
    private val jdbc: JdbcTemplate,
    private val ledger: LedgerStore,
    private val cards: CardService,
    private val scoring: ScoringService,
    private val outbox: OutboxPublisher,
    private val audit: AuditLog,
    private val om: ObjectMapper,
) {

    // ------------------------------------------------------------------ 프로파일

    fun profiles(): List<MappingProfile> =
        jdbc.query(
            """
            SELECT profile_code, card_company, file_type, kind, name, header_signature, column_map::text AS cm,
                   date_format, cancel_mode, cancel_values, partial_cancel_values, footer_stop_pattern, active
              FROM fcd.import_profile ORDER BY profile_code
            """.trimIndent(),
            RowMapper { rs, _ ->
                val cm: Map<String, String>
                try {
                    cm = om.readValue(rs.getString("cm"), object : TypeReference<LinkedHashMap<String, String>>() {})
                } catch (e: com.fasterxml.jackson.core.JsonProcessingException) {
                    throw IllegalStateException(e)
                }
                MappingProfile(
                    rs.getString("profile_code"), rs.getString("card_company"), rs.getString("file_type"),
                    rs.getString("kind"), rs.getString("name"), arr(rs.getArray("header_signature")), cm,
                    rs.getString("date_format"), rs.getString("cancel_mode"), arr(rs.getArray("cancel_values")),
                    arr(rs.getArray("partial_cancel_values")), rs.getString("footer_stop_pattern"), rs.getBoolean("active"),
                )
            },
        )

    private fun profileId(code: String?): UUID? =
        if (code == null) {
            null
        } else {
            jdbc.query(
                "SELECT id FROM fcd.import_profile WHERE profile_code = ?",
                ResultSetExtractor { rs -> if (rs.next()) rs.getObject(1, UUID::class.java) else null }, code,
            )
        }

    // ------------------------------------------------------------------ 업로드 · 검증

    @Transactional
    fun upload(data: ByteArray, filename: String?, profileCode: String?, actor: UUID?): Map<String, Any?> {
        if (data.size > MAX_BYTES) {
            throw DomainException(FcdErrors.FILE_TOO_LARGE, "파일 크기 50MB 초과")
        }
        val sha = FileParser.sha256(data)
        val dup: Int? = jdbc.queryForObject(
            """
            SELECT count(*) FROM fcd.import_batch WHERE file_sha256 = ?
               AND status NOT IN ('DISCARDED','FAILED','ROLLED_BACK')
            """.trimIndent(),
            Int::class.javaObjectType, sha,
        )
        if (dup != null && dup > 0) {
            throw DomainException(FcdErrors.DUPLICATE_FILE, "BR-FCD-004: 동일 파일(SHA-256) 재업로드 차단")
        }
        val profs = profiles()
        val forced: MappingProfile? = if (profileCode == null) {
            null
        } else {
            profs.stream()
                .filter { p -> p.profileCode == profileCode }.findFirst()
                .orElseThrow { DomainException(FcdErrors.NOT_FOUND, "프로파일 없음: $profileCode") }
        }
        val batchId = UuidV7.next()
        val res: ParseResult
        try {
            res = FileParser.parse(data, cards.resolver(), profs, forced)
        } catch (e: RowSource.FormatException) {
            jdbc.update(
                """
                INSERT INTO fcd.import_batch(id, channel, filename, file_sha256, status, warnings, uploaded_by)
                VALUES (?, 'CSV', ?, ?, 'FAILED', ?::jsonb, ?)
                """.trimIndent(),
                batchId, filename, sha,
                ledger.toJson(java.util.List.of(e.code() + ": " + e.message)), actor,
            )
            return batch(batchId)
        }
        val status = if (res.needsMapping) "NEEDS_MAPPING" else "VALIDATED"
        val counts: MutableMap<String, Int> = TreeMap()
        jdbc.update(
            """
            INSERT INTO fcd.import_batch(id, channel, profile_id, filename, file_sha256, status, file_kind, detected_encoding,
                                         detected_delimiter, detected_header_row, header_rows, profile_score, rows_total,
                                         rows_error, warnings, detected_headers, uploaded_by)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?::jsonb, ?)
            """.trimIndent(),
            batchId, res.channel, res.profile?.let { profileId(it.profileCode) }, filename, sha,
            status, res.fileKind, res.encoding, res.delimiter, res.headerRow, res.headerRows,
            Math.round(res.profileScore * 1000) / 1000.0, res.rowsTotal, res.rowsError(),
            ledger.toJson(res.warnings), ledger.toJson(res.detectedHeaders), actor,
        )
        for (e in res.errors) {
            jdbc.update(
                """
                INSERT INTO fcd.import_row_error(batch_id, row_no, column_name, code, raw_value, message)
                VALUES (?, ?, ?, ?, ?, ?) ON CONFLICT DO NOTHING
                """.trimIndent(),
                batchId, e.rowNo, e.column, e.code, e.rawValue, e.message,
            )
        }
        for (r in res.rows) {
            val bucket = DedupEngine.decide(r, ledger).bucket // 드라이런(쓰기 없음)
            counts.merge(bucket, 1) { a, b -> Integer.sum(a, b) }
            jdbc.update(
                "INSERT INTO fcd.import_staging(batch_id, row_no, canonical, preview) VALUES (?, ?, ?::jsonb, ?)",
                batchId, r.rowNo, ledger.toJson(r), bucket,
            )
        }
        counts["ERROR"] = res.rowsError()
        jdbc.update("UPDATE fcd.import_batch SET counts = ?::jsonb WHERE id = ?", ledger.toJson(counts), batchId)
        audit.append(
            "FCD", AuditLog.Action.CREATE, "import_batch", batchId, null,
            java.util.Map.of("file", Objects.toString(filename), "sha256", sha, "status", status, "counts", counts),
        )
        return batch(batchId)
    }

    /** 웹 목록: 최근 가져오기 배치(읽기 전용, 원문 · 파일 내용 없음) */
    fun batches(limit: Int): List<Map<String, Any?>> =
        jdbc.queryForList(
            """
            SELECT b.id, b.channel, b.filename, b.status, b.file_kind, b.detected_encoding, b.rows_total, b.rows_error,
                   b.counts::text AS counts, p.profile_code, b.uploaded_at, b.committed_at, b.rolled_back_at
              FROM fcd.import_batch b LEFT JOIN fcd.import_profile p ON p.id = b.profile_id
             ORDER BY b.uploaded_at DESC LIMIT ?
            """.trimIndent(),
            limit,
        )

    fun batch(id: UUID): Map<String, Any?> {
        val l: List<Map<String, Any?>> = jdbc.queryForList(
            """
            SELECT b.id, b.channel, b.filename, b.file_sha256, b.status, b.file_kind, b.detected_encoding,
                   b.detected_delimiter, b.detected_header_row, b.header_rows, b.profile_score, b.rows_total, b.rows_error,
                   b.counts::text AS counts, b.warnings::text AS warnings, p.profile_code, b.committed_at,
                   b.rolled_back_at, b.rollback_reason
              FROM fcd.import_batch b LEFT JOIN fcd.import_profile p ON p.id = b.profile_id WHERE b.id = ?
            """.trimIndent(),
            id,
        )
        if (l.isEmpty()) {
            throw DomainException(FcdErrors.NOT_FOUND, "배치 없음: $id")
        }
        val m: MutableMap<String, Any?> = LinkedHashMap(l[0])
        // FCD-12 최근 롤백 요청(4-eyes 진행 상태)
        m["rollbackRequest"] = jdbc.queryForList(
            """
            SELECT id, status, reason, requested_by, requested_at, decided_by, decided_at
              FROM fcd.import_rollback_request WHERE batch_id = ? ORDER BY requested_at DESC, id DESC LIMIT 1
            """.trimIndent(),
            id,
        ).stream().findFirst().orElse(null)
        try {
            m["counts"] = om.readValue(m["counts"] as String?, Map::class.java)
            m["warnings"] = om.readValue(m["warnings"] as String?, List::class.java)
        } catch (e: com.fasterxml.jackson.core.JsonProcessingException) {
            throw IllegalStateException(e)
        }
        return m
    }

    fun preview(id: UUID, bucket: String?): List<Map<String, Any?>> =
        jdbc.queryForList(
            """
            SELECT row_no, preview AS bucket, canonical->>'approvedAt' AS approved_at, canonical->>'amountKrw' AS amount_krw,
                   canonical->>'merchantName' AS merchant_name, canonical->>'kind' AS kind
              FROM fcd.import_staging WHERE batch_id = ? AND (? IS NULL OR preview = ?) ORDER BY row_no
            """.trimIndent(),
            id, bucket, bucket,
        )

    fun errorsCsv(id: UUID): ByteArray {
        val errs: List<RowError> = jdbc.query(
            """
            SELECT row_no, column_name, code, raw_value, message FROM fcd.import_row_error WHERE batch_id = ?
             ORDER BY row_no, code
            """.trimIndent(),
            RowMapper { rs, _ ->
                RowError(rs.getInt(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5))
            },
            id,
        )
        return FileParser.errorsCsv(errs)
    }

    // ------------------------------------------------------------------ 확정 · 폐기

    private fun lockStatus(id: UUID): String =
        jdbc.query(
            "SELECT status FROM fcd.import_batch WHERE id = ? FOR UPDATE",
            ResultSetExtractor { rs -> if (rs.next()) rs.getString(1) else null }, id,
        ) ?: throw DomainException(FcdErrors.NOT_FOUND, "배치 없음: $id")

    @Transactional
    fun commit(id: UUID, actor: UUID?): Map<String, Any?> {
        val status = lockStatus(id)
        if ("VALIDATED" != status) {
            throw DomainException(FcdErrors.STATE, "VALIDATED 배치만 확정할 수 있습니다(현재 $status)")
        }
        jdbc.queryForObject("SELECT pg_advisory_xact_lock(hashtext('fcd-import-commit'))::text", String::class.java)
        val rows: List<CanonicalRow> = jdbc.query(
            "SELECT canonical::text FROM fcd.import_staging WHERE batch_id = ? ORDER BY row_no",
            RowMapper { rs, _ -> ledger.canonical(rs.getString(1)) }, id,
        )
        val counts: MutableMap<String, Int> = TreeMap()
        val touched = mutableSetOf<UUID>()
        val merchants = ledger.merchantResolver()
        for (r in rows) {
            val d = DedupEngine.decide(r, ledger) // 커밋 시점 재판정
            val t = apply(r, d, id, merchants)
            counts.merge(d.bucket, 1) { a, b -> Integer.sum(a, b) }
            if (t != null) {
                touched.add(t)
            }
        }
        val err: Int? = jdbc.queryForObject("SELECT rows_error FROM fcd.import_batch WHERE id = ?", Int::class.javaObjectType, id)
        counts["ERROR"] = err ?: 0
        jdbc.update(
            """
            UPDATE fcd.import_batch SET status = 'COMMITTED', counts = ?::jsonb, committed_at = now(), committed_by = ?
             WHERE id = ?
            """.trimIndent(),
            ledger.toJson(counts), actor, id,
        )
        audit.append(
            "FCD", AuditLog.Action.UPDATE, "import_batch", id, java.util.Map.of("status", status),
            java.util.Map.of("status", "COMMITTED", "counts", counts),
        )
        val channel: String? = jdbc.queryForObject("SELECT channel FROM fcd.import_batch WHERE id = ?", String::class.java, id)
        outbox.publish(FcdEvents.ImportCommitted(id, channel, counts, touched.size))
        scoring.score(touched, "IMPORT")
        return batch(id)
    }

    /** 결정 적용 (Python Ledger.apply) — 반환: 영향받은 거래 */
    internal fun apply(r: CanonicalRow, d: Decision, batchId: UUID, merchants: LedgerStore.MerchantResolver): UUID? {
        when (d.bucket) {
            "DUPLICATE" -> {
                return null
            }
            "NEW", "REVIEW" -> {
                val m = merchants.resolve(r.merchantName, r.bizRegNo, r.categoryHint)
                val emp: UUID? = ledger.cardHolder(r.cardId, r.approvedAt).orElse(null)
                val t = ledger.insertTxn(r, m.key, m.value, batchId, emp)
                val s = ledger.attachSource(t, r, batchId, "NEW", if (d.bucket == "REVIEW") d.score else null, null)
                ledger.recompute(t)
                if (d.bucket == "NEW") {
                    ledger.retryOrphans(t)
                } else {
                    jdbc.update(
                        """
                        INSERT INTO fcd.dedup_candidate(id, source_id, txn_id, new_txn_id, score, features)
                        VALUES (?, ?, ?, ?, ?, ?::jsonb)
                        """.trimIndent(),
                        UuidV7.next(), s, d.txnId, t, d.score,
                        ledger.toJson(d.features),
                    )
                }
                return t
            }
            "MERGED" -> {
                ledger.attachSource(d.txnId, r, batchId, d.method, d.score, null)
                ledger.recompute(d.txnId)
                return d.txnId
            }
            "CANCEL", "CANCEL_DUP" -> {
                ledger.attachSource(
                    d.txnId, r, batchId, "CANCEL", null,
                    if (d.bucket == "CANCEL") DedupEngine.cancelKey(r) else null,
                )
                ledger.recompute(d.txnId)
                return d.txnId
            }
            "ORPHAN_CANCEL" -> {
                ledger.attachSource(null, r, batchId, "ORPHAN", null, null)
                return null
            }
            else -> throw IllegalStateException(d.bucket)
        }
    }

    @Transactional
    fun discard(id: UUID, actor: UUID): Map<String, Any?> {
        val status = lockStatus(id)
        if (!java.util.List.of("VALIDATED", "NEEDS_MAPPING").contains(status)) {
            throw DomainException(FcdErrors.STATE, "확정 전 배치만 폐기할 수 있습니다")
        }
        jdbc.update("UPDATE fcd.import_batch SET status = 'DISCARDED' WHERE id = ?", id)
        audit.append(
            "FCD", AuditLog.Action.UPDATE, "import_batch", id, java.util.Map.of("status", status),
            java.util.Map.of("status", "DISCARDED", "by", actor.toString()),
        )
        return batch(id)
    }

    // ------------------------------------------------------------------ 롤백 (BR-FCD-005)

    @JvmRecord
    internal data class PlanItem(val sourceId: UUID?, val txnId: UUID?, val action: String)

    internal fun plan(batchId: UUID): List<PlanItem> {
        val out = mutableListOf<PlanItem>()
        jdbc.query(
            """
            SELECT s.id, s.txn_id, s.kind, t.created_batch_id,
                   EXISTS (SELECT 1 FROM fcd.expense_line l WHERE l.txn_id = t.id
                            AND l.sync_status IN ('POSTED','SYNCED','REVERSE_PENDING')) AS posted,
                   EXISTS (SELECT 1 FROM fcd.case_txn ct JOIN fcd.fcd_case c ON c.id = ct.case_id
                            WHERE ct.txn_id = t.id AND c.status IN ('RESOLVED_LEGIT','RESOLVED_MISUSE','RECOVERY','CLOSED'))
                     AS resolved,
                   EXISTS (SELECT 1 FROM fcd.case_txn ct JOIN fcd.fcd_case c ON c.id = ct.case_id
                            WHERE ct.txn_id = t.id AND c.status IN ('OPEN','EXPLANATION_REQUESTED','OVERDUE','SUBMITTED',
                                                                    'SUPPLEMENT_REQUESTED','ESCALATED')) AS open_case,
                   EXISTS (SELECT 1 FROM fcd.txn_source o WHERE o.txn_id = t.id AND o.id <> s.id AND NOT o.detached
                            AND o.batch_id IS DISTINCT FROM s.batch_id) AS others
              FROM fcd.txn_source s LEFT JOIN fcd.txn t ON t.id = s.txn_id
             WHERE s.batch_id = ? AND NOT s.detached ORDER BY s.seq
            """.trimIndent(),
            RowCallbackHandler { rs ->
                val sid: UUID? = rs.getObject("id", UUID::class.java)
                val tid: UUID? = rs.getObject("txn_id", UUID::class.java)
                val action: String = if (tid == null) {
                    "DROP_ORPHAN"
                } else if (batchId == rs.getObject("created_batch_id", UUID::class.java) && "CANCEL" != rs.getString("kind")) {
                    if (rs.getBoolean("posted")) {
                        "KEEP_POSTED"
                    } else if (rs.getBoolean("resolved")) {
                        "KEEP_RESOLVED_CASE"
                    } else if (rs.getBoolean("open_case")) {
                        "KEEP_OPEN_CASE" // FCD-12 조사 중 케이스 거래는 지우지 않는다
                    } else if (rs.getBoolean("others")) {
                        "DETACH_SOURCE"
                    } else {
                        "DELETE_TXN"
                    }
                } else {
                    // FCD-12: 조사 중 케이스 거래는 원천도 떼지 않는다(금액 · 상태가 조사 도중 바뀌지 않게)
                    if (rs.getBoolean("posted")) {
                        "KEEP_POSTED"
                    } else if (rs.getBoolean("open_case")) {
                        "KEEP_OPEN_CASE"
                    } else {
                        "DETACH_SOURCE"
                    }
                }
                out.add(PlanItem(sid, tid, action))
            },
            batchId,
        )
        return out
    }

    fun rollbackImpact(id: UUID): Map<String, Int> {
        val m: MutableMap<String, Int> = TreeMap()
        plan(id).forEach { p -> m.merge(p.action, 1) { a, b -> Integer.sum(a, b) } }
        return m
    }

    /**
     * FCD-12 롤백 4-eyes ① 요청(FIN · ADMIN, 사유 필수) — 바로 실행하지 않고 대기 요청만 남긴다. 영향 미리보기를 함께 돌려준다.
     */
    @Transactional
    fun requestRollback(id: UUID, reason: String?, actor: UUID?): Map<String, Any?> {
        if (reason == null || reason.isBlankJava()) {
            throw DomainException(FcdErrors.INVALID, "롤백 사유 필수")
        }
        val status = lockStatus(id)
        if (!java.util.List.of("COMMITTED", "PARTIALLY_ROLLED_BACK").contains(status)) {
            throw DomainException(FcdErrors.STATE, "커밋된 배치만 롤백 가능")
        }
        if (pendingRollback(id) != null) {
            throw DomainException(FcdErrors.ROLLBACK_REQUEST_STATE, "이미 승인 대기 중인 롤백 요청이 있습니다")
        }
        val req = UuidV7.next()
        jdbc.update(
            """
            INSERT INTO fcd.import_rollback_request(id, batch_id, reason, status, requested_by)
            VALUES (?, ?, ?, 'PENDING', ?)
            """.trimIndent(),
            req, id, reason, actor,
        )
        val impact = rollbackImpact(id)
        audit.append(
            "FCD", AuditLog.Action.UPDATE, "import_batch", id, java.util.Map.of("status", status),
            java.util.Map.of("rollbackRequested", req.toString(), "reason", reason, "impact", impact),
        )
        val out: MutableMap<String, Any?> = LinkedHashMap(batch(id))
        out["rollbackImpact"] = impact
        return out
    }

    private fun pendingRollback(batchId: UUID): Map<String, Any?>? {
        val l: List<Map<String, Any?>> = jdbc.queryForList(
            """
            SELECT id, reason, requested_by FROM fcd.import_rollback_request
             WHERE batch_id = ? AND status = 'PENDING' FOR UPDATE
            """.trimIndent(),
            batchId,
        )
        return if (l.isEmpty()) null else l[0]
    }

    private fun lockPendingForDecision(id: UUID, approver: UUID): Map<String, Any?> {
        lockStatus(id)
        val req = pendingRollback(id)
            ?: throw DomainException(FcdErrors.ROLLBACK_REQUEST_STATE, "승인 대기 중인 롤백 요청이 없습니다")
        if (approver == req["requested_by"]) {
            throw DomainException(FcdErrors.FOUR_EYES, "4-eyes: 롤백 요청자 본인은 승인 · 반려할 수 없습니다")
        }
        return req
    }

    /** FCD-12 롤백 4-eyes ② 승인(AUDITOR, 요청자 ≠ 승인자) — 이 시점의 계획으로 실행한다 */
    @Transactional
    fun approveRollback(id: UUID, approver: UUID): Map<String, Any?> {
        val req = lockPendingForDecision(id, approver)
        jdbc.update(
            "UPDATE fcd.import_rollback_request SET status = 'APPROVED', decided_by = ?, decided_at = now() " +
                "WHERE id = ?",
            approver, req["id"],
        )
        return executeRollback(id, req["reason"] as String?, req["requested_by"] as UUID?, approver)
    }

    /** FCD-12 롤백 요청 반려(AUDITOR, 요청자 ≠ 반려자) — 배치는 그대로 */
    @Transactional
    fun rejectRollback(id: UUID, approver: UUID, note: String?): Map<String, Any?> {
        val req = lockPendingForDecision(id, approver)
        jdbc.update(
            "UPDATE fcd.import_rollback_request SET status = 'REJECTED', decided_by = ?, decided_at = now(), " +
                "decision_note = ? WHERE id = ?",
            approver, note, req["id"],
        )
        audit.append(
            "FCD", AuditLog.Action.UPDATE, "import_batch", id, null,
            java.util.Map.of("rollbackRejected", req["id"]!!.toString(), "by", approver.toString()),
        )
        return batch(id)
    }

    private fun executeRollback(id: UUID, reason: String?, requestedBy: UUID?, approver: UUID): Map<String, Any?> {
        val status = lockStatus(id)
        if (!java.util.List.of("COMMITTED", "PARTIALLY_ROLLED_BACK").contains(status)) {
            throw DomainException(FcdErrors.STATE, "커밋된 배치만 롤백 가능")
        }
        val plan = plan(id)
        val removed = mutableListOf<UUID?>()
        val kept = mutableListOf<UUID?>()
        val recompute = mutableSetOf<UUID>()
        for (p in plan) {
            when (p.action) {
                "DELETE_TXN" -> {
                    jdbc.update(
                        "UPDATE fcd.txn SET removed_at = now(), removed_reason = ? WHERE id = ?",
                        "배치 롤백: $reason", p.txnId,
                    )
                    jdbc.update("UPDATE fcd.txn_source SET detached = true WHERE txn_id = ?", p.txnId)
                    removed.add(p.txnId)
                }
                "DETACH_SOURCE", "DROP_ORPHAN" -> {
                    jdbc.update("UPDATE fcd.txn_source SET detached = true WHERE id = ?", p.sourceId)
                    if (p.txnId != null) {
                        recompute.add(p.txnId)
                    }
                }
                else -> kept.add(p.txnId) // KEEP_POSTED · KEEP_RESOLVED_CASE · KEEP_OPEN_CASE
            }
        }
        recompute.removeAll(removed.filterNotNull().toSet())
        recompute.forEach { ledger.recompute(it) }
        val counts = rollbackImpactOf(plan)
        val next = if (kept.isEmpty()) "ROLLED_BACK" else "PARTIALLY_ROLLED_BACK"
        jdbc.update(
            """
            UPDATE fcd.import_batch SET status = ?, rolled_back_at = now(), rolled_back_by = ?, rollback_reason = ?
             WHERE id = ?
            """.trimIndent(),
            next, approver, reason, id,
        )
        audit.append(
            "FCD", AuditLog.Action.UPDATE, "import_batch", id, java.util.Map.of("status", status),
            java.util.Map.of(
                "status", next, "reason", reason, "counts", counts, "requestedBy", requestedBy!!.toString(),
                "approvedBy", approver.toString(),
            ),
        )
        @Suppress("UNCHECKED_CAST") // 원래 Java 와 같이 null 원소 없이 UUID 목록으로 발행(DELETE_TXN 은 txn 이 있는 행만)
        outbox.publish(FcdEvents.ImportRolledBack(id, removed as List<UUID>, kept as List<UUID>, reason))
        val out: MutableMap<String, Any?> = LinkedHashMap(batch(id))
        out["rollback"] = counts
        return out
    }

    // ------------------------------------------------------------------ 중복 후보 확인 큐

    fun candidates(): List<Map<String, Any?>> =
        jdbc.queryForList(
            """
            SELECT id, source_id, txn_id, new_txn_id, score, features::text AS features, decision, created_at
              FROM fcd.dedup_candidate WHERE decision IS NULL ORDER BY created_at
            """.trimIndent(),
        )

    @Transactional
    fun decideCandidate(candId: UUID, decision: String?, actor: UUID?): Map<String, Any?> {
        if (!java.util.List.of("MERGE", "SEPARATE").contains(decision!!)) {
            throw DomainException(FcdErrors.INVALID, "decision: MERGE | SEPARATE")
        }
        val c: Map<String, Any>? = jdbc.query(
            "SELECT source_id, txn_id, new_txn_id, decision FROM fcd.dedup_candidate WHERE id = ? " +
                "FOR UPDATE",
            ResultSetExtractor { rs ->
                if (rs.next()) {
                    java.util.Map.of<String, Any>(
                        "source", rs.getObject(1, UUID::class.java),
                        "target", rs.getObject(2, UUID::class.java), "dup", rs.getObject(3, UUID::class.java),
                        "decision", Objects.toString(rs.getString(4)),
                    )
                } else {
                    null
                }
            },
            candId,
        )
        if (c == null) {
            throw DomainException(FcdErrors.NOT_FOUND, "후보 없음: $candId")
        }
        if ("null" != c["decision"]) {
            throw DomainException(FcdErrors.STATE, "이미 결정된 후보")
        }
        val target = c["target"] as UUID
        val dup = c["dup"] as UUID
        // FCD-11 직무 분리: 결정자는 두 거래 어느 쪽의 사용자 · 카드 소지자도 아니어야 한다(MERGE · SEPARATE 모두)
        val own: Int? = jdbc.queryForObject(
            """
            SELECT count(*) FROM fcd.txn t LEFT JOIN fcd.card k ON k.id = t.card_id
             WHERE t.id IN (?, ?) AND (t.employee_id = ? OR k.holder_employee_id = ?)
            """.trimIndent(),
            Int::class.javaObjectType,
            target, dup, actor, actor,
        )
        if (own != null && own > 0) {
            throw DomainException(FcdErrors.DEDUP_SELF, "FCD-11: 본인 카드 거래의 중복 여부는 다른 담당자가 결정해야 합니다")
        }
        if (decision == "MERGE") {
            // FCD-11: 미결 케이스 · 정산 라인이 걸린 거래는 병합(제거) 금지 — 조사 · 정산 대상이 사라지지 않게
            val blockers: List<String> = jdbc.queryForList(
                """
                SELECT 'case ' || c.case_no FROM fcd.case_txn ct JOIN fcd.fcd_case c ON c.id = ct.case_id
                 WHERE ct.txn_id IN (?, ?) AND c.status IN ('OPEN','EXPLANATION_REQUESTED','OVERDUE','SUBMITTED',
                                                             'SUPPLEMENT_REQUESTED','ESCALATED')
                UNION ALL
                SELECT 'expense_line ' || l.id FROM fcd.expense_line l WHERE l.txn_id IN (?, ?)
                """.trimIndent(),
                String::class.java,
                target, dup, target, dup,
            )
            if (blockers.isNotEmpty()) {
                throw DomainException(
                    FcdErrors.MERGE_BLOCKED,
                    "FCD-11: 미결 케이스 또는 정산 라인이 있는 거래는 병합할 수 없습니다(별개 유지 또는 케이스 판정 후) $blockers",
                )
            }
            jdbc.update("UPDATE fcd.txn SET removed_at = now(), removed_reason = '중복 확인 큐 병합' WHERE id = ?", dup)
            jdbc.update(
                "UPDATE fcd.txn_source SET txn_id = ?, match_method = 'MANUAL' WHERE id = ?", target,
                c["source"],
            )
            ledger.recompute(target)
            scoring.score(java.util.List.of(target), "RESCORE")
        }
        jdbc.update(
            "UPDATE fcd.dedup_candidate SET decision = ?, decided_by = ?, decided_at = now() WHERE id = ?",
            decision, actor, candId,
        )
        audit.append("FCD", AuditLog.Action.UPDATE, "dedup_candidate", candId, null, java.util.Map.of("decision", decision))
        return java.util.Map.of("id", candId, "decision", decision)
    }

    companion object {
        const val MAX_BYTES: Long = 50L * 1024 * 1024

        @Suppress("UNCHECKED_CAST") // PostgreSQL text[] → String[] (원래 Java 의 (String[]) cast)
        @Throws(SQLException::class)
        private fun arr(a: java.sql.Array?): List<String> =
            if (a == null) java.util.List.of() else java.util.Arrays.asList(*(a.array as Array<String>))

        private fun rollbackImpactOf(plan: List<PlanItem>): Map<String, Int> {
            val m: MutableMap<String, Int> = TreeMap()
            plan.forEach { p -> m.merge(p.action, 1) { a, b -> Integer.sum(a, b) } }
            return m
        }

        @JvmStatic
        internal fun isDuplicateKey(e: RuntimeException): Boolean = e is DuplicateKeyException
    }
}
