package com.atomeng.erp.core.api

import java.time.LocalDate
import java.util.UUID

/**
 * 직원 대장(core.employee) 공개 포트. 더존 인사 동기화(HRQ Step 2) 전까지는 HRQ 수동 등록이 직원 대장 입력을 겸한다 —
 * HRQ 는 core 테이블에 직접 쓰지 않고 이 포트로 행을 보장한다(같은 트랜잭션 참여).
 */
interface EmployeeDirectoryApi {

    @JvmRecord
    data class EmployeeRecord(val id: UUID?, val empNo: String?, val name: String?, val hireDate: LocalDate?)

    /** 없으면 만들고, 이미 있으면(같은 id) 그대로 둔다. @return 새로 만들었으면 true */
    fun ensureEmployee(e: EmployeeRecord): Boolean

    /** 재직 중(삭제 · 퇴직 아님) 직원인지 — 다른 모듈의 직원 지정(영업 그룹 · QA 검토자 등) 검증용 */
    fun isActiveEmployee(id: UUID?): Boolean
}
