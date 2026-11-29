package com.atomeng.erp.core.domain.model

import com.atomeng.common.core.error.CoreErrors
import com.atomeng.common.core.error.DomainException
import java.time.LocalDate
import java.util.UUID

/**
 * 프로젝트 투입(core.project_member) — 행 수준 권한(PROJECT 범위)의 원천.
 * 역할: RESP(책임기술자 = PM) · PART(참여) · QA · SUPPORT. 투입 기간 [fromDate, toDate] 양 끝 포함.
 *
 * Kotlin 전환: Java record 처럼 null 을 받아 생성자에서 DomainException 으로 거부한다(컴포넌트 형은 nullable).
 */
@JvmRecord
data class ProjectMember(
    val projectId: UUID?,
    val employeeId: UUID?,
    val roleInProject: String?,
    val fromDate: LocalDate?,
    val toDate: LocalDate?,
) {
    init {
        if (projectId == null || employeeId == null) {
            throw DomainException(CoreErrors.VALIDATION_FAILED, "projectId · employeeId 필수")
        }
        if (roleInProject == null || !ROLES.contains(roleInProject)) {
            throw DomainException(CoreErrors.VALIDATION_FAILED, "투입 역할은 RESP · PART · QA · SUPPORT 중 하나: " + roleInProject)
        }
        if (fromDate == null || toDate == null) {
            throw DomainException(CoreErrors.VALIDATION_FAILED, "투입 시작일 · 종료일 필수")
        }
        if (toDate.isBefore(fromDate)) {
            throw DomainException(CoreErrors.VALIDATION_FAILED, "투입 종료일은 시작일 이후여야 합니다")
        }
    }

    /** 책임기술자(RESP) 투입이면 프로젝트 PM 으로도 기록한다 */
    fun isResponsible(): Boolean = "RESP" == roleInProject

    companion object {
        @JvmField
        val ROLES: Set<String> = java.util.Set.of("RESP", "PART", "QA", "SUPPORT")
    }
}
