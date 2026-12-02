package com.atomeng.erp.fcd.application

import com.atomeng.common.core.UuidV7
import com.atomeng.common.core.error.DomainException
import com.atomeng.common.core.text.isBlankJava
import com.atomeng.erp.fcd.domain.review.ReviewBudgetPolicy
import com.atomeng.erp.fcd.domain.review.ReviewBudgetPolicy.Candidate
import java.sql.Timestamp
import java.time.YearMonth
import java.util.UUID
import org.springframework.beans.factory.annotation.Value
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 검토 큐 정책 (프로토타입 라운드 3–5 채택 운영 정책 · README §12 섀도 계획):
 * - MONTHLY_BUDGET(기본): 월 거래 1,000건당 k건(기본 20)을 점수 상위 순으로 케이스화 — 알림량을 예산으로 고정
 * - THRESHOLD: 점수 ≥ 60(BR-FCD-010 소명요청) 전부
 *
 * 이미 케이스가 있는 거래는 건너뛰고, 실행 기록(review_run)을 남긴다.
 *
 * FCD-13(보안 검토 §2): policy 는 enum, kPer1000 · minScore 는 설정 범위 안에서만, 기본값과 다른 값(재정의)은
 * AUDITOR 만 사유와 함께 — 재정의자 · 사유는 review_run 에 남는다. FIN 은 정책 선택(기본값)으로만 실행한다.
 */
@Service
class ReviewQueueService(
    private val jdbc: JdbcTemplate,
    private val cases: CaseService,
    @param:Value("\${atom.fcd.review.k-per-1000:20}") private val defaultK: Double,
    @param:Value("\${atom.fcd.review.min-score:30}") private val defaultMin: Int,
    @param:Value("\${atom.fcd.review.k-per-1000-min:5}") private val kMin: Double,
    @param:Value("\${atom.fcd.review.k-per-1000-max:100}") private val kMax: Double,
    @param:Value("\${atom.fcd.review.min-score-min:20}") private val minScoreMin: Int,
    @param:Value("\${atom.fcd.review.min-score-max:60}") private val minScoreMax: Int,
) {

    /** 검토 큐 정책(enum) — 임의 문자열은 422 */
    enum class ReviewPolicy { MONTHLY_BUDGET, THRESHOLD }

    @Transactional
    fun run(
        ym: YearMonth, policy: String?, kPer1000: Double?, minScore: Int?, reason: String?, actor: UUID?,
        roles: Set<String>,
    ): Map<String, Any?> {
        val pol = policyOf(policy)
        val p = pol.name
        val baseMin = if (pol == ReviewPolicy.THRESHOLD) THRESHOLD_MIN else defaultMin
        val k: Double = kPer1000 ?: defaultK
        val min: Int = minScore ?: baseMin
        if (k.isNaN() || k < kMin || k > kMax) {
            throw DomainException(FcdErrors.REVIEW_PARAM_RANGE, "kPer1000 는 " + kMin + "~" + kMax + " 범위")
        }
        if (min < minScoreMin || min > minScoreMax) {
            throw DomainException(FcdErrors.REVIEW_PARAM_RANGE, "minScore 는 " + minScoreMin + "~" + minScoreMax + " 범위")
        }
        val override = java.lang.Double.compare(k, defaultK) != 0 || min != baseMin
        var overrideReason: String? = null
        if (override) {
            if (!roles.contains("AUDITOR")) {
                throw DomainException(
                    FcdErrors.REVIEW_OVERRIDE_FORBIDDEN,
                    "FCD-13: 검토 파라미터(kPer1000 · minScore) 재정의는 AUDITOR 만 할 수 있습니다",
                )
            }
            if (reason == null || reason.isBlankJava()) {
                throw DomainException(FcdErrors.REVIEW_PARAM_RANGE, "FCD-13: 파라미터 재정의 사유(reason) 필수")
            }
            overrideReason = reason
        }
        val month: List<Candidate> = jdbc.query(
            """
            SELECT id, coalesce(risk_score, 0) AS s, seq FROM fcd.txn
             WHERE removed_at IS NULL AND approved_at >= ? AND approved_at < ? ORDER BY approved_at, seq
            """.trimIndent(),
            RowMapper { rs, _ -> Candidate(rs.getObject(1, UUID::class.java).toString(), rs.getInt(2), rs.getLong(3)) },
            Timestamp.valueOf(ym.atDay(1).atStartOfDay()), Timestamp.valueOf(ym.plusMonths(1).atDay(1).atStartOfDay()),
        )
        val selected: List<Candidate> = if (p == "THRESHOLD") {
            month.stream().filter { c -> c.score >= min }
                .sorted { a, b -> Integer.compare(b.score, a.score) }.toList()
        } else {
            ReviewBudgetPolicy.select(month, k, min)
        }
        val opened: List<UUID> = cases.openFor(
            selected.map { c -> UUID.fromString(c.txnId) },
            if (p == "THRESHOLD") null else "월 검토 예산 상위", false,
        )
        jdbc.update(
            """
            INSERT INTO fcd.review_run(id, period_ym, policy, k_per_1000, n_txn, k_selected, min_score, selected, created_by,
                                       override_reason, overridden_by)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?)
            """.trimIndent(),
            UuidV7.next(), ym.toString(), p, k, month.size,
            selected.size, min, "[" + selected.joinToString(",") { c -> "\"" + c.txnId + "\"" } + "]",
            actor, overrideReason, if (override) actor else null,
        )
        val out = mutableMapOf<String, Any?>()
        out["period"] = ym.toString()
        out["policy"] = p
        out["kPer1000"] = k
        out["minScore"] = min
        out["override"] = override
        out["nTxn"] = month.size
        out["budget"] = if (p == "THRESHOLD") null else ReviewBudgetPolicy.budget(month.size, k)
        out["selected"] = selected.map { it.txnId }
        out["casesOpened"] = opened
        return out
    }

    companion object {
        /** THRESHOLD 정책의 기본 임계(BR-FCD-010 소명요청 60) */
        const val THRESHOLD_MIN: Int = 60

        @JvmStatic
        fun policyOf(policy: String?): ReviewPolicy {
            if (policy == null) {
                return ReviewPolicy.MONTHLY_BUDGET
            }
            try {
                return ReviewPolicy.valueOf(policy)
            } catch (e: IllegalArgumentException) {
                throw DomainException(FcdErrors.REVIEW_PARAM_RANGE, "policy: MONTHLY_BUDGET | THRESHOLD")
            }
        }
    }
}
