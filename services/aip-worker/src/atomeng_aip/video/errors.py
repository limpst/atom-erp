"""FRAME_EXTRACT 오류 — HTTP 상태 · 문제 코드(Problem JSON). 계약: modules/aip/contract/frame-extract.openapi.json.

- 422: 다시 해도 같은 결과(요청 · 영상 문제) → ERP 가 Job 을 실패로 닫는다(재시도 안 함)
- 503: 일시 장애(저장소 · ffmpeg · 바쁨) → ERP 가 백오프 재시도
detail 에는 비밀값 · 서명 · 자격 증명을 넣지 않는다(저장소 응답 본문도 넣지 않는다).
"""
from __future__ import annotations


class FrameError(Exception):
    def __init__(self, status: int, code: str, title: str, detail: str | None = None):
        super().__init__(f"{code} {title}: {detail or ''}")
        self.status = status
        self.code = code
        self.title = title
        self.detail = detail


def bad(code: str, title: str, detail: str | None = None) -> FrameError:
    return FrameError(422, code, title, detail)


def unavailable(code: str, title: str, detail: str | None = None) -> FrameError:
    return FrameError(503, code, title, detail)


# 422 — 재시도 무의미
BUCKET_NOT_ALLOWED = "AIP-422-010"
OBJECT_KEY_INVALID = "AIP-422-011"
SIZE_MISMATCH = "AIP-422-012"
SHA256_MISMATCH = "AIP-422-013"
NOT_MP4 = "AIP-422-014"
DECODE_FAILED = "AIP-422-015"
LIMIT_EXCEEDED = "AIP-422-016"
RESPONSE_TOO_LARGE = "AIP-422-017"
OBJECT_NOT_FOUND = "AIP-422-018"
# 503 — 백오프 재시도
STORE_NOT_CONFIGURED = "AIP-503-010"
STORE_UNAVAILABLE = "AIP-503-011"
FFMPEG_MISSING = "AIP-503-012"
FFMPEG_TIMEOUT = "AIP-503-013"
BUSY = "AIP-503-014"
TEMP_DISK = "AIP-503-015"
