package com.atomeng.erp.cst.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.web.http.IfMatch
import com.atomeng.erp.cst.adapter.out.persistence.CstJdbc
import com.atomeng.erp.cst.adapter.out.persistence.CstJdbc.RateRow
import com.atomeng.common.core.text.isBlankJava as jIsBlank
import java.math.BigDecimal
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Objects
import java.util.UUID
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 기준 요율 (BR-CST-005, 08-IMPL Step 3 · 설계 08 A2 "노임단가 · 제경비율 · 환율 기준 관리: ADMIN 관리 · EXEC 승인").
 * 구간 [valid_from, valid_to). ⚠️ 법령 최신본 확인 필요 - 값은 ADMIN 입력만(마이그레이션 시드 없음).
 *
 * 절차(V0038): ADMIN 이 DRAFT 로 등록 · 수정 → EXEC 가 승인(등록자 · 마지막 수정자 ≠ 승인자, 4-eyes) → APPROVED.
 * 승인 때 직전 무기한 APPROVED 행을 같은 트랜잭션에서 신규 적용일로 마감하고, 남은 겹침이 있으면 409.
 * 원장 표준단가는 **발생일(근무일)** 기준, 예산은 계약일 기준(Step 4) — 모두 APPROVED 행만 쓴다.
 * 종료(retire)는 오늘 이후 날짜로만(소급 종료 금지 — 이미 전기된 원장과 어긋나지 않게).
 */
@Service
class RateService(
    private val jdbc: CstJdbc,
    private val audit: AuditLog,
    private val actor: CurrentActor,
    private val clock: Clock,
) {

    @JvmRecord
    data class Register(val rateKind: String?, val keyCode: String?, val value: BigDecimal?, val validFrom: LocalDate?,
                        val validTo: LocalDate?, val sourceRef: String?) {
        constructor(rateKind: String?, keyCode: String?, value: BigDecimal?, validFrom: LocalDate?, sourceRef: String?) :
            this(rateKind, keyCode, value, validFrom, null, sourceRef)
    }

    @JvmRecord
    data class Edit(val value: BigDecimal?, val validFrom: LocalDate?, val validTo: LocalDate?, val sourceRef: String?)

    fun resolve(kind: String?, key: String?, asOf: LocalDate?): BigDecimal =
        jdbc.effectiveRate(kind, key, asOf).orElseThrow {
            DomainException(CstErrors.RATE_NOT_FOUND, "유효한 요율 없음: $kind/$key @ $asOf")
        }

    /** ADMIN 초안 등록 — 승인 전에는 원장 · 예산에 쓰이지 않는다 */
    @Transactional
    fun register(r: Register): RateRow {
        if (!KINDS.contains(r.rateKind!!)) {   // Set.of(..).contains(null) 은 Java 에서도 NPE
            throw DomainException(CstErrors.INVALID, "rateKind: $KINDS")
        }
        validate(r.value, r.validFrom, r.validTo, r.sourceRef)
        if (jdbc.draftExists(r.rateKind, r.keyCode, null)) {
            throw DomainException(CstErrors.RATE_DRAFT_EXISTS,
                "같은 요율(" + r.rateKind + "/" + r.keyCode + ")의 승인 대기 초안이 이미 있습니다 — 그 초안을 수정하세요")
        }
        precheckPredecessor(r.rateKind, r.keyCode, r.validFrom!!)
        requireOpenPeriods(r.rateKind, r.keyCode, r.validFrom, r.validTo, null)
        val by = actor.actorIdOrSystem()
        val row = RateRow(UuidV7.next(), r.rateKind, r.keyCode, r.value, r.validFrom, r.validTo,
            r.sourceRef, 0, "DRAFT", by, null, null, null, null, null)
        jdbc.insertRate(row, by)
        audit.append("CST", AuditLog.Action.CREATE, "Rate", row.id, null, snapshot(row))
        return get(row.id)
    }

    /** 초안 수정(If-Match) — 승인 · 반려된 행은 고칠 수 없다(새 적용일로 다시 등록) */
    @Transactional
    fun edit(id: UUID?, expectedVersion: Long, e: Edit): RateRow {
        val cur = lock(id)
        IfMatch.check(expectedVersion, cur.version)
        if ("DRAFT" != cur.status) {
            throw DomainException(CstErrors.RATE_STATE, "승인 대기(DRAFT) 초안만 수정할 수 있습니다 — 현재 " + cur.status)
        }
        val value = e.value ?: cur.value
        val from = e.validFrom ?: cur.validFrom
        val to = e.validTo
        val src = e.sourceRef ?: cur.sourceRef
        validate(value, from, to, src)
        precheckPredecessor(cur.rateKind, cur.keyCode, from!!)
        requireOpenPeriods(cur.rateKind, cur.keyCode, from, to, id)
        jdbc.updateDraft(id, value, from, to, src, actor.actorIdOrSystem())
        val after = get(id)
        audit.append("CST", AuditLog.Action.UPDATE, "Rate", id, snapshot(cur), snapshot(after))
        return after
    }

    /** EXEC 승인(If-Match) — 등록자 · 마지막 수정자와 다른 사람만(4-eyes) */
    @Transactional
    fun approve(id: UUID?, expectedVersion: Long): RateRow {
        val cur = lock(id)
        IfMatch.check(expectedVersion, cur.version)
        if ("DRAFT" != cur.status) {
            throw DomainException(CstErrors.RATE_STATE, "승인 대기(DRAFT) 초안만 승인할 수 있습니다 — 현재 " + cur.status)
        }
        val by: UUID = actor.actorIdOrSystem()
        val lastEditor = jdbc.rateUpdatedBy(id)
        if (by == cur.createdBy || by == lastEditor) {
            throw DomainException(CstErrors.RATE_SAME_APPROVER,
                "요율 등록 · 수정자는 같은 요율을 승인할 수 없습니다(4-eyes)").with("reason", "CST_RATE_SOD")
        }
        requireOpenPeriods(cur.rateKind, cur.keyCode, cur.validFrom!!, cur.validTo, cur.id)   // 그새 마감됐을 수 있다
        // 무기한 초안만 직전 무기한 행을 이어받아 마감한다(한정 기간 초안은 중간 끼워 넣기 금지 — 겹치면 409)
        jdbc.lockOpenEndedRate(cur.rateKind, cur.keyCode).ifPresent { prev ->
            if (cur.validTo == null && cur.validFrom.isAfter(prev.validFrom!!)) {
                jdbc.closeRate(prev.id, cur.validFrom, by)
                audit.append("CST", AuditLog.Action.UPDATE, "Rate", prev.id, java.util.Map.of("validTo", "null"),
                    java.util.Map.of("validTo", cur.validFrom.toString(), "closedBy", cur.id))
            }
        }
        val overlaps = jdbc.overlappingApproved(cur.rateKind, cur.keyCode, cur.validFrom, cur.validTo, cur.id)
        if (overlaps.isNotEmpty()) {
            throw overlap(overlaps)
        }
        jdbc.approveRate(id, by)
        val after = get(id)
        audit.append("CST", AuditLog.Action.APPROVE, "Rate", id, snapshot(cur), snapshot(after))
        return after
    }

    /** EXEC 반려(If-Match, 사유 필수) */
    @Transactional
    fun reject(id: UUID?, expectedVersion: Long, reason: String?): RateRow {
        if (reason == null || reason.jIsBlank()) {
            throw DomainException(CstErrors.INVALID, "반려 사유 필수")
        }
        val cur = lock(id)
        IfMatch.check(expectedVersion, cur.version)
        if ("DRAFT" != cur.status) {
            throw DomainException(CstErrors.RATE_STATE, "승인 대기(DRAFT) 초안만 반려할 수 있습니다 — 현재 " + cur.status)
        }
        jdbc.rejectRate(id, reason, actor.actorIdOrSystem())
        val after = get(id)
        audit.append("CST", AuditLog.Action.UPDATE, "Rate", id, snapshot(cur), snapshot(after))
        return after
    }

    /** ADMIN 적용 종료(If-Match) — APPROVED 행의 valid_to 를 오늘 이후 날짜로 당긴다(소급 종료 금지) */
    @Transactional
    fun retire(id: UUID?, expectedVersion: Long, validTo: LocalDate?): RateRow {
        val cur = lock(id)
        IfMatch.check(expectedVersion, cur.version)
        if ("APPROVED" != cur.status) {
            throw DomainException(CstErrors.RATE_STATE, "승인된 요율만 적용 종료할 수 있습니다 — 현재 " + cur.status)
        }
        val today = LocalDate.now(clock.withZone(SEOUL))
        if (validTo == null || !validTo.isAfter(cur.validFrom!!) || validTo.isBefore(today)) {
            throw DomainException(CstErrors.INVALID,
                "종료일은 적용 시작일(" + cur.validFrom + ") 이후이면서 오늘(" + today + ") 이후여야 합니다(소급 종료 금지)")
        }
        if (cur.validTo != null && !validTo.isBefore(cur.validTo)) {
            throw DomainException(CstErrors.INVALID, "종료일은 현재 종료일(" + cur.validTo + ")보다 앞이어야 합니다")
        }
        jdbc.retireRate(id, validTo, actor.actorIdOrSystem())
        val after = get(id)
        audit.append("CST", AuditLog.Action.UPDATE, "Rate", id, snapshot(cur), snapshot(after))
        return after
    }

    fun get(id: UUID?): RateRow = jdbc.findRate(id).orElseGet { notFound(id) }

    // ------------------------------------------------------------------ 내부

    private fun lock(id: UUID?): RateRow = jdbc.lockRate(id).orElseGet { notFound(id) }

    /**
     * CST-02 소급 금지 — 적용 구간 [validFrom, validTo) 에 마감(CLOSED) 회계기간이 들어 있으면서
     * ① 시작일의 월 자체가 마감이거나 ② 그 구간에 이미 승인된 같은 (종류, 키) 요율이 있어(=기존 단가를 바꾼다) 마감 기간의
     * 단가가 달라지면 409 CST-409-008. 처음 등록하는 키(승인 행 없음)는 시작 월이 열려 있으면 과거 시작일도 허용한다
     * (그 키로 전기된 원장이 없으므로 마감 기간 금액이 바뀌지 않음).
     */
    private fun requireOpenPeriods(kind: String?, key: String?, from: LocalDate, to: LocalDate?, self: UUID?) {
        val ym = DateTimeFormatter.ofPattern("yyyyMM")
        val closed = jdbc.closedPeriods(from.format(ym), to?.minusDays(1)?.format(ym))
        if (closed.isEmpty()) {
            return
        }
        val startClosed = closed.contains(from.format(ym))
        if (startClosed || jdbc.overlappingApproved(kind, key, from, to, self).isNotEmpty()) {
            throw DomainException(CstErrors.RATE_PERIOD_CLOSED,
                "적용 시작일(" + from + ")이 마감된 회계기간(" + closed.joinToString(", ") + ")의 단가를 바꿉니다 — " +
                    "열린 기간부터 적용하거나 회계기간 재오픈(SYSADMIN) 후 등록하세요")
                .with("closedPeriods", closed)
        }
    }

    /** 직전 무기한 APPROVED 행보다 늦게 시작해야 자동 마감할 수 있다 — 등록 · 수정 때 미리 알려 준다 */
    private fun precheckPredecessor(kind: String?, key: String?, from: LocalDate) {
        jdbc.lockOpenEndedRate(kind, key).ifPresent { prev ->
            if (!from.isAfter(prev.validFrom!!)) {
                throw DomainException(CstErrors.INVALID,
                    "신규 적용일은 직전 요율 시작일(" + prev.validFrom + ") 이후여야 합니다")
            }
        }
    }

    companion object {
        @JvmField
        val KINDS: Set<String> = java.util.Set.of("STD_LABOR", "OVERHEAD_PCT", "TECHFEE_PCT", "EQUIP_DAILY")
        private val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")

        private fun notFound(id: UUID?): Nothing = throw DomainException(CstErrors.NOT_FOUND, "요율 없음: $id")

        private fun validate(value: BigDecimal?, from: LocalDate?, to: LocalDate?, sourceRef: String?) {
            if (value == null || value.signum() < 0) {
                throw DomainException(CstErrors.INVALID, "value >= 0")
            }
            if (from == null) {
                throw DomainException(CstErrors.INVALID, "validFrom 필수")
            }
            if (to != null && !to.isAfter(from)) {
                throw DomainException(CstErrors.INVALID, "validTo 는 validFrom 이후여야 합니다")
            }
            if (sourceRef == null || sourceRef.jIsBlank()) {
                throw DomainException(CstErrors.INVALID, "근거(sourceRef) 필수 - ADMIN 확인 값만 등록")
            }
        }

        private fun overlap(overlaps: List<RateRow>): DomainException {
            val o = overlaps[0]
            return DomainException(CstErrors.RATE_OVERLAP, "적용 기간이 승인된 요율과 겹칩니다: " + o.validFrom + " ~ " +
                (o.validTo ?: "무기한") + " (" + o.value + ")")
                .with("overlaps", overlaps.stream().map { it.id }.map { it!!.toString() }.toList())
        }

        private fun snapshot(r: RateRow): Map<String, Any?> {
            val m = LinkedHashMap<String, Any?>()
            m["rateKind"] = r.rateKind
            m["keyCode"] = r.keyCode
            m["value"] = r.value
            m["validFrom"] = Objects.toString(r.validFrom)
            m["validTo"] = Objects.toString(r.validTo, null)
            m["sourceRef"] = r.sourceRef
            m["status"] = r.status
            m["version"] = r.version
            return m
        }
    }
}
