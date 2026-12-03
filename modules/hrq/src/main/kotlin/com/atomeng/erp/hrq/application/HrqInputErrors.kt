package com.atomeng.erp.hrq.application

/** 장애 정보 · 월 임금 입력 · CSV 일괄 업로드 오류 코드(2026-12-03 묶음 Q). 공통 코드는 [HrqErrors] */
object HrqInputErrors {

    /** 이미 등록된 행(장애 정보 · 그 달 임금) — 수정 · 정정 API 를 쓴다 */
    const val ALREADY_EXISTS = "HRQ-409-005"

    /** 다른 사람이 먼저 고쳤다(revision 불일치) — 다시 읽고 시도 */
    const val STALE_REVISION = "HRQ-409-006"

    /** CSV 오류 행이 있거나 파일 형식 오류 — 미리보기 rows[].errors 를 고친 뒤 다시 올린다 */
    const val IMPORT_INVALID = "HRQ-422-005"
}
