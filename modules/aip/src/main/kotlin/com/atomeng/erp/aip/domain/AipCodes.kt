package com.atomeng.erp.aip.domain

/** AIP 오류 코드 (설계 11 B4 · 11-IMPL) — HTTP 상태는 코드 가운데 숫자 */
class AipCodes private constructor() {
    companion object {
        /** 보안 검토 AIP-02: canary 트래픽 25% 초과(또는 전체 트래픽)는 EXEC 최종 승인이 먼저 기록되어야 함 */
        const val CANARY_TRAFFIC_EXEC_REQUIRED = "AIP-403-001"

        /** 보안 검토 AIP-01b · AIP-08: 직무 분리 — 같은 사람이 QA · EXEC 승인을 모두 하거나, 라벨러가 자기 라벨을 판정 */
        const val SEGREGATION_OF_DUTIES = "AIP-403-002"
        const val NOT_FOUND = "AIP-404-001"

        /** 상태 전이 표에 없는 요청(예: 끝난 Job 취소, 이미 결정한 제안) */
        const val INVALID_TRANSITION = "AIP-409-001"

        /** 모델 승격 단계 · 승인 요건 불충족 */
        const val PROMOTION_DENIED = "AIP-409-002"

        /** 같은 Idempotency-Key 로 다른 입력 */
        const val IDEMPOTENCY_MISMATCH = "AIP-409-003"
        const val INVALID = "AIP-422-001"

        /** 이어 올리기(tus, V0074): Upload-Offset ≠ 서버 수신 바이트 — currentOffset 부터 다시 */
        const val UPLOAD_OFFSET_MISMATCH = "AIP-409-004"

        /** 이어 올리기 세션이 열려 있지 않음(완료 · 거부 · 만료) */
        const val UPLOAD_NOT_OPEN = "AIP-409-005"

        /** 이어 올리기 세션 만료 — 새 세션으로 처음부터 */
        const val UPLOAD_EXPIRED = "AIP-410-001"

        /** 청크가 서버 상한(atom.aip.drone.upload.max-chunk-bytes)보다 큼 */
        const val CHUNK_TOO_LARGE = "AIP-413-001"

        /** 청크 Upload-Checksum 불일치 — 같은 청크를 다시 */
        const val CHUNK_CHECKSUM = "AIP-422-003"

        /** 사용자당 열린 이어 올리기 세션 상한 초과 */
        const val TOO_MANY_UPLOADS = "AIP-429-001"

        /** 이번 단계 미지원 서비스(STT · 드론 · 위험요소) */
        const val UNSUPPORTED_SERVICE = "AIP-422-002"

        /** 워커 미설정 · 장애 */
        const val WORKER_UNAVAILABLE = "AIP-503-001"
        const val WORKER_TIMEOUT = "AIP-504-001"
    }
}
