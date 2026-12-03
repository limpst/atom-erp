package com.atomeng.erp.hrq.application

import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.core.pii.PiiCipher
import com.atomeng.erp.hrq.domain.input.HrqCsv
import com.atomeng.erp.hrq.domain.workplace.StandardWorkplaceMetrics
import com.atomeng.erp.hrq.domain.workplace.StandardWorkplaceMetrics.Severity
import com.fasterxml.jackson.core.type.TypeReference
import com.fasterxml.jackson.databind.ObjectMapper
import java.math.BigDecimal
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.sql.Timestamp
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.YearMonth
import java.util.HexFormat
import java.util.UUID
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowCallbackHandler
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * CSV 일괄 업로드(월 임금 · 장애 정보, V0079 hrq.import_batch) — 미리보기 → 확정 두 단계.
 *
 * 1. 미리보기: 파싱([HrqCsv]) + DB 검사(사번 · 기존 행 · 파일 안 중복) → 행마다 action(CREATE · CORRECT · REGISTER · UPDATE · NOCHANGE)과 오류.
 *    원본 행은 [PiiCipher] 암호문(payload_enc, AAD = `hrq.import_batch:{id}`)으로만 24시간 둔다. 응답에 장애 정도는 넣지 않는다.
 * 2. 확정: 오류 0 행일 때만. 같은 트랜잭션에서 다시 검사(그 사이 바뀐 행이 있으면 409 · 아무것도 쓰지 않음) → 서비스로 한 행씩 저장
 *    (이력 source = CSV, import_batch_id) → 암호문을 지우고 CONFIRMED. 폐기 · 만료도 암호문을 지운다.
 * 수식 주입 방지 · 행 오류 문구는 [HrqCsv] 에 있다.
 */
@Service
class HrqImportService(
    private val jdbc: JdbcTemplate,
    private val cipher: PiiCipher,
    private val clock: Clock,
    private val mapper: ObjectMapper,
    private val disability: DisabilityProfileService,
    private val wages: WageMonthService,
) {

    enum class Kind { WAGE, DISABILITY }

    @JvmRecord
    data class PreviewRow(val lineNo: Int, val empNo: String, val key: String?, val action: String, val summary: String, val errors: List<String>)

    @JvmRecord
    data class Preview(
        val batchId: UUID,
        val kind: String,
        val status: String,
        val rowCount: Int,
        val okCount: Int,
        val errorCount: Int,
        val actions: Map<String, Int>,
        val rows: List<PreviewRow>,
        val expiresAt: Instant,
    )

    @JvmRecord
    data class Confirmed(val batchId: UUID, val kind: String, val applied: Map<String, Int>)

    // ------------------------------------------------------------------ 미리보기

    @Transactional
    fun preview(kind: Kind, csv: String?, by: UUID): Preview {
        expireOld()
        val text = csv.orEmpty()
        val lines = parse(kind, text)
        val rows = evaluate(kind, lines)
        val id = UuidV7.next()
        val now = clock.instant()
        val expires = now.plus(TTL)
        val payload = mapper.writeValueAsString(lines.map { mapOf("lineNo" to it.lineNo, "cells" to it.cells) })
        val errors = rows.count { it.errors.isNotEmpty() }
        jdbc.update(
            """
            INSERT INTO hrq.import_batch(id, kind, status, sha256, row_count, error_count, payload_enc, pii_key_version, expires_at,
                                         created_at, created_by)
            VALUES (?, ?, 'PREVIEW', ?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent(),
            id, kind.name, sha256(text), rows.size, errors, cipher.encrypt(payload, payloadAad(id)), cipher.activeVersion,
            Timestamp.from(expires), Timestamp.from(now), by,
        )
        return Preview(id, kind.name, "PREVIEW", rows.size, rows.size - errors, errors, actions(rows), rows, expires)
    }

    // ------------------------------------------------------------------ 확정 · 폐기

    @Transactional
    fun confirm(kind: Kind, batchId: UUID, by: UUID): Confirmed {
        val b = lockPreview(kind, batchId)
        if (b.errorCount > 0) {
            throw DomainException(HrqInputErrors.IMPORT_INVALID, "오류 행 ${b.errorCount}개 — 고친 파일로 다시 미리보기 하세요")
        }
        val lines: List<HrqCsv.Line> = mapper.readValue(cipher.decrypt(b.payload, payloadAad(batchId)), LINES).map { m ->
            @Suppress("UNCHECKED_CAST")
            HrqCsv.Line((m["lineNo"] as Number).toInt(), m["cells"] as Map<String, String>)
        }
        // 미리보기 뒤 바뀐 행(다른 사람이 같은 달 임금을 먼저 등록 등) — 아무것도 쓰지 않고 409
        val rows = evaluate(kind, lines)
        val bad = rows.filter { it.errors.isNotEmpty() }
        if (bad.isNotEmpty()) {
            throw DomainException(HrqInputErrors.STALE_REVISION, "미리보기 뒤 바뀐 행이 ${bad.size}개 있습니다 — 다시 미리보기 하세요")
                .with("rows", bad)
        }
        val applied = LinkedHashMap<String, Int>()
        val empIds = employeeIds(rows.map { it.empNo })
        for (line in lines) {
            val action = when (kind) {
                Kind.WAGE -> applyWage(line, empIds, batchId, by)
                Kind.DISABILITY -> applyDisability(line, empIds, batchId, by)
            }
            applied.merge(action, 1, Int::plus)
        }
        decide(batchId, "CONFIRMED", by)
        return Confirmed(batchId, kind.name, applied)
    }

    @Transactional
    fun discard(kind: Kind, batchId: UUID, by: UUID): Map<String, Any> {
        lockPreview(kind, batchId)
        decide(batchId, "DISCARDED", by)
        return mapOf("batchId" to batchId, "status" to "DISCARDED")
    }

    // ------------------------------------------------------------------ 검사

    private fun parse(kind: Kind, text: String): List<HrqCsv.Line> {
        val parsed = when (kind) {
            Kind.WAGE -> HrqCsv.parse(text, HrqCsv.WAGE_COLUMNS, HrqCsv.WAGE_REQUIRED)
            Kind.DISABILITY -> HrqCsv.parse(text, HrqCsv.DISABILITY_COLUMNS, HrqCsv.DISABILITY_REQUIRED)
        }
        if (parsed.fatal != null) {
            throw DomainException(HrqInputErrors.IMPORT_INVALID, parsed.fatal)
        }
        if (parsed.lines.isEmpty()) {
            throw DomainException(HrqInputErrors.IMPORT_INVALID, "데이터 행이 없습니다")
        }
        return parsed.lines
    }

    private fun evaluate(kind: Kind, lines: List<HrqCsv.Line>): List<PreviewRow> = when (kind) {
        Kind.WAGE -> evaluateWage(lines)
        Kind.DISABILITY -> evaluateDisability(lines)
    }

    private fun evaluateWage(lines: List<HrqCsv.Line>): List<PreviewRow> {
        val latest = YearMonth.from(HrqErrors.today(clock))
        val parsed = lines.map { HrqCsv.wageRow(it, latest) }
        val ids = employeeIds(parsed.map { it.empNo })
        val seen = HashMap<String, Int>()
        return parsed.map { r ->
            val errors = ArrayList(r.errors)
            val id = ids[r.empNo]
            if (r.empNo.isNotEmpty() && id == null) errors.add("emp_no: 없는 사번")
            var action = "CREATE"
            if (r.yearMonth != null && r.empNo.isNotEmpty()) {
                val first = seen.putIfAbsent(r.empNo + "/" + r.yearMonth, r.lineNo)
                if (first != null) errors.add("같은 사번 · 연월이 줄 ${first}에도 있습니다")
            }
            if (id != null && r.yearMonth != null && errors.isEmpty()) {
                val cur = wages.current(id, r.yearMonth)
                if (cur != null) {
                    val input = WageMonthService.Input(r.paidAmount!!, r.paidHours!!, r.minWageExempt, r.exemptBasis, r.basisNote)
                    action = if (sameWage(cur.second, input)) "NOCHANGE" else "CORRECT"
                    if (action == "CORRECT" && (r.correctionReason == null || r.correctionReason.length < 2)) {
                        errors.add("correction_reason: 이미 있는 달이라 정정 사유 필수(2자 이상)")
                    }
                }
            }
            val summary = if (r.paidAmount != null && r.paidHours != null && r.paidHours.signum() > 0) {
                val hourly = StandardWorkplaceMetrics.hourly(StandardWorkplaceMetrics.Wage(r.paidAmount, r.paidHours, r.minWageExempt))
                "${won(r.paidAmount)}원 · ${r.paidHours.stripTrailingZeros().toPlainString()}시간 · 시간급 ${won(hourly)}원" +
                    if (r.minWageExempt) " · 적용 제외 인가" else ""
            } else {
                ""
            }
            PreviewRow(r.lineNo, r.empNo, r.yearMonth, if (errors.isEmpty()) action else "ERROR", summary, errors)
        }
    }

    private fun evaluateDisability(lines: List<HrqCsv.Line>): List<PreviewRow> {
        val parsed = lines.map { HrqCsv.disabilityRow(it) }
        val ids = employeeIds(parsed.map { it.empNo })
        val seen = HashMap<String, Int>()
        return parsed.map { r ->
            val errors = ArrayList(r.errors)
            val id = ids[r.empNo]
            if (r.empNo.isNotEmpty() && id == null) errors.add("emp_no: 없는 사번")
            if (r.empNo.isNotEmpty()) {
                val first = seen.putIfAbsent(r.empNo, r.lineNo)
                if (first != null) errors.add("같은 사번이 줄 ${first}에도 있습니다(한 사람은 한 줄)")
            }
            var action = "REGISTER"
            if (id != null && errors.isEmpty()) {
                val cur = disability.find(id)
                if (cur != null) {
                    val same = cur.severity.name == r.severity && cur.recognizedOn == r.recognizedOn && cur.validTo == r.validTo
                    action = if (same) "NOCHANGE" else "UPDATE"
                    if (action == "UPDATE" && (r.reason == null || r.reason.length < 2)) {
                        errors.add("reason: 이미 등록된 사람이라 수정 사유 필수(2자 이상)")
                    }
                }
            }
            // 장애 정도는 응답에 싣지 않는다 — 기간만
            val summary = if (r.recognizedOn != null) "인정 ${r.recognizedOn} ~ ${r.validTo ?: "종료일 없음"}" else ""
            PreviewRow(r.lineNo, r.empNo, r.recognizedOn?.toString(), if (errors.isEmpty()) action else "ERROR", summary, errors)
        }
    }

    // ------------------------------------------------------------------ 적용

    private fun applyWage(line: HrqCsv.Line, ids: Map<String, UUID>, batchId: UUID, by: UUID): String {
        val r = HrqCsv.wageRow(line, YearMonth.from(HrqErrors.today(clock)))
        val id = ids.getValue(r.empNo)
        val ym = r.yearMonth!!
        val input = WageMonthService.Input(r.paidAmount!!, r.paidHours!!, r.minWageExempt, r.exemptBasis, r.basisNote)
        val cur = wages.current(id, ym)
        return when {
            cur == null -> {
                wages.register(id, ym, input, by, WageMonthService.Source.CSV, batchId)
                "CREATE"
            }
            sameWage(cur.second, input) -> "NOCHANGE"
            else -> {
                wages.correct(id, ym, cur.first, input, r.correctionReason, by, WageMonthService.Source.CSV, batchId)
                "CORRECT"
            }
        }
    }

    private fun applyDisability(line: HrqCsv.Line, ids: Map<String, UUID>, batchId: UUID, by: UUID): String {
        val r = HrqCsv.disabilityRow(line)
        val id = ids.getValue(r.empNo)
        val sev = Severity.valueOf(r.severity!!)
        val cur = disability.find(id)
        return when {
            cur == null -> {
                disability.register(id, sev, r.recognizedOn!!, r.validTo, null, by, DisabilityProfileService.Source.CSV, batchId)
                "REGISTER"
            }
            cur.severity == sev && cur.recognizedOn == r.recognizedOn && cur.validTo == r.validTo -> "NOCHANGE"
            else -> {
                disability.update(id, null, sev, r.recognizedOn!!, r.validTo, null, r.reason, by, DisabilityProfileService.Source.CSV, batchId)
                "UPDATE"
            }
        }
    }

    // ------------------------------------------------------------------ 내부

    private class Batch(val errorCount: Int, val payload: String)

    private fun lockPreview(kind: Kind, batchId: UUID): Batch {
        val row = jdbc.query(
            "SELECT kind, status, error_count, payload_enc, expires_at FROM hrq.import_batch WHERE id = ? FOR UPDATE",
            RowMapper { rs, _ ->
                listOf(rs.getString("kind"), rs.getString("status"), rs.getInt("error_count"), rs.getString("payload_enc"),
                    rs.getTimestamp("expires_at").toInstant())
            },
            batchId,
        ).firstOrNull()
        if (row == null || row[0] != kind.name) {
            throw DomainException(HrqErrors.NOT_FOUND, "미리보기 없음: $batchId")
        }
        if (row[1] != "PREVIEW") {
            throw DomainException(HrqErrors.INVALID_STATE, "이미 ${row[1]} 된 미리보기입니다")
        }
        if ((row[4] as Instant).isBefore(clock.instant())) {
            decide(batchId, "DISCARDED", null)
            throw DomainException(HrqErrors.INVALID_STATE, "미리보기가 만료되었습니다(24시간) — 다시 올리세요")
        }
        return Batch(row[2] as Int, row[3] as String)
    }

    private fun decide(batchId: UUID, status: String, by: UUID?) {
        jdbc.update(
            "UPDATE hrq.import_batch SET status = ?, payload_enc = NULL, pii_key_version = NULL, decided_at = ?, decided_by = ? WHERE id = ?",
            status, Timestamp.from(clock.instant()), by, batchId,
        )
    }

    /** 만료된 미리보기의 암호문을 지운다(민감정보 사본을 오래 두지 않는다) */
    private fun expireOld() {
        jdbc.update(
            """
            UPDATE hrq.import_batch SET status = 'DISCARDED', payload_enc = NULL, pii_key_version = NULL, decided_at = ?
             WHERE status = 'PREVIEW' AND expires_at < ?
            """.trimIndent(),
            Timestamp.from(clock.instant()), Timestamp.from(clock.instant()),
        )
    }

    private fun employeeIds(empNos: Collection<String>): Map<String, UUID> {
        val wanted = empNos.filter { it.isNotEmpty() }.distinct()
        if (wanted.isEmpty()) return emptyMap()
        val out = HashMap<String, UUID>()
        for (chunk in wanted.chunked(500)) {
            jdbc.query(
                "SELECT emp_no, id FROM hrq.employee WHERE deleted_at IS NULL AND emp_no = ANY (?::varchar[])",
                RowCallbackHandler { rs -> out[rs.getString("emp_no")] = rs.getObject("id", UUID::class.java) },
                chunk.toTypedArray(),
            )
        }
        return out
    }

    private fun actions(rows: List<PreviewRow>): Map<String, Int> {
        val m = LinkedHashMap<String, Int>()
        for (r in rows) m.merge(r.action, 1, Int::plus)
        return m
    }

    companion object {
        private val TTL: Duration = Duration.ofHours(24)
        private val LINES = object : TypeReference<List<Map<String, Any?>>>() {}

        @JvmStatic
        fun payloadAad(batchId: UUID): String = "hrq.import_batch:$batchId"

        private fun sha256(s: String): String =
            HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.toByteArray(StandardCharsets.UTF_8)))

        /** 값 비교(BigDecimal 은 scale 무시 — 209 와 209.0 은 같다) */
        private fun sameWage(a: WageMonthService.Input, b: WageMonthService.Input): Boolean =
            a.paidAmount.compareTo(b.paidAmount) == 0 && a.paidHours.compareTo(b.paidHours) == 0 &&
                a.minWageExempt == b.minWageExempt && a.exemptBasis == b.exemptBasis && a.basisNote == b.basisNote

        private fun won(v: BigDecimal): String = "%,d".format(v.setScale(0, java.math.RoundingMode.HALF_UP).toLong())
    }
}
