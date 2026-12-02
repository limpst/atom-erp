package com.atomeng.erp.fcd.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.core.text.stripJava
import com.atomeng.erp.fcd.domain.ingest.FileParser
import com.atomeng.erp.fcd.domain.ingest.PanTools
import com.atomeng.erp.fcd.domain.ingest.PanTools.CardToken
import java.nio.charset.StandardCharsets
import java.sql.Timestamp
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.UUID
import java.util.regex.Pattern
import org.springframework.beans.factory.annotation.Value
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.ResultSetExtractor
import org.springframework.jdbc.core.RowCallbackHandler
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 카드 등록 · 토큰화 · 공용카드 대여 · 명세서 카드 식별 (BR-FCD-001/006, 12-IMPL Step 1).
 * PAN 은 요청 본문으로만 받아 즉시 HMAC 토큰으로 바꾸고 어디에도 남기지 않는다(응답 · 로그 · DB).
 * 키는 `atom.fcd.token-hmac.v1`(운영: Vault secret/fcd/token-hmac/v1) — 기본값은 프로토타입과 같은 개발용 키.
 */
@Service
class CardService(
    private val jdbc: JdbcTemplate,
    private val audit: AuditLog,
    @Value("\${atom.fcd.token-hmac.v1:" + DEV_KEY + "}") key: String?,
    @param:Value("\${atom.fcd.token-key-version:1}") private val keyVersion: Int,
    @Value("\${atom.security.enabled:true}") securityEnabled: Boolean,
    private val clock: Clock,
) {

    // Java record 와 같이 배열 성분은 참조 동등성(record 기본 equals) — data class 경고를 그대로 둔다
    @Suppress("ArrayInDataClass")
    @JvmRecord
    data class RegisterCard(
        val cardCompany: String?, val pan: CharArray?, val cardType: String?, val holderEmployeeId: UUID?, val dept: String?,
        val alias: String?, val limitPerTxn: Long, val limitDaily: Long, val limitMonthly: Long, val validThru: LocalDate?,
    )

    private val key: ByteArray

    init {
        requireUsableKey(key, securityEnabled)
        this.key = key!!.toByteArray(StandardCharsets.UTF_8)
    }

    fun tokenize(pan: CharArray?): CardToken {
        try {
            return PanTools.tokenize(pan!!, key, keyVersion)
        } catch (e: IllegalArgumentException) {
            throw DomainException(FcdErrors.INVALID_PAN, "카드번호(PAN) 형식 · 체크섬 오류")
        }
    }

    @Transactional
    fun register(r: RegisterCard, actor: UUID?): Map<String, Any?> {
        if (!java.util.List.of("PERSONAL_ASSIGNED", "SHARED").contains(r.cardType!!)) {
            throw DomainException(FcdErrors.INVALID, "cardType: PERSONAL_ASSIGNED | SHARED")
        }
        if ((r.cardType == "SHARED") != (r.holderEmployeeId == null)) {
            throw DomainException(FcdErrors.INVALID, "개인카드는 소지자 필수, 공용카드는 소지자 없음")
        }
        val t = tokenize(r.pan)
        val id = UuidV7.next()
        try {
            jdbc.update(
                """
                INSERT INTO fcd.card(id, card_company, card_token, token_key_version, first6, last4, alias, card_type,
                                     holder_employee_id, dept, limit_per_txn, limit_daily, limit_monthly, valid_thru,
                                     created_by, updated_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(),
                id, r.cardCompany, t.token, t.keyVersion, t.first6, t.last4, r.alias, r.cardType,
                r.holderEmployeeId, r.dept, r.limitPerTxn, r.limitDaily, r.limitMonthly, r.validThru,
                actor, actor,
            )
        } catch (e: DataIntegrityViolationException) {
            throw DomainException(FcdErrors.STATE, "이미 등록된 카드(토큰 중복)")
        }
        val view = view(id)
        audit.append("FCD", AuditLog.Action.CREATE, "card", id, null, view)
        return view
    }

    fun view(id: UUID?): Map<String, Any?> {
        val m: MutableMap<String, Any?> = LinkedHashMap(
            jdbc.queryForMap(
                """
                SELECT id, card_company, masked_no, alias, card_type, holder_employee_id, dept, limit_per_txn, limit_daily,
                       limit_monthly, valid_thru, status, closed_on, deactivation_flag, deactivation_reason
                  FROM fcd.card WHERE id = ?
                """.trimIndent(),
                id,
            ),
        )
        return m
    }

    fun list(): List<Map<String, Any?>> =
        jdbc.queryForList(
            """
            SELECT id, card_company, masked_no, alias, card_type, holder_employee_id, dept, limit_per_txn, limit_daily,
                   limit_monthly, status, deactivation_flag, deactivation_reason FROM fcd.card ORDER BY created_at
            """.trimIndent(),
        )

    /**
     * 공용카드 대여. FCD-14: ACTIVE 카드만, SELF(직원 본인 신청)는 시작 ≥ 오늘(서울)만 — 소급(과거 시작)은 FIN 이 등록(=승인)하고,
     * FIN 도 본인에게 소급 배정할 수는 없다(다른 FIN). 소급 배정은 이미 들어온 미배정 거래를 그 사람에게 귀속시키기 때문.
     */
    @Transactional
    fun assign(
        cardId: UUID, employeeId: UUID, start: LocalDateTime, end: LocalDateTime, purpose: String?,
        projectId: UUID?, actor: UUID?, selfScope: Boolean, roles: Set<String>,
    ): UUID {
        val card: Map<String, Any>? = jdbc.query(
            "SELECT card_type, status FROM fcd.card WHERE id = ? FOR UPDATE",
            ResultSetExtractor { rs ->
                if (rs.next()) java.util.Map.of<String, Any>("type", rs.getString(1), "status", rs.getString(2)) else null
            },
            cardId,
        )
        if (card == null) {
            throw DomainException(FcdErrors.NOT_FOUND, "카드 없음: $cardId")
        }
        if (card["type"] != "SHARED") {
            throw DomainException(FcdErrors.INVALID, "공용카드만 대여할 수 있습니다")
        }
        if ("ACTIVE" != card["status"]) {
            throw DomainException(
                FcdErrors.CARD_NOT_ACTIVE,
                "FCD-14: 사용 중(ACTIVE) 카드만 대여할 수 있습니다(현재 " + card["status"] + ")",
            )
        }
        val backdated = start.toLocalDate().isBefore(LocalDate.now(clock.withZone(ZoneId.of("Asia/Seoul"))))
        if (backdated) {
            if (selfScope || !roles.contains("FIN")) {
                throw DomainException(
                    FcdErrors.BACKDATED_ASSIGNMENT,
                    "FCD-14: 과거 시작(소급) 대여는 재무(FIN)가 등록해야 합니다 — 본인 신청은 오늘 이후 시작만",
                )
            }
            if (employeeId == actor) {
                throw DomainException(FcdErrors.FOUR_EYES, "FCD-14: 본인에게 소급 대여는 다른 재무 담당자가 등록해야 합니다")
            }
        }
        val id = UuidV7.next()
        try {
            jdbc.update(
                """
                INSERT INTO fcd.card_assignment(id, card_id, employee_id, period_start, period_end, purpose, project_id,
                                                created_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(),
                id, cardId, employeeId, Timestamp.valueOf(start), Timestamp.valueOf(end), purpose, projectId, actor,
            )
        } catch (e: DataIntegrityViolationException) {
            throw DomainException(FcdErrors.ASSIGNMENT_OVERLAP, "같은 공용카드의 대여 기간이 겹칩니다")
        }
        // 이미 들어온 거래의 실사용자 재결정
        jdbc.query(
            "SELECT id FROM fcd.txn WHERE card_id = ? AND approved_at BETWEEN ? AND ?",
            RowCallbackHandler { rs ->
                jdbc.update(
                    "UPDATE fcd.txn SET employee_id = ?, attribution = 'RESOLVED' WHERE id = ?", employeeId,
                    rs.getObject(1, UUID::class.java),
                )
            },
            cardId, Timestamp.valueOf(start), Timestamp.valueOf(end),
        )
        return id
    }

    /** 명세서 카드 식별: 전체 PAN(드묾) → 토큰, 마스킹 앞6 · 뒤4(+카드사) → 유일하면 확정, 여럿이면 별칭 */
    fun resolver(): FileParser.CardResolver = FileParser.CardResolver { ref, company, alias ->
        val s = ref.stripJava()
        val digits = NON_DIGIT.matcher(s).replaceAll("")
        if (digits.length >= 13 && digits.length <= 19 && !s.contains("*") && PanTools.luhnValid(digits)) {
            val token = PanTools.tokenize(digits.toCharArray(), key, keyVersion).token
            val ids: List<UUID> = jdbc.query("SELECT id FROM fcd.card WHERE card_token = ?", UUID_ROW, token)
            if (ids.isNotEmpty()) {
                return@CardResolver ids[0]
            }
            throw FileParser.CardLookupException("E-CARD-UNKNOWN", "등록되지 않은 카드(토큰 불일치)")
        }
        val m = MASKED.matcher(s)
        if (!m.matches()) {
            if (alias != null) {
                val a: List<UUID> = jdbc.query("SELECT id FROM fcd.card WHERE alias = ?", UUID_ROW, alias)
                if (a.size == 1) {
                    return@CardResolver a[0]
                }
            }
            throw FileParser.CardLookupException("E-CARD-FORMAT", "카드번호 형식 인식 불가: " + PanTools.maskPans(s))
        }
        val first6 = m.group(1) + m.group(2)
        val last4 = m.group(3)
        val ids: List<UUID> = if (company == null) {
            jdbc.query("SELECT id FROM fcd.card WHERE first6 = ? AND last4 = ?", UUID_ROW, first6, last4)
        } else {
            jdbc.query(
                "SELECT id FROM fcd.card WHERE card_company = ? AND first6 = ? AND last4 = ?",
                UUID_ROW, company, first6, last4,
            )
        }
        if (ids.size == 1) {
            return@CardResolver ids[0]
        }
        if (ids.size > 1) {
            if (alias != null) {
                val a: List<UUID> = jdbc.query("SELECT id FROM fcd.card WHERE alias = ?", UUID_ROW, alias)
                if (a.size == 1) {
                    return@CardResolver a[0]
                }
            }
            throw FileParser.CardLookupException(
                "E-CARD-AMBIGUOUS",
                "앞6·뒤4 동일 카드 " + ids.size + "장 — 별칭 컬럼 매핑 필요",
            )
        }
        throw FileParser.CardLookupException("E-CARD-UNKNOWN", "등록되지 않은 카드 " + first6 + "******" + last4)
    }

    companion object {
        /** 소스에 공개된 개발용 키 — 헤더 인증(개발/테스트) 모드에서만 허용 (보안 검토 SEC-003) */
        const val DEV_KEY: String = "dev-only-not-a-secret-v1"

        /** 운영 키 최소 길이(바이트). 앞6 · 뒤4 가 저장되므로 키가 약하면 가운데 자리 전수 대입으로 PAN 복원 가능 */
        const val MIN_KEY_BYTES: Int = 32

        private val MASKED: Pattern = Pattern.compile("^\\s*(\\d{4})[- ]?(\\d{2})[*xX\\- ]+.*?(\\d{4})\\s*$")
        private val NON_DIGIT: Pattern = Pattern.compile("\\D")
        private val UUID_ROW: RowMapper<UUID> = RowMapper { rs, _ -> rs.getObject(1, UUID::class.java) }

        /**
         * 운영 모드(OIDC, atom.security.enabled=true)에서 개발용 기본 키 · 짧은 키로 기동하면 실패시킨다.
         * 기본 키는 소스에 공개되어 있어 DB · 백업 열람자가 card_token + 앞6 · 뒤4 로 PAN 을 복원할 수 있다.
         */
        @JvmStatic
        fun requireUsableKey(key: String?, securityEnabled: Boolean) {
            if (!securityEnabled) {
                return // 개발/테스트 헤더 인증 모드: 합성 데이터만 사용
            }
            if (key == null || DEV_KEY == key || key.toByteArray(StandardCharsets.UTF_8).size < MIN_KEY_BYTES) {
                throw IllegalStateException(
                    "atom.fcd.token-hmac.v1 미설정 또는 개발용/짧은 키(" + MIN_KEY_BYTES +
                        "바이트 미만)입니다 — 운영 모드에서는 Vault secret/fcd/token-hmac/v1 값을 주입해야 합니다",
                )
            }
        }
    }
}
