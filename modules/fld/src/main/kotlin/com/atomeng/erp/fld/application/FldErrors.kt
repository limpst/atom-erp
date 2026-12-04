package com.atomeng.erp.fld.application

/** FLD 오류 코드 (설계 05 B4 · 05-IMPL) — HTTP 상태는 코드 가운데 숫자, 설계 문자열 코드는 problem 의 reason 속성 */
class FldErrors private constructor() {
    companion object {
        /** ENG 가 본인 충돌이 아닌 충돌 해결 · PM 전용 작업 */
        const val FORBIDDEN = "FLD-403-001"
        const val NOT_FOUND = "FLD-404-001"
        const val IMMUTABLE = "FLD-409-001"

        /** 이어 올리기 Upload-Offset 이 서버 수신 바이트와 다름 (tus 409) */
        const val OFFSET_MISMATCH = "FLD-409-002"
        const val UPLOAD_NOT_OPEN = "FLD-409-003"

        /** BR-FLD-002 / TC-FLD-006 원본 해시 불일치 → REJECTED · 재업로드 */
        const val PHOTO_HASH_MISMATCH = "FLD-409-004"
        const val PHOTO_EXISTS = "FLD-409-005"
        const val CONFLICT_RESOLVED = "FLD-409-006"
        const val ROUND_EXISTS = "FLD-409-007"
        const val CHUNK_TOO_LARGE = "FLD-413-001"

        /** 보안 검토 FLD-02: 신고 원본 크기가 상한(atom.fld.upload.max-file-bytes) 초과 */
        const val FILE_TOO_LARGE = "FLD-413-002"

        /** 보안 검토 FLD-02: 업로드 세션 만료(expires_at 경과) — 새 세션으로 다시 올린다 */
        const val UPLOAD_EXPIRED = "FLD-410-001"

        /** 보안 검토 FLD-02: 사용자당 열린 업로드 세션 상한(atom.fld.upload.max-open-sessions-per-user) 초과 */
        const val TOO_MANY_SESSIONS = "FLD-429-001"

        /** 보안 검토 FLD-02/05: 허용되지 않는 MIME, 또는 매직 바이트로 판별한 실제 형식 ≠ 신고 MIME */
        const val MEDIA_TYPE = "FLD-422-004"
        const val INVALID = "FLD-422-001"

        /** FR-FLD-019 / TC-FLD-011 구역 잠금 검증 실패 (FLD_ZONE_NOT_READY) */
        const val ZONE_NOT_READY = "FLD-422-002"
        const val CHUNK_CHECKSUM = "FLD-422-003"

        /**
         * TC-FLD-011 · BR-FLD-005 회차 마지막 구역 잠금 때 직전 회차 결함 중 승계 상태 미지정이 남음(FLD_LINEAGE_CARRY_PENDING).
         * 다른 잠금 사유도 함께 있으면 [ZONE_NOT_READY] 로 묶어 한 번에 돌려준다(issues 에 같은 항목)
         */
        const val LINEAGE_CARRY_PENDING = "FLD-422-005"
    }
}
