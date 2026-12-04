# 드론 점검 파이프라인 (Notion 설계 아이디어 G, 2026-12-03)

## 배경
- 시설물 외관 점검을 드론 영상으로 한다. 영상 한 편에서 프레임을 뽑아 AI 가 균열을 찾는다.
- 기술자가 AI 제안을 검토한다. 수락한 것만 FLD 결함 초안이 된다.
- 비행은 법적 절차가 있다. 조종자 자격, 기체 보험, 관할 기관 비행승인이 모두 유효해야 한다.
- 전제: 외부 기관 API 는 부르지 않는다. 승인번호 · 기간은 사람이 입력한다. 데이터는 합성값만 쓴다.

## 현황
- 끝난 것
  - EQP 비행계획 · 사전 검사 · 승인 상태 기계 · 비행 기록 · 로그 파일 첨부 (V0064).
  - AIP 드론 영상 업로드(WORM 보관) · FRAME_EXTRACT Job · 프레임 첨부 · 위치 계산 · 프레임마다 CRACK_DETECT Job (V0065).
  - Flutter 드론 메뉴: 계획 목록 · 등록 · 상세(검사 · 승인 · 비행 기록 · 영상) · 프레임 갤러리 · 프레임 AI 검토.
- 남은 것
  - 실제 ffmpeg 워커(`services/aip-worker`)에 `/internal/v1/video/frames` 구현. 지금은 시험 · dev 대역만 응답한다.
  - 큰 영상의 이어 올리기(tus). 지금은 한 번에 PUT 한다(기본 상한 1 GiB).
  - 3D 재구성(SfM · 포인트 클라우드)과 3D 위 결함 표시. 다음 단계다.

## 용어 정리
| 용어 | 쉬운 뜻 | 어떻게 읽나 |
|---|---|---|
| flight plan | 비행 전에 등록하는 계획(현장 · 시간 · 고도 · 구역 · 조종자 · 기체) | 플라이트 플랜 |
| pre-flight check | 제출 · 승인 전에 서버가 확인하는 항목 목록 | 프리플라이트 체크 |
| BLOCK · WARN | BLOCK 실패는 제출 · 승인을 막는다. WARN 은 표시만 한다 | 블록 · 워른 |
| 4-eyes | 만든 사람과 승인하는 사람이 달라야 한다는 규칙 | 포 아이즈 |
| WORM | 한 번 쓰면 고치거나 지울 수 없는 저장 | 웜 |
| FRAME_EXTRACT | 영상에서 일정 간격으로 사진(프레임)을 뽑는 AI 워커 Job | 프레임 익스트랙트 |
| telemetry | 영상 안에 같이 기록된 위치 · 고도(예: DJI 자막 트랙 SRT) | 텔레메트리 |
| track | 비행 기록의 경로 점 목록 `[경도, 위도, 고도]` | 트랙 |
| read model | 다른 모듈 이벤트를 받아 내 모듈에 복사해 둔 조회용 표 | 리드 모델 |

## 결론
1. 영상 · 프레임 추출은 **aip 가 소유**한다. 이유:
   - `FRAME_EXTRACT` 는 aip Job 큐(우선순위 · lease · 재시도 · 감사)를 그대로 쓴다. 추출이 끝나면 같은 큐에 CRACK_DETECT 를 넣는다.
   - aip 의존은 `core::api` 하나로 충분하다(프레임 = core 첨부). ModularityTests `aipBoundary` 를 바꾸지 않는다.
   - fld 는 조사 회차 · 구역 · 결함 이벤트가 중심이다. 영상은 회차에 묶이지 않는다. fld 에 두면 aip Job 완료 훅을 `aip::api` 로 새로 열어야 한다.
   - EQP 비행 경로는 이벤트 `eqp.flight-plan.completed` 로 받는다(읽기 모델 `aip.drone_flight`). aip → eqp 참조가 없다.
2. 비행계획 · 승인은 **eqp 가 소유**한다. 기존 드론 프로필 · 비행승인(`eqp.flight_approval`) · 비행 로그(`eqp.flight_log`) · 예약 · 반출 · 검교정 판정을 그대로 쓴다.
3. 영상은 core 첨부가 아니다. core 첨부는 이미지 · PDF 만 받는다(`MediaSniffer`). 그래서 aip 가 같은 증거 저장소의 WORM 버킷(`field-original`)에 직접 보관한다. 서버가 SHA-256 · 크기 · 앞 바이트(`ftyp`)를 다시 확인한다.
4. 프레임 위치 순서: 워커 텔레메트리 → 비행 기록 경로 시간 보간 → 없음. 이벤트가 늦게 오면 그때 보간해서 채운다.
5. 결함 초안 메모에 위치 문장이 들어간다. 예: `드론 프레임 #3 · 영상 00:06.0 · 촬영 2041-03-01 10:08:06 KST · GPS 37.503500, 127.003500 · 고도 45.0 m(비행 기록 보간) · 현장 …`.

## 근거 — 흐름 · API · 권한

### 상태 기계 (EQP `FlightPlanRules`)
| 상태 | 허용 동작 → 다음 상태 |
|---|---|
| DRAFT | SUBMIT → SUBMITTED · CANCEL → CANCELLED · ENTER_AUTHORITY → DRAFT |
| SUBMITTED | APPROVE → APPROVED · REJECT → REJECTED · CANCEL → CANCELLED |
| REJECTED | SUBMIT → SUBMITTED · CANCEL → CANCELLED · ENTER_AUTHORITY → REJECTED |
| APPROVED | RECORD_FLIGHT → COMPLETED · CANCEL → CANCELLED |
| COMPLETED · CANCELLED | 없음 |

사전 검사(고정 순서): PILOT_QUALIFICATION(BLOCK, 조회 장애 = Fail-closed) · DRONE_INSURANCE(BLOCK) · DRONE_CALIBRATION(BLOCK, `CalibrationValidityService`) · AUTHORITY_APPROVAL(BLOCK, 계획 일시 포함) · ALTITUDE_LIMIT(BLOCK, 기본 150 m ⚠️ 예시 규칙) · RESERVATION(연결하면 BLOCK, 아니면 WARN) · CHECKOUT(WARN).
DB 에도 같은 규칙을 둔다: 관할 승인 없이 제출 · 승인 금지, 승인자 ≠ 작성자 · 조종자, 반려 사유 필수, 이력 append-only.

### API
| API | 권한(범위) | 내용 |
|---|---|---|
| `POST /api/v1/eqp/flight-plans` | `eqp:flight-plan:write` (PM · ENG PROJECT, ADMIN ALL) | 등록, 조종자 생략 = 본인 |
| `GET /api/v1/eqp/flight-plans?projectId&status&equipmentId` · `GET /{id}` · `GET /{id}/checks` | `eqp:flight-plan:read` (ALL) | 목록 · 단건(검사 · 이력 · 비행 기록 · allowedActions) |
| `POST /{id}/authority-approval` | write | 관할 기관 승인번호 · 기간 → `eqp.flight_approval` 1행 |
| `POST /{id}:submit` · `:cancel` | write | 검사 BLOCK 실패면 409 `EQP-409-013`(+ checks) |
| `POST /{id}:approve` · `:reject` | `eqp:flight-plan:approve` (PM PROJECT, ADMIN ALL) | 작성자 · 조종자 승인 403 `EQP-403-006` |
| `PUT /{id}/log-file?fileName` (헤더 `X-Content-Sha256`) | write | 로그 파일(PDF · JPEG · PNG · CSV · DAT, 20 MB) → core 첨부(소유자 EQP · FLIGHT_PLAN). 2026-12-03: CSV 는 UTF-8 · CP949 판별 → UTF-8 · 수식 칸 무력화본 저장(응답 `originalSha256` · `charset` · `neutralizedCells`), DAT 는 확장자 `.dat` 만. 실행 파일 · 압축 · 숨은 HTML 은 422(`reason`). CSV · DAT 는 이 용도(비행 로그)에서만 받는다 |
| `POST /{id}/flight-record` | write | 기존 `DroneService.logFlight`(조종자 = 요청자) → COMPLETED + `eqp.flight-plan.completed` |
| `POST /api/v1/aip/drone-videos` | `aip:drone-video:write` (PM · ENG PROJECT, ADMIN ALL) | 영상 등록(mp4 · mov, 크기 · SHA-256 · 비행계획 · 촬영 시각) |
| `PUT /api/v1/aip/drone-videos/{id}/content` | write | 본문 스트리밍 → 재해시 · 형식 확인 → WORM. 불일치 422(reason) · REJECTED. 작은 파일용(화면은 4 MiB 이하만) |
| `POST /api/v1/aip/drone-videos/{id}/uploads` → `HEAD · GET · PATCH /api/v1/aip/uploads/{uploadId}` | write | 이어 올리기(tus 1.0 core 의미, `V0074`, 2026-12-03). FLD `/fld/uploads` 와 같은 머리(Tus-Resumable · Upload-Offset · Upload-Length · Upload-Checksum · Upload-Max-Chunk-Bytes)와 공용 규칙(common-evidence `ResumableChunks`). 마지막 청크에서 한 번 PUT 과 같은 검증. 오류 `AIP-409-004` offset · `AIP-409-005` 닫힘 · `AIP-410-001` 만료 · `AIP-413-001` 청크 상한 · `AIP-422-003` 체크섬 · `AIP-429-001` 열린 세션 상한 |
| `POST /api/v1/aip/drone-videos/{id}:extract` | write | FRAME_EXTRACT Job(우선순위 3), 진행 중이면 같은 Job |
| `GET /api/v1/aip/drone-videos` · `/{id}` · `/{id}/frames` · `GET /api/v1/aip/drone-frames/{attachmentId}` | `aip:drone-video:read` | 프레임 위치 · 균열 Job · 제안 수 · 메모 |

AI 검토는 기존 API 를 그대로 쓴다: `/aip/photos/{att}/image` · `/jobs` · `/suggestions` · `/suggestions/{id}/review` · `/decision` · `/defect-link`.

### 워커 계약 (FRAME_EXTRACT)
- 기록본: `modules/aip/contract/frame-extract.openapi.json` (OpenAPI 3.1, `POST /internal/v1/video/frames`).
- 요청: `jobId` · `video{bucket, objectKey, sha256, sizeBytes, mimeType}` · `everyMs`(200~600000) · `maxFrames`(1~300) · `maxWidth` · `format: jpeg`. 영상 본문은 싣지 않는다. 워커가 저장소에서 읽기 전용 자격으로 읽고 sha256 을 확인한다.
- 응답: `video{durationMs, fps, width, height, codec, telemetry}` · `frames[{index, tMs, width, height, sha256, imageB64, gps?}]` · `provenance{tool}`.
- ERP 검증: 번호 중복 · 음수 시각 · JPEG 아님 · 15 MB 초과 · sha256 불일치 · `maxFrames` 초과는 Job 실패(재시도 안 함). Job 결과(`result_ref`)에는 이미지 본문을 남기지 않는다.
- 시험: `DroneFrameRulesTest`(문서 스키마로 예시 요청 · 응답 검증) · `DronePipelineIntegrationTest`(Java 가 보낸 요청 · 대역 응답 검증).

### 모듈 경계
- eqp → `core::api`(첨부 소유자 해석 · 서버 경유 적재) 만. aip → `core::api` 만. 두 모듈은 이벤트 계약으로만 이어진다(`FlightPlanEvents.FlightPlanCompleted` = `AipSubscriptionContracts.EqpFlightPlanCompleted`, 필드 이름 집합 일치 시험).
- core 는 모듈당 첨부 소유자 해석기 1개만 쓴다. AIP 해석기(`AipAttachmentOwnerResolver`)는 `VIDEO_FRAME` 만 푼다. AIP 에 다른 첨부 소유자가 생기면 이 클래스에 분기를 더한다.

## 한 줄 요약
비행계획 승인은 eqp, 영상 · 프레임 · AI 검출은 aip 가 맡고, 두 모듈은 `eqp.flight-plan.completed` 이벤트로만 이어져 프레임마다 위치가 붙은 AI 균열 제안이 기존 검토 화면으로 들어간다.
