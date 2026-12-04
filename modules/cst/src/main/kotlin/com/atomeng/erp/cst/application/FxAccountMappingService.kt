package com.atomeng.erp.cst.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.core.text.isBlankJava
import com.atomeng.common.core.text.trimJava
import java.sql.Date
import java.time.LocalDate
import java.util.UUID
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.jdbc.core.JdbcTemplate

/**
 * 외화환산손익(FX_REVAL) → 더존 계정과목 매핑 (V0081, 묶음 V 2026-12-04).
 *
 * - 값(계정 코드 · 이름)은 회계 담당이 넣는다. 시드 없음. 등록(FIN · ADMIN) → 승인(EXEC, 등록자 ≠ 승인자) 하면 verified = true.
 * - 적용 규칙: 회사 · 계정 역할 · 미실현이 같고 시행일 ≤ 기준일인 **승인된** 행 중 시행일이 가장 늦은 행.
 * - 계정 역할(account_role, V0088 — 옛 칸 이름 gain_loss): GAIN 외화환산이익 · LOSS 외화환산손실 · COUNTER_ASSET 상대 계정
 *   (평가 대상 외화 자산 — 외화 계약자산 · 채권). 상대 계정도 이익 · 손실과 같은 등록 · 4-eyes 승인 · 불변 규칙을 따른다(묶음 AA 2026-12-04).
 *   API 요청은 `accountRole`, 옛 `gainLoss` 도 받는다(같은 뜻). 응답의 `gainLoss` 는 GAIN · LOSS 행에만 채운다(호환).
 * - 잘못 넣은 행은 고치지 않는다. 반려 뒤 새 행을 넣는다(DB 트리거 CST-409-081).
 * - 회사 코드 기본값은 `atom.cst.douzone.company-code`(합성 기본 ATOM, ⚠️ 실제 더존 회사 코드 확인 필요).
 */
@Service
class FxAccountMappingService(
    private val jdbc: JdbcTemplate,
    private val audit: AuditLog,
    private val actor: CurrentActor,
    @Value("\${atom.cst.douzone.company-code:ATOM}") private val defaultCompanyCode: String,
) {

    /** 적용 매핑 1건(전표 행 만들 때 쓴다) */
    @JvmRecord
    data class Mapping(val id: UUID, val companyCode: String, val effectiveFrom: LocalDate, val accountRole: String,
                       val fxKind: String, val accountCode: String, val accountName: String)

    fun companyCode(): String = defaultCompanyCode

    @Transactional
    fun register(companyCode: String?, effectiveFrom: LocalDate?, accountRole: String?, accountCode: String?,
                 accountName: String?, source: String?, note: String?): Map<String, Any?> {
        val company = if (companyCode == null || companyCode.isBlankJava()) defaultCompanyCode else companyCode.trimJava()
        if (!COMPANY.matches(company)) {
            throw DomainException(CstErrors.INVALID, "회사 코드 형식 오류(영문 · 숫자 · _ · - 20자 이내): $company")
        }
        if (effectiveFrom == null) {
            throw DomainException(CstErrors.INVALID, "시행일이 없습니다")
        }
        val gl = accountRole(accountRole)
        val code = accountCode?.trimJava() ?: ""
        if (!ACCOUNT.matches(code)) {
            throw DomainException(CstErrors.INVALID, "계정 코드 형식 오류(영문 · 숫자 · - 20자 이내): $code")
        }
        if (accountName == null || accountName.isBlankJava()) {
            throw DomainException(CstErrors.INVALID, "계정명이 없습니다")
        }
        val dup = jdbc.queryForList("""
                SELECT id FROM cst.fx_account_mapping
                 WHERE company_code = ? AND account_role = ? AND fx_kind = ? AND effective_from = ? AND status <> 'REJECTED'""".trimIndent(),
            company, gl, KIND_UNREALIZED, Date.valueOf(effectiveFrom))
        if (dup.isNotEmpty()) {
            throw DomainException(CstErrors.FX_ACCOUNT_STATE,
                "같은 회사 · ${label(gl)} · 시행일($effectiveFrom) 매핑이 이미 있습니다 — 틀렸으면 반려 뒤 다시 넣으세요")
                .with("existingId", dup[0]["id"].toString())
        }
        val id = UuidV7.next()
        jdbc.update("""
                INSERT INTO cst.fx_account_mapping(id, company_code, effective_from, account_role, fx_kind, account_code, account_name,
                       source, note, registered_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""".trimIndent(), id, company, Date.valueOf(effectiveFrom), gl,
            KIND_UNREALIZED, code, accountName.trimJava(), source?.trimJava(), note, actor.actorIdOrSystem())
        audit.append("CST", AuditLog.Action.CREATE, "fx_account_mapping", id, null,
            java.util.Map.of("companyCode", company, "effectiveFrom", effectiveFrom.toString(), "accountRole", gl,
                "accountCode", code, "accountName", accountName.trimJava()))
        return view(row(id)!!)
    }

    /** 승인(EXEC) — 등록자 ≠ 승인자. 승인하면 verified = true */
    @Transactional
    fun approve(id: UUID): Map<String, Any?> = decide(id, "APPROVED", null)

    /** 반려(EXEC) — 사유 필수. 반려한 행은 전표에 쓰지 않고, 같은 키로 새 행을 넣을 수 있다 */
    @Transactional
    fun reject(id: UUID, reason: String?): Map<String, Any?> {
        if (reason == null || reason.isBlankJava()) {
            throw DomainException(CstErrors.INVALID, "반려 사유가 없습니다")
        }
        return decide(id, "REJECTED", reason.trimJava())
    }

    private fun decide(id: UUID, status: String, reason: String?): Map<String, Any?> {
        val r = jdbc.queryForList("SELECT * FROM cst.fx_account_mapping WHERE id = ? FOR UPDATE", id).firstOrNull()
            ?: throw DomainException(CstErrors.NOT_FOUND, "환산손익 계정 매핑 없음: $id")
        if (r["status"] != "PENDING") {
            throw DomainException(CstErrors.FX_ACCOUNT_STATE, "승인 대기 상태가 아닙니다(${r["status"]})")
        }
        val by = actor.actorIdOrSystem()
        if (by == r["registered_by"]) {
            throw DomainException(CstErrors.FX_ACCOUNT_SAME_APPROVER, "등록한 사람은 승인 · 반려할 수 없습니다(4-eyes)")
        }
        jdbc.update("""
                UPDATE cst.fx_account_mapping SET status = ?, verified = ?, approver_id = ?, decided_at = clock_timestamp(),
                       reject_reason = ? WHERE id = ?""".trimIndent(), status, status == "APPROVED", by, reason, id)
        audit.append("CST", AuditLog.Action.APPROVE, "fx_account_mapping", id, java.util.Map.of("status", "PENDING"),
            java.util.Map.of("status", status, "reason", reason ?: ""))
        return view(row(id)!!)
    }

    @Transactional(readOnly = true)
    fun list(companyCode: String?, status: String?): List<Map<String, Any?>> {
        val company = if (companyCode == null || companyCode.isEmpty()) null else companyCode
        val st = if (status == null || status.isEmpty()) null else status
        return jdbc.queryForList("""
                SELECT * FROM cst.fx_account_mapping
                 WHERE (?::text IS NULL OR company_code = ?) AND (?::text IS NULL OR status = ?)
                 ORDER BY company_code, account_role, effective_from DESC, registered_at DESC LIMIT 500""".trimIndent(),
            company, company, st, st).map { view(it) }
    }

    /** 기준일 적용 매핑(이익 · 손실 · 상대 계정 세 칸) — 화면 확인용. 없으면 null 칸 */
    @Transactional(readOnly = true)
    fun effective(companyCode: String?, asOf: LocalDate): Map<String, Any?> {
        val company = if (companyCode == null || companyCode.isEmpty()) defaultCompanyCode else companyCode
        val v = LinkedHashMap<String, Any?>()
        v["companyCode"] = company
        v["asOf"] = asOf
        v["gain"] = find(company, GAIN, asOf)?.let { mappingView(it) }
        v["loss"] = find(company, LOSS, asOf)?.let { mappingView(it) }
        v["counterAsset"] = find(company, COUNTER_ASSET, asOf)?.let { mappingView(it) }
        return v
    }

    /**
     * 기준일 적용 승인 매핑, 없으면 null. 트랜잭션 annotation 을 두지 않는다 — 전표 어댑터가 평가 · 월 마감 트랜잭션 안에서
     * "없음" 을 예외로 바꿔 잡는다(예외가 트랜잭션 프록시를 지나면 바깥 트랜잭션이 rollback-only 가 된다, FxService.find 와 같은 이유).
     */
    fun find(companyCode: String, accountRole: String, asOf: LocalDate): Mapping? =
        jdbc.queryForList("""
                SELECT id, company_code, effective_from, account_role, fx_kind, account_code, account_name
                  FROM cst.fx_account_mapping
                 WHERE company_code = ? AND account_role = ? AND fx_kind = ? AND status = 'APPROVED' AND effective_from <= ?
                 ORDER BY effective_from DESC, decided_at DESC LIMIT 1""".trimIndent(),
            companyCode, accountRole, KIND_UNREALIZED, Date.valueOf(asOf)).firstOrNull()?.let { r ->
            Mapping(r["id"] as UUID, r["company_code"] as String, (r["effective_from"] as Date).toLocalDate(),
                r["account_role"] as String, r["fx_kind"] as String, r["account_code"] as String, r["account_name"] as String)
        }

    private fun row(id: UUID): Map<String, Any?>? =
        jdbc.queryForList("SELECT * FROM cst.fx_account_mapping WHERE id = ?", id).firstOrNull()

    companion object {
        const val GAIN: String = "GAIN"
        const val LOSS: String = "LOSS"

        /** 상대 계정 — 평가 대상 외화 자산(외화 계약자산 · 채권). 이익이면 차변 · 손실이면 대변(V0088) */
        const val COUNTER_ASSET: String = "COUNTER_ASSET"
        const val KIND_UNREALIZED: String = "UNREALIZED"
        private val COMPANY = Regex("[A-Za-z0-9_-]{1,20}")
        private val ACCOUNT = Regex("[0-9A-Za-z-]{1,20}")

        @JvmStatic
        fun accountRole(v: String?): String = when (v?.trimJava()) {
            GAIN -> GAIN
            LOSS -> LOSS
            COUNTER_ASSET -> COUNTER_ASSET
            else -> throw DomainException(CstErrors.INVALID, "계정 역할은 GAIN · LOSS · COUNTER_ASSET 중 하나: $v")
        }

        @JvmStatic
        fun label(accountRole: String): String = when (accountRole) {
            GAIN -> "외화환산이익"
            LOSS -> "외화환산손실"
            else -> "상대 계정(외화 계약자산 · 채권)"
        }

        /** 옛 응답 칸 `gainLoss` — 이익 · 손실 행만 값, 상대 계정 행은 null */
        private fun legacyGainLoss(role: Any?): Any? = if (role == GAIN || role == LOSS) role else null

        @JvmStatic
        fun mappingView(m: Mapping): Map<String, Any?> = linkedMapOf("id" to m.id, "companyCode" to m.companyCode,
            "effectiveFrom" to m.effectiveFrom, "accountRole" to m.accountRole, "gainLoss" to legacyGainLoss(m.accountRole),
            "fxKind" to m.fxKind, "accountCode" to m.accountCode,
            "accountName" to m.accountName)

        private fun view(r: Map<String, Any?>): Map<String, Any?> {
            val v = LinkedHashMap<String, Any?>()
            v["id"] = r["id"]
            v["companyCode"] = r["company_code"]
            v["effectiveFrom"] = (r["effective_from"] as Date?)?.toLocalDate()
            v["accountRole"] = r["account_role"]
            v["gainLoss"] = legacyGainLoss(r["account_role"])
            v["fxKind"] = r["fx_kind"]
            v["accountCode"] = r["account_code"]
            v["accountName"] = r["account_name"]
            v["source"] = r["source"]
            v["note"] = r["note"]
            v["status"] = r["status"]
            v["verified"] = r["verified"]
            v["registeredBy"] = r["registered_by"]
            v["registeredAt"] = r["registered_at"]
            v["approverId"] = r["approver_id"]
            v["decidedAt"] = r["decided_at"]
            v["rejectReason"] = r["reject_reason"]
            return v
        }
    }
}
