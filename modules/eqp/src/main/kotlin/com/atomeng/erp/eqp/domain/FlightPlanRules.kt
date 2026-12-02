package com.atomeng.erp.eqp.domain

import java.math.BigDecimal
import java.time.Instant

/**
 * 드론 비행계획 상태 기계 · 사전 검사 판정 (Notion 설계 아이디어 G, V0064) — 순수 도메인(I/O 없음).
 *
 * 상태: DRAFT → SUBMITTED → APPROVED → COMPLETED, SUBMITTED → REJECTED → SUBMITTED(다시 제출),
 * DRAFT · SUBMITTED · APPROVED · REJECTED → CANCELLED. COMPLETED · CANCELLED 는 끝.
 * 검사는 [Check] 목록으로 돌려주고, BLOCK 수준이 하나라도 실패면 제출 · 승인을 막는다(WARN 은 표시만).
 */
class FlightPlanRules private constructor() {

    enum class Status { DRAFT, SUBMITTED, APPROVED, REJECTED, COMPLETED, CANCELLED }

    enum class Action { SUBMIT, APPROVE, REJECT, CANCEL, RECORD_FLIGHT, ENTER_AUTHORITY }

    enum class Level { BLOCK, WARN }

    /** 검사 1건 — code 는 화면 · 시험이 쓰는 고정 이름 */
    @JvmRecord
    data class Check(val code: String, val level: Level, val ok: Boolean, val detail: String)

    /** 검사 입력(서비스가 DB · 포트에서 모아 넘긴다). null = 정보 없음 */
    @JvmRecord
    data class Inputs(
        val plannedFrom: Instant,
        val plannedTo: Instant,
        val maxAltM: BigDecimal,
        val altitudeLimitM: BigDecimal,
        /** 조종자 자격 조회 결과: VALID · INVALID · UNAVAILABLE(조회 장애 = Fail-closed) */
        val pilotStatus: String,
        val pilotDetail: String?,
        /** 보험 만료일이 비행 마지막 날(KST) 이상인가. null = 보험 미등록 */
        val insuranceCovers: Boolean?,
        val insuranceDetail: String,
        /** 기체 검교정(유효성 판정 단일 진입점) — 시작일 · 종료일 모두 유효 */
        val calibrationValid: Boolean,
        val calibrationDetail: String,
        /** 관할 기관 승인: 입력됨 · 기간 */
        val authorityNo: String?,
        val authorityFrom: Instant?,
        val authorityTo: Instant?,
        /** 연결한 예약(없으면 null): 같은 장비 · 프로젝트 · 확정 상태 · 기간 포함 */
        val reservationLinked: Boolean,
        val reservationOk: Boolean,
        val reservationDetail: String?,
        /** 이 프로젝트로 반출 중인가(정보) */
        val checkedOut: Boolean,
    )

    companion object {
        private val ALLOWED: Map<Status, Map<Action, Status>> = mapOf(
            Status.DRAFT to mapOf(Action.SUBMIT to Status.SUBMITTED, Action.CANCEL to Status.CANCELLED,
                Action.ENTER_AUTHORITY to Status.DRAFT),
            Status.SUBMITTED to mapOf(Action.APPROVE to Status.APPROVED, Action.REJECT to Status.REJECTED,
                Action.CANCEL to Status.CANCELLED),
            Status.REJECTED to mapOf(Action.SUBMIT to Status.SUBMITTED, Action.CANCEL to Status.CANCELLED,
                Action.ENTER_AUTHORITY to Status.REJECTED),
            Status.APPROVED to mapOf(Action.RECORD_FLIGHT to Status.COMPLETED, Action.CANCEL to Status.CANCELLED),
            Status.COMPLETED to mapOf(),
            Status.CANCELLED to mapOf(),
        )

        /** 허용 전이면 다음 상태, 아니면 null */
        @JvmStatic
        fun next(from: Status, action: Action): Status? = ALLOWED[from]?.get(action)

        /** 검사 목록(고정 순서) */
        @JvmStatic
        fun evaluate(i: Inputs): List<Check> {
            val out = ArrayList<Check>()
            out.add(Check("PILOT_QUALIFICATION", Level.BLOCK, i.pilotStatus == "VALID",
                when (i.pilotStatus) {
                    "VALID" -> "조종자 자격 유효" + (if (i.pilotDetail == null) "" else " (${i.pilotDetail})")
                    "UNAVAILABLE" -> "조종자 자격 조회 불가 — 안전을 위해 차단(Fail-closed)"
                    else -> "조종자 자격 무효" + (if (i.pilotDetail == null) "" else ": ${i.pilotDetail}")
                }))
            out.add(Check("DRONE_INSURANCE", Level.BLOCK, i.insuranceCovers == true, i.insuranceDetail))
            out.add(Check("DRONE_CALIBRATION", Level.BLOCK, i.calibrationValid, i.calibrationDetail))
            out.add(authority(i))
            out.add(Check("ALTITUDE_LIMIT", Level.BLOCK, i.maxAltM.compareTo(i.altitudeLimitM) <= 0,
                "계획 최대 고도 ${i.maxAltM.stripTrailingZeros().toPlainString()} m / 상한 " +
                    "${i.altitudeLimitM.stripTrailingZeros().toPlainString()} m(⚠️ 예시 규칙)"))
            out.add(if (i.reservationLinked) {
                Check("RESERVATION", Level.BLOCK, i.reservationOk, i.reservationDetail ?: "")
            } else {
                Check("RESERVATION", Level.WARN, false, "연결한 장비 예약 없음 — 다른 프로젝트와 겹치지 않는지 예약으로 확인 권장")
            })
            out.add(Check("CHECKOUT", Level.WARN, i.checkedOut,
                if (i.checkedOut) "이 프로젝트로 반출 중" else "아직 반출 전 — 비행 전에 QR 반출 필요"))
            return out
        }

        private fun authority(i: Inputs): Check {
            if (i.authorityNo == null || i.authorityFrom == null || i.authorityTo == null) {
                return Check("AUTHORITY_APPROVAL", Level.BLOCK, false, "관할 기관 비행승인 번호 · 기간 미입력")
            }
            val covers = !i.authorityFrom.isAfter(i.plannedFrom) && !i.authorityTo.isBefore(i.plannedTo)
            return Check("AUTHORITY_APPROVAL", Level.BLOCK, covers,
                if (covers) "승인번호 ${i.authorityNo} — 계획 일시를 포함"
                else "승인번호 ${i.authorityNo} 의 기간(${i.authorityFrom} ~ ${i.authorityTo})이 계획 일시를 포함하지 않음")
        }

        /** BLOCK 수준 실패가 없으면 true */
        @JvmStatic
        fun passes(checks: List<Check>): Boolean = checks.none { it.level == Level.BLOCK && !it.ok }
    }
}
