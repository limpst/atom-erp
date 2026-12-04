package com.atomeng.erp.support

import java.sql.Date
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID
import org.springframework.jdbc.core.JdbcTemplate

/**
 * 시험 도우미(묶음 V) — 월 마감 환율 관문(CST-409-041) 준비.
 *
 * 통합 시험은 내장 PostgreSQL 하나를 시험 JVM 전체가 함께 쓴다. 그래서 다른 시험 클래스가 만든 외화 계약 프로젝트
 * (CstFxIntegrationTest USD 2031 · CstFxRevaluationIntegrationTest EUR 2032 · CrossModuleScenarioTest SGD 2033 …)도
 * 뒤 달 마감의 평가 대상이 된다. 실행 순서에 따라 마감이 409 로 막히지 않도록, 마감하는 시험은 이 도우미로
 * "그 달 말일 기준 평가 대상인데 유효 환율(말일 전 7일 안)이 없는 통화" 에 마지막 환율 값을 말일 날짜로 복사해 넣는다.
 * 환율 값은 바꾸지 않으므로(같은 값) 다른 시험의 환산 결과는 달라지지 않는다. 모두 합성 값.
 */
object FxCloseRates {

    /** @return 복사해 넣은 통화 목록 */
    @JvmStatic
    fun topUp(jdbc: JdbcTemplate, ym: String, enteredBy: UUID, maxAgeDays: Long = 7): List<String> {
        val last = YearMonth.of(ym.substring(0, 4).toInt(), ym.substring(4).toInt()).atEndOfMonth()
        val currencies = jdbc.queryForList("""
                SELECT DISTINCT br.contract_currency::text AS cur
                  FROM core.project p
                  JOIN LATERAL (SELECT r.* FROM cst.budget_revision r
                                 WHERE r.project_id = p.id AND r.status IN ('APPROVED','CLOSED') AND r.deleted_at IS NULL
                                 ORDER BY r.rev_no DESC LIMIT 1) br ON true
                 WHERE p.deleted_at IS NULL AND br.contract_currency <> 'KRW' AND br.contract_fx_date <= ?""".trimIndent(),
            String::class.java, Date.valueOf(last))
        val added = ArrayList<String>()
        for (cur in currencies.map { it.trim() }) {
            val latest = jdbc.queryForList("""
                    SELECT rate_date, krw_per_unit FROM cst.fx_rate WHERE currency = ? AND rate_date <= ?
                     ORDER BY rate_date DESC, entered_at DESC, id DESC LIMIT 1""".trimIndent(), cur, Date.valueOf(last))
                .firstOrNull() ?: continue
            val rateDate = (latest["rate_date"] as Date).toLocalDate()
            if (!rateDate.isBefore(last.minusDays(maxAgeDays))) {
                continue
            }
            jdbc.update("INSERT INTO cst.fx_rate(id, currency, rate_date, krw_per_unit, source, entered_by) VALUES (?, ?, ?, ?, ?, ?)",
                UUID.randomUUID(), cur, Date.valueOf(last), latest["krw_per_unit"],
                "합성 · 시험 마감용 복사(" + rateDate + " 값)", enteredBy)
            added.add(cur)
        }
        return added
    }

    /** 마감 체크리스트(HRQ 마감 수신 · 인·일 대사 MATCHED)를 합성으로 채운다 */
    @JvmStatic
    fun prepareChecklist(jdbc: JdbcTemplate, ym: String) {
        jdbc.queryForObject("SELECT cst.ensure_ledger_partition(?)::text", String::class.java, ym)
        jdbc.update("UPDATE cst.accounting_period SET hrq_closed_at = now() WHERE period_ym = ?", ym)
        jdbc.update("INSERT INTO cst.manday_reconciliation(id, period_ym, source_event_id, source_hash, hrq_total_mandays, " +
            "cst_total_mandays, diff_mandays, status, detail) VALUES (gen_random_uuid(), ?, gen_random_uuid(), ?, 0, 0, 0, " +
            "'MATCHED', '{}'::jsonb)", ym, UUID.randomUUID().toString().replace("-", "").repeat(2))
    }

    /** 다른 시험(요율 소급 검사 CST-02)이 미래 마감 월에 막히지 않게 다시 연다 */
    @JvmStatic
    fun reopen(jdbc: JdbcTemplate, ym: String) {
        jdbc.update("UPDATE cst.accounting_period SET status = 'REOPENED', reopen_reason = '시험 정리(합성)' " +
            "WHERE period_ym = ? AND status = 'CLOSED'", ym)
    }

    @JvmStatic
    fun lastDay(ym: String): LocalDate = YearMonth.of(ym.substring(0, 4).toInt(), ym.substring(4).toInt()).atEndOfMonth()
}
