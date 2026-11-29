package com.atomeng.common.core.error

/** 공통(CORE) 오류 코드 카탈로그 (설계 9.3·9.4, 00-IMPL Step 4·5). 메시지는 messages*.properties. */
object CoreErrors {
    const val MALFORMED_REQUEST = "CORE-400-001"
    const val UNAUTHENTICATED = "CORE-401-001"
    const val PERMISSION_DENIED = "CORE-403-001"
    const val OUT_OF_PROJECT_SCOPE = "CORE-403-002"
    /** 포털 realm(CUSTOMER) 주체가 /api/v1/ptl 밖 내부 API 를 호출 (보안 검토 PTL-01) */
    const val PORTAL_REALM_DENIED = "CORE-403-010"
    const val NOT_FOUND = "CORE-404-001"
    const val INVALID_STATE_TRANSITION = "CORE-409-001"
    const val DATA_CONFLICT = "CORE-409-002"
    /** 같은 actor·key 요청이 아직 처리 중(동시 중복). 설계 9.4 */
    const val IDEMPOTENCY_IN_PROGRESS = "CORE-409-010"
    /** 낙관적 락 불일치(If-Match). 설계 9.1 */
    const val VERSION_MISMATCH = "CORE-412-001"
    const val VALIDATION_FAILED = "CORE-422-001"
    /** 첨부 :complete 시 서버 재계산 SHA-256 ≠ 클라이언트 해시 (설계 11.2-4, TC-CORE-006) */
    const val ATTACHMENT_HASH_MISMATCH = "CORE-422-010"
    /** presign 유효시간(15분) 경과 */
    const val UPLOAD_EXPIRED = "CORE-422-011"
    /** :complete 했는데 임시 객체가 없음(업로드 안 됨) */
    const val UPLOAD_OBJECT_MISSING = "CORE-422-012"
    /** 첨부 소유자(ownerModule/Type/Id · chainScope)를 프로젝트로 풀 수 없거나 호출자가 그 프로젝트에 올릴 수 없음 (CORE-01(a)) */
    const val ATTACHMENT_OWNER_INVALID = "CORE-422-013"
    /** 허용 목록 밖 MIME, 또는 매직 바이트로 판별한 실제 형식 ≠ 신고 MIME (CORE-01(c)) */
    const val ATTACHMENT_MEDIA_TYPE = "CORE-422-014"
    /** 이미 완료·거부된 업로드에 :complete */
    const val UPLOAD_NOT_PENDING = "CORE-409-011"
    /** 같은 actor·key 인데 요청 해시가 다름(키 오용). 설계 9.4 */
    const val IDEMPOTENCY_KEY_REUSED = "CORE-422-009"
    /** field-app 등 필수 클라이언트가 Idempotency-Key 없이 POST. 설계 9.4 */
    const val IDEMPOTENCY_KEY_REQUIRED = "CORE-428-001"
    /** 멱등 키 요청 본문이 상한(atom.idempotency.max-body-bytes)을 넘음 (보안 검토 SEC-002) */
    const val PAYLOAD_TOO_LARGE = "CORE-413-001"
    /** 수정 요청에 If-Match 누락. */
    const val IF_MATCH_REQUIRED = "CORE-428-002"
    const val INTERNAL_ERROR = "CORE-500-001"
}
