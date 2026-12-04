package com.atomeng.erp.cst.application

import com.atomeng.common.audit.AuditLog
import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.actor.CurrentActor
import com.atomeng.common.core.error.DomainException
import com.atomeng.erp.cst.domain.fx.CurrencyRules
import com.atomeng.common.core.text.isBlankJava
import com.atomeng.common.core.text.trimJava
import java.math.BigDecimal
import java.sql.Date
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Currency
import java.util.UUID
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 환율 (Notion 설계 아이디어 H, 2026-12-03, V0067 cst.fx_rate). 외부 환율 API 는 부르지 않는다 — 사람이 일자 · 출처와 함께
 * 수동으로 넣는다. 행은 append-only(DB 트리거 CST-409-040), 잘못 넣은 값은 같은 통화 · 일자로 새 행(supersedes)을 넣어 정정한다.
 *
 * 적용 규칙(effective): 기준일 이전(같은 날 포함) 가장 늦은 rate_date, 같은 날이면 가장 늦게 입력한 행. 며칠 전 값인지 staleDays 로 알린다.
 */
@Service
class FxService(
    private val jdbc: JdbcTemplate,
    private val audit: AuditLog,
    private val actor: CurrentActor,
) {

    /** 적용 환율 1건 — KRW 는 rate 1(행 없음) */
    @JvmRecord
    data class Rate(val id: UUID?, val currency: String, val rateDate: LocalDate?, val krwPerUnit: BigDecimal,
                    val source: String?, val asOf: LocalDate?, val staleDays: Long)

    fun currencies(): List<Map<String, Any?>> = CurrencyRules.SUPPORTED.map { c ->
        linkedMapOf<String, Any?>("code" to c, "minorDigits" to CurrencyRules.minorDigits(c),
            "name" to Currency.getInstance(c).getDisplayName(java.util.Locale.ENGLISH), "base" to (c == CurrencyRules.KRW))
    }

    @Transactional
    fun register(currency: String?, rateDate: LocalDate?, krwPerUnit: BigDecimal?, source: String?, note: String?,
                 supersedes: UUID?): Map<String, Any?> {
        val cur = currency(currency)
        if (cur == CurrencyRules.KRW) {
            throw DomainException(FX_INVALID, "KRW 는 기준 통화라 환율을 넣지 않습니다")
        }
        if (rateDate == null) {
            throw DomainException(FX_INVALID, "환율 일자가 없습니다")
        }
        if (source == null || source.isBlankJava()) {
            throw DomainException(FX_INVALID, "환율 출처가 없습니다(예: 수동 · 은행 고시표 일자)")
        }
        val rate = guard { CurrencyRules.normalizeRate(krwPerUnit) }
        if (supersedes != null) {
            val prev = jdbc.queryForList("SELECT currency, rate_date FROM cst.fx_rate WHERE id = ?", supersedes)
            if (prev.isEmpty() || prev[0]["currency"] != cur || (prev[0]["rate_date"] as Date).toLocalDate() != rateDate) {
                throw DomainException(FX_INVALID, "정정 대상은 같은 통화 · 같은 일자의 환율 행이어야 합니다: $supersedes")
            }
        }
        val id = UuidV7.next()
        val by = actor.actorIdOrSystem()
        jdbc.update("""
                INSERT INTO cst.fx_rate(id, currency, rate_date, krw_per_unit, source, supersedes, note, entered_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)""".trimIndent(), id, cur, Date.valueOf(rateDate), rate, source.trimJava(),
            supersedes, note, by)
        audit.append("CST", AuditLog.Action.CREATE, "fx_rate", id, null,
            java.util.Map.of("currency", cur, "rateDate", rateDate.toString(), "krwPerUnit", rate.toPlainString(),
                "source", source.trimJava(), "supersedes", supersedes?.toString() ?: ""))
        return view(jdbc.queryForMap("SELECT * FROM cst.fx_rate WHERE id = ?", id))
    }

    @Transactional(readOnly = true)
    fun list(currency: String?, from: LocalDate?, to: LocalDate?): List<Map<String, Any?>> {
        val cur = if (currency == null || currency.isEmpty()) null else currency(currency)
        return jdbc.queryForList("""
                SELECT f.*, EXISTS (SELECT 1 FROM cst.fx_rate n WHERE n.supersedes = f.id) AS superseded
                  FROM cst.fx_rate f
                 WHERE (?::text IS NULL OR f.currency = ?) AND (?::date IS NULL OR f.rate_date >= ?)
                   AND (?::date IS NULL OR f.rate_date <= ?)
                 ORDER BY f.currency, f.rate_date DESC, f.entered_at DESC LIMIT 500""".trimIndent(),
            cur, cur, d(from), d(from), d(to), d(to)).map { r ->
            val v = view(r)
            v["superseded"] = r["superseded"]
            v
        }
    }

    /** 기준일 적용 환율 — 없으면 404 CST-404-040 */
    @Transactional(readOnly = true)
    fun effective(currency: String?, asOf: LocalDate): Rate {
        val cur = currency(currency)
        return find(cur, asOf)
            ?: throw DomainException(FX_NOT_FOUND, "$asOf 이전에 입력한 $cur 환율이 없습니다 — 환율을 먼저 넣으세요")
                .with("currency", cur).with("asOf", asOf.toString())
    }

    /**
     * 기준일 적용 환율, 없으면 null. 트랜잭션 annotation 을 두지 않는다 — 호출자 트랜잭션 안에서 "없음" 을 예외 없이 처리하려고
     * (예외가 프록시를 지나면 바깥 트랜잭션이 rollback-only 가 된다).
     */
    fun find(currency: String, asOf: LocalDate): Rate? {
        if (currency == CurrencyRules.KRW) {
            return Rate(null, currency, asOf, BigDecimal.ONE.setScale(CurrencyRules.RATE_SCALE), "KRW 기준 통화", asOf, 0)
        }
        val rows = jdbc.queryForList("""
                SELECT id, rate_date, krw_per_unit, source FROM cst.fx_rate
                 WHERE currency = ? AND rate_date <= ?
                 ORDER BY rate_date DESC, entered_at DESC, id DESC LIMIT 1""".trimIndent(), currency, Date.valueOf(asOf))
        if (rows.isEmpty()) {
            return null
        }
        val r = rows[0]
        val rd = (r["rate_date"] as Date).toLocalDate()
        return Rate(r["id"] as UUID, currency, rd, r["krw_per_unit"] as BigDecimal, r["source"] as String?, asOf,
            ChronoUnit.DAYS.between(rd, asOf))
    }

    companion object {
        /** 환율 행 · 외화 원장 근거 append-only (DB 트리거) */
        const val FX_APPEND_ONLY: String = "CST-409-040"

        /** 기준일 이전 환율 없음 */
        const val FX_NOT_FOUND: String = "CST-404-040"

        /** 통화 코드 · 소수 자릿수 · 환율 값 오류 */
        const val FX_INVALID: String = "CST-422-040"

        @JvmStatic
        fun currency(code: String?): String = guard { CurrencyRules.requireCurrency(code) }

        /** 도메인 규칙 위반(IllegalArgumentException) → 422 CST-422-040 */
        @JvmStatic
        fun <T> guard(f: () -> T): T =
            try {
                f()
            } catch (e: IllegalArgumentException) {
                throw DomainException(FX_INVALID, e.message ?: "통화 · 금액 오류")
            }

        @JvmStatic
        fun rateView(r: Rate): Map<String, Any?> = linkedMapOf("id" to r.id, "currency" to r.currency,
            "rateDate" to r.rateDate, "krwPerUnit" to r.krwPerUnit, "source" to r.source, "asOf" to r.asOf,
            "staleDays" to r.staleDays)

        private fun view(r: Map<String, Any?>): LinkedHashMap<String, Any?> {
            val v = LinkedHashMap<String, Any?>()
            v["id"] = r["id"]
            v["currency"] = r["currency"]
            v["rateDate"] = (r["rate_date"] as Date).toLocalDate()
            v["krwPerUnit"] = r["krw_per_unit"]
            v["source"] = r["source"]
            v["entryMethod"] = r["entry_method"]
            v["supersedes"] = r["supersedes"]
            v["note"] = r["note"]
            v["enteredBy"] = r["entered_by"]
            v["enteredAt"] = r["entered_at"]
            return v
        }

        private fun d(x: LocalDate?): Date? = if (x == null) null else Date.valueOf(x)
    }
}
