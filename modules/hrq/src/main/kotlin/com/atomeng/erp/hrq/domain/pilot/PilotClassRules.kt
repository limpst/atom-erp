package com.atomeng.erp.hrq.domain.pilot

import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

/**
 * 드론 조종자 증명 종별 판정 (BR-EQP-007, 규칙 표 hrq.pilot_class_rule — V0071). 순수 도메인 로직.
 *
 * 규칙 행 = (자격 코드, 종 순위 rank: 1 이 가장 높은 종, MTOW 구간 (overKg, maxKg] — maxKg null 은 상한 없음).
 * - MTOW ≤ 가장 낮은 구간의 overKg → 증명 불필요(NOT_REQUIRED).
 * - MTOW 가 속한 구간의 rank 이하(같거나 높은 종)의 유효 자격이 있으면 VALID. 상위 종은 하위 종 기체를 조종할 수 있다고 본다
 *   (규칙 행의 근거 · verified 로 확인 상태를 함께 싣는다).
 * - MTOW null → 가장 높은 종(rank 최소)을 요구한다(보수적).
 * - 어느 구간에도 들지 않음(상한 초과) → OUT_OF_RANGE(이 표의 범위 밖 — 무인항공기 등 다른 제도).
 * 유효 자격 = 승인(VALID · EXPIRING) · 기준일에 취득 후 · 만료 전(만료일 포함). PENDING 은 없는 것으로 본다(BR-HRQ-005).
 */
object PilotClassRules {

    data class Rule(
        val credentialType: String,
        val rank: Int,
        val overKg: BigDecimal,
        val maxKg: BigDecimal?,
        val verified: Boolean,
        val legalReference: String,
    )

    data class Credential(
        val id: UUID,
        val typeCode: String,
        val status: String,
        val acquiredOn: LocalDate,
        val expiresOn: LocalDate?,
    ) {
        fun validOn(d: LocalDate): Boolean =
            ("VALID" == status || "EXPIRING" == status) && !acquiredOn.isAfter(d) && (expiresOn == null || !expiresOn.isBefore(d))
    }

    data class Decision(
        val valid: Boolean,
        val reason: String,
        val requiredType: String?,
        val credentialId: UUID?,
        val ruleVerified: Boolean,
        val detail: String,
    )

    fun decide(rules: List<Rule>, mtowKg: BigDecimal?, on: LocalDate, credentials: List<Credential>): Decision {
        if (rules.isEmpty()) {
            return Decision(false, "NO_RULE", null, null, false, "기준일 $on 에 유효한 조종자 증명 규칙 행이 없음(Fail-closed)")
        }
        val floor = rules.minOf { it.overKg }
        if (mtowKg != null && mtowKg <= floor) {
            val r = rules.first { it.overKg.compareTo(floor) == 0 }
            return Decision(true, "NOT_REQUIRED", null, null, r.verified,
                "MTOW ${kg(mtowKg)}kg ≤ ${kg(floor)}kg — 조종자 증명 불필요 구간" + unverified(r))
        }
        val band: Rule = if (mtowKg == null) {
            rules.minBy { it.rank }
        } else {
            rules.firstOrNull { mtowKg > it.overKg && (it.maxKg == null || mtowKg <= it.maxKg) }
                ?: return Decision(false, "OUT_OF_RANGE", null, null, rules.all { it.verified },
                    "MTOW ${kg(mtowKg)}kg — 조종자 증명 구간 표 범위 밖(다른 제도 확인 필요)")
        }
        val accepted = rules.filter { it.rank <= band.rank }.map { it.credentialType }.toSet()
        val hit = credentials.filter { it.typeCode in accepted && it.validOn(on) }
            .minWithOrNull(compareBy<Credential> { c -> rules.first { it.credentialType == c.typeCode }.rank }.thenBy { it.acquiredOn })
        val what = if (mtowKg == null) "MTOW 미등록 → 최상위 종 요구" else "MTOW ${kg(mtowKg)}kg"
        if (hit != null) {
            return Decision(true, "VALID_CREDENTIAL", band.credentialType, hit.id, band.verified,
                "$what — ${band.credentialType} 이상 필요, 보유 ${hit.typeCode}" +
                    (if (hit.expiresOn == null) "" else "(만료 ${hit.expiresOn})") + unverified(band))
        }
        val pending = credentials.any { it.typeCode in accepted && "PENDING" == it.status }
        return Decision(false, "NO_CREDENTIAL", band.credentialType, null, band.verified,
            "$what — ${band.credentialType} 이상 유효 자격 없음" +
                (if (pending) "(승인 대기 PENDING 은 없는 것으로 봄, BR-HRQ-005)" else "") + unverified(band))
    }

    private fun unverified(r: Rule): String = if (r.verified) "" else " ⚠️ 규칙 법령 대조 전"

    private fun kg(v: BigDecimal): String = v.stripTrailingZeros().toPlainString()
}
